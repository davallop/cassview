package app.cassview;

import java.awt.*;
import java.nio.file.*;
import java.util.*;
import java.util.List;
import javax.swing.*;
import static app.cassview.Ui.*;

final class Compare extends JPanel {
    record Side(Link link,String space,boolean sample) {
        public String toString(){return sample?"Demo · store_preview (sample)":link.name+" · "+link.env+" / "+space;}
        Catalog read() {
            if(sample)return new Catalog(space,List.of(new Catalog.Entry(new Catalog.Key(Catalog.Kind.TABLE,"customers"),
                    "CREATE TABLE store_preview.customers (id uuid PRIMARY KEY, name text);",List.of())));
            return Catalog.read(link.db,space);
        }
    }

    static void choose(CassView app,Link current,String selected) {
        var sides=new ArrayList<Side>();
        for(var link:app.links.values()) {
            for(String ks:link.db.spaces())sides.add(new Side(link,ks,false));
            if(link.db instanceof Demo)sides.add(new Side(link,"store_preview",true));
        }
        var source=new JComboBox<>(sides.toArray(Side[]::new));
        var target=new JComboBox<>(sides.toArray(Side[]::new));
        sides.stream().filter(s->s.link()==current&&!s.sample()&&(selected==null||s.space().equals(selected)))
                .findFirst().ifPresent(source::setSelectedItem);
        target.setSelectedIndex(-1);
        if(current.db instanceof Demo)sides.stream().filter(Side::sample).findFirst().ifPresent(target::setSelectedItem);
        while(ask(app,"Compare schemas",new Object[]{"Source · desired schema",source,"Target · existing schema",target,
                "Uses cached metadata. Refresh each connection first if the schema has changed.",
                "Preview and export only. No statements will run."},"Compare")){
            var a=(Side)source.getSelectedItem();var b=(Side)target.getSelectedItem();
            if(a==null||b==null||a.equals(b)){
                JOptionPane.showMessageDialog(app,"Select two distinct keyspaces or connections.");continue;
            }
            work(app,()->SchemaDiff.compare(a.read(),b.read()),diff->{
                if(!app.isDisplayable()||!app.links.containsValue(a.link())||!app.links.containsValue(b.link()))return;
                var panel=new Compare(diff,a.toString(),b.toString());
                JOptionPane.showMessageDialog(app,panel,"Compare schemas",JOptionPane.PLAIN_MESSAGE);
            },()->{});
            return;
        }
    }

    final SchemaDiff diff;
    final JTable grid=new JTable();
    final JTextArea left=area(),right=area();
    final JCheckBox differences=new JCheckBox("Differences only",true);
    final JTextField search=new JTextField(16);
    final List<SchemaDiff.Row> visible=new ArrayList<>();
    final JLabel summary=new JLabel();

