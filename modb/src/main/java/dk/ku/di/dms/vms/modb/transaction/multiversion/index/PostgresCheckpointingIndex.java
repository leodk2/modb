package dk.ku.di.dms.vms.modb.transaction.multiversion.index;

import dk.ku.di.dms.vms.extensions.postgres.checkpointing.CheckpointWrite;
import dk.ku.di.dms.vms.extensions.postgres.checkpointing.ICheckpointClient;
import dk.ku.di.dms.vms.extensions.postgres.checkpointing.PostgresCheckpointClient;
import dk.ku.di.dms.vms.extensions.postgres.checkpointing.PostgresDataSource;
import dk.ku.di.dms.vms.modb.definition.key.IKey;
import dk.ku.di.dms.vms.modb.index.interfaces.ReadWriteIndex;
import dk.ku.di.dms.vms.modb.transaction.internal.Entry;
import dk.ku.di.dms.vms.modb.transaction.internal.OperationSetOfKey;
import dk.ku.di.dms.vms.modb.transaction.multiversion.IPrimaryKeyGenerator;
import dk.ku.di.dms.vms.modb.transaction.multiversion.TransactionWrite;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

public class PostgresCheckpointingIndex extends PrimaryIndex {

    private static final System.Logger LOGGER = System.getLogger(PrimaryIndex.class.getName());

    // TODO: These should come from config
    private static final String CNNSTR = "jdbc:postgresql://localhost:5432/testdb";
    private static final String USER = "daniel";
    private static final String PASSWORD = "1234";

    private final ICheckpointClient checkpointClient;

    public static PostgresCheckpointingIndex build(ReadWriteIndex<IKey> primaryKeyIndex, IPrimaryKeyGenerator<?> primaryKeyGenerator, boolean sorted){
        return new PostgresCheckpointingIndex(primaryKeyIndex, primaryKeyGenerator, sorted);
    }

    private PostgresCheckpointingIndex(ReadWriteIndex<IKey> rawIndex, IPrimaryKeyGenerator<?> primaryKeyGenerator, boolean sorted) {
        super(rawIndex, primaryKeyGenerator, sorted);
        this.checkpointClient = getCheckpointClient(); // TODO: Use dependency injection instead
    }

    @Override
    public int checkpoint(long maxTid) {
        LOGGER.log(System.Logger.Level.INFO, "##### CHECKPOINT #####");

        if (this.keysToFlush.isEmpty() || this.updatesPerKeyMap.isEmpty()) return 0;

        // 1. Collect
        List<IKey> keys = new ArrayList<>();
        List<Entry<Long, TransactionWrite>> entries = new ArrayList<>();
        List<CheckpointWrite> writes = new ArrayList<>();
        for (IKey key : this.keysToFlush) {
            OperationSetOfKey opSet = this.updatesPerKeyMap.get(key);
            if (opSet == null) throw new IllegalStateException("No operation set for key " + key);
            Entry<Long, TransactionWrite> entry = opSet.floorEntry(maxTid);
            if (entry == null) continue;
            keys.add(key);
            entries.add(entry);
            writes.add(toCheckpointWrite(entry));
        }
        if (writes.isEmpty()) return 0;

        // 2. Write to Postgres in one transaction. On failure, change nothing so the next checkpoint retries.
        try {
            checkpointClient.writeCheckpoint(writes);
        } catch (SQLException e) {
            LOGGER.log(System.Logger.Level.ERROR, "Postgres checkpoint failed for maxTid " + maxTid, e);
            return 0;
        }

        // 3. Commit succeeded, so drop old versions and checkpointed keys
        for (int i = 0; i < keys.size(); i++) {
            IKey key = keys.get(i);
            Entry<Long, TransactionWrite> entry = entries.get(i);
            OperationSetOfKey opSet = this.updatesPerKeyMap.get(key);
            opSet.removeChildren(entry);
            if (opSet.peak() == entry) this.keysToFlush.remove(key);
        }
        return writes.size();
    }

    private static CheckpointWrite toCheckpointWrite(Entry<Long, TransactionWrite> entry) {
        Object[] rec = entry.val().record;
        return new CheckpointWrite(entry.key(), rec.length == 0 ? null : rec[0].toString()); // using first column in mock impl
    }

    private static ICheckpointClient getCheckpointClient() {
        return new PostgresCheckpointClient(PostgresDataSource.createPooled(CNNSTR, USER, PASSWORD)); // TODO: Should the pool be closed?
    }
}



