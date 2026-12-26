package local.mei;
import android.app.*;
import android.os.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.view.*;
import android.widget.*;
import android.util.LruCache;
import android.net.*;
import java.util.*;
import java.util.concurrent.*;
import java.io.*;
import java.net.*;
import org.json.*;

public class Main extends Activity {
 final int ink=0xff000000, cream=0xfffff6e8, amber=0xffffcd8b;
 int page=0,serial=0,index=0;
 final Handler ui=new Handler(Looper.getMainLooper());
 final ExecutorService pool=Executors.newFixedThreadPool(3);
 final LruCache<String,Bitmap> cache=new LruCache<String,Bitmap>(12*1024*1024){
  protected int sizeOf(String key,Bitmap b){return b.getByteCount();}
 };
 ArrayList<JSONObject> videos=new ArrayList<>(),credits=new ArrayList<>();
 VideoFeed videoFeed;
 MagazineFeed magazineFeed;
 MoviePlayer player;
 final ExecutorService cleanup=Executors.newSingleThreadExecutor();
 boolean active,connected,watchingNetwork,gone;
 boolean wifi;
 ConnectivityManager network;
 int px(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
 LinearLayout box(int color){
  LinearLayout l=new LinearLayout(this);l.setBackgroundColor(color);l.setOrientation(LinearLayout.VERTICAL);return l;
 }
 TextView label(String s,int size,int color){
  TextView t=new TextView(this);t.setText(s);t.setTextSize(fit(size));t.setTextColor(color);t.setGravity(Gravity.CENTER);t.setIncludeFontPadding(false);t.setTypeface(Typeface.DEFAULT,Typeface.BOLD);return t;
 }
 void round(View v,int color,int r){
  GradientDrawable bg=new GradientDrawable();bg.setColor(color);bg.setCornerRadius(px(r));
  v.setBackground(new RippleDrawable(android.content.res.ColorStateList.valueOf(0x30000000),bg,null));
 }
 void fill(LinearLayout l,View v){l.addView(v,new LinearLayout.LayoutParams(-1,0,1));}
 void add(LinearLayout l,View v,int h){l.addView(v,-1,px(h));}
 void root(View v,int color){
  getWindow().setStatusBarColor(color);getWindow().setNavigationBarColor(color);
  getWindow().getDecorView().setSystemUiVisibility(color==cream?0x2010:0);
  if(Build.VERSION.SDK_INT>=35){
   FrameLayout frame=new FrameLayout(this);
   frame.setBackgroundColor(color);
   frame.setOnApplyWindowInsetsListener((view,insets)->{
    android.graphics.Insets edges=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
    view.setPadding(edges.left,edges.top,edges.right,edges.bottom);
    return insets;
   });
   frame.addView(v,-1,-1);setContentView(frame);
  }else setContentView(v);
 }
 public void onCreate(Bundle b){
  super.onCreate(b);
  song=Typeface.createFromAsset(getAssets(),"song.ttf");
  try{
   JSONArray a=new JSONArray(read(getAssets().open("photo-credits.json")));
   for(int i=0;i<a.length();i++)credits.add(a.getJSONObject(i));
  }catch(Exception ignored){ /* Optional food illustrations do not gate either feed. */ }
  videoFeed=new VideoFeed(getSharedPreferences("online-video",MODE_PRIVATE),videos,getSharedPreferences("video-marks",MODE_PRIVATE));
  magazineFeed=new MagazineFeed(getSharedPreferences("online-magazine",MODE_PRIVATE),pages,credits,getSharedPreferences("photo-marks",MODE_PRIVATE));
  android.util.Log.i("MeiFeed","discarded stale candidates: videos="+videoFeed.discarded+" pages="+magazineFeed.discarded);
  videoFeed.bind(pool,ui::post,()->index,n->{
   index=n;
   if(player!=null)player.onFeedChanged();
  },()->!gone&&active&&connected&&(page==1||page==0&&wifi));
  magazineFeed.bind(pool,ui::post,()->folio,n->{
   folio=n;
   if(page==2&&paper!=null&&active){
    if(pages.isEmpty()||showing==null)showSheet();
    else{showNumber();warmPhoto(serial);}
   }
  },()->!gone&&active&&connected&&(page==2||page==0&&wifi));
  network=getSystemService(ConnectivityManager.class);
  readNetwork();
  try{network.registerDefaultNetworkCallback(changes,ui);watchingNetwork=true;}
  catch(RuntimeException ignored){/* onResume also checks the current connection */}
  home();
 }
 String read(InputStream stream)throws IOException{
  try(InputStream in=stream;ByteArrayOutputStream out=new ByteArrayOutputStream()){
   byte[] buf=new byte[8192];int n;while((n=in.read(buf))>0){out.write(buf,0,n);if(out.size()>3000000)throw new IOException();}
   return out.toString("UTF-8");
  }
 }
 Typeface song;
 JSONObject showing;
 ArrayList<JSONObject> pages=new ArrayList<>();
 int folio=0,issuePage=1;
 Bitmap sheet(String name){
  try(InputStream in=getAssets().open(name)){return BitmapFactory.decodeStream(in);}
  catch(IOException e){throw new IllegalStateException(e);}
 }
 int fit(int size){
  float factor=getResources().getConfiguration().fontScale;
  float ceiling=Math.min(1.12f,getResources().getConfiguration().screenHeightDp/620f);
  return Math.round(size*Math.min(1f,ceiling/factor));
 }
 TextView headline(String s,int size){
  TextView t=label(s,size,cream);t.setTypeface(song);t.setLetterSpacing(.045f);return t;
 }
 void home(){
  if(page==1)cinema(false);
  videoFeed.idle();magazineFeed.idle();
  stop();page=0;showing=null;
  // Use the same type scale and optical centre on both buttons.
  android.content.res.Configuration screen=getResources().getConfiguration();
  int height=screen.screenHeightDp, width=screen.screenWidthDp;
  int margin=Math.min(20,width/19);
  int header=Math.min(116,height/6);
  int gutter=Math.min(20,height/30);
  int tileHeight=(height-header-gutter-margin)/2;
  int logo=Math.min(52,header/2);
  int icon=Math.min(80,Math.round(tileHeight*.31f));
  int gap=Math.min(12,tileHeight/22);
  LinearLayout l=box(ink);l.setPadding(px(margin),0,px(margin),px(margin));
  LinearLayout brand=new LinearLayout(this);brand.setGravity(Gravity.CENTER);
  ImageView symbol=new ImageView(this);
  symbol.setImageResource(getApplicationInfo().icon);
  symbol.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
  brand.addView(symbol,px(logo),px(logo));
  TextView heading=label("没事儿",49,0xfff5f5f7);
  heading.setPadding(px(10),0,0,0);heading.setMaxLines(1);
  brand.addView(heading);
  add(l,brand,header);
  for(int i=0;i<2;i++){
   boolean watch=i==0;
   boolean dark=!watch;
   int fg=dark?Color.WHITE:0xff101114;
   String text=watch?"看视频":"看杂志";
   LinearLayout button=box(0);
   button.setGravity(Gravity.CENTER);
   button.setPadding(px(8),px(8),px(8),px(10));
   Metal face=new Metal(dark,getResources().getDisplayMetrics().density);
   button.setBackground(new RippleDrawable(android.content.res.ColorStateList.valueOf(dark?0x40ffffff:0x40000000),face,null));
   int side=icon;
   button.addView(new Mark(i),px(side),px(side));
   add(button,new View(this),gap);
   TextView title=label(text,66,fg);
   title.setLetterSpacing(.025f);title.setGravity(Gravity.CENTER);
   title.setMaxLines(1);
   // Shrink only when a short screen or the system type scale would clip a label.
   int maxText=Math.round(title.getTextSize());
   title.setAutoSizeTextTypeUniformWithConfiguration(Math.min(px(32),maxText-1),maxText,1,android.util.TypedValue.COMPLEX_UNIT_PX);
   button.addView(title,-1,-2);
   button.setContentDescription(text);button.setFocusable(true);
   button.setAccessibilityDelegate(new View.AccessibilityDelegate(){
    public void onInitializeAccessibilityNodeInfo(View v,android.view.accessibility.AccessibilityNodeInfo info){
     super.onInitializeAccessibilityNodeInfo(v,info);info.setClassName(Button.class.getName());
    }
   });
   button.setOnTouchListener((v,e)->{
    int a=e.getActionMasked();
    if(a==0||a==1||a==3){float scale=a==0?.965f:1f;v.animate().scaleX(scale).scaleY(scale).setDuration(95).start();}
    return false;
   });
   button.setOnClickListener(v->{if(page==0){if(watch)watch();else magazine();}});
   fill(l,button);if(watch)add(l,new View(this),gutter);
  }
  root(l,ink);
 }
 class Mark extends View{
  int type;
  Mark(int n){super(Main.this);type=n;}
  protected void onDraw(Canvas c){
   c.scale(getWidth()/48f,getHeight()/48f);
   Paint p=new Paint(3);p.setColor(amber);p.setStrokeWidth(2.6f);p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeJoin(Paint.Join.ROUND);
   p.setStyle(Paint.Style.FILL);
   if(type==0){
    p.setColor(0xff101114);c.drawCircle(24,24,22,p);
    p.setColor(0xffedeef0);Path tri=new Path();
    tri.moveTo(18,15);tri.quadTo(18,12,21,14);tri.lineTo(35,22.5f);tri.quadTo(37,24,35,25.5f);
    tri.lineTo(21,34);tri.quadTo(18,36,18,33);tri.close();c.drawPath(tri,p);
   }else{
    p.setColor(Color.WHITE);
    for(int j=0;j<2;j++){
     Path book=new Path();book.moveTo(22.5f,10);book.quadTo(16,5,4,7);book.quadTo(2,7,2,10);
     book.lineTo(2,36);book.quadTo(2,38,5,37.5f);book.quadTo(14,36,22.5f,41);book.close();
     c.drawPath(book,p);c.scale(-1,1,24,24);
    }
   }
  }
 }
 TextView back(int color){
  TextView t=label("‹  回首页",24,color);t.setOnClickListener(v->home());t.setPadding(px(16),0,px(16),0);return t;
 }
 public void onBackPressed(){if(page!=0)home();else super.onBackPressed();}
 public void onPause(){active=false;if(player!=null)player.pause();videoFeed.checkpoint();magazineFeed.checkpoint();super.onPause();}
 public void onResume(){
  super.onResume();readNetwork();active=true;
  if(player!=null)player.resume();
  prime();
  if(page==2)showSheet();
 }
 public void onDestroy(){
  gone=true;stop();
  if(watchingNetwork)network.unregisterNetworkCallback(changes);
  videoFeed.close();magazineFeed.close();pool.shutdownNow();images.shutdownNow();cleanup.shutdown();cache.evictAll();
  super.onDestroy();
 }
 void stop(){
  serial++;
  if(player!=null){player.close();player=null;}
  prunePhotos(Collections.emptySet());pendingPhoto=null;
  currentPhoto=null;photoStatus=null;paper=null;number=null;
 }
 private Network route;
 private final ConnectivityManager.NetworkCallback changes=new ConnectivityManager.NetworkCallback(){
  // The synchronous connectivity getters can still describe the old route in a callback.
  public void onAvailable(Network n){route=n;}
  public void onLost(Network n){if(n.equals(route)){route=null;applyNetwork(null);}}
  public void onCapabilitiesChanged(Network n,NetworkCapabilities caps){if(n.equals(route))applyNetwork(caps);}
 };
 void readNetwork(){
  route=network.getActiveNetwork();
  applyNetwork(route==null?null:network.getNetworkCapabilities(route));
 }
 void applyNetwork(NetworkCapabilities caps){
  if(gone)return;
  boolean prior=connected,priorWifi=wifi;
  connected=caps!=null&&caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET);
  wifi=connected&&caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)&&caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED);
  if(!prior&&connected){videoFeed.online();magazineFeed.online();}
  if(prior!=connected||priorWifi!=wifi){
   if(active&&connected)prime();
   if(player!=null)player.networkChanged();
   if(active&&page==2&&prior!=connected)showSheet();
  }
 }
 @SuppressWarnings("deprecation")
 void cinema(boolean on){
  Window window=getWindow();
  if(Build.VERSION.SDK_INT>=28){
   WindowManager.LayoutParams params=window.getAttributes();
   params.layoutInDisplayCutoutMode=on?(Build.VERSION.SDK_INT>=30?
     WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS:
     WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES):
     WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_DEFAULT;
   window.setAttributes(params);
  }
  // Let the picture continue behind the clock. Keep the system keys visible.
  window.setStatusBarColor(on?Color.TRANSPARENT:ink);
  window.setNavigationBarColor(ink);
  if(Build.VERSION.SDK_INT>=30)window.setDecorFitsSystemWindows(!on&&Build.VERSION.SDK_INT<35);
  else window.getDecorView().setSystemUiVisibility(on?
       View.SYSTEM_UI_FLAG_LAYOUT_STABLE|View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN:0);
 }
 void watch(){
  readNetwork();
  page=1;
  // The controls overlay the picture. Nothing draws into the navigation area.
  FrameLayout frame=new FrameLayout(this);frame.setBackgroundColor(ink);
  FrameLayout stage=new FrameLayout(this);frame.addView(stage,-1,-1);
  // Buffering must not dim the whole picture or block swipe/tap input.
  TextView state=label("",25,Color.WHITE);
  state.setPadding(px(16),px(12),px(16),px(12));
  GradientDrawable statusBackground=new GradientDrawable();
  statusBackground.setColor(0xcc151515);statusBackground.setCornerRadius(px(15));
  state.setBackground(statusBackground);state.setVisibility(View.INVISIBLE);
  stage.addView(state,new FrameLayout.LayoutParams(-2,-2,Gravity.CENTER));
  FrameLayout header=new FrameLayout(this);
  header.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,new int[]{0x99000000,0}));
  TextView leave=back(Color.WHITE);leave.setShadowLayer(px(3),0,px(1),Color.BLACK);
  header.addView(leave,new FrameLayout.LayoutParams(-2,px(60),Gravity.START|Gravity.TOP));
  frame.addView(header,new FrameLayout.LayoutParams(-1,-2,Gravity.TOP));
  LinearLayout foot=box(Color.TRANSPARENT);
  foot.setBackground(new GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP,new int[]{0xca000000,0x6a000000,0}));
  TextView credit=label("",17,Color.WHITE);credit.setShadowLayer(px(3),0,px(1),Color.BLACK);
  credit.setGravity(Gravity.START|Gravity.BOTTOM);
  credit.setMaxLines(2);credit.setEllipsize(android.text.TextUtils.TruncateAt.END);
  credit.setTypeface(Typeface.DEFAULT);credit.setPadding(px(17),px(28),px(17),0);
  foot.addView(credit,-1,-2);
  SeekBar seek=new SeekBar(this);seek.setMax(1000);
  seek.setProgressTintList(android.content.res.ColorStateList.valueOf(amber));
  seek.setThumbTintList(android.content.res.ColorStateList.valueOf(amber));add(foot,seek,52);
  frame.addView(foot,new FrameLayout.LayoutParams(-1,-2,Gravity.BOTTOM));
  frame.setOnApplyWindowInsetsListener((v,insets)->{
   int top=insets.getSystemWindowInsetTop();
   // Before API 30 the decor already reserves the navigation bar.
   int left=0,right=0,bottom=0;
   if(Build.VERSION.SDK_INT>=30){
    android.graphics.Insets safe=insets.getInsetsIgnoringVisibility(
      WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
    top=safe.top;left=safe.left;right=safe.right;bottom=safe.bottom;
   }else if(Build.VERSION.SDK_INT>=28&&insets.getDisplayCutout()!=null){
    top=Math.max(top,insets.getDisplayCutout().getSafeInsetTop());
   }
   frame.setPadding(left,0,right,bottom);
   header.setPadding(0,top,0,px(20));foot.setPadding(0,0,0,px(4));
   return insets;
  });
  player=new MoviePlayer(this,stage,state,credit,seek);
  cinema(true);setContentView(frame);frame.requestApplyInsets();prime();
 }
 String byline(JSONObject obj){
  return obj.optString("title")+"  ·  "+VideoFeed.source(obj);
 }
 void prime(){
  if(!active||!connected||gone)return;
  if(page==0&&wifi){
   if(videos.isEmpty()&&!videoFeed.busy())videoFeed.request(2,true);
   if(pages.isEmpty()&&!magazineFeed.busy())magazineFeed.request(2,true);
  }
  if(page==1)videoFeed.fillAhead();
  if(page==2)magazineFeed.fillAhead();
 }
 void flip(int step){
  if(pages.isEmpty()){prime();showSheet();return;}
  int n=magazineFeed.neighbor(folio,step,1);
  if(n<0){
   if(step>0){
    magazineFeed.fillAhead();
    number.setText(!connected?"网络断了":magazineFeed.busy()?"正在找新图…":"稍后再翻");
   }
   return;
  }
  issuePage=Math.max(1,issuePage+step);
  folio=n;
  showSheet();
  if(step>0||pages.size()<2)magazineFeed.request(1,false);
 }
 void showNumber(){number.setText(pages.isEmpty()?"":"第 "+issuePage+" 页");}
 FrameLayout paper;
 TextView number;
 final ThreadPoolExecutor images=new ThreadPoolExecutor(2,2,15,TimeUnit.SECONDS,new LinkedBlockingQueue<>());
 final HashMap<String,Runnable> fetches=new HashMap<>();
 boolean canWarm(){
  return connected&&active&&!gone&&(wifi||network.getRestrictBackgroundStatus()!=ConnectivityManager.RESTRICT_BACKGROUND_STATUS_ENABLED);
 }
 // Remove obsolete queued work. At most two downloads can already be running.
 void prunePhotos(Set<String> keep){
  Iterator<Map.Entry<String,Runnable>> it=fetches.entrySet().iterator();
  while(it.hasNext()){
   Map.Entry<String,Runnable> entry=it.next();
   if(!keep.contains(entry.getKey())&&images.remove(entry.getValue()))it.remove();
  }
 }
 void planPhotos(LiveFeed feed,int at,boolean preview){
  if(feed.queue.isEmpty()||gone||!active||!connected)return;
  Set<String> keep=new LinkedHashSet<>();
  int ahead=canWarm()?3:0;
  for(int d=0;d<=ahead;d++){
   int i=d==0?at:feed.neighbor(at,1,d);
   if(i<0)break;
   if(d==0&&!preview&&retryPhoto)continue;
   String url=feed.queue.get(i).optString(preview?"preview":"src");
   if(!url.isEmpty()&&(!preview||VideoFeed.validPreview(url)))keep.add(url);
  }
  prunePhotos(keep);
  for(String url:keep)loadPhoto(url,preview);
 }
 long pageStarted;
 String pendingPhoto;
 boolean retryPhoto;
 ImageView currentPhoto;
 TextView photoStatus;
 void setPhoto(ImageView view,Bitmap bitmap){
  if(Boolean.TRUE.equals(view.getTag()))view.setBackgroundColor(0xfff2f0eb);
  view.setImageBitmap(bitmap);
 }
 void loadPhoto(String url,boolean preview){
  if(cache.get(url)!=null||fetches.containsKey(url)||gone||!connected)return;
  Runnable task=()->{
   Bitmap image=MagazineImage.load(url,preview);
   ui.post(()->{
    fetches.remove(url);
    if(gone)return;
    if(image!=null)cache.put(url,image);
    if(preview){
     if(player!=null&&page==1&&image!=null)player.previewReady(url,image);
     return;
    }
    if(page!=2||!url.equals(pendingPhoto))return;
    if(image!=null){
     if(showing!=null)magazineFeed.playing(showing);
     setPhoto(currentPhoto,image);photoStatus.setText("");
     android.util.Log.i("MeiLoad","photo ready ms="+(SystemClock.elapsedRealtime()-pageStarted));
    }
    else{
     android.util.Log.w("MeiLoad","photo unavailable");
     if(connected&&showing!=null){magazineFeed.failed(showing);magazineFeed.request(1,false);}
     retryPhoto=true;
     photoStatus.setText(connected?"图片没打开，点一下重试":"网络断了，连上后再看");
    }
   });
  };
  fetches.put(url,task);
  images.execute(task);
 }
 void warmPhoto(int key){
  if(page==2&&active&&serial==key)planPhotos(magazineFeed,folio,false);
 }
 void magazine(){
  readNetwork();
  page=2;
  LinearLayout l=box(ink);
  LinearLayout bar=new LinearLayout(this);bar.setGravity(Gravity.CENTER_VERTICAL);
  bar.addView(back(cream),-2,-1);
  TextView mast=headline("生活杂志",23);mast.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);mast.setPadding(0,0,px(19),0);
  bar.addView(mast,new LinearLayout.LayoutParams(0,-1,1));add(l,bar,65);
  paper=new FrameLayout(this);fill(l,paper);
  LinearLayout foot=new LinearLayout(this);foot.setGravity(Gravity.CENTER_VERTICAL);foot.setPadding(px(20),0,px(20),0);
  number=label("",18,amber);foot.addView(number);
  TextView hint=label("往上滑，翻一页 ↑",18,0xffe6dac7);hint.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);
  foot.addView(hint,new LinearLayout.LayoutParams(0,-1,1));add(l,foot,57);
  paper.setFocusable(true);
  paper.setOnKeyListener((view,key,event)->{
   if(event.getAction()!=KeyEvent.ACTION_DOWN)return false;
   if(key!=KeyEvent.KEYCODE_DPAD_DOWN&&key!=KeyEvent.KEYCODE_DPAD_UP)return false;
   flip(key==KeyEvent.KEYCODE_DPAD_DOWN?1:-1);return true;
  });
  paper.setAccessibilityDelegate(new View.AccessibilityDelegate(){
   public void onInitializeAccessibilityNodeInfo(View v,android.view.accessibility.AccessibilityNodeInfo n){
    super.onInitializeAccessibilityNodeInfo(v,n);n.setScrollable(true);
    n.addAction(android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_FORWARD);
    n.addAction(android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_BACKWARD);
   }
   public boolean performAccessibilityAction(View v,int action,Bundle args){
    if(action!=4096&&action!=8192)return super.performAccessibilityAction(v,action,args);
    flip(action==4096?1:-1);
    if(!pages.isEmpty())v.announceForAccessibility(pages.get(folio).optString("title"));return true;
   }
  });
  paper.setOnTouchListener(new View.OnTouchListener(){
   float y,x;boolean single;
   public boolean onTouch(View v,MotionEvent e){
    if(e.getActionMasked()==0){y=e.getY();x=e.getX();single=true;}
    if(e.getPointerCount()>1)single=false;
    if(single&&e.getAction()==1&&Math.abs(e.getY()-y)>Math.max(px(48),Math.abs(e.getX()-x))){
     flip(e.getY()<y?1:-1);
    }else if(single&&e.getAction()==1&&retryPhoto&&Math.abs(e.getY()-y)<px(15)){prime();showSheet();}
    return true;
   }
  });
  root(l,ink);prime();showSheet();
 }
 void showSheet(){
  int key=++serial;pageStarted=SystemClock.elapsedRealtime();
  pendingPhoto=null;currentPhoto=null;photoStatus=null;
  paper.removeAllViews();showNumber();
  if(pages.isEmpty()){
   showing=null;retryPhoto=true;
   String hint=!connected?"网络断了，连上后再看":magazineFeed.busy()?"正在打开…":"点一下再试";
   paper.addView(label(hint,24,cream),-1,-1);return;
  }
  JSONObject p=showing=pages.get(folio);
  magazineFeed.shown(p);
  boolean market=p.has("price"),catalog=p.has("catalog"),priced=market||p.optBoolean("product");
  LinearLayout body=box(ink);paper.addView(body,-1,-1);
  FrameLayout hero=new FrameLayout(this);fill(body,hero);
  ImageView photo=new ImageView(this);photo.setScaleType(catalog||market?ImageView.ScaleType.FIT_CENTER:ImageView.ScaleType.CENTER_CROP);
  if(p.optString("src").startsWith("https://yanxuan-item.nosdn.127.net/")){
   photo.setPadding(px(10),px(10),px(10),px(10));
   photo.setTag(Boolean.TRUE);
  }
  TextView wait=label(p.optString("emoji","正在打开…"),market?100:20,cream);hero.addView(wait,-1,-1);hero.addView(photo,-1,-1);
  View shade=new View(this);shade.setBackground(new GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP,new int[]{ink,0}));
  hero.addView(shade,new FrameLayout.LayoutParams(-1,px(market||catalog?18:64),Gravity.BOTTOM));
  LinearLayout print=box(ink);print.setPadding(px(23),0,px(23),px(6));body.addView(print,-1,-2);
  LinearLayout cap=new LinearLayout(this);cap.setGravity(Gravity.CENTER_VERTICAL);
  View line=new View(this);line.setBackgroundColor(amber);cap.addView(line,px(26),px(2));
  TextView tag=label("  "+(market?"菜场一角":p.optString("kind")),18,amber);cap.addView(tag);print.addView(cap);
  TextView title=headline(p.optString("title"),p.optString("title").length()>10?26:36);title.setMaxLines(2);title.setEllipsize(android.text.TextUtils.TruncateAt.END);title.setPadding(0,px(4),0,px(9));title.setGravity(Gravity.START);print.addView(title);
  TextView story=label(market?"参考价 "+p.optString("price")+" 元/斤":p.optString("story"),priced?28:21,priced?amber:0xffeee6d8);
  story.setMaxLines(3);story.setEllipsize(android.text.TextUtils.TruncateAt.END);
  story.setGravity(Gravity.START);story.setLineSpacing(0,1.22f);if(!priced)story.setTypeface(Typeface.DEFAULT);print.addView(story);
  String source=p.optString("source","");
  TextView note=label(source,15,0xffc0b7aa);note.setTypeface(Typeface.DEFAULT);note.setPadding(0,px(11),0,0);note.setGravity(Gravity.START);print.addView(note);
  if(market&&p.has("credit")){TextView attr=label(p.optString("credit")+" · Commons #"+p.optString("id"),12,0xffbab5ae);attr.setGravity(Gravity.START);attr.setMaxLines(2);print.addView(attr);}
  if(market){
   String path="photos/"+p.optString("id")+".webp";
   Bitmap pic=cache.get(path);
   if(pic==null){pic=sheet(path);if(pic!=null)cache.put(path,pic);}
   if(pic!=null){wait.setText("");photo.setImageBitmap(pic);}
  }else if(catalog){
   String url=p.optString("src");Bitmap hit=cache.get(url);
   if(hit!=null){wait.setText("");setPhoto(photo,hit);android.util.Log.i("MeiLoad","photo memory hit");}
   else if(!connected)wait.setText("网络断了，连上后再看");
   else{
    pendingPhoto=url;currentPhoto=photo;photoStatus=wait;
   }
  }
  retryPhoto=false;warmPhoto(key);

 }
}
