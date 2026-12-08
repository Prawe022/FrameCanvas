package com.framecanvas.studio;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.view.View;

public final class BrushPreviewView extends View {
    private final BrushSettings settings;
    private final StampBrushEngine engine = new StampBrushEngine();
    private final Paint background = new Paint(Paint.ANTI_ALIAS_FLAG);

    public BrushPreviewView(Context context, BrushSettings settings) {
        super(context);
        this.settings = settings;
        background.setColor(Color.rgb(246, 246, 249));
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        canvas.drawRoundRect(0, 0, getWidth(), getHeight(), 14, 14, background);
        if (getWidth() < 4 || getHeight() < 4) return;
        Bitmap preview = Bitmap.createBitmap(getWidth(), getHeight(), Bitmap.Config.ARGB_8888);
        Canvas target = new Canvas(preview);
        if (settings.type == BrushSettings.Type.ERASER) {
            Paint sample = new Paint(Paint.ANTI_ALIAS_FLAG);
            sample.setColor(Color.rgb(82, 86, 102));
            sample.setStrokeWidth(Math.max(18f, settings.size * 1.5f));
            sample.setStrokeCap(Paint.Cap.ROUND);
            target.drawLine(14f, getHeight() * 0.52f, getWidth() - 14f, getHeight() * 0.52f, sample);
        }
        float startX = 18f;
        float endX = getWidth() - 18f;
        float centerY = getHeight() * 0.52f;
        engine.begin(target, settings, startX, centerY, 0.18f);
        int samples = Math.max(24, getWidth() / 4);
        for (int i = 1; i <= samples; i++) {
            float t = i / (float) samples;
            float x = startX + (endX - startX) * t;
            float y = centerY + (float) Math.sin(t * Math.PI * 2d) * getHeight() * 0.12f;
            engine.move(x, y, 0.18f + t * 0.82f);
        }
        engine.end(endX, centerY, 1f);
        canvas.drawBitmap(preview, 0, 0, null);
        preview.recycle();
    }
}
