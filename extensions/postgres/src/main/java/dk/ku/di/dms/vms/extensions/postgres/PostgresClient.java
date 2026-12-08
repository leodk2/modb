package dk.ku.di.dms.vms.extensions.postgres;

import dk.ku.di.dms.vms.extensions.postgres.checkpointing.CheckpointWrite;
import dk.ku.di.dms.vms.extensions.postgres.checkpointing.ICheckpointClient;
import dk.ku.di.dms.vms.extensions.postgres.checkpointing.PostgresDataSource;
import dk.ku.di.dms.vms.extensions.postgres.generation.PostgresTable;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.*;

public final class PostgresClient implements IDatabaseClient, ICheckpointClient {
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
            "INSERT INTO checkpoint (tid, value) VALUES (?, ?) ON CONFLICT (tid) DO UPDATE SET value = EXCLUDED.value;";


    /**
     * Writes the whole batch in one transaction.
     */
    @Override
    public void writeCheckpoint(List<CheckpointWrite> writes) throws SQLException {
        // this try-with-resources automatically closes conn and ps
        // conn is retrieved from pool and returned when closed
        try (Connection conn = dataSource.getConnection();
             PreparedStatement ps = conn.prepareStatement(INSERT_CHECKPOINT)) {
            try {
                // Do we really need to set this here when we already set it on the connection pool?
                conn.setAutoCommit(false); // TODO: Should be moved to PostgresDataSource.create() when using pooled connection
                for (CheckpointWrite w : writes) {
                    ps.setLong(1, w.tid());
                    ps.setString(2, w.value());
                    ps.addBatch();
                }
                ps.executeBatch();
                conn.commit();
            } catch (SQLException e) {
                conn.rollback();
                throw e;
            }
        }
    }
}
