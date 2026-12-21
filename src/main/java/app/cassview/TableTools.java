package app.cassview;

import com.datastax.oss.driver.api.core.type.DataTypes;
import java.awt.*;
import java.util.*;
import java.util.List;
import javax.swing.*;
import static app.cassview.Ui.*;

final class TableTools {
    static String template(Database db,Table table,String action) {
        String target=table.qualified();
        if(action.equals("CREATE TABLE")) return Catalog.tableDefinition(db,table);
        var names=new StringJoiner(", ");
        var values=new StringJoiner(", ");
        var predicates=new StringJoiner(" AND ");
        var assignments=new StringJoiner(",\n    ");
        int index=0;
        for(var f:table.columns()) {
            String name=Table.quote(f.name());
            String marker=":p"+(++index)+(f.name().matches("[A-Za-z0-9_]+")?"_"+f.name().toLowerCase(Locale.ROOT):"");
            names.add(name);values.add(marker);
            if(f.key()) predicates.add(name+" = "+marker);
            else assignments.add(name+(f.type().equals(DataTypes.COUNTER)?" = "+name+" + ":" = ")+marker);
        }
        String where="\nWHERE "+predicates;
        return switch(action) {
            case "SELECT" -> "SELECT * FROM "+target+where+"\nLIMIT 100;";
            case "DELETE" -> "DELETE FROM "+target+where+";";
            case "UPDATE" -> {
                if(assignments.length()==0) throw new IllegalArgumentException("The table has only key columns.");
                yield "UPDATE "+target+"\nSET "+assignments+where+";";
            }
            case "INSERT" -> {
                if(table.columns().stream().anyMatch(f->f.type().equals(DataTypes.COUNTER)))
                    throw new IllegalArgumentException("Use UPDATE for counters.");
                yield "INSERT INTO "+target+" ("+names+")\nVALUES ("+values+");";
            }
            default -> throw new IllegalArgumentException("Unknown template.");
        };
    }

    static JMenu templates(CassView app,Link link,Table table) {
        var menu=new JMenu("Generate CQL");
        for(String action:List.of("SELECT","INSERT","UPDATE","DELETE","CREATE TABLE")) {
            menu.add(action).addActionListener(e->{
                try {app.open(link,table.space(),template(link.db,table,action),null);}
                catch(Exception ex){error(app,ex);}
            });
        }
        return menu;
    }

    record Condition(Field field,String op,String value) {}
    record Filter(String sql,Object[] args) {}

    static Filter filter(Database db,Table table,List<Condition> conditions,int limit) {
        if(limit<1||limit>10000) throw new IllegalArgumentException("Use a limit between 1 and 10,000.");
        var clauses=new StringJoiner(" AND ");
        var args=new ArrayList<Object>();
        var codecs=db instanceof Cluster c?c.session().getContext().getCodecRegistry():
            com.datastax.oss.driver.api.core.type.codec.registry.CodecRegistry.DEFAULT;
        boolean ended=false;
        int pos=0;
        for(var f:table.keys()) {
            var current=conditions.stream().filter(c->c.field().equals(f)).toList();
            boolean partition=f.role().equals("Partition key");
            if(partition && (current.size()!=1 || !current.getFirst().op().equals("=")))
                throw new IllegalArgumentException("Enter all partition key values.");
            if(current.isEmpty()){ended=true;continue;}
            if(ended) throw new IllegalArgumentException("Use clustering keys in order, with a range only on the last filtered key.");
            boolean lower=false,upper=false;
            for(var c:current) {
                switch(c.op()) {
                    case "=" -> {if(current.size()!=1) throw new IllegalArgumentException("Use equality or a range.");}
                    case ">=",">" -> {if(lower) throw new IllegalArgumentException("Duplicate lower bound.");lower=true;}
                    case "<=","<" -> {if(upper) throw new IllegalArgumentException("Duplicate upper bound.");upper=true;}
                    default -> throw new IllegalArgumentException("Invalid operator.");
                }
                if(c.value().isEmpty()) throw new IllegalArgumentException("Enter a value for "+f.name()+".");
                clauses.add(Table.quote(f.name())+" "+c.op()+" :k"+(++pos));
                try {args.add(Rows.parse(f,c.value(),codecs));}
                catch(Exception e) {throw new IllegalArgumentException("Invalid "+f.type().asCql(false,true)+" for "+f.name());}
            }
            ended=lower||upper;
        }
        if(args.isEmpty()||args.size()!=conditions.size()) throw new IllegalArgumentException("Filter by primary key only.");
        return new Filter("SELECT * FROM "+table.qualified()+"\nWHERE "+clauses+"\nLIMIT "+limit+";",args.toArray());
    }

    static void search(CassView app,Link link,Table table) {
        var form=new JPanel(new GridLayout(0,3,7,7));
        var entries=new ArrayList<java.util.function.Supplier<Condition>>();
        for(var f:table.keys()) {
            boolean partition=f.role().equals("Partition key");
            for(int i=0;i<(partition?1:2);i++) {
                var value=new JTextField(16);
                var op=new JComboBox<>(partition?new String[]{"="}:i==0?new String[]{"Skip","=",">=",">"}:new String[]{"Skip","<=","<"});
                op.setEnabled(!partition);
                value.setEnabled(partition);
                op.addActionListener(e->value.setEnabled(op.getSelectedIndex()!=0));
                form.add(new JLabel(f.name()+"   "+f.type().asCql(false,true)+(partition?" *":"")));
                form.add(op); form.add(value);
                entries.add(()->new Condition(f,(String)op.getSelectedItem(),value.getText()));
            }
        }
        var scroll=new JScrollPane(form);
        scroll.setPreferredSize(new Dimension(625,Math.min(320,form.getPreferredSize().height+15)));
        var limit=new JSpinner(new SpinnerNumberModel(100,1,10000,1));
        while(ask(app,"Filter "+table.qualified(),new Object[]{link.badge(),"* Required partition keys",scroll,"Row limit",limit},"Preview CQL")) {
            try {
                limit.commitEdit();
                var result=filter(link.db,table,entries.stream().map(java.util.function.Supplier::get)
                    .filter(c->!c.op().equals("Skip")).toList(),(Integer)limit.getValue());
                if(!ask(app,"Partition query",text(result.sql()+"\n\nParameters: "+Arrays.toString(result.args())),"Search")) continue;
                var tab=app.open(link,table.space(),result.sql(),table);
                tab.execute(result.sql(),result.args());
                return;
            } catch(Exception failure) {error(app,failure);}
        }
    }
}
