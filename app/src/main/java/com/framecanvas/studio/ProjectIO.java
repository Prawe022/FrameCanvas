package com.framecanvas.studio;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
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

public final class ProjectIO {
    private static final int MAX_FRAMES = 240;
    private static final int MAX_LAYERS = 32;
    private static final int MAX_ENTRY_BYTES = 64 * 1024 * 1024;

    private ProjectIO() { }

    public static final class Project {
        public final List<AnimationFrame> frames;
        public final int fps;
        public final int loopStart;
        public final int loopEnd;

        Project(List<AnimationFrame> frames, int fps, int loopStart, int loopEnd) {
            this.frames = frames;
            this.fps = fps;
            this.loopStart = loopStart;
            this.loopEnd = loopEnd;
        }
    }

    public static List<AnimationFrame> snapshot(List<AnimationFrame> source) {
        List<AnimationFrame> copy = new ArrayList<>(source.size());
        for (AnimationFrame frame : source) copy.add(frame.duplicate());
        return copy;
    }

    public static void save(OutputStream output, List<AnimationFrame> frames,
                            int fps, int loopStart, int loopEnd) throws Exception {
        if (frames.isEmpty()) throw new IllegalArgumentException("工程没有动画帧");
        JSONObject manifest = new JSONObject();
        manifest.put("format", "FrameCanvasProject");
        manifest.put("version", 2);
        manifest.put("width", frames.get(0).width());
        manifest.put("height", frames.get(0).height());
        manifest.put("fps", fps);
        manifest.put("loopStart", loopStart);
        manifest.put("loopEnd", loopEnd);
        JSONArray frameArray = new JSONArray();

        for (int i = 0; i < frames.size(); i++) {
            AnimationFrame frame = frames.get(i);
            JSONObject frameJson = new JSONObject();
            frameJson.put("durationMs", frame.durationMs);
            frameJson.put("selectedLayer", frame.selectedLayer);
            frameJson.put("reference", frame.reference == null ? JSONObject.NULL : "reference/" + i + ".png");
            JSONArray layers = new JSONArray();
            for (int j = 0; j < frame.layers.size(); j++) {
                FrameLayer layer = frame.layers.get(j);
                JSONObject layerJson = new JSONObject();
                layerJson.put("name", layer.name);
                layerJson.put("visible", layer.visible);
                layerJson.put("locked", layer.locked);
                layerJson.put("opacity", layer.opacity);
                layerJson.put("image", "layers/" + i + "/" + j + ".png");
                layers.put(layerJson);
            }
            frameJson.put("layers", layers);
            frameArray.put(frameJson);
        }
        manifest.put("frames", frameArray);

        try (ZipOutputStream zip = new ZipOutputStream(output)) {
            zip.putNextEntry(new ZipEntry("project.json"));
            zip.write(manifest.toString().getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
            for (int i = 0; i < frames.size(); i++) {
                AnimationFrame frame = frames.get(i);
                if (frame.reference != null) writeBitmap(zip, "reference/" + i + ".png", frame.reference);
                for (int j = 0; j < frame.layers.size(); j++) {
                    writeBitmap(zip, "layers/" + i + "/" + j + ".png", frame.layers.get(j).bitmap);
                }
            }
            zip.finish();
        }
    }

    public static Project load(InputStream input) throws Exception {
        Map<String, byte[]> entries = new HashMap<>();
        try (ZipInputStream zip = new ZipInputStream(input)) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                if (!entry.isDirectory()) entries.put(entry.getName(), readEntry(zip));
                zip.closeEntry();
            }
        }
        byte[] manifestBytes = entries.get("project.json");
        if (manifestBytes == null) throw new IOException("工程清单丢失");
        JSONObject manifest = new JSONObject(new String(manifestBytes, StandardCharsets.UTF_8));
        if (!"FrameCanvasProject".equals(manifest.optString("format"))) throw new IOException("不支持的工程格式");
        int width = manifest.getInt("width");
        int height = manifest.getInt("height");
        if (width < 1 || height < 1 || (long) width * height > 12_000_000L) throw new IOException("工程画布尺寸不安全");
        JSONArray frameArray = manifest.getJSONArray("frames");
        if (frameArray.length() < 1 || frameArray.length() > MAX_FRAMES) throw new IOException("工程帧数超出范围");

