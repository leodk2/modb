package dk.ku.di.dms.vms.extensions.postgres;

import lombok.Getter;
import lombok.Setter;

import java.util.LinkedHashSet;

@Getter @Setter
public class PostgresSecondaryIndex{
    private final String name;
    private LinkedHashSet<PostgresField> indexFields;
    private boolean isUnique;
    private boolean isSorted;

    public PostgresSecondaryIndex(String name,boolean isUnique, boolean isSorted){
       this.name = name;
       this.isUnique = isUnique;
       this.isSorted = isSorted;
       this.indexFields = new LinkedHashSet<>();
    }

    public void addFieldToIndex(PostgresField field){
        this.indexFields.addLast(field);
    }
}
