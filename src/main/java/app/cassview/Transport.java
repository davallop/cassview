package app.cassview;

import com.datastax.oss.driver.api.core.metadata.EndPoint;
import com.datastax.oss.driver.api.core.ssl.SslEngineFactory;
import java.net.*;
import java.nio.file.*;
import java.security.KeyStore;
import java.security.cert.CertificateFactory;
import java.util.*;
import javax.net.ssl.*;
import javax.swing.*;
import static app.cassview.Ui.*;

record Transport(String ca,String client,char[] pass,String jump,String user,int port,String key,String knownHosts) {
    Transport(String ca,String client,char[] pass,String jump,String user,int port,String key) {
        this(ca,client,pass,jump,user,port,key,"");
    }
    boolean tunnel() {return !jump.isEmpty();}
    boolean custom() {return tunnel()||!ca.isEmpty()||!client.isEmpty();}
    void validate(Profile profile) {
        if(custom()&&!profile.tls()) throw new IllegalArgumentException("Enable TLS for advanced connections.");
        if(!tunnel()&&(!user.isBlank()||!key.isBlank()||!knownHosts.isBlank())) throw new IllegalArgumentException("Enter an SSH host.");
        if(knownHosts.chars().anyMatch(c->c=='"'||c=='%'||Character.isISOControl(c)))
            throw new IllegalArgumentException("Invalid known_hosts path.");
        if(tunnel()&&(!jump.matches("[a-zA-Z0-9][a-zA-Z0-9.-]*")||!user.matches("[a-zA-Z0-9_][a-zA-Z0-9_.-]*")
                ||!profile.hosts().matches("[a-zA-Z0-9][a-zA-Z0-9.-]*")||port<1||port>65535))
            throw new IllegalArgumentException("SSH requires a valid user, jump host, port and one Cassandra DNS name or IPv4 address.");
    }

    SSLContext context() throws Exception {
        if(ca.isEmpty()&&client.isEmpty()) return SSLContext.getDefault();
        TrustManager[] trust=null;
        if(!ca.isEmpty()) {
            var store=KeyStore.getInstance("PKCS12");store.load(null,null);
            try(var in=Files.newInputStream(Path.of(ca))) {
                int i=0;
                for(var cert:CertificateFactory.getInstance("X.509").generateCertificates(in))
                    store.setCertificateEntry("authority-"+i++,cert);
                if(i==0) throw new IllegalArgumentException("No certificates in CA file.");
            }
            var factory=TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
            factory.init(store);trust=factory.getTrustManagers();
        }
        KeyManager[] keys=null;
        if(!client.isEmpty()) {
            var store=KeyStore.getInstance("PKCS12");
            try(var in=Files.newInputStream(Path.of(client))) {store.load(in,pass);}
            boolean found=false;
            for(String alias:Collections.list(store.aliases())) if(store.entryInstanceOf(alias,KeyStore.PrivateKeyEntry.class))found=true;
            if(!found) throw new IllegalArgumentException("Client PKCS#12 must contain a private key.");
            var factory=KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
            factory.init(store,pass);keys=factory.getKeyManagers();
        }
        SSLContext context=SSLContext.getInstance("TLS");
        context.init(keys,trust,null);
        return context;
    }

    record VerifiedTunnel(SSLContext context,Profile profile,InetSocketAddress local) implements SslEngineFactory {
        public SSLEngine newSslEngine(EndPoint endpoint) {
            if(!local.equals(endpoint.resolve())) throw new IllegalStateException("Endpoint outside SSH tunnel.");
            var engine=context.createSSLEngine(profile.hosts(),profile.port());
            engine.setUseClientMode(true);
            var params=engine.getSSLParameters();params.setEndpointIdentificationAlgorithm("HTTPS");engine.setSSLParameters(params);
            return engine;
        }
        public void close() {}
    }

    List<String> command(Profile p,int localPort) {
        validate(p);
        String exe=System.getProperty("os.name").startsWith("Windows")?
                Path.of(System.getenv("SystemRoot"),"System32","OpenSSH","ssh.exe").toString():"/usr/bin/ssh";
        var args=new ArrayList<>(List.of(exe,"-F","none","-N","-T","-o","BatchMode=yes","-o","StrictHostKeyChecking=yes",
                "-o","ExitOnForwardFailure=yes","-o","ConnectTimeout=8","-o","ServerAliveInterval=20","-p",""+port,
                "-L","127.0.0.1:"+localPort+":"+p.hosts()+":"+p.port()));
        if(!key.isEmpty())args.addAll(List.of("-o","IdentitiesOnly=yes","-i",Path.of(key).toAbsolutePath().toString()));
        if(!knownHosts.isEmpty()) {
            String file=Path.of(knownHosts).toAbsolutePath().toString().replace('\\','/');
            args.addAll(List.of("-o","UserKnownHostsFile=\""+file+"\"","-o","GlobalKnownHostsFile=none"));
        }
        args.add(user+"@"+jump);
        return args;
    }

    record Forward(Process process,InetSocketAddress local) implements AutoCloseable {
        public void close(){process.destroy();}
    }

