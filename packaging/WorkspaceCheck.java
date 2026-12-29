package app.cassview;

import java.nio.file.*;
import java.sql.*;
import java.util.List;

// Run in a separate JVM for each version, always against a temporary fixture.
public class WorkspaceCheck {
    public static void main(String[] args) throws Exception {
        var root=Path.of(args[1]);
        var dir=root.resolve("fixture");
        var profiles=dir.resolve("profiles.properties");
        var reader=new Profile("Upgrade","localhost",9042,"datacenter1","reader",true,"Testing");
        var writer=new Profile("Upgrade","localhost",9042,"datacenter1","writer",true,"Testing");
        if(args[0].equals("seed")){
            Files.createDirectory(dir);
            Profile.save(profiles,List.of(reader));
            try(var lib=new Library(dir)){
                lib.set("history","true");
                lib.set("days","30");
                lib.set("restore","true");
                lib.set("theme","Dark");
                lib.remember(reader);
                lib.remember(writer);
                lib.add("History","Upgrade","shop","","","","SELECT 1");
                lib.add("Favorite","Upgrade","shop","Queries","Orders","sample","SELECT 2");
                lib.execute("INSERT INTO drafts VALUES('Upgrade','shop','SELECT 3')");
            }
        }else if(!args[0].equals("check") || !Files.isRegularFile(profiles)){
            throw new IllegalArgumentException("Expected a seeded fixture.");
        }
        try(var lib=new Library(dir)){
            if(!lib.restoreEnabled() || !"true".equals(lib.get("history","")) ||
               !"30".equals(lib.get("days","")) || !"Dark".equals(lib.get("theme","")) ||
               !lib.accounts().equals(List.of(reader,writer)) || !Profile.load(profiles).equals(List.of(reader)))
                throw new AssertionError("Profile, account or settings mismatch");
        }
        try(var db=DriverManager.getConnection("jdbc:sqlite:"+dir.resolve("library.db"));var stmt=db.createStatement()){
            try(var rs=stmt.executeQuery("PRAGMA integrity_check")){
                if(!rs.next() || !"ok".equals(rs.getString(1)))throw new AssertionError("SQLite integrity check failed");
            }
            for(String query:List.of(
                    "SELECT count(*) FROM items WHERE kind='History' AND cql='SELECT 1'",
                    "SELECT count(*) FROM items WHERE kind='Favorite' AND folder='Queries' AND name='Orders' AND cql='SELECT 2'",
                    "SELECT count(*) FROM drafts WHERE profile='Upgrade' AND ks='shop' AND cql='SELECT 3'")){
                try(var rs=stmt.executeQuery(query)){
                    if(!rs.next() || rs.getInt(1)!=1)throw new AssertionError("Lost or duplicated fixture data");
                }
            }
        }
        System.out.println("Workspace "+args[0]+" passed with CassView "+Release.VERSION);
    }
}
