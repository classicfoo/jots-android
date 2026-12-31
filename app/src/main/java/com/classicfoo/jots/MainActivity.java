package com.classicfoo.jots;
import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.net.*;
import android.os.*;
import android.text.*;
import android.view.*;
import android.view.inputmethod.InputMethodManager;
import android.webkit.*;
import android.widget.*;
import java.util.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
public class MainActivity extends Activity {
    static final int INK=0xff191919,MUTED=0xff555555,LINE=0xffd6d6d6,PAPER=0xfffafafa;
    final Handler ui=new Handler(Looper.getMainLooper());LinearLayout root,rows,bar,footer;TextView state;
    EditText search,editor;WebView preview;ImageButton pin,mode,trashIcon;String open="",signature="",previewSig="",filter="";boolean loading=false,saveFailed=false,bin=false,searching=false;
    String assetsJs,assetsCss;
    final Runnable sync=()->SyncJob.schedule(this);final Runnable tick=new Runnable(){public void run(){refresh();ui.postDelayed(this,1200);}};
    int dp(float n){return Math.round(n*getResources().getDisplayMetrics().density);}
    TextView tx(String s,int px,int color){TextView t=new TextView(this);t.setText(s);t.setTextSize(px);t.setTextColor(color);return t;}
    LinearLayout col(){LinearLayout l=new LinearLayout(this);l.setOrientation(1);return l;}
    LinearLayout row(){LinearLayout l=new LinearLayout(this);l.setOrientation(0);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
    LinearLayout.LayoutParams weight(){return new LinearLayout.LayoutParams(0,-2,1);}
    GradientDrawable bg(int color,int stroke,int radius){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));if(stroke!=0)d.setStroke(dp(1),stroke);return d;}
    ImageButton icon(int resource,String desc,Runnable event){ImageButton b=new ImageButton(this);b.setImageResource(resource);b.setContentDescription(desc);b.setBackgroundColor(Color.TRANSPARENT);b.setScaleType(ImageView.ScaleType.CENTER);b.setPadding(0,0,0,0);b.setLayoutParams(new LinearLayout.LayoutParams(dp(48),dp(48)));b.setOnClickListener(v->event.run());return b;}
    void divider(LinearLayout l){View v=new View(this);v.setBackgroundColor(LINE);l.addView(v,new LinearLayout.LayoutParams(-1,dp(1)));}
    void reset(int color){if(preview!=null){preview.destroy();preview=null;}root=col();root.setBackgroundColor(color);root.setPadding(dp(16),dp(8),dp(16),dp(4));root.setOnApplyWindowInsetsListener((v,i)->{int t=i.getSystemWindowInsetTop(),b=i.getSystemWindowInsetBottom();v.setPadding(dp(16),dp(8)+t,dp(16),dp(4)+b);return i;});setContentView(root);}
    @Override public void onCreate(Bundle b){super.onCreate(b);getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);String saved=b==null?"":b.getString("open","");bin=b!=null&&b.getBoolean("bin");if(!saved.isEmpty()&&NoteStore.get(this,saved)!=null)showNote(saved,b.getBoolean("edit"));else showList();SyncJob.schedule(this);}
    @Override public void onResume(){super.onResume();ui.removeCallbacks(tick);ui.post(tick);SyncJob.schedule(this);}
    @Override public void onPause(){super.onPause();ui.removeCallbacks(tick);storeEdit();SyncJob.schedule(this);}
    @Override protected void onSaveInstanceState(Bundle b){storeEdit();b.putString("open",open);b.putBoolean("edit",editor!=null);b.putBoolean("bin",bin);super.onSaveInstanceState(b);}
    @Override protected void onDestroy(){if(open.equals(NoteStore.editing))NoteStore.editing="";ui.removeCallbacks(tick);if(preview!=null)preview.destroy();super.onDestroy();}
    boolean online(){ConnectivityManager cm=getSystemService(ConnectivityManager.class);Network n=cm.getActiveNetwork();NetworkCapabilities c=n==null?null:cm.getNetworkCapabilities(n);return c!=null&&c.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED);}
    void showList(){if(!open.isEmpty()&&!storeEdit())return;NoteStore.editing="";open="";editor=null;reset(PAPER);
        bar=row();root.addView(bar,new LinearLayout.LayoutParams(-1,dp(62)));buildHeader(false);divider(root);
        state=tx("",12,MUTED);state.setPadding(dp(10),dp(8),dp(10),dp(6));state.setOnClickListener(v->{if(!SyncJob.paired(this))pairDialog();else SyncJob.schedule(this);});root.addView(state);
        ScrollView sv=new ScrollView(this);rows=col();sv.addView(rows);root.addView(sv,new LinearLayout.LayoutParams(-1,0,1));signature="";refresh();SyncJob.schedule(this);
    }
    void buildHeader(boolean focus){
        bar.removeAllViews();search=null;
        if(searching){
            LinearLayout field=row();field.setBackground(bg(Color.WHITE,LINE,25));
            field.addView(icon(R.drawable.ic_search,"Search",()->{}));search=new EditText(this);search.setSingleLine(true);search.setHint("Search notes…");search.setTextSize(15);search.setBackgroundColor(Color.TRANSPARENT);search.setText(filter);field.addView(search,weight());
            field.addView(icon(R.drawable.ic_close,"Close search",()->{filter="";searching=false;hideKeyboard();buildHeader(false);signature="";refresh();}));
            bar.addView(field,new LinearLayout.LayoutParams(0,dp(48),1));
            search.addTextChangedListener(watch(()->{filter=search.getText().toString();signature="";refresh();}));
            if(focus){search.requestFocus();search.postDelayed(()->getSystemService(InputMethodManager.class).showSoftInput(search,InputMethodManager.SHOW_IMPLICIT),150);}
        }else{
            TextView h=tx(bin?"‹ Notes":"Jots",bin?19:24,INK);h.setTypeface(null,Typeface.BOLD);h.setLetterSpacing(-.035f);bar.addView(h,weight());
            if(bin){h.setOnClickListener(v->{bin=false;filter="";showList();});TextView t=tx("Trash",16,INK);bar.addView(t);}else bar.addView(icon(R.drawable.ic_plus,"New note",()->newNote()));
            bar.addView(icon(R.drawable.ic_search,"Search",()->{searching=true;buildHeader(true);}));
        }
        ImageButton more=icon(R.drawable.ic_menu,"Menu",()->{});more.setOnClickListener(v->menu(more));bar.addView(more);
    }
    void newNote(){try{NoteStore.N n=NoteStore.create(this);bin=false;showNote(n.id,true);}catch(Exception e){toast("Unable to save a new note");}}
    void showNote(String id,boolean edit){
        if(editor!=null&&!storeEdit())return;hideKeyboard();NoteStore.editing=edit?id:"";NoteStore.N n=NoteStore.get(this,id);if(n==null){showList();return;}open=id;editor=null;saveFailed=false;reset(Color.WHITE);
        bar=row();TextView back=tx("‹ Notes",15,INK);back.setTypeface(null,Typeface.BOLD);back.setPadding(dp(4),dp(10),dp(16),dp(10));back.setOnClickListener(v->{hideKeyboard();showList();});bar.addView(back);
        state=tx("",13,MUTED);bar.addView(state,weight());root.addView(bar,new LinearLayout.LayoutParams(-1,dp(56)));
        if(edit&&!n.isTrashed()){
            editor=new EditText(this);editor.setGravity(Gravity.TOP|Gravity.START);editor.setTextSize(16);editor.setLineSpacing(dp(6),1);editor.setBackgroundColor(Color.WHITE);editor.setPadding(dp(4),dp(8),dp(4),0);editor.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE|android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);editor.setHint("# Title\n\nStart writing…");editor.setText(n.body);root.addView(editor,new LinearLayout.LayoutParams(-1,0,1));
            editor.addTextChangedListener(watch(()->{if(!loading){storeEdit();ui.removeCallbacks(sync);ui.postDelayed(sync,1000);refresh();}}));
        }else{
            NoteStore.editing="";preview=new WebView(this);preview.setBackgroundColor(Color.WHITE);preview.getSettings().setJavaScriptEnabled(true);preview.getSettings().setAllowFileAccess(false);preview.getSettings().setAllowContentAccess(false);preview.getSettings().setBlockNetworkLoads(true);preview.getSettings().setJavaScriptCanOpenWindowsAutomatically(false);preview.getSettings().setSupportMultipleWindows(false);
            preview.setWebViewClient(new WebViewClient(){@Override public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest request){Uri u=request.getUrl();if(request.hasGesture()&&("https".equals(u.getScheme())||"http".equals(u.getScheme()))){try{startActivity(new Intent(Intent.ACTION_VIEW,u));}catch(Exception ignored){}}return true;}});
            root.addView(preview,new LinearLayout.LayoutParams(-1,0,1));previewSig="";renderPreview(n);
        }
        footer=row();pin=icon(n.isPinned()?R.drawable.ic_pin_filled:R.drawable.ic_pin,n.isPinned()?"Unpin":"Pin",()->changePin());mode=icon(editor==null?R.drawable.ic_edit:R.drawable.ic_eye,editor==null?"Edit":"Preview",()->{NoteStore.N l=NoteStore.get(this,open);if(l!=null&&!l.isTrashed()&&storeEdit())showNote(open,editor==null);});ImageButton info=icon(R.drawable.ic_info,"Note information",()->showInfo());trashIcon=icon(n.isTrashed()?R.drawable.ic_restore:R.drawable.ic_trash,n.isTrashed()?"Restore":"Move to trash",()->changeTrash());
        footer.addView(pin);footer.addView(new View(this),weight());footer.addView(mode);footer.addView(new View(this),weight());footer.addView(info);footer.addView(new View(this),weight());footer.addView(trashIcon);root.addView(footer,new LinearLayout.LayoutParams(-1,dp(48)));refresh();SyncJob.schedule(this);
        if(editor!=null){editor.requestFocus();editor.setSelection(editor.length());editor.postDelayed(()->getSystemService(InputMethodManager.class).showSoftInput(editor,InputMethodManager.SHOW_IMPLICIT),200);}
    }
    String asset(String name)throws Exception{try(InputStream in=getAssets().open(name);ByteArrayOutputStream out=new ByteArrayOutputStream()){byte[] b=new byte[4096];for(int n;(n=in.read(b))!=-1;)out.write(b,0,n);return out.toString(StandardCharsets.UTF_8.name());}}
    void renderPreview(NoteStore.N n){
        if(preview==null)return;String body=n.body;
        if(!n.legacy.isEmpty()&&!n.body.matches("(?s).*?(?m)^ {0,3}#\\s+.+"))body="# "+n.legacy+"\n\n"+body;
        if(previewSig.equals(body))return;previewSig=body;
        try{if(assetsJs==null){assetsJs=asset("preview.js");assetsCss=asset("preview.css");}
            String safe=org.json.JSONObject.quote(body).replace("<","\\u003c").replace(">","\\u003e").replace("&","\\u0026").replace("\u2028","\\u2028").replace("\u2029","\\u2029");
            String html="<!doctype html><html><head><meta charset='utf-8'><meta name='viewport' content='width=device-width,initial-scale=1'><meta http-equiv='Content-Security-Policy' content=\"default-src 'none'; style-src 'unsafe-inline'; script-src 'unsafe-inline'\"><style>"+assetsCss+"</style></head><body><article></article><script>"+assetsJs+"\nrender("+safe+");</script></body></html>";
            preview.loadDataWithBaseURL("https://jots-preview.invalid/",html,"text/html","UTF-8",null);
        }catch(Exception e){preview.loadDataWithBaseURL(null,"<pre>Preview unavailable. Tap Edit to read your original note.</pre>","text/html","UTF-8",null);}
    }
    boolean storeEdit(){if(editor==null||open.isEmpty())return true;try{NoteStore.edit(this,open,editor.getText().toString());saveFailed=false;return true;}catch(Exception e){saveFailed=true;if(state!=null)state.setText("Not saved — free storage and retry");return false;}}
    void hideKeyboard(){View v=editor!=null?editor:search;if(v!=null)getSystemService(InputMethodManager.class).hideSoftInputFromWindow(v.getWindowToken(),0);}
    TextWatcher watch(Runnable r){return new TextWatcher(){public void beforeTextChanged(CharSequence s,int a,int c,int n){}public void onTextChanged(CharSequence s,int a,int b,int n){r.run();}public void afterTextChanged(Editable e){}};}
    String status(NoteStore.N n){if(!n.notice.isEmpty())return n.notice;if(!SyncPolicy.validBody(n.body))return "Local only · note exceeds sync limit";if(n.pending())return "Saved locally · pending";if(n.version==0)return "Local draft";return "Saved";}
    void refresh(){
        if(state==null)return;
        if(!open.isEmpty()){NoteStore.N n=NoteStore.get(this,open);if(saveFailed)state.setText("Not saved — retry");else if(n!=null){
            state.setText(status(n));if(preview!=null)renderPreview(n);
            if(pin!=null){pin.setImageResource(n.isPinned()?R.drawable.ic_pin_filled:R.drawable.ic_pin);pin.setContentDescription(n.isPinned()?"Unpin":"Pin");pin.setEnabled(!n.isTrashed());}
            if(mode!=null)mode.setEnabled(!n.isTrashed());
            if(trashIcon!=null){trashIcon.setImageResource(n.isTrashed()?R.drawable.ic_restore:R.drawable.ic_trash);trashIcon.setContentDescription(n.isTrashed()?"Restore":"Move to trash");}
        }return;}
        java.util.List<NoteStore.N> notes=NoteStore.list(this);int pending=0;String q=filter.toLowerCase(Locale.ROOT);StringBuilder sig=new StringBuilder(q).append(bin);
        for(NoteStore.N n:notes){if(n.pending())pending++;sig.append(n.id).append(n.version).append(n.revision).append(n.pending()).append(n.isTrashed()).append(n.purged).append(n.isPinned()).append(n.localTime).append(n.notice);}
        if(!SyncJob.paired(this))state.setText("Connect to Jots · notes saved on device");else if(!online())state.setText("Offline"+(pending>0?" · "+pending+" pending":""));else if(SyncJob.running.get())state.setText("Syncing…");else if(pending>0)state.setText(pending+" waiting to sync");else if(!SyncJob.status.isEmpty())state.setText(SyncJob.status);else state.setText("");
        state.setVisibility(state.getText().length()==0?View.GONE:View.VISIBLE);
        if(sig.toString().equals(signature))return;signature=sig.toString();rows.removeAllViews();int shown=0;
        for(NoteStore.N n:notes){
            if(n.purged||n.isTrashed()!=bin||!q.isEmpty()&&!((n.name()+" "+n.body).toLowerCase(Locale.ROOT).contains(q)))continue;shown++;
            LinearLayout item=col();item.setPadding(dp(10),dp(14),dp(10),dp(14));TextView title=tx((n.isPinned()?"Pinned · ":"")+n.name(),16,INK);title.setTypeface(null,Typeface.BOLD);title.setMaxLines(1);title.setEllipsize(TextUtils.TruncateAt.END);item.addView(title);
            TextView sn=tx(n.snippet(),14,MUTED);sn.setMaxLines(1);sn.setEllipsize(TextUtils.TruncateAt.END);sn.setPadding(0,dp(3),0,0);item.addView(sn);
            if(!n.notice.isEmpty()){TextView notice=tx(n.notice,12,MUTED);item.addView(notice);}else if(n.pending()){TextView pendingLabel=tx("Pending sync",11,MUTED);item.addView(pendingLabel);}
            item.setOnClickListener(v->showNote(n.id,false));rows.addView(item);divider(rows);
        }
        if(shown==0){TextView t=tx(q.isEmpty()?(bin?"Trash is empty":"No notes yet. Tap + to start."):"No matching notes.",14,MUTED);t.setPadding(dp(10),dp(30),0,0);rows.addView(t);}
    }
    void changePin(){NoteStore.N n=NoteStore.get(this,open);if(n==null||n.isTrashed()||!storeEdit())return;try{NoteStore.changeMeta(this,n.id,false,!n.isPinned());SyncJob.schedule(this);refresh();}catch(Exception e){toast("Unable to save pin change");}}
    void changeTrash(){NoteStore.N n=NoteStore.get(this,open);if(n==null||!storeEdit())return;Runnable go=()->{try{NoteStore.changeMeta(this,n.id,true,!n.isTrashed());hideKeyboard();editor=null;showList();}catch(Exception e){toast("Unable to save trash change");}};if(n.isTrashed())go.run();else new AlertDialog.Builder(this).setTitle("Move note to Trash?").setMessage("You can restore it for 30 days after it syncs.").setNegativeButton("Cancel",null).setPositiveButton("Move to Trash",(d,w)->go.run()).show();}
    String time(String iso){if(iso.isEmpty())return "Not yet synced";try{return new SimpleDateFormat("d MMM yyyy, h:mm a",Locale.getDefault()).format(Date.from(java.time.Instant.parse(iso)));}catch(Exception e){return iso;}}
    void showInfo(){NoteStore.N n=NoteStore.get(this,open);if(n==null)return;new AlertDialog.Builder(this).setTitle("Note information").setMessage("Created: "+time(n.created)+"\nUpdated: "+time(n.modified)+"\n"+status(n)).setPositiveButton("Close",null).show();}
    void menu(View anchor){PopupMenu m=new PopupMenu(this,anchor);m.getMenu().add("Active notes");m.getMenu().add("Trash");m.getMenu().add("Sync now");m.getMenu().add("Connect Android");m.getMenu().add("Open Jots website");if(SyncJob.paired(this))m.getMenu().add("Disconnect on this phone");
        m.setOnMenuItemClickListener(i->{switch(i.getTitle().toString()){case "Active notes":bin=false;filter="";searching=false;showList();break;case "Trash":bin=true;filter="";searching=false;showList();break;case "Sync now":SyncJob.schedule(this);break;case "Connect Android":pairDialog();break;case "Open Jots website":website();break;case "Disconnect on this phone":new AlertDialog.Builder(this).setMessage("Stop syncing? Local notes remain on this phone.").setNegativeButton("Cancel",null).setPositiveButton("Disconnect",(d,w)->{SyncJob.disconnect(this);refresh();}).show();break;}return true;});m.show();}
    void website(){try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(Api.WEBSITE)));}catch(Exception e){toast("Open jots.classicfoo.com in your browser");}}
    void pairDialog(){LinearLayout l=col();l.setPadding(dp(20),dp(8),dp(20),dp(8));l.addView(tx("In the Jots website menu, select Connect Android app. Copy the one-time code here.",14,MUTED));EditText field=new EditText(this);field.setSingleLine(true);field.setHint("Pairing code");field.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);l.addView(field);
        new AlertDialog.Builder(this).setTitle("Connect to Jots").setView(l).setNeutralButton("Open website",(d,w)->website()).setNegativeButton("Cancel",null).setPositiveButton("Connect",(d,w)->{String code=field.getText().toString().trim().toLowerCase(Locale.ROOT);if(!code.matches("[a-f0-9]{32}")){toast("Enter the 32-character pairing code");return;}new Thread(()->{try{Credentials.save(this,Api.pair(code));runOnUiThread(()->{toast("Connected");SyncJob.schedule(this);refresh();});}catch(Exception e){runOnUiThread(()->toast("Pairing failed. Check internet and use a fresh code."));}},"jots-pair").start();}).show();}
    void toast(String s){Toast.makeText(this,s,Toast.LENGTH_SHORT).show();}
    @Override public void onBackPressed(){if(!open.isEmpty()){hideKeyboard();showList();}else if(searching){searching=false;filter="";showList();}else if(bin){bin=false;showList();}else super.onBackPressed();}
}
