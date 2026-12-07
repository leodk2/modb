package dk.ku.di.dms.vms.extensions.postgres.checkpointing;

import org.postgresql.ds.PGSimpleDataSource;

import javax.sql.DataSource;

public final class PostgresDataSource {
    public static DataSource create(String cnnString, String user, String password) {
        // TODO: Use pooled connection (Hikari)
        PGSimpleDataSource ds = new PGSimpleDataSource();
        ds.setURL(cnnString);
        ds.setUser(user);
        ds.setPassword(password);
        ds.setReWriteBatchedInserts(true); // batch inserts rewritten to one SQL insert instead of one per element in batch
        return ds;
    }
}

