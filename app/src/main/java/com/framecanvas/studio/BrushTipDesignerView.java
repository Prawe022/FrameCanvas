package com.framecanvas.studio;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.view.MotionEvent;
import android.view.View;
import java.util.ArrayDeque;

/** 256px transparent stamp designer mirroring the reference Kivy workflow. */
public final class BrushTipDesignerView extends View {
    public enum Mode { DRAW, ERASER, CIRCLE, SQUARE, TRIANGLE, STAR, CURRENT_BRUSH }
    private static final int W=512,H=512;
    private final Bitmap image=Bitmap.createBitmap(W,H,Bitmap.Config.ARGB_8888);
    private final Canvas target=new Canvas(image);private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.DITHER_FLAG);
    private final StampBrushEngine existingEngine=new StampBrushEngine();private BrushSettings existingBrush;
    private final ArrayDeque<Bitmap> undo=new ArrayDeque<>();private Mode mode=Mode.DRAW;private float drawSize=16f,shapeSize=92f,lastX,lastY;private int color=Color.rgb(20,20,20),opacity=255;private boolean filled=true,drawing;
    public BrushTipDesignerView(Context c){super(c);setLayerType(View.LAYER_TYPE_SOFTWARE,null);}
    @Override protected void onMeasure(int widthSpec,int heightSpec){int side=Math.min(MeasureSpec.getSize(widthSpec),MeasureSpec.getSize(heightSpec));setMeasuredDimension(side,side);}
    public void setMode(Mode v){mode=v;}public void setDrawSize(float v){drawSize=v;}public void setShapeSize(float v){shapeSize=v;}public void setOpacity(float v){opacity=Math.max(1,Math.min(255,Math.round(v*255)));}public void setDesignColor(int v){color=v;}public boolean toggleFilled(){return filled=!filled;}
    public Bitmap tipBitmap(){return image.copy(Bitmap.Config.ARGB_8888,true);}
    public void setExistingBrush(BrushSettings brush){existingBrush=brush.copyValues();existingEngine.prepare(existingBrush);}
    private void checkpoint(){undo.push(image.copy(Bitmap.Config.ARGB_8888,true));while(undo.size()>25){Bitmap b=undo.removeLast();b.recycle();}}
    public void undo(){if(undo.isEmpty())return;Bitmap b=undo.pop();target.drawColor(Color.TRANSPARENT,PorterDuff.Mode.CLEAR);target.drawBitmap(b,0,0,null);b.recycle();invalidate();}
    public void clearTip(){checkpoint();target.drawColor(Color.TRANSPARENT,PorterDuff.Mode.CLEAR);invalidate();}
    public void removeWhite(){checkpoint();int[] p=new int[W*H];image.getPixels(p,0,W,0,0,W,H);for(int i=0;i<p.length;i++){int c=p[i],a=Color.alpha(c),bright=(Color.red(c)+Color.green(c)+Color.blue(c))/3;if(bright>=238)a=Math.round(a*(255-bright)/17f);p[i]=Color.argb(Math.max(0,Math.min(255,a)),Color.red(c),Color.green(c),Color.blue(c));}image.setPixels(p,0,W,0,0,W,H);invalidate();}
    private float px(float x){return Math.max(0,Math.min(W-1,x*W/Math.max(1,getWidth())));}private float py(float y){return Math.max(0,Math.min(H-1,y*H/Math.max(1,getHeight())));}
    @Override public boolean onTouchEvent(MotionEvent e){float x=px(e.getX()),y=py(e.getY());switch(e.getActionMasked()){case MotionEvent.ACTION_DOWN:checkpoint();lastX=x;lastY=y;if(mode==Mode.CURRENT_BRUSH&&existingBrush!=null){existingBrush.size=Math.max(1f,drawSize);existingBrush.opacity=opacity/255f;existingEngine.prepare(existingBrush);existingEngine.begin(target,existingBrush,x,y,Math.max(.1f,e.getPressure()));drawing=true;}else if(mode==Mode.DRAW||mode==Mode.ERASER){drawing=true;segment(x,y,x,y);}else shape(x,y);invalidate();return true;case MotionEvent.ACTION_MOVE:if(drawing){if(mode==Mode.CURRENT_BRUSH&&existingBrush!=null)existingEngine.move(x,y,Math.max(.1f,e.getPressure()));else segment(lastX,lastY,x,y);lastX=x;lastY=y;invalidate();}return true;case MotionEvent.ACTION_UP:case MotionEvent.ACTION_CANCEL:if(drawing&&mode==Mode.CURRENT_BRUSH&&existingBrush!=null)existingEngine.end(x,y,Math.max(.1f,e.getPressure()));drawing=false;invalidate();return true;}return true;}
    private void setup(boolean erase){paint.reset();paint.setAntiAlias(true);paint.setDither(true);paint.setStrokeCap(Paint.Cap.ROUND);paint.setStrokeJoin(Paint.Join.ROUND);paint.setStrokeWidth(drawSize);paint.setStyle(Paint.Style.STROKE);if(erase){paint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.CLEAR));paint.setColor(Color.TRANSPARENT);}else{paint.setColor(color);paint.setAlpha(opacity);}}
    private void segment(float x1,float y1,float x2,float y2){setup(mode==Mode.ERASER);if(Math.hypot(x2-x1,y2-y1)<.1)target.drawCircle(x1,y1,drawSize*.5f,paint);else target.drawLine(x1,y1,x2,y2,paint);paint.setXfermode(null);}
    private void shape(float cx,float cy){setup(false);paint.setStrokeWidth(Math.max(1f,drawSize*.45f));paint.setStyle(filled?Paint.Style.FILL:Paint.Style.STROKE);float h=shapeSize*.5f;if(mode==Mode.CIRCLE)target.drawCircle(cx,cy,h,paint);else if(mode==Mode.SQUARE)target.drawRect(cx-h,cy-h,cx+h,cy+h,paint);else{Path p=new Path();if(mode==Mode.TRIANGLE){p.moveTo(cx,cy-h);p.lineTo(cx+h*.9f,cy+h);p.lineTo(cx-h*.9f,cy+h);}else for(int i=0;i<10;i++){double a=-Math.PI*.5+i*Math.PI/5;float r=i%2==0?h:h*.42f,x=cx+(float)Math.cos(a)*r,y=cy+(float)Math.sin(a)*r;if(i==0)p.moveTo(x,y);else p.lineTo(x,y);}p.close();target.drawPath(p,paint);}invalidate();}
    @Override protected void onDraw(Canvas c){super.onDraw(c);int cell=Math.max(8,getWidth()/8);Paint q=new Paint();for(int y=0;y<getHeight();y+=cell)for(int x=0;x<getWidth();x+=cell){q.setColor((((x/cell)+(y/cell))&1)==0?Color.WHITE:Color.rgb(220,222,228));c.drawRect(x,y,x+cell,y+cell,q);}c.drawBitmap(image,null,new android.graphics.Rect(0,0,getWidth(),getHeight()),null);q.setStyle(Paint.Style.STROKE);q.setStrokeWidth(2);q.setColor(Color.rgb(55,58,68));c.drawRect(1,1,getWidth()-1,getHeight()-1,q);}
}
