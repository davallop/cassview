package app.cassview;

import com.formdev.flatlaf.*;
import javax.swing.*;
import javax.swing.tree.*;
import java.awt.*;
import java.awt.event.*;
import java.nio.file.*;
import java.util.*;
import java.util.List;
import static app.cassview.Ui.*;

public class CassView extends JFrame {
    final Path dir=Path.of(System.getProperty("user.home"),".cassview");
    final Path file=dir.resolve("profiles.properties");
    final Library library;
    final Recovery recovery;
    final Diagnostics diagnostics;
    Tuning tuning;
    final Map<String,Profile> profiles=new TreeMap<>();
    final Map<String,Link> links=new LinkedHashMap<>();
    final JComboBox<Link> active=new JComboBox<>();
    final JTabbedPane tabs=new JTabbedPane();
    final JTree tree=new JTree();
    final JTextField filter=new JTextField();
    final JButton disconnect=tool(Glyph.CONNECT,"","Disconnect",this::disconnect);
    final JButton reload=tool(Glyph.REFRESH,"","Refresh schema",this::refresh);
    final Map<Link,Set<List<String>>> expanded=new HashMap<>();
    final Set<Link> refreshing=new HashSet<>();
    Link displayed;
    int sidebarWidth=300;
    final JLabel status=new JLabel("Ready");
    final JSplitPane split=new JSplitPane();
    int counter;
    boolean connecting;

    public static void main(String[] args) {
        Locale.setDefault(Locale.ENGLISH);
        SwingUtilities.invokeLater(()->{
            FlatLightLaf.setup();
            try { new CassView().setVisible(true); } catch(Exception ex) { Ui.error(null,ex); }
        });
    }

