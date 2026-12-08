package com.framecanvas.studio;

import android.graphics.Bitmap;
import android.graphics.Color;

public final class BrushSettings {
    public enum Type {
        INKING("墨线"), PENCIL("铅笔"), MARKER("马克笔"), AIRBRUSH("喷枪"), TEXTURE("纹理笔"), ERASER("橡皮擦");

        public final String label;
        Type(String label) { this.label = label; }
        @Override public String toString() { return label; }
    }

    public String presetName = "工作室墨线";
    public Type type = Type.INKING;
    public float size = 18f;
    public float hardness = 0.88f;
    public float flow = 0.82f;
    public float opacity = 1f;
    public float spacing = 0.12f;
    public float smoothing = 0.38f;
    public float scatter = 0f;
    public float sizeJitter = 0f;
    public float angle = 0f;
    public float roundness = 1f;
    public float pressureSize = 0.82f;
    public float pressureOpacity = 0.18f;
    public int color = Color.rgb(35, 35, 42);
    public Bitmap importedTip;

    public void clearImportedTip() {
        if (importedTip != null && !importedTip.isRecycled()) importedTip.recycle();
        importedTip = null;
    }
}
