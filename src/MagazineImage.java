package local.mei;

import android.graphics.*;
import java.io.*;
import java.net.*;

/** Read only a bounded image, never HTML, executable content, or external launch URLs. */
final class MagazineImage {
    private static final int CAP=3*1024*1024;
    static Bitmap load(String uri,boolean preview){
        int cap=preview?1024*1024:CAP;
        HttpURLConnection conn=null;
        try {
            if(preview?!VideoFeed.validPreview(uri):!MagazineFeed.validImage(uri))return null;
            conn=(HttpURLConnection)new URL(uri).openConnection();
            conn.setRequestProperty("User-Agent","Meishier/1.5.1 (personal reader)");
            conn.setInstanceFollowRedirects(false);
            conn.setConnectTimeout(3200);conn.setReadTimeout(4500);
            if(conn.getResponseCode()!=200||conn.getContentLengthLong()>cap||
               !String.valueOf(conn.getContentType()).startsWith("image/"))return null;
            try(InputStream in=conn.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){
                byte[] buf=new byte[16384];int r;
                while((r=in.read(buf))>0){
                    if(Thread.currentThread().isInterrupted()||out.size()+r>cap)return null;
                    out.write(buf,0,r);
                }
                byte[] bytes=out.toByteArray();
                BitmapFactory.Options o=new BitmapFactory.Options();
                o.inJustDecodeBounds=true;
                BitmapFactory.decodeByteArray(bytes,0,bytes.length,o);
                if(o.outWidth<=0||o.outHeight<=0||o.outWidth>12000||o.outHeight>12000)return null;
                o.inJustDecodeBounds=false;o.inSampleSize=1;
                if("image/jpeg".equals(o.outMimeType))o.inPreferredConfig=Bitmap.Config.RGB_565;
                while(Math.max(o.outWidth,o.outHeight)/o.inSampleSize>(preview?640:1280))o.inSampleSize*=2;
                return BitmapFactory.decodeByteArray(bytes,0,bytes.length,o);
            }
        }catch(IOException|RuntimeException e){return null;}
        finally{if(conn!=null)conn.disconnect();}
    }
}
