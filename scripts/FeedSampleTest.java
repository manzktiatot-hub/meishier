package local.mei;

import java.util.*;
import java.util.concurrent.*;
import org.json.*;

/** Optional online exercise of the production suppliers and mix, without downloading media. */
public final class FeedSampleTest {
    private static void sample(boolean video,int limit)throws Exception{
        MagazineFeedTest.data.clear();
        List<JSONObject> items=new ArrayList<>(),photos=new ArrayList<>();
        JSONArray credits=VideoFeedTest.read("photo-credits");
        for(int i=0;i<credits.length();i++)photos.add(credits.getJSONObject(i));
        LiveFeed feed=video?new VideoFeed(MagazineFeedTest.prefs(),items)
            :new MagazineFeed(MagazineFeedTest.prefs(),items,photos);
        String[] names=video?new String[]{"动物","趣味和表演","风景","美食","手艺","老物件","农村","花鸟"}
                            :new String[]{"穿搭","鞋靴","家居","日用和家电","菜场美食","怀旧","花鸟","风光","手艺"};
        int[] index={0},counts=new int[names.length];
        ExecutorService workers=Executors.newFixedThreadPool(2);
        BlockingQueue<Runnable> callbacks=new LinkedBlockingQueue<>();
        feed.bind(workers,callbacks::offer,()->index[0],n->index[0]=n,()->true);
        try{
            feed.request(video?10:14,false);
            Set<String> ids=new HashSet<>();
            int tall=0,last=-1,run=0,longest=0;
            for(int i=0;i<limit;i++){
                while(feed.busy()){
                    Runnable callback=callbacks.poll(45,TimeUnit.SECONDS);
                    if(callback==null)throw new TimeoutException();
                    callback.run();
                }
                if(items.isEmpty())throw new AssertionError("All providers unavailable");
                JSONObject item=items.get(index[0]);
                feed.shown(item);
                int group=video?ContentMix.videoGroup(item):ContentMix.magazineGroup(item);
                if(item.optBoolean("portrait"))tall++;
                ids.add(feed.key(item));
                counts[group]++;
                run=group==last?run+1:1;
                longest=Math.max(run,longest);last=group;
                if(i+1==limit)break;
                index[0]=feed.neighbor(index[0],1,1);
                if(index[0]<0)throw new AssertionError("No unseen entry");
                feed.request(1,false);
            }
            System.out.println((video?"视频":"杂志")+" "+limit+"，不同链接 "+ids.size()+"，最长连续同类 "+longest+
                (video?"，标注为竖屏 "+tall:""));
            for(int i=0;i<names.length;i++)System.out.print(names[i]+" "+counts[i]+"  ");
            System.out.println();
        }finally{feed.close();workers.shutdownNow();}
    }
    public static void main(String[] args)throws Exception{
        sample(true,120);
        sample(false,120);
    }
}
