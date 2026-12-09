package dk.ku.di.dms.vms.extensions.postgres.generation;

import dk.ku.di.dms.vms.extensions.postgres.index.PostgresPrimaryIndex;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

public class PostgresSqlBuilder {
    public <T> String createTableQuery(PostgresTable table) throws RuntimeException {
        StringBuilder builder = new StringBuilder();

        builder.append("CREATE TABLE ").append(table.getName()).append("(\n");

        builder.append(createTableFieldsString(table.getFields())).append((",\n"));

        builder.append(createPrimaryKey(table.getPrimaryIndex())).append(");\n");
        builder.append(createSecondaryIndices(table.getSecondaryIndices(), table.getName()));

        return builder.toString();
    }

    public String createTableFieldsString(LinkedHashSet<PostgresField> fields) {
        var builder = new StringBuilder();

        if (fields.isEmpty()) {
            throw new IllegalStateException("The set of fields cannot be empty");
        }

        builder.append(fields.getFirst().getName()).append(" ").append(fields.getFirst().getType());
        if (fields.getFirst().isGenerated()){
            builder.append(" ").append("GENERATED ALWAYS AS IDENTITY");
        }
        for (var field : fields.stream().toList().subList(1, fields.size())) {
            builder.append(",\n").append(field.getName()).append(" ").append(field.getType());
            if (field.isGenerated()){
                builder.append(" ").append("GENERATED ALWAYS AS IDENTITY");
            }
        }
        return builder.toString();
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
}
