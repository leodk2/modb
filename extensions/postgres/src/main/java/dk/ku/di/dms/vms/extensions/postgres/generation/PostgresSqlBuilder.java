package dk.ku.di.dms.vms.extensions.postgres.generation;

import dk.ku.di.dms.vms.extensions.postgres.index.PostgresPrimaryIndex;
import dk.ku.di.dms.vms.modb.definition.Table;
import dk.ku.di.dms.vms.modb.transaction.multiversion.TransactionWrite;

import java.util.*;

import static java.lang.System.Logger.Level.INFO;

public class PostgresSqlBuilder {

  private static final System.Logger LOGGER = System.getLogger(PostgresSqlBuilder.class.getName());

  public static String createDeleteStatement(TransactionWrite writeOp) {
    // var record
    return "";
  }

  /**
   * Creates a new Insert statement
   *
   * @param table
   *               The {@link Table} that is being checkpointed
   * @param maxTid
   *               The upper bounded transaction id to be committed
   * @apiNote
   *          TODO We should create the Prepared Statement once and store in the
   *          catalog or something, to increase performance
   */
  public static String createInsertStatement(Table table, long maxTid) {
    try {
      LOGGER.log(INFO, "CREATING INSERT STATEMENT FOR " + table.getName());
    } catch (NullPointerException e) {
      LOGGER.log(System.Logger.Level.ERROR, "TRIED TO CHECKPOINT TABLE WITH NO NAME");
      throw e;
    }
    StringBuilder base = new StringBuilder("INSERT INTO " + table.name + " (");
    List<String> columnNames = Arrays.stream(table.schema().columnNames()).toList();
    StringBuilder onConflictBuilder = new StringBuilder("ON CONFLICT (");

    if (columnNames.isEmpty()) {
      throw new RuntimeException("Cannot checkpoint a table with zero columns");
    }

    LOGGER.log(INFO,
        "Table " + table.getName() +
            "has primary key of size " + table.schema().getPrimaryKeyColumns().length);
    // Create the conflict definition
    if (table.schema().getPrimaryKeyColumns().length == 1) {
      onConflictBuilder.append(columnNames.get(table.schema().getPrimaryKeyColumns()[0]));

    } else {
      onConflictBuilder.append(columnNames.get(table.schema().getPrimaryKeyColumns()[0]));
      for (int i = 1; i < table.schema().getPrimaryKeyColumns().length; i++) {
        int pkIdx = table.schema().getPrimaryKeyColumns()[i];
        onConflictBuilder.append(",").append(columnNames.get(pkIdx));
      }
    }

    onConflictBuilder.append(") DO UPDATE SET ");

    if (columnNames.size() == 1) {
      base.append(columnNames.getFirst()).append(") VALUES (?) ");
      onConflictBuilder.append(columnNames.getFirst()).append("= EXCLUDED.").append(columnNames.getFirst());
    } else {
      var valuesBase = new StringBuilder("(");
      base.append(columnNames.getFirst());
      valuesBase.append("?");
      onConflictBuilder.append(columnNames.getFirst()).append(" = EXCLUDED.").append(columnNames.getFirst());
      // Hack for getting a pseudo final object
      for (var ref = new Object() {
        int i = 1;
      };ref.i < columnNames.size(); ref.i++) {
        var n = columnNames.get(ref.i);
        base.append(",").append(n);
        valuesBase.append(",?");
        // Skip updating field if field is part of primary key
        if (Arrays.stream(table.schema().getPrimaryKeyColumns()).anyMatch(num -> num != ref.i))
          onConflictBuilder.append(",\n").append(n).append(" = EXCLUDED.").append(n);
      }
      base.append(")");
      valuesBase.append(") ");
      base.append(" VALUES ").append(valuesBase).append("\n").append(onConflictBuilder).append(";");
    }

    return base.toString();
  }

  public String createPrimaryKey(PostgresPrimaryIndex primaryIndex) {
    if (primaryIndex.getFields().isEmpty()) {
      throw new IllegalStateException("Primary index cannot be empty");
    }
    var fields = primaryIndex.getFields().stream().toList();
    var builder = new StringBuilder();

    builder.append("PRIMARY KEY (");
    builder.append(fields.getFirst().getName());
    for (var field : fields.subList(1, fields.size())) {
      builder.append(",").append(field.getName());
    }
    builder.append(")");
    return builder.toString();
  }

  public String createSecondaryIndices(Map<String, PostgresSecondaryIndex> secondaryIndexMap, String tableName) {
    List<String> secIdxStatements = new ArrayList<>();
    for (var idxEntry : secondaryIndexMap.entrySet()) {
      StringBuilder builder = new StringBuilder();
      var idx = idxEntry.getValue();
      builder.append("CREATE");
      if (idx.isUnique()) {
        builder.append(" UNIQUE");
      }
      builder.append(" INDEX ").append(idx.getName())
          .append(" ON ").append(tableName);
      if (!idx.getIndexFields().isEmpty()) {
        builder.append("(").append(idx.getIndexFields().getFirst().getName());
        for (var field : idx.getIndexFields().stream().skip(1).toList()) {
          builder.append(",").append(field.getName());
        }
        builder.append(");");
      }
      secIdxStatements.add(builder.toString());
    }
    return secIdxStatements.stream().reduce((str1, str2) -> str1 + "\n" + str2). // This is ugly af
        orElse("");
  }

  public String createTableFieldsString(LinkedHashSet<PostgresField> fields) {
    var builder = new StringBuilder();

    if (fields.isEmpty()) {
      throw new IllegalStateException("The set of fields cannot be empty");
    }

    builder.append(fields.getFirst().getName()).append(" ").append(fields.getFirst().getType());
    if (fields.getFirst().isGenerated()) {
      builder.append(" ").append("GENERATED ALWAYS AS IDENTITY");
    }
    for (var field : fields.stream().toList().subList(1, fields.size())) {
      builder.append(",\n").append(field.getName()).append(" ").append(field.getType());
      if (field.isGenerated()) {
        builder.append(" ").append("GENERATED ALWAYS AS IDENTITY");
      }
    }
    return builder.toString();
  }

  public <T> String createTableQuery(PostgresTable table) throws RuntimeException {
    StringBuilder builder = new StringBuilder();

    builder.append("CREATE TABLE ").append(table.getName()).append("(\n");

    builder.append(createTableFieldsString(table.getFields())).append((",\n"));

    builder.append(createPrimaryKey(table.getPrimaryIndex())).append(");\n");
    builder.append(createSecondaryIndices(table.getSecondaryIndices(), table.getName()));

    return builder.toString();
  }
}
