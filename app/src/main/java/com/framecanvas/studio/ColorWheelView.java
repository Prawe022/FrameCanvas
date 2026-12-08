package com.framecanvas.studio;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ComposeShader;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.SweepGradient;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;

public final class ColorWheelView extends View {
    public interface Listener { void onColorChanged(int color, boolean finished); }

    private final Paint ringPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint squarePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint selectorPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF square = new RectF();
    private final float[] hsv = {250f, 0.72f, 0.88f};
    private float centerX;
    private float centerY;
    private float outerRadius;
    private float innerRadius;
    private int activeRegion;
    private Listener listener;

    public ColorWheelView(Context context) { super(context); init(); }
    public ColorWheelView(Context context, AttributeSet attrs) { super(context, attrs); init(); }

    private void init() {
        setLayerType(View.LAYER_TYPE_SOFTWARE, null);
        selectorPaint.setStyle(Paint.Style.STROKE);
        selectorPaint.setStrokeWidth(dp(3));
    }

    public void setListener(Listener listener) { this.listener = listener; }
    public int getColor() { return Color.HSVToColor(hsv); }
    public void setColor(int color) { Color.colorToHSV(color, hsv);if(square.width()>0)updateSquareShader();invalidate(); }

    @Override protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int requested = Math.min(MeasureSpec.getSize(widthMeasureSpec), MeasureSpec.getSize(heightMeasureSpec));
        if (requested <= 0) requested = Math.round(dp(240));
        setMeasuredDimension(requested, requested);
    }

    @Override protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        centerX = w / 2f;
        centerY = h / 2f;
        outerRadius = Math.min(w, h) * 0.48f;
        float ringWidth = Math.max(dp(22), outerRadius * 0.18f);
        innerRadius = outerRadius - ringWidth;
        ringPaint.setStyle(Paint.Style.STROKE);
        ringPaint.setStrokeWidth(ringWidth);
        int[] colors = {Color.RED, Color.YELLOW, Color.GREEN, Color.CYAN, Color.BLUE, Color.MAGENTA, Color.RED};
        ringPaint.setShader(new SweepGradient(centerX, centerY, colors, null));
        float half = innerRadius * 0.70f;
        square.set(centerX - half, centerY - half, centerX + half, centerY + half);
        updateSquareShader();
    }

    private void updateSquareShader() {
        int hueColor = Color.HSVToColor(new float[]{hsv[0], 1f, 1f});
        Shader saturation = new LinearGradient(square.left, square.top, square.right, square.top,
                Color.WHITE, hueColor, Shader.TileMode.CLAMP);
        Shader value = new LinearGradient(square.left, square.top, square.left, square.bottom,
                Color.WHITE, Color.BLACK, Shader.TileMode.CLAMP);
        squarePaint.setShader(new ComposeShader(saturation, value, android.graphics.PorterDuff.Mode.MULTIPLY));
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        canvas.drawCircle(centerX, centerY, (outerRadius + innerRadius) / 2f, ringPaint);
        canvas.drawRoundRect(square, dp(8), dp(8), squarePaint);

        double angle = Math.toRadians(hsv[0]);
        float ringX = centerX + (float) Math.cos(angle) * (outerRadius + innerRadius) / 2f;
        float ringY = centerY + (float) Math.sin(angle) * (outerRadius + innerRadius) / 2f;
        drawSelector(canvas, ringX, ringY, Color.HSVToColor(new float[]{hsv[0], 1f, 1f}));
        float svX = square.left + hsv[1] * square.width();
        float svY = square.top + (1f - hsv[2]) * square.height();
        drawSelector(canvas, svX, svY, getColor());
    }

    private void drawSelector(Canvas canvas, float x, float y, int fill) {
        selectorPaint.setStyle(Paint.Style.FILL);
        selectorPaint.setColor(fill);
        canvas.drawCircle(x, y, dp(8), selectorPaint);
        selectorPaint.setStyle(Paint.Style.STROKE);
        selectorPaint.setStrokeWidth(dp(2));
        selectorPaint.setColor(Color.WHITE);
        canvas.drawCircle(x, y, dp(9), selectorPaint);
        selectorPaint.setColor(Color.argb(180, 0, 0, 0));
        canvas.drawCircle(x, y, dp(10), selectorPaint);
    }

    @Override public boolean onTouchEvent(MotionEvent event) {
        float x = event.getX();
        float y = event.getY();
        if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
            float distance = (float) Math.hypot(x - centerX, y - centerY);
            if (distance >= innerRadius - dp(8) && distance <= outerRadius + dp(8)) activeRegion = 1;
            else if (square.contains(x, y)) activeRegion = 2;
            else { activeRegion = 0; getParent().requestDisallowInterceptTouchEvent(false); return false; }
            getParent().requestDisallowInterceptTouchEvent(true);
        }
        if (event.getActionMasked() == MotionEvent.ACTION_MOVE || event.getActionMasked() == MotionEvent.ACTION_DOWN) {
            updateFromTouch(x, y, false);
            return true;
        }
        if (event.getActionMasked() == MotionEvent.ACTION_UP || event.getActionMasked() == MotionEvent.ACTION_CANCEL) {
            updateFromTouch(x, y, true);
            activeRegion = 0;
            getParent().requestDisallowInterceptTouchEvent(false);
            return true;
        }
        return true;
    }

    private void updateFromTouch(float x, float y, boolean finished) {
        if (activeRegion == 1) {
            float angle = (float) Math.toDegrees(Math.atan2(y - centerY, x - centerX));
            hsv[0] = angle < 0 ? angle + 360f : angle;
            updateSquareShader();
        } else if (activeRegion == 2) {
            hsv[1] = clamp((x - square.left) / square.width());
            hsv[2] = 1f - clamp((y - square.top) / square.height());
        }
        invalidate();
        if (listener != null) listener.onColorChanged(getColor(), finished);
    }

    private float clamp(float value) { return Math.max(0f, Math.min(1f, value)); }
    private float dp(int value) { return value * getResources().getDisplayMetrics().density; }
}
