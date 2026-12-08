package com.framecanvas.studio;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BlurMaskFilter;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;

import java.util.ArrayList;
import java.util.List;

public final class FrameCanvasView extends View {
    public interface Listener { void onStrokeFinished(); }

    private final Paint bitmapPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
    private final Paint checkerPaint = new Paint();
    private final Matrix canvasToView = new Matrix();
    private final Matrix viewToCanvas = new Matrix();
    private final RectF destination = new RectF();
    private final List<AnimationFrame> frames = new ArrayList<>();
    private final BrushSettings brush = new BrushSettings();
    private AnimationFrame current;
    private int currentIndex;
    private float lastX;
    private float lastY;
    private boolean drawing;
    private boolean onionSkin = true;
    private Listener listener;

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
    public List<AnimationFrame> frames() { return frames; }
    public int currentIndex() { return currentIndex; }
    public int canvasWidth() { return current.drawing.getWidth(); }
    public int canvasHeight() { return current.drawing.getHeight(); }

    public void setFrames(List<AnimationFrame> imported) {
        for (AnimationFrame frame : frames) frame.recycle();
        frames.clear();
        frames.addAll(imported);
        if (frames.isEmpty()) frames.add(new AnimationFrame(1280, 720));
        selectFrame(0);
    }

    public void selectFrame(int index) {
        if (frames.isEmpty()) return;
        currentIndex = Math.max(0, Math.min(index, frames.size() - 1));
        current = frames.get(currentIndex);
        invalidate();
    }

