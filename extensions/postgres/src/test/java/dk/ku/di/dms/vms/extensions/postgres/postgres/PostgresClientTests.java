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

