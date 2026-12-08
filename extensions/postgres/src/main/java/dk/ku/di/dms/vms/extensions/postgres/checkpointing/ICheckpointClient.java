package dk.ku.di.dms.vms.extensions.postgres.checkpointing;

import java.sql.SQLException;
import java.util.List;

public interface ICheckpointClient {
    void writeCheckpoint(List<CheckpointWrite> writes) throws SQLException;
}
