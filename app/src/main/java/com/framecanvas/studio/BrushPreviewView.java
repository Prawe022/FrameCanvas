package com.framecanvas.studio;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;

public final class BrushPreviewView extends View {
    private BrushSettings settings;
    private final StampBrushEngine engine = new StampBrushEngine();
    private final Paint background = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint eraserSample = new Paint(Paint.ANTI_ALIAS_FLAG);
    private Bitmap cached;

    public BrushPreviewView(Context context, BrushSettings settings) {
        super(context);
        this.settings = settings;
        background.setColor(StudioDesign.SURFACE_3);
        eraserSample.setColor(StudioDesign.TEXT_SECONDARY);
        eraserSample.setStrokeCap(Paint.Cap.ROUND);
    }

    public void setBrush(BrushSettings value) { if (settings != value) { settings = value; rebuildCache(); } }
    public void refresh(){rebuildCache();}
    @Override protected void onSizeChanged(int w, int h, int oldw, int oldh) { rebuildCache(); }

    private void rebuildCache() {
        if (getWidth() < 4 || getHeight() < 4) return;
        if (cached != null) cached.recycle(); cached = Bitmap.createBitmap(getWidth(), getHeight(), Bitmap.Config.ARGB_8888);
        Canvas target = new Canvas(cached);
        if (settings.type == BrushSettings.Type.ERASER) { eraserSample.setStrokeWidth(Math.max(18f, settings.size * 1.5f)); target.drawLine(14f,getHeight()*.52f,getWidth()-14f,getHeight()*.52f,eraserSample); }
        float startX=18f,endX=getWidth()-18f,centerY=getHeight()*.52f; engine.begin(target,settings,startX,centerY,.18f);
        int samples=Math.max(24,getWidth()/4); for(int i=1;i<=samples;i++){float t=i/(float)samples; engine.move(startX+(endX-startX)*t,centerY+(float)Math.sin(t*Math.PI*2d)*getHeight()*.12f,.18f+t*.82f);} engine.end(endX,centerY,1f); invalidate();
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float radius=StudioDesign.dp(getContext(),StudioDesign.RADIUS_CONTROL);
        canvas.drawRoundRect(0, 0, getWidth(), getHeight(), radius, radius, background);
        if (getWidth() < 4 || getHeight() < 4) return;
        if (cached == null) rebuildCache(); if (cached != null) canvas.drawBitmap(cached, 0, 0, null);
    }
}
