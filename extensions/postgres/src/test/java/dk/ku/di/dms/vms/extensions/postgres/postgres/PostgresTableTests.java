package dk.ku.di.dms.vms.extensions.postgres.postgres;

import dk.ku.di.dms.vms.extensions.postgres.generation.PostgresTable;
import org.junit.Test;

// TODO how to test?
public class PostgresTableTests {
  // @Test
  // public void testPostgresTableWithoutSecondaryIndex() {
  // var table = PostgresTable.build(ClassWithoutSecondaryIndex.class);

  // assert table.getSecondaryIndices().isEmpty();
  // assert table.getPrimaryIndex().getFields().size() == 1;
  // assert table.getFields().size() == 3;
  // }

  // @Test
  // public void testPostgresTableWithSecondaryIndex() {
  // var table = PostgresTable.build(ClassWithSecondaryCompositeIndex.class);

  // assert table.getSecondaryIndices().size() == 1;
  // assert table.getSecondaryIndices().containsKey("idx_composite");
  // assert
  // table.getSecondaryIndices().get("idx_composite").getIndexFields().size() ==
  // 2;
  // assert table.getPrimaryIndex().getFields().size() == 2;
  // assert table.getPrimaryIndex().getFields().getFirst().isGenerated();
  // assert table.getFields().size() == 4;
  // }
}
