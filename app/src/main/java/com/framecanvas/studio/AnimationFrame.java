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
import java.util.HashSet;
import java.util.Iterator;
import java.io.*;
import java.util.zip.Deflater;
import java.util.zip.DeflaterOutputStream;
import java.util.zip.InflaterInputStream;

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
    private static final int HISTORY_LIMIT = 50;
    private static final int MEMORY_HISTORY_LIMIT = 20;
    private static final int TILE_SIZE = 128;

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

    /** Autosave snapshot without recycling bitmaps currently used by the canvas. */
    public synchronized AnimationFrame snapshotDuplicate(){
        if(reference!=null&&referenceDirty&&gifSource==null){try{File replacement=FrameDiskCache.writeRaw(reference);FrameDiskCache.delete(referenceCache);referenceCache=replacement;referenceDirty=false;}catch(Exception error){throw new IllegalStateException(error);}}
        AnimationFrame copy=new AnimationFrame(width,height);copy.layers.get(0).recycle();copy.layers.clear();copy.referenceCache=FrameDiskCache.copy(referenceCache);copy.gifSource=gifSource==null?null:gifSource.copy();copy.referenceVisible=referenceVisible;if(preview!=null)copy.preview=preview.copy(Bitmap.Config.RGB_565,false);for(FrameLayer layer:layers)copy.layers.add(layer.snapshotCopy());copy.selectedLayer=Math.min(selectedLayer,copy.layers.size()-1);copy.durationMs=durationMs;return copy;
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
        int track=layers.get(selectedLayer).trackId,count=0;
        for(FrameLayer layer:layers)if(layer.trackId==track)count++;
        FrameLayer added=new FrameLayer("图层 " + (count + 1), width, height);added.trackId=track;
        layers.add(selectedLayer + 1, added);
        selectedLayer++; invalidatePreview();
    }
    public void duplicateLayer() { if (layers.size() < 32) { checkpointStructure();layers.add(selectedLayer + 1, currentLayer().duplicate()); selectedLayer++;invalidatePreview(); } }
    public void deleteLayer() {
        int track=layers.get(selectedLayer).trackId,count=0;for(FrameLayer layer:layers)if(layer.trackId==track)count++;
        if (count == 1) { checkpointStructure(); layers.get(selectedLayer).clearWithoutAllocation(); invalidatePreview(); return; }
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
        int target = selectedLayer + direction; if (target < 0 || target >= layers.size()||layers.get(target).trackId!=layers.get(selectedLayer).trackId) return;
        checkpointStructure();FrameLayer moving = layers.remove(selectedLayer); layers.add(target, moving); selectedLayer = target;invalidatePreview();
    }

    public boolean moveLayerTo(int from,int target) {
        if(from<0||from>=layers.size()||target<0||target>=layers.size()||from==target||layers.get(from).trackId!=layers.get(target).trackId)return false;
        checkpointStructure();
        FrameLayer moving=layers.remove(from);layers.add(target,moving);selectedLayer=target;invalidatePreview();return true;
    }

    public boolean toggleLayerVisible(int index) {
        if(index<0||index>=layers.size())return false;
        checkpointStructure();FrameLayer layer=layers.get(index);layer.visible=!layer.visible;invalidatePreview();return true;
    }

    public boolean mergeLayerDown(){if(selectedLayer<=0||selectedLayer>=layers.size()||layers.get(selectedLayer-1).trackId!=layers.get(selectedLayer).trackId)return false;checkpointStructure();FrameLayer top=layers.get(selectedLayer),bottom=layers.get(selectedLayer-1);Canvas canvas=new Canvas(bottom.editBitmap());Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);paint.setAlpha(top.opacity);canvas.drawBitmap(top.bitmap(),0,0,paint);top.recycle();layers.remove(selectedLayer);selectedLayer--;invalidatePreview();return true;}

    private void trimUndo(){while(undo.size()>HISTORY_LIMIT)undo.removeLast().recycle();int position=0;for(Iterator<HistoryState> it=undo.iterator();it.hasNext();){HistoryState state=it.next();if(position++>=MEMORY_HISTORY_LIMIT)state.spill();}}
    public void checkpointStructure(){undo.push(HistoryState.structure(selectedLayer,layers));trimUndo();clearStack(redo);}

    public void checkpoint() {
        HistoryState state=HistoryState.tiles(selectedLayer);captureTiles(state,0,0,width,height);
        undo.push(state);
        trimUndo(); clearStack(redo);
    }
    public void checkpointLowMemory(){HistoryState state=HistoryState.tiles(selectedLayer);captureTiles(state,0,0,width,height);state.spill();undo.push(state);trimUndo();clearStack(redo);}
    public void checkpointRegion(float left,float top,float right,float bottom){HistoryState state=HistoryState.tiles(selectedLayer);captureTiles(state,(int)Math.floor(left),(int)Math.floor(top),(int)Math.ceil(right),(int)Math.ceil(bottom));undo.push(state);trimUndo();clearStack(redo);}
    public void beginTileCheckpoint(float x,float y,float radius){HistoryState state=HistoryState.tiles(selectedLayer);captureTiles(state,(int)Math.floor(x-radius),(int)Math.floor(y-radius),(int)Math.ceil(x+radius),(int)Math.ceil(y+radius));undo.push(state);trimUndo();clearStack(redo);}
    public void extendTileCheckpoint(float x,float y,float radius){HistoryState state=undo.peek();if(state==null||state.structure!=null||state.layerIndex!=selectedLayer){beginTileCheckpoint(x,y,radius);return;}state.ensureLoaded();captureTiles(state,(int)Math.floor(x-radius),(int)Math.floor(y-radius),(int)Math.ceil(x+radius),(int)Math.ceil(y+radius));}
    public void extendTileCheckpointSegment(float x1,float y1,float x2,float y2,float radius){HistoryState state=undo.peek();if(state==null||state.structure!=null||state.layerIndex!=selectedLayer){beginTileCheckpoint(x1,y1,radius);state=undo.peek();}state.ensureLoaded();captureTiles(state,(int)Math.floor(Math.min(x1,x2)-radius),(int)Math.floor(Math.min(y1,y2)-radius),(int)Math.ceil(Math.max(x1,x2)+radius),(int)Math.ceil(Math.max(y1,y2)+radius));}
    private void captureTiles(HistoryState state,int left,int top,int right,int bottom){Bitmap bitmap=currentLayer().bitmap();int x0=Math.max(0,left)/TILE_SIZE,y0=Math.max(0,top)/TILE_SIZE,x1=Math.min(width-1,Math.max(0,right-1))/TILE_SIZE,y1=Math.min(height-1,Math.max(0,bottom-1))/TILE_SIZE;if(right<=0||bottom<=0||left>=width||top>=height)return;for(int ty=y0;ty<=y1;ty++)for(int tx=x0;tx<=x1;tx++){long key=((long)ty<<32)|(tx&0xffffffffL);if(!state.keys.add(key))continue;int x=tx*TILE_SIZE,y=ty*TILE_SIZE,w=Math.min(TILE_SIZE,width-x),h=Math.min(TILE_SIZE,height-y);int[] pixels=new int[w*h];bitmap.getPixels(pixels,0,w,x,y,w,h);state.tiles.add(new TileSnapshot(x,y,w,h,pixels));}}
    public boolean canUndo() { return !undo.isEmpty(); }
    public boolean canRedo() { return !redo.isEmpty(); }
    public boolean undo() {
        if (undo.isEmpty()) return false; HistoryState previous = undo.pop();
        if(previous.structure!=null){redo.push(HistoryState.structure(selectedLayer,layers));restoreStructure(previous);previous.recycle();return true;}
        if (previous.layerIndex >= layers.size()) { previous.recycle(); return false; }
        previous.ensureLoaded();FrameLayer layer=layers.get(previous.layerIndex);Bitmap bitmap=layer.editBitmap();HistoryState inverse=HistoryState.tiles(previous.layerIndex);for(TileSnapshot tile:previous.tiles){int[] pixels=new int[tile.w*tile.h];bitmap.getPixels(pixels,0,tile.w,tile.x,tile.y,tile.w,tile.h);inverse.add(new TileSnapshot(tile.x,tile.y,tile.w,tile.h,pixels));bitmap.setPixels(tile.pixels,0,tile.w,tile.x,tile.y,tile.w,tile.h);}redo.push(inverse);selectedLayer=previous.layerIndex;previous.recycle();invalidatePreview();return true;
    }
    public boolean redo() {
        if (redo.isEmpty()) return false; HistoryState next = redo.pop();
        if(next.structure!=null){undo.push(HistoryState.structure(selectedLayer,layers));restoreStructure(next);next.recycle();return true;}
        if (next.layerIndex >= layers.size()) { next.recycle(); return false; }
        next.ensureLoaded();FrameLayer layer=layers.get(next.layerIndex);Bitmap bitmap=layer.editBitmap();HistoryState inverse=HistoryState.tiles(next.layerIndex);for(TileSnapshot tile:next.tiles){int[] pixels=new int[tile.w*tile.h];bitmap.getPixels(pixels,0,tile.w,tile.x,tile.y,tile.w,tile.h);inverse.add(new TileSnapshot(tile.x,tile.y,tile.w,tile.h,pixels));bitmap.setPixels(tile.pixels,0,tile.w,tile.x,tile.y,tile.w,tile.h);}undo.push(inverse);trimUndo();selectedLayer=next.layerIndex;next.recycle();invalidatePreview();return true;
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
    public void drawLoadedLayers(Canvas canvas,Paint paint,int groupAlpha){for(FrameLayer layer:layers)layer.drawTo(canvas,paint,groupAlpha,false);paint.setAlpha(255);}
    public void drawOnionLayers(Canvas canvas,Paint paint,int groupAlpha){for(FrameLayer layer:layers)layer.drawTo(canvas,paint,groupAlpha,true);paint.setAlpha(255);}
    public void warmForDisplay(){if(referenceVisible&&hasReference())referenceBitmap();for(FrameLayer layer:layers)if(layer.visible&&layer.hasPixels())layer.bitmap();}
    public void drawLayers(Canvas canvas, Paint paint, int groupAlpha) {
        for (FrameLayer layer : layers) layer.drawTo(canvas,paint,groupAlpha,true);
        paint.setAlpha(255);
    }

    public synchronized void cacheAndRelease() {
        cacheAndRelease(true);
    }

    public synchronized void cacheVideoReferenceAndRelease() {
        cacheAndRelease(true);
    }

    synchronized File referenceCacheFile(){return referenceCache;}

    private void cacheAndRelease(boolean fastReference) {
        if (reference != null) {
            if (referenceDirty && gifSource == null) {
                try { File replacement = fastReference ? FrameDiskCache.writeRaw(reference) : FrameDiskCache.write(reference); FrameDiskCache.delete(referenceCache); referenceCache = replacement; referenceDirty = false; }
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
    /** Cold frames must not retain full-canvas undo bitmaps in the app heap. */
    public synchronized void releaseHistory(){clearHistory();}
    private static Bitmap scaledPreview(Bitmap source) {
        Bitmap scaled = Bitmap.createScaledBitmap(source, 106, 82, true);
        Bitmap result = scaled.copy(Bitmap.Config.RGB_565, false);
        if (scaled != source) scaled.recycle();
        return result;
    }
    private static void clearStack(Deque<HistoryState> stack) { while (!stack.isEmpty()) stack.pop().recycle(); }
    private static final class TileSnapshot{final int x,y,w,h;int[] pixels;TileSnapshot(int x,int y,int w,int h,int[] pixels){this.x=x;this.y=y;this.w=w;this.h=h;this.pixels=pixels;}}
    private static final class HistoryState {
        final int layerIndex;final List<FrameLayer> structure;final List<TileSnapshot> tiles=new ArrayList<>();final HashSet<Long> keys=new HashSet<>();File spillFile;
        private HistoryState(int layerIndex,List<FrameLayer> structure){this.layerIndex=layerIndex;this.structure=structure;}
        static HistoryState tiles(int selected){return new HistoryState(selected,null);}
        void add(TileSnapshot tile){tiles.add(tile);keys.add(((long)(tile.y/TILE_SIZE)<<32)|((tile.x/TILE_SIZE)&0xffffffffL));}
        static HistoryState structure(int selected,List<FrameLayer> source){List<FrameLayer> copy=new ArrayList<>();for(FrameLayer layer:source)copy.add(layer.copy());return new HistoryState(selected,copy);}
        void spill(){if(structure!=null||spillFile!=null||tiles.isEmpty())return;File file=FrameDiskCache.newUndoFile();Deflater deflater=new Deflater(Deflater.BEST_SPEED);try(DataOutputStream out=new DataOutputStream(new BufferedOutputStream(new DeflaterOutputStream(new FileOutputStream(file),deflater),64*1024))){out.writeInt(tiles.size());for(TileSnapshot t:tiles){out.writeInt(t.x);out.writeInt(t.y);out.writeInt(t.w);out.writeInt(t.h);for(int pixel:t.pixels)out.writeInt(pixel);}spillFile=file;tiles.clear();keys.clear();}catch(Exception e){file.delete();}finally{deflater.end();}}
        void ensureLoaded(){if(spillFile==null)return;try(DataInputStream in=new DataInputStream(new BufferedInputStream(new InflaterInputStream(new FileInputStream(spillFile)),64*1024))){int count=in.readInt();for(int i=0;i<count;i++){int x=in.readInt(),y=in.readInt(),w=in.readInt(),h=in.readInt();int[] pixels=new int[w*h];for(int p=0;p<pixels.length;p++)pixels[p]=in.readInt();add(new TileSnapshot(x,y,w,h,pixels));}FrameDiskCache.delete(spillFile);spillFile=null;}catch(Exception e){throw new IllegalStateException("撤销缓存读取失败",e);}}
        void recycle() { tiles.clear();keys.clear();FrameDiskCache.delete(spillFile);spillFile=null;if(structure!=null)for(FrameLayer layer:structure)layer.recycle(); }
    }
}
