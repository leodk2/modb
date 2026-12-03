package dk.ku.di.dms.vms.extensions.postgres;

import dk.ku.di.dms.vms.extensions.PostgresTable;
import dk.ku.di.dms.vms.modb.api.annotations.VmsIndex;
import dk.ku.di.dms.vms.modb.api.annotations.VmsTable;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.GeneratedValue;
import javax.persistence.Id;
import java.util.Date;

import org.junit.Test;

public class PostgresClientTests {
    @Test
    public void testPostgresTableWithoutSecondaryIndex() throws Exception {
        var table = PostgresTable.build(ClassWithoutSecondaryIndex.class);

        assert table.getSecondaryIndices().isEmpty();
        assert table.getPrimaryIndex().getFields().size() == 1;
        assert table.getFields().size() == 3;
    }

    @Test
    public void testPostgresTableWithSecondaryIndex() throws Exception {
        var table = PostgresTable.build(ClassWithSecondaryIndex.class);

        assert table.getSecondaryIndices().size() == 1;
        assert table.getSecondaryIndices().containsKey("idx_tid");
        assert table.getSecondaryIndices().get("idx_tid").getIndexFields().size() == 1;
        assert table.getPrimaryIndex().getFields().size() == 2;
        assert table.getPrimaryIndex().getFields().getFirst().isGenerated();
        assert table.getFields().size() == 4;
    }


}

@Entity
@VmsTable(name = "test")
class ClassWithSecondaryIndex {
    @Id
    @GeneratedValue
    public int id;
    @Column
    public String text;
    @Column
    public Date creation;
    @Id
    @VmsIndex(name = "idx_tid")
    public long tid;
}

@Entity
@VmsTable(name = "test")
class ClassWithoutSecondaryIndex {
    @Id
    public int id;
    @Column
    public String text;
    @Column
    public Date creation;
}
