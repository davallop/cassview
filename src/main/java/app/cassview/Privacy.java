package app.cassview;

import java.io.*;
import java.nio.file.*;
import java.nio.file.attribute.*;
import java.util.concurrent.*;
import java.util.regex.Pattern;

final class Privacy {
    private static final Pattern SECRET=Pattern.compile("(?i)password|passwd|secret|token\\s*[=:]|authorization:|pwd\\s*[=:]");
    static void prepare(Path dir)throws IOException{
        var store=Files.getFileStore(dir.getParent());
        if(store.supportsFileAttributeView(PosixFileAttributeView.class)){
            var mode=PosixFilePermissions.fromString("rwx------");
            Files.createDirectories(dir,PosixFilePermissions.asFileAttribute(mode));
            if(!Files.isSymbolicLink(dir))Files.setPosixFilePermissions(dir,mode);
        }else Files.createDirectories(dir);
        for(String file:new String[]{"library.db","profiles.properties","events.log","events.previous.log"}){
            Path path=dir.resolve(file);
            if(Files.isSymbolicLink(path))throw new IOException("Unexpected link in workspace.");
        }
    }

    // Never echo server payloads or file contents in persisted reports.
    static String report(Throwable e){
        return switch(Diagnostics.category(e)){
            case "TIMEOUT" -> "Request timed out. Check the server before retrying a write. Adjust timeouts in Settings.";
            case "CONNECTION" -> "Connection unavailable. Check hosts, TLS and credentials. Use Reconnect to keep your tabs.";
            case "TLS" -> "TLS negotiation failed. Check the hostname, certificate chain and client identity.";
            case "LOCAL_DATABASE" -> "Local database unavailable. Check workspace permissions, space and other running instances.";
            case "FILE_OR_NETWORK" -> "Check file permissions, file format and network availability.";
            case "DATABASE" -> "Cassandra rejected the request. Check syntax, schema, consistency and role permissions.";
            case "INPUT" -> "Invalid value. Check column types, key fields and mapping.";
            default -> "Operation failed. Check settings and review diagnostics.";
        };
    }
    static String message(Throwable e){
        while((e instanceof ExecutionException||e instanceof CompletionException)&&e.getCause()!=null)e=e.getCause();
        if(e instanceof NumberFormatException)return "Enter a valid number.";
        String s=e.getMessage();
        if(s==null||s.isBlank()||SECRET.matcher(s).find())return report(e);
        // Keep actionable application validation messages. Never display raw third-party exceptions.
        var frames=e.getStackTrace();
        if(frames.length>0&&frames[0].getClassName().startsWith("app.cassview.")
                &&(e instanceof IllegalArgumentException||e instanceof IllegalStateException||e instanceof IOException))
            return s;
        return report(e);
    }
}
