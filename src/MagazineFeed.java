package local.mei;

import android.content.SharedPreferences;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.net.ssl.HttpsURLConnection;

/** Only plain text and catalog links persist. No WebView or login. */
final class MagazineFeed extends LiveFeed {
    static final String CITY="https://fg.suzhou.gov.cn";
    static final String LIST=CITY+"/szfgw/scdt/nav_list.shtml";
    static final int MEMORIES=0,COVERS=1,HOME=2,SHOES=3,CLOTHES=4,DAILY=5,MUSEUM=6,MARKET=7,ALBUMS=8,ARTS=9,LIFE=10,FURNITURE=11;
    private final Map<String,JSONObject> photos=new LinkedHashMap<>();

    MagazineFeed(SharedPreferences store,List<JSONObject> pages,List<JSONObject> credits){
        this(store,pages,credits,store);
    }
    MagazineFeed(SharedPreferences store,List<JSONObject> pages,List<JSONObject> credits,SharedPreferences marks){
        super(store,pages,marks,LIFE,ALBUMS,CLOTHES,DAILY,ALBUMS,MEMORIES,LIFE,FURNITURE,ALBUMS,SHOES,ARTS,LIFE,
              MARKET,ALBUMS,COVERS,LIFE,CLOTHES,HOME,ALBUMS,DAILY,MUSEUM,LIFE,ALBUMS,SHOES,LIFE,MEMORIES);
        for(JSONObject photo:credits)photos.put(photo.optString("title"),photo);
        mix=new ContentMix(false);
        restore(LIFE,ALBUMS,ARTS,LIFE,ALBUMS,FURNITURE,LIFE,ALBUMS,LIFE,ARTS,ALBUMS,LIFE);
    }
    @Override boolean accept(JSONObject item){
        if(item.optString("title").isEmpty()||item.optString("source").isEmpty())return false;
        if(item.has("price")){
            JSONObject photo=photos.get(item.optString("title"));
            return photo!=null&&photo.optString("id").equals(item.optString("id"));
        }
        return item.optBoolean("catalog")&&validImage(item.optString("src"));
    }
    @Override String key(JSONObject o){return o.has("price")?"food-"+o.optString("id"):o.optString("src");}
    private static final Pattern PUNCT=Pattern.compile("[\\p{P}\\s　]+");
    private static final Pattern GOODS=Pattern.compile("宜家中国 · [0-9]{8}");
    @Override String alias(JSONObject o){
        String src=o.optString("src");
        if(PhotoArchive.validImage(src)){
            String label=PUNCT.matcher(o.optString("story")).replaceAll("");
            if(label.length()>=5)return "album-"+label;
        }
        if(GOODS.matcher(o.optString("source")).matches())return o.optString("source");
        if(o.optBoolean("product")&&!src.isEmpty()){
            // Product names like 女士长裤 are shared by many different items.
            String name=src.substring(src.lastIndexOf('/')+1);
            int query=name.indexOf('?');
            if(query>0)name=name.substring(0,query);
            if(name.length()>14)return o.optString("source")+"-"+name;
        }
        return "";
    }
    @Override String duplicate(JSONObject o){
        String group=alias(o);
        return group.isEmpty()?key(o):group;
    }
    @Override List<JSONObject> load(int src,int cursor,Set<String> seen)throws Exception{
        List<JSONObject> items;
        switch(src){
            case LIFE:items=PhotoArchive.more(cursor,seen);break;
            case FURNITURE:items=catalogue(get(IKEA+EXTRA[cursor%EXTRA.length]+"/"),true);break;
            case ALBUMS:items=PhotoArchive.fetch(cursor,seen);break;
            case ARTS:items=MemoryPages.art(cursor);break;
            case MEMORIES:items=MemoryPages.fetch(cursor);break;
            case COVERS:items=OldIssues.fetch(cursor);break;
            case SHOES:items=products(get(YG),YG);break;
            case DAILY:items=products(get(YX+SECTIONS[cursor%SECTIONS.length]),YX);break;
            case CLOTHES:items=products(get(NK+CLOTHING[cursor%CLOTHING.length]),NK);break;
            case MUSEUM:items=catalogue(get(PALACE+ROOMS[cursor%ROOMS.length]+".html"),false);break;
            case MARKET:items=market();break;
            default:items=catalogue(get(IKEA+CATEGORIES[cursor%CATEGORIES.length]+"/"),true);
        }
        List<JSONObject> records=new ArrayList<>(items);
        if(src!=MEMORIES)Collections.shuffle(records);
        List<JSONObject> out=new ArrayList<>();
        Set<String> names=new HashSet<>();
        for(JSONObject o:records){
            if(seen.contains(key(o)))continue;
            if(src!=COVERS&&!names.add(o.optString(src==MEMORIES||src==ALBUMS||src==LIFE?"story":"title")))continue;
            out.add(o);
            if(out.size()>=(src==ALBUMS||src==LIFE?5:src==COVERS||src==MUSEUM||src==MARKET?2:3))break;
        }
        return out;
    }
    // Only the illustration and credit are bundled. No market page exists until a real
    // price bulletin matches the weight unit and the food names.
    private List<JSONObject> market()throws Exception{
        List<JSONObject> out=new ArrayList<>();
        if(photos.isEmpty())return out;
        LocalDate today=LocalDate.now(ZoneId.of("Asia/Shanghai"));
        JSONObject quote=new JSONObject(prefs.getString("quote","{}"));
        if(!today.toString().equals(prefs.getString("checked",""))||quote.length()==0){
            Bulletin b=latest(get(LIST),today);
            if(b==null)return out;
            if(!b.date.toString().equals(quote.optString("date"))){
                quote=parseMarket(get(CITY+b.path),b,photos.keySet());
                if(quote==null)return out;
            }
            prefs.edit().putString("checked",today.toString()).putString("quote",quote.toString()).apply();
        }
        for(String title:photos.keySet())if(quote.has(title)){
            JSONObject page=new JSONObject(photos.get(title).toString());
            out.add(page.put("price",quote.getString(title)).put("source",quote.getString("source")));
        }
        return out;
    }

