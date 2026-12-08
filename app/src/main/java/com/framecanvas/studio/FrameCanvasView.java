package com.framecanvas.studio;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;

import java.util.ArrayList;
import java.util.List;

public final class FrameCanvasView extends View {
    public enum ToolMode { BRUSH, EYEDROPPER }

    public interface Listener {
        void onStrokeFinished();
        void onFrameChanged();
        void onColorSampled(int color, boolean finished);
    }

    private final Paint bitmapPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint checkerPaint = new Paint();
    private final Paint framePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final StampBrushEngine brushEngine = new StampBrushEngine();
    private final Matrix canvasToView = new Matrix();
    private final Matrix viewToCanvas = new Matrix();
    private final RectF destination = new RectF();
    private final List<AnimationFrame> frames = new ArrayList<>();
    private final BrushSettings brush = new BrushSettings();

    private AnimationFrame current;
    private int currentIndex;
    private float lastX;
    private float lastY;
    private float lastPressure = 1f;
    private boolean drawing;
    private boolean transforming;
    private boolean onionSkin = true;
    private int onionPrevious = 2;
    private int onionNext = 1;
    private int onionAlpha = 42;
    private int referenceAlpha = 150;
    private float userScale = 1f;
    private float userRotation;
    private float userOffsetX;
    private float userOffsetY;
    private float gestureDistance;
    private float gestureAngle;
    private float gestureMidX;
    private float gestureMidY;
    private float gestureStartScale;
    private float gestureStartRotation;
    private float gestureStartOffsetX;
    private float gestureStartOffsetY;
    private Listener listener;
    private ToolMode toolMode = ToolMode.BRUSH;

    public FrameCanvasView(Context context) { super(context); init(); }
    public FrameCanvasView(Context context, AttributeSet attrs) { super(context, attrs); init(); }

    private void init() {
        setBackgroundColor(Color.rgb(27, 30, 40));
        setLayerType(View.LAYER_TYPE_SOFTWARE, null);
        frames.add(new AnimationFrame(1280, 720));
        current = frames.get(0);
    }

    public void setListener(Listener listener) { this.listener = listener; }
    public BrushSettings brush() { return brush; }
    public void setToolMode(ToolMode mode) { toolMode = mode; }
    public ToolMode toolMode() { return toolMode; }
    public List<AnimationFrame> frames() { return frames; }
    public AnimationFrame currentFrame() { return current; }
    public int currentIndex() { return currentIndex; }
    public int canvasWidth() { return current.width(); }
    public int canvasHeight() { return current.height(); }

    public void setFrames(List<AnimationFrame> imported) {
        for (AnimationFrame frame : frames) frame.recycle();
        frames.clear();
        frames.addAll(imported);
        if (frames.isEmpty()) frames.add(new AnimationFrame(1280, 720));
        resetTransform();
        selectFrame(0);
    }

    public void selectFrame(int index) {
        if (frames.isEmpty()) return;
        currentIndex = Math.max(0, Math.min(index, frames.size() - 1));
        current = frames.get(currentIndex);
        invalidate();
        if (listener != null) listener.onFrameChanged();
    }

    public void addBlankFrame(int durationMs) {
        AnimationFrame frame = new AnimationFrame(canvasWidth(), canvasHeight());
        frame.durationMs = durationMs;
        frames.add(currentIndex + 1, frame);
        selectFrame(currentIndex + 1);
    }

    public void duplicateFrame() {
        frames.add(currentIndex + 1, current.duplicate());
        selectFrame(currentIndex + 1);
    }

    public void deleteCurrentFrame() {
        if (frames.size() == 1) {
            current.checkpoint();
            current.currentLayer().bitmap.eraseColor(Color.TRANSPARENT);
        } else {
            AnimationFrame removed = frames.remove(currentIndex);
            removed.recycle();
            selectFrame(Math.min(currentIndex, frames.size() - 1));
        }
        invalidate();
    }

    public void moveCurrentFrame(int direction) {
        int target = currentIndex + direction;
        if (target < 0 || target >= frames.size()) return;
        AnimationFrame moving = frames.remove(currentIndex);
        frames.add(target, moving);
        selectFrame(target);
    }

    public void addLayer() { current.addLayer(); notifyFrameChanged(); }
    public void duplicateLayer() { current.duplicateLayer(); notifyFrameChanged(); }
    public void deleteLayer() { current.deleteLayer(); notifyFrameChanged(); }
    public void moveLayer(int direction) { current.moveLayer(direction); notifyFrameChanged(); }
    public void selectLayer(int index) {
        current.selectedLayer = Math.max(0, Math.min(index, current.layers.size() - 1));
        notifyFrameChanged();
    }
    public void toggleLayerVisible() {
        FrameLayer layer = current.currentLayer();
        layer.visible = !layer.visible;
        notifyFrameChanged();
    }
    public void toggleLayerLocked() {
        FrameLayer layer = current.currentLayer();
        layer.locked = !layer.locked;
        notifyFrameChanged();
    }
    public void setLayerOpacity(int opacity) {
        current.currentLayer().opacity = Math.max(0, Math.min(255, opacity));
        notifyFrameChanged();
    }

