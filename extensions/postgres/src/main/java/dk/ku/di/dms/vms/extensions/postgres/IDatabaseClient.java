package dk.ku.di.dms.vms.extensions.postgres;

import dk.ku.di.dms.vms.modb.definition.Table;

import java.sql.SQLException;

public interface IDatabaseClient {
  <T> boolean createTable(Table table) throws SQLException;
}
