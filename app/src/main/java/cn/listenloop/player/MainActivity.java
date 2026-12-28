package cn.listenloop.player;

import android.app.*;
import android.os.*;
import android.content.*;
import android.database.Cursor;
import android.media.*;
import android.net.Uri;
import android.provider.OpenableColumns;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.*;
import android.widget.*;
import org.json.*;
import java.util.Locale;

public class MainActivity extends Activity {
    private PlaybackService engine;
    private boolean bound, dragging, visible;
    private TextView name, clock, loopInfo, speedText, sleepText;
    private Button play, aButton, bButton;
    private SeekBar progress;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private android.content.SharedPreferences prefs;
    private final ServiceConnection connection=new ServiceConnection(){
        public void onServiceConnected(ComponentName n,IBinder binder){engine=((PlaybackService.LocalBinder)binder).getService();bound=true;buildUI();markers();handler.removeCallbacks(tick);if(visible)handler.post(tick);}
        public void onServiceDisconnected(ComponentName n){bound=false;engine=null;handler.removeCallbacks(tick);}
    };
    private final Runnable tick=new Runnable(){public void run(){
        if(engine==null)return;
        name.setText(engine.title);
        if(engine.ready){int p=engine.player.getCurrentPosition();if(!dragging)progress.setProgress(p);progress.setMax(engine.player.getDuration());clock.setText(time(p)+"  /  "+time(engine.player.getDuration()));play.setText(engine.player.isPlaying()?"暂停":"播放");}
        loopInfo.setText(engine.a>=0 && engine.b>engine.a?"AB 循环中 · 已重复 "+engine.loops+" 次":engine.a>=0?"已设置 A 点，请在后面设置 B 点":"自由播放 · 随时标记 A、B");
        sleepText.setText(engine.sleepAt>0?"停止倒计时 · "+Math.max(1,(engine.sleepAt-SystemClock.elapsedRealtime())/60000+1)+" 分钟":"定时停止 · 未开启");
        handler.postDelayed(this,150);
    }};
    public void onCreate(Bundle state){
        super.onCreate(state);prefs=getSharedPreferences("listen",MODE_PRIVATE);
        TextView loading=new TextView(this);loading.setText("正在连接播放器…");setContentView(loading);
        bindService(new Intent(this,PlaybackService.class),connection,BIND_AUTO_CREATE);
    }
    private int dp(int n){return (int)(getResources().getDisplayMetrics().density*n+.5f);}
    private TextView text(String s,int size,int color){TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);t.setPadding(0,dp(8),0,dp(8));return t;}
    private LinearLayout column(){LinearLayout l=new LinearLayout(this);l.setOrientation(1);return l;}
    private void card(LinearLayout root,LinearLayout l){GradientDrawable bg=new GradientDrawable();bg.setColor(Color.WHITE);bg.setCornerRadius(dp(20));l.setBackground(bg);l.setPadding(dp(18),dp(14),dp(18),dp(14));LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.setMargins(0,dp(14),0,0);root.addView(l,lp);}
    private Button button(LinearLayout l,String label,Runnable action){Button v=new Button(this);v.setText(label);v.setTextColor(Color.rgb(21,107,90));v.setAllCaps(false);v.setMinHeight(dp(48));v.setOnClickListener(w->action.run());if(l.getOrientation()==0)l.addView(v,new LinearLayout.LayoutParams(0,-2,1));else l.addView(v,new LinearLayout.LayoutParams(-1,-2));return v;}
    private LinearLayout row(LinearLayout l){LinearLayout r=new LinearLayout(this);r.setOrientation(0);l.addView(r,new LinearLayout.LayoutParams(-1,-2));return r;}
    private void buildUI(){
        getWindow().setStatusBarColor(Color.rgb(244,247,241));getWindow().setNavigationBarColor(Color.rgb(244,247,241));getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR);
        ScrollView scroll=new ScrollView(this);LinearLayout root=column();root.setPadding(dp(20),dp(24),dp(20),dp(30));root.setBackgroundColor(Color.rgb(244,247,241));scroll.addView(root);setContentView(scroll);
        if(Build.VERSION.SDK_INT>=35) root.setOnApplyWindowInsetsListener((v,insets)->{v.setPadding(dp(20),insets.getSystemWindowInsetTop()+dp(12),dp(20),insets.getSystemWindowInsetBottom()+dp(20));return insets;});
        TextView brand=text("听习  MP3Player",28,Color.rgb(21,107,90));brand.setTypeface(null,Typeface.BOLD);root.addView(brand);root.addView(text("每天一小段，听懂每一句。",15,Color.DKGRAY));
        button(root,"＋  打开本地音频",()->showFileSources());
        LinearLayout c=column();card(root,c);c.addView(text("正在精听  /  LOCAL AUDIO",12,Color.GRAY));name=text(engine.title,21,Color.rgb(28,48,41));name.setTypeface(null,Typeface.BOLD);c.addView(name);
        clock=text("00:00  /  00:00",14,Color.GRAY);c.addView(clock);progress=new SeekBar(this);c.addView(progress);progress.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onStartTrackingTouch(SeekBar s){dragging=true;}public void onStopTrackingTouch(SeekBar s){if(engine.ready) seek(s.getProgress());dragging=false;}public void onProgressChanged(SeekBar s,int p,boolean user){if(user && engine.ready)clock.setText(time(p)+"  /  "+time(engine.player.getDuration()));}});
        LinearLayout controls=row(c);button(controls,"−5 秒",()->jump(-5000));play=button(controls,"播放",()->toggle());button(controls,"＋5 秒",()->jump(5000));
        LinearLayout ab=column();card(root,ab);ab.addView(text("01  /  AB 片段循环",18,Color.rgb(28,48,41)));loopInfo=text("自由播放 · 随时标记 A、B",14,Color.GRAY);ab.addView(loopInfo);LinearLayout markers=row(ab);
        aButton=button(markers,"设置 A",()->{if(!check())return;int p=engine.player.getCurrentPosition();engine.a=p;if(engine.b<=engine.a)engine.b=-1;engine.loops=0;markers();});
        bButton=button(markers,"设置 B",()->{if(!check())return;int p=engine.player.getCurrentPosition();if(engine.a<0 || p-engine.a<300){toast("先设置 A，B 至少在 A 后 0.3 秒");return;}engine.b=p;engine.loops=0;seek(engine.a);markers();});
        LinearLayout clear=row(ab);button(clear,"清除 A",()->{engine.a=-1;engine.loops=0;markers();});button(clear,"清除 B",()->{engine.b=-1;engine.loops=0;markers();});button(ab,"取消全部循环点",()->{engine.a=engine.b=-1;engine.loops=0;markers();});
        LinearLayout rate=column();card(root,rate);rate.addView(text("02  /  调整听力节奏",18,Color.rgb(28,48,41)));speedText=text("",16,Color.DKGRAY);rate.addView(speedText);SeekBar speeds=new SeekBar(this);speeds.setMax(7);speeds.setProgress(Math.round(engine.speed*4)-1);rate.addView(speeds);speedLabel();speeds.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onStartTrackingTouch(SeekBar s){}public void onStopTrackingTouch(SeekBar s){}public void onProgressChanged(SeekBar s,int p,boolean user){engine.speed=(p+1)*.25f;applySpeed();speedLabel();prefs.edit().putFloat("engine.speed",engine.speed).apply();}});
        for(int group=0;group<2;group++){LinearLayout presets=row(rate);for(int slot=0;slot<4;slot++){final int index=group*4+slot;button(presets,speedName((index+1)*.25f),()->speeds.setProgress(index));}}
        LinearLayout extras=column();card(root,extras);extras.addView(text("03  /  学习工具",18,Color.rgb(28,48,41)));LinearLayout book=row(extras);button(book,"添加书签",()->bookmark());button(book,"我的书签",()->showBookmarks());sleepText=text("定时停止 · 未开启",14,Color.GRAY);extras.addView(sleepText);button(extras,"设置定时停止",()->new AlertDialog.Builder(this).setTitle("定时停止").setItems(new String[]{"关闭","5 分钟","15 分钟","30 分钟","60 分钟"},(d,w)->{int[] m={0,5,15,30,60};engine.sleepAt=w==0?0:SystemClock.elapsedRealtime()+m[w]*60000L;}).show());
        root.addView(text("离线使用 · 无广告 · 无需账号\n自动记住每个文件的进度。支持后台和锁屏持续播放。\nAB 循环受文件编码影响，边界可能有少量延迟。",12,Color.GRAY));
    }
    private String speedName(float value){return new String[]{"0.25x","0.5x","0.75x","1.0x","1.25x","1.5x","1.75x","2.0x"}[Math.max(0,Math.min(7,Math.round(value*4)-1))];}
    private void speedLabel(){speedText.setText(speedName(engine.speed)+"  ·  8 档语速，保持音调");}
    private void markers(){aButton.setText(engine.a<0?"设置 A":"A  "+time(engine.a));bButton.setText(engine.b<0?"设置 B":"B  "+time(engine.b));}
    private boolean check(){if(!engine.ready)toast("请先打开可播放的本地音频");return engine.ready;}
    private void toast(String s){Toast.makeText(this,s,Toast.LENGTH_SHORT).show();}
    private String key(String kind){return kind+":"+engine.current.toString();}
    private void open(Uri uri,String label){engine.open(uri,label);name.setText(label);markers();}
    private void applySpeed(){engine.applySpeed();}
    private void toggle(){engine.toggle();}
    private void seek(int p){engine.seek(p);}
    private void jump(int n){if(check())engine.seek(engine.player.getCurrentPosition()+n);}
    private String time(int ms){int sec=Math.max(0,ms)/1000;return String.format(Locale.US,"%02d:%02d",sec/60,sec%60);}
    private JSONArray books(){try{return new JSONArray(prefs.getString(key("bookmarks"),"[]"));}catch(Exception e){return new JSONArray();}}
    private void bookmark(){if(!check())return;final int pos=engine.player.getCurrentPosition();EditText input=new EditText(this);input.setSingleLine();input.setHint("例如：这句话再听一遍");new AlertDialog.Builder(this).setTitle("书签 · "+time(pos)).setView(input).setPositiveButton("保存",(d,w)->{try{JSONArray list=books();JSONObject entry=new JSONObject();entry.put("pos",pos);entry.put("label",input.getText().toString().trim());list.put(entry);prefs.edit().putString(key("bookmarks"),list.toString()).apply();toast("书签已保存");}catch(Exception e){toast("保存失败");}}).setNegativeButton("取消",null).show();}
    private void showBookmarks(){if(!check())return;JSONArray list=books();if(list.length()==0){toast("当前文件还没有书签");return;}String[] labels=new String[list.length()];for(int i=0;i<labels.length;i++){JSONObject j=list.optJSONObject(i);labels[i]=time(j.optInt("pos"))+"  "+j.optString("label");}new AlertDialog.Builder(this).setTitle("当前文件的书签").setItems(labels,(d,w)->{engine.a=engine.b=-1;markers();seek(list.optJSONObject(w).optInt("pos"));}).setNeutralButton("清空书签",(d,w)->new AlertDialog.Builder(this).setMessage("清空当前文件的全部书签？").setPositiveButton("清空",(dd,ww)->prefs.edit().remove(key("bookmarks")).apply()).setNegativeButton("取消",null).show()).setNegativeButton("关闭",null).show();}
    protected void onActivityResult(int req,int result,Intent data){super.onActivityResult(req,result,data);if(req==10 && result==RESULT_OK && data!=null && data.getData()!=null){Uri uri=data.getData();try{getContentResolver().takePersistableUriPermission(uri,data.getFlags()&Intent.FLAG_GRANT_READ_URI_PERMISSION);}catch(Exception ignored){}String label="本地音频";try(Cursor c=getContentResolver().query(uri,null,null,null,null)){if(c!=null && c.moveToFirst()){int col=c.getColumnIndex(OpenableColumns.DISPLAY_NAME);if(col>=0)label=c.getString(col);}}catch(Exception ignored){}open(uri,label);}}
    private void showFileSources(){
        String device=null;
        try{device=android.provider.Settings.Global.getString(getContentResolver(),"device_name");}catch(SecurityException ignored){}
        if(device==null || device.trim().isEmpty())device=Build.MODEL;
        new AlertDialog.Builder(this).setTitle("打开本地音频").setItems(new String[]{"本机存储（"+device+"）","下载文件夹","其他位置 / 系统文件选择器"},(d,w)->pickFile(w)).setNegativeButton("取消",null).show();
    }
    private void pickFile(int source){
        Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.setType("audio/*");i.addCategory(Intent.CATEGORY_OPENABLE);
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        if(source<2 && Build.VERSION.SDK_INT>=26)i.putExtra("android.provider.extra.INITIAL_URI",android.provider.DocumentsContract.buildDocumentUri("com.android.externalstorage.documents",source==0?"primary:":"primary:Download"));
        i.putExtra(Intent.EXTRA_LOCAL_ONLY,true);
        try{startActivityForResult(i,10);}catch(ActivityNotFoundException e){toast("此设备未提供系统文件选择器");}
    }
    protected void onResume(){super.onResume();visible=true;if(engine!=null){handler.removeCallbacks(tick);handler.post(tick);}}
    protected void onPause(){visible=false;handler.removeCallbacks(tick);if(engine!=null)engine.save();super.onPause();}
    protected void onDestroy(){handler.removeCallbacksAndMessages(null);if(bound)unbindService(connection);super.onDestroy();}
}
