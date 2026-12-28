package cn.listenloop.player;
import android.app.*;
import android.os.*;
import android.content.*;
import android.media.*;
import android.media.session.*;
import android.net.Uri;
import android.widget.Toast;
import java.util.Locale;

public class PlaybackService extends Service {
    public MediaPlayer player;
    public boolean ready,seeking;
    public Uri current;
    public String title="选择你的第一段英语";
    public int a=-1,b=-1,loops;
    public float speed=1f;
    public long sleepAt;
    private android.content.SharedPreferences prefs;
    private AudioManager audio;
    private AudioFocusRequest focusRequest;
    private MediaSession session;
    private PowerManager.WakeLock wake;
    private boolean foreground;
    private long lastSave;
    private final Handler handler=new Handler(Looper.getMainLooper());
    public class LocalBinder extends Binder {public PlaybackService getService(){return PlaybackService.this;}}
    private final AudioManager.OnAudioFocusChangeListener focusListener=change->{if(change<0)pause();};
    private final BroadcastReceiver noisy=new BroadcastReceiver(){public void onReceive(Context c,Intent i){pause();}};
    private final Runnable tick=new Runnable(){public void run(){
        if(ready && player.isPlaying()){
            int p=player.getCurrentPosition();
            if(a>=0 && b>a && p>=b && !seeking){seek(a);loops++;}
            if(sleepAt>0 && SystemClock.elapsedRealtime()>=sleepAt){sleepAt=0;pause();}
            if(SystemClock.elapsedRealtime()-lastSave>5000){save();lastSave=SystemClock.elapsedRealtime();publish();}
        }
        handler.postDelayed(this,40);
    }};
    public void onCreate(){
        super.onCreate();prefs=getSharedPreferences("listen",MODE_PRIVATE);audio=(AudioManager)getSystemService(AUDIO_SERVICE);
        speed=Math.max(.25f,Math.min(2f,Math.round(prefs.getFloat("speed",1f)*4)*.25f));
        wake=((PowerManager)getSystemService(POWER_SERVICE)).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,"MP3Player:Playback");
        if(Build.VERSION.SDK_INT>=26){NotificationChannel c=new NotificationChannel("playback","音乐播放",NotificationManager.IMPORTANCE_LOW);c.setSound(null,null);((NotificationManager)getSystemService(NOTIFICATION_SERVICE)).createNotificationChannel(c);}
        session=new MediaSession(this,"MP3Player");session.setFlags(MediaSession.FLAG_HANDLES_MEDIA_BUTTONS|MediaSession.FLAG_HANDLES_TRANSPORT_CONTROLS);
        session.setCallback(new MediaSession.Callback(){public void onPlay(){start();}public void onPause(){pause();}public void onStop(){pause();}public void onSeekTo(long pos){seek((int)pos);}});session.setActive(true);
        IntentFilter f=new IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY);if(Build.VERSION.SDK_INT>=33)registerReceiver(noisy,f,4);else registerReceiver(noisy,f);
        handler.post(tick);String last=prefs.getString("last",null);if(last!=null)open(Uri.parse(last),prefs.getString("title","本地音频"));
    }
    public IBinder onBind(Intent i){return new LocalBinder();}
    public int onStartCommand(Intent i,int flags,int id){
        if(i!=null && "pause".equals(i.getAction()))pause();
        else if(i!=null && "play".equals(i.getAction()))start();
        return START_NOT_STICKY;
    }
    private PendingIntent action(String action){return PendingIntent.getService(this,action.equals("play")?1:2,new Intent(this,PlaybackService.class).setAction(action),PendingIntent.FLAG_UPDATE_CURRENT|67108864);}
    private Notification notification(){
        PendingIntent content=PendingIntent.getActivity(this,0,new Intent(this,MainActivity.class),PendingIntent.FLAG_UPDATE_CURRENT|67108864);
        boolean playing=ready && player.isPlaying();
        Notification.Builder builder=Build.VERSION.SDK_INT>=26?new Notification.Builder(this,"playback"):new Notification.Builder(this);
        return builder.setSmallIcon(android.R.drawable.ic_media_play).setContentTitle(title).setContentText(playing?"MP3Player · 后台播放中":"MP3Player · 已暂停").setContentIntent(content).setVisibility(Notification.VISIBILITY_PUBLIC).setOnlyAlertOnce(true).setOngoing(playing)
            .addAction(playing?android.R.drawable.ic_media_pause:android.R.drawable.ic_media_play,playing?"暂停":"播放",action(playing?"pause":"play"))
            .setStyle(new Notification.MediaStyle().setMediaSession(session.getSessionToken()).setShowActionsInCompactView(0)).build();
    }
    private void activate(){
        startService(new Intent(this,PlaybackService.class));
        startForeground(1,notification());foreground=true;if(!wake.isHeld())wake.acquire();
    }
    private void deactivate(){
        if(wake!=null && wake.isHeld())wake.release();
        if(session!=null)publishState();
        if(foreground){stopForeground(true);foreground=false;}stopSelf();
    }
    private void publishState(){
        boolean playing=ready && player.isPlaying();
        session.setPlaybackState(new PlaybackState.Builder().setActions(PlaybackState.ACTION_PLAY|PlaybackState.ACTION_PAUSE|PlaybackState.ACTION_PLAY_PAUSE|PlaybackState.ACTION_STOP|PlaybackState.ACTION_SEEK_TO).setState(playing?PlaybackState.STATE_PLAYING:PlaybackState.STATE_PAUSED,ready?player.getCurrentPosition():0,speed).build());
        session.setMetadata(new MediaMetadata.Builder().putString(MediaMetadata.METADATA_KEY_TITLE,title).putString(MediaMetadata.METADATA_KEY_ARTIST,"MP3Player").putLong(MediaMetadata.METADATA_KEY_DURATION,ready?player.getDuration():0).build());
    }
    private void publish(){publishState();if(foreground)((NotificationManager)getSystemService(NOTIFICATION_SERVICE)).notify(1,notification());}
    private boolean check(){if(!ready)toast("请先打开可播放的本地音频");return ready;}
    private void toast(String s){Toast.makeText(this,s,Toast.LENGTH_SHORT).show();}
    public String key(String kind){return kind+":"+current.toString();}
    public void save(){if(ready && current!=null)prefs.edit().putInt(key("position"),player.getCurrentPosition()).apply();}
    public void open(Uri uri,String label){
        pause();ready=false;seeking=false;if(player!=null)player.release();current=uri;title=label;a=b=-1;loops=0;player=new MediaPlayer();player.setWakeMode(this,PowerManager.PARTIAL_WAKE_LOCK);MediaPlayer opening=player;
        try{player.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build());player.setDataSource(this,uri);
            player.setOnPreparedListener(p->{if(player!=opening)return;ready=true;seek(Math.min(prefs.getInt(key("position"),0),Math.max(0,p.getDuration()-1)));applySpeed();prefs.edit().putString("last",uri.toString()).putString("title",label).apply();});
            player.setOnSeekCompleteListener(p->seeking=false);
            player.setOnCompletionListener(p->{if(a>=0 && b>a){seek(a);loops++;start();}else{pause();}});
            player.setOnErrorListener((p,w,e)->{ready=false;deactivate();toast("无法播放：请重新选择文件，确认文件存在且格式受支持");return true;});player.prepareAsync();
        }catch(Exception e){ready=false;toast("无法读取文件，请重新选择本地音频");}
    }
    public void applySpeed(){if(!ready)return;boolean playing=player.isPlaying();try{player.setPlaybackParams(new PlaybackParams().setPitch(1f).setSpeed(speed));if(!playing)player.pause();}catch(Exception e){toast("此文件或设备不支持该语速");}}
    public void start(){
        if(!check())return;
        activate();
        int result;
        if(Build.VERSION.SDK_INT>=26){focusRequest=new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN).setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).build()).setOnAudioFocusChangeListener(focusListener).build();result=audio.requestAudioFocus(focusRequest);}else result=audio.requestAudioFocus(focusListener,AudioManager.STREAM_MUSIC,AudioManager.AUDIOFOCUS_GAIN);
        if(result!=AudioManager.AUDIOFOCUS_REQUEST_GRANTED){toast("暂时无法获取音频焦点，请稍后再试");deactivate();return;}
        int p=player.getCurrentPosition();if(a>=0 && b>a && (p<a || p>=b))seek(a);else if(p>=player.getDuration()-50)seek(0);player.start();applySpeed();publish();
    }
    public void pause(){if(ready && player.isPlaying())player.pause();save();if(audio!=null){if(Build.VERSION.SDK_INT>=26 && focusRequest!=null)audio.abandonAudioFocusRequest(focusRequest);else audio.abandonAudioFocus(focusListener);}deactivate();}
    public void toggle(){if(!check())return;if(player.isPlaying())pause();else start();}
    public void seek(int p){if(!ready)return;seeking=true;int target=Math.max(0,Math.min(p,player.getDuration()));if(Build.VERSION.SDK_INT>=26)player.seekTo(target,MediaPlayer.SEEK_CLOSEST);else player.seekTo(target);}
    public void jump(int n){if(check())seek(player.getCurrentPosition()+n);}
    public String time(int ms){int sec=Math.max(0,ms)/1000;return String.format(Locale.US,"%02d:%02d",sec/60,sec%60);}

    public void onDestroy(){handler.removeCallbacksAndMessages(null);save();if(Build.VERSION.SDK_INT>=26 && focusRequest!=null)audio.abandonAudioFocusRequest(focusRequest);else audio.abandonAudioFocus(focusListener);if(player!=null)player.release();ready=false;unregisterReceiver(noisy);if(wake.isHeld())wake.release();session.release();super.onDestroy();}
}
