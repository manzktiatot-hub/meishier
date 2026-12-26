package local.mei;

import java.util.Collections;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;

public final class PhotoArchiveTest {
    private static final String BASE="https://i2.chinanews.com.cn/simg/hd/2026/07/27/wc930x592_";
    private static String photo(int i){return BASE+"0123456789abcdef0123456789abcde"+i+".jpg";}
    private static JSONObject entry(Object title,int i)throws Exception{
        return new JSONObject().put("title",title).put("hd_media_file",photo(i).replace("https:","http:"))
            .put("url","http://www.chinanews.com/tp/hd2011/2026/07-27/1199432.shtml");
    }
    public static void main(String[] args)throws Exception{
        assert PhotoArchive.validImage("https://image1.chinanews.com.cn/cnsupload/source/2017/04-03/4-426/0123456789abcdef0123456789abcdef.jpg");
        assert !PhotoArchive.validImage(photo(0).replace(".cn/",".cn.invalid/"));
        assert !PhotoArchive.validImage(photo(0).replace("/hd/","/../"));
        assert !PhotoArchive.validImage(photo(0)+"?url=other");
        assert !PhotoArchive.validImage(photo(0).replace("https:","http:"));
        assert PhotoArchive.parse("no results","荷花","花鸟",Collections.emptySet()).isEmpty();
        JSONArray docs=new JSONArray();
        for(String bad:new String[]{"荷花奖","荷花遭遇洪水","荷花促销","风景","荷花<script>"})docs.put(entry(bad,1));
        docs.put(entry("荷花盛开",1).put("url","https://example.org/"));
        docs.put(entry("荷花映日",0));
        docs.put(entry(new JSONArray().put("<em>荷</em><em>花</em>映日"),1));
        docs.put(entry("荷花映日",2)).put(entry("荷花湖畔",1));
        for(int i=3;i<=9;i++)docs.put(entry("荷花池"+i,i));
        List<JSONObject> data=PhotoArchive.parse("var docArr = "+docs+";","荷花","花鸟",Collections.singleton(photo(0)));
        assert data.size()==5;
        JSONObject first=data.get(0);
        assert first.getString("src").equals(photo(1))&&first.getString("story").equals("荷花映日");
        assert data.get(1).getString("src").equals(photo(3));
        assert first.getBoolean("catalog")&&!first.getBoolean("product")&&first.getString("kind").equals("花鸟");
        assert first.getString("source").contains("2026")&&first.getString("page").startsWith("https://www.chinanews.com.cn/");
        System.out.println("PhotoArchiveTest OK");
    }
}
