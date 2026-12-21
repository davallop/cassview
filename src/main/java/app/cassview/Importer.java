package app.cassview;

import com.fasterxml.jackson.core.*;
import com.fasterxml.jackson.databind.*;
import org.apache.commons.csv.*;
import javax.swing.*;
import java.awt.*;
import java.io.*;
import java.nio.charset.*;
import java.nio.file.*;
import java.util.*;
import java.util.List;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import java.util.function.*;
import static app.cassview.Ui.*;

class Importer {
    record Source(Path path,String format,String encoding,char delimiter,boolean header) {
        void read(BooleanSupplier stop,Consumer<Map<String,String>> consumer) throws IOException {
            try(var in=Files.newBufferedReader(path,Charset.forName(encoding))) {
                in.mark(1); if(in.read()!=0xfeff) in.reset();
                if(format.equals("CSV")) {
                    var builder=CSVFormat.DEFAULT.builder().setDelimiter(delimiter).setDuplicateHeaderMode(DuplicateHeaderMode.DISALLOW);
                    if(header) builder.setHeader().setSkipHeaderRecord(true);
                    try(var csv=builder.get().parse(in)) {
                        int width=header?csv.getHeaderNames().size():-1;
                        for(var record:csv) {
                            if(stop.getAsBoolean()) break;
                            if(width<0) width=record.size();
                            if(record.size()!=width) throw new IOException("Unexpected field count at record "+record.getRecordNumber());
                            Map<String,String> values=new LinkedHashMap<>();
                            for(int i=0;i<width;i++) values.put(header?csv.getHeaderNames().get(i):"Column "+(i+1),record.get(i));
                            consumer.accept(values);
                        }
                    }
                } else {
                    ObjectMapper mapper=new ObjectMapper().enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS);
                    try(var parser=mapper.getFactory().createParser(in)) {
                        parser.enable(JsonParser.Feature.STRICT_DUPLICATE_DETECTION);
                        JsonToken token=parser.nextToken();
                        boolean array=token==JsonToken.START_ARRAY;
                        if(array) token=parser.nextToken();
                        while(token!=null && token!=JsonToken.END_ARRAY && !stop.getAsBoolean()) {
                            if(token!=JsonToken.START_OBJECT) throw new IOException("Expected an object per row.");
                            JsonNode obj=mapper.readTree(parser);
                            Map<String,String> values=new LinkedHashMap<>();
                            obj.fields().forEachRemaining(e->{
                                var v=e.getValue();
                                if(v.isContainerNode()) throw new IllegalArgumentException("Only flat JSON objects are supported.");
                                values.put(e.getKey(),v.isNull()?null:v.asText());
                            });
                            consumer.accept(values);
                            token=parser.nextToken();
                        }
                        if(!stop.getAsBoolean() && array && (token!=JsonToken.END_ARRAY || parser.nextToken()!=null))
                            throw new IOException("Invalid JSON array.");
                    }
                }
            }
        }
    }

    final Query q;
    final Source source;
    final List<Map<String,String>> sample=new ArrayList<>();
    final Map<String,String> mapping=new LinkedHashMap<>();
    final AtomicBoolean stopped=new AtomicBoolean();
    final List<String> errors=new ArrayList<>();
    String op="Insert";
    int concurrency=2;
    boolean emptyNull;
    volatile long processed;
    long skipped,failed;
    java.nio.file.attribute.BasicFileAttributes validated;
    Importer(Query q,Source source) { this.q=q; this.source=source; }

    static void start(Query q) {
        if(q.table.columns().stream().anyMatch(f->f.role().equals("Static"))) {
            JOptionPane.showMessageDialog(q,"Static columns require CQL."); return;
        }
        var file=new JFileChooser();
        if(file.showOpenDialog(q)!=0) return;
        Path path=file.getSelectedFile().toPath();
        var format=new JComboBox<>(new String[]{"CSV","JSON","JSON Lines"});
        String filename=path.toString().toLowerCase(Locale.ROOT);
        if(filename.endsWith(".json")) format.setSelectedIndex(1);
        if(filename.endsWith(".jsonl")||filename.endsWith(".ndjson")) format.setSelectedIndex(2);
        var encoding=new JComboBox<>(new String[]{"UTF-8","UTF-16","ISO-8859-1","windows-1252"});
        var delimiter=new JComboBox<>(new String[]{",",";","Tab","|"});
        var header=new JCheckBox("CSV contains headers",true);
        format.addActionListener(e->{
            header.setEnabled(format.getSelectedIndex()==0);
            delimiter.setEnabled(format.getSelectedIndex()==0);
        });
        header.setEnabled(format.getSelectedIndex()==0); delimiter.setEnabled(header.isEnabled());
        if(!ask(q,"1 / 4 · Source",new Object[]{file.getSelectedFile().getName(),"Format",format,"Encoding",encoding,
            "CSV delimiter",delimiter,header},"Read sample")) return;
        char separator=delimiter.getSelectedIndex()==2?'\t':delimiter.getSelectedItem().toString().charAt(0);
        var wizard=new Importer(q,new Source(path,format.getSelectedItem().toString(),encoding.getSelectedItem().toString(),separator,header.isSelected()));
        q.task(()->{
            wizard.source.read(()->wizard.sample.size()>=10,wizard.sample::add);
            if(wizard.sample.isEmpty()) throw new IOException("No records.");
            return wizard;
        },w->SwingUtilities.invokeLater(w::map));
    }

    void map() {
        var names=new LinkedHashSet<String>();
        sample.forEach(m->names.addAll(m.keySet()));
        var fields=new LinkedHashMap<Field,JComboBox<String>>();
        var panel=new JPanel(new GridLayout(0,2,6,5));
        for(Field f:q.table.columns()) {
            var box=new JComboBox<String>(); box.addItem("— Ignore —"); names.forEach(box::addItem);
            if(names.contains(f.name())) box.setSelectedItem(f.name());
            panel.add(new JLabel(f.toString())); panel.add(box); fields.put(f,box);
        }
        var preview=model(new Object[0][],names.toArray(String[]::new));
        for(var row:sample) preview.addRow(names.stream().map(row::get).toArray());
        var grid=new JTable(preview); grid.setAutoResizeMode(JTable.AUTO_RESIZE_OFF);
        var rows=new JScrollPane(grid);rows.setPreferredSize(new Dimension(690,145));
        var columns=new JScrollPane(panel);columns.setPreferredSize(new Dimension(690,195));
        var nil=new JCheckBox("Treat empty strings as NULL");
        var mode=new JComboBox<>(new String[]{"Skip existing rows (IF NOT EXISTS)","Upsert mapped columns"});
        var threads=new JSpinner(new SpinnerNumberModel(2,1,16,1));
        while(ask(q,"2 / 4 · Map to "+q.table.qualified(),new Object[]{rows,columns,nil,mode,
            bar(new JLabel("Concurrent requests"),threads)},"Validate file")) {
            mapping.clear();
            fields.forEach((f,box)->{ if(box.getSelectedIndex()>0) mapping.put(f.name(),box.getSelectedItem().toString()); });
            if(fields.keySet().stream().anyMatch(f->f.key()&&!mapping.containsKey(f.name()))) {
                JOptionPane.showMessageDialog(q,"Map all primary key columns."); continue;
            }
            emptyNull=nil.isSelected(); op=mode.getSelectedIndex()==0?"Insert":"Upsert";
            try { threads.commitEdit(); } catch(java.text.ParseException e) {error(q,e);continue;}
            concurrency=(Integer)threads.getValue();
            process(false);return;
        }
    }

    Change prepare(Map<String,String> row) {
        var values=new LinkedHashMap<String,String>();
        mapping.forEach((target,column)->{
            if(!row.containsKey(column)) throw new IllegalArgumentException("Missing field "+column);
            String v=row.get(column);
            values.put(target,emptyNull&&"".equals(v)?null:v);
        });
        return Rows.build(q.link.db,q.table,values,op,0);
    }

    void process(boolean write) {
        stopped.set(false); processed=skipped=failed=0; errors.clear();
        var dialog=new JDialog(appWindow(),write?"4 / 4 · Import":"3 / 4 · Validate",true);
        var progress=new JLabel("Starting…");
        dialog.add(bar(progress,Box.createHorizontalGlue(),button("Cancel",()->stopped.set(true))));
        dialog.setSize(570,105); dialog.setLocationRelativeTo(q);
        dialog.setDefaultCloseOperation(WindowConstants.DO_NOTHING_ON_CLOSE);
        long start=System.nanoTime();
        var timer=new javax.swing.Timer(300,e->progress.setText(summary()+" · "+processed*1000/Math.max(1,Query.elapsed(start))+" rows/s"));
        timer.start();
        q.busy=true; q.controls();
        work(q,()->{
            try { scan(write); return ""; }
            catch(Exception e) { return Privacy.message(e); }
        },failure->{
            dialog.dispose();
            SwingUtilities.invokeLater(()->{
                String report=(stopped.get()?"Stopped · ":"")+summary()+"\n"+failure;
                if(write||stopped.get()||!failure.isEmpty()||failed>0) {
                    if(!errors.isEmpty() && ask(q,"First 1,000 errors",text(report+"\n"+String.join("\n",errors)),"Save errors")) saveErrors();
                    else if(errors.isEmpty()) JOptionPane.showMessageDialog(q,text(report),write?"Import results":"Validation",1);
                    if(write) {
                        q.clear();
                        if(q.table.select().equals(q.editor.getText())) { q.editor.select(0,0); q.run(false); }
                    }
                } else if(processed>0 && q.link.approve(q,"Validated "+processed+" rows\n"+source.path()+"\n"+op+" into "+
                    q.table.qualified()+"\n"+mapping+"\nExplicit NULL deletes values on upsert. Writes cannot be undone."))
                    process(true);
            });
        },()->{ timer.stop(); dialog.dispose(); q.busy=false; q.controls(); });
        dialog.setVisible(true);
    }

    JFrame appWindow(){return q.app;}
    synchronized String summary() {return processed+" processed · "+(processed-skipped-failed)+" successful · "+skipped+" skipped · "+failed+" failed";}
    synchronized void record(long line,boolean applied,Exception problem) {
        processed++;
        if(problem!=null) {
            failed++;
            if(errors.size()<1000) errors.add("Record "+line+": "+Privacy.report(problem));
        } else if(!applied) skipped++;
    }
    void scan(boolean write) throws IOException {
        var attributes=Files.readAttributes(source.path(),java.nio.file.attribute.BasicFileAttributes.class);
        if(!write) validated=null;
        else if(validated==null || validated.size()!=attributes.size() ||
                !Objects.equals(validated.fileKey(),attributes.fileKey()) ||
                !validated.lastModifiedTime().equals(attributes.lastModifiedTime()))
            throw new IOException("File changed. Validate again before importing.");
        var pool=Executors.newFixedThreadPool(concurrency);
        var limit=new Semaphore(concurrency);
        var index=new AtomicLong();
        try {
            source.read(stopped::get,row->{
                long line=index.incrementAndGet();
                Change change;
                try { change=prepare(row); }
                catch(Exception e) { record(line,false,e);return; }
                if(!write) {record(line,true,null);return;}
                limit.acquireUninterruptibly();
                if(stopped.get()) {limit.release();return;}
                pool.submit(()->{
                    try {record(line,change.apply(q.link.db),null);}
                    catch(Exception e) {record(line,false,e);}
                    finally {limit.release();}
                });
            });
        } finally {pool.close();}
        if(!write && !stopped.get() && failed==0 && processed>0) validated=attributes;
    }
    void saveErrors() {
        var chooser=new JFileChooser();
        if(chooser.showSaveDialog(q)==0) try {
            Files.write(chooser.getSelectedFile().toPath(),errors,StandardOpenOption.CREATE_NEW);
        } catch(Exception e) {error(q,e);}
    }
}
