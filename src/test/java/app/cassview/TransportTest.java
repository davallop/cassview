package app.cassview;

import com.datastax.oss.driver.api.core.AllNodesFailedException;
import com.datastax.oss.driver.api.core.auth.AuthenticationException;
import java.nio.file.*;
import java.security.KeyStore;
import java.security.cert.CertificateFactory;
import java.util.*;
import javax.net.ssl.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import static org.junit.jupiter.api.Assertions.*;

@EnabledIfEnvironmentVariable(named="CASSVIEW_LAB_CERT",matches=".+")
class TransportTest {
    static Transport clientSettings() {
        return new Transport(System.getenv("CASSVIEW_LAB_CERT"),System.getenv().getOrDefault("CASSVIEW_TEST_CLIENT",""),
                System.getenv().getOrDefault("CASSVIEW_TEST_CLIENT_PASSWORD","").toCharArray(),"","",22,"");
    }

    @Test @EnabledIfEnvironmentVariable(named="CASSVIEW_TEST_SSH",matches="true")
    void sshSession() throws Exception {
        var client=clientSettings();
        var tunnel=new Transport(client.ca(),client.client(),client.pass(),"127.0.0.1","lab",22288,
                System.getenv("CASSVIEW_TEST_SSH_KEY"),System.getenv("CASSVIEW_TEST_KNOWN_HOSTS"));
        Process child;
        try(var db=Cluster.open(profile(true),System.getenv("CASSVIEW_LAB_PASSWORD"),tunnel)) {
            child=db.forward().process();
            assertTrue(child.isAlive());
            assertEquals("CassViewLab4",db.run("SELECT cluster_name FROM system.local").rows()[0][0]);
        }
        assertTrue(child.waitFor(5,java.util.concurrent.TimeUnit.SECONDS));
    }
    private static Profile profile(boolean tls) {
        return new Profile("Disposable TLS","127.0.0.1",9042,"datacenter1","cassandra",tls,"Testing");
    }

    private static SSLContext context(Path certificate) throws Exception {
        var store=KeyStore.getInstance("PKCS12");
        store.load(null,null);
        try(var in=Files.newInputStream(certificate)) {
            store.setCertificateEntry("test",CertificateFactory.getInstance("X.509").generateCertificate(in));
        }
        var managers=TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
        managers.init(store);
        var context=SSLContext.getInstance("TLS");
        context.init(null,managers.getTrustManagers(),null);
        return context;
    }

    static boolean causedBy(Throwable error,Class<? extends Throwable> type) {
        for(Throwable t=error;t!=null;t=t.getCause()) if(type.isInstance(t)) return true;
        if(error instanceof AllNodesFailedException all)
            return all.getAllErrors().values().stream().flatMap(Collection::stream).anyMatch(t->causedBy(t,type));
        return false;
    }

    @Test void secureSession() throws Exception {
        var original=SSLContext.getDefault();
        try {
            var untrusted=assertThrows(Exception.class,()->{
                try(var ignored=Cluster.open(profile(true),"unused")) {}
            });
            assertTrue(causedBy(untrusted,SSLHandshakeException.class),untrusted::toString);
            var settings=clientSettings();
            try(var custom=Cluster.open(profile(true),System.getenv("CASSVIEW_LAB_PASSWORD"),settings)) {
                assertEquals("CassViewLab4",custom.run("SELECT cluster_name FROM system.local").rows()[0][0]);
                assertSame(original,SSLContext.getDefault());
            }
            SSLContext.setDefault(context(Path.of(System.getenv("CASSVIEW_LAB_CERT"))));
            if(Boolean.parseBoolean(System.getenv("CASSVIEW_TEST_MTLS"))) {
                assertThrows(Exception.class,()->{
                    try(var ignored=Cluster.open(profile(true),System.getenv("CASSVIEW_LAB_PASSWORD"))) {}
                });
            }
            try(var db=Cluster.open(profile(true),System.getenv("CASSVIEW_LAB_PASSWORD"),clientSettings())) {
                var row=db.run("SELECT cluster_name,release_version FROM system.local").rows()[0];
                assertEquals("CassViewLab4",row[0]);
                System.out.println("Authenticated TLS session: "+Arrays.toString(row));
                if(Boolean.parseBoolean(System.getenv("CASSVIEW_TEST_ROLES"))) exerciseRoles(db);
            }
            var denied=assertThrows(Exception.class,()->{
                try(var ignored=Cluster.open(profile(true),"invalid-lab-password",clientSettings())) {}
            });
            assertTrue(causedBy(denied,AuthenticationException.class),denied::toString);
            assertThrows(Exception.class,()->{
                try(var ignored=Cluster.open(profile(false),"unused")) {}
            });
        } finally { SSLContext.setDefault(original); }
    }

    static void exerciseRoles(Cluster db) {
        String name="test"+UUID.randomUUID().toString().replace("-","");
        String group=name+"group";
        db.run(Schema.keyspaceSql(name,"datacenter1=1",true));
        try {
        db.run(Roles.sql("Create role",name,"","","",null,""));
        try {
            db.run(Roles.sql("Create role",group,"","","",null,""));
            try {
                for(String op:List.of("Set password","Enable login","Grant role","Grant permission",
                        "List permissions","Revoke permission","Revoke role","Disable login")) {
                    var result=db.run(Roles.sql(op,name,group,"SELECT",name,null,UUID.randomUUID().toString()));
                    if(op.equals("List permissions")) assertTrue(result.rows().length>0);
                }
            } finally {db.run(Roles.sql("Drop role",group,"","","",null,""));}
        } finally {db.run(Roles.sql("Drop role",name,"","","",null,""));}
        } finally {db.run("DROP KEYSPACE "+name);}
    }
}
