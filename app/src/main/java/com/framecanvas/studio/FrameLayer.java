package com.framecanvas.studio;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;

import java.io.File;

public final class FrameLayer {
    public String name;
    public boolean visible = true;
    public boolean locked;
    public int opacity = 255;
    /** Timeline track ownership. Layers inside one track share this id. */
    public int trackId;
    private final int width;
    private final int height;
    private Bitmap bitmap;
    private File cacheFile;
    private boolean dirty;
    private long contentVersion;

    public FrameLayer(String name, int width, int height) {
        this.name = name;
        this.width = width;
        this.height = height;
    }

    public synchronized Bitmap bitmap() {
        if (bitmap == null) {
            bitmap = FrameDiskCache.read(cacheFile, width, height);
            if (bitmap == null) bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        }
        return bitmap;
    }

    public synchronized Bitmap editBitmap() { dirty = true; contentVersion++; return bitmap(); }
    public synchronized long renderVersion(){return contentVersion^(visible?0x100000000L:0)^(locked?0x200000000L:0)^((long)opacity<<40);}
    public synchronized Bitmap loadedBitmap(){return bitmap!=null&&!bitmap.isRecycled()?bitmap:null;}
    public synchronized boolean hasPixels() { return bitmap != null || (cacheFile != null && cacheFile.isFile()); }

    /** Draws while holding the layer lock so a cache worker cannot recycle the bitmap mid-frame. */
    public synchronized boolean drawTo(Canvas canvas,Paint paint,int alpha,boolean loadFromCache) {
        if(!visible)return false;
        if(bitmap==null&&loadFromCache&&cacheFile!=null&&cacheFile.isFile())bitmap=FrameDiskCache.read(cacheFile,width,height);
        if(bitmap==null||bitmap.isRecycled())return false;
        paint.setAlpha(Math.max(0,Math.min(255,opacity*alpha/255)));canvas.drawBitmap(bitmap,0,0,paint);return true;
    }

    public Bitmap thumbnailBitmap(int targetWidth,int targetHeight){Bitmap source=bitmap;boolean temporary=false;if(source==null&&cacheFile!=null&&cacheFile.isFile()){BitmapFactory.Options bounds=new BitmapFactory.Options();bounds.inJustDecodeBounds=true;BitmapFactory.decodeFile(cacheFile.getAbsolutePath(),bounds);int sample=1;while(bounds.outWidth/sample>targetWidth*2||bounds.outHeight/sample>targetHeight*2)sample*=2;BitmapFactory.Options options=new BitmapFactory.Options();options.inSampleSize=Math.max(1,sample);options.inPreferredConfig=Bitmap.Config.ARGB_8888;source=BitmapFactory.decodeFile(cacheFile.getAbsolutePath(),options);temporary=true;}Bitmap output=Bitmap.createBitmap(targetWidth,targetHeight,Bitmap.Config.ARGB_8888);if(source!=null){float scale=Math.min((float)targetWidth/source.getWidth(),(float)targetHeight/source.getHeight());float width=source.getWidth()*scale,height=source.getHeight()*scale;Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);paint.setAlpha(opacity);new Canvas(output).drawBitmap(source,null,new RectF((targetWidth-width)/2f,(targetHeight-height)/2f,(targetWidth+width)/2f,(targetHeight+height)/2f),paint);}if(temporary&&source!=null&&!source.isRecycled())source.recycle();return output;}

    public synchronized Bitmap safeThumbnailBitmap(int targetWidth,int targetHeight){return thumbnailBitmap(targetWidth,targetHeight);}

    public synchronized void setBitmap(Bitmap value) {
        if (bitmap != null && bitmap != value && !bitmap.isRecycled()) bitmap.recycle();
        FrameDiskCache.delete(cacheFile);
        cacheFile = null;
        bitmap = value;
        dirty = true;
    }

    /** Takes ownership of an extracted PNG and keeps it encoded until the layer is viewed or edited. */
    public synchronized void setCacheFile(File value) {
        if (bitmap != null && !bitmap.isRecycled()) bitmap.recycle();
        bitmap = null;
        if (cacheFile != value) FrameDiskCache.delete(cacheFile);
        cacheFile = value;
        dirty = false;
    }

    public FrameLayer duplicate() {
        FrameLayer copy = copy();
        copy.name = name + " 副本";
        return copy;
    }

    public FrameLayer copy() {
        cacheAndRelease();
        FrameLayer copy = new FrameLayer(name, width, height);
        copy.visible = visible;
        copy.locked = locked;
        copy.opacity = opacity;
        copy.trackId = trackId;
        copy.cacheFile = FrameDiskCache.copy(cacheFile);
        return copy;
    }

    /** Save-safe copy that never evicts the live layer bitmap. */
    public synchronized FrameLayer snapshotCopy(){
        if(bitmap!=null&&dirty){try{File replacement=FrameDiskCache.writeRaw(bitmap);FrameDiskCache.delete(cacheFile);cacheFile=replacement;dirty=false;}catch(Exception error){throw new IllegalStateException(error);}}
        FrameLayer copy=new FrameLayer(name,width,height);copy.visible=visible;copy.locked=locked;copy.opacity=opacity;copy.trackId=trackId;copy.cacheFile=FrameDiskCache.copy(cacheFile);return copy;
    }

    public synchronized void cacheAndRelease() {
        if (bitmap == null) return;
        if (dirty) {
            try {
                File replacement = FrameDiskCache.writeRaw(bitmap);
                FrameDiskCache.delete(cacheFile);
                cacheFile = replacement;
                dirty = false;
            } catch (Exception e) { throw new IllegalStateException(e); }
        }
        if (!bitmap.isRecycled()) bitmap.recycle();
        bitmap = null;
    }

    synchronized File cacheFile(){return cacheFile;}

    public synchronized void recycle() {
        if (bitmap != null && !bitmap.isRecycled()) bitmap.recycle();
        bitmap = null;
        FrameDiskCache.delete(cacheFile);
        cacheFile = null;
        dirty = false;
    }

    public synchronized boolean clearWithoutAllocation() {
        boolean hadPixels = bitmap != null || (cacheFile != null && cacheFile.isFile());
        recycle();
        return hadPixels;
    }
}
