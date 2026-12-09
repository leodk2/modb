package dk.ku.di.dms.vms.extensions.postgres.index;

import dk.ku.di.dms.vms.extensions.postgres.generation.PostgresField;
import lombok.Getter;
import lombok.Setter;

import java.util.LinkedHashSet;

@Getter
@Setter
public class PostgresPrimaryIndex {
    private LinkedHashSet<PostgresField> fields;

    public PostgresPrimaryIndex() {
        fields = new LinkedHashSet<>();
    }

    public void addFieldToPrimaryIndex(PostgresField field) {
        fields.addLast(field);
    }


}
