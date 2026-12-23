package dk.ku.di.dms.vms.extensions.postgres.index;

import dk.ku.di.dms.vms.extensions.postgres.generation.PostgresField;

import java.util.LinkedHashSet;

public class PostgresPrimaryIndex {
  private LinkedHashSet<PostgresField> fields;

  public PostgresPrimaryIndex() {
    fields = new LinkedHashSet<>();
  }

  public void addFieldToPrimaryIndex(PostgresField field) {
    fields.addLast(field);
  }

  public LinkedHashSet<PostgresField> getFields() {
    return fields;
  }

  public void setFields(LinkedHashSet<PostgresField> fields) {
    this.fields = fields;
  }

}