    static final class Bulletin{
        final String path;
        final LocalDate date;
        Bulletin(String path,LocalDate date){this.path=path;this.date=date;}
        String label(){return date.getYear()+"年"+date.getMonthValue()+"月"+date.getDayOfMonth()+"日";}
    }
    private static final String REPORT="苏州市部分农贸市场零售均价";
    private static final Pattern LINK=Pattern.compile("<a\\b[^>]*href=[\"'](/szfgw/scdt/[0-9]{6}/[a-f0-9]{32}\\.shtml)[\"'][^>]*>\\s*"+REPORT+"[（(](\\d{4})年(\\d{1,2})月(\\d{1,2})日[）)]",Pattern.CASE_INSENSITIVE);
    static Bulletin latest(String html,LocalDate today){
        Matcher m=LINK.matcher(html); Bulletin best=null;
        while(m.find()){
            try{
                LocalDate d=LocalDate.of(Integer.parseInt(m.group(2)),Integer.parseInt(m.group(3)),Integer.parseInt(m.group(4)));
                if(!d.isAfter(today)&&(best==null||d.isAfter(best.date)))best=new Bulletin(m.group(1),d);
            }catch(java.time.DateTimeException ignored){}
        }
        return best;
    }
    // Only exact food labels from the bundled jin-priced list. Do not import
    // per-bottle cooking oil or per-bag rice that share the report's overall heading.
    private static final Pattern TABLE=Pattern.compile("(?is)<table\\b[^>]*>(.*?)</table>");
    private static final Pattern ROW=Pattern.compile("(?is)<tr\\b[^>]*>(.*?)</tr>");
    private static final Pattern COL=Pattern.compile("(?is)<td\\b[^>]*>(.*?)</td>");
    private static final Pattern SPACES=Pattern.compile("(?is)<[^>]*>|&(?:ensp|nbsp|emsp);|[\\s\\u00a0\\u3000\\u2000-\\u200b]");
    static JSONObject parseMarket(String html,Bulletin bulletin,Set<String> names) throws JSONException{
        if(names.isEmpty())return null;
        String day=Pattern.quote(Integer.toString(bulletin.date.getYear()))+"年0?"+bulletin.date.getMonthValue()+"月0?"+bulletin.date.getDayOfMonth()+"日";
        if(!Pattern.compile("(?is)<title>\\s*"+REPORT+"[（(]"+day+"[）)]").matcher(html).find())return null;
        Matcher table=TABLE.matcher(html);
        while(table.find()){
            Matcher rows=ROW.matcher(table.group(1));
            boolean unit=false,header=false;
            JSONObject out=new JSONObject();
            while(rows.find()){
                Matcher cells=COL.matcher(rows.group(1));
                ArrayList<String> columns=new ArrayList<>();
                while(cells.find())columns.add(SPACES.matcher(cells.group(1)).replaceAll(""));
                if(columns.size()==1&&columns.get(0).endsWith("单位：元/500g")){unit=true;continue;}
                if(!unit||columns.size()!=3)continue;
                if(columns.equals(Arrays.asList("序号","品种","价格"))){header=true;continue;}
                String key=columns.get(1),value=columns.get(2);
                if(!header||!columns.get(0).matches("[0-9]{1,3}")||!names.contains(key))continue;
                if(out.has(key)||!value.matches("[0-9]{1,3}([.][0-9]{1,2})?")||Double.parseDouble(value)<=0)return null;
                out.put(key,value);
            }
            if(out.length()==names.size()){
                return out.put("source","苏州部分农贸市场均价 · "+bulletin.label())
                    .put("date",bulletin.date.toString()).put("report",CITY+bulletin.path);
            }
        }
        return null;
    }

