package app.cassview;

import java.time.*;
import java.util.*;
import javax.swing.*;
import javax.swing.table.*;
import java.math.BigDecimal;

final class Generators {
    static final List<String> TEXT=List.of("Full name","First name","Last name","Address","City","Email","Phone","Product","Choices");
    static final List<String> WHOLE=List.of("int","bigint","varint","tinyint","smallint");
    static final List<String> REAL=List.of("float","double","decimal");
    static final List<String> FIRST=List.of("Sam","Riley","Avery","Taylor","Harper","Eli","Alex","Noah","Maya","Lina","Theo","Emilia");
    static final List<String> LAST=List.of("Miller","Santos","Chen","Patel","Martin","Kim","Costa","Garcia","Diaz","Taylor","Reed","Khan");
    static final List<String> CITY=List.of("Seattle","Lisbon","London","Lyon","Madrid","Berlin","Dublin","Lima");
    static final List<String> PRODUCTS=List.of("Desk lamp","Travel mug","Notebook","Keyboard","Headphones","Canvas bag","USB cable","Phone stand");
    static final List<String> STREET=List.of("Cedar Lane","Orchard Street","Oak Drive","River Road","Park Avenue");

    record Rule(String mode,String low,String high) {}
    interface Source { String next(long n,Random r); }
    static List<String> modes(Field field) {
        var modes=new ArrayList<>(List.of("Auto","Constant"));
        String type=field.type().asCql(false,true);
        if(List.of("text","ascii","varchar").contains(type)) modes.addAll(TEXT);
        if(WHOLE.contains(type)||REAL.contains(type)) modes.add("Number range");
        if(type.equals("date")||type.equals("timestamp")) modes.add("Date range");
        return modes;
    }
    static String pick(List<String> values,Random r){return values.get(r.nextInt(values.size()));}

    static Source compile(Field field,Rule rule) {
        if(rule==null||rule.mode().equals("Auto"))return (n,r)->TestData.value(field,n,r);
        if(!modes(field).contains(rule.mode()))throw new IllegalArgumentException("Invalid generator for "+field.name());
        String type=field.type().asCql(false,true);
        return switch(rule.mode()) {
            case "First name" -> (n,r)->pick(FIRST,r);
            case "Last name" -> (n,r)->pick(LAST,r);
            case "Full name" -> (n,r)->pick(FIRST,r)+" "+pick(LAST,r);
            case "City" -> (n,r)->pick(CITY,r);
            case "Address" -> (n,r)->r.nextInt(1,990)+" "+pick(STREET,r)+", "+pick(CITY,r);
            case "Email" -> (n,r)->(pick(FIRST,r)+"."+pick(LAST,r)+"."+n+"@example.invalid").toLowerCase(Locale.ROOT);
            case "Phone" -> (n,r)->String.format(Locale.ROOT,"+1 202 555 01%02d",r.nextInt(100));
            case "Product" -> (n,r)->pick(PRODUCTS,r);
            case "Constant" -> (n,r)->rule.low();
            case "Choices" -> {
                var values=Arrays.stream(rule.low().split(",",-1)).map(String::strip).toList();
                if(values.contains("")) throw new IllegalArgumentException(field.name()+": enter comma-separated choices.");
                yield (n,r)->pick(values,r);
            }
            case "Date range" -> {
                try {
                    LocalDate from=LocalDate.parse(rule.low().strip()),to=LocalDate.parse(rule.high().strip());
                    if(to.isBefore(from))throw new DateTimeException("Invalid date range");
                    if(type.equals("date"))
                        yield (n,r)->"'"+LocalDate.ofEpochDay(r.nextLong(from.toEpochDay(),to.toEpochDay()+1))+"'";
                    long start=from.atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli();
                    long end=to.plusDays(1).atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli();
                    yield (n,r)->Long.toString(r.nextLong(start,end));
                } catch(DateTimeException|ArithmeticException e){
                    throw new IllegalArgumentException(field.name()+": enter ordered dates in YYYY-MM-DD format.");
                }
            }
            case "Number range" -> {
                try {
                    int scale=REAL.contains(type)?2:0;
                    for(String bound:List.of(rule.low(),rule.high()))
                        if(!bound.strip().matches("[+-]?[0-9]{1,19}(?:[.][0-9]{1,2})?"))throw new NumberFormatException();
                    long min=new BigDecimal(rule.low().strip()).movePointRight(scale).longValueExact();
                    long max=new BigDecimal(rule.high().strip()).movePointRight(scale).longValueExact();
                    long floor=switch(type){case "tinyint"->Byte.MIN_VALUE;case "smallint"->Short.MIN_VALUE;case "int"->Integer.MIN_VALUE;default->Long.MIN_VALUE;};
                    long ceiling=switch(type){case "tinyint"->Byte.MAX_VALUE;case "smallint"->Short.MAX_VALUE;case "int"->Integer.MAX_VALUE;default->Long.MAX_VALUE;};
                    if(min>max||min<floor||max>ceiling)throw new ArithmeticException();
                    yield (n,r)->{
                        long value=min==max?min:max!=Long.MAX_VALUE?r.nextLong(min,max+1):
                                min==Long.MIN_VALUE?r.nextLong():r.nextLong(min-1,max)+1;
                        return BigDecimal.valueOf(value,scale).toPlainString();
                    };
                } catch(ArithmeticException|NumberFormatException e) {
                    throw new IllegalArgumentException(field.name()+": check the bounds for "+type+
                            (REAL.contains(type)?" (up to two decimal places).":" (whole numbers)."));
                }
            }
            default -> throw new IllegalArgumentException("Unknown generator.");
        };
    }