    static JTextArea area(){
        var text=new org.fife.ui.rsyntaxtextarea.RSyntaxTextArea();
        boolean dark=com.formdev.flatlaf.FlatLaf.isLafDark();
        text.setSyntaxEditingStyle("text/cql");
        try(var in=Compare.class.getResourceAsStream("/org/fife/ui/rsyntaxtextarea/themes/"+(dark?"dark":"default")+".xml")){
            org.fife.ui.rsyntaxtextarea.Theme.load(in).apply(text);
        } catch(java.io.IOException ignored) { /* Editor defaults remain usable. */ }
        text.setHighlightCurrentLine(false);
        if(dark){
            text.setBackground(new Color(0x111827));
            text.getSyntaxScheme().getStyle(org.fife.ui.rsyntaxtextarea.Token.RESERVED_WORD).foreground=new Color(0xc084fc);
        }
        text.setEditable(false);text.setFont(new Font(Font.MONOSPACED,Font.PLAIN,13));
        text.setMargin(new Insets(10,10,10,10));return text;
    }
    static JPanel pane(String heading,JTextArea text) {
        var panel=new JPanel(new BorderLayout());
        var label=title(heading,13);
        label.setBorder(BorderFactory.createEmptyBorder(5,6,6,5));
        panel.add(label,BorderLayout.NORTH);panel.add(new JScrollPane(text));
        text.getAccessibleContext().setAccessibleName(heading);
        return panel;
    }
    Compare(SchemaDiff diff,String source,String target){
        super(new BorderLayout(6,6));this.diff=diff;
        var bounds=GraphicsEnvironment.isHeadless()?new Rectangle(1100,800):
                GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();
        setPreferredSize(new Dimension(Math.min(980,bounds.width-100),Math.min(600,bounds.height-155)));
        search.putClientProperty("JTextField.placeholderText","Filter objects");
        search.getAccessibleContext().setAccessibleName("Filter schema differences");
        grid.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        grid.getAccessibleContext().setAccessibleName("Schema differences");
        grid.setDefaultRenderer(Object.class,new javax.swing.table.DefaultTableCellRenderer(){
            public Component getTableCellRendererComponent(JTable table,Object value,boolean selected,boolean focus,int row,int column){
                super.getTableCellRendererComponent(table,value,selected,focus,row,column);
                putClientProperty("html.disable",true);
                if(value instanceof SchemaDiff.Status state) {
                    boolean dark=com.formdev.flatlaf.FlatLaf.isLafDark();
                    setFont(table.getFont().deriveFont(Font.BOLD));
                    if(!selected)setForeground(switch(state){
                        case Missing -> new Color(dark?0xf9bd68:0x894709);
                        case Modified -> new Color(dark?0x93c5fd:0x164cac);
                        case Extra -> new Color(dark?0xd8b4fe:0x7734a7);
                        case Equal -> new Color(dark?0x5eead4:0x066953);
                    });
                }else if(!selected)setForeground(table.getForeground());
                return this;
            }
        });
        grid.getSelectionModel().addListSelectionListener(e->{if(!e.getValueIsAdjusting())details();});
        differences.addActionListener(e->refresh());watch(search,this::refresh);
        add(bar(search,differences,Box.createHorizontalGlue(),summary),BorderLayout.NORTH);
        var panes=new JSplitPane(JSplitPane.HORIZONTAL_SPLIT,pane("Source · "+source,left),pane("Target · "+target,right));
        panes.setResizeWeight(.5);panes.setDividerLocation(getPreferredSize().width/2);
        var split=new JSplitPane(JSplitPane.VERTICAL_SPLIT,new JScrollPane(grid),panes);
        split.setResizeWeight(.4);split.setDividerLocation(getPreferredSize().height/3);add(split);
        add(bar(new JLabel("Migration includes all differences, regardless of filter."),Box.createHorizontalGlue(),
                button("Preview migration…",()->preview(source,target))),BorderLayout.SOUTH);
        differences.setSelected(diff.rows().stream().anyMatch(r->r.status()!=SchemaDiff.Status.Equal));
        refresh();
    }
    void refresh(){
        var m=model(new Object[0][],"Status","Kind","Object");
        String term=search.getText().strip().toLowerCase(Locale.ROOT);
        grid.clearSelection();visible.clear();
        for(var r:diff.rows()) {
            if(differences.isSelected()&&r.status()==SchemaDiff.Status.Equal)continue;
            if(!(r.key()+" "+r.status()).toLowerCase(Locale.ROOT).contains(term))continue;
            visible.add(r);m.addRow(new Object[]{r.status(),r.key().kind(),r.key().name()});
        }
        grid.setModel(m);grid.setAutoCreateRowSorter(true);
        grid.getColumnModel().getColumn(2).setPreferredWidth(340);
        summary.setText(visible.size()+" of "+diff.rows().size()+" objects");
        if(!visible.isEmpty())grid.setRowSelectionInterval(0,0);
        details();
    }
    void details(){
        int index=grid.getSelectedRow();
        var row=index<0?null:visible.get(grid.convertRowIndexToModel(index));
        left.setText(row==null?"No matching objects.":row.left()==null?"Absent from source":row.left().cql());
        right.setText(row==null?"No matching objects.":row.right()==null?"Absent from target":row.right().cql());
        left.setCaretPosition(0);right.setCaretPosition(0);
    }
    void preview(String source,String target){
        try {
            var script=area();
            String heading=("-- From "+source+" to "+target).replaceAll("[\\p{Cntrl}\\p{Zl}\\p{Zp}]"," ");
            script.setText(heading+"\n"+diff.migration());script.setCaretPosition(0);
            var view=new JScrollPane(script);view.setPreferredSize(new Dimension(730,360));
            if(!ask(this,"Review proposed migration",new Object[]{"Source · "+source,"Target · "+target,
                    "Only additive changes are proposed. Review comments and dependencies manually.",view},"Export CQL…"))return;
            var files=new JFileChooser();files.setSelectedFile(new java.io.File("migration.cql"));
            if(files.showSaveDialog(this)!=JFileChooser.APPROVE_OPTION)return;
            var path=files.getSelectedFile().toPath();
            if(Files.exists(path)&&!ask(this,"Overwrite existing file?",path.toString(),"Overwrite"))return;
            Files.writeString(path,script.getText());
            summary.setText("Saved "+path.getFileName());
        } catch(Exception e){error(this,e);}
    }
}
