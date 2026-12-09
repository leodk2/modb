package dk.ku.di.dms.vms.extensions.postgres;

import dk.ku.di.dms.vms.extensions.postgres.checkpointing.CheckpointWrite;
import dk.ku.di.dms.vms.extensions.postgres.checkpointing.ICheckpointClient;
import dk.ku.di.dms.vms.extensions.postgres.checkpointing.PostgresDataSource;
import dk.ku.di.dms.vms.extensions.postgres.generation.PostgresTable;
import dk.ku.di.dms.vms.modb.definition.Table;
import dk.ku.di.dms.vms.modb.definition.key.IKey;
import dk.ku.di.dms.vms.modb.transaction.TransactionManager;
import dk.ku.di.dms.vms.modb.transaction.internal.Entry;
import dk.ku.di.dms.vms.modb.transaction.internal.OperationSetOfKey;
import dk.ku.di.dms.vms.modb.transaction.multiversion.TransactionWrite;
import dk.ku.di.dms.vms.modb.transaction.multiversion.index.PrimaryIndex;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.*;

import static java.lang.System.Logger.Level.DEBUG;
import static java.lang.System.Logger.Level.ERROR;

public final class PostgresClient implements IDatabaseClient, ICheckpointClient {

    private static final System.Logger LOGGER = System.getLogger(PostgresClient.class.getName());

    private final DataSource dataSource;

    public PostgresClient(String cnnString, Properties pgProperties) {
        this(cnnString, pgProperties, false);
    }

    public PostgresClient(String cnnString, Properties pgProperties, boolean isConnectionPooled) {
        this.dataSource = isConnectionPooled ?
                PostgresDataSource.createPooled(cnnString, pgProperties) :
                PostgresDataSource.create(cnnString, pgProperties);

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
        // this try-with-resources automatically closes conn and ps
        // conn is retrieved from pool and returned when closed
        try (Connection conn = this.dataSource.getConnection()) {
            try (PreparedStatement ps = conn.prepareStatement(INSERT_CHECKPOINT)) {
                for (Table table : tables) {
                    // LOGGER.log(DEBUG, "Checkpointing table "+table.getName());
                    int numRecords = checkpointTable(maxTid, table, ps);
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
        }
    }

    private int checkpointTable(long maxTid, Table table, PreparedStatement ps) {
        PrimaryIndex index = table.primaryKeyIndex();
        // TODO: We should handle clean up (3) only on succesful transaction commit
        if (index.getKeysToFlush().isEmpty() || index.getUpdatesPerKeyMap().isEmpty()) return 0;

        // 1. Collect
        List<IKey> keys = new ArrayList<>();
        List<Entry<Long, TransactionWrite>> entries = new ArrayList<>();
        List<CheckpointWrite> writes = new ArrayList<>();
        for (IKey key : index.getKeysToFlush()) {
            OperationSetOfKey opSet = index.getUpdatesPerKeyMap().get(key);
            if (opSet == null) throw new IllegalStateException("No operation set for key " + key);
            Entry<Long, TransactionWrite> entry = opSet.floorEntry(maxTid);
            if (entry == null) continue;
            keys.add(key);
            entries.add(entry);
            writes.add(toCheckpointWrite(entry));
        }
        if (writes.isEmpty()) return 0;

        // 2. Write to Postgres in one transaction. On failure, change nothing so the next checkpoint retries.
        try {
            writeCheckpoint(writes, ps);
        } catch (SQLException e) {
            LOGGER.log(System.Logger.Level.ERROR, "Postgres checkpoint failed for maxTid " + maxTid, e);
            return 0;
        }

        // 3. Commit succeeded, so drop old versions and checkpointed keys
        for (int i = 0; i < keys.size(); i++) {
            IKey key = keys.get(i);
            Entry<Long, TransactionWrite> entry = entries.get(i);
            OperationSetOfKey opSet = index.getUpdatesPerKeyMap().get(key);
            opSet.removeChildren(entry);
            if (opSet.peak() == entry) index.getKeysToFlush().remove(key);
        }
        return writes.size();
    }

    private static CheckpointWrite toCheckpointWrite(Entry<Long, TransactionWrite> entry) {
        Object[] rec = entry.val().record;
        return new CheckpointWrite(entry.key(), rec.length == 0 ? null : rec[0].toString()); // using first column in mock impl
    }

    public void writeCheckpoint(List<CheckpointWrite> writes, PreparedStatement ps) throws SQLException {
        // this try-with-resources automatically closes conn and ps
        // conn is retrieved from pool and returned when closed
        for (CheckpointWrite w : writes) {
            ps.setLong(1, w.tid());
            ps.setString(2, w.value());
            ps.addBatch();
        }
    }
}