        List<AnimationFrame> frames = new ArrayList<>();
        try {
            for (int i = 0; i < frameArray.length(); i++) {
                JSONObject frameJson = frameArray.getJSONObject(i);
                JSONArray layerArray = frameJson.getJSONArray("layers");
                if (layerArray.length() < 1 || layerArray.length() > MAX_LAYERS) throw new IOException("图层数超出范围");
                AnimationFrame frame = new AnimationFrame(width, height);
                frame.layers.get(0).recycle();
                frame.layers.clear();
                frame.durationMs = Math.max(20, Math.min(10_000, frameJson.optInt("durationMs", 83)));
                String referenceName = frameJson.optString("reference", "");
                if (!referenceName.isEmpty()) frame.reference = decode(entries.get(referenceName), width, height);
                for (int j = 0; j < layerArray.length(); j++) {
                    JSONObject layerJson = layerArray.getJSONObject(j);
                    FrameLayer layer = new FrameLayer(layerJson.optString("name", "图层 " + (j + 1)), width, height);
                    Bitmap decoded = decode(entries.get(layerJson.getString("image")), width, height);
                    layer.bitmap.recycle();
                    layer.bitmap = decoded;
                    layer.visible = layerJson.optBoolean("visible", true);
                    layer.locked = layerJson.optBoolean("locked", false);
                    layer.opacity = Math.max(0, Math.min(255, layerJson.optInt("opacity", 255)));
                    frame.layers.add(layer);
                }
                frame.selectedLayer = Math.max(0, Math.min(frameJson.optInt("selectedLayer", 0), frame.layers.size() - 1));
                frames.add(frame);
            }
        } catch (Exception e) {
            recycle(frames);
            throw e;
        }
        int fps = Math.max(1, Math.min(60, manifest.optInt("fps", 12)));
        int loopStart = Math.max(0, Math.min(manifest.optInt("loopStart", 0), frames.size() - 1));
        int loopEnd = Math.max(loopStart, Math.min(manifest.optInt("loopEnd", frames.size() - 1), frames.size() - 1));
        return new Project(frames, fps, loopStart, loopEnd);
    }

    public static void recycle(List<AnimationFrame> frames) {
        for (AnimationFrame frame : frames) frame.recycle();
    }

    private static void writeBitmap(ZipOutputStream zip, String path, Bitmap bitmap) throws IOException {
        zip.putNextEntry(new ZipEntry(path));
        if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, zip)) throw new IOException("PNG 写入失败");
        zip.closeEntry();
    }

    private static byte[] readEntry(InputStream input) throws IOException {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        byte[] buffer = new byte[32 * 1024];
        int total = 0;
        int read;
        while ((read = input.read(buffer)) >= 0) {
            total += read;
            if (total > MAX_ENTRY_BYTES) throw new IOException("工程条目过大");
            output.write(buffer, 0, read);
        }
        return output.toByteArray();
    }

    private static Bitmap decode(byte[] bytes, int width, int height) throws IOException {
        if (bytes == null) throw new IOException("工程图像丢失");
        Bitmap decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.length);
        if (decoded == null) throw new IOException("工程图像损坏");
        if (decoded.getWidth() == width && decoded.getHeight() == height) {
            Bitmap copy = decoded.copy(Bitmap.Config.ARGB_8888, true);
            decoded.recycle();
            return copy;
        }
        Bitmap scaled = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        new Canvas(scaled).drawBitmap(decoded, null, new android.graphics.Rect(0, 0, width, height), null);
        decoded.recycle();
        return scaled;
    }
}