    CassView() throws Exception {
        super("CassView");
        setIconImage(javax.imageio.ImageIO.read(CassView.class.getResource("/cassview.png")));
        Privacy.prepare(dir);
        library=new Library(dir);
        tuning=Tuning.load(library);
        diagnostics=new Diagnostics(dir,Boolean.parseBoolean(library.get("diagnostics","false")));
        recovery=new Recovery(this);
        UIManager.put("Component.arc",8);
        UIManager.put("Button.arc",8);
        UIManager.put("Table.rowHeight",28);
        UIManager.put("Button.margin",new Insets(5,9,5,9));
        UIManager.put("defaultFont",UIManager.getFont("Label.font").deriveFont(14f));
        UIManager.put("ScrollPane.border",BorderFactory.createEmptyBorder());
        UIManager.put("SplitPane.dividerSize",5);
        UIManager.put("TabbedPane.tabHeight",38);
        tabs.setTabLayoutPolicy(JTabbedPane.SCROLL_TAB_LAYOUT);
        UIManager.put("TabbedPane.showTabSeparators",true);
        setDefaultCloseOperation(DO_NOTHING_ON_CLOSE);
        addWindowListener(new WindowAdapter() {
            public void windowClosing(WindowEvent e) { shutdown(); }
        });
        var brand=title("CassView",21); brand.setIcon(Glyph.DATABASE);brand.setIconTextGap(9);
        var header=bar(brand,Box.createHorizontalStrut(20),tool(Glyph.CONNECT,"Connect","Manage connections",this::connect),
            tool(Glyph.PLUS,"New query","New query (Ctrl+T)",()->open(current(),"","",null)),
            tool(Glyph.FILE,"Open CQL","Open a CQL file",this::load),Box.createHorizontalGlue(),
            tool(Glyph.KEY,"Roles","Users and roles for the Explorer connection",()->Roles.show(this,current())),
            tool(Glyph.STAR,"Favorites","Saved queries",()->library.show(this,"Favorites")),
            tool(Glyph.HISTORY,"History","Query history",()->library.show(this,"History")),
            tool(Glyph.SETTINGS,"Settings","Appearance and storage",this::settings));
        String[] labels=Arrays.stream(header.getComponents()).map(c->c instanceof JButton b?b.getText():"").toArray(String[]::new);
        header.addComponentListener(new ComponentAdapter(){
            public void componentResized(ComponentEvent event){
                for(int i=0;i<labels.length;i++) if(header.getComponent(i) instanceof JButton b)
                    b.setText(header.getWidth()<1080 && i>7?"":labels[i]);
            }
        });
        header.setBorder(BorderFactory.createEmptyBorder(10,16,10,12));
        header.setBackground(new Color(0x132339));
        header.getComponent(0).setForeground(new Color(0x6ee7d5));
        for(var item:header.getComponents()) if(item instanceof JButton b) {
            b.setForeground(new Color(0xe2e8f0));
            b.putClientProperty("FlatLaf.style","toolbar.hoverBackground: #354961; toolbar.pressedBackground: #455e76");
        }
        add(header,BorderLayout.NORTH);
        var sidebar=new JPanel(new BorderLayout());
        sidebar.setMinimumSize(new Dimension(245,200));
        active.addActionListener(e->{if(current()!=displayed) schema();});
        var heading=new JPanel(new BorderLayout());
        heading.add(bar(title("Explorer",16),Box.createHorizontalGlue(),
                button("Compare",()->Compare.choose(this,current(),null)),reload,disconnect),BorderLayout.NORTH);
        active.setToolTipText("Connection for new tabs");
        var selector=new JPanel(new BorderLayout(0,8));
        selector.setBorder(BorderFactory.createEmptyBorder(0,12,12,12));
        var connections=new JPanel(new BorderLayout(3,0));
        connections.add(active);
        connections.add(tool(Glyph.CONNECT,"","Reconnect and keep tabs (Ctrl+Shift+R)",this::reconnect),BorderLayout.EAST);
        selector.add(connections,BorderLayout.NORTH);
        active.getAccessibleContext().setAccessibleName("Explorer connection");
        tree.getAccessibleContext().setAccessibleName("Schema explorer");
        tabs.getAccessibleContext().setAccessibleName("Query tabs");
        filter.putClientProperty("JTextField.placeholderText","Filter tables and keyspaces");
        filter.putClientProperty("JTextField.leadingIcon",Glyph.SEARCH);
        filter.putClientProperty("JTextField.showClearButton",true);
        filter.getAccessibleContext().setAccessibleName("Filter schema");
        watch(filter,this::schema);
        selector.add(filter);
        heading.add(selector);
        sidebar.add(heading,BorderLayout.NORTH);
        tree.setRootVisible(false); tree.setShowsRootHandles(true); tree.setRowHeight(31);
        tree.setBorder(BorderFactory.createEmptyBorder(6,5,6,5));
        tree.setCellRenderer(new DefaultTreeCellRenderer(){
            {putClientProperty("html.disable",true);}
            public Component getTreeCellRendererComponent(JTree t,Object node,boolean sel,boolean exp,boolean leaf,int row,boolean focus) {
                super.getTreeCellRendererComponent(t,node,sel,exp,leaf,row,focus);
                Object value=((DefaultMutableTreeNode)node).getUserObject();
                setIcon(value instanceof Field f?(f.key()?Glyph.KEY:Glyph.COLUMN):value instanceof Table?Glyph.TABLE:Glyph.DATABASE);
                setIconTextGap(8);
                setFont(t.getFont().deriveFont(value instanceof String?Font.BOLD:Font.PLAIN,value instanceof Field?13f:14f));
                return this;
            }
        });
        tree.registerKeyboardAction(e->browse(tree.getSelectionPath()),KeyStroke.getKeyStroke(KeyEvent.VK_ENTER,0),JComponent.WHEN_FOCUSED);
        tree.addMouseListener(new MouseAdapter(){
            public void mouseClicked(MouseEvent e) {
                var path=tree.getPathForLocation(e.getX(),e.getY());
                if(path==null) return;
                if(e.getClickCount()==2 && path.getPathCount()>2 && SwingUtilities.isLeftMouseButton(e)) browse(path);
                if(SwingUtilities.isRightMouseButton(e)) {
                    var menu=new JPopupMenu();
                    tree.setSelectionPath(path);
                    if(((DefaultMutableTreeNode)path.getLastPathComponent()).getUserObject() instanceof Table table) {
                        Link link=current();
                        menu.add("Filter rows").addActionListener(a->TableTools.search(CassView.this,link,table));
                        menu.add(TableTools.templates(CassView.this,link,table));
                        menu.addSeparator();
                    }
                    String space=path.getPathComponent(1).toString();
                    Object selected=((DefaultMutableTreeNode)path.getLastPathComponent()).getUserObject();
                    if(selected instanceof Field)selected=((DefaultMutableTreeNode)path.getParentPath().getLastPathComponent()).getUserObject();
                    new Admin(CassView.this,current(),space).menu(menu,selected instanceof Table t?t:null);
                    menu.addSeparator();
                    menu.add("Create keyspace").addActionListener(a->Schema.keyspace(CassView.this,current()));
                    menu.add("Create table").addActionListener(a->Schema.table(CassView.this,current()));
                    menu.show(tree,e.getX(),e.getY());
                }
            }
        });
        sidebar.add(new JScrollPane(tree));
        sidebar.add(bar(tool(Glyph.PLUS,"Keyspace","Create keyspace",()->Schema.keyspace(this,current())),
            tool(Glyph.PLUS,"Table","Create table",()->Schema.table(this,current()))),BorderLayout.SOUTH);
        split.setLeftComponent(sidebar); split.setRightComponent(tabs);
        split.setDividerLocation(sidebarWidth);
        add(split);
        add(bar(tool(Glyph.PANEL,"","Toggle explorer",()->{
            if(sidebar.isVisible()) sidebarWidth=split.getDividerLocation();
            sidebar.setVisible(!sidebar.isVisible()); split.setDividerLocation(sidebar.isVisible()?sidebarWidth:0);
        }),status,Box.createHorizontalGlue(),new JLabel("CassView   " + Release.VERSION)),BorderLayout.SOUTH);
        tabs.addChangeListener(e->{ if(selected()!=null && current()!=selected().link) active.setSelectedItem(selected().link); });
        shortcut(KeyEvent.VK_T,()->open(current(),"","",null));
        shortcut(KeyEvent.VK_W,()->close(selected()));
        shortcut(KeyEvent.VK_L,()->focusExplorer());
        shortcut(KeyEvent.VK_E,()->{if(selected()!=null)selected().editor.requestFocusInWindow();});
        shortcut(KeyEvent.VK_G,()->{if(selected()!=null)selected().grid.requestFocusInWindow();});
        getRootPane().registerKeyboardAction(e->reconnect(),KeyStroke.getKeyStroke("control shift R"),JComponent.WHEN_IN_FOCUSED_WINDOW);
        shortcut(KeyEvent.VK_O,this::load);
        shortcut(KeyEvent.VK_S,()->{if(selected()!=null) selected().save();});
        var bounds=GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();
        setMinimumSize(new Dimension(Math.min(990,bounds.width),Math.min(610,bounds.height)));
        setSize(Math.min(1320,bounds.width),Math.min(820,bounds.height)); setLocationRelativeTo(null);
        applyTheme();
        var demo=new Demo();
        register(new Link("Demo","Development",demo,demo.tables()));
        open(current(),"store",Demo.ORDERS.select(),Demo.ORDERS).run(false);
        library.restore(this,current());
        try { Profile.load(file).forEach(p->profiles.put(p.name(),p)); } catch(Exception ex) { Ui.error(this,ex); }
    }

