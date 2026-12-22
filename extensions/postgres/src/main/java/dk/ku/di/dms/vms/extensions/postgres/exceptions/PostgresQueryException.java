package dk.ku.di.dms.vms.extensions.postgres.exceptions;

// This exception is thrown when catching SQLExceptions from querying, to allow unchecked exceptions
public final class PostgresQueryException extends RuntimeException {
    public PostgresQueryException(String message, Throwable cause) {
        super(message, cause);
    }
}
