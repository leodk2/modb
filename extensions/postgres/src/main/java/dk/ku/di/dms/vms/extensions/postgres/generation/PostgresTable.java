package dk.ku.di.dms.vms.extensions.postgres.generation;

import dk.ku.di.dms.vms.extensions.postgres.index.PostgresPrimaryIndex;
import dk.ku.di.dms.vms.modb.api.annotations.VmsIndex;
import dk.ku.di.dms.vms.modb.api.annotations.VmsTable;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.Setter;

import javax.persistence.Column;
import javax.persistence.GeneratedValue;
import javax.persistence.Id;
import java.lang.reflect.Field;
import java.util.*;
import java.util.Date;
@Getter
@Setter
public class PostgresTable {
    private final String name;
    private PostgresPrimaryIndex primaryIndex;
    private Map<String, PostgresSecondaryIndex> secondaryIndices;
    private LinkedHashSet<PostgresField> fields;
    @Getter(AccessLevel.NONE)
    @Setter(AccessLevel.NONE)
    private PostgresSqlBuilder sqlBuilder;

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
            // TODO change to date/datetime in pg
            Map.entry(Date.class, "timestamp")
    );

    public static <T> PostgresTable build(Class<T> clazz) {
        var vmsTableAnnotation = clazz.getAnnotation(VmsTable.class);
        if (vmsTableAnnotation == null) {
            throw new RuntimeException("Class must have VmsTable annotations");
        }
        var fields = new LinkedHashSet<PostgresField>();
        var secondaryIndices = new HashMap<String, PostgresSecondaryIndex>();
        var primaryKey = new PostgresPrimaryIndex();

        // we assume that all column fields are public and not private
        for (var field : Arrays.stream(clazz.getFields()).filter(f ->
                f.isAnnotationPresent(Column.class)
                        || f.isAnnotationPresent(Id.class)
        ).toList()) {

            // Need a way to handle primary keys defined as a complex type
            // The way to do it could be to just create columns corresponding to the complex type
            // by complex I mean every class that is not a primitive
            // this includes enums, though they could just be mapped to an integer value as below
            String typeName;
            if (field.getType().isEnum()){
               typeName = POSTGRES_TYPES.get(int.class);
            }
            else{
                typeName = POSTGRES_TYPES.get(field.getType());
            }

            if (typeName == null)
                throw new RuntimeException("Type: " + field.getType().getName() + " for field: " + field.getName() + " in entity "+ clazz.getName()+" is not supported");
            var postgresField = new PostgresField(field.getName(), typeName, isGenerated(field));
            fields.addLast(postgresField);

            if (field.isAnnotationPresent(Id.class)) {
                if (postgresField.isGenerated() && primaryKey.getFields().stream().anyMatch(PostgresField::isGenerated)) {
                    // This is an assumption based on the usage of the @GENERATED annotation
                    throw new RuntimeException("A class with a GENERATED field can only have one field in its key");
                }
                primaryKey.addFieldToPrimaryIndex(postgresField);
            }


            VmsIndex secIndex = field.getAnnotation(VmsIndex.class);
            if (secIndex != null) {
                secondaryIndices
                        .computeIfAbsent(secIndex.name()
                                , _ ->
                                        new PostgresSecondaryIndex(
                                                secIndex.name(),
                                                secIndex.unique(),
                                                // I assume that we can only sort in ascending order
                                                // We could in theory support both ascending and descending orderings
                                                // but that would require changes to the VMS SDK
                                                // which I don't want to do right now
                                                secIndex.sorted() ? SortingStrategy.ASCENDING : SortingStrategy.UNORDERED

                                        )
                        );
                secondaryIndices.get(secIndex.name()).addFieldToIndex(postgresField);
            }
        }

        return new PostgresTable(vmsTableAnnotation.name(), secondaryIndices, primaryKey, fields);
    }

    private static boolean isGenerated(Field field) {
        var generated = field.isAnnotationPresent(GeneratedValue.class);
        if (generated && !(field.getType() == int.class || field.getType() == long.class)) {
            // Non-integer generated values are undefined
            throw new RuntimeException("Cannot generate a non-integer class");
        }
        return generated;
    }

    private PostgresTable(String name, Map<String, PostgresSecondaryIndex> secondaryIndices, PostgresPrimaryIndex primaryIndex, LinkedHashSet<PostgresField> fields) {
        this.name = name;
        this.secondaryIndices = secondaryIndices;
        this.primaryIndex = primaryIndex;
        this.fields = fields;
        this.sqlBuilder = new PostgresSqlBuilder();
    }

    public String createTableSqlStatement() {
        return this.sqlBuilder.createTableQuery(this);
    }
}
