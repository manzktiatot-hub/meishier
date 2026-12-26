package local.mei;

import android.graphics.*;
import android.graphics.drawable.Drawable;
import java.util.Random;

/** Satin metal with a narrow polished edge. Gradients are rebuilt only on resize. */
final class Metal extends Drawable {
    private final boolean dark;
    private final float dp;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
    private final RectF rect = new RectF();
    private Shader edge, face, shade, grain;
    private float radius;

    Metal(boolean dark, float density) {
        this.dark = dark;
        dp = density;
        Random rng = new Random(11);
        Bitmap brush = Bitmap.createBitmap(128, 128, Bitmap.Config.ARGB_8888);
        for (int y = 0; y < 128; ++y) {
            int tone = rng.nextInt(11) - 5;
            for (int x = 0; x < 128; ++x) {
                int v = tone + rng.nextInt(7) - 3;
                brush.setPixel(x, y, (Math.abs(v) << 24) | (v < 0 ? 0 : 0xffffff));
            }
        }
        grain = new BitmapShader(brush, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT);
    }

    @Override protected void onBoundsChange(Rect b) {
        float w=b.width(), h=b.height();
        radius=Math.min(dp*34,h*.2f);
        edge = new LinearGradient(0,0,w,h,
            new int[]{0xfffafafa,0xff909398,0xffe1e2e5,0xff777a80,0xfff4f4f5,0xff777a7f},
            null,Shader.TileMode.CLAMP);
        int[] tones = dark
            ? new int[]{0xff414347,0xff55585d,0xff3e4146,0xff292b2f,0xff25272b,0xff383b40,0xff212327}
            : new int[]{0xffb6b8bc,0xffe6e7e9,0xffd2d4d8,0xffb6b9be,0xffc6c9cf,0xffe8e9eb,0xffb9bcc1};
        face = new LinearGradient(0,0,w*.96f,h*.50f,tones,
            new float[]{0,.17f,.28f,.47f,.62f,.76f,1f},Shader.TileMode.CLAMP);
        shade = new LinearGradient(0,0,0,h,
            new int[]{0x48ffffff,0x09ffffff,0x00000000,0x12000000,0x48000000},
            new float[]{0,.04f,.4f,.96f,1},Shader.TileMode.CLAMP);
    }
    @Override public void draw(Canvas c) {
        rect.set(getBounds());
        paint.setShader(edge);
        c.drawRoundRect(rect,radius,radius,paint);
        float inset=dp*1.35f;
        rect.inset(inset,inset);
        float r=radius-inset;
        paint.setShader(face);c.drawRoundRect(rect,r,r,paint);
        paint.setShader(grain);c.drawRoundRect(rect,r,r,paint);
        paint.setShader(shade);c.drawRoundRect(rect,r,r,paint);
    }
    @Override public void getOutline(Outline out) {out.setRoundRect(getBounds(),radius);}
    @Override public void setAlpha(int a) {paint.setAlpha(a);invalidateSelf();}
    @Override public void setColorFilter(ColorFilter f) {paint.setColorFilter(f);invalidateSelf();}
    @Override public int getOpacity(){return PixelFormat.TRANSLUCENT;}
}
