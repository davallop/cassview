package app.cassview;

import com.datastax.oss.driver.api.core.type.DataTypes;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class ProductivityTest {
    @Test void splitCql() {
        var parts=Statements.split("-- note;\nSELECT 'a'';b' FROM \"a;b\"; /* ; */ INSERT INTO t (a) VALUES ($$x;y$$); // tail;");
        assertEquals(2,parts.size());
        assertFalse(Statements.parameters("select ':abc' from t -- ?"));
        assertTrue(Statements.parameters("SELECT * FROM t WHERE id=:id"));
        assertEquals(2,Statements.split("BEGIN UNLOGGED BATCH INSERT INTO t(a) VALUES (1); INSERT INTO t(a) VALUES (2); APPLY BATCH; SELECT * FROM t;").size());
        assertThrows(IllegalArgumentException.class,()->Statements.split("SELECT * FROM t; USE other;"));
        assertThrows(IllegalArgumentException.class,()->Statements.split("SELECT 'oops"));
    }

    @Test void errorPolicy() {
        var list=List.of(Demo.ORDERS.select(),"INVALID",Demo.ORDERS.select());
        var stopped=Statements.script(new Demo(),list,"","ONE",false,()->false);
        assertTrue(stopped.lines().getLast().contains("not run"));
        var continued=Statements.script(new Demo(),list,"","ONE",true,()->false);
        assertTrue(continued.lines().getLast().contains("OK"));
        assertThrows(java.util.concurrent.CancellationException.class,
            ()->Statements.script(new Demo(),list,"","ONE",true,()->true));
    }

    @Test void demoPartition() {
        var db=new Demo();
        var key=Demo.ORDERS.keys().getFirst();
        var filter=TableTools.filter(db,Demo.ORDERS,List.of(new TableTools.Condition(key,"=","10481")),100);
        assertFalse(filter.sql().contains("10481"));
        var p=Statements.execute(db,Statements.prepare(db,filter.sql(),"store"),filter.args(),"ONE");
        assertEquals(1,p.rows().length);
        assertEquals(10481,p.rows()[0][0]);
        assertThrows(IllegalArgumentException.class,()->TableTools.filter(db,Demo.ORDERS,List.of(),100));
    }

    @Test void copyAndInspect() {
        var db=new Demo();
        var page=db.run(Demo.ORDERS.select());
        page.rows()[0][1]="D'Angelo";
        assertTrue(Results.insert(Demo.ORDERS,page,0).contains("'D''Angelo'"));
        assertTrue(Results.compare("2","10",DataTypes.INT)<0);
        assertTrue(Results.pretty("{\"a\":1}",DataTypes.TEXT).contains("\n"));
        assertTrue(Results.pretty("0xdeadbeef",DataTypes.BLOB).contains("de ad be ef"));
        assertTrue(Results.pretty("[1,2]",DataTypes.listOf(DataTypes.INT)).contains("1"));
    }

    @Test @EnabledIfEnvironmentVariable(named="CASSVIEW_DISPOSABLE_DB",matches="true")
    void liveProductivity() throws Exception {
        String ks="cv"+UUID.randomUUID().toString().replace("-","");
        try(var db=Cluster.open(new Profile("QA","127.0.0.1",9042,"datacenter1","",false),"")) {
            String expected=System.getenv("CASSVIEW_EXPECTED_CLUSTER");
            if(expected!=null) assertEquals(expected,db.session().getMetadata().getClusterName().orElseThrow());
            db.run(Schema.keyspaceSql(ks,"datacenter1=1",true));
            try {
                db.run("CREATE TABLE "+ks+".events (tenant text, seq int, label text, PRIMARY KEY (tenant,seq))");
                Table t=db.tables().stream().filter(x->x.space().equals(ks)).findFirst().orElseThrow();
                assertTrue(TableTools.template(db,t,"CREATE TABLE").contains("events"));
                for(String op:List.of("SELECT","INSERT","UPDATE","DELETE"))
                    assertFalse(Statements.prepare(db,TableTools.template(db,t,op),ks).fields().isEmpty());
                String sql="INSERT INTO "+t.qualified()+" (tenant,seq,label) VALUES (:tenant,:seq,:label) USING TTL 600";
                var prepared=Statements.prepare(db,sql,ks);
                for(String n:List.of("1","2","3")) {
                    var args=Statements.bind(db,prepared.fields(),Map.of("tenant","O'Neil","seq",n,"label","item"+n));
                    Statements.execute(db,prepared,args,"ONE");
                }
                var key=t.keys().getFirst();var seq=t.keys().getLast();
                var filter=TableTools.filter(db,t,List.of(new TableTools.Condition(key,"=","O'Neil"),
                    new TableTools.Condition(seq,">=","2"),new TableTools.Condition(seq,"<","3")),10);
                var result=Statements.execute(db,Statements.prepare(db,filter.sql(),ks),filter.args(),"ONE");
                assertEquals(1,result.rows().length);
                var metadata=Results.metadata(db,t,result,0,"label");
                assertTrue(Integer.parseInt(metadata.rows()[0][0].toString())>0);
                assertNotNull(metadata.rows()[0][1]);
                var report=Statements.script(db,List.of(Results.insert(t,result,0),t.select()),ks,"ONE",false,()->false);
                assertEquals(3,report.last().rows().length);
            } finally {db.run("DROP KEYSPACE "+ks);}
        }
    }
}
