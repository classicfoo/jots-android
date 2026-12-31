package com.classicfoo.jots;
import java.net.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import org.json.*;
final class Api {
    static final String WEBSITE="https://jots.classicfoo.com";
    static final class Response {int status;Object json;Response(int s,Object j){status=s;json=j;}JSONObject object()throws IOException{if(!(json instanceof JSONObject))throw new IOException("Unexpected server response");return (JSONObject)json;}}
    static Response request(String auth,JSONObject body)throws Exception{
        HttpURLConnection c=(HttpURLConnection)new URL(WEBSITE+"/api").openConnection();
        c.setInstanceFollowRedirects(false);c.setConnectTimeout(15000);c.setReadTimeout(20000);c.setRequestMethod("POST");
        c.setRequestProperty("Authorization",auth);c.setRequestProperty("Content-Type","application/json");c.setRequestProperty("Accept","application/json");c.setRequestProperty("User-Agent","JotsAndroid/0.1.1");
        byte[] bytes=body.toString().getBytes(StandardCharsets.UTF_8);c.setDoOutput(true);c.setFixedLengthStreamingMode(bytes.length);
        try{try(OutputStream o=c.getOutputStream()){o.write(bytes);}int status=c.getResponseCode();InputStream raw=status>=400?c.getErrorStream():c.getInputStream();if(raw==null)return new Response(status,null);
            try(InputStream in=raw;ByteArrayOutputStream out=new ByteArrayOutputStream()){byte[] buf=new byte[8192];for(int n;(n=in.read(buf))!=-1;){out.write(buf,0,n);if(out.size()>4*1024*1024)throw new IOException("Server response too large");}return new Response(status,new JSONTokener(out.toString(StandardCharsets.UTF_8.name())).nextValue());}
        }finally{c.disconnect();}
    }
    static JSONObject op(String s)throws JSONException{return new JSONObject().put("op",s);}
    static String pair(String code)throws Exception{Response r=request("Pair "+code,op("pair"));if(r.status!=200)throw new IOException("Pairing code expired or invalid");return r.object().getString("token");}
}
