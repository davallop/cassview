package app.cassview;

import com.formdev.flatlaf.FlatLaf;
import org.fife.ui.rsyntaxtextarea.*;
import org.fife.ui.rtextarea.*;
import org.fife.ui.autocomplete.AutoCompletion;
import java.awt.*;
import java.awt.event.*;
import java.nio.file.*;
import java.util.concurrent.*;
import java.util.function.Consumer;
import javax.swing.*;
import javax.swing.event.*;
import javax.swing.table.*;
import static app.cassview.Ui.*;

class Query extends JPanel {
    final CassView app;
    final Link link;
    final Table table;
    final RSyntaxTextArea editor=new RSyntaxTextArea();
    final JTable grid=new JTable();
    final Results results=new Results(this);
    final JComboBox<String> space=new JComboBox<>();
    final JComboBox<String> consistency=new JComboBox<>(new String[]{"LOCAL_ONE","ONE","QUORUM","LOCAL_QUORUM","ALL"});
    final JLabel status=new JLabel("Ready");
    final JLabel caption=new JLabel();
    final JButton next=tool(Glyph.RIGHT,"Next","Next page",()->run(true));
    final JButton previous=tool(Glyph.LEFT,"Previous","Previous cached page",()->navigate(-1));
    final java.util.List<Page> cache=new java.util.ArrayList<>();
    int cursor;
    final JButton export=tool(Glyph.EXPORT,"Export CSV","Export current page",this::export);
    final JButton edit=button("Edit rows",()->Rows.show(this));
    final JButton upload=tool(Glyph.IMPORT,"Import","Import CSV or JSON",()->Importer.start(this));
    final JButton generate=button("Generate",()->TestData.show(this));
    final JProgressBar activity=new JProgressBar();
    final JButton run=button("Run",()->run(false));
    final JButton stop=button("Stop",this::stop);
    final JButton filter=tool(Glyph.SEARCH,"Filter","Query by primary key",()->filter());
    final JButton moreTools=button("Table tools",this::tools);
    final JCheckBox writes=new JCheckBox("Allow changes");
    boolean busy,dirty;
    Page page;
    int number;
    final RTextScrollPane scroll=new RTextScrollPane(editor);
    static {
        ((AbstractTokenMakerFactory)TokenMakerFactory.getDefaultInstance()).putMapping("text/cql",Cql.class.getName());
    }

