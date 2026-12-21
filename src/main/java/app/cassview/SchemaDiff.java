package app.cassview;

import java.util.*;
import static app.cassview.Catalog.*;

record SchemaDiff(String source,String target,List<Row> rows) {
    enum Status { Missing, Modified, Extra, Equal }
    record Row(Key key,Status status,Entry left,Entry right) {}

    static String qualify(String sql,String from,String to) {
        var tokens=CqlTokens.read(sql);
        int start=0;
        var result=new StringBuilder();
        for(int i=0;i+1<tokens.size();i++) {
            var t=tokens.get(i);
            if(t.identifier()&&t.name().equals(from)&&tokens.get(i+1).is(".")) {
                result.append(sql,start,t.start()).append(Table.quote(to));
                start=t.end();
            }
        }
        return result.append(sql,start,sql.length()).toString();
    }

    static String normalize(String cql,String space) {
        var text=qualify(cql,space,"__space");
        var tokens=CqlTokens.read(text);
        var out=new StringJoiner(" ");
        for(var t:tokens) if(!t.is(";"))out.add(t.identifier()?Table.quote(t.name()):t.raw());
        return out.toString();
    }

    static Map<Key,Entry> index(Catalog catalog) {
        var entries=new LinkedHashMap<Key,Entry>();
        for(var e:catalog.entries()){
            var key=e.key();
            if(key.kind()==Kind.AGGREGATE||key.kind()==Kind.FUNCTION)
                key=new Key(key.kind(),qualify(key.name(),catalog.space(),"__space"));
            entries.put(key,e);
        }
        return entries;
    }

    static SchemaDiff compare(Catalog a,Catalog b) {
        var left=index(a);var right=index(b);
        var keys=new LinkedHashSet<>(left.keySet());keys.addAll(right.keySet());
        var rows=new ArrayList<Row>();
        for(var key:keys){
            var x=left.get(key);var y=right.get(key);
            var status=x==null?Status.Extra:y==null?Status.Missing:
                    normalize(x.cql(),a.space()).equals(normalize(y.cql(),b.space()))?Status.Equal:Status.Modified;
            rows.add(new Row(x!=null?x.key():y.key(),status,x,y));
        }
        rows.sort(Comparator.comparing(Row::status).thenComparing(r->r.key().kind()).thenComparing(r->r.key().name()));
        return new SchemaDiff(a.space(),b.space(),List.copyOf(rows));
    }

    private static String label(Object value) {
        return value.toString().replaceAll("[\\p{Cntrl}\\p{Zl}\\p{Zp}]"," ");
    }

    static List<String> additions(Table wanted,Table existing) {
        if(wanted==null||existing==null||!wanted.keys().equals(existing.keys())||
                wanted.keys().isEmpty()||!wanted.columns().containsAll(existing.columns()))return List.of();
        var result=new ArrayList<String>();
        for(var field:wanted.columns()){
            if(existing.columns().contains(field))continue;
            String type=field.type().asCql(false,true);
            if(!field.role().isEmpty()||!List.of(Schema.types).contains(type))return List.of();
            result.add("ALTER TABLE "+existing.qualified()+" ADD "+Table.quote(field.name())+" "+type+";");
        }
        return result;
    }

    String migration() {
        var out=new StringBuilder("-- CassView · review before execution\n-- Source keyspace: ")
                .append(label(Table.quote(source))).append("\n-- Target keyspace: ")
                .append(label(Table.quote(target))).append("\n-- Additive proposals only. No changes were applied.\n\n");
        var pending=new LinkedHashMap<Key,Entry>();
        var blocked=new HashSet<Key>();
        for(var row:rows) {
            if(row.status()==Status.Equal)continue;
            if(row.status()==Status.Missing&&row.key().kind()!=Kind.FUNCTION&&row.key().kind()!=Kind.AGGREGATE
                    &&!target.startsWith("system_")&&!target.equals("system")) {
                pending.put(row.key(),row.left());
            } else {
                blocked.add(row.key());
                out.append("-- Manual review: ").append(row.status()).append(" · ").append(label(row.key())).append("\n");
                if(row.status()==Status.Modified&&!target.startsWith("system_")&&!target.equals("system")){
                    for(String addition:additions(row.left().table(),row.right().table()))
                        out.append(addition).append("\n");
                }
            }
        }
        while(!pending.isEmpty()) {
            int before=pending.size();
            var it=pending.values().iterator();
            while(it.hasNext()){
                var entry=it.next();
                if(entry.references().stream().anyMatch(k->pending.containsKey(k)||blocked.contains(k)))continue;
                String sql=qualify(entry.cql(),source,target).strip();
                var tokens=CqlTokens.read(sql);
                boolean qualified=false;
                for(int i=0;i+1<tokens.size();i++)if(tokens.get(i).identifier()&&tokens.get(i).name().equals(target)
                        &&tokens.get(i+1).is("."))qualified=true;
                if(!qualified||!tokens.getFirst().is("CREATE")||Statements.split(sql).size()!=1){
                    blocked.add(entry.key());
                    out.append("-- Manual review: ").append(label(entry.key())).append("\n");
                } else out.append("\n").append(sql).append(sql.endsWith(";")?"\n":";\n");
                it.remove();
            }
            if(before==pending.size()){
                for(var key:pending.keySet())out.append("-- Check dependencies: ").append(label(key)).append("\n");
                break;
            }
        }
        return out.toString();
    }
}
