package app.cassview;

import com.datastax.oss.driver.api.core.*;
import com.datastax.oss.driver.api.core.type.*;
import com.datastax.oss.driver.api.core.type.codec.registry.CodecRegistry;
import java.awt.*;
import java.util.*;
import java.util.List;
import javax.swing.*;
import javax.swing.table.*;
import static app.cassview.Ui.*;

record Change(String cql,Object[] args,Map<String,Object> values,boolean delete,boolean conditional) {
    String preview() { return cql+"\nParameters: "+Arrays.toString(args); }
    boolean apply(Database db) {
        if(db instanceof Cluster cluster) {
            var session=cluster.session();
            var stmt=session.prepare(cql).bind(args);
            return session.execute(stmt).wasApplied();
        }
        var demo=(Demo)db;
        Integer id=(Integer)values.get("order_id");
        synchronized(demo) {
            if(delete) { demo.data.remove(id); return true; }
            if(conditional && demo.data.containsKey(id)) return false;
            var row=demo.data.getOrDefault(id,new Object[4]).clone();
            for(int i=0;i<row.length;i++) {
                String k=Demo.ORDERS.columns().get(i).name();
                if(values.containsKey(k)) row[i]=values.get(k);
            }
            demo.data.put(id,row);
            return true;
        }
    }
}

class Rows {
    static Object parse(Field field,String raw,CodecRegistry registry) {
        if(raw==null) return null;
        var type=field.type();
        if(type.equals(DataTypes.TEXT)||type.equals(DataTypes.ASCII)) {
            if(type.equals(DataTypes.ASCII)&&!raw.chars().allMatch(c->c<128))
                throw new IllegalArgumentException("Expected ASCII text.");
            return raw;
        }
        if(raw.isBlank()||raw.equalsIgnoreCase("null")) throw new IllegalArgumentException("Use an explicit null.");
        if(type.equals(DataTypes.BOOLEAN)&&!raw.matches("(?i)true|false")) throw new IllegalArgumentException("Expected true or false.");
        return registry.codecFor(type).parse(raw);
    }
    static Change build(Database db,Table table,Map<String,String> input,String op,int ttl) {
        var registry=db instanceof Cluster c?c.session().getContext().getCodecRegistry():CodecRegistry.DEFAULT;
        var values=new LinkedHashMap<String,Object>();
        var keys=new ArrayList<String>(); var assignments=new ArrayList<String>();
        var args=new ArrayList<Object>(); var keyArgs=new ArrayList<Object>();
        boolean delete=op.equals("Delete"), update=op.equals("Edit"), conditional=op.equals("Insert");
        if(ttl<0 || delete && ttl!=0) throw new IllegalArgumentException("Invalid TTL.");
        if(db instanceof Demo && ttl>0) throw new IllegalArgumentException("TTL requires Cassandra.");
        for(Field f:table.columns()) {
            String name=f.name();
            if(f.type().equals(DataTypes.COUNTER)) throw new IllegalArgumentException("Use CQL for counter tables.");
            if(f.key() && input.get(name)==null) throw new IllegalArgumentException("Missing key: "+name);
            if(!input.containsKey(name)||delete&&!f.key()) continue;
            Object v;
            try { v=parse(f,input.get(name),registry); }
            catch(Exception e) { throw new IllegalArgumentException(name+" expects "+f.type().asCql(false,true)+": "+Privacy.report(e)); }
            if(f.key() && v==null) throw new IllegalArgumentException("Null primary key.");
            if(f.role().equals("Partition key") && "".equals(v))
                throw new IllegalArgumentException("Enter a non-empty partition key for "+name+".");
            values.put(name,v);
            if(f.key()) { keys.add(Table.quote(name)+" = ?"); keyArgs.add(v); }
            else { assignments.add(Table.quote(name)+" = ?"); args.add(v); }
        }
        if(keys.isEmpty()) throw new IllegalArgumentException("Missing primary key.");
        String using=ttl>0?" USING TTL "+ttl:"";
        String where=" WHERE "+String.join(" AND ",keys);
        String target=table.qualified();
        String cql;
        if(delete) cql="DELETE FROM "+target+where;
        else if(update) {
            if(assignments.isEmpty()) throw new IllegalArgumentException("No values changed.");
            cql="UPDATE "+target+using+" SET "+String.join(", ",assignments)+where;
        } else {
            var names=values.keySet().stream().map(Table::quote).toList();
            cql="INSERT INTO "+target+" ("+String.join(", ",names)+") VALUES ("+
                String.join(", ",Collections.nCopies(names.size(),"?"))+")"+(conditional?" IF NOT EXISTS":"")+using;
            return new Change(cql,values.values().toArray(),values,false,conditional);
        }
        args.addAll(keyArgs);
        return new Change(cql,args.toArray(),values,delete,false);
    }