    Query(CassView app,Link link,String ks,String sql,Table table) {
        super(new BorderLayout());
        this.app=app; this.link=link; this.table=table;
        editor.getAccessibleContext().setAccessibleName("CQL editor");
        grid.getAccessibleContext().setAccessibleName("Query results");
        space.getAccessibleContext().setAccessibleName("Query keyspace");
        consistency.getAccessibleContext().setAccessibleName("Consistency level");
        refresh(); space.setSelectedItem(ks);
        editor.setSyntaxEditingStyle("text/cql"); editor.setTabSize(4);
        editor.addKeyListener(new KeyAdapter() {
            public void keyTyped(KeyEvent event) {
                if(!editor.isEditable() || event.isControlDown() || event.isAltDown() || event.isMetaDown()) return;
                char ch=event.getKeyChar();
                int index="(['\"".indexOf(ch);
                int pos=editor.getCaretPosition();
                String sql=editor.getText();
                if(pos<sql.length() && sql.charAt(pos)==ch && ")]'\"".indexOf(ch)>=0 && editor.getSelectedText()==null) {
                    editor.setCaretPosition(pos+1); event.consume(); return;
                }
                if(index<0 || pos<sql.length() && Character.isLetterOrDigit(sql.charAt(pos))) return;
                String selected=editor.getSelectedText();
                int start=editor.getSelectionStart();
                editor.replaceSelection(ch+(selected==null?"":selected)+")]'\"".charAt(index));
                editor.setCaretPosition(start+1+(selected==null?0:selected.length())); event.consume();
            }
        });
        editor.setText(sql); editor.setCaretPosition(0);
        editor.setMargin(new Insets(10,12,10,8));
        editor.getDocument().addDocumentListener(new DocumentListener() {
            public void changedUpdate(DocumentEvent e) {}
            public void removeUpdate(DocumentEvent e) { changed(); }
            public void insertUpdate(DocumentEvent e) { changed(); }
            void changed() { markDirty(true); writes.setSelected(false); clear(); app.draftsChanged(); }
        });
        var complete=new AutoCompletion(new Cql.Suggestions(this));
        complete.setAutoActivationEnabled(true); complete.setAutoActivationDelay(250); complete.install(editor);
        key(KeyEvent.VK_ENTER,()->run(false)); key(KeyEvent.VK_F,this::find);
        key(KeyEvent.VK_L,()->app.focusExplorer());
        key(KeyEvent.VK_G,()->grid.requestFocusInWindow());
        editor.registerKeyboardAction(e->app.reconnect(),KeyStroke.getKeyStroke("control shift R"),JComponent.WHEN_FOCUSED);
        run.setBackground(new Color(0x08776c)); run.setForeground(Color.WHITE);
        run.setIcon(Glyph.PLAY);run.setToolTipText("Run selection, query or script (Ctrl+Enter)");
        caption.putClientProperty("html.disable",true);
        consistency.setToolTipText("Consistency for editor statements");
        space.setRenderer(new DefaultListCellRenderer(){
            public Component getListCellRendererComponent(JList<?> list,Object value,int index,boolean selected,boolean focus) {
                return super.getListCellRendererComponent(list,"".equals(value)?"No keyspace":value,index,selected,focus);
            }
        });
        space.setToolTipText("Keyspace for unqualified names");
        space.addActionListener(e->{if(!busy && !refreshing) {writes.setSelected(false); clear(); app.draftsChanged();}});
        consistency.addActionListener(e->{if(!busy) clear();});
        var top=new JPanel(new BorderLayout());
        stop.setToolTipText("Stop waiting. Submitted statements may still complete.");
        stop.setForeground(new Color(0xc64054));
        top.add(bar(link.badge(),space,consistency,Box.createHorizontalGlue(),writes,stop,run),BorderLayout.NORTH);
        top.add(scroll);
        var position=new JLabel("Ln 1   Col 1");
        editor.addCaretListener(e->position.setText("Ln "+(editor.getCaretLineNumber()+1)+"   Col "+(editor.getCaretOffsetFromLineStart()+1)));
        top.add(bar(button("Format",()->{
                if(busy) return;
                String formatted=Cql.format(editor.getText());
                if(!formatted.equals(editor.getText())) editor.replaceRange(formatted,0,editor.getDocument().getLength());
            }),
            button("Analyze",()->Analyzer.show(this)),
            tool(Glyph.SEARCH,"Find","Find or replace",this::find),tool(Glyph.SAVE,"Save CQL","Save to file",this::save),
            tool(Glyph.STAR,"Favorite","Save as favorite",()->app.library.favorite(this)),Box.createHorizontalGlue(),position),
            BorderLayout.SOUTH);
        var bottom=new JPanel(new BorderLayout());
        writes.setToolTipText("Enable one non-SELECT execution. Review the destination before confirming.");
        moreTools.setToolTipText("Edit rows, import, generate data or create CQL templates");
        results.copy.setToolTipText("Copy selected rows in the chosen format");
        results.inspect.setToolTipText("Inspect one cell, or press Enter");
        results.columns.setToolTipText("Select visible columns for this result");
        activity.setPreferredSize(new Dimension(48,5));
        activity.setMaximumSize(new Dimension(60,5));
        activity.getAccessibleContext().setAccessibleName("Query in progress");
        generate.setToolTipText("Generate test data");
        bottom.add(bar(title("Results",15),results.search,results.count,Box.createHorizontalGlue(),
            results.columns,results.inspect,results.copy,filter,moreTools,export),BorderLayout.NORTH);
        bottom.addComponentListener(new ComponentAdapter(){
            public void componentResized(ComponentEvent event) {
                boolean compact=bottom.getWidth()<865;
                export.setText(compact?"":"Export CSV");
                filter.setText(compact?"":"Filter");
                results.count.setVisible(!compact);
            }
        });
        grid.setShowHorizontalLines(true);
        grid.setSelectionMode(ListSelectionModel.SINGLE_INTERVAL_SELECTION);
        grid.setCellSelectionEnabled(true);
        grid.getTableHeader().setReorderingAllowed(false);
        grid.getTableHeader().setDefaultRenderer(new DefaultTableCellRenderer() {
            {putClientProperty("html.disable",true);}
            public Component getTableCellRendererComponent(JTable t,Object value,boolean selected,boolean focus,int row,int column) {
                super.getTableCellRendererComponent(t,value,false,false,row,column);
                var sorter=t.getRowSorter();
                if(sorter!=null && !sorter.getSortKeys().isEmpty()) {
                    var key=sorter.getSortKeys().getFirst();
                    if(key.getColumn()==t.convertColumnIndexToModel(column))
                        setText(value+(key.getSortOrder()==SortOrder.ASCENDING?"  ↑":"  ↓"));
                }
                var header=t.getTableHeader();
                setBackground(header.getBackground());setForeground(header.getForeground());
                setFont(header.getFont().deriveFont(Font.BOLD));
                setBorder(BorderFactory.createCompoundBorder(BorderFactory.createMatteBorder(0,0,1,1,t.getGridColor()),
                    BorderFactory.createEmptyBorder(5,11,5,7)));
                return this;
            }
        });
        grid.setDefaultRenderer(Object.class,new DefaultTableCellRenderer(){
            { putClientProperty("html.disable",true); }
            protected void setValue(Object value) {
                setBorder(BorderFactory.createEmptyBorder(0,11,0,9));
                setText(value==null?"NULL":value.toString());
                setFont(grid.getFont().deriveFont(value==null?Font.ITALIC:Font.PLAIN));
            }
        });
        bottom.add(new JScrollPane(grid));
        status.setMinimumSize(new Dimension(95,22));
        status.putClientProperty("html.disable",true);
        bottom.add(bar(activity,status,Box.createHorizontalGlue(),previous,next),BorderLayout.SOUTH);
        var split=new JSplitPane(JSplitPane.VERTICAL_SPLIT,top,bottom);
        top.setMinimumSize(new Dimension(480,165)); bottom.setMinimumSize(new Dimension(480,155));
        split.setDividerLocation(225); split.setResizeWeight(.35);add(split);
        theme(); clear();
    }