    void focusExplorer(){
        if(!split.getLeftComponent().isVisible()){
            split.getLeftComponent().setVisible(true);
            split.setDividerLocation(sidebarWidth);
        }
        filter.requestFocusInWindow();
    }

    void shortcut(int key,Runnable action) {
        getRootPane().registerKeyboardAction(e->action.run(),KeyStroke.getKeyStroke(key,
            Toolkit.getDefaultToolkit().getMenuShortcutKeyMaskEx()),JComponent.WHEN_IN_FOCUSED_WINDOW);
    }
    void applyTheme() {
        String mode=library.get("theme","System");
        Color desktop=SystemColor.window;
        boolean dark=mode.equals("Dark") || mode.equals("System") && desktop.getRed()<128;
        if(dark) FlatDarkLaf.setup(); else FlatLightLaf.setup();
        var panel=new javax.swing.plaf.ColorUIResource(dark?0x172033:0xf1f5f9);
        var surface=new javax.swing.plaf.ColorUIResource(dark?0x101a2b:0xffffff);
        var text=new javax.swing.plaf.ColorUIResource(dark?0xe2e8f0:0x233349);
        for(String key:List.of("Panel","TabbedPane","SplitPane","TableHeader","CheckBox","ToolBar"))
            UIManager.put(key+".background",panel);
        for(String key:List.of("Tree","Table","Viewport","ScrollPane","ComboBox","TextField"))
            UIManager.put(key+".background",surface);
        for(String key:List.of("Tree","Table","TableHeader","Label","ComboBox","CheckBox","TextField","TabbedPane"))
            UIManager.put(key+".foreground",text);
        UIManager.put("Tree.textForeground",text);
        UIManager.put("Tree.textBackground",surface);
        UIManager.put("Button.background",new javax.swing.plaf.ColorUIResource(dark?0x243450:0xffffff));
        UIManager.put("TabbedPane.underlineColor",new Color(0x14b8a6));
        UIManager.put("Table.alternateRowColor",new Color(dark?0x142035:0xf7fafc));
        UIManager.put("TableHeader.height",33);
        UIManager.put("Table.gridColor",new javax.swing.plaf.ColorUIResource(dark?0x25344a:0xe9eff5));
        UIManager.put("TableHeader.separatorColor",new javax.swing.plaf.ColorUIResource(dark?0x324359:0xdce5ef));
        UIManager.put("Table.intercellSpacing",new Dimension(1,1));
        SwingUtilities.updateComponentTreeUI(this);
        for(var c:tabs.getComponents()) if(c instanceof Query q) q.theme();
    }
    void settings() {
        var mode=new JComboBox<>(new String[]{"System","Dark","Light"});
        mode.setSelectedItem(library.get("theme","System"));
        var size=new JSpinner(new SpinnerNumberModel(library.number("font",16,10,36),10,36,1));
        var history=new JCheckBox("Store query history locally (includes literal values)",Boolean.parseBoolean(library.get("history","false")));
        var days=new JSpinner(new SpinnerNumberModel(library.number("days",30,1,3650),1,3650,1));
        var erase=new JCheckBox("Delete all existing history");
        var restore=new JCheckBox("Recover query drafts after a crash or exit (autosave every 2 seconds)",library.restoreEnabled());
        var logging=new JCheckBox("Save error timestamps and categories locally",diagnostics.enabled);
        var connect=new JSpinner(new SpinnerNumberModel(tuning.connect(),1,120,1));
        var request=new JSpinner(new SpinnerNumberModel(tuning.request(),1,600,1));
        var schema=new JSpinner(new SpinnerNumberModel(tuning.schema(),1,600,1));
        var rows=new JSpinner(new SpinnerNumberModel(tuning.pageSize(),10,500,10));
        var memory=new JSpinner(new SpinnerNumberModel(tuning.cacheMiB(),1,64,1));
        var font=new JComboBox<>(GraphicsEnvironment.getLocalGraphicsEnvironment().getAvailableFontFamilyNames());
        font.setSelectedItem(library.get("family",Font.MONOSPACED));
        var sections=new JTabbedPane();
        var updates=button("Check for updates",()->Release.check(this));
        updates.setToolTipText("Contact GitHub for the latest published release. No automatic downloads.");
        settingsPage(sections,"Editor","Theme",mode,"Editor font",font,"Editor font size",size,
                "Ctrl+L · Explorer filter     Ctrl+E · Editor     Ctrl+G · Results",
                "Ctrl+Shift+R · Reconnect     Ctrl+Enter · Run",updates);
        settingsPage(sections,"Data and privacy",history,"Retention in days",days,erase,restore,
                "History, favorites and drafts are unencrypted. PASSWORD statements are excluded.",
                logging,button("View diagnostics",()->diagnostics.show(this)));
        settingsPage(sections,"Performance","Connect timeout per attempt (seconds)",connect,
                "Request timeout (seconds)",request,"Schema timeout (seconds)",schema,"Rows per page (driver hint)",rows,
                "Estimated page cache per tab (MiB)",memory,"Reconnect to apply timeouts and page size. Current page is always kept.");
        if(ask(this,"Settings",sections,"Save")) try {
            for(var spinner:List.of(size,days,connect,request,schema,rows,memory))spinner.commitEdit();
            var next=new Tuning((int)connect.getValue(),(int)request.getValue(),(int)schema.getValue(),(int)rows.getValue(),(int)memory.getValue());
            if(erase.isSelected() && !ask(this,"Clear history","Delete all query history from this device?","Delete")) return;
            if(library.restoreEnabled()&&!restore.isSelected()&&!ask(this,"Disable recovery",
                    "Delete saved drafts for all connections? Open tabs will stay open.","Delete drafts"))return;
            library.set("family",font.getSelectedItem().toString());
            recovery.configure(restore.isSelected());
            next.save(library);tuning=next;
            library.set("diagnostics",String.valueOf(logging.isSelected()));diagnostics.enabled=logging.isSelected();
            library.set("theme",mode.getSelectedItem().toString()); library.set("font",size.getValue().toString());
            library.set("history",String.valueOf(history.isSelected())); library.set("days",days.getValue().toString());
            if(erase.isSelected()) library.execute("DELETE FROM items WHERE kind='History'");
            library.purge(); applyTheme();
        } catch(Exception e) { Ui.error(this,e); }
    }
    static void settingsPage(JTabbedPane pane,String name,Object... entries) {
        var panel=new JPanel();
        panel.setLayout(new BoxLayout(panel,BoxLayout.Y_AXIS));
        panel.setBorder(BorderFactory.createEmptyBorder(12,14,12,14));
        String label=name;
        for(var entry:entries){
            if(entry instanceof String s)label=s;
            var item=entry instanceof String s?new JLabel(s):(JComponent)entry;
            item.setAlignmentX(0);
            if(item instanceof JSpinner||item instanceof JComboBox<?>) {
                item.getAccessibleContext().setAccessibleName(label);
                item.setMaximumSize(new Dimension(Integer.MAX_VALUE,32));
            }
            panel.add(item);panel.add(Box.createVerticalStrut(6));
        }
        pane.addTab(name,panel);
    }
    void draftsChanged(){recovery.changed();}
    @Override public void dispose(){if(recovery!=null)recovery.dispose();super.dispose();}
    void register(Link link) {
        links.put(link.name,link); active.addItem(link); active.setSelectedItem(link);
        watchTunnel(link);
    }
    void watchTunnel(Link link){
        if(link.db instanceof Cluster db&&db.forward()!=null)
            db.forward().process().onExit().thenRun(()->SwingUtilities.invokeLater(()->{
                if(links.get(link.name)==link&&link.db==db&&isDisplayable()){
                    status.setText("SSH session closed. Select its connection and press Ctrl+Shift+R.");
                    diagnostics.record(new java.net.ConnectException());
                }
            }));
    }
    void replaceSession(Link link,Database next,List<Table> tables){
        var old=link.db;
        link.db=next;link.tables=tables;
        for(var c:tabs.getComponents()) if(c instanceof Query q&&q.link==link) {
            q.writes.setSelected(false);q.clear();q.refresh();
        }
        watchTunnel(link);
        old.close();
        if(current()==link)schema();
        status.setText("Reconnected to "+link.name+". Tabs preserved. No queries replayed.");
    }
    void reconnect(){
        var link=current();
        if(link==null||!(link.db instanceof Cluster db)){
            status.setText("Choose a live connection in Explorer to reconnect.");return;
        }
        if(connecting||refreshing.contains(link)||Arrays.stream(tabs.getComponents()).anyMatch(c->c instanceof Query q&&q.link==link&&q.busy)){
            status.setText("Wait for active operations to finish before reconnecting.");return;
        }
        var profile=db.profile();
        var password=named(new JPasswordField(24),"Database password");
        var identity=named(new JPasswordField(24),"Client certificate password");
        var useVault=new JCheckBox("Use saved password");
        var fields=new ArrayList<Object>();
        fields.add(link.badge());
        fields.add("Keep tabs and clear old results. No statements will be replayed.");
        if(!profile.user().isBlank()){
            fields.add(profile.tls()?"Database password":"Database password · TLS disabled");
            fields.add(password);
            try{
                if(!profile.route().advanced()&&library.accounts().contains(profile)){
                    useVault.addActionListener(e->{password.setText("");password.setEnabled(!useVault.isSelected());});
                    fields.add(useVault);
                }
            } catch(Exception e){error(e);return;}
        }
        if(!profile.route().client().isBlank()){fields.add("PKCS#12 password");fields.add(identity);}
        if(!ask(this,"Reconnect",fields.toArray(),"Reconnect") || !confirmTransport(profile)){
            password.setText("");identity.setText("");return;
        }
        var transport=profile.route().transport(identity.getPassword());
        char[] chars=password.getPassword();
        boolean saved=useVault.isSelected();
        password.setText("");identity.setText("");
        var waiting=new JDialog(this,"Reconnect",true);
        waiting.setDefaultCloseOperation(WindowConstants.DO_NOTHING_ON_CLOSE);
        waiting.add(bar(new JLabel("Connecting and loading schema…")));
        waiting.pack();waiting.setLocationRelativeTo(this);
        connecting=true;
        work(waiting,()->{
            Cluster next=null;
            try {
                next=Cluster.open(profile,saved?Vault.read(profile):new String(chars),transport,tuning);
                return new Connected(next,next.tables(),false);
            } catch(Exception ex){
                if(next!=null)next.close();
                throw ex;
            } finally {Arrays.fill(chars,'\0');Arrays.fill(transport.pass(),'\0');}
        },result->replaceSession(link,result.db(),result.tables()),()->{connecting=false;waiting.dispose();});
        waiting.setVisible(true);
    }
    Link current() { return (Link)active.getSelectedItem(); }
    Query selected() { return (Query)tabs.getSelectedComponent(); }
    Query open(Link link,String ks,String sql,Table table) {
        var q=new Query(this,link,ks,sql,table);
        String label=table==null?"Query "+(++counter):table.name();
        tabs.addTab(label,q);
        // A screen reader can still request the page name after Swing has removed its index.
        int index=tabs.indexOfComponent(q);
        var page=tabs.getAccessibleContext().getAccessibleChild(index).getAccessibleContext();
        page.setAccessibleName(label);
        q.caption.addPropertyChangeListener("text",e->page.setAccessibleName(q.caption.getText()));
        var tab=new JPanel(new FlowLayout(FlowLayout.LEFT,3,0)); tab.setOpaque(false);
        var dot=title("",14); dot.setIcon(table==null?Glyph.FILE:Glyph.TABLE); dot.setForeground(link.color());
        tab.add(dot); q.caption.setText(label); tab.add(q.caption);
        tabs.setToolTipTextAt(index,link+"   "+(table==null?label:table.qualified()));
        var x=tool(Glyph.CLOSE,"","Close tab",()->close(q));
        x.setBorderPainted(false); x.setContentAreaFilled(false); x.setMargin(new Insets(0,5,0,5)); tab.add(x);
        tabs.setTabComponentAt(index,tab);
        tabs.setSelectedComponent(q); q.editor.requestFocusInWindow();
        draftsChanged();
        return q;
    }
    void load() {
        var chooser=new JFileChooser();
        if(chooser.showOpenDialog(this)==JFileChooser.APPROVE_OPTION) try {
            var path=chooser.getSelectedFile().toPath();
            open(current(),"",Files.readString(path),null).caption.setText(path.getFileName().toString());
        } catch(Exception ex) { Ui.error(this,ex); }
    }
    boolean close(Query q) {
        if(q==null) return true;
        if(q.busy) { JOptionPane.showMessageDialog(this,"Wait for the operation to finish."); return false; }
        if(q.dirty && !ask(this,"Close tab","Discard unsaved work?","Discard")) return false;
        tabs.remove(q); draftsChanged(); return true;
    }
    void disconnect() {
        var link=current();
        if(link.db instanceof Demo || refreshing.contains(link)) return;
        var affected=new ArrayList<Query>();
        for(int i=0;i<tabs.getTabCount();i++) {
            Query q=(Query)tabs.getComponentAt(i);
            if(q.link==link) affected.add(q);
        }
        if(affected.stream().anyMatch(q->q.busy)) {
            JOptionPane.showMessageDialog(this,"Wait for active operations to finish."); return;
        }
        if(affected.stream().anyMatch(q->q.dirty) &&
            !ask(this,"Disconnect","Discard unsaved changes for "+link+"?","Discard and disconnect")) return;
        try {recovery.discard(link.name);}catch(Exception e){error(e);return;}
        affected.forEach(tabs::remove);
        link.db.close(); links.remove(link.name); active.removeItem(link);
        expanded.remove(link);
    }
    void shutdown() {
        if(connecting || !refreshing.isEmpty()) {
            JOptionPane.showMessageDialog(this,"Wait for connection operations to finish."); return;
        }
        boolean dirty=false;
        for(int i=0;i<tabs.getTabCount();i++) {
            var tab=(Query)tabs.getComponentAt(i);
            if(tab.busy) { JOptionPane.showMessageDialog(this,"Wait for active operations to finish."); return; }
            dirty|=tab.dirty;
        }
        if(library.restoreEnabled()) {
            for(int i=0;i<tabs.getTabCount();i++) {
                Query q=(Query)tabs.getComponentAt(i);
                if(q.dirty && Cql.sensitive(q.editor.getText()) &&
                    !ask(this,"Private query","A query containing PASSWORD cannot be restored. Discard its unsaved changes?","Discard")) return;
            }
        } else if(dirty && !ask(this,"Exit CassView","Discard unsaved work in all tabs?","Discard")) return;
        try {recovery.finish();} catch(Exception e){error(e);return;}
        links.values().forEach(l->l.db.close());
        try { library.close(); } catch(Exception e) { Ui.error(this,e); }
        dispose();
    }
    void browse(TreePath path) {
        if(path!=null && path.getPathCount()==2)
            new Admin(this,current(),path.getLastPathComponent().toString()).show(null);
        if(path!=null && ((DefaultMutableTreeNode)path.getLastPathComponent()).getUserObject() instanceof Table t)
            open(current(),t.space(),t.select(),t).run(false);
    }
    // Defer allocating column nodes until Swing actually expands a table.
    static final class TableNode extends DefaultMutableTreeNode {
        TableNode(Table table){super(table);}
        private void populate(){
            if(children==null){
                children=new Vector<>();
                for(var field:((Table)getUserObject()).columns())add(new DefaultMutableTreeNode(field));
            }
        }
        @Override public boolean isLeaf(){return ((Table)getUserObject()).columns().isEmpty();}
        @Override public int getChildCount(){populate();return super.getChildCount();}
        @Override public TreeNode getChildAt(int i){populate();return super.getChildAt(i);}
    }
    boolean filtered;
    void schema() {
        var link=current(); if(link==null) return;
        if(displayed!=null && !filtered) {
            var saved=new HashSet<List<String>>();
            for(int i=0;i<tree.getRowCount();i++) if(tree.isExpanded(i)) {
                var path=tree.getPathForRow(i);
                saved.add(Arrays.stream(path.getPath()).skip(1).map(Object::toString).toList());
            }
            expanded.put(displayed,saved);
        }
        displayed=link;
        String term=filter.getText().strip().toLowerCase(Locale.ROOT);
        filtered=!term.isEmpty();
        disconnect.setEnabled(!(link.db instanceof Demo) && !refreshing.contains(link));
        reload.setEnabled(!refreshing.contains(link));
        var root=new DefaultMutableTreeNode();
        var spaces=new TreeMap<String,DefaultMutableTreeNode>();
        link.db.spaces().stream().filter(k->k.toLowerCase(Locale.ROOT).contains(term))
            .forEach(k->spaces.put(k,new DefaultMutableTreeNode(k)));
        for(Table t:link.tables) {
            if(!(t.space()+"."+t.name()).toLowerCase(Locale.ROOT).contains(term)) continue;
            var node=new TableNode(t);
            spaces.computeIfAbsent(t.space(),DefaultMutableTreeNode::new).add(node);
        }
        spaces.values().forEach(root::add); tree.setModel(new DefaultTreeModel(root));
        var saved=expanded.getOrDefault(link,Set.of());
        spaces.forEach((name,node)->{
            if(filtered || saved.contains(List.of(name))) tree.expandPath(new TreePath(node.getPath()));
            if(!filtered) for(int i=0;i<node.getChildCount();i++) {
                var child=(DefaultMutableTreeNode)node.getChildAt(i);
                if(saved.contains(List.of(name,child.toString()))) tree.expandPath(new TreePath(child.getPath()));
            }
        });
        if(link.db instanceof Demo && !filtered && !expanded.containsKey(link)) { tree.expandRow(0); tree.expandRow(1); }
        status.setText(link.db.identity()+"   ·   "+link.tables.size()+(link.tables.size()==1?" table":" tables")+"   ·   Double-click a table to browse");
        if(filtered && spaces.isEmpty()) status.setText("No matches. Clear the explorer filter to see all tables.");
    }
    void refresh() {
        var link=current();
        if(!refreshing.add(link)) return;
        reload.setEnabled(false);disconnect.setEnabled(false);status.setText("Refreshing schema…");
        work(this,link.db::tables,list->{
            link.tables=list;
            for(var c:tabs.getComponents()) if(c instanceof Query q && q.link==link) q.refresh();
        },()->{refreshing.remove(link);if(current()==link) schema();});
    }
    boolean confirmTransport(Profile profile) {
        return profile.tls() || profile.user().isBlank() ||
            confirm("TLS is off. Send credentials without encryption?");
    }
    boolean confirm(String s) { return ask(this,"Connections",s,"Continue"); }
    void error(Exception e) { Ui.error(this,e); }
    private void connect() {
        if(connecting) return;
        var env=named(new JComboBox<>(new String[]{"Production","Staging","Testing","Development"}),"Environment");
        var saved = named(new JComboBox<Object>(),"Saved connection profile");
        saved.addItem("New connection");
        profiles.values().forEach(saved::addItem);
        var name = named(new JTextField("Local"),"Connection name");
        var hosts = named(new JTextField("127.0.0.1",24),"Hosts, separated by commas");
        var port = named(new JTextField("9042"),"Cassandra port");
        var dc = named(new JTextField("datacenter1"),"Data center");
        var user = named(new JTextField(),"Database username");
        var password = named(new JPasswordField(),"Database password");
        var tls = new JCheckBox("TLS with hostname verification");
        var save = new JCheckBox("Save profile settings", true);
        var accounts=named(new JComboBox<Object>(),"Saved account");
        accounts.addItem("Select saved account");
        try { library.accounts().forEach(p->accounts.addItem(new Vault.Account(p))); }
        catch(Exception ex) { error(ex); }
        var mode=named(new JComboBox<>(new String[]{"Enter once","Save after connecting","Use saved password"}),"Password storage");
        mode.addActionListener(e->{
            password.setEnabled(mode.getSelectedIndex()!=2);
            if(!password.isEnabled()) password.setText("");
        });
        var advanced=new Transport.Form();
        var options=new JButton("Advanced…");
        options.addActionListener(e->advanced.edit(this,tls,save,mode,options));
        java.util.function.Consumer<Profile> fill=p->{
            advanced.fill(p.route());advanced.controls(tls,mode,options);
            env.setSelectedItem(p.environment()); name.setText(p.name()); hosts.setText(p.hosts()); port.setText(""+p.port());
            dc.setText(p.dc()); user.setText(p.user()); tls.setSelected(p.tls()); password.setText("");
        };
        saved.addActionListener(e -> {
            accounts.setSelectedIndex(0);
            save.setSelected(true);
            fill.accept(saved.getSelectedItem() instanceof Profile v ? v :
                new Profile("Local","127.0.0.1",9042,"datacenter1","",false));
        });
        accounts.addActionListener(e->{
            if(accounts.getSelectedItem() instanceof Vault.Account a) {
                fill.accept(a.profile()); mode.setSelectedIndex(2); save.setSelected(false);
            } else mode.setSelectedIndex(0);
        });
        var forget=button("Forget",()->{
            if(!(accounts.getSelectedItem() instanceof Vault.Account a)) return;
            if(!confirm("Remove saved password for "+a+"?")) return;
            try {
                Vault.forget(a.profile()); library.forget(a.profile());
                accounts.setSelectedIndex(0); accounts.removeItem(a);
            } catch(Exception ex) {error(ex);}
        });
        var accountRow=new JPanel(new BorderLayout(6,0));
        accounts.setPreferredSize(new Dimension(355,30));
        accountRow.add(accounts); accountRow.add(forget,BorderLayout.EAST);
        Object[] form = {"Profile",saved,"Saved account",accountRow,bar(new JLabel("Name"),name,env),
            "Hosts (comma separated)",hosts,bar(new JLabel("Port"),port,new JLabel("Data center"),dc),
            "Username (optional)",user,"Password",mode,password,bar(tls,options),save};
        while (JOptionPane.showOptionDialog(this,form,"Connections",JOptionPane.DEFAULT_OPTION,
                JOptionPane.PLAIN_MESSAGE,null,new String[]{"Connect","Cancel"},"Connect") == 0) {
            try {
                Profile p = new Profile(name.getText().strip(), hosts.getText().strip(),
                    Integer.parseInt(port.getText().strip()), dc.getText().strip(), user.getText().strip(), tls.isSelected(),env.getSelectedItem().toString(),advanced.route());
                if(links.containsKey(p.name())) throw new IllegalArgumentException("Connection already open. Choose another name.");
                if (save.isSelected() && profiles.containsKey(p.name()) && !profiles.get(p.name()).equals(p)
                    && !confirm("Replace saved profile " + p.name() + "?")) continue;
                boolean reuse=mode.getSelectedIndex()==2, remember=mode.getSelectedIndex()==1;
                if(reuse && (!(accounts.getSelectedItem() instanceof Vault.Account a) || !p.equals(a.profile())))
                    throw new IllegalArgumentException("Select the matching saved account or enter a password manually.");
                char[] entered=password.getPassword();
                String secret=new String(entered);
                Arrays.fill(entered,'\0');
                if(remember && (secret.isEmpty() || p.user().isBlank()))
                    throw new IllegalArgumentException("Enter a username and password to save.");
                if(remember && library.accounts().contains(p) && !confirm("Replace the stored password for "+p.user()+"?")) continue;
                if (!secret.isEmpty() && p.user().isEmpty()) throw new IllegalArgumentException("Enter a username.");
                if (!confirmTransport(p)) continue;
                boolean persist = save.isSelected();
                p.route().transport(new char[0]).validate(p);
                if(p.route().advanced()&&(reuse||remember))
                    throw new IllegalArgumentException("Advanced connections require Enter once.");
                if(!p.route().client().isBlank()&&advanced.password.getDocument().getLength()==0
                        &&!ask(this,"Client certificate",new Object[]{"PKCS#12 password",advanced.password},"Connect")) continue;
                Transport transport=advanced.read();
                advanced.reset();
                password.setText("");
                connecting=true;
                status.setText("Connecting to "+p.name()+"…");
                work(this,() -> {
                    var connection = Cluster.open(p, reuse?Vault.read(p):secret,transport,tuning);
                    try {
                        var tables=connection.tables();
                        if(remember) {
                            try { Vault.save(p,secret); }
                            catch(IllegalStateException failure) {
                                SwingUtilities.invokeLater(()->error(failure));
                                return new Connected(connection,tables,false);
                            }
                        }
                        return new Connected(connection,tables,remember);
                    }
                    catch (Exception ex) { connection.close(); throw ex; }
                }, result -> {
                    if(result.saved()) try { library.remember(p); } catch(Exception e) {error(e);}
                    register(new Link(p.name(),p.environment(),result.db(),result.tables(),p.user()));
                    open(current(),"","",null);
                    try {library.restore(this,current());} catch(Exception e) {error(e);}
                    if (persist) {
                        profiles.put(p.name(),p);
                        try { Profile.save(file,profiles.values()); } catch (Exception ex) { error(ex); }
                    }
                },()->{connecting=false; schema();});
                return;
            } catch (Exception ex) { error(ex); }
        }
    }


    private record Connected(Cluster db,List<Table> tables,boolean saved) {}
}
