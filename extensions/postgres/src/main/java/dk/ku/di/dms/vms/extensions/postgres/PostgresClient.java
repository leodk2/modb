package dk.ku.di.dms.vms.extensions.postgres;

import com.zaxxer.hikari.HikariDataSource;
import dk.ku.di.dms.vms.extensions.postgres.checkpointing.CheckpointedTableResult;
import dk.ku.di.dms.vms.extensions.postgres.checkpointing.ICheckpointClient;
import dk.ku.di.dms.vms.extensions.postgres.checkpointing.PostgresDataSource;
import dk.ku.di.dms.vms.extensions.postgres.exceptions.PostgresQueryException;
import dk.ku.di.dms.vms.extensions.postgres.generation.PostgresSqlBuilder;
import dk.ku.di.dms.vms.extensions.postgres.generation.PostgresTable;
import dk.ku.di.dms.vms.modb.api.query.statement.SelectStatement;
import dk.ku.di.dms.vms.modb.definition.Table;
import dk.ku.di.dms.vms.modb.definition.key.IKey;
import dk.ku.di.dms.vms.modb.transaction.internal.Entry;
import dk.ku.di.dms.vms.modb.transaction.internal.OperationSetOfKey;
import dk.ku.di.dms.vms.modb.transaction.multiversion.TransactionWrite;
import dk.ku.di.dms.vms.modb.transaction.multiversion.WriteType;
import dk.ku.di.dms.vms.modb.transaction.multiversion.index.PrimaryIndex;
import jdk.jshell.spi.ExecutionControl;
import kotlin.NotImplementedError;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.sql.*;
import java.util.*;
import java.util.Date;

import static java.lang.System.Logger.Level.*;

public final class PostgresClient implements IDatabaseClient, ICheckpointClient {

  private static final System.Logger LOGGER = System.getLogger(PostgresClient.class.getName());

  private final HikariDataSource dataSource;

  public PostgresClient(String cnnString, Properties pgProperties) {
    this(cnnString, pgProperties, 10);
  }

  public PostgresClient(String cnnString, Properties pgProperties, int poolSize) {
    dataSource = PostgresDataSource.createPooled(cnnString, pgProperties, poolSize);
  }

  // Maybe a better status message would be better here?
  public <T> boolean createTable(Class<T> clazz) throws SQLException {
    try (var conn = this.dataSource.getConnection()) {
      var table = PostgresTable.build(clazz);
      var metadata = conn.getMetaData();
      var tables = metadata.getTables(null, null, null, new String[] { "TABLE" });
      while (tables.next()) {
        var name = tables.getString("TABLE_NAME");
        if (Objects.equals(name, table.getName())) {
          // We should also check if the columns match
          // and fail if this is the case
          return false;
        }
      }

      try (var ps = conn.prepareStatement(table.createTableSqlStatement())) {
        ps.execute();
        conn.endRequest();
        conn.commit();
      } catch (SQLException e) {
        conn.rollback();
        return false;
      }
      return true;
    }
  }

  // This method assumes that paramValues comes in the same order as named parameters in the query
  @Override
  public List<Object[]> executeSelect(String query, List<Object> paramValues) {
    LOGGER.log(INFO, "Executing query");
    List<Object[]> result = new ArrayList<>();
    query = replaceNamedParams(query);
    try(var conn = dataSource.getConnection()) {
      try(var ps = conn.prepareStatement(query)) {
        for (int i = 0; i < paramValues.size(); i++) {
          ps.setObject(i + 1, paramValues.get(i));
        }
        ResultSet rs = ps.executeQuery();
        result = getResultsFromQueryResult(rs);
      }
    }
    catch (SQLException e) {
      LOGGER.log(ERROR, "Exception occurred when executing select statement.", e);
      throw new PostgresQueryException("Select failed (SQLState " + e.getSQLState() + ")", e);
    }
    return  result;
  }

  // Replaces all named parameters (etc. :sellerId) with '?'
  // TODO: Note that this method has a weakness:
  //  if there are words inside Postgres strings that start with ':' they will be replaced
  private static String replaceNamedParams(String sql) {
    // using a negative look behind  in the regex to ensure no two colons in a row is matched.
    // To prevent Postgres type casts, like etc. col::Text.
    String regex = "(?<!:):\\w+";
    String replacement = "?";
    return sql.replaceAll(regex, replacement);
  }

  private static List<Object[]> getResultsFromQueryResult(ResultSet rs) throws SQLException {
    List<Object[]> result = new ArrayList<>();
    int nCols = rs.getMetaData().getColumnCount();
    while (rs.next()) {
      Object[] row = new Object[nCols];
      for (int i = 0; i < nCols; i++) {
        row[i] = rs.getObject(i + 1);
      }
      result.add(row);
    }
    return result;
  }

  public void close() throws SQLException {
    // In general datasources do not have a close method
    this.dataSource.close();
  }

