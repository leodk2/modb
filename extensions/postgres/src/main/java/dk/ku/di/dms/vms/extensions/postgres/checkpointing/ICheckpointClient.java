package dk.ku.di.dms.vms.extensions.postgres.checkpointing;

import dk.ku.di.dms.vms.modb.definition.Table;

import java.sql.SQLException;
import java.util.Collection;
import java.util.List;

public interface ICheckpointClient {
    void checkpoint(Collection<Table> tables, long maxTid) throws SQLException;
}
