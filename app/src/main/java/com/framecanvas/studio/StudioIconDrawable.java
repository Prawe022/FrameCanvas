package com.framecanvas.studio;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;

/** Compact, single-weight line icons used across the studio workspace. */
public final class StudioIconDrawable extends Drawable {
    public enum Icon { FILE,SAVE,COPY,LAST,RESET,PLAY,PAUSE,UNDO,REDO,HAND,ONION,DESIGN,BRUSH,ERASER,PICKER,FILL,SHAPE,SELECT,TEXT,PEN,GRID,SMOOTH,IMAGE,PLUS,DELETE,DURATION,LEFT,RIGHT,UP,DOWN,LOOP_START,LOOP_END,LOOP_ALL,TRACK,IMPORT,TOOLS,LAYERS,EYE,EYE_OFF,LOCK,UNLOCK,CHEVRON }
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path=new Path();
    private final Icon icon;
    private final int size;
    private ColorStateList colors;
    private int alpha=255;
    private int resolvedColor;

    public StudioIconDrawable(Context context,Icon icon,ColorStateList colors,int sizeDp){this.icon=icon;this.colors=colors==null?ColorStateList.valueOf(StudioDesign.TEXT_SECONDARY):colors;this.size=StudioDesign.dp(context,sizeDp);paint.setStyle(Paint.Style.STROKE);paint.setStrokeCap(Paint.Cap.ROUND);paint.setStrokeJoin(Paint.Join.ROUND);onStateChange(getState());}
    public void setColors(ColorStateList colors){this.colors=colors==null?ColorStateList.valueOf(StudioDesign.TEXT_SECONDARY):colors;onStateChange(getState());invalidateSelf();}
    @Override public int getIntrinsicWidth(){return size;}
    @Override public int getIntrinsicHeight(){return size;}
    @Override public boolean isStateful(){return colors.isStateful();}
    @Override protected boolean onStateChange(int[] state){int color=colors.getColorForState(state,colors.getDefaultColor());if(color==resolvedColor)return false;resolvedColor=color;invalidateSelf();return true;}
    @Override public void draw(Canvas canvas){
        Rect b=getBounds();if(b.isEmpty())return;float scale=Math.min(b.width(),b.height())/24f;canvas.save();canvas.translate(b.centerX()-12f*scale,b.centerY()-12f*scale);canvas.scale(scale,scale);
        paint.setColor(resolvedColor);paint.setAlpha(Math.round(colorAlpha(resolvedColor)*alpha/255f));paint.setStrokeWidth(1.8f);paint.setStyle(Paint.Style.STROKE);paint.setPathEffect(null);path.reset();
        switch(icon){
            case FILE: box(canvas,5,3,14,18,2);canvas.drawLine(14,3,19,8,paint);canvas.drawLine(14,3,14,8,paint);canvas.drawLine(14,8,19,8,paint);break;
            case SAVE: box(canvas,4,4,16,16,2);canvas.drawRect(8,4,15,9,paint);canvas.drawRect(7,14,17,20,paint);break;
            case COPY: box(canvas,7,7,12,13,2);box(canvas,4,4,12,13,2);break;
            case LAST: canvas.drawLine(18,5,18,19,paint);canvas.drawLine(5,12,15,12,paint);canvas.drawLine(11,8,15,12,paint);canvas.drawLine(11,16,15,12,paint);break;
            case RESET: arc(canvas,4,4,16,16,-40,285);canvas.drawLine(4,7,4,3,paint);canvas.drawLine(4,7,8,7,paint);break;
            case PLAY: path.moveTo(8,5);path.lineTo(19,12);path.lineTo(8,19);path.close();canvas.drawPath(path,paint);break;
            case PAUSE: canvas.drawLine(9,6,9,18,paint);canvas.drawLine(15,6,15,18,paint);break;
            case UNDO: curvedArrow(canvas,true);break;
            case REDO: curvedArrow(canvas,false);break;
            case HAND: path.moveTo(7,12);path.lineTo(7,8);path.quadTo(8,6,9,8);path.lineTo(9,5);path.quadTo(10,3,11,5);path.lineTo(11,4);path.quadTo(12,2,13,4);path.lineTo(13,5);path.quadTo(15,3,16,5);path.lineTo(16,12);path.lineTo(19,10);path.quadTo(21,10,20,13);path.lineTo(16,19);path.lineTo(10,19);path.close();canvas.drawPath(path,paint);break;
            case ONION: canvas.drawCircle(9,12,6,paint);canvas.drawCircle(15,12,6,paint);break;
            case DESIGN: brush(canvas);canvas.drawLine(17,4,17,10,paint);canvas.drawLine(14,7,20,7,paint);break;
            case BRUSH: brush(canvas);break;
            case ERASER: path.moveTo(5,15);path.lineTo(13,5);path.lineTo(20,12);path.lineTo(12,20);path.close();canvas.drawPath(path,paint);canvas.drawLine(9,11,16,18,paint);break;
            case PICKER: canvas.drawLine(6,18,17,7,paint);canvas.drawCircle(18,6,2.5f,paint);canvas.drawLine(5,19,9,19,paint);break;
            case FILL: path.moveTo(6,10);path.lineTo(12,4);path.lineTo(19,11);path.lineTo(12,18);path.close();canvas.drawPath(path,paint);canvas.drawLine(5,19,19,19,paint);break;
            case SHAPE: canvas.drawRect(4,5,12,13,paint);canvas.drawCircle(16,16,4,paint);break;
            case SELECT: paint.setPathEffect(new DashPathEffect(new float[]{2.5f,2f},0));canvas.drawRect(4,4,20,20,paint);paint.setPathEffect(null);break;
            case TEXT: canvas.drawLine(5,5,19,5,paint);canvas.drawLine(12,5,12,19,paint);canvas.drawLine(8,19,16,19,paint);break;
            case PEN: path.moveTo(12,3);path.lineTo(20,11);path.lineTo(15,20);path.lineTo(9,20);path.lineTo(4,11);path.close();canvas.drawPath(path,paint);canvas.drawLine(12,3,12,14,paint);canvas.drawCircle(12,15.5f,1.5f,paint);break;
            case GRID: box(canvas,4,4,16,16,1);for(int i=1;i<3;i++){canvas.drawLine(4+i*16/3f,4,4+i*16/3f,20,paint);canvas.drawLine(4,4+i*16/3f,20,4+i*16/3f,paint);}break;
            case SMOOTH: path.moveTo(3,16);path.cubicTo(7,5,11,19,15,9);path.cubicTo(17,5,19,6,21,7);canvas.drawPath(path,paint);break;
            case IMAGE: box(canvas,4,5,16,14,2);path.moveTo(5,17);path.lineTo(10,12);path.lineTo(13,15);path.lineTo(16,11);path.lineTo(20,16);canvas.drawPath(path,paint);canvas.drawCircle(16.5f,9,1.5f,paint);break;
            case PLUS: canvas.drawLine(12,5,12,19,paint);canvas.drawLine(5,12,19,12,paint);break;
            case DELETE: canvas.drawLine(7,7,8,20,paint);canvas.drawLine(17,7,16,20,paint);canvas.drawLine(6,7,18,7,paint);canvas.drawLine(9,4,15,4,paint);break;
            case DURATION: canvas.drawCircle(12,12,8,paint);canvas.drawLine(12,12,12,7,paint);canvas.drawLine(12,12,16,14,paint);break;
            case LEFT: arrow(canvas,false);break;
            case RIGHT: arrow(canvas,true);break;
            case UP: verticalArrow(canvas,false);break;
            case DOWN: verticalArrow(canvas,true);break;
            case LOOP_START: canvas.drawLine(6,5,6,19,paint);arrow(canvas,false);break;
            case LOOP_END: canvas.drawLine(18,5,18,19,paint);arrow(canvas,true);break;
            case LOOP_ALL: arc(canvas,4,6,16,12,-20,225);canvas.drawLine(18,5,20,9,paint);canvas.drawLine(18,9,20,9,paint);break;
            case TRACK: canvas.drawRect(4,5,20,9,paint);canvas.drawRect(4,15,20,19,paint);break;
            case IMPORT: canvas.drawLine(12,4,12,15,paint);canvas.drawLine(8,11,12,15,paint);canvas.drawLine(16,11,12,15,paint);canvas.drawLine(5,19,19,19,paint);break;
            case TOOLS: for(int y:new int[]{6,12,18}){canvas.drawLine(4,y,20,y,paint);}canvas.drawCircle(9,6,2,paint);canvas.drawCircle(15,12,2,paint);canvas.drawCircle(8,18,2,paint);break;
            case LAYERS: path.moveTo(4,8);path.lineTo(12,4);path.lineTo(20,8);path.lineTo(12,12);path.close();canvas.drawPath(path,paint);path.reset();path.moveTo(4,12);path.lineTo(12,16);path.lineTo(20,12);canvas.drawPath(path,paint);path.reset();path.moveTo(4,16);path.lineTo(12,20);path.lineTo(20,16);canvas.drawPath(path,paint);break;
            case EYE: eye(canvas,false);break;
            case EYE_OFF: eye(canvas,true);break;
            case LOCK: lock(canvas,false);break;
            case UNLOCK: lock(canvas,true);break;
            case CHEVRON: canvas.drawLine(9,6,15,12,paint);canvas.drawLine(15,12,9,18,paint);break;
        }
        canvas.restore();
    }
    private void box(Canvas c,float x,float y,float w,float h,float r){c.drawRoundRect(new RectF(x,y,x+w,y+h),r,r,paint);}
    private void arc(Canvas c,float x,float y,float w,float h,float start,float sweep){c.drawArc(new RectF(x,y,x+w,y+h),start,sweep,false,paint);}
    private void brush(Canvas c){c.drawLine(7,18,17,8,paint);path.moveTo(5,20);path.quadTo(9,20,10,16);path.lineTo(8,14);path.quadTo(4,15,5,20);c.drawPath(path,paint);c.drawLine(15.5f,6.5f,18.5f,9.5f,paint);}
    private void curvedArrow(Canvas c,boolean left){arc(c,5,6,14,12,left?145:-325,left?215:215);float x=left?5:19;c.drawLine(x,8,left?5:19,4,paint);c.drawLine(x,8,left?9:15,8,paint);}
    private void arrow(Canvas c,boolean right){float a=right?18:6,b=right?6:18;c.drawLine(b,12,a,12,paint);c.drawLine(right?14:10,8,a,12,paint);c.drawLine(right?14:10,16,a,12,paint);}
    private void verticalArrow(Canvas c,boolean down){float a=down?18:6,b=down?6:18;c.drawLine(12,b,12,a,paint);c.drawLine(8,down?14:10,12,a,paint);c.drawLine(16,down?14:10,12,a,paint);}
    private void eye(Canvas c,boolean crossed){path.moveTo(3,12);path.cubicTo(7,5,17,5,21,12);path.cubicTo(17,19,7,19,3,12);path.close();c.drawPath(path,paint);c.drawCircle(12,12,3,paint);if(crossed){c.drawLine(4,4,20,20,paint);}}
    private void lock(Canvas c,boolean open){c.drawRoundRect(new RectF(6,10,18,20),2,2,paint);if(open){path.moveTo(9,10);path.lineTo(9,8);path.cubicTo(9,3,16,3,16,7);path.lineTo(16,8);c.drawPath(path,paint);}else arc(c,8,3,8,12,180,180);c.drawCircle(12,15,1.2f,paint);c.drawLine(12,16,12,18,paint);}
    private static int colorAlpha(int color){return android.graphics.Color.alpha(color);}
    @Override public void setAlpha(int alpha){this.alpha=Math.max(0,Math.min(255,alpha));invalidateSelf();}
    @Override public int getAlpha(){return alpha;}
    @Override public void setColorFilter(ColorFilter colorFilter){paint.setColorFilter(colorFilter);invalidateSelf();}
    @Override public int getOpacity(){return PixelFormat.TRANSLUCENT;}
}
