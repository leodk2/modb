package dk.ku.di.dms.vms.extensions.postgres.checkpointing;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Properties;

public class PostgresCheckpointClient implements ICheckpointClient {

    private final Connection pg;

    public PostgresCheckpointClient(String cnnString, Properties pgProperties) {
        try {
            this.pg = DriverManager.getConnection(cnnString, pgProperties);
            this.pg.setAutoCommit(false);
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    @Override
    public void writeCheckpoint(long tid, String value) throws SQLException {
        // TODO: Use connection pool?
        String sql = "INSERT INTO checkpoint (tid, value) VALUES (?, ?) ON CONFLICT (tid) DO UPDATE SET value = EXCLUDED.value;";
        var  stmt = this.pg.prepareStatement(sql);
        stmt.setLong(1, tid);
        stmt.setString(2, value);
        stmt.executeUpdate();
        this.pg.commit();
    }

    @Override
    public void close() throws SQLException {
        this.pg.close();
    }
}
