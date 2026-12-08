package com.framecanvas.studio;

/** Canvas-level properties shared by every brush preset. */
public final class ActiveBrushState {
    private static final ActiveBrushState INSTANCE = new ActiveBrushState();
    public float size = 20f;
    public float eraserSize = 42f;
    public int color = 0xff23232a;
    private ActiveBrushState() { }
    public static ActiveBrushState get() { return INSTANCE; }
    public void capture(BrushSettings brush) {
        if (brush.type == BrushSettings.Type.ERASER) eraserSize = brush.size;
        else { size = brush.size; color = brush.color; }
    }
    public void apply(BrushSettings brush) {
        if (brush.type == BrushSettings.Type.ERASER) brush.size = eraserSize;
        else { brush.size = size; brush.color = color; }
    }
}
