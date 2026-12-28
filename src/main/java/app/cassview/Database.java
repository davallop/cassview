package app.cassview;

import com.datastax.oss.driver.api.core.*;
import com.datastax.oss.driver.api.core.cql.*;
import com.datastax.oss.driver.api.core.type.*;
import com.datastax.oss.driver.api.core.ssl.ProgrammaticSslEngineFactory;
import java.net.InetSocketAddress;
import java.util.*;
import javax.net.ssl.SSLContext;
import java.util.function.Supplier;

record Field(String name, DataType type, String role) {
    boolean key() { return role.endsWith("key"); }
    public String toString() { return name + "   " + type.asCql(false,true) + "   " + role; }
}

record Table(String space, String name, List<Field> columns) {
    List<Field> keys() { return columns.stream().filter(Field::key).toList(); }
    String qualified() { return quote(space) + "." + quote(name); }
    static String quote(String s) { return "\"" + s.replace("\"", "\"\"") + "\""; }
    String select() { return "SELECT * FROM " + quote(space) + "." + quote(name) + " LIMIT 100;"; }
    public String toString() { return name; }
}

record Page(String[] headers, Object[][] rows, Supplier<Page> next, String warnings, List<DataType> types) {
    long estimate() {
        long bytes=128L+headers.length*64L+2L*warnings.length();
        for(String header:headers)if(header!=null)bytes+=2L*header.length();
        for(var row:rows) {
            bytes+=24L+8L*row.length;
            for(Object cell:row) if(cell!=null)bytes+=cell instanceof String s?48L+2L*s.length():48L;
        }
        return bytes;
    }
    Page forStatement(String sql) {
        if((warnings.isEmpty() && next==null) || !Cql.sensitive(sql))return this;
        return privatePage();
    }
    private Page privatePage() {
        var fetch=next;
        return new Page(headers,rows,fetch==null?null:()->fetch.get().privatePage(),
            warnings.isEmpty()?"":"Private statement warning hidden.",types);
    }
    Page snapshot(){return new Page(headers,rows,null,warnings,types);}
    javax.swing.table.TableModel model(){
        return new javax.swing.table.AbstractTableModel(){
            public int getRowCount(){return rows.length;}
            public int getColumnCount(){return headers.length;}
            public String getColumnName(int column){return headers[column];}
            public Object getValueAt(int row,int column){return rows[row][column];}
        };
    }
    Page(String[] headers,Object[][] rows,Supplier<Page> next,String warnings) {
        this(headers,rows,next,warnings,List.of());
    }
    static String csvLine(Object[] cells) {
        var line = new StringJoiner(",");
        for (Object cell : cells) {
            if (cell == null) { line.add(""); continue; }
            String s = cell.toString();
            if (s.stripLeading().matches("(?s)^[=+@-].*") || s.startsWith("\t") || s.startsWith("\r"))
                s = "'" + s;
            line.add("\"" + s.replace("\"", "\"\"") + "\"");
        }
        return line.toString();
    }
}

interface Database extends AutoCloseable {
    String identity();
    List<Table> tables();
    Page run(String query);
    default Page run(String query, String ks, String consistency) { return run(query); }
    default List<String> spaces() { return List.of("store"); }
    void close();

    static boolean browse(String query) {
        return Cql.structure(query).matches("(?s)SELECT\\s+[^;]+;?");
    }
}

record Cluster(CqlSession session,Transport.Forward forward,Profile profile,Tuning tuning) implements Database {
    static Cluster open(Profile p, String password) throws Exception {
        return open(p,password,p.route().transport(new char[0]));
    }

    static Cluster open(Profile p,String password,Transport transport) throws Exception {
        return open(p,password,transport,Tuning.DEFAULT);
    }

    static Cluster open(Profile p,String password,Transport transport,Tuning tuning) throws Exception {
        Transport.Forward forward=null;
        try {
        transport.validate(p);
        var builder = CqlSession.builder().withLocalDatacenter(p.dc()).withConfigLoader(tuning.loader());
        SSLContext context=p.tls()?transport.context():null;
        if(transport.tunnel()) {
            forward=transport.start(p);
            var local=forward.local();
            builder.addContactPoint(local).withNodeFilter(node->local.equals(node.getEndPoint().resolve()))
                .withSslEngineFactory(new Transport.VerifiedTunnel(context,p,local));
        } else {
            for (String host : p.hosts().split(","))
                builder.addContactPoint(new InetSocketAddress(host.strip(), p.port()));
            if(p.tls()) builder.withSslEngineFactory(new ProgrammaticSslEngineFactory(context,null,true));
        }
        if (!p.user().isBlank()) builder.withAuthCredentials(p.user(), password);
        var db=new Cluster(builder.build(),forward,p,tuning);
        if(forward!=null) forward.process().onExit().thenRun(db.session()::closeAsync);
        return db;
        } catch(Exception failure) {
            if(forward!=null)forward.close();
            throw failure;
        } finally {Arrays.fill(transport.pass(),'\0');}
    }

    public String identity() {
        var meta = session.getMetadata();
        int count=meta.getNodes().size();
        return meta.getClusterName().orElse("Cassandra") + "   ·   " + count + (count==1?" node":" nodes");
    }

