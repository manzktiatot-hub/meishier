package local.mei;

import android.content.*;
import android.graphics.*;
import android.media.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import org.json.JSONObject;
import java.io.IOException;
import java.util.*;
import java.util.concurrent.ExecutorService;

/** One looping player plus one prepared, silent successor. Only a swipe changes clips. */
final class MoviePlayer {
    private final Main app;
    private final FrameLayout stage;
    private final TextView message, credit;
    private final SeekBar slider;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService cleanup;
    private final AudioManager sound;
    private final AudioAttributes attributes = new AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MOVIE).build();
    private final AudioFocusRequest focus;
    private View held;
    private long lastSwipe;
    private boolean rapid,preloadPlanned,looking;
    private Slot current,next;
    private boolean closed, paused, focusLost, focused, dragging, visible;
    private boolean loading = true;
    private int savedPosition;
    private long lastMove, lastTap;
    private boolean waiting,retriedPreload;
    private String tip = "";

    MoviePlayer(Main host, FrameLayout stage, TextView state, TextView info, SeekBar progress) {
        app=host;cleanup=app.cleanup;message=state;credit=info;slider=progress;
        visible=app.active;
        sound=(AudioManager)app.getSystemService(Context.AUDIO_SERVICE);
        focus=new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN).setAudioAttributes(attributes)
                .setOnAudioFocusChangeListener(this::audioChange,main).build();
        this.stage=stage;
        main.post(()->{if(!closed&&visible&&current==null)open(false);});
        stage.setContentDescription("播放或暂停视频，上滑换下一条，下滑回上一条");
        stage.setOnClickListener(v->toggle());
        stage.setOnTouchListener(new View.OnTouchListener(){
            float x,y;boolean single;
            public boolean onTouch(View v,MotionEvent e){
                switch(e.getActionMasked()){
                    case MotionEvent.ACTION_DOWN:x=e.getX();y=e.getY();single=true;break;
                    case MotionEvent.ACTION_POINTER_DOWN:case MotionEvent.ACTION_CANCEL:single=false;break;
                    case MotionEvent.ACTION_UP:
                        if(!single||closed)break;
                        float dy=e.getY()-y,dx=e.getX()-x;
                        if(Math.abs(dy)>app.px(48)&&Math.abs(dy)>Math.abs(dx)){
                            swipe(dy<0?1:-1);
                        }else if(Math.hypot(dx,dy)<app.px(16))v.performClick();
                }
                return true;
            }
        });
        stage.setAccessibilityDelegate(new View.AccessibilityDelegate(){
            public void onInitializeAccessibilityNodeInfo(View v,android.view.accessibility.AccessibilityNodeInfo n){
                super.onInitializeAccessibilityNodeInfo(v,n);n.setScrollable(true);
                n.addAction(android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_FORWARD);
                n.addAction(android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_BACKWARD);
            }
            public boolean performAccessibilityAction(View v,int action,Bundle args){
                if(action==4096||action==8192){swipe(action==4096?1:-1);return true;}
                return super.performAccessibilityAction(v,action,args);
            }
        });
        slider.setEnabled(false);
        slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onProgressChanged(SeekBar v,int p,boolean user){if(user&&!dragging)seek(p);}
            public void onStartTrackingTouch(SeekBar v){dragging=true;}
            public void onStopTrackingTouch(SeekBar v){dragging=false;seek(v.getProgress());}
        });
        app.registerReceiver(noisy,new IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY));
        main.post(tick);
    }

    private final BroadcastReceiver noisy=new BroadcastReceiver(){
        public void onReceive(Context c,Intent i){if(!closed){paused=true;applyPlayback();}}
    };
    private void audioChange(int change){
        if(closed||!visible)return;
        if(change==AudioManager.AUDIOFOCUS_GAIN){focused=true;focusLost=false;}
        else if(change<0){focusLost=true;if(change==AudioManager.AUDIOFOCUS_LOSS){focused=false;paused=true;}}
        applyPlayback();
    }
    private void abandon(){
        if(focused)sound.abandonAudioFocusRequest(focus);
        focused=false;focusLost=false;
    }
    private void status(String s){
        if(tip.equals(s))return;
        tip=s;message.setText(s);
        message.setVisibility(s.isEmpty()?View.INVISIBLE:View.VISIBLE);
    }
    // Avoid flashing a loading label during a warm transition. The first frame,
    // pause and failure states all supersede this message.
    private final Runnable showLoading=()->{
        if(!closed&&visible&&loading&&!paused&&!focusLost&&current!=null)status("正在打开…");
    };
    private void loadingStatus(){
        main.removeCallbacks(showLoading);
        if(paused||focusLost){status("▶  点一下继续");return;}
        status("");
        main.postDelayed(showLoading,550);
    }
    private void toggle(){
        long now=SystemClock.elapsedRealtime();
        if(closed||now-lastTap<260)return;
        lastTap=now;
        if(current==null){paused=false;app.readNetwork();if(app.videos.isEmpty())app.prime();if(current==null)open(false);return;}
        paused=!paused;
        if(!paused){focusLost=false;lastMove=now;planNext();}
        applyPlayback();
    }
    private void applyPlayback(){
        if(closed)return;
        if(current==null){stage.setKeepScreenOn(false);return;}
        boolean want=visible&&!paused&&!focusLost&&current.attached;
        if(want&&current.ready&&!focused){
            focused=sound.requestAudioFocus(focus)==AudioManager.AUDIOFOCUS_REQUEST_GRANTED;
            if(!focused){want=false;paused=true;}
        }
        if(current.ready){
            try{
                if(want&&!current.started){current.mp.start();current.started=true;planNext();lastMove=SystemClock.elapsedRealtime();}
                else if(!want&&current.started){current.mp.pause();current.started=false;}
            }catch(IllegalStateException e){current.fail();return;}
        }
        stage.setKeepScreenOn(want);
        if(paused||focusLost)status("▶  点一下继续");
        else if(!loading)status("");
        else if(tip.startsWith("▶"))loadingStatus();
    }
    private void seek(int p){
        if(current==null||!current.ready||current.duration<=0)return;
        try{
            current.mp.seekTo((long)p*current.duration/1000,MediaPlayer.SEEK_CLOSEST);
            lastMove=SystemClock.elapsedRealtime();
        }catch(IllegalStateException e){current.fail();}
    }
    private void warmPreviews(){
        if(visible&&!closed)app.planPhotos(app.videoFeed,app.index,true);
    }
    // Keep the last composed frame unless a matching cover is already available.
    // Warm players skip the poster to avoid a second cut on ordinary swipes.
    void previewReady(String url,Bitmap image){
        if(closed||!visible||!loading||current==null||image==null||current.warm||
           !url.equals(current.item.optString("preview"))||(!rapid&&held!=null))return;
        ImageView cover=new ImageView(app);
        cover.setBackgroundColor(Color.BLACK);
        cover.setImageBitmap(image);
        cover.setScaleType(image.getHeight()>image.getWidth()?ImageView.ScaleType.CENTER_CROP:ImageView.ScaleType.FIT_CENTER);
        stage.addView(cover,stage.indexOfChild(message),new FrameLayout.LayoutParams(-1,-1));
        clearHeld();
        held=cover;
        credit.setText(app.byline(current.item));
    }
    private void coverIfReady(){
        String url=current.item.optString("preview");
        if(!url.isEmpty())previewReady(url,app.cache.get(url));
    }
    private void discardNext(){
        main.removeCallbacks(preload);preloadPlanned=false;
        if(next!=null){next.dispose();next=null;}
    }
    private final Runnable preload=new Runnable(){
        @Override public void run(){
            preloadPlanned=false;
            if(closed||!visible||!app.connected||current==null||!current.started||loading||
               next!=null||paused||focusLost||!current.attached)return;
            if(!app.wifi&&app.network.getRestrictBackgroundStatus()==android.net.ConnectivityManager.RESTRICT_BACKGROUND_STATUS_ENABLED)return;
            int i=app.videoFeed.neighbor(app.index,1,1);
            if(i<0||i==app.index)return;
            next=new Slot(app.videos.get(i));
            next.prepare();
            Slot preparing=next;
            main.postDelayed(()->{if(next==preparing&&!preparing.ready)discardNext();},12000);
        }
    };
    private void planNext(){
        if(!preloadPlanned&&next==null&&!loading&&visible&&!paused&&!closed){
            preloadPlanned=true;
            main.postDelayed(preload,app.wifi?240:750);
        }
    }
    private void waitForNetwork(){
        discardNext();
        if(current!=null&&current.position>0)savedPosition=current.position;
        retire();
        stage.setKeepScreenOn(false);
        slider.setEnabled(false);slider.setProgress(0);credit.setText("");abandon();
        waiting=true;
        status(!app.connected?"网络断了\n连上后再看":paused?"▶  点一下继续":"这条暂时没打开\n点一下重试，或上滑换一条");
    }
    private void swipe(int step){
        if(closed||!visible)return;
        int i=app.videoFeed.neighbor(app.index,step,1);
        if(i<0){
            if(step>0||current==null)app.prime();
            if(current==null)open(false);
            else if(step>0){
                looking=true;
                credit.setText(!app.connected?"网络断了":app.videoFeed.busy()?"正在找下一条…":"稍后再往上滑");
            }
            return;
        }
        long now=SystemClock.elapsedRealtime();
        rapid=lastSwipe>0&&now-lastSwipe<1600;
        lastSwipe=now;
        app.index=i;
        savedPosition=0;
        paused=false;focusLost=false;
        open(true);
        if(step>0)app.videoFeed.request(1,false);
    }
    void onFeedChanged(){
        if(closed||!visible)return;
        if(current==null&&awaitingList)open(false);
        else if(current!=null){
            if(looking){
                looking=false;
                credit.setText(app.videoFeed.neighbor(app.index,1,1)<0?"稍后再往上滑":app.byline(current.item));
            }
            warmPreviews();
            if(current.started&&next==null)planNext();
        }
    }
    private boolean awaitingList;
    private void open(boolean swiped){
        if(closed||!visible)return;
        main.removeCallbacks(preload);preloadPlanned=false;
        retire();
        if(!app.connected){waitForNetwork();return;}
        waiting=false;looking=false;
        awaitingList=app.videos.isEmpty();
        if(awaitingList){
            stage.setKeepScreenOn(false);slider.setEnabled(false);
            status(app.videoFeed.busy()?"正在打开…":"点一下再试");
            return;
        }
        JSONObject obj=app.videos.get(app.index);
        app.videoFeed.shown(obj);
        if(!swiped)rapid=false;
        warmPreviews();
        loading=true;dragging=false;retriedPreload=false;
        stage.setKeepScreenOn(!paused);
        slider.setEnabled(false);slider.setProgress(0);
        if(held==null)credit.setText(app.byline(obj));
        lastMove=SystemClock.elapsedRealtime();
        loadingStatus();
        if(next!=null&&next.item==obj&&!next.reported&&!next.dead){
            current=next;next=null;
            current.opened=lastMove;current.warm=current.ready;
            if(current.ready)current.display();else coverIfReady();
            return;
        }
        discardNext();
        current=new Slot(obj);
        coverIfReady();
        // A quick series of swipes only starts the final media request.
        if(swiped)main.postDelayed(current::prepare,rapid&&held instanceof ImageView?280:145);
        else current.prepare();
    }
    private void failure(Slot slot){
        if(closed||slot.dead)return;
        if(slot==next){
            discardNext();
            // The current clip keeps looping. Replace a broken preload only
            // when there is a playable alternative, at most once on Wi-Fi.
            if(app.connected&&app.videos.size()>2){
                app.videoFeed.failed(slot.item);
                if(app.wifi&&!retriedPreload){retriedPreload=true;planNext();}
            }
            return;
        }
        if(current!=slot)return;
        if(app.connected){app.videoFeed.failed(slot.item);app.videoFeed.request(1,false);}
        waitForNetwork();
    }
    private final Runnable tick=new Runnable(){
        public void run(){
            if(closed)return;
            long now=SystemClock.elapsedRealtime();
            Slot s=current;
            if(s!=null&&visible&&!paused&&!focusLost){
                if(s.ready){
                    try{
                        int t=s.mp.getCurrentPosition();
                        // Audio timestamps alone must not keep a missing picture alive.
                        if(s.position!=t){s.position=t;if(!loading)lastMove=now;}
                        if(!dragging&&s.duration>0)slider.setProgress((int)(1000L*t/s.duration));
                    }catch(IllegalStateException e){s.fail();}
                }
                if(!dragging&&now-lastMove>(loading?15000:11000))s.fail();
                else if(!dragging&&now-lastMove>2200)status("正在加载…");
                else if(!loading)status("");
            }
            main.postDelayed(this,visible?300:1000);
        }
    };
    private final class Slot {
        final JSONObject item;
        boolean warm;
        long opened=SystemClock.elapsedRealtime();
        MediaPlayer mp;
        Picture picture;
        boolean ready,started,dead,reported,attached,revealed;
        int duration,position;
        Slot(JSONObject o){item=o;}
        void prepare(){
            if(dead||closed||(current!=this&&next!=this))return;

            try{
                mp=new MediaPlayer();
                mp.setAudioAttributes(attributes);
                mp.setOnErrorListener((m,a,b)->{fail();return true;});
                mp.setOnCompletionListener(m->{
                    // Some streaming extractors signal EOS even with looping enabled.
                    if(current!=this||dead||reported)return;
                    started=false;
                    if(visible&&!paused&&!focusLost){seek(0);applyPlayback();}
                });
                mp.setOnVideoSizeChangedListener((m,w,h)->{
                    if(current==this&&!dead&&picture!=null)picture.fit(w,h);
                });
                mp.setOnPreparedListener(m->{
                    if(dead)return;
                    try{
                        m.setLooping(true);
                        ready=true;duration=m.getDuration();if(current==this)display();
                    }catch(IllegalStateException e){fail();}
                });
                {
                    String url=item.getString("src");
                    if(!VideoFeed.allowed(url))
                        throw new IOException("Unknown media host");
                    Map<String,String> headers=new HashMap<>();
                    headers.put("User-Agent","Meishier/1.5.1 (Android personal reader)");
                    mp.setDataSource(app,android.net.Uri.parse(url),headers);
                }
                mp.prepareAsync();
            }catch(Exception e){fail();}
        }
        void rendered(){
            if(!loading||dead||reported||current!=this||!attached||!visible)return;
            main.removeCallbacks(showLoading);
            revealed=true;
            loading=false;lastMove=SystemClock.elapsedRealtime();
            credit.setText(app.byline(item));
            if(held!=null){
                View previous=held;
                previous.animate().alpha(0f).setDuration(115).withEndAction(()->{
                    if(held==previous)clearHeld();
                }).start();
            }
            if(!paused&&!focusLost)status("");
            android.util.Log.i("MeiLoad",VideoFeed.source(item)+" warm="+warm+" first frame ms="+(SystemClock.elapsedRealtime()-opened));
            app.videoFeed.playing(item);
            planNext();
        }
        void display(){
            if(dead||reported||current!=this||!visible||attached)return;
            if(picture==null){
                picture=new Picture();
                // Draw underneath the last good frame, never behind an alpha-zero view.
                stage.addView(picture,0,new FrameLayout.LayoutParams(-1,-1));
                return;
            }
            if(picture.surface==null)return;
            try{mp.setSurface(picture.surface);attached=true;}
            catch(RuntimeException e){fail();return;}
            picture.fit(mp.getVideoWidth(),mp.getVideoHeight());
            slider.setEnabled(duration>0);
            if(savedPosition>0&&savedPosition<duration-700)seek((int)(savedPosition*1000L/duration));
            savedPosition=0;
            applyPlayback();
        }
        void fail(){
            if(dead||reported)return;
            reported=true;main.post(()->failure(this));
        }
        void dispose(){
            if(dead)return;
            dead=true;
            if(mp==null)return;
            // Do not block the main thread while a network decoder disconnects.
            if(started)try{mp.pause();}catch(IllegalStateException ignored){}
            // Keep the last composed image, without keeping its decoder running.
            if(attached)try{mp.setSurface(null);}catch(RuntimeException ignored){}
            attached=false;
            if(picture!=null){
                picture.detach();
                if(picture!=held)stage.removeView(picture);
                picture=null;
            }
            mp.setOnPreparedListener(null);mp.setOnCompletionListener(null);
            mp.setOnErrorListener((m,w,e)->true);mp.setOnVideoSizeChangedListener(null);
            cleanup.execute(mp::release);
        }
    }
    // Each displayed clip has its own texture. A late frame from an abandoned
    // swipe must never uncover a different clip. Preloading alone creates no view.
    private final class Picture extends FrameLayout implements TextureView.SurfaceTextureListener {
        final TextureView video=new TextureView(app);
        Surface surface;
        boolean posted,firstUpdate=true;
        Picture(){
            super(app);
            setBackgroundColor(Color.BLACK);
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
            video.setOpaque(false);
            video.setSurfaceTextureListener(this);
            addView(video,-1,-1);
        }
        boolean selected(){return !closed&&current!=null&&current.picture==this;}
        void fit(int w,int h){
            int width=video.getWidth(),height=video.getHeight();
            if(w<=0||h<=0||width==0||height==0)return;
            float scale=VideoLayout.scale(width,height,w,h);
            Matrix m=new Matrix();
            m.setScale(w*scale/width,h*scale/height,width/2f,height/2f);
            video.setTransform(m);
        }
        public void onSurfaceTextureAvailable(SurfaceTexture t,int w,int h){
            if(!selected())return;
            surface=new Surface(t);
            current.display();
        }
        public void onSurfaceTextureSizeChanged(SurfaceTexture t,int w,int h){
            if(selected()&&current.ready)fit(current.mp.getVideoWidth(),current.mp.getVideoHeight());
        }
        public void onSurfaceTextureUpdated(SurfaceTexture t){
            // A prepared player (or a rendering-start event) may still have no
            // picture on screen. Wait until this texture actually acquired one.
            if(posted||!selected()||!current.attached||!current.started)return;
            // A fresh layer can be invalidated by its transform before the
            // decoder queues anything. A zero timestamp is ambiguous only once.
            if(firstUpdate){
                firstUpdate=false;
                if(t.getTimestamp()==0)return;
            }
            posted=true;
            Slot owner=current;
            main.post(owner::rendered);
        }
        public boolean onSurfaceTextureDestroyed(SurfaceTexture t){
            if(surface!=null){surface.release();surface=null;}
            if(selected()){
                current.attached=false;
                posted=false;firstUpdate=true;
            }
            return true;
        }
        void detach(){
            video.setSurfaceTextureListener(null);
            if(surface!=null){surface.release();surface=null;}
        }
    }
    private void clearHeld(){
        if(held==null)return;
        View old=held;held=null;
        old.animate().cancel();
        stage.removeView(old);
    }
    private void retire(){
        if(current==null)return;
        // Rapid swipes abandon only the pending texture. The same last good
        // image stays visible across slow requests, retries and errors.
        if(current.revealed){
            clearHeld();
            held=current.picture;
        }
        current.dispose();current=null;
    }
    private void suspend(){
        discardNext();
        if(current!=null){
            savedPosition=current.position;
            current.dispose();current=null;
        }
        clearHeld();
        stage.setKeepScreenOn(false);abandon();
    }
    void networkChanged(){
        discardNext();
        if(app.connected){
            planNext();
            if(waiting&&visible){if(paused)status("▶  点一下继续");else open(false);}
        }else if(waiting||(current!=null&&loading))waitForNetwork();
    }
    void resume(){
        visible=true;
        if(current==null)open(false);
        else applyPlayback();
    }
    void pause(){visible=false;suspend();}
    void close(){
        closed=true;pause();main.removeCallbacksAndMessages(null);
        app.unregisterReceiver(noisy);
    }
}