    void filter() {TableTools.search(app,link,table);}
    void tools() {
        var menu=new JPopupMenu();
        menu.add(TableTools.templates(app,link,table));
        menu.addSeparator();
        for(var b:new JButton[]{edit,generate,upload}) {
            var item=menu.add(b.getText());item.setEnabled(b.isEnabled());
            item.addActionListener(e->b.doClick());
        }
        menu.show(moreTools,0,moreTools.getHeight());
    }
    boolean refreshing,refreshPending;
    void markDirty(boolean changed) {
        dirty=changed;
        caption.setIcon(changed?Glyph.SAVE:null);
        caption.setToolTipText(changed?"Unsaved changes":null);
    }
    void refresh() {
        if(busy){refreshPending=true;return;}
        refreshPending=false;
        String prev=ks();
        refreshing=true;
        try {
            var names=new java.util.ArrayList<String>();
            names.add("");
            names.addAll(link.db.spaces());
            space.setModel(new DefaultComboBoxModel<>(names.toArray(String[]::new)));
            space.setSelectedItem(prev);
        } finally {refreshing=false;}
        if(!prev.equals(ks())) {
            writes.setSelected(false);
            clear();
            status.setText("Keyspace unavailable. Select another keyspace before running again.");
            app.draftsChanged();
        }
        controls();
    }
    void theme() {
        String file=FlatLaf.isLafDark()?"dark":"default";
        try(var in=Theme.class.getResourceAsStream("/org/fife/ui/rsyntaxtextarea/themes/"+file+".xml")) {
            Theme.load(in).apply(editor);
        } catch(Exception e) { status.setText(Privacy.message(e)); }
        editor.setFont(new Font(app.library.get("family",Font.MONOSPACED),Font.PLAIN,app.library.number("font",16,10,36)));
        boolean dark=FlatLaf.isLafDark();
        editor.setBackground(new Color(dark?0x111827:0xffffff));
        editor.setCurrentLineHighlightColor(new Color(dark?0x1e2b40:0xeff8f8));
        editor.getSyntaxScheme().getStyle(Token.RESERVED_WORD).foreground=new Color(dark?0xc084fc:0x6935b9);
        editor.getSyntaxScheme().getStyle(Token.LITERAL_STRING_DOUBLE_QUOTE).foreground=new Color(dark?0x86efac:0x007367);
        scroll.getGutter().setBackground(editor.getBackground());
    }
    void key(int code,Runnable action) {
        editor.getInputMap().put(KeyStroke.getKeyStroke(code,Toolkit.getDefaultToolkit().getMenuShortcutKeyMaskEx()),"cmd"+code);
        editor.getActionMap().put("cmd"+code,new AbstractAction(){
            public void actionPerformed(ActionEvent e){ action.run(); }
        });
    }
    String ks(){ return space.getSelectedItem()==null?"":space.getSelectedItem().toString(); }
    void find() {
        var term=new JTextField(editor.getSelectedText(),24); var value=new JTextField();
        while(true) {
            int op=JOptionPane.showOptionDialog(this,new Object[]{"Find",term,"Replace with",value},"Search",0,-1,null,
                new String[]{"Close","Find next","Replace all"},"Find next");
            if(op<=0||term.getText().isEmpty()) return;
            var context=new SearchContext(term.getText());
            context.setSearchWrap(true); context.setReplaceWith(value.getText());
            if(op==2 && !busy) { SearchEngine.replaceAll(editor,context); return; }
            if(!SearchEngine.find(editor,context).wasFound()) JOptionPane.showMessageDialog(this,"No matches.");
        }
    }
    void save() {
        if(Cql.sensitive(editor.getText()) && !ask(this,"Save private query","This file will contain a password in plain text. Save it anyway?","Save")) return;
        var chooser=new JFileChooser(); chooser.setSelectedFile(new java.io.File("query.cql"));
        if(chooser.showSaveDialog(this)==0) try {
            var path=chooser.getSelectedFile().toPath();
            if(Files.exists(path)&&!ask(this,"Save","Overwrite file?","Overwrite")) return;
            Files.writeString(path,editor.getText()); markDirty(false);
            caption.setText(path.getFileName().toString());
        } catch(Exception e) { error(this,e); }
    }
    void clear() {
        editable=false;tableResult=false; results.clear();
        cache.clear();cursor=0;number=0;
        page=null;
        if(grid.getColumnCount()>0) grid.setModel(model(new Object[0][]));
        status.setText("Run a query to see results"); status.setToolTipText(null);controls();
    }
    void controls() {
        if(!busy && refreshPending){refresh();return;}
        activity.setVisible(busy);activity.setIndeterminate(busy);
        stop.setVisible(running!=null);
        run.setVisible(running==null);
        results.controls();
        filter.setVisible(table!=null); moreTools.setVisible(table!=null);
        filter.setEnabled(!busy && table!=null && link.tables.contains(table));
        moreTools.setEnabled(filter.isEnabled());
        previous.setEnabled(!busy && cursor>0);
        next.setEnabled(!busy && page!=null && (cursor+1<cache.size() || page.next()!=null));
        export.setEnabled(!busy && page!=null && page.headers().length>0);
        edit.setVisible(table!=null); upload.setVisible(table!=null);
        boolean matches=table!=null && link.tables.contains(table) && table.select().equals(editor.getText());
        generate.setVisible(table!=null); generate.setEnabled(!busy && matches);
        edit.setEnabled(!busy && page!=null && matches && editable);
        upload.setEnabled(!busy && matches); editor.setEditable(!busy); run.setEnabled(!busy);
        if(table!=null && !link.tables.contains(table)) status.setText("Schema changed. Reopen this table.");
        space.setEnabled(!busy); consistency.setEnabled(!busy); writes.setEnabled(!busy && link.db instanceof Cluster);
    }
    boolean editable;
    <T> void task(Callable<T> action,Consumer<T> success) {
        if(busy) return;
        busy=true; controls(); status.setText("Working…");
        work(this,action,result->{status.setText("Done");success.accept(result);},()->{
            busy=false; controls(); if(status.getText().equals("Working…")) status.setText("Operation failed");
        });
    }
    void log(String query,String result,long start,int count) {
        try {
            app.library.add("History",link.name,ks(),"",result,elapsed(start)+" ms · "+count+" rows",query);
        } catch(Exception e) { error(this,e); }
    }
    static long elapsed(long start){return (System.nanoTime()-start)/1_000_000;}
    void navigate(int delta) {
        if(busy || cursor+delta<0 || cursor+delta>=cache.size()) return;
        cursor+=delta; number+=delta;
        display(cache.get(cursor),"Cached"); controls();
    }
    void display(Page result,String timing) {
        page=result;
        results.display(page);
        grid.scrollRectToVisible(new Rectangle(0,0,1,1));
        int rows=page.rows().length;
        String label=page.headers().length==0?"Statement completed":
            "Page "+number+"    ·    "+rows+(rows==1?" row":" rows");
        status.setText(label+"    ·    "+timing+"    "+page.warnings());
        status.setToolTipText(status.getText());
    }
    SwingWorker<?,?> running;
    boolean tableResult;
    void stop() {
        var worker=running;
        if(worker==null) return;
        // A task cancelled before its worker starts may never call done().
        running=null;
        worker.cancel(true);
        busy=false;
        controls();
        status.setText("Stopped waiting. Submitted statements may still complete.");
    }