    public void addBlankFrame() {
        AnimationFrame frame = new AnimationFrame(canvasWidth(), canvasHeight());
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
            current.drawing.eraseColor(Color.TRANSPARENT);
        } else {
            AnimationFrame removed = frames.remove(currentIndex);
            removed.recycle();
            selectFrame(Math.min(currentIndex, frames.size() - 1));
        }
        invalidate();
    }

    public void setOnionSkin(boolean enabled) { onionSkin = enabled; invalidate(); }
    public boolean isOnionSkin() { return onionSkin; }
    public boolean undo() { boolean ok = current.undo(); invalidate(); return ok; }
    public boolean redo() { boolean ok = current.redo(); invalidate(); return ok; }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        updateMatrices();
        drawCheckerboard(canvas);
        canvas.save();
        canvas.concat(canvasToView);
        if (current.reference != null) {
            bitmapPaint.setAlpha(255);
            canvas.drawBitmap(current.reference, 0, 0, bitmapPaint);
        } else {
            canvas.drawColor(Color.WHITE);
        }
        if (onionSkin && currentIndex > 0) {
            bitmapPaint.setAlpha(45);
            canvas.drawBitmap(frames.get(currentIndex - 1).drawing, 0, 0, bitmapPaint);
        }
        bitmapPaint.setAlpha(255);
        canvas.drawBitmap(current.drawing, 0, 0, bitmapPaint);
        canvas.restore();
    }

    private void updateMatrices() {
        float cw = canvasWidth();
        float ch = canvasHeight();
        float scale = Math.min(getWidth() / cw, getHeight() / ch) * 0.94f;
        float left = (getWidth() - cw * scale) / 2f;
        float top = (getHeight() - ch * scale) / 2f;
        canvasToView.reset();
        canvasToView.postScale(scale, scale);
        canvasToView.postTranslate(left, top);
        canvasToView.invert(viewToCanvas);
        destination.set(left, top, left + cw * scale, top + ch * scale);
    }

    private void drawCheckerboard(Canvas canvas) {
        int size = 20;
        checkerPaint.setStyle(Paint.Style.FILL);
        for (int y = (int) destination.top; y < destination.bottom; y += size) {
            for (int x = (int) destination.left; x < destination.right; x += size) {
                boolean odd = ((x / size) + (y / size)) % 2 == 0;
                checkerPaint.setColor(odd ? Color.rgb(238, 238, 241) : Color.rgb(218, 218, 223));
                canvas.drawRect(x, y, Math.min(x + size, destination.right), Math.min(y + size, destination.bottom), checkerPaint);
            }
        }
    }

    @Override public boolean onTouchEvent(MotionEvent event) {
        if (!isEnabled()) return false;
        float[] point = {event.getX(), event.getY()};
        viewToCanvas.mapPoints(point);
        float x = point[0];
        float y = point[1];
        boolean inside = x >= 0 && y >= 0 && x < canvasWidth() && y < canvasHeight();

        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                if (!inside) return false;
                current.checkpoint();
                drawing = true;
                lastX = x;
                lastY = y;
                configurePaint(event.getPressure());
                drawSegment(x, y, x + 0.01f, y + 0.01f);
                invalidate();
                return true;
            case MotionEvent.ACTION_MOVE:
                if (!drawing) return false;
                configurePaint(event.getPressure());
                int history = event.getHistorySize();
                for (int i = 0; i < history; i++) {
                    float[] old = {event.getHistoricalX(i), event.getHistoricalY(i)};
                    viewToCanvas.mapPoints(old);
                    drawSegment(lastX, lastY, old[0], old[1]);
                    lastX = old[0];
                    lastY = old[1];
                }
                drawSegment(lastX, lastY, x, y);
                lastX = x;
                lastY = y;
                invalidate();
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                if (drawing) {
                    drawing = false;
                    if (listener != null) listener.onStrokeFinished();
                    invalidate();
                    return true;
                }
                break;
        }
        return false;
    }

    private void configurePaint(float pressure) {
        strokePaint.reset();
        strokePaint.setAntiAlias(true);
        strokePaint.setDither(true);
        strokePaint.setStyle(Paint.Style.STROKE);
        strokePaint.setStrokeJoin(Paint.Join.ROUND);
        strokePaint.setStrokeCap(Paint.Cap.ROUND);
        strokePaint.setColor(brush.color);
        float pressureFactor = pressure > 0.05f ? (0.45f + pressure * 0.75f) : 1f;
        float width = brush.size * pressureFactor;
        int alpha = Math.max(1, Math.min(255, Math.round(255 * brush.opacity * brush.flow)));
        strokePaint.setAlpha(alpha);
        strokePaint.setXfermode(null);
        strokePaint.setMaskFilter(null);

        switch (brush.type) {
            case PENCIL:
                strokePaint.setStrokeWidth(Math.max(1f, width * 0.58f));
                strokePaint.setAlpha(Math.max(20, Math.round(alpha * 0.72f)));
                strokePaint.setMaskFilter(new BlurMaskFilter(Math.max(0.3f, width * 0.035f), BlurMaskFilter.Blur.NORMAL));
                break;
            case MARKER:
                strokePaint.setStrokeWidth(width * 1.45f);
                strokePaint.setStrokeCap(Paint.Cap.SQUARE);
                strokePaint.setAlpha(Math.max(18, Math.round(alpha * 0.55f)));
                break;
            case AIRBRUSH:
                strokePaint.setStrokeWidth(width * 1.8f);
                strokePaint.setAlpha(Math.max(4, Math.round(alpha * 0.28f)));
                strokePaint.setMaskFilter(new BlurMaskFilter(Math.max(2f, width * (1.1f - brush.hardness)), BlurMaskFilter.Blur.NORMAL));
                break;
            case ERASER:
                strokePaint.setStrokeWidth(width);
                strokePaint.setAlpha(255);
                strokePaint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.CLEAR));
                break;
            case PEN:
            default:
                strokePaint.setStrokeWidth(width);
                float blur = width * (1f - brush.hardness) * 0.16f;
                if (blur > 0.4f) strokePaint.setMaskFilter(new BlurMaskFilter(blur, BlurMaskFilter.Blur.NORMAL));
                break;
        }
    }

    private void drawSegment(float x1, float y1, float x2, float y2) {
        Canvas target = new Canvas(current.drawing);
        target.drawLine(x1, y1, x2, y2, strokePaint);
    }
}
