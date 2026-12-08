package dk.ku.di.dms.vms.extensions.postgres;

import java.sql.SQLException;

public interface IDatabaseClient {
  <T> boolean createTable(Class<T> clazz) throws SQLException;
}
