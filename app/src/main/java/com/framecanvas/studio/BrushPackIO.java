package com.framecanvas.studio;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/** Safe, data-only brush pack installer. No executable plug-in code is loaded. */
public final class BrushPackIO {
    private static final int MAX_PACK_BYTES = 64 * 1024 * 1024;
    private static final int MAX_ENTRY_BYTES = 8 * 1024 * 1024;
    private static final int MAX_BRUSHES = 128;
    private static final String FORMAT = "FrameCanvasBrushPack";

    private BrushPackIO() { }

    public static List<BrushSettings> importAny(InputStream input, String displayName) throws Exception {
        byte[] bytes = read(input, MAX_PACK_BYTES);
        if (isPng(bytes)) {
            Bitmap bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.length);
            if (bitmap == null) throw new IOException("PNG 笔尖无法解析");
            BrushSettings brush = new BrushSettings();
            BrushPresetIO.importTip(bitmap, displayName, brush);
            bitmap.recycle();
            return Collections.singletonList(brush);
        }
        if (isZip(bytes)) return importZip(bytes, displayName);
        String text = new String(bytes, StandardCharsets.UTF_8).trim();
        if (text.startsWith("{")) {
            JSONObject root = new JSONObject(text);
            if (root.optJSONObject("settings") != null) {
                BrushSettings brush = new BrushSettings();
                BrushPresetIO.importMyPaint(new ByteArrayInputStream(bytes), displayName, brush);
                return Collections.singletonList(brush);
            }
            if (FORMAT.equals(root.optString("format")) || root.optJSONArray("brushes") != null)
                return parseManifest(root, Collections.emptyMap(), stripExtension(displayName));
        }
        throw new IOException("无法识别该笔刷文件。若这是画世界 Pro 的专有 .bru，请提供你有权使用的导出样本；其格式没有公开规范，不能安全猜测解析");
    }

    private static List<BrushSettings> importZip(byte[] bytes, String displayName) throws Exception {
        Map<String, byte[]> entries = new HashMap<>();
        int total = 0;
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(bytes))) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                String name = normalized(entry.getName());
                if (entry.isDirectory()) continue;
                byte[] value = read(zip, MAX_ENTRY_BYTES);
                total += value.length;
                if (total > MAX_PACK_BYTES) throw new IOException("笔刷包解压后过大");
                entries.put(name, value);
            }
        }
        byte[] manifestBytes = null;
        for (Map.Entry<String, byte[]> entry : entries.entrySet())
            if (entry.getKey().equals("manifest.json") || entry.getKey().endsWith("/manifest.json")) { manifestBytes = entry.getValue(); break; }
        if (manifestBytes != null) {
            JSONObject manifest = new JSONObject(new String(manifestBytes, StandardCharsets.UTF_8));
            return parseManifest(manifest, entries, stripExtension(displayName));
        }

        List<BrushSettings> result = new ArrayList<>();
        for (Map.Entry<String, byte[]> entry : entries.entrySet()) {
            if (result.size() >= MAX_BRUSHES) throw new IOException("单个笔刷包最多包含 " + MAX_BRUSHES + " 支笔刷");
            String lower = entry.getKey().toLowerCase(Locale.US);
            String leaf = leaf(entry.getKey());
            if (lower.endsWith(".myb")) {
                BrushSettings brush = new BrushSettings();
                BrushPresetIO.importMyPaint(new ByteArrayInputStream(entry.getValue()), leaf, brush);
                result.add(brush);
            } else if (lower.endsWith(".png") && !lower.contains("preview") && !lower.contains("thumb") && !lower.contains("icon")) {
                Bitmap bitmap = BitmapFactory.decodeByteArray(entry.getValue(), 0, entry.getValue().length);
                if (bitmap != null) {
                    BrushSettings brush = new BrushSettings();
                    BrushPresetIO.importTip(bitmap, leaf, brush);
                    bitmap.recycle();
                    result.add(brush);
                }
            }
        }
        if (result.isEmpty()) throw new IOException("压缩包中没有 manifest.json、.myb 或 PNG 笔尖");
        return result;
    }

    private static List<BrushSettings> parseManifest(JSONObject root, Map<String, byte[]> entries, String fallbackName) throws Exception {
        JSONArray brushes = root.optJSONArray("brushes");
        if (brushes == null) {
            brushes = new JSONArray();
            brushes.put(root);
        }
        if (brushes.length() == 0 || brushes.length() > MAX_BRUSHES) throw new IOException("笔刷包数量无效");
        List<BrushSettings> result = new ArrayList<>();
        for (int i = 0; i < brushes.length(); i++) {
            JSONObject value = brushes.getJSONObject(i);
            BrushSettings brush = new BrushSettings();
            String tipPath = normalized(value.optString("tip", ""));
            byte[] tipBytes = entries.get(tipPath);
            if (tipBytes != null) {
                Bitmap bitmap = BitmapFactory.decodeByteArray(tipBytes, 0, tipBytes.length);
                if (bitmap == null) throw new IOException("无法解析笔尖：" + tipPath);
                BrushPresetIO.importTip(bitmap, value.optString("name", fallbackName), brush);
                bitmap.recycle();
            }
            applyJson(value, brush, fallbackName + " " + (i + 1));
            result.add(brush);
        }
        return result;
    }

    public static void saveInstalled(Context context, BrushSettings brush) throws Exception {
        File directory = directory(context);
        String id = Integer.toHexString(brush.presetName.hashCode()) + "_" + safeName(brush.presetName);
        JSONObject json = toJson(brush);
        if (brush.importedTip != null && !brush.importedTip.isRecycled()) {
            String tipName = id + ".png";
            try (FileOutputStream output = new FileOutputStream(new File(directory, tipName))) {
                if (!brush.importedTip.compress(Bitmap.CompressFormat.PNG, 100, output)) throw new IOException("无法保存笔尖");
            }
            json.put("tipFile", tipName);
        }
        File target = new File(directory, id + ".json");
        try (FileOutputStream output = new FileOutputStream(target)) {
            output.write(json.toString().getBytes(StandardCharsets.UTF_8));
        }
    }

    public static List<BrushSettings> loadInstalled(Context context) {
        List<BrushSettings> result = new ArrayList<>();
        File directory = directory(context);
        File[] files = directory.listFiles((dir, name) -> name.endsWith(".json"));
        if (files == null) return result;
        for (File file : files) {
            if (result.size() >= MAX_BRUSHES) break;
            try (FileInputStream input = new FileInputStream(file)) {
                JSONObject json = new JSONObject(new String(read(input, MAX_ENTRY_BYTES), StandardCharsets.UTF_8));
                BrushSettings brush = new BrushSettings();
                String tipFile = json.optString("tipFile", "");
                if (!tipFile.isEmpty()) {
                    Bitmap tip = BitmapFactory.decodeFile(new File(directory, safeName(tipFile)).getAbsolutePath());
                    if (tip != null) brush.importedTip = tip;
                }
                applyJson(json, brush, stripExtension(file.getName()));
                result.add(brush);
            } catch (Exception ignored) { }
        }
        return result;
    }

    private static JSONObject toJson(BrushSettings b) throws Exception {
        JSONObject o = new JSONObject();
        o.put("format", FORMAT); o.put("version", 1); o.put("name", b.presetName);
        o.put("type", b.type.name()); o.put("tipShape", b.tipShape.name()); o.put("grainKind", b.grainKind.name()); o.put("grainMode", b.grainMode.name());
        o.put("size", b.size); o.put("hardness", b.hardness); o.put("flow", b.flow); o.put("opacity", b.opacity); o.put("spacing", b.spacing); o.put("smoothing", b.smoothing);
        o.put("scatter", b.scatter); o.put("sizeJitter", b.sizeJitter); o.put("angle", b.angle); o.put("roundness", b.roundness); o.put("pressureSize", b.pressureSize); o.put("pressureOpacity", b.pressureOpacity);
        o.put("grainStrength", b.grainStrength); o.put("grainScale", b.grainScale); o.put("rotationJitter", b.rotationJitter); o.put("followStroke", b.followStroke); o.put("tiltInfluence", b.tiltInfluence); o.put("color", b.color);
        return o;
    }

    private static void applyJson(JSONObject o, BrushSettings b, String fallbackName) {
        b.presetName = o.optString("name", fallbackName);
        b.type = enumValue(BrushSettings.Type.class, o.optString("type"), b.type);
        b.tipShape = enumValue(BrushSettings.TipShape.class, o.optString("tipShape"), b.tipShape);
        b.grainKind = enumValue(BrushSettings.GrainKind.class, o.optString("grainKind"), b.grainKind);
        b.grainMode = enumValue(BrushSettings.GrainMode.class, o.optString("grainMode"), b.grainMode);
        b.size = number(o,"size",b.size); b.hardness=number(o,"hardness",b.hardness); b.flow=number(o,"flow",b.flow); b.opacity=number(o,"opacity",b.opacity);
        b.spacing=number(o,"spacing",b.spacing); b.smoothing=number(o,"smoothing",b.smoothing); b.scatter=number(o,"scatter",b.scatter); b.sizeJitter=number(o,"sizeJitter",b.sizeJitter);
        b.angle=number(o,"angle",b.angle); b.roundness=number(o,"roundness",b.roundness); b.pressureSize=number(o,"pressureSize",b.pressureSize); b.pressureOpacity=number(o,"pressureOpacity",b.pressureOpacity);
        b.grainStrength=number(o,"grainStrength",b.grainStrength); b.grainScale=number(o,"grainScale",b.grainScale); b.rotationJitter=number(o,"rotationJitter",b.rotationJitter); b.followStroke=number(o,"followStroke",b.followStroke); b.tiltInfluence=number(o,"tiltInfluence",b.tiltInfluence);
        b.color = o.optInt("color", b.color);
    }

    private static float number(JSONObject o, String key, float fallback) { return (float)o.optDouble(key, fallback); }
    private static <T extends Enum<T>> T enumValue(Class<T> type, String value, T fallback) { try { return Enum.valueOf(type, value); } catch (Exception ignored) { return fallback; } }
    private static File directory(Context context) { File file = new File(context.getFilesDir(), "installed_brushes"); if (!file.exists()) file.mkdirs(); return file; }
    private static boolean isZip(byte[] b) { return b.length >= 4 && b[0] == 'P' && b[1] == 'K'; }
    private static boolean isPng(byte[] b) { return b.length >= 8 && (b[0]&255)==137 && b[1]=='P' && b[2]=='N' && b[3]=='G'; }
    private static String normalized(String name) throws IOException { String n=name.replace('\\','/'); if(n.startsWith("/")||n.contains("../"))throw new IOException("笔刷包包含不安全路径"); return n; }
    private static String safeName(String name) { return name.replaceAll("[^a-zA-Z0-9._-]", "_"); }
    private static String leaf(String name) { int slash=name.lastIndexOf('/'); return slash>=0?name.substring(slash+1):name; }
    private static String stripExtension(String name) { int dot=name.lastIndexOf('.'); return dot>0?name.substring(0,dot):name; }
    private static byte[] read(InputStream input, int maximum) throws IOException { ByteArrayOutputStream output=new ByteArrayOutputStream();byte[] buffer=new byte[16384];int total=0,count;while((count=input.read(buffer))>=0){total+=count;if(total>maximum)throw new IOException("笔刷文件过大");output.write(buffer,0,count);}return output.toByteArray(); }
}
