package dk.ku.di.dms.vms.extensions.postgres;

import com.zaxxer.hikari.HikariDataSource;
import dk.ku.di.dms.vms.extensions.postgres.checkpointing.CheckpointedTableResult;
import dk.ku.di.dms.vms.extensions.postgres.checkpointing.ICheckpointClient;
import dk.ku.di.dms.vms.extensions.postgres.checkpointing.PostgresDataSource;
import dk.ku.di.dms.vms.extensions.postgres.generation.PostgresTable;
import dk.ku.di.dms.vms.modb.definition.Table;
import dk.ku.di.dms.vms.modb.definition.key.IKey;
import dk.ku.di.dms.vms.modb.transaction.internal.Entry;
import dk.ku.di.dms.vms.modb.transaction.internal.OperationSetOfKey;
import dk.ku.di.dms.vms.modb.transaction.multiversion.TransactionWrite;
import dk.ku.di.dms.vms.modb.transaction.multiversion.index.PrimaryIndex;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.*;

import static java.lang.System.Logger.Level.DEBUG;
import static java.lang.System.Logger.Level.ERROR;

public final class PostgresClient implements IDatabaseClient, ICheckpointClient {

    private static final System.Logger LOGGER = System.getLogger(PostgresClient.class.getName());

    private final HikariDataSource dataSource;

    public PostgresClient(String cnnString, Properties pgProperties) {
        this(cnnString, pgProperties, 1);
    }

    public PostgresClient(String cnnString, Properties pgProperties, int poolSize) {
        dataSource = PostgresDataSource.createPooled(cnnString, pgProperties, poolSize);
    }

    // Maybe a better status message would be better here?
    public <T> boolean createTable(Class<T> clazz) throws SQLException {
        try (var conn = this.dataSource.getConnection()){
            var table = PostgresTable.build(clazz);
            var metadata = conn.getMetaData();
            var tables = metadata.getTables(null, null, null, new String[]{"TABLE"});
            while (tables.next()) {
                var name = tables.getString("TABLE_NAME");
                if (Objects.equals(name, table.getName())) {
                    // We should also check if the columns match
                    // and fail if this is the case
                    return false;
                }
            }

            try (var ps = conn.prepareStatement(table.createTableSqlStatement())) {
                ps.execute();
                conn.endRequest();
                conn.commit();
            } catch (SQLException e) {
                conn.rollback();
                return false;
            }
            return true;
        }
    }


    public void close() throws SQLException {
        // In general datasources do not have a close method
//        this.pg.close();
    }

    private static final String INSERT_CHECKPOINT =
            "INSERT INTO checkpoints (tid, value) VALUES (?, ?);";

    /**
     * Writes the whole batch in one transaction.
     */
    @Override
    public void checkpoint(Collection<Table> tables, long maxTid) throws SQLException {
        List<CheckpointedTableResult> results = new ArrayList<>();

        // this try-with-resources automatically closes conn and ps
        // conn is retrieved from pool and returned when closed
        try (Connection conn = this.dataSource.getConnection()) {
            try (PreparedStatement ps = conn.prepareStatement(INSERT_CHECKPOINT)) {
                for (Table table : tables) {
                    // LOGGER.log(DEBUG, "Checkpointing table "+table.getName());
                    int numRecords = checkpointTable(maxTid, table, ps, results);
                    if(numRecords > 0) {
                        LOGGER.log(DEBUG, numRecords+" record(s) persisted to table "+table.getName());
                    } else {
                        LOGGER.log(DEBUG, "No records have been flushed to table "+table.getName());
                    }
                }
                ps.executeBatch();
                conn.commit();
            }
            catch (SQLException ex) {
                LOGGER.log(ERROR, "Checkpoint commit failed. Rolling back.", ex);
                conn.rollback();
                throw ex;
            }

            for (CheckpointedTableResult result : results) {
                for (int i = 0; i < result.keys().size(); i++) {
                    IKey key = result.keys().get(i);
                    Entry<Long, TransactionWrite> entry = result.entries().get(i);
                    OperationSetOfKey opSet = result.index().getUpdatesPerKeyMap().get(key);
                    opSet.removeChildren(entry);
                    if (opSet.peak() == entry) result.index().getKeysToFlush().remove(key);
                }
            }
        }
    }

    private int checkpointTable(long maxTid, Table table, PreparedStatement ps, List<CheckpointedTableResult> results) throws SQLException {
        PrimaryIndex index = table.primaryKeyIndex();

        if (index.getKeysToFlush().isEmpty() || index.getUpdatesPerKeyMap().isEmpty()) return 0;

        List<IKey> keys = new ArrayList<>();
        List<Entry<Long, TransactionWrite>> entries = new ArrayList<>();

        for (IKey key : index.getKeysToFlush()) {
            OperationSetOfKey opSet = index.getUpdatesPerKeyMap().get(key);
            if (opSet == null) throw new IllegalStateException("No operation set for key " + key);

            Entry<Long, TransactionWrite> entry = opSet.floorEntry(maxTid);
            if (entry == null) continue;

            keys.add(key);
            entries.add(entry);

            Object[] record = entry.val().record;
            long tid = entry.key();
            String value = record.length == 0 ? null : record[0].toString();

            ps.setLong(1, tid);
            ps.setString(2, value);
            ps.addBatch();
        }

        results.add(new CheckpointedTableResult(index, keys, entries));

        return keys.size();
    }
}
