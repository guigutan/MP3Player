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
    private MediaPlayer player;
    private boolean ready, dragging, seeking, resumed;
    private Uri current;
    private String title = "选择你的第一段英语";
    private int a=-1, b=-1, loops=0;
    private float speed=1f;
    private long sleepAt;
    private TextView name, clock, loopInfo, speedText, sleepText;
    private Button play, aButton, bButton;
    private SeekBar progress;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private android.content.SharedPreferences prefs;
    private AudioManager audio;
    private AudioFocusRequest focusRequest;
    private final AudioManager.OnAudioFocusChangeListener focusListener = change -> { if(change<0) pause(); };
    private final BroadcastReceiver noisy=new BroadcastReceiver(){ public void onReceive(Context c,Intent i){pause();}};
    private final Runnable tick=new Runnable(){public void run(){
        if(ready){
            int p=player.getCurrentPosition();
            if(player.isPlaying() && a>=0 && b>a && p>=b && !seeking){seek(a); loops++;}
            if(sleepAt>0 && SystemClock.elapsedRealtime()>=sleepAt){pause();sleepAt=0;}
            if(!dragging) progress.setProgress(p);
            clock.setText(time(p)+"  /  "+time(player.getDuration()));
            loopInfo.setText(a>=0 && b>a ? "AB 循环中 · 已重复 "+loops+" 次" : a>=0 ? "已设置 A 点，请在后面设置 B 点" : "自由播放 · 随时标记 A、B");
            play.setText(player.isPlaying()?"暂停":"播放");
        }
        sleepText.setText(sleepAt>0?"停止倒计时 · "+((sleepAt-SystemClock.elapsedRealtime())/60000+1)+" 分钟":"定时停止 · 未开启");
        handler.postDelayed(this,40);
    }};
    public void onCreate(Bundle state){
        super.onCreate(state); prefs=getSharedPreferences("listen",MODE_PRIVATE);audio=(AudioManager)getSystemService(AUDIO_SERVICE);
        speed=prefs.getFloat("speed",1f); buildUI();
        String last=prefs.getString("last",null);
        if(last!=null) open(Uri.parse(last),prefs.getString("title","本地音频"));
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
        TextView brand=text("听习  ListenLoop",28,Color.rgb(21,107,90));brand.setTypeface(null,Typeface.BOLD);root.addView(brand);root.addView(text("每天一小段，听懂每一句。",15,Color.DKGRAY));
        button(root,"＋  打开本地音频",()->{Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.setType("audio/*");i.addCategory(Intent.CATEGORY_OPENABLE);i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);startActivityForResult(i,10);});
        LinearLayout c=column();card(root,c);c.addView(text("正在精听  /  LOCAL AUDIO",12,Color.GRAY));name=text(title,21,Color.rgb(28,48,41));name.setTypeface(null,Typeface.BOLD);c.addView(name);
        clock=text("00:00  /  00:00",14,Color.GRAY);c.addView(clock);progress=new SeekBar(this);c.addView(progress);progress.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onStartTrackingTouch(SeekBar s){dragging=true;}public void onStopTrackingTouch(SeekBar s){if(ready) seek(s.getProgress());dragging=false;}public void onProgressChanged(SeekBar s,int p,boolean user){if(user && ready)clock.setText(time(p)+"  /  "+time(player.getDuration()));}});
        LinearLayout controls=row(c);button(controls,"−5 秒",()->jump(-5000));play=button(controls,"播放",()->toggle());button(controls,"＋5 秒",()->jump(5000));
        LinearLayout ab=column();card(root,ab);ab.addView(text("01  /  AB 片段循环",18,Color.rgb(28,48,41)));loopInfo=text("自由播放 · 随时标记 A、B",14,Color.GRAY);ab.addView(loopInfo);LinearLayout markers=row(ab);
        aButton=button(markers,"设置 A",()->{if(!check())return;int p=player.getCurrentPosition();a=p;if(b<=a)b=-1;loops=0;markers();});
        bButton=button(markers,"设置 B",()->{if(!check())return;int p=player.getCurrentPosition();if(a<0 || p-a<300){toast("先设置 A，B 至少在 A 后 0.3 秒");return;}b=p;loops=0;seek(a);markers();});
        LinearLayout clear=row(ab);button(clear,"清除 A",()->{a=-1;loops=0;markers();});button(clear,"清除 B",()->{b=-1;loops=0;markers();});button(ab,"取消全部循环点",()->{a=b=-1;loops=0;markers();});
        LinearLayout rate=column();card(root,rate);rate.addView(text("02  /  调整听力节奏",18,Color.rgb(28,48,41)));speedText=text("",16,Color.DKGRAY);rate.addView(speedText);SeekBar speeds=new SeekBar(this);speeds.setMax(30);speeds.setProgress(Math.round((speed-.5f)*20));rate.addView(speeds);speedLabel();speeds.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onStartTrackingTouch(SeekBar s){}public void onStopTrackingTouch(SeekBar s){}public void onProgressChanged(SeekBar s,int p,boolean user){speed=.5f+p*.05f;applySpeed();speedLabel();prefs.edit().putFloat("speed",speed).apply();}});
        LinearLayout presets=row(rate);for(float f:new float[]{.75f,1f,1.25f,1.5f})button(presets,f+"×",()->speeds.setProgress(Math.round((f-.5f)*20)));
        LinearLayout extras=column();card(root,extras);extras.addView(text("03  /  学习工具",18,Color.rgb(28,48,41)));LinearLayout book=row(extras);button(book,"添加书签",()->bookmark());button(book,"我的书签",()->showBookmarks());sleepText=text("定时停止 · 未开启",14,Color.GRAY);extras.addView(sleepText);button(extras,"设置定时停止",()->new AlertDialog.Builder(this).setTitle("定时停止").setItems(new String[]{"关闭","5 分钟","15 分钟","30 分钟","60 分钟"},(d,w)->{int[] m={0,5,15,30,60};sleepAt=w==0?0:SystemClock.elapsedRealtime()+m[w]*60000L;}).show());
        root.addView(text("离线使用 · 无广告 · 无需账号\n自动记住每个文件的进度。切到后台或锁屏时暂停。\nAB 循环受文件编码影响，边界可能有少量延迟。",12,Color.GRAY));
    }
    private void speedLabel(){speedText.setText(String.format(Locale.US,"%.2f×  ·  0.50–2.00 倍，保持音调",speed));}
    private void markers(){aButton.setText(a<0?"设置 A":"A  "+time(a));bButton.setText(b<0?"设置 B":"B  "+time(b));}
    private boolean check(){if(!ready)toast("请先打开可播放的本地音频");return ready;}
    private void toast(String s){Toast.makeText(this,s,Toast.LENGTH_SHORT).show();}
    private String key(String kind){return kind+":"+current.toString();}
    private void save(){if(ready && current!=null)prefs.edit().putInt(key("position"),player.getCurrentPosition()).apply();}
    private void open(Uri uri,String label){
        save();ready=false;if(player!=null)player.release();current=uri;title=label;name.setText(title);a=b=-1;loops=0;markers();player=new MediaPlayer();MediaPlayer opening=player;
        try{player.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build());player.setDataSource(this,uri);
            player.setOnPreparedListener(p->{if(player!=opening)return;ready=true;progress.setMax(p.getDuration());seek(Math.min(prefs.getInt(key("position"),0),Math.max(0,p.getDuration()-1)));applySpeed();prefs.edit().putString("last",uri.toString()).putString("title",label).apply();});
            player.setOnSeekCompleteListener(p->seeking=false);
            player.setOnCompletionListener(p->{if(a>=0 && b>a){seek(a);loops++;if(resumed)start();}else{play.setText("播放");save();}});
            player.setOnErrorListener((p,w,e)->{ready=false;play.setText("播放");toast("无法播放：请重新选择文件，确认文件存在且格式受支持");return true;});player.prepareAsync();
        }catch(Exception e){ready=false;toast("无法读取文件，请重新选择本地音频");}
    }
    private void applySpeed(){if(!ready)return;boolean playing=player.isPlaying();try{player.setPlaybackParams(new PlaybackParams().setPitch(1f).setSpeed(speed));if(!playing)player.pause();}catch(Exception e){toast("此文件或设备不支持该语速");}}
    private void start(){
        if(!check())return;
        int result;
        if(Build.VERSION.SDK_INT>=26){focusRequest=new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN).setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).build()).setOnAudioFocusChangeListener(focusListener).build();result=audio.requestAudioFocus(focusRequest);}else result=audio.requestAudioFocus(focusListener,AudioManager.STREAM_MUSIC,AudioManager.AUDIOFOCUS_GAIN);
        if(result!=AudioManager.AUDIOFOCUS_REQUEST_GRANTED){toast("暂时无法获取音频焦点，请稍后再试");return;}
        int p=player.getCurrentPosition();if(a>=0 && b>a && (p<a || p>=b))seek(a);else if(p>=player.getDuration()-50)seek(0);player.start();applySpeed();
    }
    private void pause(){if(ready && player.isPlaying())player.pause();save();if(play!=null)play.setText("播放");if(audio!=null){if(Build.VERSION.SDK_INT>=26 && focusRequest!=null)audio.abandonAudioFocusRequest(focusRequest);else audio.abandonAudioFocus(focusListener);}}
    private void toggle(){if(!check())return;if(player.isPlaying())pause();else start();}
    private void seek(int p){if(!ready)return;seeking=true;int target=Math.max(0,Math.min(p,player.getDuration()));if(Build.VERSION.SDK_INT>=26)player.seekTo(target,MediaPlayer.SEEK_CLOSEST);else player.seekTo(target);}
    private void jump(int n){if(check())seek(player.getCurrentPosition()+n);}
    private String time(int ms){int sec=Math.max(0,ms)/1000;return String.format(Locale.US,"%02d:%02d",sec/60,sec%60);}
    private JSONArray books(){try{return new JSONArray(prefs.getString(key("bookmarks"),"[]"));}catch(Exception e){return new JSONArray();}}
    private void bookmark(){if(!check())return;final int pos=player.getCurrentPosition();EditText input=new EditText(this);input.setSingleLine();input.setHint("例如：这句话再听一遍");new AlertDialog.Builder(this).setTitle("书签 · "+time(pos)).setView(input).setPositiveButton("保存",(d,w)->{try{JSONArray list=books();JSONObject entry=new JSONObject();entry.put("pos",pos);entry.put("label",input.getText().toString().trim());list.put(entry);prefs.edit().putString(key("bookmarks"),list.toString()).apply();toast("书签已保存");}catch(Exception e){toast("保存失败");}}).setNegativeButton("取消",null).show();}
    private void showBookmarks(){if(!check())return;JSONArray list=books();if(list.length()==0){toast("当前文件还没有书签");return;}String[] labels=new String[list.length()];for(int i=0;i<labels.length;i++){JSONObject j=list.optJSONObject(i);labels[i]=time(j.optInt("pos"))+"  "+j.optString("label");}new AlertDialog.Builder(this).setTitle("当前文件的书签").setItems(labels,(d,w)->{a=b=-1;markers();seek(list.optJSONObject(w).optInt("pos"));}).setNeutralButton("清空书签",(d,w)->new AlertDialog.Builder(this).setMessage("清空当前文件的全部书签？").setPositiveButton("清空",(dd,ww)->prefs.edit().remove(key("bookmarks")).apply()).setNegativeButton("取消",null).show()).setNegativeButton("关闭",null).show();}
    protected void onActivityResult(int req,int result,Intent data){super.onActivityResult(req,result,data);if(req==10 && result==RESULT_OK && data!=null && data.getData()!=null){Uri uri=data.getData();try{getContentResolver().takePersistableUriPermission(uri,data.getFlags()&Intent.FLAG_GRANT_READ_URI_PERMISSION);}catch(Exception ignored){}String label="本地音频";try(Cursor c=getContentResolver().query(uri,null,null,null,null)){if(c!=null && c.moveToFirst()){int col=c.getColumnIndex(OpenableColumns.DISPLAY_NAME);if(col>=0)label=c.getString(col);}}catch(Exception ignored){}open(uri,label);}}
    protected void onResume(){super.onResume();resumed=true;IntentFilter f=new IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY);if(Build.VERSION.SDK_INT>=33)registerReceiver(noisy,f,4);else registerReceiver(noisy,f);handler.post(tick);}
    protected void onPause(){resumed=false;pause();handler.removeCallbacks(tick);unregisterReceiver(noisy);super.onPause();}
    protected void onDestroy(){handler.removeCallbacksAndMessages(null);if(player!=null)player.release();super.onDestroy();}
}
