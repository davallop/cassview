package app.cassview;

import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.util.concurrent.*;
import java.util.function.Consumer;

class Ui {
    static <T extends JComponent> T named(T component,String name) {
        component.getAccessibleContext().setAccessibleName(name);
        return component;
    }
    static JButton tool(Glyph glyph,String label,String hint,Runnable action) {
        var b=button(label,action);
        b.setIcon(glyph);
        b.setToolTipText(hint);
        b.getAccessibleContext().setAccessibleName(label.isEmpty()?hint:label);
        b.putClientProperty("JButton.buttonType","toolBarButton");
        return b;
    }
    static void watch(JTextField field,Runnable changed) {
        field.getDocument().addDocumentListener(new javax.swing.event.DocumentListener(){
            public void changedUpdate(javax.swing.event.DocumentEvent e){changed.run();}
            public void insertUpdate(javax.swing.event.DocumentEvent e){changed.run();}
            public void removeUpdate(javax.swing.event.DocumentEvent e){changed.run();}
        });
    }
    static JButton button(String name, Runnable fn) {
        JButton b = new JButton(name);
        b.addActionListener(e -> fn.run());
        return b;
    }
    static JPanel bar(Component... items) {
        JPanel p = new JPanel();
        p.setLayout(new BoxLayout(p, BoxLayout.X_AXIS));
        p.setBorder(BorderFactory.createEmptyBorder(7,9,7,9));
        for (var item : items) {
            if (item instanceof JComboBox<?>) item.setMaximumSize(new Dimension(200,32));
            p.add(item); p.add(Box.createHorizontalStrut(5));
        }
        return p;
    }
    static JLabel title(String text, int size) {
        var label = new JLabel(text);
        label.setFont(label.getFont().deriveFont(Font.BOLD,(float)size));
        return label;
    }
    static <T> void work(Component owner, Callable<T> task, Consumer<T> success, Runnable finish) {
        new SwingWorker<T,Void>() {
            protected T doInBackground() throws Exception { return task.call(); }
            protected void done() {
                try { success.accept(get()); }
                catch (Exception ex) { error(owner,ex); }
                finally { finish.run(); }
            }
        }.execute();
    }
    static JScrollPane text(String s) {
        var area = new JTextArea(s,Math.min(14,3+s.length()/55),54);
        area.setEditable(false); area.setLineWrap(true); area.setWrapStyleWord(true);
        area.setCaretPosition(0);
        return new JScrollPane(area);
    }
    static void error(Component owner, Throwable e) {
        var window=owner instanceof Window w?w:owner==null?null:SwingUtilities.getWindowAncestor(owner);
        while(window!=null&&!(window instanceof CassView))window=window.getOwner();
        if(window instanceof CassView app)app.diagnostics.record(e);
        JOptionPane.showMessageDialog(owner,text(Privacy.message(e)),"CassView · Operation failed",JOptionPane.ERROR_MESSAGE);
    }
    static boolean ask(Component owner,String title,Object contents,String action) {
        return JOptionPane.showOptionDialog(owner,contents,title,JOptionPane.DEFAULT_OPTION,
            JOptionPane.PLAIN_MESSAGE,null,new String[]{"Cancel",action},"Cancel")==1;
    }
    static DefaultTableModel model(Object[][] data, String... columns) {
        return new DefaultTableModel(data,columns) {
            public boolean isCellEditable(int r,int c) { return false; }
        };
    }
}

class Link {
    final String name, env, user;
    Database db;
    java.util.List<Table> tables;
    Link(String name,String env,Database db,java.util.List<Table> tables) {
        this(name,env,db,tables,"");
    }
    Link(String name,String env,Database db,java.util.List<Table> tables,String user) {
        this.name=name; this.env=env; this.db=db; this.tables=tables; this.user=user;
    }
    Color color() {
        return switch(env) {
            case "Development" -> new Color(0x07766a);
            case "Staging" -> new Color(0xa85910);
            case "Testing" -> new Color(0x6554bf);
            default -> new Color(0xbb354a);
        };
    }
    JLabel badge() {
        JLabel b=Ui.title("  "+env+"  ·  "+name+(user.isEmpty()?"":"  ·  "+user)+"  ",13);
        b.setToolTipText(toString());
        b.setMinimumSize(new Dimension(115,28));
        b.setMaximumSize(new Dimension(290,30));
        b.setOpaque(true); b.setForeground(Color.WHITE); b.setBackground(color());
        b.setBorder(BorderFactory.createEmptyBorder(5,3,5,3));
        return b;
    }
    boolean approve(Component parent,String preview) {
        return approve(parent,preview,destructive(preview));
    }
    static boolean destructive(String sql) {
        return Cql.structure(sql).matches("(?s).*\\b(DELETE|DROP|TRUNCATE)\\b.*");
    }
    boolean approve(Component parent,String preview,boolean destructive) {
        var input=Ui.named(new JTextField(),"Type the connection name to confirm");
        var panel=new JPanel(new BorderLayout(5,8));
        panel.add(badge(),BorderLayout.NORTH);
        panel.add(Ui.text(preview));
        boolean prod=!java.util.Set.of("Development","Testing","Staging").contains(env);
        var danger=Ui.named(new JTextField(10),"Type DELETE to confirm the permanent change");
        var checks=new JPanel(new GridLayout(0,1));
        if(destructive) checks.add(Ui.bar(new JLabel("Permanent change. Type DELETE to confirm"),danger));
        if(prod) checks.add(Ui.bar(new JLabel("Type the connection name to confirm"),input));
        panel.add(checks,BorderLayout.SOUTH);
        if(!Ui.ask(parent,"Review changes",panel,"Apply")) return false;
        if(destructive && !"DELETE".equals(danger.getText())) {
            JOptionPane.showMessageDialog(parent,"Confirmation mismatch. No changes applied.");
            return false;
        }
        if(prod && !name.equals(input.getText())) {
            JOptionPane.showMessageDialog(parent,"Name mismatch. No changes applied.");
            return false;
        }
        return true;
    }
    public String toString() { return name+"  ·  "+env+(user.isEmpty()?"":"  ·  "+user); }
}
