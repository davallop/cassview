package app.cassview;

import java.nio.file.*;
import java.util.*;
import java.util.concurrent.atomic.*;
import java.util.stream.*;
import javax.swing.*;
import javax.swing.tree.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import static org.junit.jupiter.api.Assertions.*;

class ReleaseTest {
    @Test void updateCheckOverLoopback()throws Exception{
        var server=com.sun.net.httpserver.HttpServer.create(new java.net.InetSocketAddress("127.0.0.1",0),0);
        var status=new AtomicInteger(200);
        var body=new AtomicReference<>("{\"tag_name\":\"v99.0.0\"}");
        server.createContext("/latest",exchange->{
            try(exchange){
                byte[] bytes=body.get().getBytes(java.nio.charset.StandardCharsets.UTF_8);
                exchange.getResponseHeaders().set("X-RateLimit-Remaining","0");
                exchange.sendResponseHeaders(status.get(),bytes.length);
                exchange.getResponseBody().write(bytes);
            }
        });
        server.start();
        try {
            var url=java.net.URI.create("http://127.0.0.1:"+server.getAddress().getPort()+"/latest");
            assertTrue(Release.latest(url).contains("Available version: v99.0.0"));
            for(String flag:List.of("prerelease","draft")){
                body.set("{\""+flag+"\":true,\"tag_name\":\"v99.0.0\"}");
                assertEquals("No newer stable release found.",Release.latest(url));
            }
            body.set("{\"tag_name\":\"v"+Release.VERSION+"\"}");
            assertEquals("No newer stable release found.",Release.latest(url));
            body.set("null");
            assertThrows(java.io.IOException.class,()->Release.latest(url));
            status.set(404);
            assertTrue(Release.latest(url).contains("No public stable release"));
            status.set(403);
            assertTrue(Release.latest(url).contains("request limit"));
            status.set(503);
            assertTrue(Release.latest(url).contains("HTTP 503"));
        } finally {server.stop(0);}
    }

    @Test void releaseMetadata() throws Exception {
        assertTrue(Release.newer("v99.0.0"));
        assertFalse(Release.newer("v"+Release.VERSION));
        assertFalse(Release.newer("0.9.9"));
        assertThrows(IllegalArgumentException.class,()->Release.newer("v1.0.0-rc"));
        assertEquals(256,javax.imageio.ImageIO.read(CassView.class.getResource("/cassview.png")).getWidth());
    }

    @Test void safeReports(){
        var error=new IllegalArgumentException("PASSWORD = 'private-value'");
        assertFalse(Privacy.message(error).contains("private-value"));
        var job=new Importer(null,null);
        for(int i=1;i<=1100;i++)job.record(i,false,error);
        assertEquals(1000,job.errors.size());
        assertFalse(job.errors.toString().contains("private-value"));
        assertTrue(Link.destructive("/*read*/ TRUNCATE store.orders;"));
        assertFalse(Link.destructive("SELECT 'DROP' FROM store.orders;"));
    }

    @Test void streamingAndCancellation(@TempDir Path home)throws Exception {
        var file=home.resolve("rows.csv");
        try(var writer=Files.newBufferedWriter(file)){
            writer.write("id,name\n");
            for(int i=0;i<100000;i++)writer.write(i+",generated\n");
        }
        var source=new Importer.Source(file,"CSV","UTF-8",',',true);
        var count=new AtomicInteger();
        source.read(()->count.get()>=2500,row->count.incrementAndGet());
        assertEquals(2500,count.get());
        count.set(0);
        source.read(()->false,row->assertEquals(count.getAndIncrement(),Integer.parseInt(row.get("id"))));
        assertEquals(100000,count.get());
    }

    @Test @EnabledIfEnvironmentVariable(named="CASSVIEW_DESKTOP_TEST",matches="true")
    void wideSchemaAndTabs(@TempDir Path home)throws Exception {
        String previous=System.getProperty("user.home");
        System.setProperty("user.home",home.toString());
        try {
            SwingUtilities.invokeAndWait(()->{
                try{
                    var app=new CassView();
                    try{
                        var demo=app.current();
                        var fields=IntStream.range(0,512).mapToObj(i->new Field("c"+i,
                            com.datastax.oss.driver.api.core.type.DataTypes.TEXT,"")).toList();
                        var schema=IntStream.range(0,5000).mapToObj(i->new Table("ks"+(i%100),"table"+i,fields)).toList();
                        var second=new Link("Secondary","Testing",new Demo(),schema);
                        app.register(second);
                        var root=(DefaultMutableTreeNode)app.tree.getModel().getRoot();
                        assertTrue(root.getChildCount()>=100);
                        var table=root.getChildAt(0).getChildAt(0);
                        assertEquals(512,table.getChildCount());
                        assertEquals(512,table.getChildCount());
                        app.filter.setText("ks99.table4999");
                        assertEquals(1,app.tree.getModel().getChildCount(app.tree.getModel().getRoot()));
                        app.filter.setText("");
                        var stable=app.open(second,"","",null);
                        for(int i=0;i<40;i++){
                            var tab=app.open(demo,"store","",null);
                            assertSame(demo,tab.link);
                            assertTrue(app.close(tab));
                            assertSame(second,stable.link);
                        }
                        assertEquals(2,app.tabs.getTabCount());
                        app.split.getLeftComponent().setVisible(false);
                        app.focusExplorer();
                        assertTrue(app.split.getLeftComponent().isVisible());
                    }finally{app.dispose();app.library.close();}
                }catch(Exception e){throw new RuntimeException(e);}
            });
        }finally{System.setProperty("user.home",previous);}
    }
}
