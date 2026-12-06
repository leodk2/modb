package dk.ku.di.dms.vms.extensions.postgres.postgres;

import dk.ku.di.dms.vms.extensions.postgres.PostgresClient;
import dk.ku.di.dms.vms.extensions.postgres.PostgresSqlBuilder;
import dk.ku.di.dms.vms.extensions.postgres.PostgresTable;
import dk.ku.di.dms.vms.modb.api.annotations.VmsIndex;
import dk.ku.di.dms.vms.modb.api.annotations.VmsTable;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.GeneratedValue;
import javax.persistence.Id;
import java.sql.SQLException;
import java.util.Date;
import java.util.Properties;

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
        assert table.getSecondaryIndices().get("idx_composite").getIndexFields().size() == 2;
        assert table.getPrimaryIndex().getFields().size() == 2;
        assert table.getPrimaryIndex().getFields().getFirst().isGenerated();
        assert table.getFields().size() == 4;
    }

    @Test
    public void testGeneratePrimaryKey() {
        var table = PostgresTable.build(ClassWithSecondaryCompositeIndex.class);
        var builder = new PostgresSqlBuilder();
        var pkstmt = builder.createPrimaryKey(table.getPrimaryIndex());
        assert pkstmt.equals("PRIMARY KEY (id,tid)");
    }

    @Test
    public void testGenerateFields() {
        var table = PostgresTable.build(ClassWithSecondaryCompositeIndex.class);
        var builder = new PostgresSqlBuilder();
        var pkstmt = builder.createTableFieldsString(table.getFields());
        System.out.println(pkstmt);
        assert pkstmt.equals("id integer GENERATED ALWAYS AS IDENTITY,\ntext text,\ncreation timestamp,\ntid bigint");
    }

    @Test
    public void testGenerateSecondaryCompositeIndex() {
        var table = PostgresTable.build(ClassWithSecondaryCompositeIndex.class);
        var builder = new PostgresSqlBuilder();
        String idkstmts = builder.createSecondaryIndices(table.getSecondaryIndices(), table.getName());
        System.out.println(idkstmts);
        assert idkstmts.equals("CREATE INDEX idx_composite ON test(creation,tid);");
    }

//    @Test
//    public void testGeneratedColumn(){
//        var table = PostgresTable.build(ClassWithSecondaryCompositeIndex.class);
//        var builder = new PostgresSqlBuilder();
//        String idkstmts = builder.createTableFieldsString(table);
//        System.out.println(idkstmts);
//        assert idkstmts.equals("CREATE INDEX idx_composite ON test(creation,tid);");
//
//    }

    @Test
    public void testGenerateSecondaryIndex() {
        var table = PostgresTable.build(ClassWithSecondaryIndex.class);
        var builder = new PostgresSqlBuilder();
        String idkstmts = builder.createSecondaryIndices(table.getSecondaryIndices(), table.getName());
        assert idkstmts.equals("CREATE INDEX idx_tid ON test(tid);\nCREATE INDEX idx_creation ON test(creation);");
    }

    @Test
    public void testGenerateFullQuery() {
        var table = PostgresTable.build(ClassWithSecondaryIndex.class);
        var builder = new PostgresSqlBuilder();
        String sql = builder.createTableQuery(table);
        String statement = "CREATE TABLE test(\nid integer GENERATED ALWAYS AS IDENTITY,\ntext text,\ncreation timestamp,\ntid bigint,\nPRIMARY KEY (id,tid));\nCREATE INDEX idx_tid ON test(tid);\nCREATE INDEX idx_creation ON test(creation);";

        System.out.println(sql);

        assert sql.equals(statement);
    }

    /**
     * Precondition: there is no table in the database
     * with the same name as the table defined here
     *
     * @throws SQLException
     */
    @Test
    public void testAgainstPostgresDb() throws SQLException {
        var props = new Properties();
        props.setProperty("user", "postgres");
        props.setProperty("password", "example");
        PostgresClient client = new PostgresClient("jdbc:postgresql://localhost:5432/postgres", props);

        var result = client.createTable(ClassWithSecondaryIndex.class);
        System.out.println(result);
        assert result;
        client.close();
    }

    /**
     * Precondition: there is no table in the database
     * with the same name as the table defined here
     *
     * @throws SQLException
     */
    @Test
    public void testAgainstPostgresDbWithTableExisting() throws SQLException {
        var props = new Properties();
        props.setProperty("user", "postgres");
        props.setProperty("password", "example");
        PostgresClient client = new PostgresClient("jdbc:postgresql://localhost:5432/postgres", props);

        client.createTable(ClassWithSecondaryIndex.class);
        var result = client.createTable(ClassWithSecondaryIndex.class);
        // result will be false, so negate
        assert !result;
        client.close();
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
