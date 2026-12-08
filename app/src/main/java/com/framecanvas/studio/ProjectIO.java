package com.framecanvas.studio;

import android.graphics.Bitmap;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FilterOutputStream;
import java.io.IOException;
import java.io.InterruptedIOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;
import java.util.zip.Deflater;

public final class ProjectIO {
    private static volatile String defaultMode = "animation";

    public static void setDefaultMode(String mode) {
        defaultMode = "painting".equals(mode) ? "painting" : "animation";
    }
    private static final int MAX_FRAMES = 10000;
    private static final int MAX_LAYERS = 32;
    private static final int MAX_ENTRY_BYTES = 512 * 1024 * 1024;
    private static final int MAX_MANIFEST_BYTES = 4 * 1024 * 1024;

    private ProjectIO() { }

    public interface ProgressListener { void onProgress(int percent); }

    public static final class Project {
        public final List<AnimationFrame> frames;
        public final int fps;
        public final int loopStart;
        public final int loopEnd;
        public final String mode;

        Project(List<AnimationFrame> frames, int fps, int loopStart, int loopEnd) {
            this(frames, fps, loopStart, loopEnd, "animation");
        }

        Project(List<AnimationFrame> frames, int fps, int loopStart, int loopEnd, String mode) {
            this.frames = frames;
            this.fps = fps;
            this.loopStart = loopStart;
            this.loopEnd = loopEnd;
            this.mode = "painting".equals(mode) ? "painting" : "animation";
        }
    }

    public static List<AnimationFrame> snapshot(List<AnimationFrame> source) {
        List<AnimationFrame> copy = new ArrayList<>(source.size());
        for (AnimationFrame frame : source) copy.add(frame.snapshotDuplicate());
        return copy;
    }

    public static void save(OutputStream output, List<AnimationFrame> frames,
                            int fps, int loopStart, int loopEnd) throws Exception {
        save(output, frames, fps, loopStart, loopEnd, null);
    }

    public static void save(OutputStream output, List<AnimationFrame> frames,
                            int fps, int loopStart, int loopEnd, ProgressListener progress) throws Exception {
        save(output, frames, fps, loopStart, loopEnd, defaultMode, progress);
    }

