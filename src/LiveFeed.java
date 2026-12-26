package local.mei;

import android.content.SharedPreferences;
import java.util.*;
import java.util.concurrent.Executor;
import java.util.function.*;
import org.json.*;

/**
 * One bounded, renewable deck of links per tab. Only load() runs off the UI thread.
 * Cursors describe source pages, never the user's playback position.
 */
abstract class LiveFeed {
    private static final int LIMIT=80;
    private static final long DAY=86400000L;
    final SharedPreferences prefs;
    final List<JSONObject> queue;
    private final int[] rotation;
    private final Set<Integer> running=new HashSet<>();
    private final Map<Integer,Long> retryAt=new HashMap<>();
    private final Set<String> broken=new HashSet<>();
    private final RecentIds recent,aliases;
    // Only an upgrade from an older feed needs the initial change of sources.
    private int[] renewal;
    private int remaining,renewTurn,unsaved;
    int discarded;
    private static final int FIRST_BATCH=120;
    private final List<JSONObject> path=new ArrayList<>();
    private final Map<Integer,Integer> misses=new HashMap<>();
    private int turn,need,budget,parallel;
    private static final int TARGET=23, MAX_AHEAD=28;
    private boolean closed;
    private Executor pool,ui;
    private IntSupplier position;
    private IntConsumer update;
    private BooleanSupplier active;

    LiveFeed(SharedPreferences store,List<JSONObject> items,int... sources){
        this(store,items,store,sources);
    }
    LiveFeed(SharedPreferences store,List<JSONObject> items,SharedPreferences marks,int... sources){
        recent=new RecentIds(marks);
        aliases=new RecentIds(marks,"alias-",20);
        prefs=store;queue=items;rotation=sources;
        turn=Math.floorMod(store.getInt("turn",0),sources.length);
    }
    abstract List<JSONObject> load(int source,int cursor,Set<String> ids)throws Exception;
    abstract boolean accept(JSONObject item);
    String key(JSONObject item){return item.optString("src");}
    String duplicate(JSONObject item){return key(item);}
    boolean prefer(JSONObject item){return false;}
    ContentMix mix;
    // References into queue only, never serialized. Keep previous swipes in order.
    private final Set<JSONObject> pending=new HashSet<>();
    final void arrangeAhead(int index){
        if(mix==null||queue.isEmpty())return;

        mix.arrange(this,index,pending);
    }