    public void setOnionSkin(boolean enabled) { onionSkin = enabled; invalidate(); }
    public boolean isOnionSkin() { return onionSkin; }
    public void setOnionRange(int previous, int next) {
        onionPrevious = Math.max(0, Math.min(5, previous));
        onionNext = Math.max(0, Math.min(5, next));
        invalidate();
    }
    public void setOnionAlpha(int alpha) { onionAlpha = Math.max(5, Math.min(120, alpha)); invalidate(); }
    public void setReferenceAlpha(int alpha) { referenceAlpha = Math.max(0, Math.min(255, alpha)); invalidate(); }
    public boolean undo() { boolean ok = current.undo(); notifyFrameChanged(); return ok; }
    public boolean redo() { boolean ok = current.redo(); notifyFrameChanged(); return ok; }

    public void resetTransform() {
        userScale = 1f;
        userRotation = 0f;
        userOffsetX = 0f;
        userOffsetY = 0f;
        invalidate();
    }

    private void notifyFrameChanged() {
        invalidate();
        if (listener != null) listener.onFrameChanged();
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        updateMatrices();
        canvas.save();
        canvas.concat(canvasToView);
        drawCanvasBackdrop(canvas);
        canvas.clipRect(0, 0, canvasWidth(), canvasHeight());
        if (current.reference != null) {
            bitmapPaint.setAlpha(referenceAlpha);
            canvas.drawBitmap(current.reference, 0, 0, bitmapPaint);
        }
        if (onionSkin) drawOnionFrames(canvas);
        bitmapPaint.setAlpha(255);
        current.drawLayers(canvas, bitmapPaint);
        canvas.restore();
    }

    private void drawCanvasBackdrop(Canvas canvas) {
        framePaint.setStyle(Paint.Style.FILL);
        framePaint.setColor(Color.WHITE);
        framePaint.setShadowLayer(22f / Math.max(0.25f, userScale), 0f, 8f / Math.max(0.25f, userScale), Color.argb(150, 0, 0, 0));
        canvas.drawRect(0, 0, canvasWidth(), canvasHeight(), framePaint);
        framePaint.clearShadowLayer();
        int cell = 32;
        checkerPaint.setStyle(Paint.Style.FILL);
        for (int y = 0; y < canvasHeight(); y += cell) {
            for (int x = 0; x < canvasWidth(); x += cell) {
                checkerPaint.setColor((((x / cell) + (y / cell)) & 1) == 0
                        ? Color.rgb(250, 250, 252) : Color.rgb(237, 238, 242));
                canvas.drawRect(x, y, Math.min(x + cell, canvasWidth()), Math.min(y + cell, canvasHeight()), checkerPaint);
            }
        }
        framePaint.setStyle(Paint.Style.STROKE);
        framePaint.setStrokeWidth(2f / Math.max(0.25f, userScale));
        framePaint.setColor(Color.argb(180, 255, 255, 255));
        canvas.drawRect(0, 0, canvasWidth(), canvasHeight(), framePaint);
    }

    private void drawOnionFrames(Canvas canvas) {
        for (int distance = onionPrevious; distance >= 1; distance--) {
            int index = currentIndex - distance;
            if (index < 0) continue;
            bitmapPaint.setAlpha(Math.max(6, onionAlpha / distance));
            frames.get(index).drawLayers(canvas, bitmapPaint, Math.max(6, onionAlpha / distance));
        }
        for (int distance = onionNext; distance >= 1; distance--) {
            int index = currentIndex + distance;
            if (index >= frames.size()) continue;
            bitmapPaint.setAlpha(Math.max(5, (onionAlpha * 3 / 4) / distance));
            frames.get(index).drawLayers(canvas, bitmapPaint, Math.max(5, (onionAlpha * 3 / 4) / distance));
        }
    }

    private void updateMatrices() {
        float cw = canvasWidth();
        float ch = canvasHeight();
        float baseScale = Math.min(getWidth() / cw, getHeight() / ch) * 0.94f;
        canvasToView.reset();
        canvasToView.postTranslate(-cw / 2f, -ch / 2f);
        canvasToView.postScale(baseScale * userScale, baseScale * userScale);
        canvasToView.postRotate(userRotation);
        canvasToView.postTranslate(getWidth() / 2f + userOffsetX, getHeight() / 2f + userOffsetY);
        canvasToView.invert(viewToCanvas);
        destination.set(0, 0, cw, ch);
        canvasToView.mapRect(destination);
    }

