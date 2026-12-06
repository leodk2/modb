package dk.ku.di.dms.vms.extensions.postgres;

import dk.ku.di.dms.vms.modb.api.annotations.VmsIndex;
import dk.ku.di.dms.vms.modb.api.annotations.VmsTable;
import lombok.Getter;
import lombok.Setter;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.GeneratedValue;
import javax.persistence.Id;
import java.util.*;

@Getter
@Setter
public class PostgresTable {
    private final String name;
    private PostgresPrimaryIndex primaryIndex;
    private Map<String, PostgresSecondaryIndex> secondaryIndices;
    private LinkedHashSet<PostgresField> fields;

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
        var vmsTableAnnotation = clazz.getAnnotation(VmsTable.class);
        if (!(clazz.isAnnotationPresent(Entity.class) && vmsTableAnnotation != null)) {
            throw new RuntimeException("Class must have Entity and VmsTable annotations");
        }
        var table = new PostgresTable(vmsTableAnnotation.name());
        // we assume that all column fields are public and not private
        for (var field : Arrays.stream(clazz.getFields()).filter(f ->
                f.isAnnotationPresent(Column.class)
                        || f.isAnnotationPresent(Id.class)
        ).toList()) {
            String typeName = POSTGRES_TYPES.get(field.getType());

            if (typeName == null)
                throw new RuntimeException(STR."Type for field: \{field.getName()} is not supported");
            var postgresField = new PostgresField(field.getName(), typeName, field.isAnnotationPresent(GeneratedValue.class));
            table.addFieldToFieldSet(postgresField);

            if (field.isAnnotationPresent(Id.class)) {
                table.getPrimaryIndex().addFieldToPrimaryIndex(postgresField);
            }
            var secIndex = field.getAnnotation(VmsIndex.class);
            if (secIndex != null) {
                table.getSecondaryIndices()
                        .computeIfAbsent(secIndex.name()
                                , _ ->
                                        new PostgresSecondaryIndex(
                                                secIndex.name(),
                                                secIndex.unique(),
                                                secIndex.sorted()
                                        )
                        );
                var idxFields = table.getSecondaryIndices().get(secIndex.name());
                idxFields.addFieldToIndex(postgresField);
                table.getSecondaryIndices().put(secIndex.name(), idxFields);
            }
        }
        return table;
    }

    private void addFieldToFieldSet(PostgresField field){
        this.fields.add(field);
    }

    private PostgresTable(String name) {
        this.name = name;
        this.secondaryIndices = new HashMap<>();
        this.primaryIndex = new PostgresPrimaryIndex();
        this.fields = new LinkedHashSet<>();
    }
}
