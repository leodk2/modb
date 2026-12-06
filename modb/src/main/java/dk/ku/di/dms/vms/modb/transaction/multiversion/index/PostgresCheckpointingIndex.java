package dk.ku.di.dms.vms.modb.transaction.multiversion.index;

import dk.ku.di.dms.vms.modb.definition.key.IKey;
import dk.ku.di.dms.vms.modb.index.interfaces.ReadWriteIndex;
import dk.ku.di.dms.vms.modb.transaction.multiversion.IPrimaryKeyGenerator;
import dk.ku.di.dms.vms.extensions.postgres.PostgresClient;
import org.slf4j.event.Level;

import java.sql.SQLException;
import java.util.Properties;

public class PostgresCheckpointingIndex extends PrimaryIndex {

    private static final System.Logger LOGGER = System.getLogger(PrimaryIndex.class.getName());

    public static PostgresCheckpointingIndex build(ReadWriteIndex<IKey> primaryKeyIndex, IPrimaryKeyGenerator<?> primaryKeyGenerator, boolean sorted){
        return new PostgresCheckpointingIndex(primaryKeyIndex, primaryKeyGenerator, sorted);
    }

    private PostgresCheckpointingIndex(ReadWriteIndex<IKey> rawIndex, IPrimaryKeyGenerator<?> primaryKeyGenerator, boolean sorted) {
        super(rawIndex, primaryKeyGenerator, sorted);
    }

    @Override
    public int checkpoint(long maxTid) {
        LOGGER.log(System.Logger.Level.INFO, "##### CHECKPOINT #####");
        try {
            var props = new Properties();
            props.setProperty("user", "daniel");
            props.setProperty("password", "1234");
            PostgresClient pgClient = new PostgresClient("jdbc:postgresql://localhost:5432/testdb", props);
            try {
                pgClient.helloWorld();
            } finally {
                pgClient.close();
            }
            LOGGER.log(System.Logger.Level.INFO, "Successful connection");
        }
        catch (Exception ex) {
            LOGGER.log(System.Logger.Level.ERROR, "Postgres checkpoint failed", ex);
        }
        return super.checkpoint(maxTid);
    }
}
