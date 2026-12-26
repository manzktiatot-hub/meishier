import json
from pathlib import Path
def rows(path):
    return json.loads(Path(path).read_text())
Path('outputs').mkdir(exist_ok=True)
with open('outputs/来源与署名.txt','w',encoding='utf-8') as f:
    def write(*lines):print(*lines,'',sep='\n',file=f)
    write('没事儿 1.5.1 · 来源与署名','短片由发布网站提供，应用仅暂存待看的链接与文字，另有本机去重标记。动态补充的内容在页面上标明来源。')
    write('央视网 · https://tv.cctv.com/','中国新闻网 · https://www.chinanews.com.cn/shipin/','央视熊猫频道 · https://www.ipanda.com/')
    write('中国天气网 · https://www.weather.com.cn/video/','央视网检索 · https://search.cctv.com/','中国新闻网检索 · https://sou.chinanews.com.cn/')
    write('央视网《秘境之眼》 · https://tv.cctv.com/lm/mjzy/index.shtml','中国新闻网图片检索 · https://sou.chinanews.com.cn/search/pic','中国新闻网视频检索 · https://sou.chinanews.com.cn/search/video')
    write('澎湃新闻 · 竖屏短片 · https://www.thepaper.cn/')
    write('中国国家博物馆 · https://www.chnmuseum.cn/','《大众摄影》封面展 · 中国摄影家协会网 · https://m.cpanet.org.cn/detail_picdetail_118804.html','《电影画报》封面和封底 · 澎湃号 · 老电影的那些事 · https://m.thepaper.cn/baijiahao_6749600')
    write('优购 · https://www.yougou.com/','网易严选 · https://you.163.com/','耐克中国 · https://www.nike.com.cn/')
    write('宜家中国 · https://www.ikea.cn/cn/zh/','故宫博物院 · https://www.dpm.org.cn/subject_600/collection/p/15.html')
    write('食品参考价取自苏州市部分农贸市场零售均价（元/500g）。采样日期以应用标注为准。',
          'https://fg.suzhou.gov.cn/szfgw/scdt/nav_list.shtml')
    write('Wikimedia Commons · 菜场食品示意图，等比缩小并转为 WebP，随包提供。许可与作者见下。')
    for x in rows('scripts/foods.json'):
        write(x['file'],x['credit'],'https://commons.wikimedia.org/?curid='+str(x['id']),x['license'])
    write('标题字使用 Noto Serif SC 子集，许可见 assets/OFL.txt。')
