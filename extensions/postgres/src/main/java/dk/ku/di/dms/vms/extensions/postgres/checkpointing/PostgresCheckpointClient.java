package dk.ku.di.dms.vms.extensions.postgres.checkpointing;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.List;

public class PostgresCheckpointClient implements ICheckpointClient {

    private static final String INSERT_CHECKPOINT =
            "INSERT INTO checkpoint (tid, value) VALUES (?, ?) ON CONFLICT (tid) DO UPDATE SET value = EXCLUDED.value;";

    private final DataSource dataSource;

    public PostgresCheckpointClient(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    /** Writes the whole batch in one transaction. */
    @Override
    public void writeCheckpoint(List<CheckpointWrite> writes) throws SQLException {
        // this try-with-resources automatically closes conn and ps
        // conn is retrieved from pool and returned when closed
        try (Connection conn = dataSource.getConnection();
            PreparedStatement ps = conn.prepareStatement(INSERT_CHECKPOINT)) {
            try {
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
