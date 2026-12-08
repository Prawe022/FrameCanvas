package com.framecanvas.studio;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Movie;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.util.UUID;

/** One original GIF shared by all frames; pixels are decoded only when a frame is viewed/exported. */
public final class GifFrameSource {
    public static final class Shared {
        final File file;
        final String id;
        byte[] bytes;
        Movie movie;
        int references;
        Shared(File file, String id) { this.file = file; this.id = id; }
    }

    private final Shared shared;
    private final int timeMs;
    private boolean released;

    private GifFrameSource(Shared shared, int timeMs) { this.shared = shared; this.timeMs = timeMs; synchronized(shared){shared.references++;} }

    public static Shared create(byte[] bytes, Movie decodedMovie) throws IOException {
        File file = FrameDiskCache.writeSource(bytes, ".gif");
        Shared shared = new Shared(file, UUID.randomUUID().toString());
        shared.bytes = bytes;
        shared.movie = decodedMovie != null ? decodedMovie : Movie.decodeByteArray(bytes, 0, bytes.length);
        if (shared.movie == null) throw new IOException("GIF 无法解析");
        return shared;
    }

    public static Shared open(File file, String id) { return new Shared(file, id); }
    public static GifFrameSource at(Shared shared, int timeMs) { return new GifFrameSource(shared, timeMs); }
    public String id() { return shared.id; }
    public File file() { return shared.file; }
    public int timeMs() { return timeMs; }
    public GifFrameSource copy() { return new GifFrameSource(shared,timeMs); }

    public void release() {
        synchronized (shared) {
            if (released) return;
            released = true;
            shared.references = Math.max(0, shared.references - 1);
            if (shared.references == 0) {
                shared.bytes = null;
                shared.movie = null;
                FrameDiskCache.delete(shared.file);
            }
        }
    }

    public Bitmap render(int width, int height) {
        synchronized (shared) {
            ensureMovie();
            Bitmap result = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(result); canvas.drawColor(Color.WHITE);
            drawScaled(canvas,width,height);
            return result;
        }
    }

    public Bitmap renderPreview(int width,int height) {
        synchronized (shared) {
            ensureMovie();
            Bitmap result=Bitmap.createBitmap(width,height,Bitmap.Config.RGB_565);
            Canvas canvas=new Canvas(result);canvas.drawColor(Color.WHITE);drawScaled(canvas,width,height);return result;
        }
    }

    private void drawScaled(Canvas canvas,int width,int height){
        int sourceWidth=Math.max(1,shared.movie.width()),sourceHeight=Math.max(1,shared.movie.height());
        float scale=Math.min((float)width/sourceWidth,(float)height/sourceHeight);
        canvas.save();canvas.translate((width-sourceWidth*scale)/2f,(height-sourceHeight*scale)/2f);canvas.scale(scale,scale);
        shared.movie.setTime(timeMs);shared.movie.draw(canvas,0,0);canvas.restore();
    }

    private void ensureMovie() {
        if (shared.movie != null) return;
        try (FileInputStream input = new FileInputStream(shared.file)) {
            long length = shared.file.length();
            if (length > Integer.MAX_VALUE) throw new IOException("GIF 文件过大");
            byte[] data = new byte[(int) length];
            int offset = 0, count;
            while (offset < data.length && (count = input.read(data, offset, data.length - offset)) > 0) offset += count;
            shared.bytes = data; shared.movie = Movie.decodeByteArray(data, 0, data.length);
            if (shared.movie == null) throw new IOException("GIF 缓存无法解析");
        } catch (IOException e) { throw new IllegalStateException(e); }
    }
}
