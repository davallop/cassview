package app.cassview;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import java.nio.file.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class CassViewTest {
    @Test void identifiers() {
        var table = new Table("Order", "a\"b", List.of());
        assertEquals("SELECT * FROM \"Order\".\"a\"\"b\" LIMIT 100;", table.select());
    }

    @Test void changesRequireConfirmation() {
        assertTrue(Database.browse(" select\n* FROM ks.t; "));
        assertFalse(Database.browse("SELECT * FROM ks.t; DROP TABLE ks.t;"));
        assertFalse(Database.browse("TRUNCATE ks.t"));
    }

    @Test void csv() {
        assertEquals("\"a\"\"b\",\"x,\ny\",,\"\",\"'=2+2\"",
            Page.csvLine(new Object[]{"a\"b","x,\ny",null,"","=2+2"}));
    }

    @Test void profiles(@TempDir Path temp) throws Exception {
        Path path = temp.resolve("connections");
        var profile = new Profile("Test","localhost",9042,"dc1","reader",true);
        Profile.save(path,List.of(profile));
        assertEquals(List.of(profile),Profile.load(path));
        assertFalse(Files.readString(path).contains("password"));
        assertThrows(IllegalArgumentException.class, () -> new Profile("Test","",0,"","",false));
    }

    @Test void demoPages() {
        var first = new Demo().run(Demo.ORDERS.select());
        var last = first.next().get();
        assertNotEquals(first.rows()[0][0],last.rows()[0][0]);
        assertNull(last.next());
    }

    @Test @EnabledIfEnvironmentVariable(named="CASSVIEW_TEST_HOST", matches=".+")
    void integration() throws Exception {
        var p = new Profile("Integration", System.getenv("CASSVIEW_TEST_HOST"),9042,"datacenter1","",false);
        try (Cluster db = Cluster.open(p,"")) {
            // Driver metadata excludes system keyspaces. Query them directly.
            var schema=db.run("SELECT table_name FROM system_schema.tables WHERE keyspace_name='system'");
            assertTrue(Arrays.stream(schema.rows()).anyMatch(row -> "local".equals(row[0])));
            var result = db.run("SELECT release_version FROM system.local");
            assertTrue(result.rows()[0][0].toString().matches("[45]\\..+"));
            var columns = db.run("SELECT * FROM system_schema.columns");
            assertNotNull(columns.next());
            assertTrue(columns.next().get().rows().length > 0);
        }
    }
}