    static final String PALACE="https://www.dpm.org.cn/subject_600/collection/p/";
    static final String IKEA="https://www.ikea.cn/cn/zh/cat/";
    static final String[] CATEGORIES={"hua-ping-10776","yi-zi-fu002","cha-ji-he-bian-zhuo-10705","deng-zi-22659","ta-jiao-deng-he-ti-zi-20611","zhi-wu-10779","bei-zi-he-ma-ke-bei-16045","tai-deng-10732","tan-zi-he-xiu-xian-tan-20528","chuang-lian-10700","mao-jin-20520","bao-dai-16248","shu-gui-10382","shi-nei-hua-pen-10778","men-dian-10698","jing-zi-20489","di-tan-10653","chuang-shang-yong-pin-10651","sha-fa-fu003","zhen-tou-20533"};
    private static final String[] EXTRA={"can-zhuo-21825","yi-dian-20542","er-tong-zhuo-18768","chu-wu-deng-59248",
        "xiu-xian-yi-53257","can-zhuo-yi-zu-he-19145","yi-tao-25223","can-ting-deng-59245","hu-wai-chang-deng-47386","zhen-pi-fu-shou-yi-10696"};
    static final int[] ROOMS={15,16,17,19,14,12,18,1};
    private static final Pattern OBJECT=Pattern.compile("<img src=\"(https://img[.]dpm[.]org[.]cn/Uploads/Picture/[a-zA-Z0-9/_.-]{8,160})\" title=\"([一-龥0-9·-]{2,17})\"");
    private static final Pattern ERA=Pattern.compile("class=\"h16 t2\">([^<>]{1,24})<");
    private static final Pattern CARD=Pattern.compile("href=\"https://www[.]ikea[.]cn/cn/zh/p/([a-z0-9-]{2,150})-([0-9]{8})/\"");
    private static final Pattern SPEC=Pattern.compile("class=\"i-product-card-main__spec\">([^<>]{1,64})<");
    private static final Pattern PRICE=Pattern.compile("class=\"i-price__sr-text\">¥\\s*([0-9,.]{1,12})<");
    private static final String FILES="https://file.app.ikea.cn/cn/zh/images/products/";
    static boolean validImage(String url){
        if(PhotoArchive.validImage(url)||MemoryPages.validImage(url)||OldIssues.validImage(url))return true;
        if(url.length()<=360&&!url.contains("..")&&OTHER_IMAGES.matcher(url).matches())return true;
        return (url.startsWith("https://img.dpm.org.cn/Uploads/Picture/")||url.startsWith(FILES))
            &&url.length()<=280&&!url.contains("..")&&url.matches("https://[a-z.]+/[a-zA-Z0-9/_-]+[.](?:jpg|png|jpeg|webp)");
    }
    static List<JSONObject> catalogue(String html,boolean ikea)throws JSONException{
        List<JSONObject> result=new ArrayList<>();
        Matcher m=(ikea?CARD:OBJECT).matcher(html);
        Set<String> titles=new HashSet<>();
        while(m.find()&&result.size()<32){
            String src,title,story,label,kind;
            if(ikea){
                int end=html.indexOf("</a>",m.end());
                if(end<0||end-m.end()>18000)continue;
                String block=html.substring(m.end(),end);
                Matcher desc=SPEC.matcher(block),price=PRICE.matcher(block);
                if(!desc.find()||!price.find())continue;
                title=desc.group(1).split("[,，]")[0].trim();
                if(!title.matches("[一-龥]{2,10}")||!price.group(1).matches("[0-9]{1,3}(?:,?[0-9]{3})?(?:[.][0-9]{2})?"))continue;
                int start=html.indexOf(FILES+m.group(1)+"__");
                if(start<0)continue;
                int stop=html.indexOf('"',start);
                if(stop<0||stop-start>280)continue;
                src=html.substring(start,stop);
                story="参考价 "+price.group(1).replaceFirst("[.]00$","")+" 元";kind="家居";
                label="宜家中国 · "+m.group(2);
            }else{
                src=m.group(1);title=m.group(2);
                if(!title.matches(".*[瓶花盘碗炉杯罐壶盒扇盏瓷绣琴衣袍佩猫犬狗鸟竹梅兰玉桃鱼莲鹤龙凤竹菊荷蝶雀香茶画图].*"))continue;
                Matcher era=ERA.matcher(html.substring(m.end(),Math.min(html.length(),m.end()+450)));
                String period=era.find()?era.group(1).trim():"";
                story=period.matches("[一-龥]{1,10}")?period+" · 故宫博物院藏":"故宫博物院藏";
                label="故宫博物院 · 数字文物";kind="馆藏";
            }
            if(!validImage(src)||!titles.add(ikea?src:title))continue;
            result.add(new JSONObject().put("src",src).put("title",title).put("story",story)
                .put("source",label).put("kind",kind).put("catalog",true).put("product",ikea));
        }
        return result;
    }
    static final String YX="https://you.163.com/item/list?categoryId=";
    static final String YG="https://www.yougou.com/";
    static final String NK="https://www.nike.com.cn/w/womens-";
    static final String[] SECTIONS={"1010000","109243029","1043000","1005000","1013001","1011000"};
    static final String[] CLOTHING={"skirts-5e1x6z6l819","jackets-5e1x6z5sac5","pants-305mez5e1x6","long-sleeve-tops-3e5jmz5e1x6z9q9kx"};
    private static final Pattern OTHER_IMAGES=Pattern.compile("https://(?:yanxuan-item[.]nosdn[.]127[.]net/[a-f0-9]{32}[.]png[?]imageView&thumbnail=640x640&quality=85|i[1-9][.]ygimg[.]cn/pics/[a-zA-Z0-9/_-]+[.]jpg(?:[?][0-9])?|static[.]nike[.]com[.]cn/a/images/[a-zA-Z0-9/_.,+-]+[.](?:png|jpg))");
    private static final Pattern SHOE=Pattern.compile("title=\"([一-龥 ]{2,16})\"[^>]{0,100}>\\s*[^<]{0,80}</a>\\s*</p>\\s*<div class=\"price-wrap\">[^<]{0,100}<div>[^<]{0,100}<span>[^<]{1,12}</span>\\s*</div>\\s*<div class=\"collect\"[^>]{1,450}src=\"(//i[^\"]{1,200})\" price=\"([0-9.]{1,9})\"");
    private static final Pattern PHOTO=Pattern.compile("https://static[.]nike[.]com[.]cn/a/images/[^ \"<>]{1,330}?[.](?:png|jpg)");
    private static final Pattern TAG=Pattern.compile("data-testid=\"product-price(?:-reduced)?\">¥([0-9,.]+)<");
    private static final Pattern GARMENT=Pattern.compile("product-card__subtitle\"[^>]*>[^<]{0,90}?(半身裙|连衣裙|短裙|裙裤|长裙|外套|夹克|长袖上衣|长裤|运动裤|短裤|马甲|开衫|卫衣|风衣)<");
    static List<JSONObject> products(String html,String vendor)throws JSONException{
        List<JSONObject> result=new ArrayList<>();
        if(vendor.equals(YX)){
            int start=html.indexOf("var json_Data=");
            if(start<0)return result;
            JSONArray groups=new JSONObject(html.substring(start+14)).getJSONArray("categoryItemList");
            for(int i=0;i<groups.length();i++){
                JSONObject group=groups.getJSONObject(i);
                String title=group.getJSONObject("category").optString("name");
                if(!title.matches("男士(衬衫|夹克|外套|卫衣|长裤|牛仔裤|毛衫|防晒衣)|女士(运动鞋|户外服)|童鞋|外套|裙装|儿童鞋|儿童床品|雨具伞具|便携桌椅|挂烫机|吹风机|洗地机|剃须刀|电熨斗|四件套|枕头|盖毯|床褥|枕套|被子|毯子|扫把拖把|清洁用具|厨房纸品|洗衣液"))continue;
                JSONArray list=group.optJSONArray("itemList");if(list==null)continue;
                for(int k=0;k<Math.min(list.length(),5);k++){
                    JSONObject item=list.getJSONObject(k);
                    // List pictures can contain banners and coupons embedded in the pixels.
                    // Only use the separate transparent product picture.
                    String cutout=item.optString("primaryPicUrl");
                    if(!cutout.endsWith(".png")||cutout.equals(item.optString("listPicUrl")))continue;
                    addProduct(result,cutout+"?imageView&thumbnail=640x640&quality=85",title,item.optString("retailPrice"),"网易严选",
                        title.endsWith("鞋")?"鞋靴":title.matches(".*(衫|裤|夹克|外套|衣|户外服|裙装)")?"穿搭":
                        title.matches("挂烫机|吹风机|洗地机|剃须刀|电熨斗")?"家电":"日用");
                }
            }
        }else if(vendor.equals(YG)){
            Matcher m=SHOE.matcher(html);
            while(m.find()&&result.size()<60){
                String name=m.group(1).replace(" ","").replace("满帮鞋","鞋");
                if(name.matches("[一-龥]{0,6}(鞋|靴)"))addProduct(result,"https:"+m.group(2),name,m.group(3),"优购","鞋靴");
            }
        }else if(vendor.equals(NK)){
            int offset=0;
            while((offset=html.indexOf("<figure",offset))>=0&&result.size()<36){
                int end=html.indexOf("</figure>",offset);if(end<0)break;
                String card=html.substring(offset,end);offset=end+9;
                Matcher photo=PHOTO.matcher(card),tag=TAG.matcher(card),name=GARMENT.matcher(card);
                if(photo.find()&&tag.find()&&name.find())addProduct(result,photo.group(),"女士"+name.group(1),tag.group(1),"耐克中国","穿搭");
            }
        }
        return result;
    }
    private static void addProduct(List<JSONObject> list,String src,String title,String price,String source,String kind)throws JSONException{
        price=price.replace(",","").replaceFirst("[.]0+$","");
        if(!validImage(src)||!price.matches("[0-9]{1,5}([.][0-9]{1,2})?")||Double.parseDouble(price)<=0)return;
        list.add(new JSONObject().put("title",title).put("src",src).put("story","参考价 "+price+" 元")
            .put("kind",kind).put("catalog",true).put("product",true).put("source",source));
    }
    static String get(String url) throws IOException{
        HttpsURLConnection connection=(HttpsURLConnection)new URL(url).openConnection();
        try{
            connection.setInstanceFollowRedirects(false);
            connection.setConnectTimeout(5000);
            connection.setReadTimeout(6500);
            connection.setRequestProperty("User-Agent","Meishier/1.5.1 (personal reader)");
            if(connection.getResponseCode()!=200)throw new IOException("Source unavailable");
            try(InputStream in=connection.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){
                byte[] buf=new byte[8192]; int n;
                while((n=in.read(buf))!=-1){
                    if(Thread.currentThread().isInterrupted()||out.size()+n>1250000)throw new IOException("Response interrupted or oversized");
                    out.write(buf,0,n);
                }
                return out.toString("UTF-8");
            }
        }finally{connection.disconnect();}
    }
}
