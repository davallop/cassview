package app.cassview;

import com.datastax.oss.driver.api.core.type.DataTypes;
import com.datastax.oss.driver.api.core.uuid.Uuids;
import java.awt.*;
import java.util.*;
import java.util.List;
import java.util.concurrent.atomic.*;
import javax.swing.*;
import static app.cassview.Ui.*;

final class TestData {
    static final int LIMIT = 1000;
    static String value(Field f,long n,Random r) {
        String type=f.type().asCql(false,true);
        String name=f.name().toLowerCase(Locale.ROOT);
        long number=f.key()?n:r.nextInt(1,101);
        return switch(type) {
            case "ascii","text","varchar" -> {
                if(name.contains("email")) yield "user"+n+"@example.invalid";
                if(f.key()) yield "test-"+n;
                if(name.contains("status")) yield List.of("Pending","Delivered","Processing").get(r.nextInt(3));
                if(name.contains("region")||name.contains("city")) yield List.of("Madrid","London","Lisbon","Dublin").get(r.nextInt(4));
                if(name.contains("name")||name.contains("customer")) yield List.of("Avery","Jordan","Casey","Morgan").get(r.nextInt(4))+" Sample "+n;
                yield "sample-"+f.name()+"-"+n;
            }
            case "int","bigint","smallint","tinyint","varint" -> Long.toString(number);
            case "double","float","decimal" -> number+"."+r.nextInt(10,100);
            case "uuid" -> new UUID((r.nextLong() & 0xffffffffffff0fffL)|0x4000L,
                (r.nextLong() & 0x3fffffffffffffffL)|Long.MIN_VALUE).toString();
            case "timeuuid" -> Uuids.startOf(1704067200000L+n).toString();
            case "boolean" -> Boolean.toString(f.key()?n%2==0:r.nextBoolean());
            case "date" -> "'"+java.time.LocalDate.of(2024,1,1).plusDays(n)+"'";
            case "timestamp" -> Long.toString(1704067200000L+n*1000);
            case "time" -> "'"+java.time.LocalTime.ofNanoOfDay((n%86400000L)*1000000).format(
                java.time.format.DateTimeFormatter.ofPattern("HH:mm:ss.SSS"))+"'";
            case "inet" -> "'192.0.2."+(1+n%254)+"'";
            case "blob" -> "0x"+Long.toHexString(n+0x1000000000000000L);
            case "duration" -> number+"s";
            default -> throw new IllegalArgumentException("Unsupported column: "+f+". No rows generated.");
        };
    }

    static List<Change> generate(Database db,Table table,int count,int start,long seed) {
        return generate(db,table,count,start,seed,Map.of());
    }

    static List<Change> generate(Database db,Table table,int count,int start,long seed,Map<String,Generators.Rule> rules) {
        if(count<1||count>LIMIT||start<0) throw new IllegalArgumentException("Check the row count and first number.");
        if((long)count*table.columns().size()>100000) throw new IllegalArgumentException("Reduce the number of rows for this wide table.");
        for(Field f:table.columns()) if(f.type().equals(DataTypes.COUNTER)||f.role().equals("Static"))
            throw new IllegalArgumentException("Generation is disabled for counter and static-column tables.");
        var changes=new ArrayList<Change>();
        var keys=new HashSet<List<Object>>();
        var rng=new Random(seed);
        var sources=table.columns().stream().map(f->Generators.compile(f,rules.get(f.name()))).toList();
        for(int i=0;i<count;i++) {
            var fields=new HashMap<String,String>();
            for(int j=0;j<sources.size();j++)
                fields.put(table.columns().get(j).name(),sources.get(j).next((long)start+i,rng));
            var change=Rows.build(db,table,fields,"Insert",0);
            var key=table.columns().stream().filter(Field::key).map(f->change.values().get(f.name())).toList();
            if(!keys.add(key)) throw new IllegalArgumentException("Repeated primary key in preview. Reduce the row count or change the first number.");
            changes.add(change);
        }
        return changes;
    }

