package com.framecanvas.studio;

import android.graphics.Bitmap;
import android.graphics.RectF;

/** 所有画笔后端的统一生命周期。撤销仍由 AnimationFrame 统一管理。 */
public interface BrushRenderer {
    void initialize();
    void resizeCanvas(int width,int height);
    void setTarget(Bitmap target);
    void beginStroke(StrokePoint point);
    void addPoint(StrokePoint point);
    void endStroke(StrokePoint point);
    void cancelStroke();
    void render();
    void clear();
    boolean undo();
    boolean redo();
    void importBrush(BrushPreset preset);
    RectF dirtyBounds();
    void release();
}
