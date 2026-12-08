package com.framecanvas.studio;

import android.graphics.Bitmap;

import org.json.JSONObject;
import org.json.JSONArray;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

public final class BrushPresetIO {
    private BrushPresetIO() { }

    public static String importMyPaint(InputStream input, String displayName, BrushSettings brush) throws Exception {
        byte[] bytes = read(input, 4 * 1024 * 1024);
        JSONObject root = new JSONObject(new String(bytes, StandardCharsets.UTF_8));
        JSONObject settings = root.optJSONObject("settings");
        if (settings == null) throw new IOException("不是有效的 MyPaint .myb 笔刷");

        brush.clearImportedTip();
        brush.type = base(settings, "eraser", 0d) > 0.5d ? BrushSettings.Type.ERASER : BrushSettings.Type.TEXTURE;
        brush.presetName = stripExtension(displayName);
        double radiusLog = base(settings, "radius_logarithmic", Math.log(Math.max(1d, brush.size / 2d)));
        brush.size = clamp((float) (Math.exp(radiusLog) * 2d), 1f, 500f);
        brush.opacity = clamp((float) base(settings, "opaque", brush.opacity), 0.01f, 1f);
        double flow = base(settings, "opaque_multiply", brush.flow);
        if (hasPressure(settings, "opaque_multiply")) flow = Math.max(flow, pressureMaximum(settings, "opaque_multiply", 1d));
        brush.flow = clamp((float) flow, 0.01f, 1f);
        brush.hardness = clamp((float) base(settings, "hardness", brush.hardness), 0.02f, 1f);
        double dabs = Math.max(base(settings, "dabs_per_actual_radius", 0d), base(settings, "dabs_per_basic_radius", 0d));
        if (dabs > 0.01) brush.spacing = clamp((float) (1d / (dabs * 2d)), 0.02f, 1f);
        brush.scatter = clamp((float) base(settings, "offset_by_random", 0d), 0f, 2f);
        brush.sizeJitter = clamp((float) base(settings, "radius_by_random", 0d), 0f, 1f);
        brush.roundness = clamp((float) base(settings, "elliptical_dab_ratio", 1d), 0.08f, 1f);
        brush.angle = (float) base(settings, "elliptical_dab_angle", 0d);
        brush.smoothing = clamp((float) base(settings, "slow_tracking", brush.smoothing), 0f, 0.92f);
        brush.pressureSize = hasPressure(settings, "radius_logarithmic") ? 0.9f : 0.35f;
        brush.pressureOpacity = hasPressure(settings, "opaque_multiply") ? 0.85f : 0.1f;
        return brush.presetName;
    }

    public static void importTip(Bitmap source, String displayName, BrushSettings brush) {
        int side = Math.min(512, Math.max(source.getWidth(), source.getHeight()));
        Bitmap square = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888);
        android.graphics.Canvas canvas = new android.graphics.Canvas(square);
        canvas.drawColor(android.graphics.Color.TRANSPARENT);
        android.graphics.Rect destination = fit(source.getWidth(), source.getHeight(), side);
        android.graphics.Paint paint = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG | android.graphics.Paint.FILTER_BITMAP_FLAG);
        canvas.drawBitmap(source, null, destination, paint);
        brush.clearImportedTip();
        brush.importedTip = square;
        brush.type = BrushSettings.Type.TEXTURE;
        brush.presetName = stripExtension(displayName);
        brush.spacing = 0.16f;
    }

    private static android.graphics.Rect fit(int width, int height, int side) {
        float scale = Math.min((float) side / width, (float) side / height);
        int w = Math.max(1, Math.round(width * scale));
        int h = Math.max(1, Math.round(height * scale));
        int left = (side - w) / 2;
        int top = (side - h) / 2;
        return new android.graphics.Rect(left, top, left + w, top + h);
    }

    private static double base(JSONObject settings, String name, double fallback) {
        JSONObject value = settings.optJSONObject(name);
        return value == null ? fallback : value.optDouble("base_value", fallback);
    }

    private static boolean hasPressure(JSONObject settings, String name) {
        JSONObject value = settings.optJSONObject(name);
        JSONObject inputs = value == null ? null : value.optJSONObject("inputs");
        return inputs != null && inputs.has("pressure");
    }

    private static double pressureMaximum(JSONObject settings, String name, double fallback) {
        JSONObject value = settings.optJSONObject(name);
        JSONObject inputs = value == null ? null : value.optJSONObject("inputs");
        JSONArray curve = inputs == null ? null : inputs.optJSONArray("pressure");
        if (curve == null || curve.length() == 0) return fallback;
        JSONArray last = curve.optJSONArray(curve.length() - 1);
        return last == null ? fallback : last.optDouble(1, fallback);
    }

    private static byte[] read(InputStream input, int maximum) throws IOException {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        byte[] buffer = new byte[16 * 1024];
        int total = 0;
        int count;
        while ((count = input.read(buffer)) >= 0) {
            total += count;
            if (total > maximum) throw new IOException("笔刷文件过大");
            output.write(buffer, 0, count);
        }
        return output.toByteArray();
    }

    private static String stripExtension(String name) {
        int dot = name.lastIndexOf('.');
        return dot > 0 ? name.substring(0, dot) : name;
    }

    private static float clamp(float value, float min, float max) { return Math.max(min, Math.min(max, value)); }
}
