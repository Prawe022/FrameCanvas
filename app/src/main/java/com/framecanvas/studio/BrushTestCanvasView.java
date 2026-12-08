package com.framecanvas.studio;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.view.MotionEvent;
import android.view.View;
import java.util.ArrayDeque;

/** Interactive continuous-stamp test canvas used by the full-screen designer. */
public final class BrushTestCanvasView extends View {
    private BrushSettings brush;private final StampBrushEngine engine=new StampBrushEngine();private Bitmap bitmap;private Canvas target;private boolean drawing;private float lastX,lastY,lastP=.68f;private final ArrayDeque<Bitmap> undo=new ArrayDeque<>();private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    public BrushTestCanvasView(Context c,BrushSettings b){super(c);brush=b;setBackgroundColor(Color.rgb(246,246,249));}
    public void setBrush(BrushSettings b){brush=b;engine.prepare(b);invalidate();}
    @Override protected void onSizeChanged(int w,int h,int ow,int oh){if(w<2||h<2)return;Bitmap n=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);if(bitmap!=null&&!bitmap.isRecycled()){new Canvas(n).drawBitmap(bitmap,0,0,null);bitmap.recycle();}bitmap=n;target=new Canvas(bitmap);}
    private void checkpoint(){if(bitmap==null)return;undo.push(bitmap.copy(Bitmap.Config.ARGB_8888,true));while(undo.size()>20){Bitmap b=undo.removeLast();b.recycle();}}
    public void undo(){if(undo.isEmpty()||target==null)return;Bitmap b=undo.pop();target.drawColor(Color.TRANSPARENT,android.graphics.PorterDuff.Mode.CLEAR);target.drawBitmap(b,0,0,null);b.recycle();invalidate();}
    public void clearCanvas(){checkpoint();if(target!=null)target.drawColor(Color.TRANSPARENT,android.graphics.PorterDuff.Mode.CLEAR);invalidate();}
    @Override public boolean onTouchEvent(MotionEvent e){if(target==null)return true;float x=e.getX(),y=e.getY(),p=e.getPressure()>.01f?e.getPressure():.68f;switch(e.getActionMasked()){case MotionEvent.ACTION_DOWN:checkpoint();drawing=true;lastX=x;lastY=y;lastP=p;engine.begin(target,brush,x,y,p);invalidate();return true;case MotionEvent.ACTION_MOVE:if(!drawing)return true;int h=e.getHistorySize(),stride=Math.max(1,(h+3)/4);for(int i=stride-1;i<h;i+=stride)engine.move(e.getHistoricalX(i),e.getHistoricalY(i),e.getHistoricalPressure(i));engine.move(x,y,p);lastX=x;lastY=y;lastP=p;postInvalidateOnAnimation();return true;case MotionEvent.ACTION_UP:case MotionEvent.ACTION_CANCEL:if(drawing){engine.end(x,y,p);drawing=false;invalidate();}return true;}return true;}
    @Override protected void onDraw(Canvas c){super.onDraw(c);c.drawColor(Color.rgb(246,246,249));if(bitmap!=null)c.drawBitmap(bitmap,0,0,paint);}
}
