package com.classicfoo.jots;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
final class SyncPolicy {
    static boolean matches(String submitted,String remote){return submitted.equals(remote);}
    static boolean unchanged(String base,String remote){return base.equals(remote);}
    static boolean validBody(String b){return b.indexOf(0)<0&&b.getBytes(StandardCharsets.UTF_8).length<=150000;}
    static String conflictId(String id,long version,long revision){try{byte[] h=MessageDigest.getInstance("SHA-256").digest(("jots-conflict-v1:"+id+":"+version+":"+revision).getBytes(StandardCharsets.UTF_8));StringBuilder b=new StringBuilder();for(int i=0;i<16;i++)b.append(String.format(java.util.Locale.ROOT,"%02x",h[i]&255));return b.toString();}catch(Exception e){throw new IllegalStateException(e);}}
}
