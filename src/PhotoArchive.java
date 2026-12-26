package local.mei;

import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Public China News Service photo albums. Read only the image index, no scripts or links. */
final class PhotoArchive {
    private PhotoArchive(){}
    private static final String[] KINDS={"花鸟","风光","美食","手艺"};
    private static final String[][] TOPICS={
        {"荷花","大熊猫","天鹅","牡丹花","白鹭","梅花","丹顶鹤","油菜花",
         "金丝猴","樱花","鸳鸯","桃花","小熊猫","杜鹃花","松鼠","银杏","金鱼","向日葵","海豚","锦鲤","蝴蝶","候鸟","郁金香","水仙花"},
        {"云海","古镇","梯田","长城","古桥","故宫","雪山","水乡",
         "秋收","湖光山色","晒秋","雾凇","日出","瀑布","稻田","晚霞","古村","草原","江南","古城","渔舟","云雾","红叶","雪景"},
        {"饺子","粽子","月饼","年糕","汤圆","花馍","腊八粥","青团",
         "面点","小吃","水果","采摘","年夜饭","糕点","豆腐","烧饼","拉面","柿子","枇杷","苹果园","茶园","莲藕","丰收","馒头"},
        {"年画","剪纸","竹编","花灯","糖画","刺绣","泥塑","风筝",
         "陶艺","木雕","面塑","皮影","蜡染","织锦","窗花","冰雕","灯会","舞龙","舞狮","扎染","彩灯","瓷器","苏绣","花伞"}
    };
    // Independent topic families let the magazine change subject without
    // recycling the same handful of clothing and home catalogue thumbnails.
    private static final String[] MORE_KINDS={"风光","穿搭","花鸟","旧时光","手艺","美食","家居","鞋靴"};
    private static final String[][] MORE={
        {"山花","晨曦","古街","茶山","日落","湖畔","云霞","山村","渔港","竹林","麦田","晨雾"},
        {"旗袍","民族服饰","汉服","传统服饰","唐装","围巾","民族服装","蓝印花布","棉衣","花衣","苗绣","披肩"},
        {"火烈鸟","孔雀","海鸥","锦鸡","野鸭","玉兰花","鹦鹉","海棠花","白鹳","翠鸟","芍药","朱鹮"},
        {"老物件","老照片","老相机","老式自行车","老家具","收音机","缝纫机","老街区","照相机","老电视","算盘","老胡同"},
        {"鱼灯","陶瓷","竹雕","木版画","皮影戏","漆器","景泰蓝","草编","布老虎","剪纸艺术","玻璃工艺","灯笼"},
        {"葡萄","草莓","樱桃","腊肉","莲子","茶叶","南瓜","红枣","柑橘","玉米","西瓜","枇杷采摘"},
        {"紫砂壶","茶具","木家具","花瓶","竹制品","陶器","瓷盘","茶壶","木椅","瓷碗","家具展","茶杯"},
        {"绣花鞋","布鞋","手工鞋","虎头鞋","千层底","草鞋","老布鞋","纳鞋底"}
    };
    static List<JSONObject> more(int cursor,Set<String> seen)throws Exception{
        int group=cursor%MORE.length,step=cursor/MORE.length;
        String[] terms=MORE[group];
        int topic=step%terms.length,round=step/terms.length;
        int depth=group==0||group==2||group==5?24:6;
        int page=1+(round*7+topic*5)%depth;
        List<JSONObject> out=search(terms[topic],MORE_KINDS[group],page,seen);
        if(!out.isEmpty()||Thread.currentThread().isInterrupted())return out;
        return search(terms[(topic+1)%terms.length],MORE_KINDS[group],1+round%3,seen);
    }
    private static final Pattern IMAGE=Pattern.compile("https://(?:"
        +"i2[.]chinanews[.]com[.]cn/simg/hd/20[12][0-9]/[01][0-9]/[0-3][0-9]/(?:wc[0-9]{3,4}x[0-9]{3,4}_)?"
        +"|image1[.]chinanews[.]com[.]cn/cnsupload/source/20[12][0-9]/[01][0-9]-[0-3][0-9]/4-426/"
        +")[a-fA-F0-9]{32}[.]jpe?g");
    private static final Pattern PAGE=Pattern.compile("https://www[.]chinanews[.]com[.]cn/tp/hd2011/"
        +"(20[12][0-9])/[01][0-9]-[0-3][0-9]/[0-9]{5,9}[.]shtml");
    private static final Pattern OMIT=Pattern.compile(
        "广告|销售|商家|品牌|促销|推广|店铺|价格|售卖|售价|带货|网红|扫码|二维码|直播|微信|下单|优惠|折扣|购买|车展|拍卖|模特大赛|走光|泳装|内衣|性感|暴露|比基尼|情趣|战争|纪念日|葬礼|遇难|文物鉴定|招商|走秀招募"
        +"|抢购|热销|上市|市场|生意|抢手|订单|预订|团购|万元|亿元|[0-9]元|投资|理财|药|保健|营销|商机|兑换|销售额|开业|签约|摆摊|展销|企业|增收|助农|产业|致富"
        +"|地震|台风|灾|洪|水位|淹|暴雨|受损|倒塌|救援|抢险|冲突|武器|战|军|袭击|疫情|医院|疾病|毒|伤|死|血|亡"
        +"|骗|案件|事故|失踪|遇险|危险|爆炸|火情|火警|起火|违规|违法|处罚|调查|袭人|捕杀|被困|火险|预警"
        +"|会议|开幕|发布会|论坛|赛事|比赛|大赛|运动会|车手|马拉松|演唱会|巡游|夜校|美妆|舞蹈|颁奖|商标"
        +"|荷花奖|青团员|共青团|长城汽车|热搜|点击|https?|[<>@&�]");