    public List<Table> tables() {
        var result = new ArrayList<Table>();
        session.refreshSchema().getKeyspaces().forEach((ks, space) ->
            space.getTables().values().forEach(table -> result.add(describeTable(table))));
        result.sort(Comparator.comparing(Table::space).thenComparing(Table::name));
        return result;
    }

    static Table describeTable(com.datastax.oss.driver.api.core.metadata.schema.TableMetadata table) {
        var columns=new ArrayList<Field>();
        var ordered=new LinkedHashSet<>(table.getPrimaryKey());
        ordered.addAll(table.getColumns().values());
        for(var col:ordered) {
            String role=table.getPartitionKey().contains(col)?"Partition key":
                    table.getClusteringColumns().containsKey(col)?"Clustering key":col.isStatic()?"Static":"";
            columns.add(new Field(col.getName().asInternal(),col.getType(),role));
        }
        return new Table(table.getKeyspace().asInternal(),table.getName().asInternal(),List.copyOf(columns));
    }

    public Page run(String query) {
        return run(query,"","LOCAL_ONE");
    }

    public List<String> spaces() {
        return session.getMetadata().getKeyspaces().keySet().stream().map(CqlIdentifier::asInternal).sorted().toList();
    }

    public Page run(String query, String ks, String consistency) {
        var builder = SimpleStatement.builder(query).setPageSize(tuning.pageSize())
            .setConsistencyLevel(DefaultConsistencyLevel.valueOf(consistency));
        if (!ks.isEmpty()) builder.setKeyspace(CqlIdentifier.fromInternal(ks));
        if (Cql.structure(query).stripLeading().matches("(?s)^(CREATE|ALTER|DROP|TRUNCATE)\\b.*"))
            builder.setTimeout(java.time.Duration.ofSeconds(tuning.schema()));
        var stmt = builder.build();
        return execute(stmt);
    }

    Page execute(Statement<?> stmt) {
        return page(await(session.executeAsync(stmt)));
    }

    static <T> T await(java.util.concurrent.CompletionStage<T> stage) {
        var future=stage.toCompletableFuture();
        try { return future.get(); }
        catch(InterruptedException e) {
            future.cancel(false);
            Thread.currentThread().interrupt();
            throw new java.util.concurrent.CancellationException();
        } catch(java.util.concurrent.ExecutionException e) {
            throw new java.util.concurrent.CompletionException(e.getCause());
        }
    }

    private Page page(AsyncResultSet rs) {
        var defs = rs.getColumnDefinitions();
        String[] headers = new String[defs.size()];
        for (int i = 0; i < headers.length; i++) headers[i] = defs.get(i).getName().asInternal();
        List<Object[]> rows = new ArrayList<>();
        for (var row : rs.currentPage()) {
            Object[] values = new Object[headers.length];
            for (int i = 0; i < values.length; i++) {
                if (row.isNull(i)) continue;
                var type = defs.get(i).getType();
                Object value = row.getObject(i);
                values[i] = value instanceof String ? value :
                    session.getContext().getCodecRegistry().codecFor(type).format(value);
            }
            rows.add(values);
        }
        return new Page(headers, rows.toArray(Object[][]::new),
            rs.hasMorePages() ? () -> page(await(rs.fetchNextPage())) : null,
            String.join("  ", rs.getExecutionInfo().getWarnings()),
            java.util.stream.IntStream.range(0,defs.size()).mapToObj(i->defs.get(i).getType()).toList());
    }

    public void close() {
        session.closeAsync();
        if(forward!=null)forward.close();
    }
}

class Demo implements Database {
    public void close() {}
    static final Table ORDERS = new Table("store", "orders",
        List.of(new Field("order_id",DataTypes.INT,"Partition key"), new Field("customer",DataTypes.TEXT,""),
            new Field("region",DataTypes.TEXT,""), new Field("status",DataTypes.TEXT,"")));
    public String identity() { return "Demo   ·   Local sample data"; }
    public List<Table> tables() { return List.of(ORDERS); }
    public Page run(String query) {
        if (!ORDERS.select().equalsIgnoreCase(query.strip().replaceAll("\\s+", " ")))
            throw new IllegalArgumentException("Demo supports only the sample SELECT. Select orders to restore it.");
        return sample(0, data.values().toArray(Object[][]::new));
    }
    final Map<Integer,Object[]> data = new java.util.concurrent.ConcurrentSkipListMap<>();
    Demo() {
        for (int n = 0; n < 24; n++) {
            data.put(10480+n,new Object[]{10480+n, List.of("Arc Studio", "Northwind", "Fern & Co", "Lumen", "Atlas").get(n%5),
                List.of("London", "Berlin", "Madrid").get(n%3), n%4 == 0 ? "Pending" : "Delivered"});
        }
    }
    Page sample(int start, Object[][] snapshot) {
        var rows = Arrays.copyOfRange(snapshot,start,Math.min(start+12,snapshot.length));
        return new Page(new String[]{"order_id","customer","region","status"}, rows,
            start+12 < snapshot.length ? () -> sample(start+12,snapshot) : null, "",
            ORDERS.columns().stream().map(Field::type).toList());
    }
}
