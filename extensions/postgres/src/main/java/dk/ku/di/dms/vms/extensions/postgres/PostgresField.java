package dk.ku.di.dms.vms.extensions.postgres;

import lombok.Getter;
import lombok.Setter;

import java.util.LinkedHashSet;
import java.util.Set;

@Getter @Setter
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

