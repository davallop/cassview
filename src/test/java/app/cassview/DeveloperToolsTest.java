package app.cassview;

import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import static org.junit.jupiter.api.Assertions.*;
import static app.cassview.Catalog.*;

class DeveloperToolsTest {
    @Test void generatedColumns() throws Exception {
        var rules=Map.of("customer",new Generators.Rule("Email","",""),"region",new Generators.Rule("Constant","West",""),
                "status",new Generators.Rule("Choices","A,B",""));
        var changes=TestData.generate(new Demo(),Demo.ORDERS,10,1,42,rules);
        assertEquals(changes.getFirst().values(),TestData.generate(new Demo(),Demo.ORDERS,10,1,42,rules).getFirst().values());
        for(var change:changes){
            assertEquals("West",change.values().get("region"));
            assertTrue(change.values().get("customer").toString().endsWith("@example.invalid"));
            assertTrue(Set.of("A","B").contains(change.values().get("status")));
        }
        assertThrows(IllegalArgumentException.class,()->TestData.generate(new Demo(),Demo.ORDERS,3,1,42,
                Map.of("order_id",new Generators.Rule("Number range","4","4"))));
        javax.swing.SwingUtilities.invokeAndWait(()->{
            var editor=new Generators.Editor(Demo.ORDERS);
            assertFalse(editor.isCellEditable(0,3));
            editor.setValueAt("Number range",0,2);
            assertTrue(editor.isCellEditable(0,4));assertEquals("100",editor.rules().get("order_id").high());
        });
    }

    @Test void ranges(){
        var t=new Table("k","events",List.of(Demo.ORDERS.keys().getFirst(),
                new Field("date",com.datastax.oss.driver.api.core.type.DataTypes.DATE,""),
                new Field("price",com.datastax.oss.driver.api.core.type.DataTypes.DECIMAL,"")));
        var rows=TestData.generate(new Demo(),t,10,1,9,Map.of(
                "date",new Generators.Rule("Date range","2024-02-29","2024-02-29"),
                "price",new Generators.Rule("Number range","1.25","2.50")));
        for(var row:rows) {
            assertEquals("2024-02-29",row.values().get("date").toString());
            double price=((Number)row.values().get("price")).doubleValue();
            assertTrue(price>=1.25&&price<=2.50);
        }
        assertThrows(IllegalArgumentException.class,()->Generators.compile(t.columns().get(1),
                new Generators.Rule("Date range","2025-02-29","2025-03-01")));
    }
    @Test void analyze(){
        var schema=List.of(Demo.ORDERS);
        var findings=Analyzer.inspect("SELECT * FROM \"store\".\"orders\" WHERE order_id=:key LIMIT 5; "+
                "SELECT count(*) FROM orders WHERE customer='LIMIT 1' PER PARTITION LIMIT 1 ALLOW FILTERING;","store",schema);
        assertEquals("Info",findings.getFirst().level());
        assertTrue(findings.stream().anyMatch(f->f.message().contains("No global")));
        assertTrue(findings.stream().anyMatch(f->f.message().contains("ALLOW FILTERING")));
        assertTrue(findings.stream().anyMatch(f->f.message().contains("order_id")));
        var bounded=Analyzer.inspect("SELECT * FROM orders WHERE order_id IN (1,2) LIMIT 3 /* ALLOW FILTERING */","store",schema);
        assertEquals(1,bounded.size());assertEquals("Cost",bounded.getFirst().level());
        assertTrue(Analyzer.inspect("SELECT * FROM missing LIMIT 5","",schema).stream().anyMatch(f->f.level().equals("Unknown")));
        assertFalse(Analyzer.inspect("ALTER ROLE a WITH PASSWORD='hidden'","",schema).toString().contains("hidden"));
        var composite=new Table("k","events",List.of(new Field("Tenant",com.datastax.oss.driver.api.core.type.DataTypes.INT,"Partition key"),
                new Field("bucket",com.datastax.oss.driver.api.core.type.DataTypes.INT,"Partition key")));
        var partial=Analyzer.inspect("SELECT * FROM k.events WHERE \"Tenant\" = ? LIMIT 2","",List.of(composite));
        assertEquals(1,partial.size());
        assertTrue(partial.getFirst().message().contains("bucket"));
        assertFalse(partial.getFirst().message().contains("Tenant"));
    }
    static Entry entry(String name,String definition){
        return new Entry(new Key(Kind.TABLE,name),definition,List.of());
    }
    @Test void comparison() throws Exception {
        var a=new Catalog("src",List.of(entry("t","CREATE TABLE src.t (id int PRIMARY KEY);"),
                entry("a","CREATE TABLE src.a (id int PRIMARY KEY) WITH comment='src.test';"),
                entry("c","CREATE TABLE src.c (id int PRIMARY KEY);")));
        var b=new Catalog("Dst",List.of(entry("t","CREATE TABLE \"Dst\".t (id int PRIMARY KEY);"),
                entry("extra","CREATE TABLE \"Dst\".extra (id int PRIMARY KEY);"),
                entry("c","CREATE TABLE \"Dst\".c (id bigint PRIMARY KEY);")));
        var diff=SchemaDiff.compare(a,b);
        assertEquals(List.of(SchemaDiff.Status.values()),diff.rows().stream().map(SchemaDiff.Row::status).toList());
        String script=diff.migration();
        assertTrue(script.contains("\"Dst\".a"));assertTrue(script.contains("'src.test'"));
        assertEquals(1,Statements.split(script).size());assertFalse(script.contains("DROP"));
        javax.swing.SwingUtilities.invokeAndWait(()->{
            var panel=new Compare(diff,"src","Dst");
            assertEquals(3,panel.grid.getRowCount());
            panel.differences.doClick();assertEquals(4,panel.grid.getRowCount());
            panel.search.setText("extra");
            assertEquals(1,panel.grid.getRowCount());
            assertEquals("Absent from source",panel.left.getText());
        });
    }

