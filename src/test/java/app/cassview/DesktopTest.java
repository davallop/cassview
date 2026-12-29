package app.cassview;

import com.formdev.flatlaf.FlatLightLaf;
import java.nio.file.*;
import javax.swing.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import static org.junit.jupiter.api.Assertions.*;

@EnabledIfEnvironmentVariable(named="CASSVIEW_DESKTOP_TEST",matches="true")
class DesktopTest {
    CassView app;
    Query first;
    @Test
    @EnabledIfEnvironmentVariable(named="CASSVIEW_DISPOSABLE_DB",matches="true")
    void liveTableImport(@TempDir Path temp) throws Exception {
        String home=System.getProperty("user.home");
        String ks="cv"+java.util.UUID.randomUUID().toString().replace("-","");
        System.setProperty("user.home",temp.toString());
        var profile=new Profile("UI","127.0.0.1",9042,"datacenter1","",false,"Testing");
        try(var cluster=Cluster.open(profile,"")) {
            String expected=System.getenv("CASSVIEW_EXPECTED_CLUSTER");
            if(expected!=null) assertEquals(expected,cluster.session().getMetadata().getClusterName().orElseThrow());
            cluster.run(Schema.keyspaceSql(ks,"datacenter1=1",true));
            try {
                cluster.run("CREATE TABLE "+ks+".orders (id int PRIMARY KEY, label text)");
                var tables=cluster.tables();
                var table=tables.stream().filter(t->t.space().equals(ks)).findFirst().orElseThrow();
                SwingUtilities.invokeAndWait(()->{
                    try {
                        app=new CassView();
                        var link=new Link("UI","Testing",cluster,tables);
                        app.register(link);
                        first=app.open(link,ks,table.select(),table);
                    } catch(Exception e) {throw new RuntimeException(e);}
                });
                var path=Files.writeString(temp.resolve("orders.csv"),"id,label\n1,\"alpha\nbeta\"\n2,two\n");
                var wizard=new Importer(first,new Importer.Source(path,"CSV","UTF-8",',',true));
                wizard.mapping.put("id","id");wizard.mapping.put("label","label");
                wizard.scan(false);
                assertEquals(0,wizard.failed);
                assertEquals(0,cluster.run(table.select()).rows().length);
                wizard.scan(true);
                assertEquals(0,wizard.failed);
                assertEquals("alpha\nbeta",cluster.run("SELECT label FROM "+ks+".orders WHERE id=1").rows()[0][0]);
                SwingUtilities.invokeAndWait(()->first.run(false));
                for(int i=0;i<100;i++) {
                    Thread.sleep(100);
                    var idle=new java.util.concurrent.atomic.AtomicBoolean();
                    SwingUtilities.invokeAndWait(()->idle.set(!first.busy));
                    if(idle.get()) break;
                }
                SwingUtilities.invokeAndWait(()->{
                    assertEquals(2,first.grid.getRowCount());
                    assertTrue(first.edit.isEnabled());
                    first.refresh();
                    assertEquals(2,first.grid.getRowCount());
                });
            } finally {cluster.run("DROP KEYSPACE "+ks);}
        } finally {
            SwingUtilities.invokeAndWait(()->{if(app!=null){app.dispose();try{app.library.close();}catch(Exception e){throw new RuntimeException(e);}}});
            System.setProperty("user.home",home);
        }
    }
    @Test void workspace(@TempDir Path temp) throws Exception {
        String home=System.getProperty("user.home");
        System.setProperty("user.home",temp.toString());
        try {
            SwingUtilities.invokeAndWait(()->{
                try {
                    FlatLightLaf.setup(); app=new CassView(); first=app.selected();
                    app.addNotify(); app.validate();
                } catch(Exception e) {throw new RuntimeException(e);}
            });
            for(int i=0;i<50;i++) {
                Thread.sleep(100);
                var idle=new java.util.concurrent.atomic.AtomicBoolean();
                SwingUtilities.invokeAndWait(()->idle.set(!first.busy));
                if(idle.get()) break;
            }
            SwingUtilities.invokeAndWait(()->{
                assertEquals(12,first.grid.getRowCount());
                assertEquals("CQL editor",first.editor.getAccessibleContext().getAccessibleName());
                assertEquals("Query results",first.grid.getAccessibleContext().getAccessibleName());
                assertEquals("Search this page",first.results.search.getAccessibleContext().getAccessibleName());
                assertEquals("Query keyspace",first.space.getAccessibleContext().getAccessibleName());
                var transport=new Transport.Form();
                var names=new java.util.HashSet<String>();
                for(var field:java.util.List.of(transport.ca,transport.client,transport.password,
                        transport.jump,transport.user,transport.port,transport.key,transport.knownHosts)){
                    var label=field.getAccessibleContext().getAccessibleName();
                    assertNotNull(label);
                    assertTrue(names.add(label),label);
                }
                assertEquals(javax.accessibility.AccessibleRole.PASSWORD_TEXT,
                    transport.password.getAccessibleContext().getAccessibleRole());
                assertEquals("Browse for SSH identity file",
                    transport.file(transport.key).getComponent(2).getAccessibleContext().getAccessibleName());
                for(String key:java.util.List.of("ENTER","F","L","G")){
                    var binding=first.editor.getInputMap().get(KeyStroke.getKeyStroke("ctrl "+key));
                    assertNotNull(binding,key);
                    assertNotNull(first.editor.getActionMap().get(binding),key);
                }
                assertTrue(first.edit.isEnabled());
                first.results.sorter.toggleSortOrder(0);
                first.results.sorter.toggleSortOrder(0);
                assertEquals(10491,first.grid.getValueAt(0,0));
                first.results.search.setText("10483");
                assertEquals(1,first.grid.getRowCount());
                assertEquals("1 match",first.results.count.getText());
                first.results.hidden.add(2);
                first.results.applyColumns();
                assertEquals(3,first.grid.getColumnCount());
                first.grid.changeSelection(0,0,false,false);
                try {
                    assertTrue(first.results.render("JSON").contains("10483"));
                    assertFalse(first.results.render("CSV").contains("region"));
                    assertTrue(first.results.render("INSERT").contains("region"));
                } catch(Exception e) {throw new RuntimeException(e);}
                first.results.search.setText("");
                first.results.sorter.setSortKeys(java.util.List.of());
                first.results.hidden.clear();
                first.results.applyColumns();
                app.filter.setText("unmatched");
                assertEquals(0,app.tree.getRowCount());
                app.filter.setText("");
                assertTrue(app.tree.isExpanded(1));
                first.refresh();
                assertEquals(12,first.grid.getRowCount());
                first.run(true);
            });
            for(int i=0;i<50;i++) {
                Thread.sleep(100);
                var idle=new java.util.concurrent.atomic.AtomicBoolean();
                SwingUtilities.invokeAndWait(()->idle.set(!first.busy));
                if(idle.get()) break;
            }
            SwingUtilities.invokeAndWait(()->{
                assertEquals(10492,first.grid.getValueAt(0,0));
                first.previous.doClick();
                assertEquals(10480,first.grid.getValueAt(0,0));
                first.next.doClick();
                assertEquals(10492,first.grid.getValueAt(0,0));
                assertFalse(first.busy);
                var second=app.open(app.current(),"store","SELECT * FROM store.orders WHERE ",null);
                second.editor.setCaretPosition(second.editor.getText().length());
                var suggestions=new Cql.Suggestions(second).getCompletions(second.editor);
                assertTrue(suggestions.stream().anyMatch(c->c.getInputText().equals("order_id")));
                try { app.library.set("theme","Dark"); } catch(Exception e) {throw new RuntimeException(e);}
                app.applyTheme();
                assertEquals(12,first.grid.getRowCount());
                assertTrue(com.formdev.flatlaf.FlatLaf.isLafDark());
                try {
                    app.library.set("restore","true");
                    app.library.saveDrafts(app.tabs);
                    app.library.restore(app,first.link);
                    assertEquals(3,app.tabs.getTabCount());
                    assertEquals(second.editor.getText(),app.selected().editor.getText());
                    app.selected().dirty=false;
                    app.close(app.selected());
                } catch(Exception e) { throw new RuntimeException(e); }
                var tab=app.tabs.getAccessibleContext().getAccessibleChild(app.tabs.indexOfComponent(second)).getAccessibleContext();
                second.caption.setText("orders.cql");
                assertEquals("orders.cql",tab.getAccessibleName());
                assertTrue(app.close(second));
                assertEquals("orders.cql",tab.getAccessibleName());
                first.editor.append(" ");
                assertEquals(0,first.grid.getRowCount());
                assertTrue(first.cache.isEmpty());
                assertFalse(first.upload.isEnabled());
                assertFalse(first.generate.isEnabled());
                assertNotNull(first.caption.getIcon());
                first.request(()->{Thread.sleep(15000);return "late";},r->fail("Cancelled task published a result"),()->fail("Cancelled task reported a failure"));
                first.stop();
            });
            Thread.sleep(250);
            SwingUtilities.invokeAndWait(()->{
                assertFalse(first.busy);
                assertTrue(first.status.getText().startsWith("Stopped"));
            });
            Path csv=Files.writeString(temp.resolve("rows.csv"),"id,region\n50,Delhi\n51,Paris\n");
            var wizard=new Importer(first,new Importer.Source(csv,"CSV","UTF-8",',',true));
            wizard.mapping.put("order_id","id");wizard.mapping.put("region","region");
            wizard.scan(false); assertEquals(0,wizard.failed);assertEquals(2,wizard.processed);
            wizard.scan(true);
            assertEquals("Paris",((Demo)first.link.db).data.get(51)[2]);
            Files.writeString(csv,"id,region\n52,Oslo\n");
            assertThrows(java.io.IOException.class,()->wizard.scan(true));
            assertFalse(((Demo)first.link.db).data.containsKey(52));
            var bad=new Importer(first,wizard.source);
            bad.mapping.put("order_id","region");
            bad.scan(false);
            assertEquals(1,bad.failed);
            assertThrows(java.io.IOException.class,()->bad.scan(true));
        } finally {
            SwingUtilities.invokeAndWait(()->{
                if(app!=null) {
                    if(first!=null) first.stop();
                    app.dispose();
                    try {app.library.close();} catch(Exception e){throw new RuntimeException(e);}
                }
            });
            System.setProperty("user.home",home);
        }
    }
}
