package app.cassview;

import java.util.*;
import java.util.regex.*;
import javax.swing.text.Segment;
import javax.swing.text.JTextComponent;
import org.fife.ui.rsyntaxtextarea.*;
import org.fife.ui.autocomplete.*;

public class Cql extends AbstractTokenMaker {
    static final String WORDS="SELECT FROM WHERE AND OR AS IN INSERT INTO VALUES UPDATE SET DELETE CREATE ALTER DROP TABLE KEYSPACE KEYSPACES IF NOT EXISTS PRIMARY KEY WITH CLUSTERING ORDER BY ASC DESC LIMIT PER PARTITION ALLOW FILTERING STATIC FROZEN TTL TIMESTAMP USING BEGIN APPLY BATCH UNLOGGED TRUNCATE INDEX ON TYPE MATERIALIZED VIEW DISTINCT COUNT TOKEN WRITETIME JSON CONTAINS GROUP IS NULL TRUE FALSE REPLICATION DURABLE_WRITES";
    static final String TYPES="UUID TIMEUUID TEXT ASCII VARCHAR INT SMALLINT BIGINT TINYINT BLOB BOOLEAN DATE DECIMAL DOUBLE FLOAT INET MAP SET LIST TUPLE VARINT DURATION COUNTER TIME";
    static final Pattern TOKENS=Pattern.compile("--.*|//.*|/\\*.*?(?:\\*/|$)|'(?:''|[^'])*+'?|\"(?:\"\"|[^\"])*+\"?|\\w+|\\s+|.",Pattern.UNICODE_CHARACTER_CLASS);
    // Keep only structural text for editor hints. Never change the CQL sent to Cassandra.
    static String structure(String sql) {
        StringBuilder out=new StringBuilder();
        int i=0;
        while(i<sql.length()) {
            char ch=sql.charAt(i);
            if(sql.startsWith("--",i)||sql.startsWith("//",i)) {
                while(i<sql.length() && sql.charAt(i)!='\n' && sql.charAt(i)!='\r') i++;
                out.append(' ');
            } else if(sql.startsWith("/*",i)||sql.startsWith("$$",i)) {
                boolean comment=ch=='/';
                int end=sql.indexOf(comment?"*/":"$$",i+2);
                if(end<0) return "INCOMPLETE "+out.toString().toUpperCase(Locale.ROOT);
                i=end+2; out.append(comment?' ':'?');
            } else if(ch=='\''||ch=='"') {
                i++;
                while(true) {
                    int end=sql.indexOf(ch,i);
                    if(end<0) return "INCOMPLETE "+out.toString().toUpperCase(Locale.ROOT);
                    i=end+1;
                    if(i==sql.length()||sql.charAt(i)!=ch) break;
                    i++;
                }
                out.append('?');
            } else {out.append(ch);i++;}
        }
        return out.toString().strip().toUpperCase(Locale.ROOT);
    }
    static boolean sensitive(String sql) {
        return structure(sql).matches("(?s).*\\bPASSWORD\\b.*");
    }
    public TokenMap getWordsToHighlight() {
        var map=new TokenMap(true);
        for(String w:WORDS.split(" ")) map.put(w,Token.RESERVED_WORD);
        for(String w:TYPES.split(" ")) map.put(w,Token.DATA_TYPE);
        return map;
    }
    public Token getTokenList(Segment line,int state,int offset) {
        resetTokenList();
        String s=line.toString();
        int start=0;
        if(state==Token.COMMENT_MULTILINE) {
            int end=s.indexOf("*/");
            start=end<0?s.length():end+2;
            addToken(line,line.offset,line.offset+start-1,state,offset);
            if(end<0) return firstToken;
        }
        var m=TOKENS.matcher(s).region(start,s.length());
        while(m.find()) {
            String word=m.group(); char first=word.charAt(0);
            int i=line.offset+m.start(), j=line.offset+m.end()-1;
            int type=wordsToHighlight.get(line,i,j);
            if(word.startsWith("--")||word.startsWith("//")) type=Token.COMMENT_EOL;
            else if(word.startsWith("/*")) type=Token.COMMENT_MULTILINE;
            else if(first=='\''||first=='"') type=Token.LITERAL_STRING_DOUBLE_QUOTE;
            else if(Character.isWhitespace(first)) type=Token.WHITESPACE;
            else if(Character.isDigit(first)) type=Token.LITERAL_NUMBER_DECIMAL_INT;
            else if(type==-1) type=Character.isLetter(first)||first=='_'?Token.IDENTIFIER:Token.OPERATOR;
            addToken(line,i,j,type,offset+m.start());
            if(type==Token.COMMENT_MULTILINE && !word.endsWith("*/")) return firstToken;
        }
        addNullToken(); return firstToken;
    }

    static String format(String input) {
        if(input.contains("--")||input.contains("//")||input.contains("/*")||input.contains("$$"))
            return input;
        var m=TOKENS.matcher(input);
        var out=new StringBuilder();
        var keywords=Set.of(WORDS.split(" "));
        while(m.find()) {
            String token=m.group(), upper=token.toUpperCase(Locale.ROOT);
            if(token.isBlank()) { out.append(" "); continue; }
            if(Set.of("FROM","WHERE","LIMIT","ALLOW","VALUES","SET","ORDER","GROUP").contains(upper)
                && !out.isEmpty() && out.charAt(out.length()-1)==' ') out.setCharAt(out.length()-1,'\n');
            out.append(keywords.contains(upper)?upper:token);
        }
        return out.toString().strip();
    }

    static class Suggestions extends DefaultCompletionProvider {
        final Query tab;
        Suggestions(Query tab) {
            this.tab=tab;
            setAutoActivationRules(true,".");
        }
        protected List<Completion> getCompletionsImpl(JTextComponent comp) {
            clear();
            var items=new LinkedHashMap<String,Integer>();
            String prefix=comp.getText().substring(0,comp.getCaretPosition()).replace("\"","").toLowerCase(Locale.ROOT);
            for(String w:(WORDS+" "+TYPES).split(" ")) items.put(w,1);
            for(String space:tab.link.db.spaces()) items.put(space,2);
            for(Table t:tab.link.tables) {
                String space=t.space().toLowerCase(Locale.ROOT);
                boolean local=tab.ks().equals(t.space())||prefix.contains(space+".");
                items.merge(t.name(),local?6:2,Math::max);
                if(local && prefix.matches("(?s).*\\b(?:from|update|into)\\s+(?:"+Pattern.quote(space)+"\\.)?"+
                        Pattern.quote(t.name().toLowerCase(Locale.ROOT))+"\\b.*"))
                    for(Field f:t.columns()) items.put(f.name(),f.key()?12:9);
            }
            items.forEach((s,rank)->{
                var c=new BasicCompletion(this,s);
                c.setRelevance(rank); addCompletion(c);
            });
            return super.getCompletionsImpl(comp);
        }
    }
}
