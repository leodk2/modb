package dk.ku.di.dms.vms.extensions.postgres.generation;

public class PostgresField {
  public String getName() {
    return name;
  }

  public boolean isGenerated() {
    return isGenerated;
  }

  public String getType() {
    return type;
  }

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
