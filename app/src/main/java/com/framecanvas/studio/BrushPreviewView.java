package com.framecanvas.studio;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.view.View;

public final class BrushPreviewView extends View {
    private BrushSettings settings;
    private final LegacyStampBrushRenderer engine = new LegacyStampBrushRenderer();
    private final OpenGLStampRenderer gpu = new OpenGLStampRenderer();
    private final Paint background = new Paint(Paint.ANTI_ALIAS_FLAG);
    private Bitmap cached;

    public BrushPreviewView(Context context, BrushSettings settings) {
        super(context);
        this.settings = settings;
        background.setColor(Color.rgb(246, 246, 249));
        gpu.initialize();
    }

    public void setBrush(BrushSettings value) { boolean same=settings==value&&cached!=null;settings=value;if(same)gpu.updateColor(value.color);rebuildCache(!same); }
    @Override protected void onSizeChanged(int w, int h, int oldw, int oldh) { rebuildCache(true); }

    private void rebuildCache() { rebuildCache(true); }
    private void rebuildCache(boolean importPreset) {
        if (getWidth() < 4 || getHeight() < 4) return;
        if (cached != null) cached.recycle(); cached = Bitmap.createBitmap(getWidth(), getHeight(), Bitmap.Config.ARGB_8888);
        Canvas target = new Canvas(cached);
        if (settings.type == BrushSettings.Type.ERASER) { Paint sample = new Paint(Paint.ANTI_ALIAS_FLAG); sample.setColor(Color.rgb(82,86,102)); sample.setStrokeWidth(Math.max(18f, settings.size * 1.5f)); sample.setStrokeCap(Paint.Cap.ROUND); target.drawLine(14f,getHeight()*.52f,getWidth()-14f,getHeight()*.52f,sample); }
        float startX=18f,endX=getWidth()-18f,centerY=getHeight()*.52f;int samples=Math.max(24,getWidth()/4);
        if(FrameCanvasView.useHighQualityRenderer(settings)){gpu.setTarget(cached);if(importPreset)gpu.importBrush(BrushPreset.from(settings));StrokePoint point=new StrokePoint().set(startX,centerY,.18f,0,0,1);gpu.beginStroke(point);for(int i=1;i<=samples;i++){float t=i/(float)samples;gpu.addPoint(point.set(startX+(endX-startX)*t,centerY+(float)Math.sin(t*Math.PI*2d)*getHeight()*.12f,.18f+t*.82f,0,0,1+i*4));}gpu.endStroke(point.set(endX,centerY,1f,0,0,1+samples*4));}
        else{engine.begin(target,settings,startX,centerY,.18f);for(int i=1;i<=samples;i++){float t=i/(float)samples;engine.move(startX+(endX-startX)*t,centerY+(float)Math.sin(t*Math.PI*2d)*getHeight()*.12f,.18f+t*.82f);}engine.end(endX,centerY,1f);}invalidate();
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        canvas.drawRoundRect(0, 0, getWidth(), getHeight(), 14, 14, background);
        if (getWidth() < 4 || getHeight() < 4) return;
        if (cached == null) rebuildCache(); if (cached != null) canvas.drawBitmap(cached, 0, 0, null);
    }

    @Override protected void onDetachedFromWindow(){gpu.release();super.onDetachedFromWindow();}
}
