package dk.ku.di.dms.vms.extensions.postgres.checkpointing;

public record CheckpointWrite(long tid, String value) {}
