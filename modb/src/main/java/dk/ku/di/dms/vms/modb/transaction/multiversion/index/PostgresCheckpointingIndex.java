package dk.ku.di.dms.vms.modb.transaction.multiversion.index;

import dk.ku.di.dms.vms.extensions.postgres.checkpointing.ICheckpointClient;
import dk.ku.di.dms.vms.extensions.postgres.checkpointing.PostgresCheckpointClient;
import dk.ku.di.dms.vms.modb.definition.key.IKey;
import dk.ku.di.dms.vms.modb.index.interfaces.ReadWriteIndex;
import dk.ku.di.dms.vms.modb.transaction.internal.Entry;
import dk.ku.di.dms.vms.modb.transaction.internal.OperationSetOfKey;
import dk.ku.di.dms.vms.modb.transaction.multiversion.IPrimaryKeyGenerator;
import dk.ku.di.dms.vms.modb.transaction.multiversion.TransactionWrite;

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
        if(this.keysToFlush.isEmpty() || this.updatesPerKeyMap.isEmpty()) return 0;
        return writeCheckpoint(maxTid);
    }

    private int writeCheckpoint(long maxTid) {
        int numRecords = 0;
        // TODO: Use a lock and/or connection pool?
        // TODO: Use transaction and batch
        // TODO: use INSERT ... ON CONFLICT DO UPDATE
        for (IKey key : this.keysToFlush) {
            OperationSetOfKey operationSetOfKey = this.updatesPerKeyMap.get(key);
            if (operationSetOfKey == null) {
                throw new RuntimeException("Error on retrieving operation set for key " + key);
            }
            Entry<Long, TransactionWrite> entry = operationSetOfKey.floorEntry(maxTid);
            if (entry == null) continue;
            long tid = entry.key();
            String value = entry.val().record[0].toString();
            writeCheckpoint(tid, value);
            operationSetOfKey.removeChildren(entry);
            // is the head?
            if (operationSetOfKey.peak() == entry) {
                this.keysToFlush.remove(key);
                // this.updatesPerKeyMap.remove(key);
            }
            numRecords++;
        }
        return numRecords;
    }

    private void writeCheckpoint(long tid, String value) {
        try {
            ICheckpointClient pgClient = getPgClient();
            try {
                pgClient.writeCheckpoint(tid, value);
            }
            finally {
                pgClient.close();
            }
            LOGGER.log(System.Logger.Level.INFO, "Successful Postgres checkpoint");
        }
        catch (SQLException ex) {
            LOGGER.log(System.Logger.Level.ERROR, "Postgres checkpoint failed", ex);
        }
    }

    private ICheckpointClient getPgClient() {
        var props = new Properties();
        props.setProperty("user", "daniel");
        props.setProperty("password", "1234");
        return new PostgresCheckpointClient("jdbc:postgresql://localhost:5432/testdb", props);
    }

}
