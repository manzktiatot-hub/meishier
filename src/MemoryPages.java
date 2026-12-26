package local.mei;

import java.io.IOException;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Search public museum records and photo essays, never ads or sales listings. */
final class MemoryPages {
    private MemoryPages(){}
    private static final String[] LIFE=("老式收音机 自行车博物馆 相机博物馆 老电视 旧物件 老物件 " +
        "老相机 老物件 自行车博物馆 老物件 老家电 老物件博物馆 " +
        "老式缝纫机 老物件 老式电话机 收音机博物馆 老粮票 老物件 老式照相机 黑白电视机 老报纸 摩托车博物馆 老茶壶 老物件 搪瓷缸 老式收录机 老家具 老式自行车").split(" ");
    private static final String[] MUSEUM=("茶壶 照相机 方桌 茶杯 手表 木椅 提梁壶 闹钟 书桌 " +
        "紫砂壶 木桌 茶具 暖壶 电扇 水壶 收音机 挂钟 茶碗").split(" ");
    private static final Pattern OMIT=Pattern.compile("店主|议价|促销|推荐|生意|小店|翻红|价格|被抓|爆红|店铺|售卖|网店|亿元|[万千]元|消费|卖场|会员|推介|适老|企业|品牌|医院|医者|战争|军|袭击|疫情|水灾|地震|打击|牺牲|血|死|毒|骗|伤|武器|走私|案件|报警|事故|征集|竞拍|拍卖|回收|促销|扫码|微信|二维码|直播|带货|网红|市场价|售价|商机|[0-9]元|理财|保健|药|投资|适老|国家标准|电视台|电视节|酷似|考题|考生|喜剧|电视剧|点击|贷款|https?|[<>@]");
    private static final Pattern OBJECT=Pattern.compile("邮政自行车|老茶壶|老家具|摩托车|老式收音机|收音机|老电视机?|黑白电视机|自行车|缝纫机|照相机|相机|放映机|粮票|搪瓷缸|手表|电扇|儿童三轮车|老式相机|三轮车|收录机|录音机|唱片|煤油灯|算盘|老报纸|老物件|旧物件|老家电|电话机");
    private static final Pattern ARTICLE=Pattern.compile("https://www[.]chinanews[.]com[.]cn/(?:[a-z-]{2,10}/){1,3}20[12][0-9]/[0-9]{2}-[0-9]{2}/(?:news)?[0-9]{5,9}[.]shtml");
    private static final Pattern PHOTO=Pattern.compile("//i2[.]chinanews[.]com(?:[.]cn)?/simg/ypt/(20[0-9]{2}/[0-9]{6}/[a-fA-F0-9-]{6,48}_zsite[.](?:jpg|JPG|png))");
    private static final String CLOUD="/oss/20[0-9]{2}/[0-9]{2}/[0-9]{2}/chinanews/MEIZI_YUNSHI/onair/[a-zA-Z0-9]{20,48}[.]jpg";
    private static final Pattern COVER=Pattern.compile("//poss-videocloud[.]cns[.]com[.]cn("+CLOUD+")");
    private static final Pattern POSTER=Pattern.compile("//poss[-.]videocloud[.]cns[.]com[.]cn("+CLOUD+")");
    private static final String PREFIX="https://i2.chinanews.com.cn/simg/ypt/";
    private static final String CDN="https://poss-videocloud.cns.com.cn";
    private static final Pattern RECORD=Pattern.compile("https://www[.]chnmuseum[.]cn/zp/zpml/(?:[a-z0-9_]+/){0,3}[0-9]{6}//?P[0-9]{10,25}[.](?:jpg|JPG|png)");
    private static final Pattern CAPTION=Pattern.compile("class=\"pictext\"[^>]{0,240}>([^<]{2,120})<");
    private static final Pattern SOURCE=Pattern.compile("([一-龥]{2,4})\\s*(摄|供图)$");
    static boolean validImage(String url){
        return url!=null&&url.length()<=200&&(RECORD.matcher(url).matches()
            ||url.startsWith(PREFIX)&&PHOTO.matcher(url.substring(6)).matches()
            ||url.startsWith(CDN)&&COVER.matcher(url.substring(6)).matches());
    }
    private static JSONObject card(String url,String title,String text,String by,String source)throws JSONException{
        return new JSONObject().put("src",url).put("title",title).put("story",text).put("source",by)
            .put("page",source).put("kind","旧时光").put("catalog",true).put("product",false);
    }
    private static String encode(String term)throws IOException{return URLEncoder.encode(term,"UTF-8");}
    private static final String[] ARTS="年画 剪纸 刺绣 山水 花鸟 版画 木版年画 织锦 风筝 花卉 人物画 扇面 皮影 彩绘 窗花".split(" ");
    static List<JSONObject> art(int index)throws Exception{
        List<JSONObject> out=new ArrayList<>();
        museum(index,out,ARTS);
        return out;
    }
    private static void museum(int index,List<JSONObject> out)throws Exception{
        museum(index,out,MUSEUM);
    }
    private static void museum(int index,List<JSONObject> out,String[] terms)throws Exception{
        String term=terms[index%terms.length];
        int cycle=index/terms.length,number=cycle%4==0?1:1+cycle%6;
        String query="https://www.chnmuseum.cn/SearchAll?chnlslimit=75&SearchScope=DOCTITLE&TimeScope=&SortOrder=%2BRELEVANCE&SearchWord="
            +encode(term)+"&PageSize=21&PageNum="+number+"&chnls=75&classification=0&cutsize=200&notchnls=2219,72";
        JSONArray a=new JSONArray(MagazineFeed.get(query));
        int start=cycle*3;
        for(int i=0;i<a.length()&&out.size()<5;i++){
            JSONObject x=a.optJSONObject((i+start)%a.length());
            if(x==null)continue;
            String name=x.optString("dOCTITLE").replace("<em class=\"hit\">","").replace("</em>","");
            String era=x.optString("nd"),url=x.optString("slt"),page=x.optString("dOCPUBURL");
            if(!name.contains(term)||!name.matches("[一-龥A-Za-z0-9·（） ]{2,32}")||OMIT.matcher(name).find()
                ||!RECORD.matcher(url).matches()||!page.matches("https://www[.]chnmuseum[.]cn/zp/zpml/[a-z0-9_/]+[.]shtml"))continue;
            String when=era.matches("[一-龥0-9]{1,9}")?era+" · 馆藏":"馆藏";
            out.add(card(url,name.length()>10?term:name,name.length()>10?name:when,
                "中国国家博物馆"+(name.length()>10&&when.length()>2?" · "+era:""),page).put("kind",terms==ARTS?"手艺":"旧时光"));
        }
    }
    static JSONArray search(String term,int page)throws Exception{
        String listing=MagazineFeed.get("https://sou.chinanews.com.cn/search.do?q="+encode(term)+"&searchField=title&pageNum="+page);
        return parseSearch(listing);
    }
    static JSONArray videoSearch(String term,int page)throws Exception{
        return parseSearch(MagazineFeed.get("https://sou.chinanews.com.cn/search/video?q="+encode(term)+"&pageNum="+page));
    }
    private static JSONArray parseSearch(String listing)throws JSONException{
        String key="var docArr = ";
        int start=listing.indexOf(key);if(start<0)return new JSONArray();
        return new JSONArray(listing.substring(start+key.length()));
    }
    private static void news(int index,List<JSONObject> out)throws Exception{
        String term=LIFE[index%LIFE.length];
        int page=1+(index/LIFE.length)%(term.equals("老物件")?18:6);
        JSONArray a=search(term,page);
        List<JSONObject> hits=new ArrayList<>();
        // Prefer captioned photo essays to a single programme still.
        for(int i=0;i<a.length();i++){
            JSONObject x=a.optJSONObject(i);if(x==null)continue;
            String url=x.optString("url").replaceFirst("^http:","https:").replace("www.chinanews.com/","www.chinanews.com.cn/");
            JSONArray titles=x.optJSONArray("title");
            String name=(titles==null?x.optString("title"):titles.optString(0)).replace("<em>","").replace("</em>","").trim();
            if(!ARTICLE.matcher(url).matches()||!name.contains(term)||name.length()>48||OMIT.matcher(name).find()
                ||!OBJECT.matcher(name).find())continue;
            if(!term.startsWith("老")&&!term.equals("旧物件")&&!term.equals("黑白电视机")&&
                !term.equals("搪瓷缸")&&!name.contains("博物馆"))continue;
            name=name.replaceAll("获[万千百0-9]+点赞","");
            x.put("detail",url).put("headline",name);
            hits.add(x);
        }
        Collections.sort(hits,(a1,a2)->Integer.compare(rank(a1),rank(a2)));
        if(hits.size()>1)Collections.rotate(hits,-(index/LIFE.length+(index%LIFE.length==8?1:0))%hits.size());
        for(int i=0;i<Math.min(2,hits.size())&&out.size()<3;i++){
            if(Thread.currentThread().isInterrupted())return;
            JSONObject hit=hits.get(i);
            String url=hit.getString("detail"),name=hit.getString("headline");
            String html;
            try{html=MagazineFeed.get(url);}catch(IOException ex){continue;}
            Matcher title=OBJECT.matcher(name);if(!title.find())continue;
            if(url.contains("/shipin/")){
                Matcher cover=POSTER.matcher(html);
                if(cover.find())out.add(card(CDN+cover.group(1),title.group(),name,"中国新闻网 · 影像",url));
                continue;
            }
            Matcher p=PHOTO.matcher(html);
            while(p.find()&&out.size()<5){
                String image=PREFIX+p.group(1);
                String nearby=html.substring(p.end(),Math.min(p.end()+370,html.length()));
                int cut=nearby.indexOf("<img");if(cut>=0)nearby=nearby.substring(0,cut);
                Matcher caption=CAPTION.matcher(nearby);
                String text=name,by="中国新闻网";
                if(caption.find()){
                    String line=caption.group(1).replace('　',' ').trim();
                    if(OMIT.matcher(line).find())continue;
                    Matcher credit=SOURCE.matcher(line);
                    if(credit.find()&&credit.start()>0){
                        by+=" · "+credit.group(1)+" "+credit.group(2);
                        line=line.substring(0,credit.start()).trim();
                    }
                    line=line.replaceFirst("^图为","").replaceFirst("^[0-9]{1,2}月[0-9]{1,2}日，","");
                    if(line.length()>40&&line.contains("，"))line=line.substring(line.lastIndexOf('，')+1);
                    if(line.length()>=4&&line.length()<=40&&!line.contains("�"))text=line;
                }
                boolean duplicate=false;
                for(JSONObject old:out)if(old.optString("story").equals(text)||old.optString("src").equals(image))duplicate=true;
                if(duplicate||text.contains("合影")||text.contains("录制")||
                    text.matches(".*(搬迁|闭关|开馆|主题教育|授牌|开幕|名录|考察|举行|参观|游客|嘉宾|热议|回溯|忠诚|开讲|论坛).*")||
                    (!OBJECT.matcher(text).find()&&!text.matches(".*(家庭场景|家具|家庭用品|昔日|玩具|旧时|曾经|陈列|童年|旧家电|年代|展出|老式|怀旧|日用品).*"))||
                    text.matches(".*(留影|合照|外景|馆外|展厅一角).*"))continue;
                Matcher object=OBJECT.matcher(text);
                String subject=object.find()?object.group():title.group();
                if(text.contains(term)&&term.startsWith("老")&&!term.contains("物件"))subject=term;
                JSONObject result=card(image,subject,text,by,url);
                if(text.contains("年代")||text.contains("上世纪")||text.contains("现场展示")||text.contains("陈列的")||text.contains("展出的"))out.add(0,result);
                else out.add(result);
            }
        }
    }
    private static int rank(JSONObject hit){
        String url=hit.optString("detail");
        if(url.contains("/tp/"))return 0;
        return url.contains("/shipin/")?2:url.matches(".*/20(1[0-8])/.*")?3:1;
    }
    static List<JSONObject> fetch(int cursor)throws Exception{
        int n=Math.floorMod(cursor,2520);
        List<JSONObject> out=new ArrayList<>();
        boolean first=n%4==3;
        for(int attempt=0;attempt<2&&out.size()<3&&!Thread.currentThread().isInterrupted();attempt++){
            try{
                if(first==(attempt==0))museum(first?n/4:n==2?1:n,out);
                else news(first?4+LIFE.length*(n/4):n-n/4,out);
            }catch(IOException|JSONException ignored){/* Try the independent source. */}
        }
        if(out.isEmpty()&&!Thread.currentThread().isInterrupted()){
            // These broader searches also work if a particular object has too few records.
            try{museum(n%2==0?0:4,out);}catch(IOException|JSONException ignored){/* Let the feed advance. */}
        }
        return out;
    }
}