    @Override public boolean onTouchEvent(MotionEvent event) {
        if (!isEnabled()) return false;
        updateMatrices();
        int action = event.getActionMasked();

        if (action == MotionEvent.ACTION_POINTER_DOWN && event.getPointerCount() >= 2) {
            if (drawing) {
                drawing = false;
                brushEngine.cancel();
                current.undo();
                invalidate();
            }
            beginTransform(event);
            return true;
        }
        if (action == MotionEvent.ACTION_MOVE && transforming && event.getPointerCount() >= 2) {
            updateTransform(event);
            return true;
        }
        if (action == MotionEvent.ACTION_POINTER_UP) {
            transforming = false;
            return true;
        }
        if (transforming) return true;

        float[] point = {event.getX(), event.getY()};
        viewToCanvas.mapPoints(point);
        float x = point[0];
        float y = point[1];
        boolean inside = x >= 0 && y >= 0 && x < canvasWidth() && y < canvasHeight();

        switch (action) {
            case MotionEvent.ACTION_DOWN:
                if (toolMode == ToolMode.EYEDROPPER) {
                    if (inside && listener != null) listener.onColorSampled(sampleColor((int) x, (int) y), false);
                    return inside;
                }
                if (!inside || current.currentLayer().locked || !current.currentLayer().visible) return false;
                current.checkpoint();
                drawing = true;
                lastX = x;
                lastY = y;
                lastPressure = event.getPressure();
                brushEngine.begin(new Canvas(current.currentLayer().bitmap), brush, x, y, event.getPressure());
                invalidate();
                return true;
            case MotionEvent.ACTION_MOVE:
                if (toolMode == ToolMode.EYEDROPPER) {
                    if (inside && listener != null) listener.onColorSampled(sampleColor((int) x, (int) y), false);
                    return true;
                }
                if (!drawing) return false;
                int history = event.getHistorySize();
                for (int i = 0; i < history; i++) {
                    float[] old = {event.getHistoricalX(i), event.getHistoricalY(i)};
                    viewToCanvas.mapPoints(old);
                    brushEngine.move(old[0], old[1], event.getHistoricalPressure(i));
                    lastX = old[0];
                    lastY = old[1];
                    lastPressure = event.getHistoricalPressure(i);
                }
                brushEngine.move(x, y, event.getPressure());
                lastX = x;
                lastY = y;
                lastPressure = event.getPressure();
                invalidate();
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                if (toolMode == ToolMode.EYEDROPPER) {
                    if (inside && listener != null) listener.onColorSampled(sampleColor((int) x, (int) y), true);
                    return true;
                }
                if (drawing) { finishStroke(true); return true; }
                break;
        }
        return true;
    }

    private void beginTransform(MotionEvent event) {
        transforming = true;
        gestureDistance = distance(event);
        gestureAngle = angle(event);
        gestureMidX = (event.getX(0) + event.getX(1)) / 2f;
        gestureMidY = (event.getY(0) + event.getY(1)) / 2f;
        gestureStartScale = userScale;
        gestureStartRotation = userRotation;
        gestureStartOffsetX = userOffsetX;
        gestureStartOffsetY = userOffsetY;
    }

    private void updateTransform(MotionEvent event) {
        float nowDistance = Math.max(1f, distance(event));
        float nowAngle = angle(event);
        float midX = (event.getX(0) + event.getX(1)) / 2f;
        float midY = (event.getY(0) + event.getY(1)) / 2f;
        userScale = Math.max(0.25f, Math.min(12f, gestureStartScale * nowDistance / Math.max(1f, gestureDistance)));
        userRotation = gestureStartRotation + nowAngle - gestureAngle;
        userOffsetX = gestureStartOffsetX + midX - gestureMidX;
        userOffsetY = gestureStartOffsetY + midY - gestureMidY;
        invalidate();
    }

    private static float distance(MotionEvent event) {
        return (float) Math.hypot(event.getX(1) - event.getX(0), event.getY(1) - event.getY(0));
    }

    private static float angle(MotionEvent event) {
        return (float) Math.toDegrees(Math.atan2(event.getY(1) - event.getY(0), event.getX(1) - event.getX(0)));
    }

    private void finishStroke(boolean notify) {
        brushEngine.end(lastX, lastY, lastPressure);
        drawing = false;
        if (notify && listener != null) listener.onStrokeFinished();
        invalidate();
    }

    private int sampleColor(int x, int y) {
        x = Math.max(0, Math.min(canvasWidth() - 1, x));
        y = Math.max(0, Math.min(canvasHeight() - 1, y));
        int result = Color.WHITE;
        if (current.reference != null) result = blend(result, current.reference.getPixel(x, y), referenceAlpha);
        for (FrameLayer layer : current.layers) {
            if (layer.visible) result = blend(result, layer.bitmap.getPixel(x, y), layer.opacity);
        }
        return Color.rgb(Color.red(result), Color.green(result), Color.blue(result));
    }

    private static int blend(int background, int foreground, int groupAlpha) {
        float alpha = Color.alpha(foreground) / 255f * groupAlpha / 255f;
        float inverse = 1f - alpha;
        return Color.rgb(
                Math.round(Color.red(foreground) * alpha + Color.red(background) * inverse),
                Math.round(Color.green(foreground) * alpha + Color.green(background) * inverse),
                Math.round(Color.blue(foreground) * alpha + Color.blue(background) * inverse));
    }
}
