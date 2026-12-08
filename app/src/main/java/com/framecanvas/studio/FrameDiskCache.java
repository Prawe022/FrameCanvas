package com.framecanvas.studio;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;

import java.io.File;
import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.util.concurrent.atomic.AtomicLong;
import java.util.zip.Deflater;
import java.util.zip.DeflaterOutputStream;
import java.util.zip.InflaterInputStream;

/** Session-scoped lossless disk cache used so animation frames do not stay decoded in RAM. */
public final class FrameDiskCache {
    private static final int FAST_MAGIC = 0x46434631;
    private static final int RAW_MAGIC = 0x46435231;
    private static final int STREAM_RAW_MAGIC = 0x46435232;
    private static final AtomicLong NEXT = new AtomicLong();
    private static File directory;

    private FrameDiskCache() { }

    public static synchronized void initialize(Context context) {
        if (directory != null) return;
        directory = new File(context.getCacheDir(), "framecanvas_" + System.currentTimeMillis());
        if (!directory.mkdirs() && !directory.isDirectory()) throw new IllegalStateException("无法创建帧缓存");
    }

    public static File write(Bitmap bitmap) throws IOException {
        File file = newFile(".png");
        try (FileOutputStream output = new FileOutputStream(file)) {
            if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)) throw new IOException("帧缓存写入失败");
        } catch (Exception e) {
            file.delete();
            if (e instanceof IOException) throw (IOException) e;
            throw new IOException(e);
        }
        return file;
    }

    /** Fast, lossless session cache for decoded video frames. */
    public static File writeFast(Bitmap bitmap) throws IOException {
        File file = newFile(".fcf");
        Bitmap prepared=bitmap.getConfig()==Bitmap.Config.ARGB_8888?bitmap:bitmap.copy(Bitmap.Config.ARGB_8888,false);
        if(prepared==null){file.delete();throw new IOException("视频帧像素格式无法转换");}
        ByteBuffer pixels = ByteBuffer.allocate(prepared.getByteCount());
        prepared.copyPixelsToBuffer(pixels);
        int byteCount = pixels.position();
        Deflater deflater = new Deflater(Deflater.BEST_SPEED);
        try (DataOutputStream output = new DataOutputStream(new BufferedOutputStream(new FileOutputStream(file), 64 * 1024))) {
            output.writeInt(FAST_MAGIC);
            output.writeInt(prepared.getWidth());
            output.writeInt(prepared.getHeight());
            output.writeInt(byteCount);
            try (DeflaterOutputStream compressed = new DeflaterOutputStream(output, deflater, 64 * 1024)) {
                compressed.write(pixels.array(), 0, byteCount);
                compressed.finish();
            }
        } catch (Exception e) {
            file.delete();
            if (e instanceof IOException) throw (IOException) e;
            throw new IOException(e);
        } finally { deflater.end();if(prepared!=bitmap&&!prepared.isRecycled())prepared.recycle(); }
        return file;
    }

    /** Uncompressed lossless working cache, streamed in small row blocks. */
    public static File writeRaw(Bitmap bitmap) throws IOException {
        File file=newFile(".fcr");Bitmap prepared=bitmap.getConfig()==Bitmap.Config.ARGB_8888?bitmap:bitmap.copy(Bitmap.Config.ARGB_8888,false);
        if(prepared==null){file.delete();throw new IOException("像素格式无法转换");}
        int width=prepared.getWidth(),height=prepared.getHeight(),bytes=width*height*4,rows=Math.max(1,Math.min(32,(256*1024)/Math.max(4,width*4)));int[] pixels=new int[width*rows];
        try(DataOutputStream output=new DataOutputStream(new BufferedOutputStream(new FileOutputStream(file),64*1024))){
            output.writeInt(STREAM_RAW_MAGIC);output.writeInt(width);output.writeInt(height);output.writeInt(bytes);
            for(int y=0;y<height;y+=rows){int count=Math.min(rows,height-y),length=width*count;prepared.getPixels(pixels,0,width,0,y,width,count);for(int i=0;i<length;i++)output.writeInt(pixels[i]);}
        }catch(Exception error){file.delete();if(error instanceof IOException)throw(IOException)error;throw new IOException(error);}
        finally{if(prepared!=bitmap&&!prepared.isRecycled())prepared.recycle();}
        return file;
    }

    public static Bitmap read(File file, int width, int height) {
        if (file == null || !file.isFile()) return null;
        Bitmap decoded = file.getName().endsWith(".fcr") ? readRaw(file) : file.getName().endsWith(".fcf") ? readFast(file) : BitmapFactory.decodeFile(file.getAbsolutePath());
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

    private static Bitmap readFast(File file) {
        try (DataInputStream input = new DataInputStream(new BufferedInputStream(new FileInputStream(file), 64 * 1024))) {
            if (input.readInt() != FAST_MAGIC) throw new IOException("快速帧缓存标记错误");
            int width = input.readInt(), height = input.readInt(), byteCount = input.readInt();
            long expected = (long) width * height * 4L;
            if (width < 1 || height < 1 || expected > 64L * 1024L * 1024L || byteCount < expected || byteCount > expected + height * 64L)
                throw new IOException("快速帧缓存尺寸错误");
            byte[] pixels = new byte[byteCount];
            try (InflaterInputStream inflated = new InflaterInputStream(input)) {
                int offset = 0, count;
                while (offset < byteCount && (count = inflated.read(pixels, offset, byteCount - offset)) > 0) offset += count;
                if (offset != byteCount) throw new IOException("快速帧缓存不完整");
            }
            Bitmap bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
            bitmap.copyPixelsFromBuffer(ByteBuffer.wrap(pixels));
            return bitmap;
        } catch (Exception e) { throw new IllegalStateException("快速帧缓存已损坏", e); }
    }

    private static Bitmap readRaw(File file){
        try(FileInputStream stream=new FileInputStream(file);java.nio.channels.FileChannel channel=stream.getChannel()){
            ByteBuffer header=ByteBuffer.allocate(16);while(header.hasRemaining()&&channel.read(header)>0){}header.flip();
            if(header.remaining()<16)throw new IOException("快速像素缓存标记错误");int magic=header.getInt(),width=header.getInt(),height=header.getInt(),bytes=header.getInt();
            long expected=(long)width*height*4L;if(width<1||height<1||expected>64L*1024L*1024L||bytes!=expected)throw new IOException("快速像素缓存尺寸错误");
            if(magic==STREAM_RAW_MAGIC){Bitmap bitmap=Bitmap.createBitmap(width,height,Bitmap.Config.ARGB_8888);int rows=Math.max(1,Math.min(32,(256*1024)/Math.max(4,width*4)));int[] values=new int[width*rows];try(DataInputStream input=new DataInputStream(new BufferedInputStream(new FileInputStream(file),64*1024))){input.skipBytes(16);for(int y=0;y<height;y+=rows){int count=Math.min(rows,height-y),length=width*count;for(int i=0;i<length;i++)values[i]=input.readInt();bitmap.setPixels(values,0,width,0,y,width,count);}}return bitmap;}
            if(magic!=RAW_MAGIC)throw new IOException("快速像素缓存标记错误");
            ByteBuffer pixels=ByteBuffer.allocateDirect(bytes);while(pixels.hasRemaining()&&channel.read(pixels)>0){}if(pixels.hasRemaining())throw new IOException("快速像素缓存不完整");pixels.flip();
            Bitmap bitmap=Bitmap.createBitmap(width,height,Bitmap.Config.ARGB_8888);bitmap.copyPixelsFromBuffer(pixels);return bitmap;
        }catch(Exception error){throw new IllegalStateException("快速像素缓存已损坏",error);}
    }

    public static File copy(File source) {
        if (source == null || !source.isFile()) return null;
        File target = newFile(source.getName().endsWith(".fcr") ? ".fcr" : source.getName().endsWith(".fcf") ? ".fcf" : ".png");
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

    /** Streams a project entry to the session cache without retaining it in the Java heap. */
    public static File writeSource(InputStream input, String extension, long maxBytes) throws IOException {
        if (directory == null) throw new IllegalStateException("帧缓存尚未初始化");
        File file = new File(directory, "source_" + NEXT.incrementAndGet() + extension);
        long total = 0;
        try (BufferedOutputStream output = new BufferedOutputStream(new FileOutputStream(file), 64 * 1024)) {
            byte[] buffer = new byte[64 * 1024];
            int count;
            while ((count = input.read(buffer)) >= 0) {
                total += count;
                if (total > maxBytes) throw new IOException("工程条目过大");
                output.write(buffer, 0, count);
            }
        } catch (Exception e) {
            file.delete();
            if (e instanceof IOException) throw (IOException) e;
            throw new IOException(e);
        }
        return file;
    }

    private static synchronized File newFile(String extension) {
        if (directory == null) throw new IllegalStateException("帧缓存尚未初始化");
        return new File(directory, "frame_" + NEXT.incrementAndGet() + extension);
    }

    static synchronized File newUndoFile() { return newFile(".undo"); }
}