    static boolean validImage(String url){
        return url!=null&&url.length()<=160&&IMAGE.matcher(url).matches();
    }

    // Each album has several frames with one headline. Keep a single unseen frame.
    static List<JSONObject> parse(String html,String term,String kind,Set<String> seen)throws JSONException{
        List<JSONObject> pages=new ArrayList<>();
        String key="var docArr = ";
        int start=html.indexOf(key);
        if(start<0)return pages;
        int end=html.indexOf("];",start+key.length());
        if(end<0)return pages;
        JSONArray records=new JSONArray(html.substring(start+key.length(),end+1));
        Set<String> names=new HashSet<>(),images=new HashSet<>();
        for(int i=0;i<records.length()&&pages.size()<5;i++){
            JSONObject item=records.optJSONObject(i);
            if(item==null)continue;
            JSONArray highlighted=item.optJSONArray("title");
            String line=highlighted==null?item.optString("title"):highlighted.optString(0);
            line=line.replace("<em>","").replace("</em>","").trim();
            // Results can match only in the body, or refer to an unrelated event.
            if(!line.contains(term)||line.length()>48||OMIT.matcher(line).find())continue;
            line=line.replaceFirst("^(?:【[^】]{1,14}】|（[^）]{1,14}）)","").trim();
            if(!line.contains(term)||names.contains(line))continue;
            String src=item.optString("hd_media_file").replaceFirst("^http:","https:");
            String page=item.optString("url").replaceFirst("^http:","https:")
                .replace("www.chinanews.com/","www.chinanews.com.cn/");
            Matcher article=PAGE.matcher(page);
            if(!validImage(src)||!article.matches()||seen.contains(src)||!images.add(src))continue;
            names.add(line);
            pages.add(new JSONObject().put("src",src).put("page",page).put("title",term)
                .put("source","中国新闻网 · "+article.group(1)+"年").put("story",line)
                .put("kind",kind).put("catalog",true).put("product",false));
        }
        return pages;
    }

    private static List<JSONObject> search(String term,String kind,int page,Set<String> seen)throws Exception{
        String url="https://sou.chinanews.com.cn/search/pic?q="
            +URLEncoder.encode(term,"UTF-8")+"&pageNum="+page;
        return parse(MagazineFeed.get(url),term,kind,seen);
    }

    static List<JSONObject> fetch(int cursor,Set<String> seen)throws Exception{
        int group=cursor%KINDS.length,index=cursor/KINDS.length;
        String[] terms=TOPICS[group];
        int topic=index%terms.length,round=index/terms.length;
        // Interleave recent and older pages. Only retry once if a small archive runs out.
        int page=1+(round*7+topic*3)%24;
        List<JSONObject> pages=search(terms[topic],KINDS[group],page,seen);
        if(!pages.isEmpty()||Thread.currentThread().isInterrupted())return pages;
        return search(terms[(topic+1)%terms.length],KINDS[group],1+round%3,seen);
    }
}