    public static void save(OutputStream output, List<AnimationFrame> frames,
                            int fps, int loopStart, int loopEnd, String mode, ProgressListener progress) throws Exception {
        if (frames.isEmpty()) throw new IllegalArgumentException("工程没有动画帧");
        JSONObject manifest = new JSONObject();
        manifest.put("format", "FrameCanvasProject");
        manifest.put("version", 2);
        manifest.put("mode", "painting".equals(mode) ? "painting" : "animation");
        manifest.put("width", frames.get(0).width());
        manifest.put("height", frames.get(0).height());
        manifest.put("fps", fps);
        manifest.put("loopStart", loopStart);
        manifest.put("loopEnd", loopEnd);
        JSONArray frameArray = new JSONArray();
        Map<String, File> gifSources = new HashMap<>();

        // Convert dirty in-memory pixels once. The manifest and ZIP writer below then stream
        // the cached lossless files directly instead of decoding and PNG-compressing them again.
        for(AnimationFrame frame:frames)frame.cacheAndRelease();

        for (int i = 0; i < frames.size(); i++) {
            AnimationFrame frame = frames.get(i);
            JSONObject frameJson = new JSONObject();
            frameJson.put("durationMs", frame.durationMs);
            frameJson.put("selectedLayer", frame.selectedLayer);
            frameJson.put("referenceVisible", frame.isReferenceVisible());
            GifFrameSource gifSource = frame.gifSource();
            if (gifSource != null) {
                String sourcePath = "sources/" + gifSource.id() + ".gif";
                frameJson.put("gifSource", sourcePath); frameJson.put("gifTimeMs", gifSource.timeMs());
                frameJson.put("reference", JSONObject.NULL); gifSources.put(sourcePath, gifSource.file());
            } else frameJson.put("reference", frame.hasReference() ? cacheEntry("reference/" + i,frame.referenceCacheFile()) : JSONObject.NULL);
            JSONArray layers = new JSONArray();
            for (int j = 0; j < frame.layers.size(); j++) {
                FrameLayer layer = frame.layers.get(j);
                JSONObject layerJson = new JSONObject();
                layerJson.put("name", layer.name);
                layerJson.put("visible", layer.visible);
                layerJson.put("locked", layer.locked);
                layerJson.put("opacity", layer.opacity);
                layerJson.put("track", layer.trackId);
                layerJson.put("image", layer.hasPixels() ? cacheEntry("layers/" + i + "/" + j,layer.cacheFile()) : JSONObject.NULL);
                layers.put(layerJson);
            }
            frameJson.put("layers", layers);
            frameArray.put(frameJson);
        }
        manifest.put("frames", frameArray);

        try (ZipOutputStream zip = new ZipOutputStream(output)) {
            // Frame cache entries are already compressed; recompressing them wastes most of
            // the save time and rarely reduces the project meaningfully.
            zip.setLevel(Deflater.NO_COMPRESSION);
            zip.putNextEntry(new ZipEntry("project.json"));
            zip.write(manifest.toString().getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
            report(progress, 10);
            for (Map.Entry<String, File> source : gifSources.entrySet()) writeFile(zip, source.getKey(), source.getValue());
            for (int i = 0; i < frames.size(); i++) {
                AnimationFrame frame = frames.get(i);
                if (frame.gifSource() == null && frame.hasReference()) writeFile(zip, cacheEntry("reference/" + i,frame.referenceCacheFile()),frame.referenceCacheFile());
                for (int j = 0; j < frame.layers.size(); j++) {
                    FrameLayer layer=frame.layers.get(j);if(layer.hasPixels())writeFile(zip,cacheEntry("layers/"+i+"/"+j,layer.cacheFile()),layer.cacheFile());
                }
                report(progress, 10 + (i + 1) * 88 / frames.size());
            }
            zip.finish();
            report(progress, 100);
        }
    }

    private static void report(ProgressListener listener, int percent) {
        if (listener != null) listener.onProgress(Math.max(0, Math.min(100, percent)));
    }

    private static String cacheEntry(String base,File file){return base+(file!=null&&file.getName().endsWith(".fcr")?".fcr":file!=null&&file.getName().endsWith(".fcf")?".fcf":".png");}

    public static Project load(InputStream input) throws Exception {
        Map<String, File> entries = new HashMap<>();
        byte[] manifestBytes = null;
        try (ZipInputStream zip = new ZipInputStream(input)) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                if (!entry.isDirectory()) {
                    String name = entry.getName();
                    if ("project.json".equals(name)) manifestBytes = readEntry(zip, MAX_MANIFEST_BYTES);
                    else {
                        File extracted = FrameDiskCache.writeSource(zip, entryExtension(name), MAX_ENTRY_BYTES);
                        File previous = entries.put(name, extracted);
                        FrameDiskCache.delete(previous);
                    }
                }
                zip.closeEntry();
            }
        } catch (Exception e) {
            deleteEntries(entries);
            throw e;
        }
        if (manifestBytes == null) { deleteEntries(entries); throw new IOException("工程清单丢失"); }
        JSONObject manifest;
        int width, height;
        JSONArray frameArray;
        try {
            manifest = new JSONObject(new String(manifestBytes, StandardCharsets.UTF_8));
            if (!"FrameCanvasProject".equals(manifest.optString("format"))) throw new IOException("不支持的工程格式");
            width = manifest.getInt("width");
            height = manifest.getInt("height");
            if (width < 1 || height < 1 || (long) width * height > 12_000_000L) throw new IOException("工程画布尺寸不安全");
            frameArray = manifest.getJSONArray("frames");
            if (frameArray.length() < 1 || frameArray.length() > MAX_FRAMES) throw new IOException("工程帧数超出范围");
        } catch (Exception e) {
            deleteEntries(entries);
            throw e;
        }

