package app.cassview;

import com.datastax.oss.driver.api.core.DefaultConsistencyLevel;
import com.datastax.oss.driver.api.core.CqlIdentifier;
import com.datastax.oss.driver.api.core.cql.*;
import com.datastax.oss.driver.api.core.type.codec.registry.CodecRegistry;
import java.awt.*;
import java.util.*;
import java.util.List;
import java.util.concurrent.*;
import java.util.regex.*;
import javax.swing.*;
import static app.cassview.Ui.*;

final class Statements {
    // Replace comments and literals with spaces at the same offsets as the source.
    static String mask(String s) {
        char[] chars=s.toCharArray();
        for(int i=0;i<s.length();) {
            int start=i;
            char ch=s.charAt(i);
            if(s.startsWith("--",i)||s.startsWith("//",i)) {
                while(i<s.length() && s.charAt(i)!='\r' && s.charAt(i)!='\n') i++;
            } else if(s.startsWith("/*",i)||s.startsWith("$$",i)) {
                int end=s.indexOf(ch=='/'?"*/":"$$",i+2);
                if(end<0) throw new IllegalArgumentException("Unclosed block at character "+(i+1));
                i=end+2;
            } else if(ch=='\''||ch=='"') {
                i++;
                while(true) {
                    int end=s.indexOf(ch,i);
                    if(end<0) throw new IllegalArgumentException("Unclosed quote at character "+(start+1));
                    i=end+1;
                    if(i>=s.length()||s.charAt(i)!=ch) break;
                    i++;
                }
            } else {i++;continue;}
            Arrays.fill(chars,start,i,' ');
        }
        return new String(chars);
    }

    static List<String> split(String source) {
        var result=new ArrayList<String>();
        String masked=mask(source);
        int start=0;
        for(int i=0;i<=masked.length();i++) {
            if(i<masked.length() && masked.charAt(i)!=';') continue;
            String part=masked.substring(start,i).strip();
            if(part.matches("(?is)^BEGIN\\s+(?:(?:UNLOGGED|COUNTER)\\s+)?BATCH\\b.*")
                && !part.matches("(?is).*\\bAPPLY\\s+BATCH$")) {
                if(i==masked.length()) throw new IllegalArgumentException("Missing APPLY BATCH.");
                continue;
            }
            if(part.matches("(?is)^USE\\b.*")) throw new IllegalArgumentException("Use the keyspace selector instead of USE.");
            if(!part.isEmpty()) result.add(source.substring(start,Math.min(i+1,source.length())).strip());
            start=i+1;
        }
        return result;
    }

    static boolean parameters(String sql) {
        return Pattern.compile(":[a-zA-Z_]\\w*|\\?").matcher(mask(sql)).find();
    }

    record Prepared(List<Field> fields,PreparedStatement statement) {}

    static Prepared prepare(Database db,String sql,String ks) {
        if(db instanceof Demo) {
            if(!sql.matches("(?is)\\s*SELECT\\s+\\*\\s+FROM\\s+\"?store\"?\\.\"?orders\"?\\s+WHERE\\s+\"?order_id\"?\\s*=\\s*:\\w+\\s+LIMIT\\s+\\d+;?"))
                throw new IllegalArgumentException("Demo supports the partition filter on orders. Connect to Cassandra for other templates.");
            return new Prepared(List.of(Demo.ORDERS.keys().getFirst()),null);
        }
        var builder=SimpleStatement.builder(sql);
        if(!ks.isEmpty()) builder.setKeyspace(CqlIdentifier.fromInternal(ks));
        var statement=Cluster.await(((Cluster)db).session().prepareAsync(builder.build()));
        var fields=new ArrayList<Field>();
        for(var def:statement.getVariableDefinitions()) fields.add(new Field(def.getName().asInternal(),def.getType(),""));
        return new Prepared(fields,statement);
    }

    static Object[] bind(Database db,List<Field> fields,Map<String,String> input) {
        var registry=db instanceof Cluster c?c.session().getContext().getCodecRegistry():CodecRegistry.DEFAULT;
        Object[] values=new Object[fields.size()];
        for(int i=0;i<values.length;i++) {
            var f=fields.get(i);
            if(!input.containsKey(f.name())) throw new IllegalArgumentException("Missing parameter "+f.name());
            try { values[i]=Rows.parse(f,input.get(f.name()),registry); }
            catch(Exception e) {throw new IllegalArgumentException("Expected "+f.type().asCql(false,true)+" for "+f.name());}
        }
        return values;
    }

    static Page execute(Database db,Prepared prepared,Object[] args,String level) {
        if(db instanceof Demo demo) {
            Object[] row=demo.data.get((Integer)args[0]);
            return demo.sample(0,row==null?new Object[0][]:new Object[][]{row});
        }
        var bound=prepared.statement().bind(args).setPageSize(((Cluster)db).tuning().pageSize())
            .setConsistencyLevel(DefaultConsistencyLevel.valueOf(level));
        return ((Cluster)db).execute(bound);
    }

    static Object[] prompt(Query q,List<Field> fields) {
        var inputs=new LinkedHashMap<String,JTextField>();
        var panel=new JPanel(new GridLayout(0,2,8,7));
        for(Field f:fields) if(!inputs.containsKey(f.name())) {
            var value=new JTextField(22);
            panel.add(new JLabel(f.toString())); panel.add(value);inputs.put(f.name(),value);
        }
        var scroll=new JScrollPane(panel);
        scroll.setPreferredSize(new Dimension(560,Math.min(360,panel.getPreferredSize().height+12)));
        while(ask(q,"Query parameters",new Object[]{q.link.badge(),scroll,
            "Enter plain text or CQL literals for non-text values. Values are not saved."},"Run")) {
            Map<String,String> input=new HashMap<>();
            inputs.forEach((k,v)->input.put(k,v.getText()));
            try {return bind(q.link.db,fields,input);} catch(Exception e){error(q,e);}
        }
        return null;
    }

    record Report(Page last,List<String> lines) {}
    static Report script(Database db,List<String> statements,String ks,String level,boolean keepGoing,
                         java.util.function.BooleanSupplier cancelled) {
        var lines=new ArrayList<String>();
        Page last=null;
        for(int i=0;i<statements.size();i++) {
            if(cancelled.getAsBoolean()) throw new CancellationException();
            String sql=statements.get(i);
            long start=System.nanoTime();
            try {
                last=db.run(sql,ks,level).forStatement(sql);
                lines.add((i+1)+". OK · "+Query.elapsed(start)+" ms · "+last.rows().length+" rows on first page  "+last.warnings());
            } catch(CancellationException e) {throw e;}
            catch(Exception e) {
                if(cancelled.getAsBoolean()) throw new CancellationException();
                String message=Cql.sensitive(sql)?"Private statement failed":Privacy.report(e);
                lines.add((i+1)+". Failed · "+message);
                if(!keepGoing) break;
            }
        }
        if(lines.size()<statements.size()) lines.add((statements.size()-lines.size())+" statements not run.");
        return new Report(last,lines);
    }
}
