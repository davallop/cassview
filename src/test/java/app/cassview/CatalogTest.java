package app.cassview;

import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import static org.junit.jupiter.api.Assertions.*;
import static app.cassview.Catalog.Kind.*;

class CatalogTest {
    @Test void advancedProfile(@org.junit.jupiter.api.io.TempDir java.nio.file.Path dir) throws Exception {
        var route=new Profile.Route("root.pem","client.p12","bastion","reader",2222,"ssh key","known hosts");
        var p=new Profile("QA","db",9042,"dc","reader",true,"Testing",route);
        var path=dir.resolve("profiles.properties");
        var old=new Profile("Direct","db",9042,"dc","reader",true);
        Profile.save(path,List.of(old,p));
        assertEquals(List.of(old,p),Profile.load(path));
        assertFalse(java.nio.file.Files.readString(path).toLowerCase().contains("password"));
        javax.swing.SwingUtilities.invokeAndWait(()->{
            var form=new Transport.Form();
            form.password.setText("dummy");
            form.fill(p.route());
            assertEquals(0,form.password.getPassword().length);
            assertEquals(route,form.route());
            var tls=new javax.swing.JCheckBox();
            var mode=new javax.swing.JComboBox<>(new String[]{"Once","Saved"});
            mode.setSelectedIndex(1);
            form.controls(tls,mode,new javax.swing.JButton());
            assertTrue(tls.isSelected());assertFalse(tls.isEnabled());
            assertEquals(0,mode.getSelectedIndex());assertFalse(mode.isEnabled());
            form.reset();
            assertEquals(Profile.Route.DIRECT,form.route());
        });
    }
    record Endpoint(java.net.SocketAddress resolve) implements com.datastax.oss.driver.api.core.metadata.EndPoint {
        public String asMetricPrefix(){return resolve.toString();}
    }
    @Test void roleAndTransportValidation() throws Exception {
        assertEquals("ALTER ROLE 'a''b' WITH PASSWORD = 'x''y';",
                Roles.sql("Set password","a'b","","","",null,"x'y"));
        assertThrows(IllegalArgumentException.class,()->Roles.sql("Grant permission","a","","SELECT; DROP","ks",null,""));
        var tunnel=new Transport("","",new char[0],"jump.example","lab",22,"");
        var p=new Profile("Test","node.example",9042,"dc","",true);
        var args=tunnel.command(p,50001);
        assertTrue(args.contains("StrictHostKeyChecking=yes"));
        assertTrue(args.contains("127.0.0.1:50001:node.example:9042"));
        assertThrows(IllegalArgumentException.class,()->tunnel.validate(new Profile("Test","host,other",9042,"dc","",true)));
        assertThrows(IllegalArgumentException.class,()->tunnel.validate(new Profile("Test","host",9042,"dc","",false)));
        var local=new java.net.InetSocketAddress("127.0.0.1",50001);
        var factory=new Transport.VerifiedTunnel(javax.net.ssl.SSLContext.getDefault(),p,local);
        var engine=factory.newSslEngine(new Endpoint(local));
        assertEquals("node.example",engine.getPeerHost());
        assertEquals("HTTPS",engine.getSSLParameters().getEndpointIdentificationAlgorithm());
        assertThrows(IllegalStateException.class,()->factory.newSslEngine(new Endpoint(
                new java.net.InetSocketAddress("127.0.0.1",9042))));
    }
    @Test void guardrails() {
        assertTrue(Link.destructive("/* comment */ TRUNCATE store.orders;"));
        assertTrue(Link.destructive("ALTER TABLE t DROP label"));
        assertFalse(Link.destructive("INSERT INTO t (s) VALUES ('drop')"));
        assertThrows(IllegalArgumentException.class,()->Admin.alterSql(Demo.ORDERS,"Drop column","order_id",""));
        assertThrows(IllegalArgumentException.class,()->Admin.typeSql("store","test","id int, id int"));
        assertThrows(IllegalArgumentException.class,()->Admin.alterSql(Demo.ORDERS,"gc_grace_seconds","-1",""));
    }

