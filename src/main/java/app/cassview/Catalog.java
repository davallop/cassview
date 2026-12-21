package app.cassview;

import com.datastax.oss.driver.api.core.CqlIdentifier;
import com.datastax.oss.driver.api.core.metadata.schema.*;
import com.datastax.oss.driver.api.core.type.*;
import java.util.*;

record Catalog(String space, List<Entry> entries) {
    enum Kind { TYPE, TABLE, INDEX, VIEW, FUNCTION, AGGREGATE }
    record Key(Kind kind, String name) {
        public String toString() { return kind+"  "+(kind==Kind.FUNCTION||kind==Kind.AGGREGATE?name:Table.quote(name)); }
    }
    record Entry(Key key, String cql, List<Key> references, Table table) {
        Entry(Key key,String cql,List<Key> references) {this(key,cql,references,null);}
        Entry { references = List.copyOf(references); }
        public String toString() { return key.toString(); }
    }
    Catalog {
        entries = entries.stream().sorted(Comparator.comparing((Entry e)->e.key().kind())
                .thenComparing(e->e.key().name())).toList();
    }

    static KeyspaceMetadata metadata(Cluster cluster,String space) {
        return cluster.session().getMetadata().getKeyspace(CqlIdentifier.fromInternal(space))
                .orElseThrow(()->new IllegalArgumentException("Keyspace unavailable. Refresh the schema."));
    }

    static String tableDefinition(Database db,Table table) {
        if(db instanceof Cluster cluster)
            return metadata(cluster,table.space()).getTable(CqlIdentifier.fromInternal(table.name()))
                    .orElseThrow(()->new IllegalArgumentException("Table unavailable. Refresh the schema."))
                    .describe(true);
        if(db instanceof Demo && table.equals(Demo.ORDERS))
            return "CREATE TABLE "+table.qualified()+" (\n  order_id int PRIMARY KEY,\n  customer text,\n  region text,\n  status text\n);";
        throw new IllegalArgumentException("No table definition available.");
    }

    static Catalog read(Database db,String space) {
        if(db instanceof Demo && space.equals(Demo.ORDERS.space()))
            return new Catalog(space,List.of(new Entry(new Key(Kind.TABLE,Demo.ORDERS.name()),
                    tableDefinition(db,Demo.ORDERS),List.of(),Demo.ORDERS)));
        if(!(db instanceof Cluster cluster)) throw new IllegalArgumentException("Keyspace unavailable.");
        var ks=metadata(cluster,space);
        var items=new ArrayList<Entry>();
        ks.getUserDefinedTypes().forEach((id,type)->items.add(new Entry(new Key(Kind.TYPE,id.asInternal()),
                type.describe(true),references(type.getFieldTypes()))));
        ks.getTables().forEach((id,table)->{
            Key key=new Key(Kind.TABLE,id.asInternal());
            items.add(new Entry(key,table.describe(true),
                    references(table.getColumns().values().stream().map(ColumnMetadata::getType).toList()),Cluster.describeTable(table)));
            table.getIndexes().forEach((name,index)->items.add(new Entry(new Key(Kind.INDEX,name.asInternal()),
                    index.describe(true),List.of(key))));
        });
        ks.getViews().forEach((id,view)->items.add(new Entry(new Key(Kind.VIEW,id.asInternal()),
                view.describe(true),List.of(new Key(Kind.TABLE,view.getBaseTable().asInternal())))));
        ks.getFunctions().forEach((signature,fn)->{
            var types=new ArrayList<>(signature.getParameterTypes());
            types.add(fn.getReturnType());
            items.add(new Entry(routine(Kind.FUNCTION,signature),fn.describe(true),references(types)));
        });
        ks.getAggregates().forEach((signature,agg)->{
            var types=new ArrayList<>(signature.getParameterTypes());
            types.add(agg.getStateType());
            types.add(agg.getReturnType());
            var refs=new LinkedHashSet<>(references(types));
            refs.add(routine(Kind.FUNCTION,agg.getStateFuncSignature()));
            agg.getFinalFuncSignature().ifPresent(s->refs.add(routine(Kind.FUNCTION,s)));
            items.add(new Entry(routine(Kind.AGGREGATE,signature),agg.describe(true),List.copyOf(refs)));
        });
        return new Catalog(space,items);
    }

    static Key routine(Kind kind,FunctionSignature signature) {
        StringJoiner params=new StringJoiner(", ","(",")");
        signature.getParameterTypes().forEach(t->params.add(t.asCql(true,true)));
        return new Key(kind,signature.getName().asCql(true)+params);
    }

    static List<Key> references(List<DataType> types) {
        var refs=new LinkedHashSet<Key>();
        for(DataType type:types) collect(type,refs);
        return List.copyOf(refs);
    }

    private static void collect(DataType type,Set<Key> refs) {
        if(type instanceof UserDefinedType udt) refs.add(new Key(Kind.TYPE,udt.getName().asInternal()));
        else if(type instanceof ListType list) collect(list.getElementType(),refs);
        else if(type instanceof SetType set) collect(set.getElementType(),refs);
        else if(type instanceof MapType map) {
            collect(map.getKeyType(),refs);
            collect(map.getValueType(),refs);
        } else if(type instanceof TupleType tuple) tuple.getComponentTypes().forEach(t->collect(t,refs));
    }
}
