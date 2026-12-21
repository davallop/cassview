package app.cassview;

import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import static org.junit.jupiter.api.Assertions.*;

@EnabledIfEnvironmentVariable(named="CASSVIEW_DISPOSABLE_DB",matches="true")
class OutageTest {
    // Drop only this driver's sockets. The real lab stays available to other clients.
    static class Relay implements AutoCloseable {
        final ServerSocket listener;
        final Set<Socket> clients=ConcurrentHashMap.newKeySet();
        final Thread acceptor;
        volatile boolean offline;
        Relay() throws IOException {
            listener=new ServerSocket(0,20,InetAddress.getByName("127.0.0.1"));
            acceptor=Thread.startVirtualThread(()->{
                while(!listener.isClosed()){
                    try {
                        var client=listener.accept();
                        clients.add(client);
                        Thread.startVirtualThread(()->relay(client));
                    }catch(IOException e){return;}
                }
            });
        }
        void relay(Socket client){
            try(client){
                if(offline)return;
                try(var server=new Socket("127.0.0.1",9042)){
                    Thread.startVirtualThread(()->copy(server,client));
                    copy(client,server);
                }
            }catch(IOException ignored){}finally{clients.remove(client);}
        }
        static void copy(Socket from,Socket to){
            try(from;to){from.getInputStream().transferTo(to.getOutputStream());}
            catch(IOException ignored){} // Expected when either side disconnects.
        }
        void cut() throws IOException {
            offline=true;
            for(var client:clients)client.close();
        }
        public void close()throws Exception{
            listener.close();acceptor.join();cut();
        }
    }

    @Test void reconnectAfterSocketLoss()throws Exception{
        String sql="SELECT cluster_name FROM system.local";
        try(var relay=new Relay();
            var db=Cluster.open(new Profile("Outage","127.0.0.1",relay.listener.getLocalPort(),
                    "datacenter1","",false,"Testing"),"")){
            String expected=System.getenv("CASSVIEW_EXPECTED_CLUSTER");
            assertEquals(expected,db.run(sql).rows()[0][0]);
            relay.cut();
            assertThrows(Exception.class,()->db.run(sql));
            relay.offline=false;
            long deadline=System.nanoTime()+TimeUnit.SECONDS.toNanos(30);
            while(true){
                try {assertEquals(expected,db.run(sql).rows()[0][0]);break;}
                catch(Exception e){
                    if(System.nanoTime()>deadline)throw e;
                    Thread.sleep(250);
                }
            }
        }
    }
}
