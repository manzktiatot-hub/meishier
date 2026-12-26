package local.mei;

import java.io.IOException;
import java.net.URL;
import javax.net.ssl.HttpsURLConnection;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.json.JSONObject;

/** The daily vertical seasonal clips on China Weather's public video page. */
final class VisualSource {
    private VisualSource() {}
    private static final String INDEX="https://www.weather.com.cn/video/";
    private static final Pattern CARD=Pattern.compile(
        "<a\\s+href=\"https://www[.]weather[.]com[.]cn/video/(20[0-9]{2}/[01][0-9]/([0-9]{6,10})[.]shtml)\"[^>]{0,100}title=\"(早安[！!]节气中国[：:][^\"<>&]{2,42})\"");
    private static final String PATH="https://i[.]weather[.]com[.]cn/images/cn/video/lssj/20[0-9]{2}/[01][0-9]/[0-3][0-9]/[a-fA-F0-9]{32}[.]mp4";
    private static final Pattern SOURCE=Pattern.compile("<source\\s+src=\"("+PATH+")\"");
    private static final Pattern MEDIA=Pattern.compile(PATH);

    static boolean allowed(String url){return url!=null&&MEDIA.matcher(url).matches();}
    static String label(JSONObject item){return allowed(item.optString("src"))?"中国天气网":"";}
    private static final class Card{
        final String id,page,title;
        Card(Matcher m){
            id="weather-"+m.group(2);
            page=INDEX+m.group(1);
            title=m.group(3).replaceAll("\\s+"," ");
        }
    }
    // The index repeats every card. Keep only a small, short-lived list of links in memory.
    private static List<Card> cards=Collections.emptyList();
    private static long until;
    private static synchronized List<Card> listing()throws IOException{
        long now=System.currentTimeMillis();
        if(now<until&&until-now<=1200000L)return cards;
        Matcher m=CARD.matcher(MagazineFeed.get(INDEX));
        Map<String,Card> fresh=new LinkedHashMap<>();
        while(m.find()&&fresh.size()<120){
            Card c=new Card(m);
            fresh.put(c.id,c);
        }
        cards=new ArrayList<>(fresh.values());
        if(!cards.isEmpty())until=now+1200000L;
        return cards;
    }
    // This series sometimes publishes 40+ MB UHD originals alongside its short 720p clips.
    // Inspect only headers before handing a link to either the player or its preloader.
    private static boolean lightweight(String url)throws IOException{
        HttpsURLConnection link=(HttpsURLConnection)new URL(url).openConnection();
        try{
            link.setRequestMethod("HEAD");
            link.setInstanceFollowRedirects(false);
            link.setConnectTimeout(3000);
            link.setReadTimeout(3500);
            link.setRequestProperty("User-Agent","Meishier/1.5.1 (Android personal reader)");
            link.setRequestProperty("Accept-Encoding","identity");
            if(link.getResponseCode()!=200||!"video/mp4".equalsIgnoreCase(link.getContentType()))return false;
            long size=link.getContentLengthLong();
            return size>0&&size<=20L*1024*1024;
        }finally{link.disconnect();}
    }

    static List<JSONObject> fetch(int cursor)throws Exception{
        return fetch(cursor,Collections.emptySet());
    }
    static List<JSONObject> fetch(int cursor,Set<String> known)throws Exception{
        List<Card> batch=listing();
        List<JSONObject> result=new ArrayList<>();
        if(batch.isEmpty())return result;
        // Regularly try the most recent episode as well as older, unseen days.
        int start=Math.floorMod(cursor,batch.size())*2%batch.size(),requests=0;
        // First run: render the first clip as soon as possible and let the next
        // provider supply the second one.
        int limit=cursor==0?1:2;
        for(int i=0;i<batch.size()&&requests<4&&result.size()<limit;i++){
            if(Thread.currentThread().isInterrupted())break;
            Card c=batch.get((start+i)%batch.size());
            if(known.contains(c.id))continue;
            requests++;
            try{
                Matcher source=SOURCE.matcher(MagazineFeed.get(c.page));
                if(!source.find()||known.contains(source.group(1))||!lightweight(source.group(1)))continue;
                result.add(new JSONObject().put("id",c.id).put("title",c.title)
                    .put("page",c.page).put("src",source.group(1))
                    .put("portrait",true).put("category","风景"));
            }catch(IOException e){/* A retired page must not suppress other days. */}
        }
        return result;
    }
}
