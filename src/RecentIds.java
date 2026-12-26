package local.mei;

import android.content.SharedPreferences;
import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.Base64;

/** A bounded set of link fingerprints. Sorted blocks discard order, URLs and titles. */
final class RecentIds {
    private static final int SIZE=500;
    private final String prefix;
    private final long[][] blocks;
    private final SharedPreferences store;
    private int head,used,dirty;

    RecentIds(SharedPreferences store){this(store,"",60);}
    RecentIds(SharedPreferences store,String prefix,int countBlocks){
        blocks=new long[countBlocks][];
        this.prefix=prefix;
        this.store=store;
        head=Math.floorMod(store.getInt(prefix+"head",0),blocks.length);
        for(int i=0;i<blocks.length;i++){
            String raw=store.getString(prefix+"b"+i,"");
            if(raw.isEmpty()||raw.length()>5400)continue;
            try{
                ByteBuffer bytes=ByteBuffer.wrap(Base64.getDecoder().decode(raw));
                int count=bytes.remaining()/8;
                if(count>SIZE||count==0||count*8!=bytes.remaining()||i!=head&&count!=SIZE)continue;
                blocks[i]=new long[SIZE];
                bytes.asLongBuffer().get(blocks[i],0,count);
                if(i==head)used=count;
            }catch(IllegalArgumentException ignored){}
        }
    }
    private static long fingerprint(String s){
        long h=0xcbf29ce484222325L;
        for(int i=0;i<s.length();i++)h=(h^s.charAt(i))*0x100000001b3L;
        return h;
    }
    private boolean has(long id){
        for(int i=0;i<blocks.length;i++)
            if(blocks[i]!=null&&Arrays.binarySearch(blocks[i],0,i==head?used:SIZE,id)>=0)return true;
        return false;
    }
    synchronized boolean contains(String key){return has(fingerprint(key));}
    synchronized void remember(String key){
        long id=fingerprint(key);
        if(has(id))return;
        if(used==SIZE){head=(head+1)%blocks.length;used=0;}
        if(blocks[head]==null)blocks[head]=new long[SIZE];
        long[] a=blocks[head];
        int at=-Arrays.binarySearch(a,0,used,id)-1;
        System.arraycopy(a,at,a,at+1,used-at);
        a[at]=id;used++;
        if(++dirty>=64||used==SIZE)flush();
    }
    synchronized void flush(){
        if(dirty==0)return;
        ByteBuffer buf=ByteBuffer.allocate(used*8);
        buf.asLongBuffer().put(blocks[head],0,used);
        store.edit().putInt(prefix+"head",head).putString(prefix+"b"+head,Base64.getEncoder().encodeToString(buf.array())).apply();
        dirty=0;
    }
}
