package com.framecanvas.studio;

import android.graphics.Color;

public final class BrushSettings {
    public enum Type {
        PEN("钢笔"), PENCIL("铅笔"), MARKER("马克笔"), AIRBRUSH("喷枪"), ERASER("橡皮擦");

        public final String label;
        Type(String label) { this.label = label; }
        @Override public String toString() { return label; }
    }

    public Type type = Type.PEN;
    public float size = 18f;
    public float hardness = 0.85f;
    public float flow = 1f;
    public float opacity = 1f;
    public int color = Color.rgb(35, 35, 42);
}
