package app.cassview;

import java.io.*;
import java.nio.file.*;
import java.time.Instant;
import java.util.ArrayDeque;
import javax.swing.*;

final class Diagnostics {
    final Path file;
    private final ArrayDeque<String> recent=new ArrayDeque<>();
    boolean enabled;
    Diagnostics(Path dir,boolean enabled) {this.file=dir.resolve("events.log");this.enabled=enabled;}
    static String category(Throwable failure) {
        for(int i=0;i<12&&failure!=null;i++,failure=failure.getCause()){
            if(failure instanceof com.datastax.oss.driver.api.core.DriverTimeoutException||
                    failure instanceof java.util.concurrent.TimeoutException)return "TIMEOUT";
            if(failure instanceof com.datastax.oss.driver.api.core.AllNodesFailedException||
                    failure instanceof java.net.ConnectException)return "CONNECTION";
            if(failure instanceof javax.net.ssl.SSLException)return "TLS";
            if(failure instanceof java.sql.SQLException)return "LOCAL_DATABASE";
            if(failure instanceof IOException)return "FILE_OR_NETWORK";
            if(failure instanceof com.datastax.oss.driver.api.core.DriverException)return "DATABASE";
            if(failure instanceof IllegalArgumentException)return "INPUT";
        }
        return "APPLICATION";
    }
    synchronized void record(Throwable failure) {
        String entry=Instant.now()+"  "+category(failure);
        recent.addFirst(entry);
        while(recent.size()>50)recent.removeLast();
        if(!enabled)return;
        try {
            if(Files.exists(file)&&Files.size(file)>=65536)
                Files.move(file,file.resolveSibling("events.previous.log"),StandardCopyOption.REPLACE_EXISTING);
            Files.writeString(file,entry+"\n",StandardOpenOption.CREATE,StandardOpenOption.APPEND,LinkOption.NOFOLLOW_LINKS);
        } catch(IOException ex){enabled=false;recent.addFirst("Log unavailable. File logging stopped.");}
    }
    void show(CassView app) {
        var info=recent.isEmpty()?"No errors in this session.":String.join("\n",recent);
        JOptionPane.showMessageDialog(app,new Object[]{"Recent errors · current session",Ui.text(info),
                enabled?"File logging enabled in the CassView data folder.":"File logging disabled.",
                "Only timestamps and categories are recorded."},"Diagnostics",JOptionPane.PLAIN_MESSAGE);
    }
}
