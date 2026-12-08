package com.framecanvas.studio;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.PorterDuffXfermode;
import android.graphics.RectF;

import java.util.Random;

public final class StampBrushEngine {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final RectF destination = new RectF();
    private final Random random = new Random();
    private Canvas target;
    private BrushSettings settings;
    private Bitmap tip;
    private int tipKey;
    private float lastX;
    private float lastY;
    private float lastPressure;
    private float smoothX;
    private float smoothY;
    private float carried;

    public void begin(Canvas target, BrushSettings settings, float x, float y, float pressure) {
        this.target = target;
        this.settings = settings;
        random.setSeed(System.nanoTime());
        lastX = smoothX = x;
        lastY = smoothY = y;
        lastPressure = normalizePressure(pressure);
        carried = 0f;
        ensureTip();
        drawDab(x, y, lastPressure);
    }

    public void move(float rawX, float rawY, float pressure) {
        if (target == null) return;
        float normalizedPressure = normalizePressure(pressure);
        float follow = 1f - Math.min(0.92f, settings.smoothing);
        smoothX += (rawX - smoothX) * Math.max(0.08f, follow);
        smoothY += (rawY - smoothY) * Math.max(0.08f, follow);
        stampSegment(lastX, lastY, smoothX, smoothY, lastPressure, normalizedPressure);
        lastX = smoothX;
        lastY = smoothY;
        lastPressure = normalizedPressure;
    }

    public void end(float rawX, float rawY, float pressure) {
        if (target == null) return;
        float p = normalizePressure(pressure);
        if (Math.hypot(rawX - lastX, rawY - lastY) > 0.05f) {
            stampSegment(lastX, lastY, rawX, rawY, lastPressure, p);
            drawDab(rawX, rawY, p);
        }
        target = null;
    }

    public void cancel() { target = null; }

    private void stampSegment(float x1, float y1, float x2, float y2, float p1, float p2) {
        float dx = x2 - x1;
        float dy = y2 - y1;
        float distance = (float) Math.hypot(dx, dy);
        if (distance < 0.01f) return;
        float averageSize = settings.size * sizeFactor((p1 + p2) * 0.5f);
        float spacing = Math.max(0.65f, averageSize * Math.max(0.025f, settings.spacing));
        float cursor = spacing - carried;
        while (cursor <= distance) {
            float t = cursor / distance;
            drawDab(x1 + dx * t, y1 + dy * t, p1 + (p2 - p1) * t);
            cursor += spacing;
        }
        carried = distance - (cursor - spacing);
        if (carried >= spacing) carried %= spacing;
    }