    <T> void request(Callable<T> action,Consumer<T> success,Runnable failure) {
        if(busy) return;
        busy=true;
        var worker=new SwingWorker<T,Void>() {
            protected T doInBackground() throws Exception {return action.call();}
            protected void done() {
                if(running!=this) return;
                running=null; busy=false;
                if(isCancelled()) {
                    controls();
                    status.setText("Stopped waiting. Submitted statements may still complete.");
                    return;
                }
                try {success.accept(get());}
                catch(Exception e) {
                    status.setText("Operation failed");failure.run();error(Query.this,e);
                } finally {controls();}
            }
        };
        running=worker; controls();status.setText("Running…");worker.execute();
    }

    void run(boolean more) {
        if(busy) return;
        if(more) {
            if(cursor+1<cache.size()) {navigate(1);return;}
            if(page==null||page.next()==null) return;
            var fetch=page.next();
            long start=System.nanoTime();
            request(fetch::get,p->receive(p,start),()->{});
            return;
        }
        String sql=editor.getSelectedText()==null?editor.getText().strip():editor.getSelectedText().strip();
        try {
            var parts=Statements.split(sql);
            if(parts.isEmpty()) {status.setText("Enter a CQL statement.");return;}
            if(parts.size()>1) {script(parts);return;}
            execute(parts.getFirst(),null);
        } catch(IllegalArgumentException ex) {error(this,ex);}
    }

