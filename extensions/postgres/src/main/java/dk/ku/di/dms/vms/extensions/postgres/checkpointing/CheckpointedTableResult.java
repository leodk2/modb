package dk.ku.di.dms.vms.extensions.postgres.checkpointing;

import dk.ku.di.dms.vms.modb.definition.key.IKey;
import dk.ku.di.dms.vms.modb.transaction.internal.Entry;
import dk.ku.di.dms.vms.modb.transaction.multiversion.TransactionWrite;
import dk.ku.di.dms.vms.modb.transaction.multiversion.index.PrimaryIndex;

import java.util.List;

public record CheckpointedTableResult(
        PrimaryIndex index,
        List<IKey> keys,
        List<Entry<Long,
        TransactionWrite>> entries) {}
