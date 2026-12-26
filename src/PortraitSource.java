package local.mei;

import java.io.IOException;
import java.util.*;
import java.util.regex.Pattern;
import org.json.*;

/** Public vertical clips from The Paper's topic pages. No player pages or external links. */
final class PortraitSource {
    private PortraitSource() {}
    private static final String SITE="https://www.thepaper.cn/";
    // Topic IDs, not individual videos. Each request reads the current public list for one subject.
    private static final int[] TOPICS={
        5295831, // 萌兰
        208540,  // 晚霞
        301842,  // 金丝猴
        202052,  // 舞龙舞狮
        366569,  // 水獭
        80271,   // 云海
        5320995, // 大熊猫萌兰
        2149,    // 非遗
        186957,  // 天鹅
        44294,   // 日出
        359211,  // 柴犬
        963251,  // 顾绣
        382647,  // 熊猫宝宝
        776542,  // 雪后美景
        316989,  // 小熊猫
        746726   // 雾凇
    };
    private static final Pattern MEDIA=Pattern.compile("https://cloudvideo[.]thepaper[.]cn/video/[0-9a-f]{32}/sd/[a-zA-Z0-9_-]{10,140}[.]mp4");
    private static final Pattern PET=Pattern.compile("萌兰|熊猫|金丝猴|企鹅|水獭|小狗|狗狗|猫咪|小猫|柴犬|花花和叶|天鹅|松鼠|海豚");
    private static final Pattern PLAY=Pattern.compile("卖萌|撒欢|一字马|撒娇|翻滚|打滚|打滑|玩耍|玩雪|荡秋千|摸摸|滑来|逗趣|滚了|嬉戏|反向投喂|爬树|耍宝");
    private static final Pattern GENTLE=Pattern.compile("生日|长大|长得|长牙|亮相|午休|睡觉|悠闲|滚滚|可爱|萌态|萌趣|呆萌|踏春|戏水|进食|下山|宝宝|梳理|飞舞|翩翩|起舞|翻飞|游弋|舞姿|觅食|越冬|嬉水|欢乐|欢腾|悠游|看见|蹭吃|上班|遛弯|漫步|串门|递食|开饭|小家伙|美如画|小天鹅|表演");
    private static final Pattern CRAFT=Pattern.compile("顾绣|刺绣|灯彩|年画|剪纸|糖画|面塑|竹编|陶艺|花馍|鱼灯");
    private static final Pattern SHOW=Pattern.compile("舞龙|舞狮|醒狮|打铁花|盒子灯");
    private static final Pattern VIEWS=Pattern.compile("雾凇|晚霞|火烧云|云海|秋色|彩林|雪景|雪后美景|日出|银装素裹|云山雾海|花海|霞光|水墨画|美如画|如仙境|绝美日出|绝美日落|万鸟齐飞");
    private static final Pattern SKIP=Pattern.compile("焦急|意外|偷|退票|名额|去世|吐|异常|病|救|禁|磕|摔|残疾|出战|降温|限流|解雇|回应|致歉|道歉|批评|争|坦言|涉|猛兽|生食|逃|虐|尿|大打出手|揍|受困|宰|吞|可怕|暴|失|捕|险|真相|航班|飞机|高速|撞|爆|事故|疑似|投诉|拍卖|拍出|专家|医生|恶|外交|大使|局长|文旅|锦标赛|商场|引进|机能|停更|工地|赶走|流浪|紧急|报警|向导|捐款|广告|商家|门票|旅游攻略|[<>#@]");
    static boolean allowed(String url){return url!=null&&MEDIA.matcher(url).matches();}
    static String label(JSONObject item){return allowed(item.optString("src"))?"澎湃新闻":"";}
    static JSONObject clip(JSONObject x)throws JSONException{
        if(x==null||x.optBoolean("paywalled",true)||x.optBoolean("hideVideoFlag",true)
            ||x.optInt("isOutForward",-1)!=0||x.optInt("isOutForword",-1)!=0)return null;
        JSONObject v=x.optJSONObject("videos");
        if(v==null||!v.optBoolean("verticalVideo")||v.optBoolean("outLink",true)||!allowed(v.optString("url")))return null;
        int seconds=v.optInt("durationNum");
        long size=v.optLong("bytes");
        String id=x.optString("contId"),t=x.optString("name").trim();
        if(seconds<8||seconds>90||size<=0||size>20*1024*1024||!id.matches("[0-9]{6,10}")||
            t.length()>48||!VideoFeed.safe(t)||SKIP.matcher(t).find())return null;
        String category;
        if(PET.matcher(t).find()){
            if(PLAY.matcher(t).find())category="趣味";
            else if(GENTLE.matcher(t).find())category="动物";
            else return null;
        }
        else if(CRAFT.matcher(t).find())category="手艺";
        else if(SHOW.matcher(t).find())category="巧表演";
        else if(VIEWS.matcher(t).find())category="风景";
        else return null;
        return new JSONObject().put("id","paper-"+id).put("src",v.getString("url"))
            .put("preview",VideoFeed.preview(x.optString("pic"))).put("page",SITE+"newsDetail_forward_"+id).put("title",t).put("portrait",true).put("category",category);
    }
    static JSONArray listing(String html)throws JSONException{
        int marker=html.indexOf("id=\"__NEXT_DATA__\"");
        int start=html.indexOf('>',marker),end=html.indexOf("</script>",start);
        if(marker<0||start<0||end<=start)throw new JSONException("No topic data");
        return new JSONObject(html.substring(start+1,end)).getJSONObject("props").getJSONObject("pageProps")
            .getJSONObject("data").getJSONObject("data").getJSONArray("list");
    }
    // Once through all tags, start two entries later so older clips can surface too.
    static List<JSONObject> choose(JSONArray list,int round,Set<String> known)throws JSONException{
        List<JSONObject> eligible=new ArrayList<>(),clips=new ArrayList<>();
        for(int i=0;i<list.length();i++){
            JSONObject o=clip(list.optJSONObject(i));
            if(o!=null)eligible.add(o);
        }
        for(int i=0;i<eligible.size()&&clips.size()<2;i++){
            JSONObject o=eligible.get((round*2+i)%eligible.size());
            if(known.add(o.getString("id")))clips.add(o);
        }
        return clips;
    }

    private static final long COOLDOWN=15*60*1000L;
    private static volatile long retryAfter;
    static List<JSONObject> fetch(int cursor,Set<String> known)throws Exception{
        long now=System.currentTimeMillis();
        if(now<retryAfter&&retryAfter-now<=COOLDOWN)return Collections.emptyList();
        JSONArray list;
        try{
            list=listing(MagazineFeed.get(SITE+"tag/"+TOPICS[cursor%TOPICS.length]));
        }catch(IOException|JSONException unavailable){
            retryAfter=now+COOLDOWN;
            throw unavailable;
        }
        return choose(list,cursor/TOPICS.length,known);
    }
}