    void script(java.util.List<String> parts) {
        if(parts.stream().anyMatch(Statements::parameters))
            throw new IllegalArgumentException("Run parameterized statements individually.");
        boolean modifying=parts.stream().anyMatch(sql->!Database.browse(sql));
        if(modifying&&!writes.isSelected()) {status.setText("Enable Allow changes to run this script.");return;}
        var mode=new JComboBox<>(new String[]{"Stop at first error","Continue after errors"});
        String preview=String.join("\n\n",parts.stream().map(s->Cql.sensitive(s)?"[Private statement]":s).toList());
        if(!ask(this,"Run script · "+parts.size()+" statements",new Object[]{link.badge(),text(preview),mode,
            "Statements run in order. Only the last successful result is shown. No rollback."},"Run script")) return;
        if(modifying&&!link.approve(this,preview,parts.stream().anyMatch(Link::destructive))) return;
        String keyspace=ks(), level=consistency.getSelectedItem().toString();
        boolean keep=mode.getSelectedIndex()==1;
        writes.setSelected(false);clear();
        long start=System.nanoTime();
        request(()->Statements.script(link.db,parts,keyspace,level,keep,()->Thread.currentThread().isInterrupted()),
            report->{
                if(report.last()!=null) receive(report.last(),start);
                else status.setText("No successful statements");
                JOptionPane.showMessageDialog(this,text(String.join("\n",report.lines())),"Script results",1);
            },()->{});
    }

