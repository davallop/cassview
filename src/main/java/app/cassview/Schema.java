package app.cassview;

import java.awt.*;
import java.util.*;
import java.util.List;
import javax.swing.*;
import javax.swing.table.*;
import static app.cassview.Ui.*;

class Schema {
    static final String[] types="text uuid timeuuid int bigint timestamp date time double float decimal boolean ascii varchar smallint tinyint varint inet blob duration".split(" ");
    record Column(String name,String type,String role,String order) {}
    static String id(String name) {
        if(!name.matches("[a-zA-Z][a-zA-Z0-9_]{0,47}"))
            throw new IllegalArgumentException("Use a letter followed by up to 47 letters, digits or underscores.");
        return Table.quote(name);
    }
    static String keyspaceSql(String name,String replication,boolean durable) {
        var entries=new LinkedHashMap<String,Integer>();
        for(String pair:replication.split(",",-1)) {
            String[] parts=pair.strip().split("=",-1);
            if(parts.length!=2||!parts[0].matches("[a-zA-Z0-9_.-]+")||parts[0].equalsIgnoreCase("class"))
                throw new IllegalArgumentException("Enter dataCenter=replicas pairs.");
            int n=Integer.parseInt(parts[1]);
            if(n<1||entries.put(parts[0],n)!=null) throw new IllegalArgumentException("Use unique data centers and positive replica counts.");
        }
        var result=new StringBuilder("CREATE KEYSPACE "+id(name)+"\nWITH replication = {'class': 'NetworkTopologyStrategy'");
        entries.forEach((dc,n)->result.append(", '").append(dc).append("': ").append(n));
        return result+"}\nAND durable_writes = "+durable+";";
    }
    static String tableSql(String ks,String name,List<Column> columns,int ttl,int gc,String compaction,String compression) {
        var pk=new ArrayList<String>(); var ck=new ArrayList<String>(); var order=new ArrayList<String>();
        var declarations=new ArrayList<String>();
        var seen=new HashSet<String>();
        boolean hasStatic=false;
        for(var c:columns) {
            String col=id(c.name());
            if(!seen.add(col)||!List.of(types).contains(c.type())) throw new IllegalArgumentException("Invalid type or duplicate column.");
            switch(c.role()) {
                case "Partition" -> pk.add(col);
                case "Clustering" -> { ck.add(col); order.add(col+(c.order().equals("DESC")?" DESC":" ASC")); }
                case "Static" -> hasStatic=true;
                case "Regular" -> {}
                default -> throw new IllegalArgumentException("Unknown column role.");
            }
            declarations.add(col+" "+c.type()+(c.role().equals("Static")?" STATIC":""));
        }
        if(pk.isEmpty()||hasStatic&&ck.isEmpty()) throw new IllegalArgumentException("Set a partition key. Static columns also require a clustering key.");
        declarations.add("PRIMARY KEY (("+String.join(", ",pk)+")"+(ck.isEmpty()?"":", "+String.join(", ",ck))+")");
        var opts=new ArrayList<String>();
        if(!order.isEmpty()) opts.add("CLUSTERING ORDER BY ("+String.join(", ",order)+")");
        if(ttl>0) opts.add("default_time_to_live = "+ttl);
        if(gc>=0) opts.add("gc_grace_seconds = "+gc);
        if(!compaction.equals("Default")) opts.add("compaction = {'class': '"+compaction+"'}");
        if(!compression.equals("Default")) opts.add("compression = {'class': '"+compression+"'}");
        return "CREATE TABLE "+Table.quote(ks)+"."+id(name)+" (\n  "+String.join(",\n  ",declarations)+"\n)"+
            (opts.isEmpty()?"":"\nWITH "+String.join("\nAND ",opts))+";";
    }

    static void keyspace(CassView app, Link link) {
        var name=new JTextField(32); var dc=new JTextField("datacenter1=3");
        var durable=new JCheckBox("Durable writes",true);
        while(ask(app,"Create keyspace · "+link,new Object[]{"Name",name,
            "NetworkTopologyStrategy · DC=replicas,DC=replicas",dc,durable},"Preview CQL")) try {
            if(preview(app,link,keyspaceSql(name.getText(),dc.getText(),durable.isSelected()))) return;
        } catch(Exception e) { error(app,e); }
    }

    static void table(CassView app, Link link) {
        var ks=new JComboBox<>(link.db.spaces().toArray(String[]::new)); var name=new JTextField(18);
        if(app.selected()!=null && app.selected().link==link) ks.setSelectedItem(app.selected().ks());
        var data=new DefaultTableModel(new Object[][]{{"id","uuid","Partition","ASC"}},new Object[]{"Name","Type","Role","Order"});
        var grid=new JTable(data); grid.putClientProperty("terminateEditOnFocusLost",true);
        String[][] options={types,{"Partition","Clustering","Regular","Static"},{"ASC","DESC"}};
        for(int i=0;i<options.length;i++)
            grid.getColumnModel().getColumn(i+1).setCellEditor(new DefaultCellEditor(new JComboBox<>(options[i])));
        var scroll=new JScrollPane(grid); scroll.setPreferredSize(new Dimension(620,210));
        var ttl=new JSpinner(new SpinnerNumberModel(0,0,Integer.MAX_VALUE,1));
        var gc=new JSpinner(new SpinnerNumberModel(-1,-1,Integer.MAX_VALUE,1));
        var compaction=new JComboBox<>(new String[]{"Default","SizeTieredCompactionStrategy","LeveledCompactionStrategy","TimeWindowCompactionStrategy"});
        var compression=new JComboBox<>(new String[]{"Default","LZ4Compressor","SnappyCompressor","DeflateCompressor"});
        var actions=bar(button("+ Column",()->data.addRow(new Object[]{"","text","Regular","ASC"})),
            button("Remove",()->{if(grid.getSelectedRow()>=0)data.removeRow(grid.getSelectedRow());}));
        while(ask(app,"Create table · "+link,new Object[]{bar(new JLabel("Keyspace"),ks,new JLabel("Table"),name),
            scroll,actions,"Compaction",compaction,"Compression",compression,
            bar(new JLabel("TTL (s)"),ttl,new JLabel("GC grace (s, -1 for default)"),gc)},"Preview CQL")) try {
            if(grid.isEditing()) grid.getCellEditor().stopCellEditing();
            ttl.commitEdit(); gc.commitEdit();
            if(ks.getSelectedItem()==null) throw new IllegalArgumentException("Create a keyspace first.");
            List<Column> columns=new ArrayList<>();
            for(int i=0;i<data.getRowCount();i++) columns.add(new Column((String)data.getValueAt(i,0),
                (String)data.getValueAt(i,1),(String)data.getValueAt(i,2),(String)data.getValueAt(i,3)));
            if(preview(app,link,tableSql(ks.getSelectedItem().toString(),name.getText(),columns,
                (Integer)ttl.getValue(),(Integer)gc.getValue(),compaction.getSelectedItem().toString(),compression.getSelectedItem().toString()))) return;
        } catch(Exception e) { error(app,e); }
    }

    static boolean preview(CassView app,Link link,String sql) {
        if(link.db instanceof Demo) {
            app.open(link,"",sql,null); return true;
        }
        if(!link.approve(app,sql)) return false;
        Query tab=app.open(link,"",sql,null);
        tab.task(()->{link.db.run(sql);return link.db.tables();},tables->{
            link.tables=tables;
            if(app.current()==link) app.schema();
            for(var c:app.tabs.getComponents()) if(c instanceof Query q && q.link==link) q.refresh();
            tab.status.setText("Schema updated");
        });
        return true;
    }
}
