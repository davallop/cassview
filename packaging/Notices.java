import java.nio.file.*;
import java.util.jar.*;
import java.util.*;

class Notices {
    public static void main(String[] args)throws Exception{
        var app=Path.of(args[0]);
        for(String file:List.of("LICENSE","NOTICE","CREDITS.md","THIRD_PARTY_NOTICES.md","docs/dependencies-0.10.csv")){
            var src=Path.of(file);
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
                        Files.createDirectories(folder);
                        try(var in=jar.getInputStream(entry)){
                            Files.copy(in,folder.resolve((++i)+"-"+name.replaceAll("[^a-zA-Z0-9._-]","_")),StandardCopyOption.REPLACE_EXISTING);
                        }
                    }
                    if(i==0)System.out.println("Review upstream notices for "+path.getFileName());
                }
            }
        }
    }
}
