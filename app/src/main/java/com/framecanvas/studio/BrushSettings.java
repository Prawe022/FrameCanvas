package com.framecanvas.studio;

import android.graphics.Bitmap;
import android.graphics.Color;

public final class BrushSettings {
    public enum GrainMode { MOVING, TEXTURIZED }
    public enum TipShape { ROUND, POINTED, PENCIL, CHARCOAL, CHISEL, BRISTLE, AIRBRUSH }
    public enum GrainKind { NONE, PAPER, CHARCOAL, BRISTLE, CANVAS }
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
    public float grainStrength = 0f;
    public float grainScale = 1f;
    public float rotationJitter = 0f;
    public float followStroke = 0f;
    public float tiltInfluence = 0f;
    public GrainMode grainMode = GrainMode.MOVING;
    public TipShape tipShape = TipShape.ROUND;
    public GrainKind grainKind = GrainKind.NONE;
    public int color = Color.rgb(35, 35, 42);
    public Bitmap importedTip;

    public void clearImportedTip() {
        if (importedTip != null && !importedTip.isRecycled()) importedTip.recycle();
        importedTip = null;
    }

    @Override public String toString() { return presetName; }

    public BrushSettings copyValues() {
        BrushSettings copy = new BrushSettings(); copy.copyValuesFrom(this); return copy;
    }

    public void copyValuesFrom(BrushSettings source) {
        presetName = source.presetName; type = source.type; size = source.size; hardness = source.hardness;
        flow = source.flow; opacity = source.opacity; spacing = source.spacing; smoothing = source.smoothing;
        scatter = source.scatter; sizeJitter = source.sizeJitter; angle = source.angle; roundness = source.roundness;
        pressureSize = source.pressureSize; pressureOpacity = source.pressureOpacity; color = source.color;
        grainStrength=source.grainStrength;grainScale=source.grainScale;rotationJitter=source.rotationJitter;followStroke=source.followStroke;tiltInfluence=source.tiltInfluence;grainMode=source.grainMode;
        tipShape=source.tipShape;grainKind=source.grainKind;
        importedTip = source.importedTip;
    }
}