    static void show(Query q) {
        var count=new JSpinner(new SpinnerNumberModel(10,1,LIMIT,1));
        var start=new JSpinner(new SpinnerNumberModel(1,0,Integer.MAX_VALUE,1));
        var seed=new JSpinner(new SpinnerNumberModel(42,0,Integer.MAX_VALUE,1));
        var editor=new Generators.Editor(q.table);
        var fields=new JScrollPane(editor);
        fields.setPreferredSize(new Dimension(760,Math.clamp(editor.getRowCount()*31+36,170,300)));
        Object[] form={q.link.badge(),q.table.qualified(),
            bar(new JLabel("Rows (1–1,000)"),count,new JLabel("First number"),start,new JLabel("Seed"),seed),
            fields,"Choose a generator per column. Use comma-separated choices or inclusive ranges.",
            "Dates use YYYY-MM-DD (UTC). Auto preserves sequential keys. Existing keys will be skipped."};
        while(ask(q,"Generate test data",form,"Preview")) {
            try {
                count.commitEdit(); start.commitEdit(); seed.commitEdit();
                var changes=generate(q.link.db,q.table,(int)count.getValue(),(int)start.getValue(),(int)seed.getValue(),editor.rules());
                var model=model(new Object[0][],q.table.columns().stream().map(Field::name).toArray(String[]::new));
                changes.forEach(c->model.addRow(c.values().values().toArray()));
                var grid=new JTable(model);
                grid.setAutoResizeMode(JTable.AUTO_RESIZE_OFF);
                for(int i=0;i<grid.getColumnCount();i++) grid.getColumnModel().getColumn(i).setPreferredWidth(170);
                var preview=new JScrollPane(grid);
                preview.setPreferredSize(new Dimension(760,310));
                if(!ask(q,"Preview · "+changes.size()+" rows",new Object[]{q.link.badge(),preview,
                    text(changes.getFirst().cql())},"Review insert")) continue;
                if(!q.link.approve(q,"Insert "+changes.size()+" test rows into "+q.table.qualified()+
                    "?\nExisting keys are skipped. Applied inserts cannot be rolled back.\n\n"+changes.getFirst().cql())) return;
                insert(q,changes); return;
            } catch(Exception e) {error(q,e);}
        }
    }

    private static void insert(Query q,List<Change> changes) {
        var stop=new AtomicBoolean();
        var done=new AtomicInteger();
        var progress=new JProgressBar(0,changes.size());
        progress.setStringPainted(true);
        var dialog=new JDialog(q.app,"Generating · "+q.table.qualified(),true);
        dialog.setDefaultCloseOperation(WindowConstants.DO_NOTHING_ON_CLOSE);
        dialog.add(bar(progress,button("Cancel",()->stop.set(true))));
        dialog.setSize(520,115); dialog.setLocationRelativeTo(q);
        var timer=new javax.swing.Timer(150,e->progress.setValue(done.get()));
        timer.start();
        q.busy=true; q.controls();
        work(q,()->{
            int applied=0,skipped=0;
            String failure="";
            for(Change c:changes) {
                if(stop.get()) break;
                try { if(c.apply(q.link.db)) applied++; else skipped++; }
                catch(Exception e) { failure="\nStopped at row "+(done.get()+1)+". Verify the last write before retrying.\n"+Privacy.report(e);break; }
                done.incrementAndGet();
            }
            return applied+" inserted · "+skipped+" skipped · "+(changes.size()-done.get())+" unconfirmed"+failure;
        },report->{
            q.clear();
            SwingUtilities.invokeLater(()->{
                JOptionPane.showMessageDialog(q,text(report),"Test data results",JOptionPane.INFORMATION_MESSAGE);
                if(q.table.select().equals(q.editor.getText())) {q.editor.select(0,0);q.run(false);}
            });
        },()->{ timer.stop();dialog.dispose();q.busy=false;q.controls(); });
        dialog.setVisible(true);
    }
}
