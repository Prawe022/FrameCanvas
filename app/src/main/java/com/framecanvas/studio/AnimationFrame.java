package com.framecanvas.studio;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;

import java.io.File;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

public final class AnimationFrame {
    public final List<FrameLayer> layers = new ArrayList<>();
    public int selectedLayer;
    public int durationMs = 83;
    private final int width;
    private final int height;
    private Bitmap reference;
    private GifFrameSource gifSource;
    private boolean referenceVisible = true;
    private Bitmap preview;
    private File referenceCache;
    private boolean referenceDirty;
    private final Deque<HistoryState> undo = new ArrayDeque<>();
    private final Deque<HistoryState> redo = new ArrayDeque<>();
    private static final int HISTORY_LIMIT = 20;

    public AnimationFrame(int width, int height) {
        this.width = width; this.height = height;
        layers.add(new FrameLayer("图层 1", width, height));
    }

    public int width() { return width; }
    public int height() { return height; }
    public FrameLayer currentLayer() { return layers.get(selectedLayer); }
    public boolean hasReference() { return gifSource != null || reference != null || (referenceCache != null && referenceCache.isFile()); }
    public GifFrameSource gifSource() { return gifSource; }
    public boolean isReferenceVisible() { return referenceVisible; }
    public synchronized void setReferenceVisible(boolean visible) { if(referenceVisible==visible)return;referenceVisible=visible;invalidatePreview(); }

    public synchronized Bitmap referenceBitmap() {
        if (reference == null) reference = gifSource != null ? gifSource.render(width, height) : FrameDiskCache.read(referenceCache, width, height);
        return reference;
    }

    public void setReference(Bitmap value) {
        setReference(value,true);
    }

    public synchronized void setReference(Bitmap value,boolean createPreview) {
        if (reference != null && reference != value && !reference.isRecycled()) reference.recycle();
        FrameDiskCache.delete(referenceCache); referenceCache = null;
        if (gifSource != null) gifSource.release();
        gifSource = null; reference = value; referenceDirty = value != null; invalidatePreview();
        if (value != null&&createPreview) preview = scaledPreview(value);
    }

    public synchronized void setGifSource(GifFrameSource value) {
        if (reference != null && !reference.isRecycled()) reference.recycle();
        reference = null; FrameDiskCache.delete(referenceCache); referenceCache = null;
        if (gifSource != null && gifSource != value) gifSource.release();
        gifSource = value; referenceDirty = false; invalidatePreview();
    }

    /** Takes ownership of an extracted reference PNG and decodes it lazily on first display. */
    public synchronized void setReferenceCache(File value) {
        if (reference != null && !reference.isRecycled()) reference.recycle();
        reference = null;
        FrameDiskCache.delete(referenceCache);
        referenceCache = value;
        if (gifSource != null) gifSource.release();
        gifSource = null;
        referenceDirty = false;
        invalidatePreview();
    }

    public synchronized Bitmap previewBitmap() {
        if (preview == null) {
            boolean drawingEmpty = true;
            for (FrameLayer layer : layers) if (layer.hasPixels()) { drawingEmpty = false; break; }
            if (referenceVisible && gifSource != null && drawingEmpty) {
                preview = gifSource.renderPreview(106,82);
            } else if (!referenceVisible || !hasReference()) {
                Bitmap small=Bitmap.createBitmap(106,82,Bitmap.Config.ARGB_8888);Canvas canvas=new Canvas(small);canvas.drawColor(Color.WHITE);
                Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
                for(FrameLayer layer:layers){if(!layer.visible||!layer.hasPixels())continue;Bitmap thumb=layer.safeThumbnailBitmap(106,82);paint.setAlpha(layer.opacity);canvas.drawBitmap(thumb,0,0,paint);thumb.recycle();}
                preview=small.copy(Bitmap.Config.RGB_565,false);small.recycle();
            } else {
                Bitmap composite = composite(Color.WHITE);
                preview = scaledPreview(composite); composite.recycle(); cacheAndRelease();
            }
        }
        Bitmap result=preview.copy(Bitmap.Config.RGB_565,false);
        preview.recycle();preview=null;
        return result;
    }

    public boolean hasPreview() { return preview != null && !preview.isRecycled(); }

    public synchronized void invalidatePreview() { if (preview != null && !preview.isRecycled()) preview.recycle(); preview = null; }

