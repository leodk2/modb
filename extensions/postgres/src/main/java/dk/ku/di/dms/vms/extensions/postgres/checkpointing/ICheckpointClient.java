package dk.ku.di.dms.vms.extensions.postgres.checkpointing;

import java.sql.SQLException;

public interface ICheckpointClient {
    void writeCheckpoint(long tid, String value) throws SQLException;
    void close() throws SQLException;
}