    String alias(JSONObject item){return "";}
    private boolean seen(JSONObject item){
        if(recent.contains(key(item)))return true;
        String other=alias(item);
        return !other.isEmpty()&&aliases.contains(other);
    }
    private void remember(JSONObject item){
        String id=key(item),other=alias(item);
        if(!id.isEmpty())recent.remember(id);
        if(!other.isEmpty())aliases.remember(other);
    }
    final void restore(int... freshSources){
        renewal=freshSources;
        String saved=prefs.getString("links","[]");
        if(renewal.length>0&&prefs.getInt("queueSchema",0)<2){
            // 1.3/1.4 persisted played and unplayed rows together. Invalidate
            // the entire remaining batch exactly once, before applying the limit.
            boolean upgrade=prefs.getInt("turn",-1)>=0||!saved.equals("[]");
            try{
                JSONArray old=new JSONArray(saved);
                for(int i=0;i<old.length();i++){
                    JSONObject item=old.optJSONObject(i);
                    if(item!=null&&!key(item).isEmpty()){remember(item);discarded++;}
                }
            }catch(JSONException ignored){}
            recent.flush();aliases.flush();
            remaining=upgrade?FIRST_BATCH:0;
            prefs.edit().putString("links","[]").putInt("queueSchema",2)
                .putInt("renewLeft",remaining).putInt("renewTurn",0).apply();
            return;
        }
        remaining=renewal.length==0?0:prefs.getInt("renewLeft",0);
        renewTurn=renewal.length==0?0:Math.floorMod(prefs.getInt("renewTurn",0),renewal.length);
        Set<String> keys=new HashSet<>(),labels=new HashSet<>();
        long now=System.currentTimeMillis();
        try{
            JSONArray data=new JSONArray(saved);
            for(int i=0;i<data.length()&&queue.size()<MAX_AHEAD;i++){
                JSONObject item=data.optJSONObject(i);
                if(item==null||!accept(item))continue;
                long age=now-item.optLong("received");
                if(age>=0&&age<3*DAY&&!seen(item)&&keys.add(key(item))&&labels.add(duplicate(item)))queue.add(item);
            }
        }catch(JSONException ignored){}
        Collections.shuffle(queue);
        pending.addAll(queue);
        for(int i=0;i<queue.size();i++)if(prefer(queue.get(i))){Collections.swap(queue,0,i);break;}
        arrangeAhead(0);
    }
    final void bind(Executor worker,Executor main,IntSupplier index,IntConsumer change,BooleanSupplier visible){
        pool=worker;ui=main;position=index;update=change;active=visible;
    }
    final boolean busy(){return !running.isEmpty();}
    final void online(){retryAt.clear();misses.clear();broken.clear();}
    // A downward swipe follows the exact path back. Never wrap forward to
    // already served links when a provider falls behind.
    final void shown(JSONObject item){
        if(path.contains(item))return;
        path.add(item);
        pending.remove(item);
        remember(item);
        if(remaining>0)remaining--;
        // Keep the first item safe even on a very short visit.
        if(path.size()==1||++unsaved>=12||pending.isEmpty())checkpoint();
    }
    final int neighbor(int index,int step,int distance){
        if(queue.isEmpty())return -1;
        int at=path.indexOf(queue.get(index));
        if(at>=0){
            for(int i=at+step;i>=0&&i<path.size();i+=step){
                JSONObject x=path.get(i);
                if(eligible(x)&&--distance==0)return queue.indexOf(x);
            }
        }
        if(step<0)return -1;
        for(int i=1;i<queue.size();i++){
            int pos=(index+i)%queue.size();
            JSONObject x=queue.get(pos);
            if(pending.contains(x)&&eligible(x)&&--distance==0)return pos;
        }
        return -1;
    }
    final void checkpoint(){recent.flush();aliases.flush();unsaved=0;save();}
    final void fillAhead(){
        int missing=TARGET-pending.size();
        if(missing>0)request(Math.max(2,missing),false);
    }
    final void idle(){need=0;budget=0;checkpoint();}
    final void close(){closed=true;checkpoint();}
    final void failed(JSONObject item){
        broken.add(key(item));pending.remove(item);
        save();
    }
    final boolean eligible(JSONObject item){return !broken.contains(key(item));}
    final void playing(JSONObject item){broken.remove(key(item));}
    private void save(){
        JSONArray data=new JSONArray();
        for(JSONObject item:queue)if(pending.contains(item)&&eligible(item))data.put(item);
        prefs.edit().putString("links",data.toString()).putInt("renewLeft",remaining).apply();
    }
    // Ask for a small batch on entry. Each forward swipe replenishes one item.
    // No periodic job and no requests from an idle screen after the batch finishes.
    final void request(int count,boolean warmup){
        if(closed||!active.getAsBoolean())return;
        if(queue.isEmpty()&&!busy()&&!warmup)retryAt.clear();
        parallel=warmup?1:2;
        if(count==1&&!warmup){
            arrangeAhead(position.getAsInt());
            if(pending.size()>=18)return;
            need=Math.max(need,TARGET-pending.size());
        }
        else need=Math.max(need,Math.min(count,TARGET-pending.size()));
        budget=Math.max(budget,warmup?2:Math.min(12,4+need));
        pump();
    }
    private int choose(){
        long now=System.currentTimeMillis();
        if(remaining>0){
            for(int i=0;i<renewal.length;i++){
                int src=renewal[renewTurn];renewTurn=(renewTurn+1)%renewal.length;
                if(!running.contains(src)&&now>=retryAt.getOrDefault(src,0L))return src;
            }
            // Do not fall back just because the fresh sources are already busy.
            if(busy()||!pending.isEmpty())return -1;
        }
        for(int i=0;i<rotation.length;i++){
            int src=rotation[turn];turn=(turn+1)%rotation.length;
            if(!running.contains(src)&&now>=retryAt.getOrDefault(src,0L))return src;
        }
        return -1;
    }
    private void pump(){
        if(closed||!active.getAsBoolean())return;
        while(need>0&&budget>0&&running.size()<parallel){
            int src=choose();if(src<0)break;
            int cursor=Math.floorMod(prefs.getInt("source"+src,0),1000000);
            prefs.edit().putInt("source"+src,cursor+1).putInt("turn",turn).putInt("renewTurn",renewTurn).apply();
            // Workers see a bounded snapshot plus the shared fingerprint index.
            Set<String> existing=new HashSet<String>(){
                public boolean contains(Object o){return super.contains(o)||o instanceof String&&recent.contains((String)o);}
                public boolean add(String s){return !recent.contains(s)&&super.add(s);}
            };
            for(JSONObject o:queue)if(pending.contains(o)||!eligible(o))existing.add(key(o));
            running.add(src);budget--;
            pool.execute(()->{
                List<JSONObject> result=null;
                try{result=load(src,cursor,existing);}catch(Exception ignored){}
                List<JSONObject> rows=result;
                ui.execute(()->finish(src,rows));
            });
        }
    }
    private void finish(int src,List<JSONObject> rows){
        if(closed)return;
        running.remove(src);
        JSONObject current=queue.isEmpty()?null:queue.get(position.getAsInt());
        int added=rows==null?0:merge(rows,current);
        if(added>0){
            misses.remove(src);
            need=Math.max(0,Math.min(need-added,TARGET-pending.size()));save();
        }else if(rows==null){
            // A failed site yields to other providers. An empty search just advances.
            retryAt.put(src,System.currentTimeMillis()+60000);
        }else if(misses.merge(src,1,Integer::sum)>=3){
            // A small catalogue can run out. Give the other sources more turns.
            retryAt.put(src,System.currentTimeMillis()+20000);
            misses.remove(src);
        }
        pump();
        // Keep the position correct even when the screen is no longer visible.
        if(added>0||!busy())update.accept(current==null?0:queue.indexOf(current));
    }
    private int merge(List<JSONObject> rows,JSONObject current){
        Set<String> keys=new HashSet<>(),labels=new HashSet<>();
        for(JSONObject o:queue){keys.add(key(o));labels.add(duplicate(o));}
        int count=0;
        // Never shift the visible item or the prepared successor. Interleave providers.
        int size=queue.size(),index=current==null?0:queue.indexOf(current);
        JSONObject successor=size<2?null:queue.get((index+1)%size);
        JSONObject previous=size<3?null:queue.get((index+size-1)%size);
        int ahead=Math.min(size,1);
        // A delayed response may arrive after the reader swiped back several
        // times. Append after pending links, leaving that return path alone.
        for(int k=ahead;k<size;k++)if(pending.contains(queue.get((index+k)%size)))ahead=k+1;
        int insert=index+ahead;
        if(insert>size)insert-=size;
        for(JSONObject item:rows){
            if(pending.size()>=MAX_AHEAD)break;
            if(item==null||!accept(item)||seen(item)||!keys.add(key(item))||!labels.add(duplicate(item)))continue;
            try{item.put("received",System.currentTimeMillis());}catch(JSONException e){continue;}
            queue.add(insert++,item);pending.add(item);count++;
            if(count>=6)break;
        }
        while(queue.size()>LIMIT){
            JSONObject oldest=null;
            for(JSONObject o:queue){
                if(o==current||o==successor||o==previous||pending.contains(o))continue;
                if(!eligible(o)){oldest=o;break;}
                if(oldest==null||path.indexOf(o)<path.indexOf(oldest))oldest=o;
            }
            if(oldest==null)oldest=queue.get(Math.floorMod(queue.indexOf(current)-2,queue.size()));
            queue.remove(oldest);pending.remove(oldest);path.remove(oldest);
            String id=key(oldest);
            broken.remove(id);
        }
        if(count>0)arrangeAhead(current==null?0:queue.indexOf(current));
        return count;
    }
}
