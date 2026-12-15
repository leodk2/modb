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

import java.sql.*;
import java.sql.Date;
import java.util.*;
import java.util.logging.Level;

import static java.lang.System.Logger.Level.*;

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
        try (var conn = this.dataSource.getConnection()) {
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
        this.dataSource.close();
    }

    /**
     * Writes the whole batch in one transaction.
     */
    @Override
    public void checkpoint(Collection<Table> tables, long maxTid) throws SQLException {
        List<CheckpointedTableResult> results = new ArrayList<>();

        // this try-with-resources automatically closes conn and ps
        // conn is retrieved from pool and returned when closed
        try (Connection conn = this.dataSource.getConnection()) {
            conn.beginRequest();
            for (Table table : tables) {
                var insert_statement = createInsertStatement(table, maxTid);
                try (PreparedStatement ps = conn.prepareStatement(insert_statement)) {
                    // LOGGER.log(DEBUG, "Checkpointing table "+table.getName());
                    int numRecords = checkpointTable(maxTid, table, ps, results);
                    if (numRecords > 0) {
                        LOGGER.log(INFO, numRecords + " record(s) persisted to table " + table.getName());
                    } else {
                        LOGGER.log(INFO, "No records have been flushed to table " + table.getName());
                    }
                    // defer commit until all batches have been added to the transaction
                    ps.executeBatch();
                } catch (SQLException ex) {
                    LOGGER.log(ERROR, "Checkpoint commit failed. Rolling back.", ex);
                    conn.rollback();
                    conn.endRequest();
                    throw ex;
                }
                conn.commit();
                conn.endRequest();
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

    private int checkpointTable(long maxTid,
                                Table table,
                                PreparedStatement ps,
                                List<CheckpointedTableResult> results
    ) throws SQLException {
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
            if (record.length != table.schema().columnNames().length) {
                throw new IllegalStateException(
                        "Expected record to be the same size as schema for table " + table.getName()
                );
            }


            for (int i = 0; i < record.length; i++) {
                var value = record[i];
                var datatype = table.schema().columnDataTypes()[i];
                // We need to case this based on the type of the field
                // maybe there is a better way?
                // Maybe it should be somewhere else?
                switch (datatype) {
                    case BOOL -> {
                        ps.setBoolean(i + 1, (Boolean) value);
                    }
                    // How should we handle values > 2^32?
                    case INT, LONG, ENUM -> {
                        ps.setInt(i + 1, (int) value);
                    }
                    // How should we handle chars?
                    case CHAR, STRING -> {
                        ps.setString(i + 1, value.toString());
                    }
                    case FLOAT -> {
                        ps.setFloat(i + 1, (float) value);
                    }
                    case DOUBLE -> {
                        ps.setDouble(i + 1, (double) value);
                    }
                    case DATE -> {
                        var date = (Date) value;
                        ps.setTimestamp(i + 1, new Timestamp(date.getTime()));
                    }
                    case STRING_ARRAY, FLOAT_ARRAY, INT_ARRAY, COMPLEX -> {
                        throw new RuntimeException("Type not supported");
                    }
                    default -> throw new RuntimeException("Type not supported");
                }
            }
            ps.addBatch();
        }

        results.add(new CheckpointedTableResult(index, keys, entries));

        return keys.size();
    }

    private String createInsertStatement(Table table, long maxTid) {
        try {
            LOGGER.log(INFO, "CREATING INSERT STATEMENT FOR " + table.getName());
        } catch (NullPointerException e) {
            LOGGER.log(System.Logger.Level.ERROR, "TRIED TO CHECKPOINT TABLE WITH NO NAME");
            throw e;
        }
        StringBuilder base = new StringBuilder("INSERT INTO " + table.name + " (");
        List<String> columnNames = Arrays.stream(table.schema().columnNames()).toList();

        if (columnNames.isEmpty()) {
            throw new RuntimeException("Cannot checkpoint a table with zero columns");
        }
        if (columnNames.size() == 1) {
            base.append(columnNames.getFirst()).append(") VALUES (?)");
        } else {
            var valuesBase = new StringBuilder("(");
            base.append(columnNames.getFirst());
            valuesBase.append("?");
            for (var n : columnNames.subList(1, columnNames.size())) {
                base.append(",").append(n);
                valuesBase.append(",?");
            }
            base.append(")");
            valuesBase.append(")");
            base.append(" VALUES ").append(valuesBase);
        }

        return base.toString();
    }
}
