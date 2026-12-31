package com.classicfoo.jots;
import android.content.Context;
import android.util.AtomicFile;
import org.json.*;
import java.io.*;
import java.util.*;
import java.nio.charset.StandardCharsets;
final class NoteStore {
    static volatile String editing="";
    static class N {
        String id,body="",base="",legacy="",title="",modified="",conflictOf="";
        long version=0,revision=0,localTime=0;
        boolean dirty=false,trashed=false,pinned=false;
        JSONObject json()throws JSONException{return new JSONObject().put("id",id).put("body",body).put("base",base).put("legacy",legacy).put("title",title).put("version",version).put("revision",revision).put("localTime",localTime).put("dirty",dirty).put("trashed",trashed).put("pinned",pinned).put("modified",modified).put("conflictOf",conflictOf);}
        static N from(JSONObject j)throws JSONException{
            N n=new N();n.id=j.getString("id");n.body=j.optString("body");n.base=j.optString("base");n.legacy=j.optString("legacy");n.title=j.optString("title");n.version=j.optLong("version");n.revision=j.optLong("revision");n.localTime=j.optLong("localTime");n.dirty=j.optBoolean("dirty");n.trashed=j.optBoolean("trashed");n.pinned=j.optBoolean("pinned");n.modified=j.optString("modified");n.conflictOf=j.optString("conflictOf");return n;
        }
        String name(){boolean fence=false;for(String l:body.split("\\r?\\n",-1)){if(l.trim().startsWith("```")||l.trim().startsWith("~~~"))fence=!fence;if(!fence&&l.matches("^ {0,3}#\\s+.+"))return l.trim().substring(1).trim();}if(!legacy.isEmpty())return legacy;if(!title.isEmpty())return title;for(String l:body.split("\\r?\\n",-1))if(!l.trim().isEmpty())return l.trim();return "Untitled";}
        String snippet(){String s=body.trim();if(s.startsWith("# ")&&s.contains("\n"))s=s.substring(s.indexOf('\n')+1).trim();return s.replaceAll("\\s+"," ");}
    }
    static File dir(Context c){File d=new File(c.getFilesDir(),"notes");d.mkdirs();return d;}
    static AtomicFile file(Context c,String id){if(!id.matches("[0-9a-f]{32}"))throw new IllegalArgumentException();return new AtomicFile(new File(dir(c),id+".json"));}
    static synchronized N get(Context c,String id){try{return N.from(new JSONObject(new String(file(c,id).readFully(),StandardCharsets.UTF_8)));}catch(Exception e){return null;}}
    static synchronized void save(Context c,N n)throws Exception{AtomicFile a=file(c,n.id);FileOutputStream o=a.startWrite();try{o.write(n.json().toString().getBytes(StandardCharsets.UTF_8));a.finishWrite(o);}catch(Exception e){a.failWrite(o);throw e;}}
    static synchronized List<N> list(Context c){ArrayList<N> out=new ArrayList<>();File[] f=dir(c).listFiles((d,n)->n.matches("[a-f0-9]{32}\\.json"));if(f!=null)for(File x:f){N n=get(c,x.getName().substring(0,32));if(n!=null)out.add(n);}out.sort((a,b)->{int p=Boolean.compare(b.pinned,a.pinned);return p!=0?p:Long.compare(b.localTime,a.localTime);});return out;}
    static synchronized N create(Context c)throws Exception{N n=new N();n.id=UUID.randomUUID().toString().replace("-","");n.localTime=System.currentTimeMillis();save(c,n);return n;}
    static synchronized void edit(Context c,String id,String body)throws Exception{N n=get(c,id);if(n==null||n.trashed)throw new IOException("Note unavailable");if(n.body.equals(body))return;n.body=body;n.dirty=true;n.revision++;n.localTime=System.currentTimeMillis();save(c,n);}
    static N fromRemote(JSONObject j)throws JSONException{N n=new N();n.id=j.getString("id");n.body=j.getString("body");n.base=n.body;n.version=j.getLong("version");n.legacy=j.optString("legacy_title");n.title=j.optString("title");n.trashed=j.optInt("trashed")==1;n.pinned=j.optInt("pinned")==1;n.modified=j.optString("modified");try{n.localTime=java.time.Instant.parse(n.modified).toEpochMilli();}catch(Exception e){n.localTime=System.currentTimeMillis();}return n;}
    static synchronized void pull(Context c,JSONObject j)throws Exception{N r=fromRemote(j),l=get(c,r.id);if(l!=null&&(l.dirty||r.id.equals(editing)||l.version>=r.version))return;save(c,r);}
    static synchronized void acknowledge(Context c,N sent,JSONObject response)throws Exception{N r=fromRemote(response),l=get(c,sent.id);if(l==null)return;if(l.revision==sent.revision&&l.body.equals(sent.body)){r.revision=l.revision;r.conflictOf=l.conflictOf;save(c,r);}else{l.version=r.version;l.base=r.body;l.title=r.title;l.legacy=r.legacy;l.pinned=r.pinned;l.dirty=true;save(c,l);}}
    static synchronized void rebase(Context c,N sent,JSONObject response)throws Exception{N r=fromRemote(response),l=get(c,sent.id);if(l==null)return;l.version=r.version;l.base=r.body;l.title=r.title;l.legacy=r.legacy;l.pinned=r.pinned;save(c,l);}
    // Preserve the local draft before making the server version visible. The deterministic
    // copy ID prevents duplicate conflict copies if the process dies between the two writes.
    static synchronized boolean conflict(Context c,N sent,JSONObject response)throws Exception{
        N l=get(c,sent.id);if(l==null||!l.dirty)return true;if(l.id.equals(editing))return false;
        N r=response==null?null:fromRemote(response);long v=r==null?-1:r.version;
        String cid=SyncPolicy.conflictId(l.id,v,l.revision);
        if(get(c,cid)==null){N copy=new N();copy.id=cid;copy.conflictOf=l.id;String title=l.name().replaceAll("[\\r\\n]+"," ");if(title.length()>100)title=title.substring(0,100);
        copy.body="# Conflict copy: "+title+"\n\nOriginal: https://jots.classicfoo.com/#note/"+l.id+"\n\n"+l.body;copy.dirty=true;copy.revision=1;copy.localTime=System.currentTimeMillis();save(c,copy);}
        if(r==null){l.dirty=false;l.trashed=true;save(c,l);}else save(c,r);return true;
    }
    static synchronized void absent(Context c,N snap)throws Exception{N l=get(c,snap.id);if(l==null||l.dirty||l.version==0||l.id.equals(editing))return;l.trashed=true;save(c,l);}
}
