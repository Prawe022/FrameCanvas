package com.framecanvas.studio;

import android.graphics.Bitmap;
import android.graphics.Canvas;

public final class FrameLayer {
    public String name;
    public Bitmap bitmap;
    public boolean visible = true;
    public boolean locked;
    public int opacity = 255;

    public FrameLayer(String name, int width, int height) {
        this.name = name;
        bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
    }

    public FrameLayer duplicate() {
        FrameLayer copy = copy();
        copy.name = name + " 副本";
        return copy;
    }

    public FrameLayer copy() {
        FrameLayer copy = new FrameLayer(name, bitmap.getWidth(), bitmap.getHeight());
        copy.visible = visible;
        copy.locked = locked;
        copy.opacity = opacity;
        new Canvas(copy.bitmap).drawBitmap(bitmap, 0, 0, null);
        return copy;
    }

    public void recycle() {
        if (bitmap != null && !bitmap.isRecycled()) bitmap.recycle();
    }
}
