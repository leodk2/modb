package dk.ku.di.dms.vms.extensions.postgres.postgres;

import dk.ku.di.dms.vms.extensions.postgres.PostgresClient;
import dk.ku.di.dms.vms.extensions.postgres.PostgresTable;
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
    public void testPostgresTableWithoutSecondaryIndex() {
        var table = PostgresTable.build(ClassWithoutSecondaryIndex.class);

        assert table.getSecondaryIndices().isEmpty();
        assert table.getPrimaryIndex().getFields().size() == 1;
        assert table.getFields().size() == 3;
    }

    @Test
    public void testPostgresTableWithSecondaryIndex() {
        var table = PostgresTable.build(ClassWithSecondaryCompositeIndex.class);

        assert table.getSecondaryIndices().size() == 1;
        assert table.getSecondaryIndices().containsKey("idx_composite");
        assert table.getSecondaryIndices().get("idx_tid").getIndexFields().size() == 2;
        assert table.getPrimaryIndex().getFields().size() == 2;
        assert table.getPrimaryIndex().getFields().getFirst().isGenerated();
        assert table.getFields().size() == 4;
    }

    @Test
    public void testGeneratePrimaryKey() {
        var table = PostgresTable.build(ClassWithSecondaryCompositeIndex.class);
        var pkstmt = PostgresClient.createPrimaryKey(table.getPrimaryIndex());
        assert pkstmt.equals("PRIMARY KEY (id,tid)");
    }

    @Test
    public void testGenerateFields() {
        var table = PostgresTable.build(ClassWithSecondaryCompositeIndex.class);
        var pkstmt = PostgresClient.createTableFieldsString(table.getFields());
        assert pkstmt.equals("id integer,\ntext text,\ncreation timestamp,\ntid bigint");
    }

    @Test
    public void testGenerateSecondaryCompositeIndex() {
        var table = PostgresTable.build(ClassWithSecondaryCompositeIndex.class);
        String idkstmts = PostgresClient.createSecondaryIndices(table.getSecondaryIndices());
        assert idkstmts.equals("CREATE INDEX idx_composite ON (creation,tid);");
    }
    @Test
    public void testGenerateSecondaryIndex() {
        var table = PostgresTable.build(ClassWithSecondaryIndex.class);
        String idkstmts = PostgresClient.createSecondaryIndices(table.getSecondaryIndices());
        assert idkstmts.equals("CREATE INDEX idx_tid ON (tid);\nCREATE INDEX idx_creation ON (creation);");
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
    @VmsIndex(name = "idx_creation")
    public Date creation;
    @Id
    @VmsIndex(name = "idx_tid")
    public long tid;
}

@Entity
@VmsTable(name = "test")
class ClassWithSecondaryCompositeIndex {
    @Id
    @GeneratedValue
    public int id;
    @Column
    public String text;
    @Column
    @VmsIndex(name = "idx_composite")
    public Date creation;
    @Id
    @VmsIndex(name = "idx_composite")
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
