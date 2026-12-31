package com.classicfoo.jots;
import android.app.job.*;
import android.content.*;
import android.os.*;
import org.json.*;
import java.util.*;
import java.io.*;
import java.util.concurrent.atomic.AtomicBoolean;
public class SyncJob extends JobService {
    static final int NOW=49221,PERIODIC=49222;
    static final AtomicBoolean running=new AtomicBoolean();
    static volatile String status="";
    private final Map<Integer,AtomicBoolean> jobs=new java.util.concurrent.ConcurrentHashMap<>();
    static boolean paired(Context c){return !Credentials.get(c).isEmpty();}
    static void schedule(Context c){
        if(!paired(c))return;
        JobScheduler j=c.getSystemService(JobScheduler.class);ComponentName cn=new ComponentName(c,SyncJob.class);
        if(j.getPendingJob(PERIODIC)==null)j.schedule(new JobInfo.Builder(PERIODIC,cn).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setPeriodic(15*60*1000).setPersisted(true).build());
        if(!running.get()&&j.getPendingJob(NOW)==null)j.schedule(new JobInfo.Builder(NOW,cn).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setPersisted(true).setBackoffCriteria(30000,JobInfo.BACKOFF_POLICY_EXPONENTIAL).build());
    }
    static void disconnect(Context c){Credentials.clear(c);JobScheduler j=c.getSystemService(JobScheduler.class);j.cancel(NOW);j.cancel(PERIODIC);status="Not connected";}
    @Override public boolean onStartJob(JobParameters p){
        String token=Credentials.get(this);if(token.isEmpty()||!running.compareAndSet(false,true))return false;
        AtomicBoolean stop=new AtomicBoolean(false);jobs.put(p.getJobId(),stop);
        new Thread(()->{boolean retry=false;status="Syncing…";try{sync("Mobile "+token,stop);if(!stop.get()){status="";Credentials.prefs(this).edit().putLong("last",System.currentTimeMillis()).apply();}}
            catch(SecurityException e){status="Reconnect to Jots";Credentials.clear(this);}
            catch(Exception e){status="Waiting to sync";retry=true;}
            finally{jobs.remove(p.getJobId(),stop);running.set(false);if(!stop.get())jobFinished(p,retry);if(!retry&&!stop.get())new Handler(Looper.getMainLooper()).postDelayed(()->{if(NoteStore.list(this).stream().anyMatch(n->n.pending()&&SyncPolicy.validBody(n.body)&&!n.id.equals(NoteStore.editing)))schedule(this);},1000);}
        },"jots-sync").start();return true;
    }
    @Override public boolean onStopJob(JobParameters p){AtomicBoolean stop=jobs.get(p.getJobId());if(stop!=null)stop.set(true);return true;}
    private Api.Response req(String auth,JSONObject body,AtomicBoolean stop)throws Exception{
        if(stop.get())throw new InterruptedIOException();
        Api.Response r=Api.request(auth,body);if(stop.get())throw new InterruptedIOException();
        if(r.status==401||r.status==403)throw new SecurityException();return r;
    }
    private void applyMeta(String auth,NoteStore.N n,boolean trash,AtomicBoolean stop)throws Exception{
        int wanted=trash?n.wantTrash:n.wantPin;if(wanted<0)return;
        String op=trash?(wanted==1?"trash":"restore"):(wanted==1?"pin":"unpin");
        Api.Response r=req(auth,Api.op(op).put("id",n.id).put("version",n.version),stop);
        if(r.status==200){NoteStore.metaAck(this,n,r.object(),trash);return;}
        if(r.status==409){
            JSONObject remote=r.object();
            if(remote.optInt(trash?"trashed":"pinned")==wanted&&SyncPolicy.unchanged(n.base,remote.getString("body"))){NoteStore.metaAck(this,n,remote,trash);return;}
            NoteStore.metaConflict(this,n,remote,trash);return;
        }
        if(r.status==404){NoteStore.metaConflict(this,n,null,trash);return;}
        throw new IOException("Unable to sync note action");
    }
    private void sync(String auth,AtomicBoolean stop)throws Exception{
        boolean again=false;
        // Each record has its own stable client ID, and every edit carries its base version.
        for(NoteStore.N n:NoteStore.list(this)){
            if(stop.get())return;
            if(n.version>0&&n.trashed&&n.wantTrash==0){applyMeta(auth,n,true,stop);n=NoteStore.get(this,n.id);if(n==null)continue;}
            if(!n.dirty||!SyncPolicy.validBody(n.body))continue;
            JSONObject body=Api.op(n.version==0?"create":"update").put("id",n.id).put("body",n.body);
            if(!n.legacy.isEmpty())body.put("title",n.legacy);

            if(n.version>0)body.put("version",n.version);
            Api.Response r=req(auth,body,stop);
            if(r.status==200){NoteStore.acknowledge(this,n,r.object());continue;}
            if(r.status==409){JSONObject remote=r.object();if(remote.optInt("trashed")==0&&SyncPolicy.matches(n.body,remote.getString("body"))){NoteStore.acknowledge(this,n,remote);continue;}
                if(n.version>0&&remote.optInt("trashed")==0&&SyncPolicy.unchanged(n.base,remote.getString("body"))){NoteStore.rebase(this,n,remote);again=true;continue;}
                if(NoteStore.conflict(this,n,remote))again=true;continue;
            }
            if(r.status==404&&n.version>0){if(NoteStore.conflict(this,n,null))again=true;continue;}
            if(r.status==422){status="A note needs attention";continue;}
            throw new IOException("Sync failed");
        }
        for(NoteStore.N n:NoteStore.list(this)){
            if(stop.get())return;
            if(n.dirty||n.version==0)continue;
            if(n.wantPin!=-1)applyMeta(auth,n,false,stop);
            n=NoteStore.get(this,n.id);if(n!=null&&!n.dirty&&n.wantTrash!=-1)applyMeta(auth,n,true,stop);
        }
        List<NoteStore.N> before=NoteStore.list(this);
        Api.Response snap=req(auth,Api.op("mobile_snapshot"),stop);
        if(snap.status!=200||!(snap.json instanceof JSONArray))throw new IOException("Snapshot unavailable");
        JSONArray index=(JSONArray)snap.json;HashSet<String> present=new HashSet<>();
        for(int i=0;i<index.length();i++){
            JSONObject summary=index.getJSONObject(i);String id=summary.getString("id");if(!id.matches("[a-f0-9]{32}"))throw new IOException("Invalid snapshot");
            long version=summary.getLong("version");present.add(id);NoteStore.N local=NoteStore.get(this,id);
            if(local!=null&&((local.version>version||(local.version==version&&!local.created.isEmpty()))||local.pending()||id.equals(NoteStore.editing)))continue;
            Api.Response item=req(auth,Api.op("get").put("id",id),stop);
            if(item.status==404)continue;if(item.status!=200)throw new IOException("Note unavailable");
            NoteStore.pull(this,item.object());
        }
        // Mark only confirmed absent cached records, and never remove their local content.
        for(NoteStore.N n:before)if(!present.contains(n.id))NoteStore.absent(this,n);
        if(again)status="Changes waiting to sync";
    }
}
