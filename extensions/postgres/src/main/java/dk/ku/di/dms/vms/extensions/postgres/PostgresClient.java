package dk.ku.di.dms.vms.extensions.postgres;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.*;

public final class PostgresClient implements IDatabaseClient {
    private final Connection pg;

    public PostgresClient(String cnnString, Properties pgProperties) {
        try {
            this.pg = DriverManager.getConnection(cnnString, pgProperties);
            this.pg.setAutoCommit(false);
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }

    }

    // Maybe a better status message would be better here?
    public <T> boolean createTable(Class<T> clazz) throws SQLException {
        var table = PostgresTable.build(clazz);
        var metadata = this.pg.getMetaData();
        var tables = metadata.getTables(null, null, null, new String[]{"TABLE"});
        while (tables.next()) {
            var name = tables.getString("TABLE_NAME");
            if (Objects.equals(name, table.getName())) {
                // We should also check if the columns match
                // and fail if this is the case
                return false;
            }
        }

        try (var ps = this.pg.prepareStatement(table.createTableSqlStatement())) {
            ps.execute();
            this.pg.endRequest();
            this.pg.commit();
        } catch (SQLException e) {
            this.pg.rollback();
            return false;
        }
        return true;

    }

    public void writeCheckpoint(long tid, String value) throws SQLException {
        // TODO: Use connection pool?
        String sql = "INSERT INTO checkpoint (tid, value) VALUES (?, ?) ON CONFLICT (tid) DO UPDATE SET value = EXCLUDED.value;";
        var  stmt = this.pg.prepareStatement(sql);
        stmt.setLong(1, tid);
        stmt.setString(2, value);
        stmt.executeUpdate();
        this.pg.commit();
    }

    public void close() throws SQLException {
        this.pg.close();
    }
}