    public AnimationFrame duplicate() {
        cacheAndRelease();
        AnimationFrame copy = new AnimationFrame(width, height);
        copy.layers.get(0).recycle(); copy.layers.clear();
        copy.referenceCache = FrameDiskCache.copy(referenceCache);
        copy.gifSource = gifSource == null ? null : gifSource.copy();
        copy.referenceVisible = referenceVisible;
        if (preview != null) copy.preview = preview.copy(Bitmap.Config.RGB_565, false);
        for (FrameLayer layer : layers) copy.layers.add(layer.copy());
        copy.selectedLayer = Math.min(selectedLayer, copy.layers.size() - 1);
        copy.durationMs = durationMs;
        return copy;
    }

    public void replaceDrawingFrom(AnimationFrame source) {
        for (FrameLayer layer : layers) layer.recycle();
        layers.clear();
        for (FrameLayer layer : source.layers) layers.add(layer.copy());
        selectedLayer = Math.min(source.selectedLayer, layers.size() - 1);
        clearHistory(); invalidatePreview();
    }

    public void addLayer() {
        if (layers.size() >= 32) return;
        checkpointStructure();
        layers.add(selectedLayer + 1, new FrameLayer("图层 " + (layers.size() + 1), width, height));
        selectedLayer++; invalidatePreview();
    }
    public void duplicateLayer() { if (layers.size() < 32) { checkpointStructure();layers.add(selectedLayer + 1, currentLayer().duplicate()); selectedLayer++;invalidatePreview(); } }
    public void deleteLayer() {
        if (layers.size() == 1) { checkpointStructure(); layers.get(0).clearWithoutAllocation(); invalidatePreview(); return; }
        checkpointStructure();layers.remove(selectedLayer).recycle(); selectedLayer = Math.min(selectedLayer, layers.size() - 1);invalidatePreview();
    }
    public synchronized boolean clearLayerWithoutAllocation(int index) {
        if (index < 0 || index >= layers.size()) return false;
        boolean changed = layers.get(index).clearWithoutAllocation();
        if (changed) { clearHistory(); invalidatePreview(); }
        return changed;
    }
    public synchronized void clearAllContentWithoutAllocation() {
        setReference(null, false);
        for (FrameLayer layer : layers) layer.clearWithoutAllocation();
        clearHistory(); invalidatePreview();
    }
    public void moveLayer(int direction) {
        int target = selectedLayer + direction; if (target < 0 || target >= layers.size()) return;
        checkpointStructure();FrameLayer moving = layers.remove(selectedLayer); layers.add(target, moving); selectedLayer = target;invalidatePreview();
    }

