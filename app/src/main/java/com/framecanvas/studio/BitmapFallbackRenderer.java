package com.framecanvas.studio;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.RectF;

/**
 * 解析式圆头的兼容后端。规则勾线笔不再采样 512px PNG，而由 Canvas 的
 * coverage 抗锯齿直接绘制连续圆头线段；它也是没有可用 GL 上下文时的可靠路径。
 */
public final class BitmapFallbackRenderer implements BrushRenderer {
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.DITHER_FLAG|Paint.FILTER_BITMAP_FLAG);
    private final OneEuroStrokeFilter filter=new OneEuroStrokeFilter();
    private final FixedDistanceSampler sampler=new FixedDistanceSampler();
    private final StrokePoint filtered=new StrokePoint();
    private final StrokePoint lastDrawn=new StrokePoint();
    private final RectF dirty=new RectF();
    private final FixedDistanceSampler.Sink sink=this::drawSample;
    private Bitmap target;private Canvas canvas;private BrushPreset preset=new BrushPreset();private boolean drawing,hasDrawn;private int width,height;

    @Override public void initialize(){paint.setStyle(Paint.Style.STROKE);paint.setStrokeCap(Paint.Cap.ROUND);paint.setStrokeJoin(Paint.Join.ROUND);}
    @Override public void resizeCanvas(int width,int height){this.width=width;this.height=height;}
    @Override public void setTarget(Bitmap target){if(target==null||target.isRecycled())throw new IllegalArgumentException("绘制图层不可用");this.target=target;canvas=new Canvas(target);resizeCanvas(target.getWidth(),target.getHeight());}
    @Override public void importBrush(BrushPreset preset){if(preset==null)throw new IllegalArgumentException("画笔参数不能为空");this.preset=preset;configurePaint();}
    @Override public void beginStroke(StrokePoint point){ensureReady();filter.reset();sampler.reset();dirty.setEmpty();hasDrawn=false;drawing=true;filter.filter(point,preset.stabilization,filtered);sampler.begin(filtered,sink);}
    @Override public void addPoint(StrokePoint point){if(!drawing)return;filter.filter(point,preset.stabilization,filtered);sampler.add(filtered,currentSize(filtered.pressure),preset.spacing,sink);}
    @Override public void endStroke(StrokePoint point){if(!drawing)return;addPoint(point);drawing=false;}
    @Override public void cancelStroke(){drawing=false;sampler.reset();}
    @Override public void render(){ }
    @Override public void clear(){if(target!=null&&!target.isRecycled())target.eraseColor(Color.TRANSPARENT);dirty.set(0,0,width,height);}
    @Override public boolean undo(){return false;}
    @Override public boolean redo(){return false;}
    @Override public RectF dirtyBounds(){return new RectF(dirty);}
    @Override public void release(){drawing=false;canvas=null;target=null;paint.setXfermode(null);}

    private void drawSample(StrokePoint point){float size=currentSize(point.pressure);int alpha=Math.max(1,Math.min(255,Math.round(255f*preset.opacity*preset.flow*preset.opacityPressureCurve.map(point.pressure))));paint.setStrokeWidth(size);paint.setAlpha(preset.erase?255:alpha);if(!hasDrawn){paint.setStyle(Paint.Style.FILL);canvas.drawCircle(point.x,point.y,size*.5f,paint);paint.setStyle(Paint.Style.STROKE);hasDrawn=true;}else{float previousSize=currentSize(lastDrawn.pressure);paint.setStrokeWidth((previousSize+size)*.5f);canvas.drawLine(lastDrawn.x,lastDrawn.y,point.x,point.y,paint);if(Math.abs(previousSize-size)>1f){paint.setStyle(Paint.Style.FILL);canvas.drawCircle(point.x,point.y,size*.5f,paint);paint.setStyle(Paint.Style.STROKE);}}lastDrawn.copyFrom(point);expandDirty(point.x,point.y,size*.55f+2f);}
    private float currentSize(float pressure){return Math.max(.35f,preset.baseSize*preset.sizePressureCurve.map(pressure));}
    private void configurePaint(){paint.reset();paint.setAntiAlias(true);paint.setDither(true);paint.setFilterBitmap(true);paint.setStyle(Paint.Style.STROKE);paint.setStrokeCap(Paint.Cap.ROUND);paint.setStrokeJoin(Paint.Join.ROUND);paint.setColor(preset.color);paint.setXfermode(preset.erase?new PorterDuffXfermode(PorterDuff.Mode.DST_OUT):null);}
    private void expandDirty(float x,float y,float radius){if(dirty.isEmpty())dirty.set(x-radius,y-radius,x+radius,y+radius);else dirty.union(x-radius,y-radius,x+radius,y+radius);}
    private void ensureReady(){if(canvas==null||target==null||target.isRecycled())throw new IllegalStateException("尚未设置绘制图层");configurePaint();}
}
