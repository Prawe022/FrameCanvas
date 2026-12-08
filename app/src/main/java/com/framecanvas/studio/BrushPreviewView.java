package com.framecanvas.studio;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.view.View;

public final class BrushPreviewView extends View {
    private BrushSettings settings;
    private final StampBrushEngine engine = new StampBrushEngine();
    private final Paint background = new Paint(Paint.ANTI_ALIAS_FLAG);
    private Bitmap cached;

    public BrushPreviewView(Context context, BrushSettings settings) {
        super(context);
        this.settings = settings;
        background.setColor(Color.rgb(246, 246, 249));
    }

    public void setBrush(BrushSettings value) { if (settings != value) { settings = value; rebuildCache(); } }
    public void refresh(){rebuildCache();}
    @Override protected void onSizeChanged(int w, int h, int oldw, int oldh) { rebuildCache(); }

    private void rebuildCache() {
        if (getWidth() < 4 || getHeight() < 4) return;
        if (cached != null) cached.recycle(); cached = Bitmap.createBitmap(getWidth(), getHeight(), Bitmap.Config.ARGB_8888);
        Canvas target = new Canvas(cached);
        if (settings.type == BrushSettings.Type.ERASER) { Paint sample = new Paint(Paint.ANTI_ALIAS_FLAG); sample.setColor(Color.rgb(82,86,102)); sample.setStrokeWidth(Math.max(18f, settings.size * 1.5f)); sample.setStrokeCap(Paint.Cap.ROUND); target.drawLine(14f,getHeight()*.52f,getWidth()-14f,getHeight()*.52f,sample); }
        float startX=18f,endX=getWidth()-18f,centerY=getHeight()*.52f; engine.begin(target,settings,startX,centerY,.18f);
        int samples=Math.max(24,getWidth()/4); for(int i=1;i<=samples;i++){float t=i/(float)samples; engine.move(startX+(endX-startX)*t,centerY+(float)Math.sin(t*Math.PI*2d)*getHeight()*.12f,.18f+t*.82f);} engine.end(endX,centerY,1f); invalidate();
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        canvas.drawRoundRect(0, 0, getWidth(), getHeight(), 14, 14, background);
        if (getWidth() < 4 || getHeight() < 4) return;
        if (cached == null) rebuildCache(); if (cached != null) canvas.drawBitmap(cached, 0, 0, null);
    }
}
