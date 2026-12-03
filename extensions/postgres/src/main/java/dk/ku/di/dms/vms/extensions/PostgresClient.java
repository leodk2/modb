package dk.ku.di.dms.vms.extensions;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.*;
import javax.persistence.*;

public final class PostgresClient implements IDatabaseClient {
    private final Connection pg;

    public PostgresClient(String url, Properties pgProperties) {
        try {
            this.pg = DriverManager.getConnection(url, pgProperties);
            this.pg.setAutoCommit(false);
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }

    }

    public <T> boolean createTable(Class<T> clazz) throws SQLException {
        var tableName = STR."\{clazz.getSimpleName()}_table";
        var metadata = this.pg.getMetaData();
        var tables = metadata.getTables(null, null, null, new String[]{"TABLE"});
        while (tables.next()) {
            var name = tables.getString("TABLE_NAME");
            if (Objects.equals(name, tableName)) {
                // We should also check if the columns match
                return false;
            }
        }

        var statement = this.createTableQuery(clazz, tableName);

        this.pg.beginRequest();
        var stmt = this.pg.prepareStatement(statement);
        stmt.execute();
        this.pg.endRequest();
        return true;
    }

    public <T> String createTableQuery(Class<T> clazz, String tableName) throws RuntimeException {
        PostgresTable table = PostgresTable.build(clazz);

        return "";
    }

    private String createTableFieldsString(List<PostgresField> fields) {
        var builder = new StringBuilder();

        if (fields.isEmpty()) {
            throw new IllegalStateException("The set of fields cannot be empty");
        }

        builder.append(fields.getFirst().getName()).append(" ").append(fields.getFirst().getType());
        for (var field : fields) {
            builder.append(",\n").append(field.getName()).append(" ").append(field.getType());
        }
        return builder.toString();
    }

    private String createPrimaryKey(PostgresPrimaryIndex primaryIndex) {
        if (primaryIndex.getFields().isEmpty()) {
            throw new IllegalStateException("Primary index cannot be empty");
        }
        var fields = primaryIndex.getFields().stream().toList();
        var builder = new StringBuilder();

        builder.append("PRIMARY KEY(");
        builder.append(fields.getFirst().getName());
        for (var field : fields) {
            builder.append(",").append(field.getName());
        }
        return builder.toString();
    }

    private String createSecondaryIndecies(Map<String, PostgresSecondaryIndex> secondaryIndexMap) {
        // TODO create sql from this

        List<String> secIdxStatements = new ArrayList<>();
        for (var idxEntry : secondaryIndexMap.entrySet()) {
            StringBuilder builder = new StringBuilder();
            var idx = idxEntry.getValue();
            builder.append("CREATE");
            if (idx.isUnique()) {
                builder.append(" UNIQUE");
            }
            builder.append(" INDEX ").append(idx.getName())
                    .append(" ON ");
            if (idx.getIndexFields().size() > 1) {
                builder.append("(").append(idx.getIndexFields().getFirst().getName());
                for (var field : idx.getIndexFields().stream().skip(1).toList()) {
                    builder.append(field.getName()).append(",");
                }
                builder.append(");");
            }
            secIdxStatements.add(builder.toString());
        }
        return secIdxStatements.stream().reduce((str1, str2) -> STR."""
\{str1}
\{str2}"""). // This is ugly af
                orElse("");
    }
}