    static final class Editor extends JTable {
        final Table table;
        Editor(Table table) {
            super(new DefaultTableModel(new Object[]{"Column","Type","Generator","Value / min","Max"},0){
                public boolean isCellEditable(int row,int col){
                    String mode=(String)getValueAt(row,2);
                    return col==2||col>=3&&mode.endsWith(" range")||col==3&&(mode.equals("Constant")||mode.equals("Choices"));
                }
            });
            this.table=table;
            for(var f:table.columns()) ((DefaultTableModel)getModel()).addRow(new Object[]{
                    f.name(),f.type().asCql(false,true),"Auto","",""});
            getTableHeader().setReorderingAllowed(false);
            getColumnModel().getColumn(2).setCellRenderer(new DefaultTableCellRenderer(){
                protected void setValue(Object value) {setText(value+"   ▾");}
            });
            setCellSelectionEnabled(true);
            setRowHeight(31);putClientProperty("terminateEditOnFocusLost",true);
            getAccessibleContext().setAccessibleName("Column generators");
            getModel().addTableModelListener(e->{
                if(e.getColumn()!=2)return;
                int row=e.getFirstRow();
                String mode=(String)getValueAt(row,2);
                setValueAt(switch(mode){case "Date range"->"2025-01-01";case "Number range"->"1";case "Choices"->"Pending, Delivered";default->"";},row,3);
                setValueAt(switch(mode){case "Date range"->"2025-12-31";case "Number range"->"100";default->"";},row,4);
            });
        }
        public TableCellEditor getCellEditor(int row,int col){
            if(col==2)return new DefaultCellEditor(new JComboBox<>(modes(table.columns().get(row)).toArray(String[]::new)));
            return super.getCellEditor(row,col);
        }
        Map<String,Rule> rules() {
            if(isEditing())getCellEditor().stopCellEditing();
            var rules=new LinkedHashMap<String,Rule>();
            for(int i=0;i<getRowCount();i++)rules.put(table.columns().get(i).name(),
                    new Rule((String)getValueAt(i,2),(String)getValueAt(i,3),(String)getValueAt(i,4)));
            return rules;
        }
    }
}
