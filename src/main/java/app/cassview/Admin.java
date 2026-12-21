package app.cassview;

import javax.swing.*;
import java.util.*;
import java.util.List;
import java.util.function.Supplier;
import static app.cassview.Ui.*;
import static app.cassview.Table.quote;

final class Admin {
    final CassView app;
    final Link link;
    final String space;
    Admin(CassView app, Link link, String space) {
        this.app=app; this.link=link; this.space=space;
    }

    void form(String title,Object[] fields,Supplier<String> generate) {
        while(ask(app,title+" · "+space,fields,"Preview CQL")) try {
            if(Schema.preview(app,link,generate.get())) return;
        } catch(Exception e) {error(app,e);}
    }

    void menu(JPopupMenu menu,Table table) {
        menu.add("View schema").addActionListener(e->show(table==null?null:new Catalog.Key(Catalog.Kind.TABLE,table.name())));
        menu.add("Compare schemas…").addActionListener(e->Compare.choose(app,link,space));
        if(space.equals("system")||space.startsWith("system_")) return;
        if(table!=null) {
            menu.add("Alter table…").addActionListener(e->alter(table));
            menu.add("Create index…").addActionListener(e->index(table));
            menu.add("Create materialized view…").addActionListener(e->view(table));
            menu.add("Truncate table…").addActionListener(e->Schema.preview(app,link,"TRUNCATE "+table.qualified()+";"));
            menu.add("Drop table…").addActionListener(e->Schema.preview(app,link,"DROP TABLE "+table.qualified()+";"));
        } else {
            menu.add("Create type…").addActionListener(e->type(null));
            menu.add("Alter keyspace…").addActionListener(e->keyspace());
            menu.add("Drop keyspace…").addActionListener(e->Schema.preview(app,link,"DROP KEYSPACE "+quote(space)+";"));
        }
    }

    void show(Catalog.Key key) {
        work(app,()->Catalog.read(link.db,space),catalog->{
            if(app.current()==link && app.isDisplayable()) new SchemaBrowser(this,catalog,key).showDialog();
        },()->{});
    }

    void keyspace() {
        var dc=new JTextField(32);
        var durable=new JCheckBox("Durable writes",true);
        String current="Demo";
        if(link.db instanceof Cluster db) {
            var ks=Catalog.metadata(db,space);
            var map=ks.getReplication();
            current=map.toString();
            durable.setSelected(ks.isDurableWrites());
            var pairs=new StringJoiner(",");
            map.forEach((k,v)->{if(!k.equals("class")&&!k.equals("replication_factor")) pairs.add(k+"="+v);});
            dc.setText(pairs.toString());
        }
        form("Alter keyspace",new Object[]{"Current replication",text(current),
                "Replace replication with NetworkTopologyStrategy. Include every data center.",
                "DC=replicas,DC=replicas",dc,durable},()->Schema.keyspaceSql(space,dc.getText(),durable.isSelected())
                .replaceFirst("CREATE KEYSPACE","ALTER KEYSPACE"));
    }

    static String alterSql(Table table,String action,String value,String type) {
        String prefix="ALTER TABLE "+table.qualified()+" ";
        return prefix+switch(action) {
            case "Add column" -> {
                if(!List.of(Schema.types).contains(type)) throw new IllegalArgumentException("Invalid column type.");
                if(table.columns().stream().anyMatch(f->f.name().equals(value))) throw new IllegalArgumentException("Column already exists.");
                yield "ADD "+Schema.id(value)+" "+type+";";
            }
            case "Drop column" -> {
                if(table.columns().stream().noneMatch(f->!f.key()&&f.name().equals(value)))
                    throw new IllegalArgumentException("Choose a non-key column.");
                yield "DROP "+quote(value)+";";
            }
            case "default_time_to_live","gc_grace_seconds" -> {
                if(!value.matches("[0-9]{1,10}")||Long.parseLong(value)>Integer.MAX_VALUE)
                    throw new IllegalArgumentException("Enter a non-negative number of seconds.");
                yield "WITH "+action+" = "+value+";";
            }
            default -> throw new IllegalArgumentException("Unknown table operation.");
        };
    }