    static void show(Query q) {
        Table t=q.table;
        if(t.columns().stream().anyMatch(f->f.role().equals("Static"))) {
            JOptionPane.showMessageDialog(q,"Use CQL for tables with partition-wide static columns."); return;
        }
        var data=model(new Object[0][],"Change","Parameters");
        var pending=new ArrayList<Change>();
        var list=new JTable(data);
        var panel=new JPanel(new BorderLayout());
        panel.add(new JScrollPane(list));
        panel.setPreferredSize(new Dimension(690,245));
        int selected=q.grid.getSelectedRowCount()==1?q.grid.convertRowIndexToModel(q.grid.getSelectedRow()):-1;
        var action=new java.util.function.Consumer<String>() {
            public void accept(String op) {
                try {
                    var item=form(q,op,selected);
                    if(item!=null) {
                        pending.add(item); data.addRow(new Object[]{op,Arrays.toString(item.args())});
                    }
                } catch(Exception e) { error(q,e); }
            }
        };
        var edit=button("Edit selected",()->action.accept("Edit"));
        var remove=button("Delete selected",()->action.accept("Delete"));
        edit.setEnabled(selected>=0); remove.setEnabled(selected>=0);
        panel.add(bar(button("Add row",()->action.accept("Insert")),edit,remove,
            button("Undo last",()->{if(!pending.isEmpty()){pending.removeLast();data.removeRow(data.getRowCount()-1);}})),BorderLayout.NORTH);
        panel.add(new JLabel(selected<0?"Select a row in Results before opening this dialog to edit or delete.":"Selected result row "+(selected+1)),BorderLayout.SOUTH);
        while(ask(q,"Pending changes · "+t.qualified(),panel,"Review changes")) {
            if(pending.isEmpty()) continue;
            String preview=String.join("\n\n",pending.stream().map(Change::preview).toList());
            if(!q.link.approve(q,"Independent writes. No rollback. Updates can recreate missing rows.\n\n"+preview,
                    pending.stream().anyMatch(Change::delete))) continue;
            q.task(()->{
                var result=new StringBuilder(); int i=0;
                for(Change change:pending) {
                    result.append(++i).append(". ");
                    try { result.append(change.apply(q.link.db)?"Applied":"Skipped (already exists)"); }
                    catch(Exception ex) { result.append("Failed: ").append(Privacy.report(ex)); }
                    result.append("\n");
                }
                return result.toString();
            },summary->{
                JOptionPane.showMessageDialog(q,text(summary),"Write results",1);
                q.editor.select(0,0); SwingUtilities.invokeLater(()->q.run(false));
            });
            return;
        }
    }

    static Change form(Query q,String op,int index) {
        var old=new HashMap<String,String>();
        if(!op.equals("Insert")) for(int i=0;i<q.page.headers().length;i++)
            old.put(q.page.headers()[i],Objects.toString(q.page.rows()[index][i],null));
        if(op.equals("Delete")) return build(q.link.db,q.table,old,op,0);
        var inputs=new LinkedHashMap<Field,JTextArea>();
        var nulls=new HashMap<Field,JCheckBox>();
        var panel=new JPanel(new GridLayout(0,3,6,6));
        for(Field f:q.table.columns()) {
            var value=new JTextArea(old.get(f.name()),2,22);
            value.setMargin(new Insets(3,5,3,5));
            value.getAccessibleContext().setAccessibleName(f.name());
            value.setFocusTraversalKeysEnabled(true);
            var nil=new JCheckBox("NULL",!f.key() && old.get(f.name())==null);
            nil.setEnabled(!f.key()); value.setEditable(!f.key()||index<0||op.equals("Insert"));
            value.setEnabled(!nil.isSelected());
            nil.addActionListener(e->value.setEnabled(!nil.isSelected()));
            panel.add(new JLabel(f.toString())); panel.add(new JScrollPane(value)); panel.add(nil);
            inputs.put(f,value); nulls.put(f,nil);
        }
        var ttl=new JSpinner(new SpinnerNumberModel(0,0,Integer.MAX_VALUE,1));
        var scroll=new JScrollPane(panel); scroll.setPreferredSize(new Dimension(735,Math.min(400,panel.getPreferredSize().height+28)));
        while(ask(q,op+" row",new Object[]{scroll,"TTL in seconds (0 uses table default)",ttl},"Stage")) {
            var map=new HashMap<String,String>();
            inputs.forEach((f,v)->{
                String value=nulls.get(f).isSelected()?null:v.getText();
                if(f.key()||op.equals("Insert")||!Objects.equals(old.get(f.name()),value)) map.put(f.name(),value);
            });
            try { ttl.commitEdit(); return build(q.link.db,q.table,map,op,(Integer)ttl.getValue()); }
            catch(Exception ex) { error(q,ex); }
        }
        return null;
    }
}
