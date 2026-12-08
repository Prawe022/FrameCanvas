package com.framecanvas.studio;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

public final class AnimationFrame {
    public Bitmap reference;
    public final List<FrameLayer> layers = new ArrayList<>();
    public int selectedLayer;
    public int durationMs = 83;

    private final Deque<HistoryState> undo = new ArrayDeque<>();
    private final Deque<HistoryState> redo = new ArrayDeque<>();
    private static final int HISTORY_LIMIT = 20;

    public AnimationFrame(int width, int height) {
        layers.add(new FrameLayer("图层 1", width, height));
    }

    public int width() { return layers.get(0).bitmap.getWidth(); }
    public int height() { return layers.get(0).bitmap.getHeight(); }
    public FrameLayer currentLayer() { return layers.get(selectedLayer); }

    public AnimationFrame duplicate() {
        AnimationFrame copy = new AnimationFrame(width(), height());
        copy.layers.get(0).recycle();
        copy.layers.clear();
        if (reference != null) copy.reference = reference.copy(Bitmap.Config.ARGB_8888, true);
        for (FrameLayer layer : layers) copy.layers.add(layer.copy());
        copy.selectedLayer = Math.min(selectedLayer, copy.layers.size() - 1);
        copy.durationMs = durationMs;
        return copy;
    }

    public void addLayer() {
        if (layers.size() >= 32) return;
        layers.add(selectedLayer + 1, new FrameLayer("图层 " + (layers.size() + 1), width(), height()));
        selectedLayer++;
        clearHistory();
    }

    public void duplicateLayer() {
        if (layers.size() >= 32) return;
        layers.add(selectedLayer + 1, currentLayer().duplicate());
        selectedLayer++;
        clearHistory();
    }

    public void deleteLayer() {
        if (layers.size() == 1) {
            checkpoint();
            currentLayer().bitmap.eraseColor(Color.TRANSPARENT);
            return;
        }
        FrameLayer removed = layers.remove(selectedLayer);
        removed.recycle();
        selectedLayer = Math.min(selectedLayer, layers.size() - 1);
        clearHistory();
    }

    public void moveLayer(int direction) {
        int target = selectedLayer + direction;
        if (target < 0 || target >= layers.size()) return;
        FrameLayer moving = layers.remove(selectedLayer);
        layers.add(target, moving);
        selectedLayer = target;
        clearHistory();
    }

    public void checkpoint() {
        FrameLayer layer = currentLayer();
        undo.push(new HistoryState(selectedLayer, layer.bitmap.copy(Bitmap.Config.ARGB_8888, true)));
        while (undo.size() > HISTORY_LIMIT) undo.removeLast().recycle();
        clearStack(redo);
    }

    public boolean undo() {
        if (undo.isEmpty()) return false;
        HistoryState previous = undo.pop();
        if (previous.layerIndex >= layers.size()) { previous.recycle(); return false; }
        FrameLayer layer = layers.get(previous.layerIndex);
        redo.push(new HistoryState(previous.layerIndex, layer.bitmap.copy(Bitmap.Config.ARGB_8888, true)));
        layer.bitmap.eraseColor(Color.TRANSPARENT);
        new Canvas(layer.bitmap).drawBitmap(previous.bitmap, 0, 0, null);
        selectedLayer = previous.layerIndex;
        previous.recycle();
        return true;
    }

    public boolean redo() {
        if (redo.isEmpty()) return false;
        HistoryState next = redo.pop();
        if (next.layerIndex >= layers.size()) { next.recycle(); return false; }
        FrameLayer layer = layers.get(next.layerIndex);
        undo.push(new HistoryState(next.layerIndex, layer.bitmap.copy(Bitmap.Config.ARGB_8888, true)));
        layer.bitmap.eraseColor(Color.TRANSPARENT);
        new Canvas(layer.bitmap).drawBitmap(next.bitmap, 0, 0, null);
        selectedLayer = next.layerIndex;
        next.recycle();
        return true;
    }

    public Bitmap composite(int backgroundColor) {
        Bitmap out = Bitmap.createBitmap(width(), height(), Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(out);
        canvas.drawColor(backgroundColor);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        if (reference != null) canvas.drawBitmap(reference, 0, 0, paint);
        drawLayers(canvas, paint);
        return out;
    }

    public Bitmap transparentComposite() {
        Bitmap out = Bitmap.createBitmap(width(), height(), Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(out);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        drawLayers(canvas, paint);
        return out;
    }

    public void drawLayers(Canvas canvas, Paint paint) {
        drawLayers(canvas, paint, 255);
    }

    public void drawLayers(Canvas canvas, Paint paint, int groupAlpha) {
        for (FrameLayer layer : layers) {
            if (!layer.visible) continue;
            paint.setAlpha(layer.opacity * groupAlpha / 255);
            canvas.drawBitmap(layer.bitmap, 0, 0, paint);
        }
        paint.setAlpha(255);
    }

    public void recycle() {
        if (reference != null && !reference.isRecycled()) reference.recycle();
        for (FrameLayer layer : layers) layer.recycle();
        clearHistory();
    }

    private void clearHistory() { clearStack(undo); clearStack(redo); }
    private static void clearStack(Deque<HistoryState> stack) {
        while (!stack.isEmpty()) stack.pop().recycle();
    }

    private static final class HistoryState {
        final int layerIndex;
        final Bitmap bitmap;
        HistoryState(int layerIndex, Bitmap bitmap) { this.layerIndex = layerIndex; this.bitmap = bitmap; }
        void recycle() { if (!bitmap.isRecycled()) bitmap.recycle(); }
    }
}
