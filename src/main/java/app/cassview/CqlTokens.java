package app.cassview;

import java.util.*;

final class CqlTokens {
    record Token(String raw,int start,int end) {
        boolean is(String word){return raw.equalsIgnoreCase(word);}
        boolean identifier(){return raw.startsWith("\"")||Character.isLetter(raw.charAt(0))||raw.startsWith("_");}
        String name(){
            return raw.startsWith("\"")?raw.substring(1,raw.length()-1).replace("\"\"","\""):raw.toLowerCase(Locale.ROOT);
        }
    }

    // Keep source offsets for display and rewriting. Quoted tokens stay opaque.
    static List<Token> read(String sql) {
        List<Token> tokens=new ArrayList<>();
        for(int i=0;i<sql.length();) {
            int start=i;
            char c=sql.charAt(i++);
            if(Character.isWhitespace(c))continue;
            if(sql.startsWith("--",start)||sql.startsWith("//",start)){
                while(i<sql.length()&&sql.charAt(i)!='\n'&&sql.charAt(i)!='\r')i++;
                continue;
            }
            if(sql.startsWith("/*",start)||sql.startsWith("$$",start)){
                int end=sql.indexOf(c=='/'?"*/":"$$",start+2);
                if(end<0)throw new IllegalArgumentException("Unclosed block at character "+(start+1));
                i=end+2;
                if(c=='/')continue;
            } else if(c=='\''||c=='"'){
                while(true){
                    int end=sql.indexOf(c,i);
                    if(end<0)throw new IllegalArgumentException("Unclosed quote at character "+(start+1));
                    i=end+1;
                    if(i==sql.length()||sql.charAt(i)!=c)break;
                    i++;
                }
            } else if(Character.isLetterOrDigit(c)||c=='_'){
                while(i<sql.length()&&(Character.isLetterOrDigit(sql.charAt(i))||sql.charAt(i)=='_'))i++;
            } else if(c==':'&&i<sql.length()&&Character.isLetter(sql.charAt(i))){
                while(i<sql.length()&&(Character.isLetterOrDigit(sql.charAt(i))||sql.charAt(i)=='_'))i++;
            }
            tokens.add(new Token(sql.substring(start,i),start,i));
        }
        return tokens;
    }
}
