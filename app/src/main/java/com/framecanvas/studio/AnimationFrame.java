package com.framecanvas.studio;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;

import java.util.ArrayDeque;
import java.util.Deque;

public final class AnimationFrame {
    public Bitmap reference;
    public Bitmap drawing;
    private final Deque<Bitmap> undo = new ArrayDeque<>();
    private final Deque<Bitmap> redo = new ArrayDeque<>();
    private static final int HISTORY_LIMIT = 20;

    public AnimationFrame(int width, int height) {
        drawing = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
    }

    public AnimationFrame duplicate() {
        AnimationFrame copy = new AnimationFrame(drawing.getWidth(), drawing.getHeight());
        if (reference != null) {
            copy.reference = reference.copy(Bitmap.Config.ARGB_8888, true);
        }
        new Canvas(copy.drawing).drawBitmap(drawing, 0, 0, null);
        return copy;
    }

    public void checkpoint() {
        undo.push(drawing.copy(Bitmap.Config.ARGB_8888, true));
        while (undo.size() > HISTORY_LIMIT) {
            Bitmap old = undo.removeLast();
            old.recycle();
        }
        clearStack(redo);
    }

    public boolean undo() {
        if (undo.isEmpty()) return false;
        redo.push(drawing.copy(Bitmap.Config.ARGB_8888, true));
        Bitmap previous = undo.pop();
        drawing.eraseColor(Color.TRANSPARENT);
        new Canvas(drawing).drawBitmap(previous, 0, 0, null);
        previous.recycle();
        return true;
    }

    public boolean redo() {
        if (redo.isEmpty()) return false;
        undo.push(drawing.copy(Bitmap.Config.ARGB_8888, true));
        Bitmap next = redo.pop();
        drawing.eraseColor(Color.TRANSPARENT);
        new Canvas(drawing).drawBitmap(next, 0, 0, null);
        next.recycle();
        return true;
    }

    public Bitmap composite(int backgroundColor) {
        Bitmap out = Bitmap.createBitmap(drawing.getWidth(), drawing.getHeight(), Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(out);
        canvas.drawColor(backgroundColor);
        if (reference != null) canvas.drawBitmap(reference, 0, 0, null);
        canvas.drawBitmap(drawing, 0, 0, null);
        return out;
    }

    public void recycle() {
        if (reference != null && !reference.isRecycled()) reference.recycle();
        if (!drawing.isRecycled()) drawing.recycle();
        clearStack(undo);
        clearStack(redo);
    }

    private static void clearStack(Deque<Bitmap> stack) {
        while (!stack.isEmpty()) {
            Bitmap b = stack.pop();
            if (!b.isRecycled()) b.recycle();
        }
    }
}
