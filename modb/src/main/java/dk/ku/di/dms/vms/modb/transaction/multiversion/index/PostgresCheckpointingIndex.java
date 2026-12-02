package dk.ku.di.dms.vms.modb.transaction.multiversion.index;

import dk.ku.di.dms.vms.modb.definition.key.IKey;
import dk.ku.di.dms.vms.modb.index.interfaces.ReadWriteIndex;
import dk.ku.di.dms.vms.modb.transaction.multiversion.IPrimaryKeyGenerator;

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
        return super.checkpoint(maxTid);
    }
}