    Forward start(Profile p) throws Exception {
        InetSocketAddress local;
        try(var socket=new ServerSocket(0,1,InetAddress.getByName("127.0.0.1"))) {
            local=(InetSocketAddress)socket.getLocalSocketAddress();
        }
        var process=new ProcessBuilder(command(p,local.getPort())).redirectError(ProcessBuilder.Redirect.DISCARD)
                .redirectOutput(ProcessBuilder.Redirect.DISCARD).start();
        try {
            for(int i=0;i<100&&process.isAlive();i++) {
                try(var probe=new Socket()) {
                    probe.connect(local,100);
                    if(process.isAlive())return new Forward(process,local);
                } catch(java.io.IOException unavailable) {Thread.sleep(100);}
            }
            throw new IllegalStateException("SSH tunnel failed. Check OpenSSH, known_hosts, the key and forwarding permissions.");
        } catch(Exception failure) {process.destroy();throw failure;}
    }

    static class Form {
        final JTextField ca=new JTextField(22),client=new JTextField(22),jump=new JTextField(),user=new JTextField(),
                port=new JTextField("22"),key=new JTextField(22),knownHosts=new JTextField(22);
        final JPasswordField password=new JPasswordField();
        Form() {
            named(ca,"CA certificate bundle");
            named(client,"Client certificate file");
            named(password,"Client certificate password");
            named(jump,"SSH jump host");
            named(user,"SSH username");
            named(port,"SSH port");
            named(key,"SSH identity file");
            named(knownHosts,"SSH known hosts file");
        }
        JPanel file(JTextField field) {
            var browse=button("Browse…",()->{
                var chooser=new JFileChooser();
                if(chooser.showOpenDialog(field)==JFileChooser.APPROVE_OPTION) field.setText(chooser.getSelectedFile().getAbsolutePath());
            });
            return bar(field,named(browse,"Browse for "+field.getAccessibleContext().getAccessibleName()));
        }
        void fill(Profile.Route route) {
            ca.setText(route.ca()); client.setText(route.client()); jump.setText(route.jump());
            user.setText(route.user());port.setText(""+route.port());key.setText(route.key());
            knownHosts.setText(route.knownHosts());password.setText("");
        }
        void reset(){fill(Profile.Route.DIRECT);}
        Profile.Route route() {
            int number=22;
            if(!jump.getText().isBlank()) try {number=Integer.parseInt(port.getText().strip());}
            catch(NumberFormatException e){throw new IllegalArgumentException("Enter an SSH port between 1 and 65535.");}
            return new Profile.Route(ca.getText().strip(),client.getText().strip(),jump.getText().strip(),
                    user.getText().strip(),number,key.getText().strip(),knownHosts.getText().strip());
        }
        void controls(JCheckBox tls,JComboBox<String> mode,JButton button) {
            boolean active=route().advanced();
            if(active) {tls.setSelected(true);mode.setSelectedIndex(0);}
            tls.setEnabled(!active);mode.setEnabled(!active);
            button.setText(!jump.getText().isBlank()?"SSH + TLS…":active?"Custom TLS…":"Advanced…");
        }
        void edit(CassView owner,JCheckBox tls,JCheckBox save,JComboBox<String> mode,JButton button) {
            var original=route();
            char[] previous=password.getPassword();
            var tabs=new JTabbedPane();
            tabs.addTab("TLS",section("CA bundle (PEM / DER)",file(ca),
                    "Client identity (PKCS#12)",file(client),"Identity password",password,
                    "Leave the CA blank for default trust."));
            tabs.addTab("SSH",section("Jump host",jump,bar(new JLabel("User"),user,new JLabel("Port"),port),
                    "Identity file (optional)",file(key),"Known hosts file (optional)",file(knownHosts),
                    "One Cassandra host. Requires TLS and a trusted SSH host key."));
            try {
                while(ask(owner,"Connection transport",new Object[]{tabs,button("Clear settings",this::reset),
                        "Profiles can save paths and SSH settings. Passwords are excluded."},"Apply")) {
                    try {
                        var next=route();
                        next.transport(new char[0]).validate(new Profile("Check","localhost",9042,"dc","",true));
                        if(next.advanced()&&!next.equals(original))save.setSelected(false);
                        controls(tls,mode,button);
                        return;
                    } catch(IllegalArgumentException ex){error(owner,ex);}
                }
                fill(original);password.setText(new String(previous));
            } finally {Arrays.fill(previous,'\0');}
        }
        private JPanel section(Object... rows) {
            var panel=new JPanel();
            panel.setLayout(new BoxLayout(panel,BoxLayout.Y_AXIS));
            panel.setBorder(BorderFactory.createEmptyBorder(12,12,12,12));
            for(Object row:rows) {
                var c=row instanceof String s?new JLabel(s):(JComponent)row;
                c.setAlignmentX(0);
                if(c instanceof JTextField)c.setMaximumSize(new java.awt.Dimension(Integer.MAX_VALUE,32));
                if(c instanceof JPanel)c.setMaximumSize(new java.awt.Dimension(Integer.MAX_VALUE,48));
                panel.add(c);panel.add(Box.createVerticalStrut(5));
            }
            return panel;
        }
        Transport read() {
            return route().transport(password.getPassword());
        }
    }
}