    void alter(Table table) {
        var action=new JComboBox<>(new String[]{"Add column","Drop column","default_time_to_live","gc_grace_seconds"});
        var value=new JTextField(28);
        var existing=new JComboBox<>(table.columns().stream().filter(f->!f.key()).map(Field::name).toArray(String[]::new));
        var type=new JComboBox<>(Schema.types);
        existing.setEnabled(false);
        action.addActionListener(e->{
            int i=action.getSelectedIndex();
            existing.setEnabled(i==1);type.setEnabled(i==0);value.setEnabled(i!=1);value.setText("");
        });
        form("Alter "+table.name(),new Object[]{"Operation",action,"New column name or seconds",value,
                "New column type",type,"Column to drop",existing},()->alterSql(table,(String)action.getSelectedItem(),
                action.getSelectedIndex()==1?(String)existing.getSelectedItem():value.getText(),(String)type.getSelectedItem()));
    }

    void index(Table table) {
        var name=new JTextField(28);
        var column=new JComboBox<>(table.columns().stream().map(Field::name).toArray(String[]::new));
        form("Create index",new Object[]{"Index name",name,"Column",column},
                ()->"CREATE INDEX "+Schema.id(name.getText())+" ON "+table.qualified()+" ("+quote((String)column.getSelectedItem())+");");
    }

    static String viewSql(Table table,String name,String partition) {
        if(table.columns().stream().noneMatch(f->f.name().equals(partition)&&!f.key()&&!f.role().equalsIgnoreCase("Static")))
            throw new IllegalArgumentException("Select a regular column for the view partition.");
        var keys=new ArrayList<String>();keys.add(quote(partition));
        table.keys().forEach(k->keys.add(quote(k.name())));
        return "CREATE MATERIALIZED VIEW "+quote(table.space())+"."+Schema.id(name)+
                " AS\nSELECT * FROM "+table.qualified()+"\nWHERE "+String.join(" IS NOT NULL AND ",keys)+
                " IS NOT NULL\nPRIMARY KEY ("+String.join(", ",keys)+");";
    }

    void view(Table table) {
        var name=new JTextField(28);
        var partition=new JComboBox<>(table.columns().stream().filter(f->!f.key()&&!f.role().equalsIgnoreCase("Static"))
                .map(Field::name).toArray(String[]::new));
        form("Create materialized view",new Object[]{"View name",name,"Partition by a regular scalar column",partition,
                "Includes all columns. Requires materialized views on the server."},
                ()->viewSql(table,name.getText(),(String)partition.getSelectedItem()));
    }

    static String typeSql(String space,String name,String fields) {
        var seen=new HashSet<String>();
        var declarations=new StringJoiner(",\n  ");
        for(String field:fields.split(",",-1)) {
            var parts=field.strip().split("\\s+");
            if(parts.length!=2||!List.of(Schema.types).contains(parts[1])||!seen.add(parts[0]))
                throw new IllegalArgumentException("Enter unique name and scalar type pairs, separated by commas.");
            declarations.add(Schema.id(parts[0])+" "+parts[1]);
        }
        return "CREATE TYPE "+quote(space)+"."+Schema.id(name)+" (\n  "+declarations+"\n);";
    }

    void type(String existing) {
        var name=new JTextField(32);
        if(existing==null) {
            var fields=new javax.swing.table.DefaultTableModel(new Object[][]{{"","text"}},new Object[]{"Field name","Scalar type"});
            var grid=new JTable(fields);
            grid.putClientProperty("terminateEditOnFocusLost",true);
            grid.getColumnModel().getColumn(1).setCellEditor(new DefaultCellEditor(new JComboBox<>(Schema.types)));
            var scroll=new JScrollPane(grid);
            scroll.setPreferredSize(new java.awt.Dimension(430,190));
            var buttons=bar(button("Add field",()->fields.addRow(new Object[]{"","text"})),
                    button("Remove field",()->{if(grid.getSelectedRow()>=0) fields.removeRow(grid.getSelectedRow());}));
            form("Create type",new Object[]{"Type name",name,scroll,buttons},()->{
                if(grid.isEditing())grid.getCellEditor().stopCellEditing();
                var pairs=new StringJoiner(",");
                for(int i=0;i<fields.getRowCount();i++) {
                    String field=(String)fields.getValueAt(i,0);
                    Schema.id(field);
                    pairs.add(field+" "+fields.getValueAt(i,1));
                }
                return typeSql(space,name.getText(),pairs.toString());
            });
        } else {
            var type=new JComboBox<>(Schema.types);
            form("Add field to "+existing,new Object[]{"New field",name,"Type",type},
                    ()->"ALTER TYPE "+quote(space)+"."+quote(existing)+" ADD "+Schema.id(name.getText())+" "+type.getSelectedItem()+";");
        }
    }
}
