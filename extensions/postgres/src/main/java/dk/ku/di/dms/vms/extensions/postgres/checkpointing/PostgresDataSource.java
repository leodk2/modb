package dk.ku.di.dms.vms.extensions.postgres.checkpointing;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import org.postgresql.ds.PGSimpleDataSource;

import javax.sql.DataSource;
import java.util.Properties;

public final class PostgresDataSource {
    public static DataSource create(String cnnString, Properties properties) {
        PGSimpleDataSource ds = new PGSimpleDataSource();
        ds.setURL(cnnString);
        ds.setUser(properties.getProperty("user"));
        ds.setPassword(properties.getProperty("password"));
        ds.setReWriteBatchedInserts(true); // batch inserts rewritten to one SQL insert instead of one per element in batch
        return ds;
    }

    public static DataSource createPooled(String cnnStr, Properties properties) {
        HikariConfig cfg = new HikariConfig();
        cfg.setJdbcUrl(cnnStr);
        cfg.setUsername(properties.getProperty("user"));
        cfg.setPassword(properties.getProperty("password"));
        cfg.setAutoCommit(false);
        cfg.setMaximumPoolSize(2); // TODO: Choose pool size
        cfg.addDataSourceProperty("reWriteBatchedInserts", "true"); // batch inserts rewritten to one SQL insert instead of one per element in batch

        return new HikariDataSource(cfg);    // close() it on shutdown
    }
}