  /**
   * Writes the whole batch in one transaction.
   * 
   * @param tables
   *               collection of tables to be checkpointed
   * @param maxTid
   *               maxTid to be checkpointed
   */
  @Override
  public void checkpoint(Collection<Table> tables, long maxTid) throws SQLException {
    List<CheckpointedTableResult> results = new ArrayList<>();

    // this try-with-resources automatically closes conn and ps
    // conn is retrieved from pool and returned when closed
    try (Connection conn = this.dataSource.getConnection()) {
      conn.beginRequest();
      for (Table table : tables) {
        // TODO cache prepared statements in catalog or Table
        var insert_statement = PostgresSqlBuilder.createInsertStatement(table, maxTid);
        // TODO create delete prepared statement
        try (PreparedStatement ps = conn.prepareStatement(insert_statement)) {
          // LOGGER.log(DEBUG, "Checkpointing table "+table.getName());
          int numRecords = checkpointTable(maxTid, table, ps, results);
          if (numRecords > 0) {
            LOGGER.log(INFO, numRecords + " record(s) persisted to table " + table.getName());
          } else {
            LOGGER.log(INFO, "No records have been flushed to table " + table.getName());
          }
          // defer commit until all batches have been added to the transaction
          ps.executeBatch();
        } catch (SQLException | IllegalStateException | ClassCastException ex) {
          LOGGER.log(ERROR, "Checkpoint commit failed. Rolling back.", ex);
          conn.rollback();
          conn.endRequest();
          throw ex;
        }
      }
      conn.commit();
      conn.endRequest();
      for (CheckpointedTableResult result : results) {
        for (int i = 0; i < result.keys().size(); i++) {
          IKey key = result.keys().get(i);
          Entry<Long, TransactionWrite> entry = result.entries().get(i);
          OperationSetOfKey opSet = result.index().getUpdatesPerKeyMap().get(key);
          opSet.removeChildren(entry);
          if (opSet.peak() == entry)
            result.index().getKeysToFlush().remove(key);
        }
      }
    }
  }

  private int checkpointTable(long maxTid,
      Table table,
      PreparedStatement ps,
      List<CheckpointedTableResult> results) throws SQLException {
    PrimaryIndex index = table.primaryKeyIndex();

    if (index.getKeysToFlush().isEmpty() || index.getUpdatesPerKeyMap().isEmpty())
      return 0;

    List<IKey> keys = new ArrayList<>();
    List<Entry<Long, TransactionWrite>> entries = new ArrayList<>();

    for (IKey key : index.getKeysToFlush()) {
      OperationSetOfKey opSet = index.getUpdatesPerKeyMap().get(key);
      if (opSet == null)
        throw new IllegalStateException("No operation set for key " + key);

      Entry<Long, TransactionWrite> entry = opSet.floorEntry(maxTid);
      if (entry == null)
        continue;

      keys.add(key);
      entries.add(entry);

      Object[] record = entry.val().record;
      long tid = entry.key();
      if (entry.val.type == WriteType.DELETE) {
        // TODO HANDLE DELETES
        // Ideally we would want call a different method for deletes (i.e. not checkpointTable)
        // and use a different prepared statement.
        // As it is now, we would have to pass two prepared statements
        // For now, just stub out the delete operation
        this.handleDelete();
      } else {
        this.handleUpsert(table, record, ps);
      }
    }
    results.add(new CheckpointedTableResult(index, keys, entries));
    return keys.size();
  }

  private void handleDelete() {
    return;
  }

  private void handleUpsert(Table table, Object[] record, PreparedStatement ps) throws SQLException {
    if (record.length != table.schema().columnNames().length) {
      throw new IllegalStateException(
          "Record has size " + record.length + " but table " +
              table.getName() + "has size " + table.schema().columnNames().length);
    }

    for (int i = 0; i < record.length; i++) {
      var value = record[i];
      var datatype = table.schema().columnDataTypes()[i];
      // We need to case this based on the type of the field
      // maybe there is a better way?
      // Maybe it should be somewhere else?
      switch (datatype) {
        case BOOL -> {
          ps.setBoolean(i + 1, (Boolean) value);
        }
        // How should we handle values > 2^32?
        case INT, LONG -> {
          ps.setInt(i + 1, (int) value);
        }
        case ENUM -> {
          switch (value) {
            case null -> ps.setNull(i + 1, Types.INTEGER);
            case Enum<?> e -> ps.setInt(i + 1, e.ordinal());
            default -> throw new IllegalStateException(
                "Expected enum for column " + table.schema().columnName(i) + ", got " + value.getClass());
          }
        }
        case CHAR, STRING -> {
          ps.setString(i + 1, value.toString());
        }
        case FLOAT -> {
          ps.setFloat(i + 1, (float) value);
        }
        case DOUBLE -> {
          ps.setDouble(i + 1, (double) value);
        }
        case DATE -> {
          var date = (Date) value;
          ps.setTimestamp(i + 1, new Timestamp(date.getTime()));
        }
        case STRING_ARRAY, FLOAT_ARRAY, INT_ARRAY, COMPLEX -> {
          throw new RuntimeException("Type not supported");
        }
        default -> throw new RuntimeException("Type not supported");
      }
    }
    ps.addBatch();
  }

}
