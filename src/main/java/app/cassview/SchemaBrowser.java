package app.cassview;

import javax.swing.*;
import java.awt.*;
import java.util.*;
import static app.cassview.Ui.*;

final class SchemaBrowser extends JPanel {
    final Admin admin;
    final Catalog catalog;
    final JTextField search=new JTextField();
    final DefaultListModel<Catalog.Entry> model=new DefaultListModel<>();
    final JList<Catalog.Entry> list=new JList<>(model);
    final org.fife.ui.rsyntaxtextarea.RSyntaxTextArea definition=new org.fife.ui.rsyntaxtextarea.RSyntaxTextArea();
    final JLabel summary=new JLabel();
    final JButton copy=button("Copy CQL",()->{
        var value=new java.awt.datatransfer.StringSelection(definition.getText());
        try {
            Toolkit.getDefaultToolkit().getSystemClipboard().setContents(value,null);
            summary.setText("Copied");
        } catch(IllegalStateException ex) {summary.setText("Clipboard busy");}
    });
    final JComboBox<Catalog.Key> links=new JComboBox<>();
    final JButton go=button("Go to",()->{
        if(links.getSelectedItem() instanceof Catalog.Key next) select(next);
    });
    final JButton add=button("Add field…",()->edit(false));
    final JButton drop=button("Drop object…",()->edit(true));

    SchemaBrowser(Admin admin,Catalog catalog,Catalog.Key key) {
        super(new BorderLayout(8,8));
        this.admin=admin;this.catalog=catalog;
        search.putClientProperty("JTextField.placeholderText","Search objects by kind or name");
        search.getAccessibleContext().setAccessibleName("Search schema");
        list.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        list.addListSelectionListener(e->{if(!e.getValueIsAdjusting()) details();});
        list.setFixedCellHeight(30);
        list.getAccessibleContext().setAccessibleName("Schema objects");
        links.getAccessibleContext().setAccessibleName("Related objects");
        definition.setSyntaxEditingStyle("text/cql");
        String theme=com.formdev.flatlaf.FlatLaf.isLafDark()?"dark":"default";
        try(var in=getClass().getResourceAsStream("/org/fife/ui/rsyntaxtextarea/themes/"+theme+".xml")) {
            org.fife.ui.rsyntaxtextarea.Theme.load(in).apply(definition);
        } catch(java.io.IOException ignored) { /* Fall back to the editor defaults. */ }
        definition.setEditable(false);
        definition.setHighlightCurrentLine(false);
        if(com.formdev.flatlaf.FlatLaf.isLafDark()) {
            definition.setBackground(new Color(0x111827));
            definition.getSyntaxScheme().getStyle(org.fife.ui.rsyntaxtextarea.Token.RESERVED_WORD).foreground=new Color(0xc084fc);
        }
        definition.setFont(new Font(Font.MONOSPACED,Font.PLAIN,14));
        definition.setMargin(new Insets(10,10,10,10));
        definition.getAccessibleContext().setAccessibleName("CQL definition");
        var split=new JSplitPane(JSplitPane.HORIZONTAL_SPLIT,new JScrollPane(list),new JScrollPane(definition));
        split.setPreferredSize(new Dimension(820,410));split.setDividerLocation(255);
        add(bar(search,summary,copy),BorderLayout.NORTH);add(split);
        add(bar(new JLabel("Related"),links,go,Box.createHorizontalGlue(),add,drop),BorderLayout.SOUTH);
        registerKeyboardAction(e->{search.requestFocusInWindow();search.selectAll();},
                KeyStroke.getKeyStroke("control F"),WHEN_ANCESTOR_OF_FOCUSED_COMPONENT);
        watch(search,this::filter);
        filter();if(key!=null) select(key);
    }

    void select(Catalog.Key key) {
        search.setText("");
        for(int i=0;i<model.size();i++) if(model.get(i).key().equals(key)) {
            list.setSelectedIndex(i);list.ensureIndexIsVisible(i);return;
        }
    }

    void filter() {
        String term=search.getText().strip().toLowerCase(Locale.ROOT);
        model.clear();
        for(var item:catalog.entries()) if(item.toString().toLowerCase(Locale.ROOT).contains(term)) model.addElement(item);
        if(!model.isEmpty()) list.setSelectedIndex(0);else details();
    }

    void details() {
        var item=list.getSelectedValue();
        summary.setText(model.size()+" of "+catalog.entries().size());
        copy.setEnabled(item!=null);
        go.setEnabled(false);links.setEnabled(false);
        definition.setText(item==null?"No matching objects.":item.cql());
        definition.setCaretPosition(0);
        links.removeAllItems();
        boolean writable=item!=null&&!catalog.space().equals("system")&&!catalog.space().startsWith("system_");
        add.setEnabled(writable&&item.key().kind()==Catalog.Kind.TYPE);
        drop.setEnabled(writable&&EnumSet.of(Catalog.Kind.TYPE,Catalog.Kind.INDEX,Catalog.Kind.VIEW,Catalog.Kind.TABLE).contains(item.key().kind()));
        if(item==null)return;
        var available=new HashSet<Catalog.Key>();
        catalog.entries().forEach(e->available.add(e.key()));
        item.references().stream().filter(available::contains).forEach(links::addItem);
        for(var other:catalog.entries()) if(other.references().contains(item.key())) links.addItem(other.key());
        go.setEnabled(links.getItemCount()>0);links.setEnabled(go.isEnabled());
    }

    void edit(boolean remove) {
        var key=list.getSelectedValue().key();
        SwingUtilities.getWindowAncestor(this).dispose();
        if(!remove) admin.type(key.name());
        else {
            String kind=key.kind()==Catalog.Kind.VIEW?"MATERIALIZED VIEW":key.kind().name();
            Schema.preview(admin.app,admin.link,"DROP "+kind+" "+Table.quote(catalog.space())+"."+Table.quote(key.name())+";");
        }
    }

    void showDialog() {
        JOptionPane.showMessageDialog(admin.app,this,"Schema · "+admin.link+" · "+catalog.space(),JOptionPane.PLAIN_MESSAGE);
    }
}
