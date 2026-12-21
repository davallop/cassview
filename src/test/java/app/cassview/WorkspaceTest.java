package app.cassview;

import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class WorkspaceTest {
    @Test void structuralCql() {
        assertTrue(Database.browse("-- read only\n SELECT 'use a; b' FROM t LIMIT 1; /* example */"));
        assertFalse(Database.browse("SELECT 1; /* test */ USE prod"));
        assertFalse(Cql.structure("SELECT 'USE prod' FROM t").contains("USE"));
        assertEquals("USE ?",Cql.structure("/* sample */ use \"Data\""));
        assertFalse(Database.browse("SELECT 'unclosed"));
        assertTrue(Database.browse("SELECT '"+"a".repeat(90000)+"' FROM t"));
    }

    @Test void avoidSavingPasswords() throws Exception {
        String sql="ALTER ROLE example WITH PASSWORD = 'dummy'";
        try(var lib=new Library(temp)) {
            lib.set("history","true");
            lib.add("History","Demo","store","","Success","",sql);
            assertThrows(IllegalArgumentException.class,()->lib.add("Favorites","Demo","store","folder","one","",sql));
            assertFalse(Cql.sensitive("SELECT 'password' FROM t"));
            assertTrue(Cql.sensitive("ALTER ROLE reader WITH PASSWORD = 'unfinished"));
        }
        try(var db=java.sql.DriverManager.getConnection("jdbc:sqlite:"+temp.resolve("library.db"));
            var result=db.createStatement().executeQuery("SELECT count(*) FROM items")) {
            assertTrue(result.next());assertEquals(0,result.getInt(1));
        }
    }

    @Test void rejectsEmptyTextPartitionKey() {
        var table=new Table("k","t",List.of(new Field("id",com.datastax.oss.driver.api.core.type.DataTypes.TEXT,"Partition key")));
        assertThrows(IllegalArgumentException.class,()->Rows.build(new Demo(),table,Map.of("id",""),"Edit",0));
    }
    @Test
    @org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable(named="CASSVIEW_DISPOSABLE_DB",matches="true")
    void liveSchemaAndWrites() throws Exception {
        var profile=new Profile("Disposable","127.0.0.1",9042,"datacenter1","",false);
        String space="cv"+UUID.randomUUID().toString().replace("-","");
        try(var cluster=Cluster.open(profile,"")) {
            String expected=System.getenv("CASSVIEW_EXPECTED_CLUSTER");
            if(expected!=null) assertEquals(expected,cluster.session().getMetadata().getClusterName().orElseThrow());
            var local=cluster.run("SELECT cluster_name, release_version, data_center FROM system.local");
            System.out.println("Integration target "+Arrays.toString(local.rows()[0]));
            cluster.run(Schema.keyspaceSql(space,"datacenter1=1",true));
            try {
                cluster.run(Schema.tableSql(space,"demo",List.of(
                    new Schema.Column("id","int","Partition","ASC"),
                    new Schema.Column("label","text","Regular","ASC")),0,-1,"Default","Default"));
                Table table=cluster.tables().stream().filter(t->t.space().equals(space) && t.name().equals("demo")).findFirst().orElseThrow();
                assertTrue(table.columns().stream().anyMatch(f->f.name().equals("id") && f.key()));
                var values=Map.of("id","1","label","sample");
                var insert=Rows.build(cluster,table,values,"Insert",0);
                assertTrue(insert.apply(cluster)); assertFalse(insert.apply(cluster));
                assertTrue(Rows.build(cluster,table,Map.of("id","1","label","updated"),"Edit",0).apply(cluster));
                assertEquals("updated",cluster.run("SELECT label FROM demo WHERE id=1",space,"LOCAL_ONE").rows()[0][0]);
                assertTrue(Rows.build(cluster,table,values,"Delete",0).apply(cluster));
                assertEquals(0,cluster.run(table.select()).rows().length);
                var generated=TestData.generate(cluster,table,3,100,42);
                for(var row:generated) assertTrue(row.apply(cluster));
                for(var row:generated) assertFalse(row.apply(cluster));
                assertEquals(3,cluster.run(table.select()).rows().length);
                assertEquals("sample-label-100",cluster.run("SELECT label FROM "+table.qualified()+" WHERE id=100").rows()[0][0]);
            } finally {cluster.run("DROP KEYSPACE "+Table.quote(space));}
            assertFalse(cluster.session().refreshSchema().getKeyspaces().containsKey(
                com.datastax.oss.driver.api.core.CqlIdentifier.fromInternal(space)));
        }
    }
    @TempDir Path temp;
    @Test void historyOptInAndRetention() throws Exception {
        try(var lib=new Library(temp)) {
            lib.add("History","Demo","store","","Success","","SECRET");
            lib.set("history","true");
            lib.add("History","Demo","store","","Success","","TEST");
            lib.add("Favorites","Demo","store","folder","favorite","","FAV");
            lib.execute("UPDATE items SET created=0 WHERE cql='TEST'");
            lib.purge();
        }
        try(var db=java.sql.DriverManager.getConnection("jdbc:sqlite:"+temp.resolve("library.db"));
            var result=db.createStatement().executeQuery("SELECT cql FROM items")) {
            assertTrue(result.next()); assertEquals("FAV",result.getString(1)); assertFalse(result.next());
        }
    }

    @Test void changeLifecycle() {
        var db=new Demo();
        var values=Map.of("order_id","42","customer","O'Brien");
        var insert=Rows.build(db,Demo.ORDERS,values,"Insert",0);
        assertFalse(insert.cql().contains("O'Brien"));
        assertTrue(insert.apply(db)); assertFalse(insert.apply(db));
        assertEquals("O'Brien",db.data.get(42)[1]);
        var edit=new HashMap<String,String>();edit.put("order_id","42");edit.put("customer",null);
        assertTrue(Rows.build(db,Demo.ORDERS,edit,"Edit",0).apply(db));
        assertNull(db.data.get(42)[1]);
        Rows.build(db,Demo.ORDERS,values,"Delete",0).apply(db);
        assertFalse(db.data.containsKey(42));
        assertThrows(IllegalArgumentException.class,()->Rows.build(db,Demo.ORDERS,Map.of(),"Delete",0));
    }
    @Test void schemaSql() {
        String sql=Schema.tableSql("Shop","orders",List.of(
            new Schema.Column("a","uuid","Partition","ASC"),
            new Schema.Column("b","int","Partition","ASC"),
            new Schema.Column("date","timestamp","Clustering","DESC")),100,500,"Default","Default");
        assertTrue(sql.contains("PRIMARY KEY ((\"a\", \"b\"), \"date\")"));
        assertTrue(sql.contains("ORDER BY (\"date\" DESC)"));
        assertTrue(Schema.keyspaceSql("shop","dc1=2,dc2=3",true).contains("'dc2': 3"));
        assertThrows(IllegalArgumentException.class,()->Schema.keyspaceSql("bad","dc=0",true));
        assertThrows(IllegalArgumentException.class,()->Schema.tableSql("shop","test",List.of(),0,-1,"Default","Default"));
    }
    @Test void csvHeadersAndQuotes() throws Exception {
        Path path=Files.writeString(temp.resolve("file.csv"),"\ufeffid;name\r\n1;\"a;b\"\n2;\"a\nb\"");
        var data=new ArrayList<Map<String,String>>();
        new Importer.Source(path,"CSV","UTF-8",';',true).read(()->false,data::add);
        assertEquals("a;b",data.getFirst().get("name"));
        assertEquals("a\nb",data.getLast().get("name"));
    }
    @Test void jsonAndLines() throws Exception {
        for(String s:List.of("[{\"id\":1},{\"id\":null}]","{\"id\":1}\n{\"id\":null}")) {
            Path path=Files.writeString(temp.resolve("file.json"),s);
            var data=new ArrayList<Map<String,String>>();
            new Importer.Source(path,"JSON","UTF-8",',',true).read(()->false,data::add);
            assertEquals(2,data.size()); assertEquals("1",data.getFirst().get("id")); assertNull(data.getLast().get("id"));
        }
    }
    @Test void format() {
        assertEquals("SELECT 'where  x'\nFROM \"order\"\nWHERE x=1",Cql.format("select 'where  x' from \"order\" where x=1"));
    }
    @Test void legacyProfileIsProtected() throws Exception {
        Path file=Files.writeString(temp.resolve("profile"),"count=1\n0.name=Old\n0.hosts=host\n0.port=9042\n0.dc=dc1\n0.user=\n");
        assertEquals("Production",Profile.load(file).getFirst().environment());
    }
}
