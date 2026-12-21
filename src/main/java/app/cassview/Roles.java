package app.cassview;

import javax.swing.*;
import java.util.*;
import static app.cassview.Ui.*;

final class Roles {
    static final List<String> permissions=List.of("SELECT","MODIFY","ALTER","DROP","AUTHORIZE","CREATE","ALL PERMISSIONS");
    static final String[] actions={"List roles","List permissions","Create role","Enable login","Disable login",
            "Set password","Grant role","Revoke role","Grant permission","Revoke permission","Drop role"};

    static String role(String name) {
        if(name.isBlank()||name.chars().anyMatch(Character::isISOControl))
            throw new IllegalArgumentException("Enter a role name.");
        return "'"+name.replace("'","''")+"'";
    }

    static String sql(String action,String name,String other,String permission,String ks,String table,String password) {
        if(action.equals("List roles")) return "LIST ROLES;";
        String target=role(name);
        boolean grant=action.startsWith("Grant");
        String verb=grant?"GRANT ":"REVOKE ", preposition=grant?" TO ":" FROM ";
        return switch(action) {
            case "List permissions" -> "LIST ALL PERMISSIONS OF "+target;
            case "Create role" -> "CREATE ROLE "+target+" WITH LOGIN = false AND SUPERUSER = false";
            case "Enable login","Disable login" -> "ALTER ROLE "+target+" WITH LOGIN = "+action.startsWith("Enable");
            case "Set password" -> {
                if(password.isEmpty()) throw new IllegalArgumentException("Enter a password.");
                yield "ALTER ROLE "+target+" WITH PASSWORD = '"+password.replace("'","''")+"'";
            }
            case "Grant role","Revoke role" -> verb+role(other)+preposition+target;
            case "Grant permission","Revoke permission" -> {
                if(!permissions.contains(permission)||ks==null||ks.isEmpty())
                    throw new IllegalArgumentException("Select a permission and keyspace.");
                String on=table==null?"KEYSPACE "+Table.quote(ks):"TABLE "+Table.quote(ks)+"."+Table.quote(table);
                yield verb+permission+" ON "+on+preposition+target;
            }
            case "Drop role" -> "DROP ROLE "+target;
            default -> throw new IllegalArgumentException("Unknown role action.");
        }+";";
    }

    static void show(CassView app, Link link) {
        var action=new JComboBox<>(actions);
        var name=new JTextField(28);
        var other=new JTextField();
        var keyspace=new JComboBox<>(link.db.spaces().toArray(String[]::new));
        var table=new JComboBox<String>();
        keyspace.setSelectedIndex(-1);
        keyspace.setPrototypeDisplayValue("Choose keyspace");
        table.setPrototypeDisplayValue("Choose scope");
        Runnable reset=()->{
            table.removeAllItems();table.addItem("Entire keyspace");
            for(var t:link.tables) if(t.space().equals(keyspace.getSelectedItem()))table.addItem(t.name());
            table.setSelectedIndex(-1);
        };
        keyspace.addActionListener(e->reset.run());reset.run();
        var permission=new JComboBox<>(permissions.toArray(String[]::new));
        var password=new JPasswordField();
        var target=bar(new JLabel("Target role"),name);
        var membership=bar(new JLabel("Membership role"),other);
        var grant=bar(new JLabel("Permission"),permission);
        var scope=bar(new JLabel("Keyspace and scope"),keyspace,table);
        var secretRow=bar(new JLabel("New password"),password);
        var hint=new JLabel();
        var body=new JPanel();
        body.setLayout(new BoxLayout(body,BoxLayout.Y_AXIS));
        for(var row:List.of(target,membership,grant,scope,secretRow))body.add(row);
        action.setPreferredSize(new java.awt.Dimension(545,32));
        Runnable controls=()->{
            int i=action.getSelectedIndex();
            target.setVisible(i!=0);membership.setVisible(i==6||i==7);
            password.setText("");password.setEnabled(i==5);
            secretRow.setVisible(i==5);
            grant.setVisible(i==8||i==9);scope.setVisible(grant.isVisible());
            table.setSelectedIndex(-1);
            hint.setText(switch(i) {
                case 0 -> "Show roles visible to this connection.";
                case 2,3 -> "New roles cannot log in. Set a password before enabling login.";
                case 5 -> "The password will not appear in the preview or history.";
                case 6,7 -> "The target role gains or loses membership in the second role.";
                case 8,9 -> "Choose a keyspace and explicitly select a table or the entire keyspace.";
                case 10 -> "Dropping a role removes its permissions and memberships.";
                default -> "Check the connection and target before continuing.";
            });
            body.revalidate();body.repaint();
            var window=SwingUtilities.getWindowAncestor(body);
            if(window instanceof JDialog dialog && dialog.isShowing()) {
                var middle=dialog.getLocation();
                middle.translate(dialog.getWidth()/2,dialog.getHeight()/2);
                dialog.pack();
                dialog.setLocation(middle.x-dialog.getWidth()/2,middle.y-dialog.getHeight()/2);
            }
        };
        action.addActionListener(e->controls.run());controls.run();
        while(ask(app,"Users and roles · "+link,new Object[]{link.badge(),"Action",action,body,hint},"Review")) try {
            String op=(String)action.getSelectedItem();
            if(scope.isVisible()&&(keyspace.getSelectedIndex()<0||table.getSelectedIndex()<0))
                throw new IllegalArgumentException("Select a keyspace and permission scope.");
            boolean secret=password.isEnabled();
            char[] chars=password.getPassword();
            String sql;
            try {
                sql=sql(op,name.getText(),other.getText(),(String)permission.getSelectedItem(),(String)keyspace.getSelectedItem(),
                        table.getSelectedIndex()>0?(String)table.getSelectedItem():null,new String(chars));
            } finally {Arrays.fill(chars,'\0');password.setText("");}
            String preview=secret?"Change password for "+role(name.getText())+" (value hidden)":sql;
            if(link.db instanceof Demo) {JOptionPane.showMessageDialog(app,text(preview),"Demo preview",JOptionPane.PLAIN_MESSAGE);return;}
            if(!op.startsWith("List")&&!link.approve(app,preview,op.equals("Drop role"))) continue;
            var tab=app.open(link,"",secret?"-- Password change (value hidden)":sql,null);
            long start=System.nanoTime();
            tab.task(()->{
                try {return link.db.run(sql);}
                catch(Exception e) {
                    if(secret) throw new IllegalStateException("Password change failed. Check role permissions and server policy.");
                    throw e;
                }
            },result->{
                if(op.startsWith("List")) tab.receive(result,start);
                else tab.status.setText("Role change applied");
            });
            return;
        } catch(Exception e) {error(app,e);}
    }
}
