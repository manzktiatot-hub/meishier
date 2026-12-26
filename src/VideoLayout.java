package local.mei;

final class VideoLayout {
    private VideoLayout(){}
    static float scale(int screenW,int screenH,int videoW,int videoH){
        float x=screenW/(float)videoW, y=screenH/(float)videoH;
        if(videoH>videoW)return Math.max(x,y);
        // A 16:9 frame retains 92% of its width. Taper down to zero crop at 1:1.
        float crop=Math.min(0.08f,0.08f*(videoW-videoH)*9/(7f*videoH));
        return Math.min(x/(1f-crop),y);
    }
}
