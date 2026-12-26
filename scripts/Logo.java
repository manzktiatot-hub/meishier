import java.awt.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.util.Locale;
import javax.imageio.ImageIO;

/** Render the same two shapes as Android vector paths and transparent preview PNGs.
 * From the project root run java -Djava.awt.headless=true scripts/Logo.java
 */
class Logo {
    static final StringBuilder xml=new StringBuilder();
    static Graphics2D g;
    static String num(double n){ return String.format(Locale.ROOT,"%.3f",n).replaceAll("\\.?0+$",""); }
    static String path(Shape s){
        StringBuilder data=new StringBuilder();
        PathIterator it=s.getPathIterator(null);
        double[] xy=new double[6];
        while(!it.isDone()){
            int t=it.currentSegment(xy);
            data.append("MLQCZ".charAt(t));
            int count=new int[]{2,2,4,6,0}[t];
            for(int i=0;i<count;i++)data.append(i==0?"":" ").append(num(xy[i]));
            it.next();
        }
        return data.toString();
    }
    static Shape tile(int top, double inset){
        double diameter=92-2*inset;
        return new RoundRectangle2D.Double(72+inset,top+inset,368-2*inset,220-2*inset,diameter,diameter);
    }
    static void satin(Shape s,int x1,int y1,int x2,int y2,String... colors){
        float[] stops=new float[colors.length]; Color[] tones=new Color[colors.length];
        xml.append("  <path android:pathData=\""+path(s)+"\">\n    <aapt:attr name=\"android:fillColor\">\n");
        xml.append("      <gradient android:type=\"linear\" android:startX=\""+x1+"\" android:startY=\""+y1+"\" android:endX=\""+x2+"\" android:endY=\""+y2+"\">\n");
        for(int i=0;i<colors.length;i++){
            String[] v=colors[i].split(":"); stops[i]=Float.parseFloat(v[0]);tones[i]=Color.decode("#"+v[1]);
            xml.append("        <item android:offset=\""+v[0]+"\" android:color=\"#"+v[1]+"\"/>\n");
        }
        g.setPaint(new LinearGradientPaint(x1,y1,x2,y2,stops,tones));g.fill(s);
        xml.append("      </gradient>\n    </aapt:attr>\n  </path>\n");
    }
    static void render(){
        // Identical silhouettes, with a 20-unit opening at the centre.
        for(int top:new int[]{26,266}){
            boolean dark=top>256;
            satin(tile(top,0),83,top,432,top+220,
                "0:fdfdfe","0.19:9da1a7","0.39:dedfe3","0.66:747983","0.85:f2f3f5","1:8a8e96");
            satin(tile(top,3),256,top,256,top+220,
                dark ? new String[]{"0:a1a4a9","0.06:414349","0.9:151619","1:070809"}
                     : new String[]{"0:ffffff","0.12:f3f4f6","0.92:bbc0c9","1:969ca5"});
            satin(tile(top,5),78,top+18,428,top+195,
                dark ? new String[]{"0:191b1e","0.19:35373c","0.30:414349","0.49:1c1e22","0.65:101115","0.81:25272b","1:111215"}
                     : new String[]{"0:dadde3","0.19:f8f9fa","0.30:ffffff","0.49:e2e5ea","0.65:ced2da","0.81:f8f9fb","1:dbdfe5"});
        }
    }
    static void draw(int n,String file)throws Exception{
        xml.setLength(0);
        xml.append("<vector xmlns:android=\"http://schemas.android.com/apk/res/android\" xmlns:aapt=\"http://schemas.android.com/aapt\"\n    android:width=\"108dp\" android:height=\"108dp\" android:viewportWidth=\"512\" android:viewportHeight=\"512\">\n");
        int size=n*3;
        BufferedImage canvas=new BufferedImage(size,size,BufferedImage.TYPE_INT_ARGB_PRE);
        g=canvas.createGraphics();g.scale(size/512.,size/512.);
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
        render();g.dispose();
        xml.append("</vector>\n");
        BufferedImage out=new BufferedImage(n,n,BufferedImage.TYPE_INT_ARGB);
        g=out.createGraphics();g.drawImage(canvas.getScaledInstance(n,n,Image.SCALE_AREA_AVERAGING),0,0,null);g.dispose();
        ImageIO.write(out,"png",new File(file));
    }
    public static void main(String[] args)throws Exception{
        new File("outputs").mkdirs();
        draw(1024,"outputs/没事儿-图标.png");
        draw(400,"outputs/图标预览.png");
        draw(64,"outputs/图标小尺寸.png");
        try(PrintWriter out=new PrintWriter("res/drawable/icon.xml","UTF-8")){out.print(xml);}
    }
}
