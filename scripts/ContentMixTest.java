package local.mei;

import java.util.*;
import org.json.JSONObject;

/** Exercise the actual asynchronous queue, including bursts and a source outage. */
public final class ContentMixTest {
    private static final String[] PAGES={"穿搭","鞋靴","家居","日用","菜场","旧时光","老画报","馆藏","花鸟","风光","手艺"};
    private static final String[] CLIPS={"动物","趣味","风景","美食","手艺","老物件","农村","花鸟"};
    private static class Fixture extends LiveFeed {
        final boolean video;
        int next;
        boolean limited;
        Fixture(boolean video){
            super(MagazineFeedTest.prefs(),new ArrayList<>(),0,1);
            this.video=video;mix=new ContentMix(video);
            restore();
        }
        boolean accept(JSONObject x){return x.has("src");}
        JSONObject item(int g)throws Exception{
            JSONObject x=new JSONObject().put("src","fixture-"+next++).put("title","图"+next);
            if(video)x.put("category",CLIPS[g]).put("portrait",next%3==0);
            else if(g==4)x.put("price","2");
            else x.put("kind",PAGES[g]);
            return x;
        }
        List<JSONObject> load(int src,int cursor,Set<String> seen)throws Exception{
            int[] groups=video?new int[]{2,0,3,1,4,0,6,1,5,3,0,2,7,4,6,0,2,1,7,6}:
                new int[]{0,5,2,1,3,8,6,9,10,4,0,7,9,3,1,8,10,9,8,4};
            int g=limited?5:groups[(cursor*2+src)%groups.length];
            return Arrays.asList(item(g),item(g),item(g));
        }
    }
    private static void run(boolean video)throws Exception{
        MagazineFeedTest.data.clear();
        Fixture f=new Fixture(video);
        Deque<Runnable> jobs=new ArrayDeque<>();
        int[] index={0},counts=new int[video?8:9];
        f.bind(jobs::add,jobs::add,()->index[0],n->index[0]=n,()->true);
        f.request(15,false);
        while(!jobs.isEmpty())jobs.remove().run();
        f.shown(f.queue.get(0));
        int run=0,max=0,last=-1;
        Set<String> shown=new HashSet<>();
        for(int n=0;n<3600;n++){
            JSONObject x=f.queue.get(index[0]);
            assert shown.add(x.getString("src")):"replayed at "+n;
            int g=video?ContentMix.videoGroup(x):ContentMix.magazineGroup(x);
            counts[g]++;run=g==last?run+1:1;last=g;max=Math.max(max,run);
            index[0]=f.neighbor(index[0],1,1);
            assert index[0]>=0;
            JSONObject current=f.queue.get(index[0]),prepared=f.queue.get((index[0]+1)%f.queue.size());
            f.shown(f.queue.get(index[0]));
            f.request(1,false);
            while(!jobs.isEmpty())jobs.remove().run();
            assert f.queue.size()<=80;
            assert f.queue.get(index[0])==current&&f.queue.get((index[0]+1)%f.queue.size())==prepared;
            int back=f.neighbor(index[0],-1,1);
            assert f.queue.get(back)==x&&f.neighbor(back,1,1)==index[0]:"back at "+n;
        }
        System.out.println((video?"video":"magazine")+" 3600 swipes "+Arrays.toString(counts)+" longest group run "+max);
        assert max<=3;
        for(int c:counts)assert c>125&&c<1050;
        assert counts[5]<(video?475:850);
        // No artificial empty state when alternatives are unavailable. Recover
        // once the other providers return, without touching the prepared item.
        f.limited=true;
        for(int n=0;n<120;n++){
            if(n==80)f.limited=false;
            index[0]=f.neighbor(index[0],1,1);
            assert index[0]>=0;
            f.shown(f.queue.get(index[0]));
            f.request(1,false);
            while(!jobs.isEmpty())jobs.remove().run();
            assert !f.queue.isEmpty()&&f.queue.size()<=80;
            if(n>=105)assert f.queue.stream().anyMatch(o->!o.optString("kind").equals("旧时光")&&!o.optString("category").equals("老物件"));
        }
    }
    public static void main(String[] args)throws Exception{
        run(false);run(true);
    }
}