    private void drawDab(float x, float y, float pressure) {
        ensureTip();
        float jitter = 1f + (random.nextFloat() * 2f - 1f) * settings.sizeJitter;
        float diameter = Math.max(0.7f, settings.size * sizeFactor(pressure) * Math.max(0.08f, jitter));
        float scatterRadius = diameter * settings.scatter;
        if (scatterRadius > 0f) {
            double direction = random.nextDouble() * Math.PI * 2d;
            float radius = scatterRadius * (float) Math.sqrt(random.nextDouble());
            x += Math.cos(direction) * radius;
            y += Math.sin(direction) * radius;
        }
        float pressureOpacity = (1f - settings.pressureOpacity) + pressure * settings.pressureOpacity;
        float typeFlow = settings.type == BrushSettings.Type.PENCIL ? 0.42f
                : settings.type == BrushSettings.Type.AIRBRUSH ? 0.24f
                : settings.type == BrushSettings.Type.MARKER ? 0.58f : 1f;
        int alpha = Math.max(1, Math.min(255, Math.round(255f * settings.opacity * settings.flow * pressureOpacity * typeFlow)));
        paint.reset();
        paint.setAntiAlias(true);
        paint.setDither(true);
        paint.setFilterBitmap(true);
        paint.setAlpha(settings.type == BrushSettings.Type.ERASER ? 255 : alpha);
        if (settings.type == BrushSettings.Type.ERASER) {
            paint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.CLEAR));
        } else {
            paint.setColorFilter(new PorterDuffColorFilter(settings.color, PorterDuff.Mode.SRC_IN));
        }
        float rotation = settings.angle;
        if (settings.type == BrushSettings.Type.PENCIL || settings.type == BrushSettings.Type.TEXTURE) {
            rotation += random.nextFloat() * 360f;
        }
        target.save();
        target.translate(x, y);
        target.rotate(rotation);
        float halfW = diameter * 0.5f;
        float halfH = halfW * Math.max(0.08f, Math.min(1f, settings.roundness));
        destination.set(-halfW, -halfH, halfW, halfH);
        target.drawBitmap(tip, null, destination, paint);
        target.restore();
    }

    private float sizeFactor(float pressure) {
        return Math.max(0.08f, (1f - settings.pressureSize) + pressure * settings.pressureSize);
    }

    private float normalizePressure(float pressure) {
        return pressure > 0.01f ? Math.max(0.03f, Math.min(1.5f, pressure)) : 1f;
    }

    private void ensureTip() {
        int key = 31 * settings.type.ordinal() + Math.round(settings.hardness * 100f);
        key = 31 * key + System.identityHashCode(settings.importedTip);
        if (tip != null && !tip.isRecycled() && key == tipKey) return;
        if (tip != null && !tip.isRecycled()) tip.recycle();
        tip = makeTip(settings);
        tipKey = key;
    }

    private Bitmap makeTip(BrushSettings brush) {
        final int side = 128;
        int[] pixels = new int[side * side];
        if (brush.importedTip != null && !brush.importedTip.isRecycled()) {
            Bitmap scaled = Bitmap.createScaledBitmap(brush.importedTip, side, side, true);
            int[] source = new int[pixels.length];
            scaled.getPixels(source, 0, side, 0, 0, side, side);
            boolean usesAlpha = false;
            for (int color : source) {
                if (Color.alpha(color) < 250) { usesAlpha = true; break; }
            }
            for (int i = 0; i < source.length; i++) {
                int color = source[i];
                int sourceAlpha = Color.alpha(color);
                int luminance = Math.round(0.299f * Color.red(color) + 0.587f * Color.green(color) + 0.114f * Color.blue(color));
                int alpha = usesAlpha ? sourceAlpha : 255 - luminance;
                pixels[i] = Color.argb(alpha, 255, 255, 255);
            }
            if (scaled != brush.importedTip) scaled.recycle();
        } else {
            float hardness = Math.max(0.02f, Math.min(0.995f, brush.hardness));
            for (int y = 0; y < side; y++) {
                for (int x = 0; x < side; x++) {
                    float nx = (x + 0.5f - side / 2f) / (side / 2f);
                    float ny = (y + 0.5f - side / 2f) / (side / 2f);
                    float distance = (float) Math.hypot(nx, ny);
                    float alpha;
                    if (distance >= 1f) alpha = 0f;
                    else if (distance <= hardness) alpha = 1f;
                    else alpha = (1f - distance) / (1f - hardness);
                    if (brush.type == BrushSettings.Type.AIRBRUSH) alpha = (1f - distance) * (1f - distance);
                    if (brush.type == BrushSettings.Type.PENCIL || brush.type == BrushSettings.Type.TEXTURE) {
                        int noise = hash(x, y);
                        float grain = 0.28f + ((noise >>> 8) & 255) / 255f * 0.72f;
                        alpha *= grain;
                    }
                    if (brush.type == BrushSettings.Type.MARKER) alpha = distance < 0.96f ? 1f : Math.max(0f, (1f - distance) * 25f);
                    pixels[y * side + x] = Color.argb(Math.max(0, Math.min(255, Math.round(alpha * 255f))), 255, 255, 255);
                }
            }
        }
        Bitmap result = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888);
        result.setPixels(pixels, 0, side, 0, 0, side, side);
        return result;
    }

    private static int hash(int x, int y) {
        int value = x * 374761393 + y * 668265263;
        value = (value ^ (value >>> 13)) * 1274126177;
        return value ^ (value >>> 16);
    }
}
