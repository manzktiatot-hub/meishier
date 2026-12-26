package local.mei;
import java.nio.file.*;
import java.util.*;
import org.json.*;

public final class VideoFeedTest {
 static JSONArray read(String f)throws Exception{
  return new JSONArray(new String(Files.readAllBytes(Paths.get("assets",f+".json")),"UTF-8"));
 }
 public static void main(String[] args)throws Exception{
  // The Honor display has a 128px navigation bar below the video.
  int width=1200,height=2652-128;
  for(int[] size:new int[][]{{1920,1080},{1440,1080},{1080,1080},{1080,1920},{720,1600}}){
   int w=size[0],h=size[1];
   float scale=VideoLayout.scale(width,height,w,h);
   if(w>=h){
    float visible=width/(w*scale);
    assert visible>=0.91999f&&visible<=1&&scale*h<=height;
    if(w==h)assert Math.round(scale*w)==width;
    if(w==1920)assert Math.round(scale*h)==734;
    if(w==1440)assert visible>0.96f&&visible<1;
   }
   else assert Math.round(scale*w)>=width&&Math.round(scale*h)>=height;
  }
  for(String name:new String[]{"video","catalog","issue","goods"})assert !Files.exists(Paths.get("assets",name+".json"));
  List<JSONObject> queue=new ArrayList<>();
  VideoFeed feed=new VideoFeed(MagazineFeedTest.prefs(),queue);
  assert queue.isEmpty();
  String name="[动物世界]搞笑动物抓痒合集",id="00000000000000000000000000000000";
  JSONObject hit=new JSONObject().put("all_title",name).put("urllink","https://tv.cctv.com/2026/12/20/VIDE123.shtml")
   .put("durations",80).put("imglink","https://p3.img.cctvpic.com/fmspic/2026/12/21/"+id+"-1.jpg");
  String hls="https://newcntv.qcloudcdn.com/asp/hls/main/0303000a/3/default/"+id+"/main.m3u8?maxbr=2048";
  JSONObject stream=new JSONObject().put("title",name).put("hls_url",hls)
   .put("ack","yes").put("public","1").put("is_preview","0").put("is_protected","0").put("is_invalid_copyright","0");
  assert VideoFeed.program(hit,stream).getString("category").equals("趣味");
  assert VideoFeed.validPreview(VideoFeed.program(hit,stream).getString("preview"));
  assert !VideoFeed.validPreview("https://image.chinanews.com.evil.cn/poster/test.jpg");
  assert !VideoFeed.validPreview("https://image.chinanews.com/x/../poster.jpg");
  assert VideoFeed.category("水稻收割 晒秋").equals("农村");
  assert VideoFeed.category("锦鲤游弋").equals("花鸟");
  for(String title:new String[]{"专家讲解牡丹花","乡村集市扫码优惠","美食课堂","带你了解海豚","科普小狗知识点"})
   assert VideoFeed.category(title).isEmpty();
  Set<Integer> depths=new HashSet<>();
  for(int i=0;i<50;i++)depths.add(VideoFeed.archivePage(i,8,36));
  assert depths.size()==36;
  JSONObject wild=new JSONObject().put("title","《秘境之眼》 小麂 20250215").put("url",hit.getString("urllink"))
   .put("length","00:01:54").put("guid",id).put("image",hit.getString("imglink"));
  JSONObject meta=new JSONObject(stream.toString()).put("title",wild.getString("title"));
  assert VideoFeed.valid(VideoFeed.wildClip(wild,meta));
  assert VideoFeed.wildClip(wild.put("vip_flag","1"),meta)==null;
  assert VideoFeed.wildClip(wild.put("vip_flag","0"),meta.put("is_protected","1"))==null;
  assert VideoFeed.program(hit,stream.put("is_preview","1"))==null;
  assert VideoFeed.guid(hit.put("all_title",name+"扫码领优惠")).isEmpty();
  for(String t:new String[]{"相声《熊猫》","动物搞笑 小品","黄梅戏《女驸马》","京剧《卖萌》","小狗配音","小猫的声音","滑稽戏","演唱《老相机》","投资老物件","熊猫宝宝直播带货"})assert VideoFeed.category(t).isEmpty():t;
  for(String t:new String[]{"滑稽表演","老式自行车","幽默哑剧","小猫开冰箱","卖萌的小狗","巧手厨房","面塑","手影"})assert !VideoFeed.category(t).isEmpty():t;
  for(String t:new String[]{"喵星人","宠物猫","灯光秀","云雾","四季风味","滑稽杂技","花海","老收音机"})assert !VideoFeed.category(t).isEmpty():t;
  for(String t:new String[]{"小狗涉嫌盗窃","小猫掉进水沟","小猫外墙施救","老相机涨价","企鹅面临威胁","演练穿行花海"})assert VideoFeed.category(t).isEmpty():t;
  assert feed.duplicate(new JSONObject().put("title","滑稽表演")).equals(feed.duplicate(new JSONObject().put("title","《滑稽表演》")));
  assert VideoFeed.newsPriority(new JSONObject().put("img_cns","https://image.chinanews.com/cspimp/test.jpg"))<VideoFeed.newsPriority(new JSONObject().put("url","/cns-d/"));
  assert VideoFeed.guid(hit.put("all_title",name).put("durations",301)).isEmpty();
  assert VideoFeed.guid(hit.put("durations",30).put("urllink","https://tv.cctv.com.fake.cn/2026/12/21/VIDE123.shtml")).isEmpty();
  for(String bad:new String[]{"http://a.cn/clip.mp4","https://v-oss.cnsimg.net.example.org/a/a.mp4","https://i9.cnsimg.net/app/../../path/file.mp4"})
   assert !VideoFeed.allowed(bad);
  JSONObject f=new JSONObject().put("title","山水如画").put("url","https://www.chinanews.com.cn/sh/shipin/2026/12-21/news1078582.shtml");
  String url="https://i9.cnsimg.net/app/gce-gsh/2026/12-21/rdp5vjne.mp4";
  assert VideoFeed.news(f,url).getString("id").equals("1078582");
  assert VideoFeed.news(f.put("content","扫码带货"),url)==null;
  System.out.println("No bundled lists, sizing, visual criteria and link checks passed");
  if(args.length>0){
   Set<String> ids=new HashSet<>();
   for(int provider:new int[]{VideoFeed.CCTV,VideoFeed.PANDAS,VideoFeed.NEWSREEL,VideoFeed.SCENERY,VideoFeed.KEYWORDS}){
    boolean found=false;
    for(int n=0;n<4&&!found;n++){
     List<JSONObject> clips=feed.load(provider,n,new HashSet<>(ids));
     for(JSONObject clip:clips){
      assert VideoFeed.valid(clip):clip;
      if(!ids.add(clip.getString("id")))continue;
      if(provider==VideoFeed.SCENERY)assert clip.getBoolean("portrait");
      System.out.println(provider+" "+VideoFeed.source(clip)+" "+clip.getString("title"));found=true;
     }
    }
    assert found:"empty source "+provider;
   }
   List<JSONObject> portrait=Collections.emptyList();
   try{portrait=feed.load(VideoFeed.PORTRAIT,0,new HashSet<>());}
   catch(java.io.IOException e){System.out.println("Optional feed unavailable: "+e.getMessage());}
   for(JSONObject clip:portrait)assert VideoFeed.valid(clip)&&clip.getBoolean("portrait");
   System.out.println("Optional vertical feed: "+portrait.size());
   List<JSONObject> old=VideoFeed.search(5,new HashSet<>());
   System.out.println("Nostalgia query: "+old.size());
  }
 }
}