    void receive(Page result,long start) {
        number++;
        remember(cache,result,app.tuning.cacheMiB()*1024L*1024L);
        cursor=cache.size()-1;
        display(result,elapsed(start)+" ms");
    }

    static void remember(java.util.List<Page> cache,Page result,long budget){
        if(!cache.isEmpty())cache.set(cache.size()-1,cache.getLast().snapshot());
        cache.add(result);
        long bytes=0;
        for(int i=cache.size()-1;i>=0;i--){
            bytes+=cache.get(i).estimate();
            if(i<cache.size()-1&&(bytes>budget||cache.size()-i>5)){
                cache.subList(0,i+1).clear();break;
            }
        }
    }

    void execute(String sql,Object[] filterValues) {
        if(busy) return;
        String structure=Cql.structure(sql);
        if(!Database.browse(sql)) {
            if(!writes.isSelected()) { status.setText("Enable Allow changes to run non-SELECT statements."); return; }
            if(!link.approve(this,Cql.sensitive(sql)?"Run statement containing a password? Review it in the editor.":sql,Link.destructive(sql))) return;
        }
        if(structure.matches("(?s).*\\bALLOW\\s+FILTERING\\b.*") &&
            !ask(this,"Potentially expensive query","ALLOW FILTERING may scan many partitions.","Run")) return;
        if(Database.browse(sql) && !structure.matches("(?s).*\\b(WHERE|LIMIT|ALLOW)\\b.*") &&
            !ask(this,"Potentially expensive query","No WHERE or LIMIT found. This may read many partitions.","Run")) return;
        writes.setSelected(false);
        String keyspace=ks(), level=consistency.getSelectedItem().toString();
        clear();
        boolean original=table!=null && table.select().equals(sql);
        Runnable failed=()->log(sql,"Failed",System.nanoTime(),0);
        if(Statements.parameters(sql)) {
            request(()->Statements.prepare(link.db,sql,keyspace),prepared->{
                Object[] values=prepared.fields().isEmpty()?new Object[0]:
                    filterValues==null?Statements.prompt(this,prepared.fields()):filterValues;
                if(values==null){status.setText("Cancelled");return;}
                query(sql,()->Statements.execute(link.db,prepared,values,level),false,filterValues!=null);
            },failed);
        } else query(sql,()->link.db.run(sql,keyspace,level),original,original);
    }

    void query(String sql,Callable<Page> operation,boolean canEdit,boolean exactTable) {
        long start=System.nanoTime();
        request(()->{
            try {return operation.call().forStatement(sql);}
            catch(Exception e) {
                if(Cql.sensitive(sql)) throw new IllegalStateException("Private statement failed. Check syntax and role permissions.");
                throw e;
            }
        },result->{
            editable=canEdit;tableResult=exactTable;
            receive(result,start);
            log(sql,"Success",start,result.rows().length);
        },()->log(sql,"Failed",start,0));
    }
    void export() {
        var chooser=new JFileChooser(); chooser.setSelectedFile(new java.io.File("results.csv"));
        if(chooser.showSaveDialog(this)!=0) return;
        var path=chooser.getSelectedFile().toPath();
        if(Files.exists(path)&&!ask(this,"Export","Overwrite file?","Overwrite")) return;
        Page current=page;
        task(()->{
            try(var writer=Files.newBufferedWriter(path)) {
                writer.write(Page.csvLine(current.headers())+"\r\n");
                for(var row:current.rows()) writer.write(Page.csvLine(row)+"\r\n");
            }
            return path;
        },p->status.setText("Exported current page to "+p));
    }
}
