package app.cassview;

import java.util.*;
import java.util.concurrent.*;
import java.nio.file.*;
import java.sql.*;
import javax.swing.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import static org.junit.jupiter.api.Assertions.*;

class StabilityTest {
    @Test void destructiveChangesAndPrivateWarnings(){
        assertTrue(Link.destructive("BEGIN BATCH DELETE FROM t WHERE k=1; APPLY BATCH;"));
        assertTrue(Link.destructive("/* comment */ delete value FROM t WHERE k=?"));
        assertFalse(Link.destructive("SELECT \"delete\", 'DELETE' FROM t /* DELETE */"));
        var prod=new Link("p","Production",new Demo(),List.of());
        assertEquals(prod.color(),new Link("other","Unknown",new Demo(),List.of()).color());
        var db=new Demo(){
            public Page run(String sql,String ks,String level){
                return new Page(new String[0],new Object[0][],null,"Server repeated "+sql);
            }
        };
        String privateSql="ALTER ROLE r WITH PASSWORD = 'example-value'";
        var result=Statements.script(db,List.of(privateSql),"","ONE",false,()->false);
        assertFalse(result.last().warnings().contains("example-value"));
        assertFalse(result.lines().toString().contains("example-value"));
        var paged=new Page(new String[0],new Object[0][],()->db.run(privateSql,"","ONE"),"");
        assertFalse(paged.forStatement(privateSql).next().get().warnings().contains("example-value"));
        assertTrue(db.run("SELECT 1","","ONE").forStatement("SELECT 1").warnings().contains("Server"));
    }

    @Test @EnabledIfEnvironmentVariable(named="CASSVIEW_DESKTOP_TEST",matches="true")
    void refreshDuringRequest(@TempDir Path home)throws Exception {
        String previous=System.getProperty("user.home");
        System.setProperty("user.home",home.toString());
        var ui=new CassView[1];
        var confirmations=new ArrayList<String>();
        var reply=new CompletableFuture<Page>();
        var completed=new CompletableFuture<Void>();
        try {
            SwingUtilities.invokeAndWait(()->{
                try {
                    com.formdev.flatlaf.FlatLightLaf.setup();
                    var app=ui[0]=new CassView(){
                        boolean confirm(String s){confirmations.add(s);return false;}
                    };
                    app.addNotify();
                    app.validate();
                    assertFalse(app.confirmTransport(new Profile("test","host",9042,"dc","user",false)));
                    assertTrue(app.confirmTransport(new Profile("test","host",9042,"dc","user",true)));
                    assertTrue(app.confirmTransport(new Profile("test","host",9042,"dc","",false)));
                    assertEquals(1,confirmations.size());
                    var spaces=new ArrayList<>(List.of("store"));
                    var db=new Demo(){public List<String> spaces(){return List.copyOf(spaces);}};
                    var link=new Link("Refresh","Testing",db,db.tables());
                    app.register(link);
                    var q=app.open(link,"store",Demo.ORDERS.select(),null);
                    q.writes.setSelected(true);
                    q.request(reply::get,p->{
                        try {
                            q.receive(p,System.nanoTime());
                            completed.complete(null);
                        } catch(Exception e){completed.completeExceptionally(e);}
                    },()->completed.completeExceptionally(new AssertionError("Demo query failed")));
                    assertTrue(q.busy);
                    spaces.clear();
                    q.refresh();
                    assertEquals("store",q.ks());
                    assertTrue(q.refreshPending);
                    reply.complete(db.run(Demo.ORDERS.select()));
                } catch(Exception e){throw new RuntimeException(e);}
            });
            completed.get(10,TimeUnit.SECONDS);
            SwingUtilities.invokeAndWait(()->{
                var q=ui[0].selected();
                assertEquals("",q.ks());
                assertNull(q.page);
                assertFalse(q.writes.isSelected());
                assertFalse(q.busy);
                assertTrue(q.status.getText().contains("Keyspace unavailable"));
            });
        } finally {
            reply.cancel(true);
            try {
                SwingUtilities.invokeAndWait(()->{
                    if(ui[0]!=null){ui[0].dispose();try{ui[0].library.close();}catch(Exception e){throw new RuntimeException(e);}}
                });
            } finally {System.setProperty("user.home",previous);}
        }
    }

