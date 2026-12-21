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
        var request=(HttpURLConnection)URI.create("https://api.github.com/repos/"+REPO+"/releases/latest").toURL().openConnection();
        request.setInstanceFollowRedirects(false);
        request.setRequestProperty("User-Agent","CassView/"+VERSION);
        request.setConnectTimeout(5000);request.setReadTimeout(7000);
        try{
            int status=request.getResponseCode();
            if(status==404)return "No public release found. Check the repository or try again later.";
            if(status!=200)return "GitHub returned HTTP "+status+". Try again later.";
            try(var in=request.getInputStream()){
                var tag=new ObjectMapper().readTree(in.readNBytes(1024*1024)).path("tag_name").asText();
                return newer(tag)?"Available version: "+tag+"\nhttps://github.com/"+REPO+"/releases/latest":"No newer stable release found.";
            }
        }finally{request.disconnect();}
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
