package local.mei;

import android.content.SharedPreferences;
import java.lang.reflect.Proxy;
import java.nio.file.*;
import java.time.LocalDate;
import java.util.*;
import org.json.JSONArray;
import org.json.JSONObject;

/** Run with -ea. Fixtures are synthetic. --live also uses the two production public sources. */
public class MagazineFeedTest {
    static final Map<String,Object> data=new java.util.concurrent.ConcurrentHashMap<>();
    static SharedPreferences prefs(){
        return (SharedPreferences)Proxy.newProxyInstance(SharedPreferences.class.getClassLoader(),
            new Class<?>[]{SharedPreferences.class,SharedPreferences.Editor.class},(proxy,method,args)->{
                String name=method.getName();
                if(name.equals("edit"))return proxy;
                if(name.equals("apply"))return null;
                if(name.startsWith("put")){data.put((String)args[0],args[1]);return proxy;}
                if(name.startsWith("get"))return data.getOrDefault(args[0],args[1]);
                throw new UnsupportedOperationException(name);
            });
    }
    public static void main(String[] args)throws Exception{
        String link="<a href=\"/szfgw/scdt/202612/00000000000000000000000000000000.shtml\">苏州市部分农贸市场零售均价(2026年12月18日)</a>";
        LocalDate today=LocalDate.parse("2026-12-18");
        MagazineFeed.Bulletin b=MagazineFeed.latest(link.replace("18日","19日")+link,today);
        assert b.date.equals(today);
        assert MagazineFeed.latest(link.replace("/szfgw","https://example.org/szfgw"),today)==null;
        String test="<title>苏州市部分农贸市场零售均价(2026年12月18日)</title>"+
            "<table><tr><td>单位：元<span>/500g</span></td></tr><tr><td>序号</td><td>品种</td><td>价格</td></tr>"+
            "<tr><td>1</td><td>黄瓜</td><td>5.12&ensp;</td></tr><tr><td>2</td><td>大米（袋）</td><td>50.00</td></tr></table>";
        Set<String> keys=Collections.singleton("黄瓜");
        JSONObject quote=MagazineFeed.parseMarket(test,b,keys);
        assert "5.12".equals(quote.getString("黄瓜"))&&!quote.has("大米（袋）");
        for(String bad:new String[]{test.replace("500g","公斤"),test.replace("18日","19日"),test.replace("黄瓜","苦瓜"),test.replace("5.12","0.0"),test.replace("5.12","--")})
            assert MagazineFeed.parseMarket(bad,b,keys)==null;
        assert !MagazineFeed.validImage("https://img.dpm.org.cn.invalid/Uploads/Picture/p.png");
        assert !MagazineFeed.validImage("https://i2.chinanews.com.cn/../a.png");
        String img="https://yanxuan-item.nosdn.127.net/00000000000000000000000000000000.png";
        JSONObject goods=new JSONObject().put("listPicUrl",img).put("retailPrice",19);
        JSONObject group=new JSONObject().put("category",new JSONObject().put("name","男士夹克")).put("itemList",new JSONArray().put(goods));
        JSONObject catalogue=new JSONObject().put("categoryItemList",new JSONArray().put(group));
        assert MagazineFeed.products("var json_Data="+catalogue,MagazineFeed.YX).isEmpty();
        goods.put("primaryPicUrl",img);
        assert MagazineFeed.products("var json_Data="+catalogue,MagazineFeed.YX).isEmpty();
        goods.put("primaryPicUrl",img.replace('0','1'));
        assert MagazineFeed.products("var json_Data="+catalogue,MagazineFeed.YX).size()==1;
        List<JSONObject> pages=new ArrayList<>(),credits=new ArrayList<>();
        JSONArray illustrations=VideoFeedTest.read("photo-credits");
        for(int i=0;i<illustrations.length();i++){
            JSONObject item=illustrations.getJSONObject(i);
            assert !item.has("src")&&!item.has("price");
            assert Files.size(Paths.get("assets/photos/"+item.getString("id")+".webp"))>100;
            credits.add(item);
        }
        MagazineFeed feed=new MagazineFeed(prefs(),pages,credits);
        assert pages.isEmpty();
        JSONObject current=new JSONObject().put("kind","鞋靴"),prepared=new JSONObject().put("kind","穿搭");
        JSONObject old=new JSONObject().put("kind","老画报").put("src","https://imagepphcloud.thepaper.cn/pph/image/23/444/456.jpg");
        Collections.addAll(pages,current,prepared,prepared,prepared,new JSONObject().put("kind","家居"),old);
        feed.mix.arrange(feed,0,new HashSet<>(pages.subList(2,pages.size())));
        assert pages.get(0)==current&&pages.get(1)==prepared;
        // Of the two absent groups, nostalgia now has the higher target.
        assert pages.get(2)==old&&pages.get(3).getString("kind").equals("家居");
        assert ContentMix.magazineGroup(old)==ContentMix.magazineGroup(new JSONObject().put("kind","旧时光"));
        assert ContentMix.magazineGroup(old)==ContentMix.magazineGroup(new JSONObject().put("kind","馆藏"));
        assert ContentMix.magazineGroup(current)==ContentMix.magazineGroup(new JSONObject().put("kind","穿搭").put("title","童鞋"));
        pages.clear();
        System.out.println("Magazine order, stable current/next, and price fixtures passed");
        if(args.length>0&&args[0].equals("--live")){
            for(int source=0;source<=MagazineFeed.MARKET;source++){
                List<JSONObject> items=feed.load(source,0,new HashSet<>());
                assert !items.isEmpty():"empty provider "+source;
                for(JSONObject item:items)assert feed.accept(item):item;
                System.out.println("Source "+source+" "+items.size()+" "+items.get(0).getString("title"));
            }
            for(int n:new int[]{1,2,3,4}){
                List<JSONObject> memories=MemoryPages.fetch(n);
                for(JSONObject page:memories)assert MemoryPages.validImage(page.getString("src"))&&!page.optBoolean("product");
                if(!memories.isEmpty())System.out.println("Old objects: "+memories.get(0).optString("story"));
            }
        }
    }
}
