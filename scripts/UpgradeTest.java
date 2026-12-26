package local.mei;

import android.content.SharedPreferences;
import java.util.*;
import org.json.*;

/** Exercise an actual upgrade with played, previously queued and reissued content. */
public final class UpgradeTest {
    static JSONObject clip(int id,String title)throws JSONException{
        return new JSONObject().put("src","clip/"+id).put("title",title).put("received",System.currentTimeMillis());
    }
    static class Batch extends LiveFeed {
        Batch(SharedPreferences prefs){super(prefs,new ArrayList<>(),0);restore(7);}
        boolean accept(JSONObject x){return x.has("src");}
        String alias(JSONObject x){return x.optString("title");}
        List<JSONObject> load(int source,int cursor,Set<String> seen)throws Exception{
            assert source==7&&cursor==42;
            assert seen.contains("clip/0")&&seen.contains("clip/79")&&seen.contains("clip/80");
            return Arrays.asList(clip(79,"same id"),clip(81,"name 78"),clip(82,"fresh"),clip(83,"later"));
        }
    }
    public static void main(String...args)throws Exception{
        SharedPreferences prefs=MagazineFeedTest.prefs();
        MagazineFeedTest.data.clear();
        JSONArray rows=new JSONArray();
        for(int i=0;i<80;i++)rows.put(clip(i,"name "+i));
        prefs.edit().putString("links",rows.toString()).putInt("source7",42).apply();
        RecentIds marks=new RecentIds(prefs);marks.remember("clip/80");marks.flush();
        Batch f=new Batch(prefs);
        assert f.queue.isEmpty()&&f.discarded==80;
        f.bind(Runnable::run,Runnable::run,()->0,i->{},()->true);
        f.request(2,false);
        assert f.queue.size()==2&&f.queue.get(0).optString("title").equals("fresh");
        JSONObject current=f.queue.get(0);
        f.shown(current);f.idle();
        assert f.queue.get(0)==current&&f.neighbor(0,1,1)==1;
        f.close();
        Batch next=new Batch(prefs);
        assert next.discarded==0&&next.queue.size()==1&&next.queue.get(0).optString("title").equals("later");
        assert prefs.getInt("source7",0)==43&&prefs.getInt("renewLeft",0)==119;
        MagazineFeedTest.data.clear();
        VideoFeed v=new VideoFeed(prefs,new ArrayList<>());
        assert v.alias(clip(1,"[动物世界]小猫 第一次上树！")).equals(v.alias(clip(2,"小猫第一次上树")));
        MagazineFeed m=new MagazineFeed(prefs,new ArrayList<>(),new ArrayList<>());
        JSONObject a=new JSONObject().put("src","https://i2.chinanews.com.cn/simg/hd/2026/07/27/wc930x592_0123456789abcdef0123456789abcde1.jpg").put("story","山花绽放，层林尽染");
        JSONObject b=new JSONObject(a.toString()).put("src",a.getString("src").replace("1.jpg","2.jpg")).put("story","山花绽放 层林尽染");
        assert !m.alias(a).isEmpty()&&m.alias(a).equals(m.alias(b));
        System.out.println("Legacy batch exclusion, persisted marks, reissues, cursors, tab return and restart passed");
    }
}
