package local.mei;

import android.content.SharedPreferences;
import java.io.*;
import java.util.*;
import java.util.regex.*;
import org.json.*;

/** Public Chinese video listings. Only URLs and labels are stored, never media or viewing history. */
final class VideoFeed extends LiveFeed {
    static final String NEWS="https://channel.chinanews.com.cn/video/cns/vcl/sh.shtml?pager=";
    static final String PANDA="https://api.cntv.cn/NewVideo/getVideoListByAlbumIdNew?id=VIDARHKFZ4mTgjOlp65VAu8h160704&serviceId=panda&pub=1&mode=2&p=";
    static final String VDN="https://vdn.apps.cntv.cn/api/getHttpVideoInfo.do?pid=";
    private static final Pattern SUBJECT=Pattern.compile("云海|雪景|雾凇|水墨|白鹭|飞鸟|天鹅|野鸭|丹顶鹤|梅花|金丝猴|熊猫|候鸟|红叶|瀑布|梯田|花海|莲花|落日|云雾|银杏|炊烟|风景|冬景|稻谷飘香|万寿菊|冬日限定奇观|日出|秋色|美食|小吃|非遗|手艺|老物件|老相机|老式收音机|老电视机|老式自行车|缝纫机|黑白电视机|老相机|糖画|面塑|古街|灯光秀|魔术|手影|滑稽表演|哑剧|舞龙|舞狮|秧歌|木雕|剪纸|鱼群|海豚|鸳鸯|麋鹿|松鼠|萌宠|萌态|万鸟|尽染|雪山|如画|如诗|入画|水杉|画卷|花开|初雪|烙饼|汤圆|锅贴|灯会|火烧云|粉黛|菊花|红枫|杏叶|古村|冰挂|霞光|彩林|芦苇|美景|萌趣|越冬|红嘴鸥|朱鹮|极光|绽放|舞蹈|太极|花馍|猫咪|小狗|晚霞|鹤舞|朝霞|春色|油菜花|樱花|荷花|桃花|猫猫|狗狗|小猫|柴犬|小奶猫|做饭|纸鸢|豆腐|竹编|烟花|小鹿|仙境|晒秋|龙舟|动物园|宠物猫|喵星人|风筝|老收音机|古镇|水乡|翠鸟|饺子|花灯|年糕|面点");
    private static final Pattern EXCLUDE=Pattern.compile("灾|事故|车祸|提醒|袭击|伤|病|抢|坠|救援|展销|促销|直播|市场|消费|进博|供应|新品|防范|应对|带动|带货|助农|推介|经济|发布|打卡|致富|预警|捕食|撕咬|猎杀|死亡|牺牲|风险|防冻|巡边|军|战场|价格|开幕|受困|套餐|车站|惹祸|风暴|暴雪|订单|创业|严查|案件|抓获|警|助力|赋能|亿元|流量|赠送|骗|探访企业|公司|集团|品牌|&#|http|微信|广告|扫码|开打|打架|打斗|血糖|治疗|健康|医疗|药|寒潮|老人|网红|短剧|融资|二维码|购物|优惠|中奖|赌博|赚钱|转账|收款|投资|养生|身亡|血腥|洪水|战争|身价|招商|营销|记者会|台风|海啸|地震|暴雨|洪水|冲突|武器|疫情|大赛|创收|理财|火灾|推销|下单|补贴|链接|[0-9]元");
    private static final String MP4="https://(?:poss-videocloud[.]cns[.]com[.]cn/oss/|(?:v-oss|i9)[.]cnsimg[.]net/(?:app|cspimp|glob|douyin)/)[a-zA-Z0-9/_-]{8,210}[.]mp4";
    private static final Pattern MEDIA=Pattern.compile(MP4);
    private static final Pattern LOW=Pattern.compile("流畅\"\\s*,\\s*url:\\s*\"("+MP4+")\"");
    private static final Pattern HLS=Pattern.compile("https://(?:newcntv[.]qcloudcdn[.]com|hls[.]cntv[.]lxdns[.]com)/asp/hls/main/[a-zA-Z0-9/_-]{5,150}/main[.]m3u8(?:[?]maxbr=[0-9]{1,5})?");
    // Reject audio-led programmes even if another word in the title matches a visual topic.
    private static final Pattern AUDIO=Pattern.compile("相声|快板|戏曲|评书|小品|京剧|越剧|川剧|评剧|豫剧|黄梅戏|沪剧|粤剧|昆曲|秦腔|梆子|戏迷|曲艺|滑稽戏|民歌|歌唱|演唱|歌曲|合唱|演奏|音乐会|交响|民乐|器乐|二胡|古筝|琵琶|唢呐|竹笛|配音|片头曲|口播|访谈|采访|讲座|朗诵|谈话|脱口秀|说唱|声音|讲述|解说|听力|听懂|主持人|评论员|新闻播报|演说|解读|讲解|科普|讲堂|专家|专访|访谈录|报导|科教|讲故事|连线|观察员|对话|问答|深度报道|记者带你|带你了解|知识点|分钟了解|讲坛|开讲|浅谈|解密|课堂|解析|分析师|教你|指南|背后的故事|为什么|如何|政策|产业|论坛|助力|振兴|定局|研讨|培训|技巧|推销|二维码|关注我|加群|福利|优惠|下单|链接|私信");
    private static final Pattern PREVIEW=Pattern.compile("https://(?:"+
        "p[0-9]+[.]img[.]cctvpic[.]com/(?:fmspic|photoAlbum)/|"+
        "image[.]thepaper[.]cn/depository/image/|image[.]chinanews[.]com(?:[.]cn)?/|"+
        "www[.]chinanews[.]com[.]cn/(?:(?:sh|cul)/)?shipin/|i9[.]cnsimg[.]net/|poss-videocloud[.]cns[.]com[.]cn/oss/)[a-zA-Z0-9/_-]{6,192}[.](?:jpg|jpeg|png|webp)",Pattern.CASE_INSENSITIVE);
    static boolean validPreview(String url){return url!=null&&url.length()<=260&&PREVIEW.matcher(url).matches();}
    static String preview(String url){
        String https=url.replaceFirst("^http:","https:");
        return validPreview(https)?https:"";
    }
    static boolean allowed(String s){
        return s.length()<512&&(MEDIA.matcher(s).matches()||HLS.matcher(s).matches()||VisualSource.allowed(s)||PortraitSource.allowed(s));
    }
    static boolean panda(JSONObject x){return x.optString("page").startsWith("https://live.ipanda.com/");}
    static boolean safe(String t){
        return !t.trim().isEmpty()&&!EXCLUDE.matcher(t).find()&&!UNSUITABLE.matcher(t).find()&&!AUDIO.matcher(t).find();
    }
    static boolean valid(JSONObject x){
        if(x==null||x.optString("id").isEmpty()||!allowed(x.optString("src")))return false;
        String t=x.optString("title");
        return t.length()<=58&&safe(t)&&!AUDIO.matcher(x.optString("category")).find();
    }
    static final int CCTV=0,NEWSREEL=1,PANDAS=2,SCENERY=3,KEYWORDS=4,PORTRAIT=5,WILDLIFE=6,SCENES=7,STORIES=8,DEEP=9;
    VideoFeed(SharedPreferences store,List<JSONObject> videos){
        this(store,videos,store);
    }
    VideoFeed(SharedPreferences store,List<JSONObject> videos,SharedPreferences marks){
        super(store,videos,marks,STORIES,PORTRAIT,SCENES,KEYWORDS,WILDLIFE,CCTV,DEEP,STORIES,SCENERY,SCENES,
              NEWSREEL,CCTV,PORTRAIT,STORIES,KEYWORDS,SCENES,PANDAS,CCTV,DEEP,STORIES,KEYWORDS,SCENES);
        mix=new ContentMix(true);
        restore(STORIES,SCENES,WILDLIFE,DEEP,STORIES,SCENES,STORIES,DEEP,SCENES,STORIES,SCENES);
    }
    @Override boolean accept(JSONObject item){
        if(!valid(item))return false;
        if(item.optString("category").isEmpty()){
            try{item.put("category",panda(item)?"动物":category(item.optString("title")));}
            catch(JSONException e){return false;}
        }
        return true;
    }
    @Override boolean prefer(JSONObject item){return item.optBoolean("portrait");}
    @Override String key(JSONObject o){return o.optString("id");}
    private static final Pattern PROGRAM=Pattern.compile("^\\[[^]]+\\]");
    private static final Pattern LOCATION=Pattern.compile("^(?:[一-龥]{2,6}[:：]|绚烂！)(?=.{12})");
    private static final Pattern PUNCT=Pattern.compile("[\\p{P}\\s　]+");
    private static String normalize(String title){
        String t=PROGRAM.matcher(title).replaceFirst("").trim();
        t=LOCATION.matcher(t).replaceFirst("");
        return PUNCT.matcher(t).replaceAll("").replace("玩的欢","玩得欢");
    }
    @Override String duplicate(JSONObject o){return normalize(o.optString("title"));}
    @Override String alias(JSONObject o){
        String label=duplicate(o);
        // Short subject labels can legitimately be reused by different clips.
        return label.length()<6?"":label;
    }
    @Override List<JSONObject> load(int src,int cursor,Set<String> seen)throws Exception{
        switch(src){
            case CCTV:return search(cursor,seen,prefs,TERMS,false);
            case SCENES:return search(cursor,seen,prefs,SCENE_TERMS,false);
            case STORIES:return findNews(cursor,seen,STORY_TERMS);
            case DEEP:return search(cursor,seen,prefs,DEEP_TERMS,true);
            case WILDLIFE:return wildlife(cursor,seen);
            case KEYWORDS:return findNews(cursor,seen);
            case PORTRAIT:return PortraitSource.fetch(cursor,seen);
            case SCENERY:return VisualSource.fetch(cursor,seen);
            case PANDAS:return fetch(true,cursor%5==0?0:1+(cursor-1-cursor/5)%49,seen);
            default:return fetch(false,cursor%4==0?0:1+(cursor-1-cursor/4)%99,seen);
        }
    }
    static JSONArray listing(String text)throws JSONException{
        if(!text.trim().startsWith("specialcnsdata ="))throw new JSONException("unexpected listing");
        return new JSONObject(text.substring(text.indexOf('=')+1)).getJSONArray("docs");
    }
    static String article(JSONObject item){
        String title=item.optString("title"),url=item.optString("url").replaceFirst("^http:","https:");
        if(!url.matches("https://www[.]chinanews[.]com[.]cn/(?:(?:sh|cul)/)?shipin/(?:cns(?:-d)?/)?20[0-9]{2}/[0-9]{2}-[0-9]{2}/news[0-9]{5,10}[.]shtml")
            ||title.length()>48||!safe(title)||(!SUBJECT.matcher(title).find()&&category(title).isEmpty())||EXCLUDE.matcher(title+item.optString("content")).find())return "";
        return url;
    }
    static JSONObject news(JSONObject item,String html)throws JSONException{
        String page=article(item);
        if(page.isEmpty())return null;
        Matcher low=LOW.matcher(html),other=MEDIA.matcher(html);
        String src=low.find()?low.group(1):other.find()?other.group():"";
        if(!allowed(src))return null;
        return new JSONObject().put("id",page.substring(page.lastIndexOf("news")+4,page.length()-6))
            .put("page",page).put("preview",preview(item.optString("img_cns"))).put("title",item.getString("title")).put("src",src)
            .put("category",category(item.optString("title"))).put("portrait",html.contains("width=\"448\" height=\"796\""));
    }
    static boolean publicClip(JSONObject p){
        return p.optString("guid").matches("[0-9a-f]{32}")&&safe(p.optString("title"))&&p.optString("vip_flag").equals("0")
            &&p.optString("length").matches("00:0[01]:[0-5][0-9]")&&!EXCLUDE.matcher(p.optString("title")+p.optString("brief")).find();
    }
    static JSONObject bear(JSONObject p,JSONObject stream)throws JSONException{
        String url=stream.optString("hls_url"),id=p.optString("guid");
        if(!publicClip(p)||!openStream(id,stream))return null;
        return new JSONObject().put("id",id).put("title",p.getString("title").replace("《精彩一刻》",""))
            .put("page",p.optString("url")).put("preview",preview(p.optString("image"))).put("src",url).put("category","动物");
    }
    private static boolean openStream(String id,JSONObject stream){
        String url=stream.optString("hls_url");
        if(!HLS.matcher(url).matches()||!url.contains("/"+id+"/")||!"yes".equals(stream.optString("ack"))
            ||!"1".equals(stream.optString("public")))return false;
        for(String k:new String[]{"is_invalid_copyright","is_protected","is_preview"})
            if(!"0".equals(stream.optString(k)))return false;
        return true;
    }
    static String source(JSONObject o){
        if(VisualSource.allowed(o.optString("src")))return VisualSource.label(o);
        if(PortraitSource.allowed(o.optString("src")))return PortraitSource.label(o);
        if(panda(o))return "央视熊猫频道";
        return o.optString("page").startsWith("https://tv.cctv.com/")?"央视网":"中国新闻网";
    }
    // This column publishes a different schema from the panda album. Check both
    // listing identity and stream rights, including explicit restrictions if present.
    static JSONObject wildClip(JSONObject row,JSONObject stream)throws JSONException{
        String id=row.optString("guid"),title=row.optString("title");
        if(!wildEntry(row)||!openStream(id,stream)||!title.equals(stream.optString("title")))return null;
        return new JSONObject().put("id",id).put("src",stream.getString("hls_url")).put("page",row.getString("url"))
            .put("category","动物").put("title",title).put("preview",preview(row.optString("image")));
    }
    private static boolean wildEntry(JSONObject row){
        if(row==null)return false;
        String id=row.optString("guid"),title=row.optString("title");
        return id.matches("[0-9a-f]{32}")&&row.optString("image").contains("/"+id+"-")&&validPreview(row.optString("image"))
            &&row.optString("vip_flag","0").equals("0")&&title.startsWith("《秘境之眼》")&&title.length()<=50
            &&safe(title+" "+row.optString("brief"))&&row.optString("length").matches("00:0[012]:[0-5][0-9]")
            &&row.optString("url").matches("https://tv[.]cctv[.]com/20[0-9]{2}/[0-9]{2}/[0-9]{2}/VIDE[a-zA-Z0-9]+[.]shtml");
    }
    static List<JSONObject> wildlife(int cursor,Set<String> seen)throws Exception{
        int page=1+(cursor*17)%50;
        String url="https://api.cntv.cn/NewVideo/getVideoListByColumn?id=TOPC1554187056533820&serviceId=tvcctv&p="+page+"&n=20&sort=desc";
        JSONArray list=new JSONObject(MagazineFeed.get(url)).getJSONObject("data").getJSONArray("list");
        List<JSONObject> clips=new ArrayList<>();
        int tries=0;
        for(int i=0;i<list.length()&&tries<4&&clips.size()<2&&!Thread.currentThread().isInterrupted();i++){
            JSONObject hit=list.optJSONObject(i);
            if(!wildEntry(hit)||seen.contains(hit.optString("guid")))continue;
            tries++;
            try{
                JSONObject clip=wildClip(hit,new JSONObject(MagazineFeed.get(VDN+hit.optString("guid"))));
                if(valid(clip)&&seen.add(clip.optString("id")))clips.add(clip);
            }catch(IOException|JSONException ignored){}
        }
        return clips;
    }
    // Separate cursors prevent new topics from renumbering the established searches.
    private static final String[] SCENE_TERMS=("朱鹮 巧手厨房 变脸表演 美丽乡村 天鹅湖 花样游泳 特色面食 水上芭蕾 小鹿 "+
        "花鼓灯 乡村美景 小动物 传统手工 锅贴 飞舞的精灵 谷物丰收 动物卖萌 古村落 麦田 花样跳绳 "+
        "兰花 猫头鹰 珍稀动物 绣球花 冰上芭蕾 捏面人儿 表演杂技 烙饼 荷塘 白鹳 珊瑚礁 "+
        "草原风光 田野 金秋时节 国宝卖萌 油纸伞 竹林 绝美日出 民间手艺 跳舞的鸟 炊烟 "+
        "水乡古镇 收获季节 孔雀开屏 海底世界 绘画表演 手工面条 晚霞映红 飞越中国 喜鹊").split(" ");
    private static final String[] STORY_TERMS=("火烧云 白鹭 樱桃采摘 孔雀 皮影戏 梨花盛开 航拍雪景 晒秋美景 荷塘 朝霞 "+
        "水杉 海鸥 绝美晚霞 古村落 田野 动物宝宝 牧场 采莲子 桃花盛开 秧歌 赶海 荷花盛开 麦田 "+
        "舞狮表演 梨园春色 银杏林 翩翩起舞 秋色如画 芦苇荡 秋日美景 田间地头 红枫 乡村美景 梯田云海 "+
        "观赏鱼 花式跳绳 雪山日出 晨雾 织锦 森林公园 锦鸡 羊群 油纸伞 夜色如画 农忙 萌态可掬 传统糕点 田园画卷").split(" ");
    private static final String[] DEEP_TERMS=("天鹅 美食 花海 熊猫 舞蹈 非遗 日出 乡村 雪景 动物世界 杂技 梯田 "+
        "瀑布 小吃 手艺 熊猫宝宝 云海 舞龙 古镇 候鸟 面食 荷花 丰收 舞狮").split(" ");
    private static final String[] TERMS=("动物搞笑 制作美食 竹编 滑稽杂技 喵星人 钟情老物件 水稻收割 灯光秀 大地风味 "+
        "魔术 猫咪 糖画 四季风味 哑剧 小奶猫 晒秋 手影 老式自行车 花海 果园采摘 饺子 动物趣事 皮影 企鹅 杂技 "+
        "萌态百出 剪纸 插秧 夜景 柴犬 三转一响 美食制作 盆景 赶大集 舞狮 动物宝宝 变魔术 春卷 小猫 织布 "+
        "宠物猫 东坡肉 采茶 金丝猴 老相机 梯田 冰雕 面塑 松鼠 龙舟 麦收 宠物狗 云雾 板凳龙 老收音机 "+
        "小狗 摘柿子 面点 逗趣 小丑表演 牡丹花 黑白电视机 变戏法 飞鸟 花馍 秋收 海豚 江南水乡 小熊猫 "+
        "滑稽表演 瀑布 卖萌 老物件 翠鸟 雾凇 大熊猫宝宝 二八大杠 云海 鸳鸯 "+
        "翻跟头 赶集 打铁花 荷花 猫狗趣事 采摘 葡萄园 金鱼 捏面人 乡村集市 水獭 摘苹果 "+
        "陶艺 花式跳绳 田园风光 繁花似锦 做豆腐 鹦鹉 变脸 锦鲤 采莲 舞蹈 猫咪卖萌 织锦 "+
        "老茶壶 稻田 剥玉米 拉面技艺 花灯 狗狗 乌篷船 丰收美景 红嘴鸥 晨雾 梨花 "+
        "晒谷 逗猫 盆栽 老家具 野鸭 起舞 梯田秋色 编竹篮 做年糕 漫山花开 采菱 菜园").split(" ");
    private static final Pattern IMAGE=Pattern.compile("https://[a-z0-9]+[.]img[.]cctvpic[.]com/[a-zA-Z0-9_/.-]+/([a-f0-9]{32})[-.][^/]*");
    private static final Pattern UNSUITABLE=Pattern.compile("被困|私藏|毒|杀|枪|斗殴|咬|吞|暴力|捕食|逃窜|恐怖|哀悼|下葬|受惊|悲剧|丧|袭|最后拥抱|辱|揭秘|技法讲解|选购|走红|致富|财富|收益|卖货|开店|生意|脱敏|排便|护航|降价|售卖|试驾|营销|熱销|热销|新品|销量|交易|免费|推荐|喝彩|开战|手榴弹|防骗|涨停|热议|受灾|被卡|走失|捕抓|国防|警|危|保健|犯罪|死|竞赛|争议|钢锥|追捕|捕猎|弃|杀|预告|用品|诊断|惊险|测评|点评|电商|销售|财经|故障|揭露|秘闻|剧集|星推荐|电视剧|奶粉|新闻联播|交易|峰会|失误|比拼|台海|机密|第[0-9]+集[^：]|机器狗|寻回|冲浪大赛|课程|揭秘|奖品|征集|挑战|涨价|游资|黑幕|贩卖|赌场|首映|影视剧|电影报道|一槌定音|潦草小狗|APEC|演练|出席|开幕式|诈骗|失联|传销|筹款|购买|返利|调研|煽动|追悼|惋惜|走私|天敌|虐待|逝世|偷盗|枪击|威胁|面临|虐|救|悬于|被困|盗窃|涉嫌|失踪|外墙|受虐|搜寻|失足|落水|溺水|掉进|臭水|排水口|悲痛|救出|巨型小狗|丢失|失联|异常|研学交流|网络主题|开局之年|记者采访|救治|撞车|[<>@]|生活圈|清唱|口技|诗会|动员|团伙|受骗|呼救|不幸|起火|惊魂|骚扰|拍卖|交易会|助推|[0-9]+万元|藏品鉴定|政治|政务");
    private static final Pattern[] TYPES={
        Pattern.compile("美丽乡村|乡村美景|收获季节|谷物丰收|牧场|麦田|田野|田间地头|赶海|水稻收割|稻田|农忙|乡村集市|赶集|赶大集|秋收|春耕|麦收|割麦|收割|晒谷|晒秋|插秧|田园|菜园|采摘|采莲|采菱|采茶|摘柿子|摘苹果|剥玉米|果园|葡萄园|丰收美景|梯田"),
        Pattern.compile("绣球花|荷塘|观赏鱼|兰花(?!指)|花海|繁花|荷花|牡丹|樱花|梨花|桃花|菊花|梅花(?!鹿)|油菜花|万寿菊|花开|盆栽|金鱼|锦鲤|园艺"),
        Pattern.compile("翻跟头|猫狗趣事|逗猫|哑剧|滑稽表演|滑稽杂技|小丑表演|搞笑动物|动物.*搞笑|动物.*趣事|动物.*逗趣|卖萌|萌态百出|搞笑.*猫|耍宝|撒欢|撒娇|打滚|荡秋千"),
        Pattern.compile("老茶壶|钟情老物件|老物件|老式自行车|老街.*青石|老式相机|老相机|老式收音机|老收音机|老式电视|三转一响|黑白电视机|老家具|二八大杠|永久大二八|缝纫机|老电视机"),
        Pattern.compile("花鼓灯|花样游泳|水上芭蕾|冰上芭蕾|花样跳绳|打铁花|花式跳绳|变脸|杂技|魔术|变戏法|手影|皮影|板凳龙|舞狮|舞龙|龙舟|舞蹈|太极|秧歌"),
        Pattern.compile("传统糕点|手工面条|大地风味|四季风味|美食纪|寻味中国|家常菜|巧手厨房|红烧肉|东坡肉|特色面食|美食制作|面点制作|味道]|包饺子|做春卷|拉面技艺|制作美食|小吃|美食|烙饼|汤圆|锅贴|饺子|年糕|面点|做饭|豆腐"),
        Pattern.compile("海鸥|孔雀|猫头鹰|喜鹊|锦鸡|羊群|珊瑚礁|海底世界|鹦鹉|柴犬|奶猫|小狗|狗狗|小猫|猫咪|萌宠|动物.*萌趣|动物宝宝|熊猫|金丝猴|松鼠|翠鸟|鸳鸯|企鹅|海豚|喵星人|宠物[猫狗]|动物园|天鹅|金丝猴|小鹿|候鸟|白鹭(?!洲)|越冬|丹顶鹤|红嘴鸥|水獭|朱鹮|野鸭|麋鹿|鱼群|猫猫|白鹳|萌趣|鹤舞"),
        Pattern.compile("油纸伞|传统手工|绘画表演|编竹篮|织锦|陶艺|捏面人|年画|盆景|川派盆景|紫砂壶|剪纸|糖画|面塑|竹编|刺绣|织布|冰雕|花馍|纸鸢|风筝|木雕|非遗|手艺"),
        Pattern.compile("竹林|草原风光|芦苇荡|秋色如画|森林公园|乌篷船|晨雾|云海|雾凇|繁花|花海|牡丹花|飞鸟|夜景|霞光|瀑布|如画|灯光秀|云雾|古镇|江南水乡|日出|美景|灯会|花灯|晚霞|梯田|晒秋|雪景|花开|朝霞|樱花|荷花|火烧云|桃花|山水|水墨|古街|古村|春色|油菜花|雪山|冬景|稻谷飘香|万寿菊|冬日限定奇观|尽染|如诗|仙境|红叶|水杉|银杏|画卷|菊花|日落|落日|冰挂|秋色|彩林|绽放|梅花|莲花|红枫|风景|初雪|霜花|极光")
    };
    private static final String[] LABELS={"农村","花鸟","趣味","老物件","巧表演","美食","动物","手艺","风景"};
    static String category(String t){
        if(!safe(t))return "";
        for(int i=0;i<TYPES.length;i++)if(TYPES[i].matcher(t).find())return LABELS[i];
        return "";
    }
    static String guid(JSONObject x){
        String t=x.optString("all_title");
        int d=x.optInt("durations");
        if(d<9||d>300||t.length()>110||category(t).isEmpty()
           ||(t.startsWith("《")&&!t.startsWith("《钟情老物件》")&&!t.startsWith("《秘境之眼》"))
           ||!x.optString("urllink").matches("https://tv[.]cctv[.]com/20[0-9]{2}/[0-9]{2}/[0-9]{2}/VIDE[a-zA-Z0-9]+[.]shtml"))return "";
        Matcher m=IMAGE.matcher(x.optString("imglink"));
        return m.matches()?m.group(1):"";
    }
    static JSONObject program(JSONObject x,JSONObject stream)throws JSONException{
        String id=guid(x),title=x.optString("all_title");
        if(id.isEmpty()||!openStream(id,stream)||!title.equals(stream.optString("title")))return null;
        String shortTitle=title.replaceFirst("^\\[[^]]+\\]","").trim();
        if(shortTitle.length()>48)shortTitle=shortTitle.substring(0,47)+"…";
        return new JSONObject().put("id",id).put("src",stream.getString("hls_url"))
            .put("preview",preview(x.optString("imglink"))).put("category",category(title)).put("title",shortTitle).put("page",x.getString("urllink"));
    }
    static List<JSONObject> search(int n,Set<String> seen)throws Exception{
        return search(n,seen,null,TERMS,false);
    }
    // Use each term's own page count. Visit a near page regularly, and spread
    // intermediate searches over the archive even in the first session.
    static int archivePage(int round,int topic,int depth){
        if(depth<=1||round==0&&topic<6)return 1;
        if(round%5==4)return 1+(round/5)%Math.min(depth,3);
        return 1+Math.floorMod(topic*13+(round-round/5)*37,depth);
    }
    private static List<JSONObject> search(int n,Set<String> seen,SharedPreferences store,String[] terms,boolean deep)throws Exception{
        int round=n/terms.length,topic=n%terms.length;
        String depthKey="depth-"+terms[topic];
        int depth=store==null?1:store.getInt(depthKey,deep?24:topic%3==0?12:4);
        // Earlier versions mostly searched pages 1–8. Keep a separate lane for
        // deeper results. Never restart this lane at page one on a short list.
        int page=deep?9+Math.floorMod(topic*5+round*29,Math.max(1,depth-8)):
            archivePage(round,topic,Math.min(36,depth));
        String term=java.net.URLEncoder.encode(terms[topic],"UTF-8");
        String url="https://search.cctv.com/ifsearch.php?qtext="+term+"&type=video&page="+page+"&sort=relevance";
        JSONObject result=new JSONObject(MagazineFeed.get(url));
        int total=Math.max(1,Math.min(36,result.optInt("totalpage",1)));
        if(store!=null&&depth!=total)store.edit().putInt(depthKey,total).apply();
        JSONArray hits=result.getJSONArray("list");
        List<JSONObject> out=new ArrayList<>();
        int attempts=0;
        Set<String> titles=new HashSet<>();
        for(int i=0;i<hits.length()&&attempts<4&&out.size()<3&&!Thread.currentThread().isInterrupted();i++){
            JSONObject hit=hits.optJSONObject(i);if(hit==null)continue;
            String id=guid(hit);
            if(id.isEmpty()||seen.contains(id)||!titles.add(normalize(hit.optString("all_title"))))continue;
            attempts++;
            try{
                JSONObject clip=program(hit,new JSONObject(MagazineFeed.get(VDN+id)));
                if(valid(clip)&&seen.add(id))out.add(clip);
            }catch(JSONException|IOException ignored){}
        }
        return out;
    }
    private static final String[] NEWS_TERMS=("非遗糖画 花海 小猫 老物件 小吃 竹编 舞狮 动物园 晒秋 纸鸢 老相机 小狗 "+
        "剪纸 金丝猴 饺子 手艺 灯会 海豚 梯田 缝纫机 木雕 熊猫宝宝 菊花 天鹅 日出 年糕 樱花 舞龙 花灯 翠鸟 "+
        "秋收 水獭 晒谷 采茶 翻跟头 采莲 企鹅 稻田 打铁花 赶大集 锦鲤 采摘 舞龙灯 做豆腐 雾凇 "+
        "插秧 皮影 果园 灯光秀 田园风光 麦收 红嘴鸥 赶集 金鱼 晚霞 野鸭 滑稽表演 荷花 丹顶鹤 梨花").split(" ");
    static List<JSONObject> findNews(int cursor,Set<String> seen)throws Exception{
        return findNews(cursor,seen,NEWS_TERMS);
    }
    private static List<JSONObject> findNews(int cursor,Set<String> seen,String[] topics)throws Exception{
        int round=cursor/topics.length,topic=cursor%topics.length;
        String term=topics[topic];
        int depth=topic%3==0?24:topic%3==1?9:4;
        int page=archivePage(round,topic,depth);
        JSONArray results=round%5==3?MemoryPages.search(term,page):
            MemoryPages.videoSearch(term,page);
        JSONArray docs=new JSONArray();
        for(int i=0;i<results.length();i++){
            JSONObject entry=results.optJSONObject(i);
            if(entry==null)continue;
            JSONArray titles=entry.optJSONArray("title");
            String title=(titles==null?entry.optString("title"):titles.optString(0)).replace("<em>","").replace("</em>","").trim();
            String url=entry.optString("url").replace("www.chinanews.com/","www.chinanews.com.cn/");
            if(!title.contains(term)||title.contains("<")||title.contains(">"))continue;
            JSONObject row=new JSONObject().put("title",title).put("url",url).put("img_cns",entry.optString("thumbnail_file"));
            String detail=article(row);
            if(!detail.isEmpty())docs.put(row.put("id",detail.substring(detail.lastIndexOf("news")+4,detail.length()-6)));
        }
        return resolve(false,seen,docs);
    }
    static String listingUrl(boolean animals,int page){
        return animals?PANDA+(page+1)+"&n=20&sort=desc":NEWS+page+"&pagenum=100";
    }
    private static List<JSONObject> fetch(boolean animals,int page,Set<String> seen)throws Exception{
        String text=MagazineFeed.get(listingUrl(animals,page));
        JSONArray list=animals?new JSONObject(text).getJSONObject("data").getJSONArray("list"):listing(text);
        return resolve(animals,seen,list);
    }
    static int newsPriority(JSONObject x){
        // Artwork paths are a ranking hint only. The detail page confirms format.
        String image=x.optString("img_cns");
        if(image.contains("/cspimp/")||image.contains("/app/cspvarlib/")||
           image.contains("/douyin/")||image.contains("/sh/shipin/"))return 0;
        String link=x.optString("url");
        return link.contains("/cns-d/")||link.contains("/cns/")?2:1;
    }
    private static List<JSONObject> resolve(boolean animals,Set<String> seen,JSONArray list)throws Exception{
        List<JSONObject> out=new ArrayList<>();
        List<JSONObject> candidates=new ArrayList<>();
        for(int i=0;i<list.length();i++){
            JSONObject o=list.optJSONObject(i);
            if(o!=null)candidates.add(o);
        }
        if(!animals)candidates.sort(Comparator.comparingInt(VideoFeed::newsPriority));
        int tries=0;
        for(JSONObject o:candidates){
            if(tries>=4||out.size()>=2||Thread.currentThread().isInterrupted())break;
            String url=animals?publicClip(o)?VDN+o.optString("guid"):"":article(o);
            // Once we have a usable scenic clip, prefer the next subject over
            // another landscape news report. Do not probe extra media to do so.
            if(!animals&&newsPriority(o)>0&&!out.isEmpty()&&"风景".equals(out.get(0).optString("category"))
                &&"风景".equals(category(o.optString("title"))))continue;
            if(url.isEmpty()||seen.contains(animals?o.optString("guid"):o.optString("id").replaceFirst("^883-4-","")))continue;
            tries++;
            try{
                String detail=MagazineFeed.get(url);
                JSONObject x=animals?bear(o,new JSONObject(detail)):news(o,detail);
                if(valid(x)&&seen.add(x.optString("id")))out.add(x);
            }catch(IOException|JSONException ignored){}
        }
        return out;
    }
}
