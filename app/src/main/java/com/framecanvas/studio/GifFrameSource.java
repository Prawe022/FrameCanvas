package com.framecanvas.studio;
import android.graphics.Bitmap;import android.graphics.Canvas;import android.graphics.Color;import android.graphics.Movie;import java.io.*;import java.util.UUID;
/** Original 1.0.2 GIF source implementation. */
public final class GifFrameSource {
 public static final class Shared {final File file;final String id;Movie movie;int references;Shared(File f,String i){file=f;id=i;}}
 private final Shared shared;private final int timeMs;private boolean released;private GifFrameSource(Shared s,int t){shared=s;timeMs=t;synchronized(s){s.references++;}}
 public static Shared create(File f,Movie m)throws IOException{if(f==null||!f.isFile())throw new IOException("GIF 源文件不存在");Shared s=new Shared(f,UUID.randomUUID().toString());s.movie=m;return s;}
 public static Shared open(File f,String id){return new Shared(f,id);}public static GifFrameSource at(Shared s,int t){return new GifFrameSource(s,t);}public String id(){return shared.id;}public File file(){return shared.file;}public int timeMs(){return timeMs;}public GifFrameSource copy(){return new GifFrameSource(shared,timeMs);}
 public void release(){synchronized(shared){if(released)return;released=true;shared.references=Math.max(0,shared.references-1);if(shared.references==0){shared.movie=null;FrameDiskCache.delete(shared.file);}}}
 public Bitmap render(int w,int h){synchronized(shared){ensure();Bitmap b=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);Canvas c=new Canvas(b);c.drawColor(Color.WHITE);draw(c,w,h);return b;}}
 public Bitmap renderPreview(int w,int h){synchronized(shared){ensure();Bitmap b=Bitmap.createBitmap(w,h,Bitmap.Config.RGB_565);Canvas c=new Canvas(b);c.drawColor(Color.WHITE);draw(c,w,h);return b;}}
 private void draw(Canvas c,int w,int h){int sw=Math.max(1,shared.movie.width()),sh=Math.max(1,shared.movie.height());float s=Math.min(w/(float)sw,h/(float)sh);c.save();c.translate((w-sw*s)/2f,(h-sh*s)/2f);c.scale(s,s);shared.movie.setTime(timeMs);shared.movie.draw(c,0,0);c.restore();}
 private void ensure(){if(shared.movie!=null)return;try(BufferedInputStream in=new BufferedInputStream(new FileInputStream(shared.file),65536)){shared.movie=Movie.decodeStream(in);if(shared.movie==null)throw new IOException("GIF 无法解析");}catch(IOException e){throw new IllegalStateException(e);}}
}
