package com.framecanvas.studio;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.concurrent.atomic.AtomicLong;

/** Session-scoped lossless disk cache used so animation frames do not stay decoded in RAM. */
public final class FrameDiskCache {
    private static final AtomicLong NEXT = new AtomicLong();
    private static File directory;

    private FrameDiskCache() { }

    public static synchronized void initialize(Context context) {
        if (directory != null) return;
        directory = new File(context.getCacheDir(), "framecanvas_" + System.currentTimeMillis());
        if (!directory.mkdirs() && !directory.isDirectory()) throw new IllegalStateException("无法创建帧缓存");
    }

    public static File write(Bitmap bitmap) throws IOException {
        File file = newFile();
        try (FileOutputStream output = new FileOutputStream(file)) {
            if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)) throw new IOException("帧缓存写入失败");
        } catch (Exception e) {
            file.delete();
            if (e instanceof IOException) throw (IOException) e;
            throw new IOException(e);
        }
        return file;
    }

    public static Bitmap read(File file, int width, int height) {
        if (file == null || !file.isFile()) return null;
        Bitmap decoded = BitmapFactory.decodeFile(file.getAbsolutePath());
        if (decoded == null) throw new IllegalStateException("帧缓存已损坏");
        Bitmap result = decoded;
        if (decoded.getWidth() != width || decoded.getHeight() != height || !decoded.isMutable()
                || decoded.getConfig() != Bitmap.Config.ARGB_8888) {
            Bitmap scaled = Bitmap.createScaledBitmap(decoded, width, height, true);
            result = scaled.copy(Bitmap.Config.ARGB_8888, true);
            if (scaled != decoded) scaled.recycle();
            decoded.recycle();
        }
        return result;
    }

    public static File copy(File source) {
        if (source == null || !source.isFile()) return null;
        File target = newFile();
        try (FileInputStream input = new FileInputStream(source); FileOutputStream output = new FileOutputStream(target)) {
            byte[] buffer = new byte[64 * 1024];
            int count;
            while ((count = input.read(buffer)) >= 0) output.write(buffer, 0, count);
            return target;
        } catch (Exception e) {
            target.delete();
            throw new IllegalStateException("无法复制帧缓存", e);
        }
    }

    public static void delete(File file) { if (file != null) file.delete(); }

    public static File writeSource(byte[] bytes, String extension) throws IOException {
        if (directory == null) throw new IllegalStateException("帧缓存尚未初始化");
        File file = new File(directory, "source_" + NEXT.incrementAndGet() + extension);
        try (FileOutputStream output = new FileOutputStream(file)) { output.write(bytes); }
        return file;
    }

    private static synchronized File newFile() {
        if (directory == null) throw new IllegalStateException("帧缓存尚未初始化");
        return new File(directory, "frame_" + NEXT.incrementAndGet() + ".png");
    }
}