    @Test void browser() throws Exception {
        javax.swing.SwingUtilities.invokeAndWait(()->{
            var view=new SchemaBrowser(null,Catalog.read(new Demo(),"store"),null);
            assertTrue(view.definition.getText().contains("CREATE TABLE"));
            view.search.setText("unknown");
            assertFalse(view.drop.isEnabled());
            assertFalse(view.copy.isEnabled());assertFalse(view.go.isEnabled());
            view.search.setText("ORDERS");
            assertEquals(1,view.model.size());
            assertTrue(view.copy.isEnabled());
            assertFalse(view.definition.isEditable());
        });
    }
    @Test void demoCatalog() {
        var db=new Demo();
        var catalog=Catalog.read(db,"store");
        assertEquals(1,catalog.entries().size());
        assertEquals(TableTools.template(db,Demo.ORDERS,"CREATE TABLE"),catalog.entries().getFirst().cql());
        assertThrows(UnsupportedOperationException.class,()->catalog.entries().clear());
        assertThrows(IllegalArgumentException.class,()->Catalog.read(db,"other"));
        assertNotEquals(new Catalog.Key(TABLE,"orders"),new Catalog.Key(TYPE,"orders"));
    }

    @Test @EnabledIfEnvironmentVariable(named="CASSVIEW_DISPOSABLE_DB",matches="true")
    void liveCatalog() throws Exception {
        String ks="cv"+UUID.randomUUID().toString().replace("-","");
        try(var db=Cluster.open(new Profile("QA","127.0.0.1",9042,"datacenter1","",false),"")) {
            String expected=System.getenv("CASSVIEW_EXPECTED_CLUSTER");
            if(expected!=null) assertEquals(expected,db.session().getMetadata().getClusterName().orElseThrow());
            db.run(Schema.keyspaceSql(ks,"datacenter1=1",true));
            try {
                db.run(Schema.keyspaceSql(ks,"datacenter1=1",false).replaceFirst("CREATE KEYSPACE","ALTER KEYSPACE"));
                db.tables();
                assertFalse(Catalog.metadata(db,ks).isDurableWrites());
                String table=ks+".\"My_Orders\"";
                db.run(Admin.typeSql(ks,"Address","city text"));
                db.run("ALTER TYPE "+ks+".\"Address\" ADD postal_code text");
                db.run("CREATE TABLE "+table+" (id int PRIMARY KEY, label text, category text, destinations map<text,frozen<"+ks+".\"Address\">>)");
                db.run("CREATE INDEX label_idx ON "+table+" (label)");
                boolean views=Boolean.parseBoolean(System.getenv("CASSVIEW_TEST_VIEWS"));
                var base=db.tables().stream().filter(t->t.space().equals(ks)).findFirst().orElseThrow();
                db.run(Admin.alterSql(base,"Add column","extra","int"));
                base=db.tables().stream().filter(t->t.space().equals(ks)).findFirst().orElseThrow();
                db.run(Admin.alterSql(base,"default_time_to_live","120",""));
                db.run(Admin.alterSql(base,"Drop column","extra",""));
                if(views) db.run(Admin.viewSql(base,"by_category","category"));
                db.tables();
                var items=Catalog.read(db,ks).entries();
                assertEquals(views?4:3,items.size());
                assertEquals(new Catalog.Key(TYPE,"Address"),items.get(0).key());
                assertEquals(new Catalog.Key(TABLE,"My_Orders"),items.get(1).key());
                assertTrue(items.get(1).cql().contains("\"My_Orders\""));
                assertEquals(List.of(items.get(0).key()),items.get(1).references());
                assertEquals(INDEX,items.get(2).key().kind());
                if(views) assertEquals(VIEW,items.get(3).key().kind());
                for(var entry:items.subList(2,items.size()))
                    assertEquals(List.of(items.get(1).key()),entry.references());
                if(views) db.run("DROP MATERIALIZED VIEW "+ks+".by_category");
                db.run("DROP INDEX "+ks+".label_idx");
                db.run("TRUNCATE "+table);
                db.run("DROP TABLE "+table);
                db.run("DROP TYPE "+ks+".\"Address\"");
                if(Boolean.parseBoolean(System.getenv("CASSVIEW_TEST_ROUTINES"))) {
                    db.run("CREATE FUNCTION "+ks+".sum_step (state int, num int) RETURNS NULL ON NULL INPUT "+
                            "RETURNS int LANGUAGE java AS $$ return state + num; $$");
                    db.run("CREATE AGGREGATE "+ks+".sum_test(int) SFUNC sum_step STYPE int INITCOND 0");
                    db.tables();
                    var routines=Catalog.read(db,ks).entries();
                    assertEquals(2,routines.size());
                    assertEquals(FUNCTION,routines.getFirst().key().kind());
                    assertEquals(AGGREGATE,routines.getLast().key().kind());
                    assertTrue(routines.getFirst().cql().contains("sum_step"));
                    assertTrue(routines.getLast().cql().contains("sum_test"));
                    assertEquals(List.of(routines.getFirst().key()),routines.getLast().references());
                }
            } finally {db.run("DROP KEYSPACE "+ks);}
        }
    }
}
