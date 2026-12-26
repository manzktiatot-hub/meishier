package local.mei;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.json.JSONException;
import org.json.JSONObject;

/** Two public cover exhibitions. Never request an issue scan or an article body for display. */
final class OldIssues {
    private static final String PHOTO = "https://m.cpanet.org.cn/detail_picdetail_118804.html";
    private static final String FILM = "https://m.thepaper.cn/baijiahao_6749600";
    private static final String PHOTO_SRC = "//g[.]cpanet[.]org[.]cn/{1,2}uploads/[0-9]{6}/[0-9]{2}/[0-9]{10,20}[.]jpg";
    private static final String FILM_SRC = "//imagepphcloud[.]thepaper[.]cn/pph/image/[0-9]{1,6}/[0-9]{1,6}/[0-9]{1,6}[.]jpg";
    private static final Pattern IMAGE = Pattern.compile("https:(?:" + PHOTO_SRC + "|" + FILM_SRC + ")");
    // Bind each date to its own caption, never to the next picture.
    private static final Pattern PHOTO_ITEM = Pattern.compile(
        "<img src=\"(?:https:)?(" + PHOTO_SRC + ")\"[^>]{0,300}>\\s*<p><span>[0-9]+/[0-9]+</span><span>" +
        "(19[5-9][0-9])-(0[1-9]|1[0-2])(?:\\s[^<]{0,30})?</span>");
    private static final Pattern FILM_ITEM = Pattern.compile(
        "<img data-index=\"[0-9]+\" src=\"https:(" + FILM_SRC + ")\"[^>]{0,180}></p></div>\\s*" +
        "(198[0-3])年《电影画报》(创刊号|第[1-6]期)封面封底");
    // Skip political portraits and low-visibility or unsuitable images in the gallery.
    private static final Pattern OMIT = Pattern.compile("1960-05|1984-10|1988-05|1993-01|1993-12|1998-09");

    static boolean validImage(String url) {
        return url != null && url.length() <= 150 && IMAGE.matcher(url).matches();
    }

    static List<JSONObject> fetch(int cursor) throws Exception {
        boolean film = (cursor & 1) == 0;
        return parse(MagazineFeed.get(film ? FILM : PHOTO), film);
    }

    static List<JSONObject> parse(String html, boolean film) throws JSONException {
        List<JSONObject> result = new ArrayList<>();
        if (!html.contains(film ? "《电影画报》" : "《大众摄影》60年封面展")) return result;
        Matcher m = (film ? FILM_ITEM : PHOTO_ITEM).matcher(html);
        Set<String> seen = new HashSet<>();
        while (m.find() && result.size() < 40) {
            String url = "https:" + m.group(1), year = m.group(2), issue = m.group(3);
            if (!validImage(url) || !seen.add(url)) continue;
            if (!film) {
                if (OMIT.matcher(year + "-" + issue).matches()) continue;
                if (year.equals("1958") && issue.equals("07")) issue = "创刊号";
                else if (year.equals("1979") && issue.equals("01")) issue = "复刊第1期";
                else issue = "第" + Integer.parseInt(issue) + "期";
            }
            result.add(new JSONObject().put("kind", "老画报").put("catalog", true).put("product", false)
                .put("src", url).put("page", film ? FILM : PHOTO)
                .put("title", film ? "《电影画报》" : "《大众摄影》")
                .put("story", year + "年  " + issue + (film ? " · 封面封底" : " · 封面"))
                .put("source", film ? "澎湃号 · 老电影的那些事" : "中国摄影家协会网"));
        }
        return result;
    }
}
