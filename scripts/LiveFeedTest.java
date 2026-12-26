package local.mei;
import java.io.IOException;
import java.util.*;
import org.json.*;
import android.content.SharedPreferences;

public final class LiveFeedTest {
    static class TestFeed extends LiveFeed {
        int down,ok;
        boolean outage;
        int maxKeys;
        boolean remembered;
        TestFeed(SharedPreferences store){super(store,new ArrayList<>(),0,1);restore();}
        boolean accept(JSONObject item){return item.optString("src").startsWith("test/");}
        List<JSONObject> load(int src,int cursor,Set<String> known)throws Exception{
            maxKeys=Math.max(maxKeys,known.size());
            if(src==0||outage){down++;throw new IOException();}
            if(cursor>160&&known.contains("test/0"))remembered=true;
            ok++;
            JSONObject x=new JSONObject().put("src","test/"+cursor);
            return Arrays.asList(x,x,new JSONObject().put("src","invalid"));
        }
    }
    public static void main(String[] args)throws Exception{
        MagazineFeedTest.data.clear();
        SharedPreferences prefs=MagazineFeedTest.prefs();
        TestFeed f=new TestFeed(prefs);
        Deque<Runnable> jobs=new ArrayDeque<>();
        int[] index={0};
        f.bind(jobs::add,jobs::add,()->index[0],n->index[0]=n,()->true);
        assert f.queue.isEmpty();
        f.request(7,false);
        while(!jobs.isEmpty())jobs.remove().run();
        assert f.down==1&&f.ok==7&&f.queue.size()==7;
        f.shown(f.queue.get(0));
        assert f.neighbor(0,-1,1)==-1;
        for(int k=0;k<230;k++){
            index[0]=f.neighbor(index[0],1,1);
            assert index[0]>=0;
            JSONObject playing=f.queue.get(index[0]);
            JSONObject prepared=f.queue.get((index[0]+1)%f.queue.size());
            f.shown(playing);
            f.request(1,false);
            while(!jobs.isEmpty())jobs.remove().run();
            assert f.queue.get(index[0])==playing;
            assert f.queue.get((index[0]+1)%f.queue.size())==prepared;
            assert f.queue.size()<=80;
        }
        assert f.queue.size()==80&&f.ok>200;
        assert f.maxKeys<=80&&f.remembered;
        JSONObject unavailable=f.queue.get(index[0]);f.failed(unavailable);
        f.close();
        TestFeed restored=new TestFeed(prefs);
        assert restored.queue.size()>=18&&restored.queue.size()<=24;
        assert restored.queue.stream().noneMatch(o->Integer.parseInt(f.key(o).substring(5))<=230);
        assert restored.queue.stream().noneMatch(o->f.key(o).equals(f.key(unavailable)));
        MagazineFeedTest.data.clear();
        MagazineFeedTest.data.put("links","[{\"src\":\"test/1\",\"received\":1}]");
        TestFeed empty=new TestFeed(prefs);empty.outage=true;
        empty.bind(jobs::add,jobs::add,()->0,n->{},()->true);
        empty.request(5,false);
        while(!jobs.isEmpty())jobs.remove().run();
        assert empty.queue.isEmpty()&&!empty.busy()&&empty.down==2;
        empty.outage=false;empty.online();empty.request(5,false);
        while(!jobs.isEmpty())jobs.remove().run();
        assert empty.queue.size()==5;
        empty.request(3,false);empty.close();
        while(!jobs.isEmpty())jobs.remove().run();
        assert empty.queue.size()==5;
        // A completely exhausted queue can't silently wrap to the first item.
        for(int n=0;n<empty.queue.size();n++)empty.shown(empty.queue.get(n));
        assert empty.neighbor(empty.queue.size()-1,1,1)==-1;
        assert empty.neighbor(empty.queue.size()-1,-1,1)==empty.queue.size()-2;
        MagazineFeedTest.data.clear();
        RecentIds window=new RecentIds(prefs);
        for(int i=0;i<30001;i++)window.remember("entry/"+i);
        window.flush();
        RecentIds again=new RecentIds(prefs);
        assert !again.contains("entry/0")&&again.contains("entry/500")&&again.contains("entry/30000");
        assert MagazineFeedTest.data.size()<=61;
        System.out.println("Empty start, provider failures, 230 swipes, deduplication, expiry, recovery and close passed");
    }
}
