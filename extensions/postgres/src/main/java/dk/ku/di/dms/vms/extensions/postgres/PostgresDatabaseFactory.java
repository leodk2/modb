package dk.ku.di.dms.vms.extensions.postgres;

import dk.ku.di.dms.vms.extensions.postgres.transaction.PostgresTransactionManager;
import dk.ku.di.dms.vms.modb.common.transaction.ITransactionManager;
import dk.ku.di.dms.vms.modb.definition.Table;
import dk.ku.di.dms.vms.modb.transaction.OperationalAPI;
import dk.ku.di.dms.vms.modb.transaction.TransactionManager;
import dk.ku.di.dms.vms.sdk.embed.client.IDatabaseFactory;

import java.sql.SQLException;
import java.util.Collection;
import java.util.Map;
import java.util.Properties;

public class PostgresDatabaseFactory implements IDatabaseFactory {
  private static System.Logger LOGGER = System.getLogger(PostgresDatabaseFactory.class.getName());
  private String cnnStr;
  private Properties postgresProperties;

  // Singleton reference to transactionmanager
  private PostgresTransactionManager pgtm;
  private PostgresClient pgClient;

  public PostgresDatabaseFactory(String cnnStr, Properties postgresProperties) {
    this.cnnStr = cnnStr;
    this.postgresProperties = postgresProperties;
    this.pgClient = new PostgresClient(this.cnnStr, this.postgresProperties);
  }

  public <T> void buildTables(Collection<Table> tables) {
    // TODO this should use the MODB table definitions instead of
    for (var table : tables) {
      try {
        var status = pgClient.createTable(table);
        if (!status) {
          // TODO What should be done when the table couldn't be built?
          // Should it depend on the specific status code?
          // Like, if the columns are the same, it should be fine?
          // throw new RuntimeException("Could not create table " + entity.getName());
          LOGGER.log(System.Logger.Level.ERROR, "Could not create table " + table.getName());
        }
      } catch (SQLException e) {
        LOGGER.log(System.Logger.Level.ERROR, "Could not create table " + table.getName(), e);

      }
    }

  }

  @Override
  public ITransactionManager buildTransactionManager(Map<String, Table> catalog) {
    this.buildPostgresTransactionManager(catalog);
    this.buildTables(catalog.values());
    return this.pgtm;
  }

  @Override
  public OperationalAPI buildOperationalAPI(Map<String, Table> catalog) {
    this.buildPostgresTransactionManager(catalog);
    return this.pgtm;
  }

  private void buildPostgresTransactionManager(Map<String, Table> catalog) {
    if (this.pgtm == null) {
      PostgresClient pgClient = new PostgresClient(this.cnnStr, this.postgresProperties);
      // operational API and checkpoint API
      this.pgtm = new PostgresTransactionManager(new TransactionManager(catalog), pgClient);
      ;
    }
  }
}
