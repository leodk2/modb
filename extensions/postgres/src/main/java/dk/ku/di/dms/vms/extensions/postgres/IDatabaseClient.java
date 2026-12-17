package dk.ku.di.dms.vms.extensions.postgres;

import java.sql.SQLException;
import java.util.List;
import java.util.Map;

public interface IDatabaseClient {
  <T> boolean createTable(Class<T> clazz) throws SQLException;
  List<Object[]> executeSelect(String query, Map<String, Object> params);
}
