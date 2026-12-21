package app.cassview;

import java.io.*;
import java.nio.file.*;
import java.util.*;

record Profile(String name, String hosts, int port, String dc, String user, boolean tls, String environment, Route route) {
    record Route(String ca,String client,String jump,String user,int port,String key,String knownHosts) {
        static final Route DIRECT=new Route("","","","",22,"","");
        boolean advanced(){return !equals(DIRECT);}
        static Route load(Properties p,String k) {
            return new Route(p.getProperty(k+"ca",""),p.getProperty(k+"client",""),p.getProperty(k+"jump",""),
                    p.getProperty(k+"sshUser",""),Integer.parseInt(p.getProperty(k+"sshPort","22")),
                    p.getProperty(k+"identity",""),p.getProperty(k+"knownHosts",""));
        }
        void save(Properties p,String k) {
            if(!advanced())return;
            p.setProperty(k+"ca",ca);p.setProperty(k+"client",client);p.setProperty(k+"jump",jump);
            p.setProperty(k+"sshUser",user);p.setProperty(k+"sshPort",Integer.toString(port));
            p.setProperty(k+"identity",key);p.setProperty(k+"knownHosts",knownHosts);
        }
        Transport transport(char[] password) {return new Transport(ca,client,password,jump,user,port,key,knownHosts);}
    }
    Profile(String name, String hosts, int port, String dc, String user, boolean tls, String environment) {
        this(name,hosts,port,dc,user,tls,environment,Route.DIRECT);
    }
    Profile(String name, String hosts, int port, String dc, String user, boolean tls) {
        this(name, hosts, port, dc, user, tls, "Production");
    }
    Profile {
        if (name.isBlank() || dc.isBlank() || port < 1 || port > 65535 ||
                Arrays.stream(hosts.split(",", -1)).anyMatch(String::isBlank))
            throw new IllegalArgumentException("Enter a name, hosts, valid port and data center.");
    }

    static List<Profile> load(Path path) throws IOException {
        if (!Files.exists(path)) return List.of();
        Properties p = new Properties();
        try (var in = Files.newInputStream(path)) { p.load(in); }
        var profiles = new ArrayList<Profile>();
        for (int i = 0; i < Integer.parseInt(p.getProperty("count")); i++) {
            String k = i + ".";
            profiles.add(new Profile(p.getProperty(k+"name"), p.getProperty(k+"hosts"),
                Integer.parseInt(p.getProperty(k+"port")), p.getProperty(k+"dc"),
                p.getProperty(k+"user"), Boolean.parseBoolean(p.getProperty(k+"tls")),
                p.getProperty(k+"environment","Production"),Route.load(p,k)));
        }
        return profiles;
    }

    static void save(Path path, Collection<Profile> profiles) throws IOException {
        Properties p = new Properties();
        p.setProperty("count", String.valueOf(profiles.size()));
        int i = 0;
        for (Profile v : profiles) {
            String k = i++ + ".";
            p.setProperty(k+"name", v.name);
            p.setProperty(k+"hosts", v.hosts);
            p.setProperty(k+"port", String.valueOf(v.port));
            p.setProperty(k+"dc", v.dc);
            p.setProperty(k+"user", v.user);
            p.setProperty(k+"tls", String.valueOf(v.tls));
            p.setProperty(k+"environment", v.environment);
            v.route.save(p,k);
        }
        Files.createDirectories(path.getParent());
        Path tmp = Files.createTempFile(path.getParent(), "profiles", ".tmp");
        try (var out = Files.newOutputStream(tmp)) { p.store(out, "CassView"); }
        Files.move(tmp, path, StandardCopyOption.REPLACE_EXISTING);
    }

    public String toString() { return name; }
}
