package app.cassview;

import java.nio.file.*;
import java.sql.*;
import java.util.*;
import javax.swing.*;
import javax.swing.table.*;
import java.awt.*;
import static app.cassview.Ui.*;

class Library implements AutoCloseable {
    private final Connection db;
    Library(Path dir) throws Exception {
        Files.createDirectories(dir);
        db=DriverManager.getConnection("jdbc:sqlite:"+dir.resolve("library.db"));
        try(var s=db.createStatement()) {
            s.execute("CREATE TABLE IF NOT EXISTS settings(k TEXT PRIMARY KEY,v TEXT)");
            s.execute("CREATE TABLE IF NOT EXISTS accounts(target TEXT PRIMARY KEY,profile TEXT,hosts TEXT,port INTEGER,dc TEXT,username TEXT,tls INTEGER,environment TEXT)");
            s.execute("CREATE TABLE IF NOT EXISTS drafts(profile TEXT,ks TEXT,cql TEXT)");
            s.execute("CREATE TABLE IF NOT EXISTS items(id INTEGER PRIMARY KEY,kind TEXT,created INTEGER,profile TEXT,ks TEXT,folder TEXT,name TEXT,note TEXT,cql TEXT)");
        }
        purge();
    }
    void remember(Profile p) throws SQLException {
        execute("INSERT OR REPLACE INTO accounts VALUES(?,?,?,?,?,?,?,?)",Vault.target(p),p.name(),
            p.hosts(),p.port(),p.dc(),p.user(),p.tls()?1:0,p.environment());
    }
    void forget(Profile p) throws SQLException {
        execute("DELETE FROM accounts WHERE target=?",Vault.target(p));
    }
    java.util.List<Profile> accounts() throws SQLException {
        var profiles=new ArrayList<Profile>();
        try(var stmt=db.createStatement(); var rows=stmt.executeQuery("SELECT * FROM accounts ORDER BY profile,username")) {
            while(rows.next()) profiles.add(new Profile(rows.getString("profile"),rows.getString("hosts"),
                rows.getInt("port"),rows.getString("dc"),rows.getString("username"),rows.getBoolean("tls"),
                rows.getString("environment")));
        }
        return profiles;
    }
    void execute(String sql,Object... args) throws SQLException {
        try(var p=db.prepareStatement(sql)) {
            for(int i=0;i<args.length;i++) p.setObject(i+1,args[i]);
            p.executeUpdate();
        }
    }
    String get(String key,String fallback) {
        try(var p=db.prepareStatement("SELECT v FROM settings WHERE k=?")) {
            p.setString(1,key);
            try(var r=p.executeQuery()) { return r.next()?r.getString(1):fallback; }
        } catch(SQLException e) { throw new IllegalStateException(e); }
    }
    void set(String key,String value) throws SQLException {
        execute("INSERT OR REPLACE INTO settings VALUES(?,?)",key,value);
    }
    int number(String key,int fallback,int min,int max) {
        try {
            int value=Integer.parseInt(get(key,""+fallback));
            return value>=min&&value<=max?value:fallback;
        } catch(NumberFormatException e){return fallback;}
    }
    void purge() throws SQLException {
        execute("DELETE FROM items WHERE kind='History' AND created<?",
            System.currentTimeMillis()-86400000L*number("days",30,1,3650));
    }
    boolean restoreEnabled() { return Boolean.parseBoolean(get("restore","false")); }
    record Draft(String profile,String ks,String sql){}
    static java.util.List<Draft> capture(JTabbedPane tabs) {
        var drafts=new ArrayList<Draft>();
        for(var c:tabs.getComponents()) if(c instanceof Query tab) {
            String sql=tab.editor.getText();
            if(!sql.isBlank()&&!Cql.sensitive(sql)&&(tab.table==null||!sql.equals(tab.table.select())))
                drafts.add(new Draft(tab.link.name,tab.ks(),sql));
        }
        return drafts;
    }
    void saveDrafts(JTabbedPane tabs) throws SQLException {
        var names=new HashSet<String>();
        for(var c:tabs.getComponents())if(c instanceof Query q)names.add(q.link.name);
        replace(db,names,capture(tabs));
    }
    static void replace(Connection db,Set<String> names,java.util.List<Draft> drafts) throws SQLException {
        db.setAutoCommit(false);
        try(var remove=db.prepareStatement("DELETE FROM drafts WHERE profile=?");
            var insert=db.prepareStatement("INSERT INTO drafts VALUES(?,?,?)")){
            for(String name:names){remove.setString(1,name);remove.executeUpdate();}
            for(var draft:drafts) {
                if(!names.contains(draft.profile())||Cql.sensitive(draft.sql()))continue;
                insert.setString(1,draft.profile());insert.setString(2,draft.ks());insert.setString(3,draft.sql());
                insert.executeUpdate();
            }
            db.commit();
        } catch(SQLException e) { db.rollback(); throw e; }
        finally { db.setAutoCommit(true); }
    }
    void checkpoint(JTabbedPane tabs,Set<String> names)throws SQLException {replace(db,names,capture(tabs));}
    void restore(CassView app, Link link) throws SQLException {
        if(!restoreEnabled()) return;
        try(var stmt=db.prepareStatement("SELECT ks,cql FROM drafts WHERE profile=? ORDER BY rowid")) {
            stmt.setString(1,link.name);
            try(var rows=stmt.executeQuery()) {
                while(rows.next()){
                    String query=rows.getString(2);
                    if(!Cql.sensitive(query))app.open(link,rows.getString(1),query,null).markDirty(true);
                }
            }
        }
        // Keep the checkpoint until the next successful snapshot, including after a crash during restore.
    }
    void add(String kind,String profile,String ks,String folder,String name,String note,String query) throws SQLException {
        if(Cql.sensitive(query)) {
            if(kind.equals("History")) return;
            throw new IllegalArgumentException("Statements containing PASSWORD cannot be saved as favorites.");
        }
        if(kind.equals("History")) {
            if(!get("history","false").equals("true")) return;
            purge();
        }
        execute("INSERT INTO items VALUES(NULL,?,?,?,?,?,?,?,?)",kind,System.currentTimeMillis(),profile,ks,folder,name,note,query);
    }
    void favorite(Query tab) {
        var folder=new JTextField("General"); var name=new JTextField(); var note=new JTextField();
        if(ask(tab,"Save favorite",new Object[]{"Folder",folder,"Name",name,"Description",note},"Save")) {
            try {
                if(name.getText().isBlank()) throw new IllegalArgumentException("Enter a name.");
                add("Favorites",tab.link.name,tab.ks(),folder.getText(),name.getText(),note.getText(),tab.editor.getText());
            } catch(Exception e) { error(tab,e); }
        }
    }
    void show(CassView app,String kind) {
        var model=model(new Object[0][],"ID","Date","Connection","Keyspace","Folder","Name / Status","Details","CQL");
        try {
            purge();
            try(var p=db.prepareStatement("SELECT * FROM items WHERE kind=? ORDER BY folder,id DESC")) {
                p.setString(1,kind);
                try(var r=p.executeQuery()) {
                    while(r.next()) model.addRow(new Object[]{r.getLong(1),new Timestamp(r.getLong(3)),
                        r.getString(4),r.getString(5),r.getString(6),r.getString(7),r.getString(8),r.getString(9)});
                }
            }
        } catch(Exception e) { error(app,e); return; }
        var grid=new JTable(model);
        grid.removeColumn(grid.getColumnModel().getColumn(0));
        grid.setAutoCreateRowSorter(true);
        grid.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        var search=new JTextField();
        var sort=new TableRowSorter<>(model);
        grid.setRowSorter(sort);
        watch(search,()->sort.setRowFilter(RowFilter.regexFilter("(?i)"+java.util.regex.Pattern.quote(search.getText()))));
        var panel=new JPanel(new BorderLayout());
        panel.add(bar(new JLabel("Filter"),search),BorderLayout.NORTH);
        var preview=new JTextArea(5,50);
        preview.setEditable(false); preview.setLineWrap(true);
        preview.setFont(new Font(Font.MONOSPACED,Font.PLAIN,14));
        grid.getSelectionModel().addListSelectionListener(e->{
            int i=grid.getSelectedRow();
            preview.setText(i<0?"":model.getValueAt(grid.convertRowIndexToModel(i),7).toString());
            preview.setCaretPosition(0);
        });
        if(grid.getRowCount()>0) grid.setRowSelectionInterval(0,0);
        else preview.setText(kind.equals("History")?"History is optional. Enable it in Settings to record new queries.":"Use Favorite in the editor to save your first query.");
        panel.add(new JScrollPane(grid));
        panel.add(new JScrollPane(preview),BorderLayout.SOUTH);
        panel.setPreferredSize(new Dimension(845,400));
        while(true) {
            int choice=JOptionPane.showOptionDialog(app,panel,kind,0,-1,null,
                new String[]{"Close","Delete","Open in new tab"},"Close");
            if(choice<=0) return;
            if(grid.getSelectedRow()<0) continue;
            int row=grid.convertRowIndexToModel(grid.getSelectedRow());
            if(choice==1) {
                if(ask(app,kind,"Remove selected entry?","Delete")) try {
                    execute("DELETE FROM items WHERE id=?",model.getValueAt(row,0)); model.removeRow(row);
                } catch(Exception e) { error(app,e); }
            } else {
                Link link=app.links.get(model.getValueAt(row,2));
                if(link==null) { JOptionPane.showMessageDialog(app,"Connect to the saved profile first."); continue; }
                app.open(link,(String)model.getValueAt(row,3),(String)model.getValueAt(row,7),null);
                return;
            }
        }
    }
    public void close() throws SQLException { db.close(); }
}
