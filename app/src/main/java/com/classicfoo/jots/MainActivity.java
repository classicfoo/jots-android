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
import android.widget.*;
import java.util.*;
import java.text.SimpleDateFormat;
public class MainActivity extends Activity {
    static final int INK=0xff252525,MUTED=0xff737373,LINE=0xffe5e5e5;
    final Handler ui=new Handler(Looper.getMainLooper());LinearLayout root,rows;TextView state;
    EditText search,editor;String open="",signature="";boolean loading=false,saveFailed=false;
    final Runnable sync=()->SyncJob.schedule(this);
    final Runnable tick=new Runnable(){public void run(){refresh();ui.postDelayed(this,1200);}};
    int dp(float n){return Math.round(n*getResources().getDisplayMetrics().density);}
    TextView tx(String s,int px,int color){TextView t=new TextView(this);t.setText(s);t.setTextSize(px);t.setTextColor(color);return t;}
    LinearLayout col(){LinearLayout l=new LinearLayout(this);l.setOrientation(1);return l;}
    LinearLayout row(){LinearLayout l=new LinearLayout(this);l.setOrientation(0);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
    LinearLayout.LayoutParams weight(){return new LinearLayout.LayoutParams(0,-2,1);}
    GradientDrawable bg(int color,int stroke,int radius){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));if(stroke!=0)d.setStroke(dp(1),stroke);return d;}
    TextView action(String text,String desc,Runnable event){TextView t=tx(text,24,INK);t.setGravity(Gravity.CENTER);t.setMinHeight(dp(48));t.setMinWidth(dp(48));t.setContentDescription(desc);t.setOnClickListener(v->event.run());return t;}
    void divider(LinearLayout l){View v=new View(this);v.setBackgroundColor(LINE);l.addView(v,new LinearLayout.LayoutParams(-1,dp(1)));}
    void reset(){root=col();root.setBackgroundColor(Color.WHITE);root.setPadding(dp(16),dp(8),dp(16),dp(8));root.setOnApplyWindowInsetsListener((v,i)->{int top=i.getSystemWindowInsetTop(),bottom=i.getSystemWindowInsetBottom();v.setPadding(dp(16),dp(8)+top,dp(16),dp(8)+bottom);return i;});setContentView(root);}
    @Override public void onCreate(Bundle b){super.onCreate(b);String saved=b==null?"":b.getString("open","");if(!saved.isEmpty()&&NoteStore.get(this,saved)!=null)showNote(saved,false);else showList();SyncJob.schedule(this);}
    @Override public void onResume(){super.onResume();ui.removeCallbacks(tick);ui.post(tick);SyncJob.schedule(this);}
    @Override public void onPause(){super.onPause();ui.removeCallbacks(tick);storeEdit();SyncJob.schedule(this);}
    @Override protected void onSaveInstanceState(Bundle b){storeEdit();b.putString("open",open);super.onSaveInstanceState(b);}
    @Override protected void onDestroy(){if(open.equals(NoteStore.editing))NoteStore.editing="";ui.removeCallbacks(tick);super.onDestroy();}
    boolean online(){ConnectivityManager cm=getSystemService(ConnectivityManager.class);Network n=cm.getActiveNetwork();NetworkCapabilities c=n==null?null:cm.getNetworkCapabilities(n);return c!=null&&c.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED);}
    void showList(){if(!open.isEmpty()&&!storeEdit())return;NoteStore.editing="";open="";editor=null;reset();
        LinearLayout bar=row();TextView h=tx("Jots",30,INK);h.setTypeface(null,Typeface.BOLD);bar.addView(h,weight());bar.addView(action("+","New note",()->newNote()));TextView more=action("⋮","Menu",()->{});more.setOnClickListener(v->menu(more));bar.addView(more);root.addView(bar);
        search=new EditText(this);search.setSingleLine(true);search.setHint("Search notes");search.setTextSize(15);search.setPadding(dp(12),dp(10),dp(12),dp(10));search.setBackground(bg(0xfff4f4f4,0,9));root.addView(search,new LinearLayout.LayoutParams(-1,dp(46)));
        search.addTextChangedListener(watch(()->{signature="";refresh();}));
        state=tx("",12,MUTED);state.setPadding(0,dp(10),0,dp(8));state.setOnClickListener(v->{if(!SyncJob.paired(this))pairDialog();else SyncJob.schedule(this);});root.addView(state);
        ScrollView sv=new ScrollView(this);rows=col();sv.addView(rows);root.addView(sv,new LinearLayout.LayoutParams(-1,0,1));signature="";refresh();SyncJob.schedule(this);
    }
    void newNote(){try{NoteStore.N n=NoteStore.create(this);showNote(n.id,true);}catch(Exception e){toast("Unable to save a new note");}}
    void showNote(String id,boolean focus){
        NoteStore.editing=id;NoteStore.N n=NoteStore.get(this,id);if(n==null||n.trashed){showList();return;}open=id;saveFailed=false;reset();LinearLayout bar=row();
        bar.addView(action("‹","Back to notes",()->{hideKeyboard();showList();}));
        state=tx("",13,MUTED);bar.addView(state,weight());bar.addView(action("✓","Save and return",()->{hideKeyboard();showList();}));root.addView(bar);divider(root);
        editor=new EditText(this);editor.setGravity(Gravity.TOP|Gravity.START);editor.setTextSize(17);editor.setBackgroundColor(Color.WHITE);editor.setPadding(0,dp(14),0,0);editor.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE|android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);editor.setHint("# Title\n\nStart writing…");editor.setText(n.body);root.addView(editor,new LinearLayout.LayoutParams(-1,0,1));
        editor.addTextChangedListener(watch(()->{if(!loading){storeEdit();ui.removeCallbacks(sync);ui.postDelayed(sync,1000);refresh();}}));refresh();
        if(focus){editor.requestFocus();editor.postDelayed(()->getSystemService(InputMethodManager.class).showSoftInput(editor,InputMethodManager.SHOW_IMPLICIT),200);}
    }
    boolean storeEdit(){if(editor==null||open.isEmpty())return true;try{NoteStore.edit(this,open,editor.getText().toString());saveFailed=false;return true;}catch(Exception e){saveFailed=true;if(state!=null)state.setText("Not saved — free storage and retry");return false;}}
    void hideKeyboard(){if(editor!=null)getSystemService(InputMethodManager.class).hideSoftInputFromWindow(editor.getWindowToken(),0);}
    TextWatcher watch(Runnable r){return new TextWatcher(){public void beforeTextChanged(CharSequence s,int a,int c,int n){}public void onTextChanged(CharSequence s,int a,int b,int n){r.run();}public void afterTextChanged(Editable e){}};}
    String status(NoteStore.N n){if(!SyncPolicy.validBody(n.body))return "Local only · note exceeds sync limit";if(n.dirty)return "Saved locally · waiting to sync";if(n.version==0)return "Local draft";return "Synced";}
    void refresh(){
        if(state==null)return;
        if(!open.isEmpty()){NoteStore.N n=NoteStore.get(this,open);if(saveFailed)state.setText("Not saved — retry");else if(n!=null)state.setText(status(n));return;}
        java.util.List<NoteStore.N> notes=NoteStore.list(this);int dirty=0;String q=search==null?"":search.getText().toString().toLowerCase(Locale.ROOT);StringBuilder sig=new StringBuilder(q);
        for(NoteStore.N n:notes){if(n.dirty&&!n.trashed)dirty++;sig.append(n.id).append(n.version).append(n.revision).append(n.dirty).append(n.trashed).append(n.localTime);}
        if(!SyncJob.paired(this))state.setText("Connect to Jots · notes saved on device");
        else if(!online())state.setText("Offline · "+dirty+" waiting to sync");
        else if(SyncJob.running.get())state.setText("Syncing…");
        else if(dirty>0)state.setText(dirty+" waiting to sync");
        else if(!SyncJob.status.isEmpty())state.setText(SyncJob.status);
        else state.setText("Synced with Jots");
        if(sig.toString().equals(signature))return;signature=sig.toString();rows.removeAllViews();int shown=0;
        for(NoteStore.N n:notes){
            if(n.trashed||!q.isEmpty()&&!((n.name()+" "+n.body).toLowerCase(Locale.ROOT).contains(q)))continue;shown++;
            LinearLayout item=col();item.setPadding(0,dp(14),0,dp(14));
            LinearLayout top=row();TextView title=tx((n.pinned?"• ":"")+n.name(),17,INK);title.setTypeface(null,Typeface.BOLD);title.setMaxLines(2);top.addView(title,weight());if(n.dirty){TextView indicator=tx("○",16,MUTED);indicator.setContentDescription("Waiting to sync");top.addView(indicator);}item.addView(top);
            TextView sn=tx(n.snippet(),14,MUTED);sn.setMaxLines(2);sn.setEllipsize(TextUtils.TruncateAt.END);item.addView(sn);
            TextView time=tx(new SimpleDateFormat("d MMM · h:mm a",Locale.getDefault()).format(new Date(n.localTime))+(n.dirty?" · Pending":""),12,MUTED);time.setPadding(0,dp(6),0,0);item.addView(time);
            item.setOnClickListener(v->showNote(n.id,false));rows.addView(item);divider(rows);
        }
        if(shown==0){TextView t=tx(q.isEmpty()?"No notes yet. Tap + to start.":"No matching notes.",14,MUTED);t.setPadding(0,dp(30),0,0);rows.addView(t);}
    }
    void menu(View anchor){PopupMenu m=new PopupMenu(this,anchor);m.getMenu().add("Sync now");m.getMenu().add("Connect Android");m.getMenu().add("Open Jots website");if(SyncJob.paired(this))m.getMenu().add("Disconnect on this phone");
        m.setOnMenuItemClickListener(i->{switch(i.getTitle().toString()){case "Sync now":SyncJob.schedule(this);break;case "Connect Android":pairDialog();break;case "Open Jots website":website();break;case "Disconnect on this phone":new AlertDialog.Builder(this).setMessage("Stop syncing? Local notes remain on this phone.").setNegativeButton("Cancel",null).setPositiveButton("Disconnect",(d,w)->{SyncJob.disconnect(this);refresh();}).show();break;}return true;});m.show();}
    void website(){try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(Api.WEBSITE)));}catch(Exception e){toast("Open jots.classicfoo.com in your browser");}}
    void pairDialog(){LinearLayout l=col();l.setPadding(dp(20),dp(8),dp(20),dp(8));l.addView(tx("In the Jots website menu, select Connect Android app. Copy the one-time code here.",14,MUTED));EditText field=new EditText(this);field.setSingleLine(true);field.setHint("Pairing code");field.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);l.addView(field);
        new AlertDialog.Builder(this).setTitle("Connect to Jots").setView(l).setNeutralButton("Open website",(d,w)->website()).setNegativeButton("Cancel",null).setPositiveButton("Connect",(d,w)->{String code=field.getText().toString().trim().toLowerCase(Locale.ROOT);if(!code.matches("[a-f0-9]{32}")){toast("Enter the 32-character pairing code");return;}new Thread(()->{try{Credentials.save(this,Api.pair(code));runOnUiThread(()->{toast("Connected");SyncJob.schedule(this);refresh();});}catch(Exception e){runOnUiThread(()->toast("Pairing failed. Check internet and use a fresh code."));}},"jots-pair").start();}).show();
    }
    void toast(String s){Toast.makeText(this,s,Toast.LENGTH_SHORT).show();}
    @Override public void onBackPressed(){if(!open.isEmpty()){hideKeyboard();showList();}else super.onBackPressed();}
}
