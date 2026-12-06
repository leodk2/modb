package dk.ku.di.dms.vms.extensions.postgres;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.*;

public final class PostgresClient implements IDatabaseClient {
    private final Connection pg;

    public PostgresClient(String cnnString, Properties pgProperties) {
        try {
            this.pg = DriverManager.getConnection(cnnString, pgProperties);
            this.pg.setAutoCommit(false);
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }

    }

    public <T> boolean createTable(Class<T> clazz) throws SQLException {
        var table = PostgresTable.build(clazz);
        var metadata = this.pg.getMetaData();
        var tables = metadata.getTables(null, null, null, new String[]{"TABLE"});
        while (tables.next()) {
            var name = tables.getString("TABLE_NAME");
            if (Objects.equals(name, table.getName())) {
                // We should also check if the columns match
                // and fail if this is the case
                return false;
            }
        }

        try(var ps = this.pg.prepareStatement(createTableQuery(table))){
            ps.execute();
            this.pg.endRequest();
            this.pg.commit();
        } catch (SQLException e) {
            this.pg.rollback();
            return false;
        }
        return true;

    }

    public void helloWorld() throws SQLException {
        // TODO: Try to use a connection pool
        String sql = "INSERT INTO books (title, year) VALUES (?, ?)";
        try (var stmt = this.pg.prepareStatement(sql)) {
            stmt.setString(1, "Designing Data-Intensive Applications");
            stmt.setInt(2, 2017);
            stmt.executeUpdate();
        }
        this.pg.commit();
    }

    public void close() throws SQLException {
        this.pg.close();
    }

    public static <T> String createTableQuery(PostgresTable table) throws RuntimeException {
        StringBuilder builder = new StringBuilder();

        builder.append("CREATE TABLE ").append(table.getName()).append("(\n");

        builder.append(createTableFieldsString(table.getFields())).append((",\n"));

        builder.append(createPrimaryKey(table.getPrimaryIndex())).append(");\n");
        builder.append(createSecondaryIndices(table.getSecondaryIndices(),table.getName()));

        return builder.toString();
    }

    public static String createTableFieldsString(LinkedHashSet<PostgresField> fields) {
        var builder = new StringBuilder();

        if (fields.isEmpty()) {
            throw new IllegalStateException("The set of fields cannot be empty");
        }

        builder.append(fields.getFirst().getName()).append(" ").append(fields.getFirst().getType());
        for (var field : fields.stream().toList().subList(1, fields.size())) {
            builder.append(",\n").append(field.getName()).append(" ").append(field.getType());
        }
        return builder.toString();
    }

    public static String createPrimaryKey(PostgresPrimaryIndex primaryIndex) {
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

    public static String createSecondaryIndices(Map<String, PostgresSecondaryIndex> secondaryIndexMap, String tableName) {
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
}
