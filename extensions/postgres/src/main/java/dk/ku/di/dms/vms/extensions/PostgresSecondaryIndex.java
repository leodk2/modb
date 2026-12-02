package dk.ku.di.dms.vms.extensions;

import java.util.LinkedHashSet;

public class PostgresSecondaryIndex{
    private final String name;
    private LinkedHashSet<PostgresField> indexFields;

    public PostgresSecondaryIndex(String name){
       this.name = name;
       this.indexFields = new LinkedHashSet<>();
    }

    public void addFieldToIndex(PostgresField field){
        this.indexFields.addLast(field);
    }
    public String getName(){
        return this.name;
    }

    public LinkedHashSet<PostgresField> getIndexFields() {
        return indexFields;
    }
}
