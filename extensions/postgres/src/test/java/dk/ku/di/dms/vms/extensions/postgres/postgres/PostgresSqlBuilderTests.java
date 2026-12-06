package dk.ku.di.dms.vms.extensions.postgres.postgres;

import dk.ku.di.dms.vms.extensions.postgres.PostgresSqlBuilder;
import dk.ku.di.dms.vms.extensions.postgres.PostgresTable;
import org.junit.Test;

public class PostgresSqlBuilderTests {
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
}
