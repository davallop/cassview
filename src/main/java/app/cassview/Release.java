package app.cassview;

import com.fasterxml.jackson.databind.ObjectMapper;
import javax.swing.*;
import java.net.*;
import java.util.Properties;
import java.io.*;

final class Release {
    private static final Properties INFO=new Properties();
    static {
        try(var stream=Release.class.getResourceAsStream("/release.properties")){
            INFO.load(stream);
        }catch(IOException e){throw new ExceptionInInitializerError(e);}
    }
    static final String VERSION=INFO.getProperty("version");
    static final String REPO=INFO.getProperty("repository","").strip();
    static boolean newer(String tag){
        String value=tag.replaceFirst("^v","");
        if(!value.matches("[0-9]{1,8}(\\.[0-9]{1,8}){2}"))throw new IllegalArgumentException("Unrecognized release tag.");
        var remote=value.split("\\.");
        var current=VERSION.split("\\.");
        for(int i=0;i<3;i++){
            int comparison=Integer.compare(Integer.parseInt(remote[i]),Integer.parseInt(current[i]));
            if(comparison!=0)return comparison>0;
        }
        return false;
    }
    static String latest()throws IOException {
        return latest(URI.create("https://api.github.com/repos/"+REPO+"/releases/latest"));
    }
    static String latest(URI endpoint)throws IOException {
        var request=(HttpURLConnection)endpoint.toURL().openConnection();
        request.setInstanceFollowRedirects(false);
        request.setRequestProperty("User-Agent","CassView/"+VERSION);
        request.setConnectTimeout(5000);request.setReadTimeout(7000);
        try{
            int status=request.getResponseCode();
            if(status==404)return "No public stable release found. Private repositories and prereleases are not listed.";
            if(status==429 || status==403 && "0".equals(request.getHeaderField("X-RateLimit-Remaining")))
                return "GitHub's request limit was reached. Try again later.";
            if(status!=200)return "GitHub returned HTTP "+status+". Try again later.";
            try(var in=request.getInputStream()){
                return describe(in);
            }
        }finally{request.disconnect();}
    }
    static String describe(InputStream in)throws IOException {
        var data=in.readNBytes(1024*1024+1);
        if(data.length>1024*1024)throw new IOException("GitHub release response is too large.");
        var release=new ObjectMapper().readTree(data);
        if(!release.isObject())throw new IOException("Invalid GitHub release response.");
        if(release.path("draft").asBoolean() || release.path("prerelease").asBoolean())
            return "No newer stable release found.";
        var tag=release.path("tag_name").asText();
        return newer(tag)?"Available version: "+tag+"\nhttps://github.com/"+REPO+"/releases/latest":"No newer stable release found.";
    }
    static void check(CassView owner){
        if(!REPO.matches("[a-zA-Z0-9-]+/[a-zA-Z0-9_.-]+")){
            JOptionPane.showMessageDialog(owner,"This build has no public release repository configured.");return;
        }
        owner.status.setText("Checking GitHub for updates…");
        Ui.work(owner,Release::latest,result->JOptionPane.showMessageDialog(owner,Ui.text(result),
                "CassView "+VERSION,JOptionPane.INFORMATION_MESSAGE),()->owner.status.setText("Update check finished."));
    }
}
