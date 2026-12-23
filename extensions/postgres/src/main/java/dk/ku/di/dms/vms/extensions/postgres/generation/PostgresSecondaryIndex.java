package dk.ku.di.dms.vms.extensions.postgres.generation;

import lombok.Getter;
import lombok.Setter;

import java.util.LinkedHashSet;

@Getter
@Setter
public class PostgresSecondaryIndex {
  private final String name;
  private LinkedHashSet<PostgresField> indexFields;
  private boolean isUnique;
  private SortingStrategy sortingStrategy;

  public PostgresSecondaryIndex(String name, boolean isUnique, SortingStrategy sortingStrategy) {
    this.name = name;
    this.isUnique = isUnique;
    this.sortingStrategy = sortingStrategy;
    this.indexFields = new LinkedHashSet<>();
  }

  public void addFieldToIndex(PostgresField field) {
    this.indexFields.addLast(field);
  }

  public String getName() {
    return name;
  }

  public LinkedHashSet<PostgresField> getIndexFields() {
    return indexFields;
  }

  public boolean isUnique() {
    return isUnique;
  }

  public SortingStrategy getSortingStrategy() {
    return sortingStrategy;
  }
}

enum SortingStrategy {
  UNORDERED,
  ASCENDING,
  DESCENDING,
}