    @Test @EnabledIfEnvironmentVariable(named="CASSVIEW_DISPOSABLE_DB",matches="true")
    void migrate() throws Exception {
        String a="cv"+UUID.randomUUID().toString().replace("-",""),b=a+"b";
        try(var db=Cluster.open(new Profile("QA","127.0.0.1",9042,"datacenter1","",false),"")){
            String expected=System.getenv("CASSVIEW_EXPECTED_CLUSTER");
            if(expected!=null)assertEquals(expected,db.session().getMetadata().getClusterName().orElseThrow());
            db.run(Schema.keyspaceSql(a,"datacenter1=1",true));
            try {
                db.run(Schema.keyspaceSql(b,"datacenter1=1",true));
                try {
                    db.run("CREATE TYPE "+a+".zip (code text)");
                    db.run("CREATE TYPE "+a+".address (postal frozen<"+a+".zip>)");
                    db.run("CREATE TABLE "+a+".items (id int PRIMARY KEY, label text, addr frozen<"+a+".address>)");
                    db.run("CREATE INDEX item_label ON "+a+".items (label)");
                    boolean views=Boolean.parseBoolean(System.getenv("CASSVIEW_TEST_VIEWS"));
                    if(views)db.run("CREATE MATERIALIZED VIEW "+a+".by_label AS SELECT * FROM "+a+
                            ".items WHERE label IS NOT NULL AND id IS NOT NULL PRIMARY KEY (label,id)");
                    db.tables();
                    var diff=SchemaDiff.compare(Catalog.read(db,a),Catalog.read(db,b));
                    var script=diff.migration();
                    var statements=Statements.split(script);
                    assertEquals(views?5:4,statements.size(),script);
                    for(var sql:statements){
                        assertTrue(sql.contains(Table.quote(b)+"."),script);
                        db.run(sql);
                    }
                    db.tables();
                    var after=SchemaDiff.compare(Catalog.read(db,a),Catalog.read(db,b));
                    for(var r:after.rows())assertEquals(SchemaDiff.Status.Equal,r.status(),r.toString());
                    db.run("CREATE TABLE "+a+".products (id int PRIMARY KEY, name text)");
                    db.run("CREATE TABLE "+b+".products (id int PRIMARY KEY)");
                    db.tables();
                    var add=SchemaDiff.compare(Catalog.read(db,a),Catalog.read(db,b)).migration();
                    assertEquals(1,Statements.split(add).size(),add);
                    assertTrue(add.contains("ALTER TABLE "+Table.quote(b)),add);
                    db.run(add);
                    var products=db.tables().stream().filter(t->t.space().equals(b)&&t.name().equals("products")).findFirst().orElseThrow();
                    var generated=TestData.generate(db,products,2,1,42,Map.of("name",new Generators.Rule("Product","","")));
                    assertTrue(generated.getFirst().apply(db));
                    assertFalse(generated.getFirst().apply(db));
                    assertEquals(generated.getFirst().values().get("name"),db.run("SELECT name FROM "+b+".products WHERE id=1").rows()[0][0]);
                } finally {db.run("DROP KEYSPACE "+b);}
            } finally {db.run("DROP KEYSPACE "+a);}
        }
    }
}
