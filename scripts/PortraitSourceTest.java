package local.mei;

import java.util.*;
import org.json.*;

public final class PortraitSourceTest {
    private static final String URL="https://cloudvideo.thepaper.cn/video/0123456789abcdef0123456789abcdef/sd/1234567890_A-b.mp4";
    private static JSONObject card(String title)throws JSONException{
        JSONObject v=new JSONObject().put("url",URL).put("verticalVideo",true).put("durationNum",19)
            .put("outLink",false).put("bytes","2097152");
        return new JSONObject().put("name",title).put("contId","12345678")
            .put("paywalled",false).put("hideVideoFlag",false).put("isOutForward","0")
            .put("isOutForword","0").put("videos",v);
    }

    public static void main(String[] args)throws Exception{
        String title="金丝猴荡秋千";
        String html="<script id=\"__NEXT_DATA__\" type=\"application/json\">"+
            "{\"props\":{\"pageProps\":{\"data\":{\"data\":{\"list\":["+card(title)+"]}}}}}</script>";
        JSONObject out=PortraitSource.clip(PortraitSource.listing(html).getJSONObject(0));
        assert out.getString("id").equals("paper-12345678")&&out.getBoolean("portrait");
        assert "澎湃新闻".equals(PortraitSource.label(out));
        JSONArray hits=new JSONArray();
        for(int i=0;i<4;i++)hits.put(card(title+i).put("contId",12345678+i));
        Set<String> ids=new HashSet<>();
        assert PortraitSource.choose(hits,0,ids).size()==2;
        assert PortraitSource.choose(hits,0,ids).size()==2;
        assert PortraitSource.choose(hits,0,ids).isEmpty();
        assert PortraitSource.choose(hits,1,new HashSet<>()).get(0).getString("title").equals(title+"2");
        for(String[] pair:new String[][]{{title,"趣味"},{"水獭嬉水","动物"},{"湖畔晚霞","风景"},{"年画制作","手艺"},{"欢庆舞狮","巧表演"}})
            assert pair[1].equals(PortraitSource.clip(card(pair[0])).getString("category")):pair[0];
        for(String t:new String[]{"萌兰去世","天鹅被困","投喂熊猫宝宝扫码","狗狗走失","金丝猴荡秋千 配音","宠物直播","非遗投资","航班晚霞"})
            assert PortraitSource.clip(card(t))==null:t;
        for(String k:new String[]{"hideVideoFlag","paywalled"})assert PortraitSource.clip(card(title).put(k,true))==null;
        for(String k:new String[]{"isOutForward","isOutForword"})assert PortraitSource.clip(card(title).put(k,1))==null;
        for(Object[] pair:new Object[][]{{"verticalVideo",false},{"durationNum",91},{"bytes",0},{"bytes",20971521},{"outLink",true},{"url",URL+"?next=1"}}){
            JSONObject x=card(title);x.getJSONObject("videos").put((String)pair[0],pair[1]);
            assert PortraitSource.clip(x)==null:pair[0];
        }
        for(String bad:new String[]{URL.replace("https:","http:"),URL.replace(".cn/",".cn.fake/"),URL.replace("/sd/","/sd/../")})
            assert !PortraitSource.allowed(bad);
        System.out.println("Portrait topic parsing, suitability, size and URL checks passed");
    }
}
