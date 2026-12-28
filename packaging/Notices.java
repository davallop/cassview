import java.nio.file.*;
import java.security.MessageDigest;
import java.util.jar.*;
import java.util.*;

class Notices {
    static Map<String,String> supplements(Path app,boolean verify)throws Exception{
        var source=Path.of("packaging/notices");
        var dest=app.resolve("third-party/upstream");
        var groups=new HashSet<String>();
        var files=new HashSet<Path>();
        var sha=MessageDigest.getInstance("SHA-256");
        for(String line:Files.readAllLines(source.resolve("sources.tsv"))){
            var fields=line.split("\\t",-1);
            if(fields.length!=3 || !fields[2].startsWith("https://"))
                throw new IllegalArgumentException("Invalid notice source: "+line);
            var path=Path.of(fields[1]);
            if(path.isAbsolute() || path.getNameCount()<2 || !path.equals(path.normalize()) ||
               path.startsWith("..") || !files.add(path))
                throw new IllegalArgumentException("Invalid or repeated notice path: "+path);
            groups.add(path.getName(0).toString());
            var input=(verify?dest:source).resolve(path);
            if(Files.size(input)==0 || !HexFormat.of().formatHex(sha.digest(Files.readAllBytes(input))).equals(fields[0]))
                throw new IllegalStateException("Notice checksum mismatch: "+input);
        }
        var mapping=new TreeMap<String,String>();
        for(String line:Files.readAllLines(source.resolve("libraries.tsv"))){
            var pair=line.split("\\t",-1);
            if(pair.length!=2 || !groups.contains(pair[1]) || mapping.put(pair[0],pair[1])!=null)
                throw new IllegalArgumentException("Invalid notice mapping: "+line);
        }
        if(!groups.equals(new HashSet<>(mapping.values())))throw new IllegalStateException("Unmapped notice directory");
        files.add(Path.of("libraries.tsv"));
        files.add(Path.of("sources.tsv"));
        for(var path:files){
            var target=dest.resolve(path);
            if(!verify){
                Files.createDirectories(target.getParent());
                Files.copy(source.resolve(path),target,StandardCopyOption.REPLACE_EXISTING);
            }else if(Files.mismatch(source.resolve(path),target)!=-1){
                throw new IllegalStateException("Packaged notice differs: "+target);
            }
        }
        return mapping;
    }

    public static void main(String[] args)throws Exception{
        var app=Path.of(args[0]);
        boolean verify=args.length==2 && args[1].equals("--verify");
        var remaining=supplements(app,verify);
        for(String file:List.of("LICENSE","NOTICE","CREDITS.md","THIRD_PARTY_NOTICES.md","docs/dependencies.csv")){
            var src=Path.of(file);
            if(verify){
                if(Files.mismatch(src,app.resolve(src))!=-1)throw new IllegalStateException("Mismatch: "+file);
                continue;
            }
            Files.createDirectories(app.resolve(src).getParent());
            Files.copy(src,app.resolve(src),StandardCopyOption.REPLACE_EXISTING);
        }
        try(var jars=Files.list(app.resolve("lib"))){
            for(var path:jars.filter(p->p.toString().endsWith(".jar")).toList()){
                try(var jar=new JarFile(path.toFile())){
                    var folder=app.resolve("third-party").resolve(path.getFileName());
                    int i=0;
                    for(var entry:Collections.list(jar.entries())){
                        if(entry.isDirectory()||!entry.getName().matches("(?i)(.*/)?(licen[cs]e|notice|copyright|copying).*"))continue;
                        var name=entry.getName().substring(entry.getName().lastIndexOf('/')+1);
                        if(name.endsWith(".class"))continue;
                        var target=folder.resolve((++i)+"-"+name.replaceAll("[^a-zA-Z0-9._-]","_"));
                        try(var in=jar.getInputStream(entry)){
                            if(verify){
                                if(!Arrays.equals(in.readAllBytes(),Files.readAllBytes(target)))
                                    throw new IllegalStateException("Packaged notice differs: "+target);
                            }else{
                                Files.createDirectories(folder);
                                Files.copy(in,target,StandardCopyOption.REPLACE_EXISTING);
                            }
                        }
                    }
                    if(remaining.remove(path.getFileName().toString())==null && i==0)
                        throw new IllegalStateException("Missing upstream notice for "+path.getFileName());
                }
            }
        }
        if(!remaining.isEmpty())throw new IllegalStateException("Outdated notice mappings: "+remaining.keySet());
    }
}
