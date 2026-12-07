package dk.ku.di.dms.vms.extensions.postgres.checkpointing;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import org.postgresql.ds.PGSimpleDataSource;

import javax.sql.DataSource;

public final class PostgresDataSource {
    public static DataSource create(String cnnString, String user, String password) {
        PGSimpleDataSource ds = new PGSimpleDataSource();
        ds.setURL(cnnString);
        ds.setUser(user);
        ds.setPassword(password);
        ds.setReWriteBatchedInserts(true); // batch inserts rewritten to one SQL insert instead of one per element in batch
        return ds;
    }

    public static DataSource createPooled(String cnnStr, String user, String password) {
        HikariConfig cfg = new HikariConfig();
        cfg.setJdbcUrl(cnnStr);
        cfg.setUsername(user);
        cfg.setPassword(password);
        cfg.setAutoCommit(false);
        cfg.setMaximumPoolSize(2); // TODO: Choose pool size
        cfg.addDataSourceProperty("reWriteBatchedInserts", "true"); // batch inserts rewritten to one SQL insert instead of one per element in batch
        return new HikariDataSource(cfg);    // close() it on shutdown
    }
}