    @Test void boundedCache(){
        var cache=new ArrayList<Page>();
        for(int i=0;i<10000;i++)
            Query.remember(cache,new Page(new String[]{"n"},new Object[][]{{i}},()->null,""),1024*1024);
        assertEquals(5,cache.size());assertEquals(9995,cache.getFirst().rows()[0][0]);
        assertNull(cache.getFirst().next());assertNotNull(cache.getLast().next());
        var large=new Page(new String[]{"content"},new Object[][]{{"x".repeat(600000)}},null,"");
        Query.remember(cache,large,1024*1024);
        assertEquals(List.of(large),cache);
        var warning=new Page(new String[]{"n"},new Object[0][],null,"w".repeat(600000));
        Query.remember(cache,warning,1024*1024);
        assertEquals(List.of(warning),cache);
        assertSame(large.rows()[0][0],large.model().getValueAt(0,0));
        assertFalse(large.model().isCellEditable(0,0));
    }
    @Test void settingsAndDiagnostics(@TempDir Path home)throws Exception {
        var config=new Tuning(6,7,30,125,4);
        try(var lib=new Library(home)){
            assertEquals(Tuning.DEFAULT,Tuning.load(lib));
            config.save(lib);
        }
        try(var lib=new Library(home)){
            assertEquals(config,Tuning.load(lib));
            lib.set("pageSize","999999");lib.set("days","malformed");lib.purge();
            assertEquals(50,Tuning.load(lib).pageSize());
        }
        var log=new Diagnostics(home,false);
        var failure=new java.io.IOException("SELECT 'secret' FROM private_table WHERE id=123");
        log.record(failure);assertFalse(Files.exists(log.file));
        log.enabled=true;
        log.record(failure);
        assertTrue(Files.readString(log.file).contains("FILE_OR_NETWORK"));
        assertFalse(Files.readString(log.file).contains("secret"));
        assertEquals("TIMEOUT",Diagnostics.category(new CompletionException(new TimeoutException())));
        Files.writeString(log.file,"x".repeat(65536));
        log.record(new IllegalArgumentException("my-password"));
        assertTrue(Files.exists(home.resolve("events.previous.log")));
        assertFalse(Files.readString(log.file).contains("my-password"));
    }

    static int drafts(Path home,String name)throws Exception {
        try(var db=DriverManager.getConnection("jdbc:sqlite:"+home.resolve(".cassview/library.db"));
            var p=db.prepareStatement("SELECT count(*) FROM drafts WHERE profile=?")){
            p.setString(1,name);
            try(var rows=p.executeQuery()){rows.next();return rows.getInt(1);}
        }
    }

