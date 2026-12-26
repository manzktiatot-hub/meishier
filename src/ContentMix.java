package local.mei;

import java.util.*;
import org.json.JSONObject;

/** A small rolling mix, using only the links already in the live queue. */
final class ContentMix {
    private static final int WINDOW=16;
    // Order matches magazineGroup() and videoGroup(). Each row sums to 100.
    private static final int[] MAGAZINE={12,8,8,7,10,15,15,15,10};
    private static final int[] VIDEO={20,15,15,10,10,5,15,10};
    private final boolean video;
    private final int[] weights;
    ContentMix(boolean video){this.video=video;weights=video?VIDEO:MAGAZINE;}

    static int magazineGroup(JSONObject x){
        if(x.has("price"))return 4;
        switch(x.optString("kind")){
            case "穿搭":return x.optString("title").endsWith("鞋")?1:0;
            case "鞋靴":return 1;
            case "家居":return 2;
            case "旧时光":case "馆藏":case "老画报":return 5;
            case "美食":return 4;
            case "花鸟":return 6;
            case "风光":return 7;
            case "手艺":return 8;
            default:return 3;
        }
    }
    static int videoGroup(JSONObject x){
        if(VideoFeed.panda(x))return 0;
        switch(x.optString("category")){
            case "动物":return 0;
            case "趣味":case "巧表演":return 1;
            case "美食":return 3;
            case "手艺":return 4;
            case "老物件":return 5;
            case "农村":return 6;
            case "花鸟":return 7;
            default:return 2;
        }
    }
    private int group(JSONObject x){return video?videoGroup(x):magazineGroup(x);}
    private static boolean bear(JSONObject x){
        String title=x.optString("title");
        return VideoFeed.panda(x)||title.contains("熊猫")||title.contains("萌兰");
    }

    // The visible item and the preloaded one are immutable. Plan only the next
    // two slots. Looking backwards stops at the boundary of the unserved links.
    void arrange(LiveFeed feed,int index,Set<JSONObject> pending){
        List<JSONObject> q=feed.queue;
        int size=q.size();
        for(int offset=2;offset<=3&&offset<size;offset++){
            int at=(index+offset)%size;
            if(!pending.contains(q.get(at)))return; // reader went back
            int[] counts=new int[weights.length];
            int n=0,tall=0,bears=0,run=0,last=-1;
            for(int k=1;k<=Math.min(WINDOW,size-1);k++){
                JSONObject x=q.get((at+size-k)%size);
                if(k>offset&&pending.contains(x))break;
                if(!feed.eligible(x))continue;
                int g=group(x);
                if(n==0)last=g;
                if(g==last&&run==n)run++;
                counts[g]++;n++;
                if(video&&x.optBoolean("portrait"))tall++;
                if(video&&bear(x))bears++;
            }
            int best=at,top=Integer.MIN_VALUE;
            for(int k=offset;k<size;k++){
                int pos=(index+k)%size;
                JSONObject x=q.get(pos);
                if(!pending.contains(x))break;
                if(!feed.eligible(x))continue;
                int g=group(x);
                int score=weights[g]*(n+1)-100*counts[g];
                // Leave natural pairs/triples alone unless a category dominates.
                if(pos==at)score+=70;
                if(g==last&&run>=3)score-=5000;
                if(video&&bear(x)&&bears>=2)score-=220;
                if(video&&x.optBoolean("portrait")&&tall*3<n+1)score+=110;
                if(score>top){top=score;best=pos;}
            }
            if(best!=at)Collections.swap(q,at,best);
        }
    }
}