    public boolean mergeLayerDown(){if(selectedLayer<=0||selectedLayer>=layers.size())return false;checkpointStructure();FrameLayer top=layers.get(selectedLayer),bottom=layers.get(selectedLayer-1);Canvas canvas=new Canvas(bottom.editBitmap());Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);paint.setAlpha(top.opacity);canvas.drawBitmap(top.bitmap(),0,0,paint);top.recycle();layers.remove(selectedLayer);selectedLayer--;invalidatePreview();return true;}

    public void checkpointStructure(){undo.push(HistoryState.structure(selectedLayer,layers));while(undo.size()>HISTORY_LIMIT)undo.removeLast().recycle();clearStack(redo);}

    public void checkpoint() {
        Bitmap bitmap = currentLayer().bitmap();
        undo.push(new HistoryState(selectedLayer, bitmap.copy(Bitmap.Config.ARGB_8888, true)));
        while (undo.size() > HISTORY_LIMIT) undo.removeLast().recycle(); clearStack(redo);
    }
    public boolean canUndo() { return !undo.isEmpty(); }
    public boolean canRedo() { return !redo.isEmpty(); }
    public boolean undo() {
        if (undo.isEmpty()) return false; HistoryState previous = undo.pop();
        if(previous.structure!=null){redo.push(HistoryState.structure(selectedLayer,layers));restoreStructure(previous);previous.recycle();return true;}
        if (previous.layerIndex >= layers.size()) { previous.recycle(); return false; }
        FrameLayer layer = layers.get(previous.layerIndex); Bitmap bitmap = layer.editBitmap();
        redo.push(new HistoryState(previous.layerIndex, bitmap.copy(Bitmap.Config.ARGB_8888, true)));
        bitmap.eraseColor(Color.TRANSPARENT); new Canvas(bitmap).drawBitmap(previous.bitmap, 0, 0, null);
        selectedLayer = previous.layerIndex; previous.recycle(); return true;
    }
    public boolean redo() {
        if (redo.isEmpty()) return false; HistoryState next = redo.pop();
        if(next.structure!=null){undo.push(HistoryState.structure(selectedLayer,layers));restoreStructure(next);next.recycle();return true;}
        if (next.layerIndex >= layers.size()) { next.recycle(); return false; }
        FrameLayer layer = layers.get(next.layerIndex); Bitmap bitmap = layer.editBitmap();
        undo.push(new HistoryState(next.layerIndex, bitmap.copy(Bitmap.Config.ARGB_8888, true)));
        bitmap.eraseColor(Color.TRANSPARENT); new Canvas(bitmap).drawBitmap(next.bitmap, 0, 0, null);
        selectedLayer = next.layerIndex; next.recycle(); return true;
    }
    private void restoreStructure(HistoryState state){for(FrameLayer layer:layers)layer.recycle();layers.clear();for(FrameLayer layer:state.structure)layers.add(layer.copy());selectedLayer=Math.max(0,Math.min(state.layerIndex,layers.size()-1));invalidatePreview();}

    public Bitmap composite(int backgroundColor) {
        Bitmap out = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888); Canvas canvas = new Canvas(out);
        canvas.drawColor(backgroundColor); Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        Bitmap ref = referenceVisible ? referenceBitmap() : null; if (ref != null) canvas.drawBitmap(ref, 0, 0, paint); drawLayers(canvas, paint); return out;
    }
    public Bitmap transparentComposite() {
        Bitmap out = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888); drawLayers(new Canvas(out), new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG)); return out;
    }
    public void drawLayers(Canvas canvas, Paint paint) { drawLayers(canvas, paint, 255); }
    public void drawLayers(Canvas canvas, Paint paint, int groupAlpha) {
        for (FrameLayer layer : layers) {
            if (!layer.visible || !layer.hasPixels()) continue;
            paint.setAlpha(layer.opacity * groupAlpha / 255); canvas.drawBitmap(layer.bitmap(), 0, 0, paint);
        }
        paint.setAlpha(255);
    }

    public synchronized void cacheAndRelease() {
        cacheAndRelease(false);
    }

    public synchronized void cacheVideoReferenceAndRelease() {
        cacheAndRelease(true);
    }

    private void cacheAndRelease(boolean fastReference) {
        if (reference != null) {
            if (referenceDirty && gifSource == null) {
                try { File replacement = fastReference ? FrameDiskCache.writeFast(reference) : FrameDiskCache.write(reference); FrameDiskCache.delete(referenceCache); referenceCache = replacement; referenceDirty = false; }
                catch (Exception e) { throw new IllegalStateException(e); }
            }
            if (!reference.isRecycled()) reference.recycle(); reference = null;
        }
        for (FrameLayer layer : layers) layer.cacheAndRelease();
    }

    public synchronized void recycle() {
        if (reference != null && !reference.isRecycled()) reference.recycle(); reference = null;
        FrameDiskCache.delete(referenceCache); referenceCache = null;
        if (gifSource != null) gifSource.release(); gifSource = null;
        invalidatePreview();
        for (FrameLayer layer : layers) layer.recycle(); clearHistory();
    }
    private void clearHistory() { clearStack(undo); clearStack(redo); }
    private static Bitmap scaledPreview(Bitmap source) {
        Bitmap scaled = Bitmap.createScaledBitmap(source, 106, 82, true);
        Bitmap result = scaled.copy(Bitmap.Config.RGB_565, false);
        if (scaled != source) scaled.recycle();
        return result;
    }
    private static void clearStack(Deque<HistoryState> stack) { while (!stack.isEmpty()) stack.pop().recycle(); }
    private static final class HistoryState {
        final int layerIndex; final Bitmap bitmap;final List<FrameLayer> structure;
        HistoryState(int layerIndex, Bitmap bitmap) { this.layerIndex = layerIndex; this.bitmap = bitmap;this.structure=null; }
        private HistoryState(int layerIndex,List<FrameLayer> structure){this.layerIndex=layerIndex;this.bitmap=null;this.structure=structure;}
        static HistoryState structure(int selected,List<FrameLayer> source){List<FrameLayer> copy=new ArrayList<>();for(FrameLayer layer:source)copy.add(layer.copy());return new HistoryState(selected,copy);}
        void recycle() { if(bitmap!=null&&!bitmap.isRecycled())bitmap.recycle();if(structure!=null)for(FrameLayer layer:structure)layer.recycle(); }
    }
}
