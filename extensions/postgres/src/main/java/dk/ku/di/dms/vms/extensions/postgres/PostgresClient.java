package dk.ku.di.dms.vms.extensions.postgres;

import com.zaxxer.hikari.HikariDataSource;
import dk.ku.di.dms.vms.extensions.postgres.checkpointing.CheckpointedTableResult;
import dk.ku.di.dms.vms.extensions.postgres.checkpointing.ICheckpointClient;
import dk.ku.di.dms.vms.extensions.postgres.checkpointing.PostgresDataSource;
import dk.ku.di.dms.vms.extensions.postgres.generation.PostgresSqlBuilder;
import dk.ku.di.dms.vms.extensions.postgres.generation.PostgresTable;
import dk.ku.di.dms.vms.modb.common.type.DataType;
import dk.ku.di.dms.vms.modb.definition.Table;
import dk.ku.di.dms.vms.modb.definition.key.IKey;
import dk.ku.di.dms.vms.modb.transaction.internal.Entry;
import dk.ku.di.dms.vms.modb.transaction.internal.OperationSetOfKey;
import dk.ku.di.dms.vms.modb.transaction.multiversion.TransactionWrite;

import java.sql.*;
import java.util.*;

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
     *
     * @param tables collection of tables to be checkpointed
     * @param maxTid maxTid to be checkpointed
     */
    @Override
    public void checkpoint(Collection<Table> tables, long maxTid) throws SQLException {
        List<CheckpointedTableResult> results = new ArrayList<>();

        // this try-with-resources automatically closes conn and ps
        // conn is retrieved from pool and returned when closed
        try (Connection conn = this.dataSource.getConnection()) {
            conn.beginRequest();
            // I really do not like this
            for (Table table : tables) {
                var pkIndex = table.primaryKeyIndex();

                // TODO cache prepared statements in catalog or Table
                var insertStatement = PostgresSqlBuilder.createInsertStatement(table, maxTid);
                var deleteStatement = PostgresSqlBuilder.createDeleteStatement(table);
                Set<Entry<Long, TransactionWrite>> toDelete = new LinkedHashSet<>();
                Set<Entry<Long, TransactionWrite>> toUpsert = new LinkedHashSet<>();
                List<IKey> keys = new ArrayList<>();
                List<Entry<Long, TransactionWrite>> entries = new ArrayList<>();

                for (IKey key : pkIndex.getKeysToFlush()) {
                    OperationSetOfKey opSet = pkIndex.getUpdatesPerKeyMap().get(key);
                    if (opSet == null)
                        throw new IllegalStateException("No operation set for key " + key);

                    Entry<Long, TransactionWrite> entry = opSet.floorEntry(maxTid);
                    if (entry == null)
                        continue;
                    keys.add(key);
                    entries.add(entry);
                    switch (entry.val().type) {
                        case DELETE -> {
                            toDelete.add(entry);
                        }
                        case UPDATE, INSERT -> toUpsert.add(entry);
                    }
                }
                // It might be a little optimistic to add the results here,
                // but we can just interpret this as the expected results
                results.add(new CheckpointedTableResult(pkIndex, keys, entries));

                try (PreparedStatement ps = conn.prepareStatement(insertStatement)) {
                    for (var upserted : toUpsert) {
                        // LOGGER.log(DEBUG, "Checkpointing table "+table.getName());
//            int numRecords = checkpointTable(maxTid, table, ps, results);
//
//            if (numRecords > 0) {
//              LOGGER.log(INFO, numRecords + " record(s) persisted to table " + table.getName());
//            } else {
//              LOGGER.log(INFO, "No records have been flushed to table " + table.getName());
//            }
                        // defer commit until all batches have been added to the transaction

                        insertValuesInStatement(table, upserted.val().record, ps);
                        ps.addBatch();

                    }
                    ps.executeBatch();
                } catch (SQLException | IllegalStateException | ClassCastException ex) {
                    LOGGER.log(ERROR, "Checkpoint commit failed. Rolling back.", ex);
                    conn.rollback();
                    conn.endRequest();
                    throw ex;
                }

                LOGGER.log(INFO, toDelete.size() + " records to delete " + toUpsert.size() + " records to upsert.\n " + results.size() + " in records changed");

                for (var deleted : toDelete) {
                    try (PreparedStatement ps = conn.prepareStatement(deleteStatement)) {
                        // Maybe we can batch this like we do with updates?
                        insertValuesInDelete(table, deleted.val().record, ps);
                        ps.execute();
                    } catch (SQLException ex) {
                        conn.rollback();
                        conn.endRequest();
                    }
                }
            }
            conn.commit();
            conn.endRequest();
            for (CheckpointedTableResult result : results) {
                for (int i = 0; i < result.keys().size(); i++) {
                    IKey key = result.keys().get(i);
                    Entry<Long, TransactionWrite> entry = result.entries().get(i);
                    OperationSetOfKey opSet = result.index().getUpdatesPerKeyMap().get(key);
                    opSet.removeChildren(entry);
                    if (opSet.peak() == entry)
                        result.index().getKeysToFlush().remove(key);
                }
            }
        }
    }

    private void insertValuesInDelete(Table table, Object[] record, PreparedStatement ps) throws SQLException {
        if (record.length < table.schema().getPrimaryKeyColumns().length) {
            throw new IllegalStateException(
                    "Record has size " + record.length + " but primary key for table " +
                            table.getName() + "has size " + table.schema().getPrimaryKeyColumns().length);
        }

        for (int idx : table.schema().getPrimaryKeyColumns()) {
            var datatype = table.schema().columnDataTypes()[idx];
            var value = record[idx];
            // We need to case this based on the type of the field
            // maybe there is a better way?
            // Maybe it should be somewhere else?
            insertValue(table, ps, idx, datatype, value);
        }
    }


    //TODO Maybe this should be somewhere else?
    private void insertValuesInStatement(Table table, Object[] record, PreparedStatement ps) throws SQLException {
        if (record.length != table.schema().columnNames().length) {
            throw new IllegalStateException(
                    "Record has size " + record.length + " but table " +
                            table.getName() + "has size " + table.schema().columnNames().length);
        }

        for (int i = 0; i < record.length; i++) {
            var value = record[i];
            var datatype = table.schema().columnDataTypes()[i];
            // We need to case this based on the type of the field
            // maybe there is a better way?
            // Maybe it should be somewhere else?
            insertValue(table, ps, i, datatype, value);
        }
    }

    private void insertValue(Table table, PreparedStatement ps, int i, DataType datatype, Object value) throws SQLException {
        switch (datatype) {
            case BOOL -> ps.setBoolean(i + 1, (Boolean) value);
            // How should we handle values > 2^32?
            case INT, LONG -> ps.setInt(i + 1, (int) value);
            case ENUM -> {
                switch (value) {
                    case null -> ps.setNull(i + 1, Types.INTEGER);
                    case Enum<?> e -> ps.setInt(i + 1, e.ordinal());
                    default -> throw new IllegalStateException(
                            "Expected enum for column " + table.schema().columnName(i) + ", got " + value.getClass());
                }
            }
            case CHAR, STRING -> ps.setString(i + 1, value.toString());
            case FLOAT -> ps.setFloat(i + 1, (float) value);
            case DOUBLE -> ps.setDouble(i + 1, (double) value);
            case DATE -> {
                switch (value) {
                    case null -> ps.setNull(i + 1, Types.TIMESTAMP);
                    case java.util.Date date -> ps.setTimestamp(i + 1, new Timestamp(date.getTime()));
                    default -> throw new IllegalStateException(
                            "Expected date for column " + table.schema().columnName(i) + ", got " + value.getClass());
                }
            }
//            case STRING_ARRAY, FLOAT_ARRAY, INT_ARRAY, COMPLEX -> throw new RuntimeException("Type not supported");
            default -> throw new RuntimeException("Type not supported");
        }
    }
}
