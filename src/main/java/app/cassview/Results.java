package app.cassview;

import com.datastax.oss.driver.api.core.type.*;
import com.datastax.oss.driver.api.core.type.codec.registry.CodecRegistry;
import com.fasterxml.jackson.databind.*;
import java.awt.*;
import java.awt.datatransfer.StringSelection;
import java.awt.event.*;
import java.math.BigDecimal;
import java.util.*;
import java.util.List;
import java.util.regex.Pattern;
import javax.swing.*;
import javax.swing.table.*;
import static app.cassview.Ui.*;

final class Results {
    static final ObjectMapper JSON=new ObjectMapper().enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS);
    final Query q;
    final JTable grid;
    final JTextField search=new JTextField(13);
    final JButton columns=button("Columns",this::columns);
    final JButton copy=button("Copy",this::copyMenu);
    final JButton inspect=button("Inspect",this::inspect);
    final Set<Integer> hidden=new HashSet<>();
    final JLabel count=new JLabel();
    TableRowSorter<TableModel> sorter;
    Results(Query tab) {
        q=tab;grid=q.grid;
        search.putClientProperty("JTextField.placeholderText","Search this page");
        search.putClientProperty("JTextField.leadingIcon",Glyph.SEARCH);
        search.putClientProperty("JTextField.showClearButton",true);
        search.setMaximumSize(new Dimension(260,30));
        search.setMinimumSize(new Dimension(65,28));
        search.getAccessibleContext().setAccessibleName("Search this page");
        watch(search,this::filter);
        grid.addMouseListener(new MouseAdapter(){
            public void mouseClicked(MouseEvent e){
                if(e.getClickCount()==2 && SwingUtilities.isLeftMouseButton(e) && grid.rowAtPoint(e.getPoint())>=0) inspect();
            }
        });
        grid.registerKeyboardAction(e->inspect(),KeyStroke.getKeyStroke(KeyEvent.VK_ENTER,0),JComponent.WHEN_FOCUSED);
        grid.getSelectionModel().addListSelectionListener(e->controls());
        grid.getColumnModel().getSelectionModel().addListSelectionListener(e->controls());
    }
    void controls() {
        boolean ready=!q.busy && q.page!=null && q.page.headers().length>0;
        search.setEnabled(ready);columns.setEnabled(ready);
        copy.setEnabled(ready && grid.getSelectedRowCount()>0);
        inspect.setEnabled(ready && grid.getSelectedRowCount()==1 && grid.getSelectedColumnCount()==1);
    }
    void clear() {
        grid.setRowSorter(null);sorter=null;hidden.clear();search.setText("");count.setText("");
    }
    static int compare(Object a,Object b,DataType type) {
        if(Set.of("int","smallint","tinyint","bigint","varint","counter","float","decimal","double").contains(type.asCql(false,true))) {
            try {return new BigDecimal(a.toString()).compareTo(new BigDecimal(b.toString()));}
            catch(NumberFormatException ignored){}
        }
        return a.toString().compareToIgnoreCase(b.toString());
    }
    void display(Page page) {
        var sort=sorter==null?List.<RowSorter.SortKey>of():List.copyOf(sorter.getSortKeys());
        grid.setRowSorter(null);
        grid.setModel(page.model());
        sorter=new TableRowSorter<>(grid.getModel());
        for(int i=0;i<page.types().size();i++) {
            var type=page.types().get(i);
            sorter.setComparator(i,(a,b)->compare(a,b,type));
        }
        grid.setRowSorter(sorter);
        sorter.setSortKeys(sort);
        sorter.addRowSorterListener(e->grid.getTableHeader().repaint());
        applyColumns();filter();
    }
    void filter() {
        if(sorter==null) return;
        String term=search.getText();
        sorter.setRowFilter(term.isBlank()?null:RowFilter.regexFilter("(?iu)"+Pattern.quote(term)));
        count.setText(term.isBlank()?"":grid.getRowCount()+(grid.getRowCount()==1?" match":" matches"));
    }
    void columns() {
        var list=new JPanel(new GridLayout(0,1));
        var boxes=new ArrayList<JCheckBox>();
        for(int i=0;i<q.page.headers().length;i++) {
            var box=new JCheckBox(q.page.headers()[i],!hidden.contains(i));list.add(box);boxes.add(box);
        }
        var scroll=new JScrollPane(list);
        scroll.setPreferredSize(new Dimension(330,Math.min(360,list.getPreferredSize().height+15)));
        if(!ask(q,"Visible columns",scroll,"Apply")) return;
        if(boxes.stream().noneMatch(JCheckBox::isSelected)) {JOptionPane.showMessageDialog(q,"Keep at least one visible column.");return;}
        hidden.clear();
        for(int i=0;i<boxes.size();i++) if(!boxes.get(i).isSelected()) hidden.add(i);
        applyColumns();
    }
    void applyColumns() {
        grid.createDefaultColumnsFromModel();
        for(int i=grid.getColumnCount()-1;i>=0;i--)
            if(hidden.contains(i)) grid.removeColumn(grid.getColumnModel().getColumn(i));
        grid.setAutoResizeMode(grid.getColumnCount()>6?JTable.AUTO_RESIZE_OFF:JTable.AUTO_RESIZE_ALL_COLUMNS);
        for(int i=0;i<grid.getColumnCount();i++) grid.getColumnModel().getColumn(i).setPreferredWidth(170);
    }
    void copyMenu() {
        var menu=new JPopupMenu();
        for(String format:List.of("Text","CSV","JSON","INSERT")) {
            var item=menu.add(format.equals("INSERT")?"INSERT · full rows":format+" · visible columns");
            if(format.equals("INSERT")) item.setEnabled(q.tableResult && q.link.tables.contains(q.table));
            item.addActionListener(e->{
                try {clipboard(render(format));q.status.setText("Copied "+grid.getSelectedRowCount()+" rows as "+format);}
                catch(Exception ex){error(q,ex);}
            });
        }
        menu.show(copy,0,copy.getHeight());
    }
    static void clipboard(String text) {
        Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new StringSelection(text),null);
    }
    static String insert(Table table,Page p,int row) {
        var names=new StringJoiner(", ");var values=new StringJoiner(", ");
        for(int i=0;i<p.headers().length;i++) {
            String name=p.headers()[i];
            var field=table.columns().stream().filter(f->f.name().equals(name)).findFirst().orElseThrow();
            if(field.type().equals(DataTypes.COUNTER)) throw new IllegalArgumentException("Counter tables do not support INSERT.");
            names.add(Table.quote(name));
            Object value=p.rows()[row][i];
            if(value==null) values.add("null");
            else if(field.type().equals(DataTypes.TEXT)||field.type().equals(DataTypes.ASCII))
                values.add("'"+value.toString().replace("'","''")+"'");
            else values.add(value.toString());
        }
        return "INSERT INTO "+table.qualified()+" ("+names+") VALUES ("+values+");";
    }
    String render(String format) throws Exception {
        var out=new StringJoiner("\r\n");
        var json=new ArrayList<Map<String,Object>>();
        String[] names=new String[grid.getColumnCount()];
        for(int i=0;i<names.length;i++) names[i]=grid.getColumnName(i);
        if(format.equals("CSV")) out.add(Page.csvLine(names));
        if(format.equals("JSON") && new HashSet<>(Arrays.asList(names)).size()!=names.length)
            throw new IllegalArgumentException("Use unique column aliases for JSON.");
        for(int view:grid.getSelectedRows()) {
            int row=grid.convertRowIndexToModel(view);
            if(format.equals("INSERT")) {out.add(insert(q.table,q.page,row)); continue;}
            Object[] cells=new Object[names.length];var obj=new LinkedHashMap<String,Object>();
            var line=new StringJoiner("\t");
            for(int i=0;i<names.length;i++) {
                Object value=grid.getValueAt(view,i);
                cells[i]=value;line.add(Objects.toString(value,"NULL"));
                if(format.equals("JSON") && value!=null && !q.page.types().isEmpty()) {
                    String type=q.page.types().get(grid.convertColumnIndexToModel(i)).asCql(false,true);
                    if(type.equals("boolean")) value=Boolean.valueOf(value.toString());
                    if(type.matches("int|smallint|tinyint|bigint|varint|counter|float|decimal|double"))
                        try {value=new BigDecimal(value.toString());} catch(NumberFormatException ignored){}
                }
                obj.put(names[i],value);
            }
            json.add(obj);
            out.add(format.equals("CSV")?Page.csvLine(cells):line.toString());
        }
        return format.equals("JSON")?JSON.writerWithDefaultPrettyPrinter().writeValueAsString(json):out.toString();
    }

    static String pretty(String raw,DataType type) {
        try {
            if(type.equals(DataTypes.BLOB)) {
                byte[] data=HexFormat.of().parseHex(raw.substring(2));
                var lines=new StringBuilder(data.length+" bytes\n");
                for(int i=0;i<Math.min(data.length,4096);i+=16)
                    lines.append(String.format("%08x  ",i)).append(HexFormat.ofDelimiter(" ").formatHex(data,i,Math.min(i+16,data.length))).append('\n');
                if(data.length>4096) lines.append("Preview limited to 4096 bytes.");
                return lines.toString();
            }
            if(type instanceof ListType||type instanceof SetType||type instanceof MapType)
                return JSON.writerWithDefaultPrettyPrinter().with(new com.fasterxml.jackson.core.util.DefaultPrettyPrinter()
                        .withArrayIndenter(com.fasterxml.jackson.core.util.DefaultIndenter.SYSTEM_LINEFEED_INSTANCE))
                    .writeValueAsString(CodecRegistry.DEFAULT.codecFor(type).parse(raw));
            if(raw.stripLeading().startsWith("{")||raw.stripLeading().startsWith("["))
                return JSON.writerWithDefaultPrettyPrinter().writeValueAsString(JSON.readTree(raw));
        } catch(Exception ignored) {}
        return raw;
    }
    static Page metadata(Cluster cluster,Table table,Page page,int row,String name) {
        var where=new StringJoiner(" AND ");var args=new ArrayList<Object>();
        for(Field key:table.keys()) {
            int index=Arrays.asList(page.headers()).indexOf(key.name());
            if(index<0||page.rows()[row][index]==null) throw new IllegalArgumentException("A full primary key is required.");
            where.add(Table.quote(key.name())+" = ?");
            args.add(Rows.parse(key,page.rows()[row][index].toString(),cluster.session().getContext().getCodecRegistry()));
        }
        String id=Table.quote(name);
        String sql="SELECT TTL("+id+"), WRITETIME("+id+") FROM "+table.qualified()+" WHERE "+where+" LIMIT 1";
        return cluster.execute(cluster.session().prepare(sql).bind(args.toArray()));
    }
    void inspect() {
        if(!inspect.isEnabled()) return;
        Page page=q.page;
        int row=grid.convertRowIndexToModel(grid.getSelectedRow()),col=grid.convertColumnIndexToModel(grid.getSelectedColumn());
        DataType type=page.types().get(col);
        Object value=page.rows()[row][col];
        String raw=Objects.toString(value,"NULL"),name=page.headers()[col];
        var tabs=new JTabbedPane();
        String formatted=pretty(raw,type);
        if(!formatted.equals(raw)) tabs.addTab("Formatted",text(formatted));
        tabs.addTab("Raw",text(raw));tabs.setPreferredSize(new Dimension(660,310));
        var label=new JLabel();
        var lookup=button("TTL & write time",()->{
            label.setText("Loading…");
            work(q,()->metadata((Cluster)q.link.db,q.table,page,row,name),p->{
                if(p.rows().length==0){label.setText("Row no longer exists.");return;}
                var cells=p.rows()[0];
                String timestamp="Unavailable";
                if(cells[1]!=null) {
                    long us=Long.parseLong(cells[1].toString());
                    timestamp=java.time.Instant.ofEpochSecond(Math.floorDiv(us,1000000),Math.floorMod(us,1000000)*1000L).toString();
                }
                label.setText("TTL: "+(cells[0]==null?"None":cells[0]+" s")+"    Written: "+timestamp);
            },()->{if(label.getText().equals("Loading…"))label.setText("Lookup failed.");});
        });
        lookup.setEnabled(q.tableResult && q.link.db instanceof Cluster && q.link.tables.contains(q.table)
            && q.table.columns().stream().anyMatch(f->f.name().equals(name)&&f.role().isEmpty())
            && !type.equals(DataTypes.COUNTER) && !(type instanceof ListType||type instanceof SetType||type instanceof MapType||type instanceof UserDefinedType));
        if(!lookup.isEnabled()) label.setText("Metadata requires a live, regular scalar table column.");
        JOptionPane.showMessageDialog(q,new Object[]{tabs,bar(button("Copy raw",()->clipboard(raw)),lookup,label)},
            name+" · "+type.asCql(false,true),JOptionPane.PLAIN_MESSAGE);
    }
}