        List<AnimationFrame> frames = new ArrayList<>();
        Map<String, GifFrameSource.Shared> gifSources = new HashMap<>();
        try {
            for (int i = 0; i < frameArray.length(); i++) {
                JSONObject frameJson = frameArray.getJSONObject(i);
                JSONArray layerArray = frameJson.getJSONArray("layers");
                if (layerArray.length() < 1 || layerArray.length() > MAX_LAYERS) throw new IOException("图层数超出范围");
                AnimationFrame frame = new AnimationFrame(width, height);
                frame.layers.get(0).recycle();
                frame.layers.clear();
                frames.add(frame);
                frame.durationMs = Math.max(20, Math.min(10_000, frameJson.optInt("durationMs", 83)));
                frame.setReferenceVisible(frameJson.optBoolean("referenceVisible", true));
                String referenceName = frameJson.isNull("reference") ? "" : frameJson.optString("reference", "");
                String gifName = frameJson.isNull("gifSource") ? "" : frameJson.optString("gifSource", "");
                if (!gifName.isEmpty()) {
                    GifFrameSource.Shared shared = gifSources.get(gifName);
                    if (shared == null) {
                        File sourceFile = entries.remove(gifName);
                        if (sourceFile == null) throw new IOException("GIF 源文件丢失");
                        shared = GifFrameSource.open(sourceFile, gifName.replace("sources/", "").replace(".gif", ""));
                        gifSources.put(gifName, shared);
                    }
                    frame.setGifSource(GifFrameSource.at(shared, frameJson.optInt("gifTimeMs", 0)));
                } else if (!referenceName.isEmpty()) {
                    File referenceFile = entries.remove(referenceName);
                    if (referenceFile == null) throw new IOException("参考图丢失");
                    frame.setReferenceCache(referenceFile);
                }
                for (int j = 0; j < layerArray.length(); j++) {
                    JSONObject layerJson = layerArray.getJSONObject(j);
                    FrameLayer layer = new FrameLayer(layerJson.optString("name", "图层 " + (j + 1)), width, height);
                    String imageName = layerJson.isNull("image") ? "" : layerJson.optString("image", "");
                    if (!imageName.isEmpty()) {
                        File imageFile = entries.remove(imageName);
                        if (imageFile == null) throw new IOException("图层图像丢失");
                        layer.setCacheFile(imageFile);
                    }
                    layer.visible = layerJson.optBoolean("visible", true);
                    layer.locked = layerJson.optBoolean("locked", false);
                    layer.opacity = Math.max(0, Math.min(255, layerJson.optInt("opacity", 255)));
                    layer.trackId = Math.max(0, layerJson.optInt("track", 0));
                    frame.layers.add(layer);
                }
                frame.selectedLayer = Math.max(0, Math.min(frameJson.optInt("selectedLayer", 0), frame.layers.size() - 1));
            }
        } catch (Exception e) {
            recycle(frames);
            deleteEntries(entries);
            throw e;
        }
        deleteEntries(entries);
        int fps = Math.max(1, Math.min(60, manifest.optInt("fps", 12)));
        int loopStart = Math.max(0, Math.min(manifest.optInt("loopStart", 0), frames.size() - 1));
        int loopEnd = Math.max(loopStart, Math.min(manifest.optInt("loopEnd", frames.size() - 1), frames.size() - 1));
        return new Project(frames, fps, loopStart, loopEnd, manifest.optString("mode", "animation"));
    }

    public static void recycle(List<AnimationFrame> frames) {
        for (AnimationFrame frame : frames) frame.recycle();
    }

    private static void writeBitmap(ZipOutputStream zip, String path, Bitmap bitmap) throws IOException {
        zip.putNextEntry(new ZipEntry(path));
        OutputStream interruptible=new FilterOutputStream(zip){private void check() throws InterruptedIOException{if(Thread.currentThread().isInterrupted())throw new InterruptedIOException("保存已中断");}@Override public void write(int b)throws IOException{check();out.write(b);}@Override public void write(byte[] b,int off,int len)throws IOException{check();out.write(b,off,len);}};
        if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, interruptible)) throw new IOException("PNG 写入失败");
        zip.closeEntry();
    }

    private static void writeFile(ZipOutputStream zip, String path, File file) throws IOException {
        zip.putNextEntry(new ZipEntry(path));
        try (FileInputStream input = new FileInputStream(file)) {
            byte[] buffer = new byte[64 * 1024]; int count;
            while ((count = input.read(buffer)) >= 0) {if(Thread.currentThread().isInterrupted())throw new InterruptedIOException("保存已中断");zip.write(buffer, 0, count);}
        }
        zip.closeEntry();
    }

    private static byte[] readEntry(InputStream input, int maxBytes) throws IOException {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        byte[] buffer = new byte[32 * 1024];
        int total = 0;
        int read;
        while ((read = input.read(buffer)) >= 0) {
            total += read;
            if (total > maxBytes) throw new IOException("工程条目过大");
            output.write(buffer, 0, read);
        }
        return output.toByteArray();
    }

    private static String entryExtension(String name) {
        String lower = name.toLowerCase(java.util.Locale.US);
        if (lower.endsWith(".gif")) return ".gif";
        if (lower.endsWith(".png")) return ".png";
        if (lower.endsWith(".fcf")) return ".fcf";
        if (lower.endsWith(".fcr")) return ".fcr";
        return ".bin";
    }

    private static void deleteEntries(Map<String, File> entries) {
        for (File file : entries.values()) FrameDiskCache.delete(file);
        entries.clear();
    }

}
