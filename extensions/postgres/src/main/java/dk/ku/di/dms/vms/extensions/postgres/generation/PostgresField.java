package dk.ku.di.dms.vms.extensions.postgres.generation;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class PostgresField {
    private String name;
    private boolean isGenerated;
    private String type;

    public PostgresField(String name, String type) {
        this(name, type, false);
    }

    public PostgresField(String name, String type, boolean isGenerated) {
        this.name = name;
        this.isGenerated = isGenerated;
        this.type = type;
    }
}

