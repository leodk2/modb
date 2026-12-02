package dk.ku.di.dms.vms.extensions;

import dk.ku.di.dms.vms.modb.api.annotations.VmsIndex;
import lombok.Getter;
import lombok.Setter;

import javax.persistence.Column;
import javax.persistence.GeneratedValue;
import javax.persistence.Id;
import java.util.Arrays;
import java.util.Map;
import java.util.Set;

@Getter
@Setter
public class PostgresTable {
    private PostgresPrimaryIndex primaryIndex;
    private Map<String, PostgresSecondaryIndex> secondaryIndices;
    private Set<PostgresField> fields;

    private static final Map<Class<?>, String> POSTGRES_TYPES = Map.ofEntries(
            Map.entry(int.class, "integer"),
            Map.entry(Integer.class, "integer"),
            Map.entry(long.class, "bigint"),
            Map.entry(Long.class, "bigint"),
            Map.entry(float.class, "real"),
            Map.entry(Float.class, "real"),
            Map.entry(double.class, "double precision"),
            Map.entry(Double.class, "double precision"),
            Map.entry(String.class, "text"),
            Map.entry(Boolean.class, "boolean"),
            Map.entry(boolean.class, "boolean"),
            Map.entry(java.util.Date.class, "timestamp")
    );
    public static <T> PostgresTable build(Class<T> clazz) {
        var table = new PostgresTable();
        // we assume that all column fields are public and not private
        for (var field : Arrays.stream(clazz.getFields()).filter(f -> f.isAnnotationPresent(Column.class)).toList()) {
            String typeName = POSTGRES_TYPES.get(field.getType());

            if (typeName == null)
                throw new RuntimeException(STR."Type for field: \{field.getName()} is not supported");
            var postgresField = new PostgresField(field.getName(), typeName, field.isAnnotationPresent(GeneratedValue.class));

            if (field.isAnnotationPresent(Id.class)) {
                table.getPrimaryIndex().addFieldToPrimaryIndex(postgresField);
            }
            var secIndex = field.getAnnotation(VmsIndex.class);
            if (secIndex != null) {
                table.getSecondaryIndices().computeIfAbsent(secIndex.name(), _ -> new PostgresSecondaryIndex(secIndex.name()));
                var idxFields = table.getSecondaryIndices().get(secIndex.name());
                idxFields.addFieldToIndex(postgresField);
                table.getSecondaryIndices().put(secIndex.name(), idxFields);
            }

        }
        return table;
    }

    private PostgresTable() {

    }
}
