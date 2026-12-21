package app.cassview;

import java.sql.*;
import java.util.*;
import java.util.concurrent.*;
import javax.swing.*;

final class Recovery {
    private final CassView app;
    private final javax.swing.Timer timer;
    private final ExecutorService writer=Executors.newSingleThreadExecutor(
        Thread.ofPlatform().daemon(true).name("cassview-drafts").factory());
    private volatile long generation;
    private boolean enabled;
    Recovery(CassView app) {
        this.app=app;enabled=app.library.restoreEnabled();
        timer=new javax.swing.Timer(2000,e->checkpoint());
        timer.setRepeats(false);
    }
    void changed(){
        // Bound the delay even when typing continuously.
        if(enabled&&!timer.isRunning()&&!writer.isShutdown())timer.start();
    }
    void checkpoint(){
        if(!enabled)return;
        long id=++generation;
        var profiles=Set.copyOf(app.links.keySet());
        var drafts=Library.capture(app.tabs);
        writer.execute(()->{
            if(id!=generation)return;
            try(var db=DriverManager.getConnection("jdbc:sqlite:"+app.dir.resolve("library.db"))){
                Library.replace(db,profiles,drafts);
            } catch(SQLException ex) {
                SwingUtilities.invokeLater(()->{
                    if(id==generation){
                        app.diagnostics.record(ex);
                        app.status.setText("Draft recovery failed. Save your queries to files.");
                    }
                });
            }
        });
    }
    void drain() throws Exception {
        timer.stop();
        writer.submit(()->{}).get(5,TimeUnit.SECONDS);
    }
    void configure(boolean active)throws Exception {
        if(enabled==active)return;
        drain();
        if(!active)app.library.execute("DELETE FROM drafts");
        app.library.set("restore",Boolean.toString(active));
        enabled=active;
        changed();
    }
    void discard(String profile)throws Exception {
        drain();
        app.library.execute("DELETE FROM drafts WHERE profile=?",profile);
        changed();
    }
    void finish() throws Exception {
        drain();
        if(enabled)app.library.checkpoint(app.tabs,Set.copyOf(app.links.keySet()));
        writer.shutdown();
    }
    void dispose(){timer.stop();writer.shutdown();}
}
