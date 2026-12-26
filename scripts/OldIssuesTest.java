package local.mei;

import java.util.List;
import org.json.JSONObject;

public final class OldIssuesTest {
    public static void main(String[] args) throws Exception {
        String film = "<img data-index=\"5\" src=\"https://imagepphcloud.thepaper.cn/pph/image/23/444/456.jpg\"></p></div>1982年《电影画报》第3期封面封底";
        String photo = "《大众摄影》60年封面展<img src=\"//g.cpanet.org.cn//uploads/201810/25/12345678901234.jpg\">\n<p><span>15/34</span><span>1983-02 课余 车夫摄</span>";
        assert OldIssues.parse(film + film, true).size() == 1;
        assert OldIssues.parse(film, true).get(0).getString("story").contains("1982年  第3期");
        assert OldIssues.parse(photo, false).get(0).getString("story").contains("1983年  第2期");
        assert OldIssues.parse(photo.replace("1983-02", "1958-07"), false).get(0).getString("story").contains("创刊号");
        assert OldIssues.parse(photo.replace("1983-02", "1960-05"), false).isEmpty();
        assert OldIssues.parse(photo.replace("1983-02", "2002-04"), false).isEmpty();
        assert OldIssues.parse(photo.replace(".cn/", ".cn.example/"), false).isEmpty();
        assert OldIssues.parse(film.replace("></p>", "><img></p>"), true).isEmpty();
        assert OldIssues.parse(film.replace("第3期", "点击领取"), true).isEmpty();
        if (args.length > 0 && args[0].equals("--live")) {
            for (int cursor = 0; cursor < 2; cursor++) {
                List<JSONObject> stories = OldIssues.fetch(cursor);
                assert !stories.isEmpty();
                for (JSONObject page : stories) {
                    assert OldIssues.validImage(page.getString("src"));
                    assert !page.optBoolean("product") && page.getBoolean("catalog");
                }
                System.out.println(stories.get(0).getString("title") + " public covers: " + stories.size());
            }
        }
    }
}