    @Test @EnabledIfEnvironmentVariable(named="CASSVIEW_DESKTOP_TEST",matches="true")
    void recoveryAndReconnect(@TempDir Path dir)throws Exception {
        String previous=System.getProperty("user.home");System.setProperty("user.home",dir.toString());
        var ui=new CassView[1];
        try {
            SwingUtilities.invokeAndWait(()->{
                try {
                    var app=ui[0]=new CassView();
                    app.library.execute("INSERT INTO drafts VALUES('Offline','','SELECT 2')");
                    app.recovery.configure(true);
                    var link=app.current();
                    var tab=app.open(link,"store","",null);
                    tab.editor.append("SELECT 123;");
                    tab.writes.setSelected(true);
                    var closes=new java.util.concurrent.atomic.AtomicInteger();
                    link.db=new Demo(){public void close(){closes.incrementAndGet();}};
                    var newer=new Demo();
                    app.replaceSession(link,newer,newer.tables());
                    assertEquals(1,closes.get());
                    assertSame(newer,link.db);
                    assertSame(tab,app.selected());assertFalse(tab.writes.isSelected());assertTrue(tab.dirty);
                    assertEquals("SELECT 123;",tab.editor.getText());
                    assertNotNull(tab.grid.getAccessibleContext().getAccessibleName());
                    app.open(link,"","ALTER ROLE user WITH PASSWORD='private'",null);
                }catch(Exception e){throw new RuntimeException(e);}
            });
            for(int i=0;i<60&&drafts(dir,"Demo")==0;i++)Thread.sleep(100);
            assertEquals(1,drafts(dir,"Demo"));
            SwingUtilities.invokeAndWait(()->{
                try {
                    ui[0].recovery.checkpoint();ui[0].recovery.drain();
                    ui[0].dispose();ui[0].library.close();
                    var reopened=ui[0]=new CassView();
                    assertEquals("SELECT 123;",reopened.selected().editor.getText());
                    assertTrue(reopened.selected().dirty);
                    assertFalse(reopened.selected().busy);
                    assertFalse(reopened.selected().writes.isSelected());
                    reopened.recovery.checkpoint();reopened.recovery.drain();
                }catch(Exception e){throw new RuntimeException(e);}
            });
            assertEquals(1,drafts(dir,"Demo"));assertEquals(1,drafts(dir,"Offline"));
            SwingUtilities.invokeAndWait(()->{
                try{ui[0].recovery.configure(false);}catch(Exception e){throw new RuntimeException(e);}
            });
            assertEquals(0,drafts(dir,"Demo"));
        } finally {
            SwingUtilities.invokeAndWait(()->{
                if(ui[0]!=null){ui[0].dispose();try{ui[0].library.close();}catch(Exception e){throw new RuntimeException(e);}}
            });
            System.setProperty("user.home",previous);
        }
    }

    @Test @EnabledIfEnvironmentVariable(named="CASSVIEW_DISPOSABLE_DB",matches="true")
    void pagingLoad() throws Exception {
        org.junit.jupiter.api.Assumptions.assumeTrue(Boolean.parseBoolean(System.getenv("CASSVIEW_LOAD_TEST")));
        var profile=new Profile("Load","127.0.0.1",9042,"datacenter1","",false,"Testing");
        var tuning=new Tuning(8,15,30,100,1);
        String ks="cv"+UUID.randomUUID().toString().replace("-","");
        try(var db=Cluster.open(profile,"",profile.route().transport(new char[0]),tuning)){
            assertEquals(System.getenv("CASSVIEW_EXPECTED_CLUSTER"),db.session().getMetadata().getClusterName().orElseThrow());
            db.run(Schema.keyspaceSql(ks,"datacenter1=1",true));
            try {
                db.run("CREATE TABLE "+ks+".events (id int PRIMARY KEY, payload text)");
                var insert=db.session().prepare("INSERT INTO "+ks+".events(id,payload) VALUES (?,?)");
                String payload="x".repeat(256);
                for(int batch=0;batch<10000;batch+=25){
                    var futures=new ArrayList<CompletableFuture<?>>();
                    for(int i=0;i<25;i++)futures.add(db.session().executeAsync(insert.bind(batch+i,payload)).toCompletableFuture());
                    CompletableFuture.allOf(futures.toArray(CompletableFuture[]::new)).join();
                }
                var cache=new ArrayList<Page>();
                long start=System.nanoTime(),peak=0;
                int count=0,pages=0;
                var ids=new BitSet();
                for(Page p=db.run("SELECT id,payload FROM "+ks+".events");p!=null;p=p.next()==null?null:p.next().get()){
                    Query.remember(cache,p,1024*1024);
                    peak=Math.max(peak,cache.stream().mapToLong(Page::estimate).sum());
                    assertTrue(cache.size()<=5);
                    for(var row:p.rows())ids.set(Integer.parseInt(row[0].toString()));
                    count+=p.rows().length;pages++;
                }
                System.out.printf("Paging: %d rows, %d pages, %d ms, estimated cache peak %d bytes%n",count,pages,Query.elapsed(start),peak);
                assertEquals(10000,count);assertEquals(10000,ids.cardinality());assertTrue(pages>=90);assertTrue(peak<=1024*1024);
            } finally {db.run("DROP KEYSPACE "+ks);}
        }
    }
}
