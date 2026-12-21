package app.cassview;

import java.util.*;
import javax.swing.*;
import java.awt.Dimension;
import app.cassview.CqlTokens.Token;

final class Analyzer {
    record Finding(int statement,String level,String message) {}

    static int find(List<Token> tokens,String word,int start) {
        for(int i=start;i<tokens.size();i++)if(tokens.get(i).is(word))return i;
        return -1;
    }

    static List<Finding> inspect(String sql,String keyspace,List<Table> schema) {
        var findings=new ArrayList<Finding>();
        var parts=Statements.split(sql);
        if(parts.isEmpty())throw new IllegalArgumentException("Select or enter a CQL statement.");
        for(int i=0;i<parts.size();i++) {
            var tokens=CqlTokens.read(parts.get(i));
            if(!tokens.isEmpty())inspectSelect(i+1,tokens,keyspace,schema,findings);
        }
        return findings;
    }

    static void inspectSelect(int n,List<Token> t,String space,List<Table> schema,List<Finding> out) {
        if(!t.getFirst().is("SELECT")){
            out.add(new Finding(n,"Skipped","Only SELECT statements are analyzed."));
            return;
        }
        int start=out.size();
        int from=find(t,"FROM",1),where=find(t,"WHERE",1);
        boolean limit=false;
        for(int i=1;i<t.size();i++){
            if(t.get(i).is("LIMIT")&&!t.get(i-1).is("PARTITION"))limit=true;
            if(t.get(i-1).is("ALLOW")&&t.get(i).is("FILTERING"))
                out.add(new Finding(n,"Warning","ALLOW FILTERING may scan many partitions. Prefer a query aligned with the primary key."));
            if(t.get(i-1).is("COUNT")&&t.get(i).is("("))
                out.add(new Finding(n,"Cost","COUNT can scan all matching rows even with a result limit."));
        }
        if(!limit)out.add(new Finding(n,"Cost","No global LIMIT. Add one to bound the number of returned rows."));
        if(where<0)out.add(new Finding(n,"Cost","No WHERE clause. A LIMIT alone does not restrict partitions."));
        if(from<0||from+1>=t.size()||!t.get(from+1).identifier()){
            out.add(new Finding(n,"Unknown","Cannot resolve the table after FROM."));return;
        }
        String name=t.get(from+1).name();
        if(from+3<t.size()&&t.get(from+2).is(".")){
            space=name;name=t.get(from+3).name();
        }
        Table table=null;
        for(var candidate:schema)if(candidate.space().equals(space)&&candidate.name().equals(name)){table=candidate;break;}
        if(table==null){
            out.add(new Finding(n,"Unknown","Table metadata unavailable. Select the keyspace or refresh the schema."));return;
        }
        var bound=new HashSet<String>();
        if(where>=0)for(int i=where+1;i<t.size();i++){
            var token=t.get(i);
            if(token.is("LIMIT")||token.is("ORDER")||token.is("ALLOW")||token.is("GROUP")||token.is("PER"))break;
            if(i+1<t.size()&&token.is("TOKEN")&&t.get(i+1).is("("))
                out.add(new Finding(n,"Cost","Token range detected. Verify the partition range before running."));
            if(i+1<t.size()&&token.identifier()&&(t.get(i+1).is("=")||t.get(i+1).is("IN"))
                    &&(i==where+1||t.get(i-1).is("AND")||t.get(i-1).is("("))){
                bound.add(token.name());
                if(t.get(i+1).is("IN"))out.add(new Finding(n,"Cost","IN can expand the number of reads. Keep the value list small."));
            }
        }
        var missing=table.keys().stream().filter(f->f.role().equals("Partition key")&&!bound.contains(f.name()))
                .map(f->Table.quote(f.name())).toList();
        if(!missing.isEmpty())out.add(new Finding(n,"Warning","No direct equality or IN found for partition key "+String.join(", ",missing)+"."));
        if(start==out.size())out.add(new Finding(n,"Info","No issues detected by the local rules."));
    }

    static void show(Query q) {
        String sql=q.editor.getSelectedText();
        if(sql==null)sql=q.editor.getText();
        try {
            var findings=inspect(sql,q.ks(),q.link.tables);
            var report=new StringBuilder();
            int last=0;
            for(var item:findings){
                if(last!=item.statement()){
                    last=item.statement();
                    report.append(last==1?"":"\n").append("Statement ").append(last).append("\n");
                }
                report.append(item.level()).append("  ·  ").append(item.message()).append("\n");
            }
            var output=Ui.text(report.toString());
            output.setPreferredSize(new Dimension(650,Math.clamp(findings.size()*34+50,125,350)));
            JOptionPane.showMessageDialog(q,new Object[]{q.link.badge(),output,
                    "Local review only. No CQL was executed. Indexes and execution plans are not evaluated."},
                    "Analyze CQL",JOptionPane.PLAIN_MESSAGE);
        } catch(IllegalArgumentException ex){Ui.error(q,ex);}
    }
}
