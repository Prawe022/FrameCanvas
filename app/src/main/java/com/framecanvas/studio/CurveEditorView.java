package com.framecanvas.studio;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PointF;
import android.view.MotionEvent;
import android.view.View;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Lightroom-style point curves: tap to add an anchor, then drag it to shape the curve. */
final class CurveEditorView extends View {
 interface Listener { void onCurveChanged(int[][] curves); }
 private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
 @SuppressWarnings("unchecked") private final List<PointF>[] anchors=new List[]{new ArrayList<>(),new ArrayList<>(),new ArrayList<>(),new ArrayList<>()};
 private final int[][] curves=new int[4][256];
 private int channel,selected=-1;private float dragTouchY,dragPointY;
 private Listener listener;private Runnable interactionEndListener;
 CurveEditorView(Context context){super(context);setBackgroundColor(StudioDesign.SURFACE_2);resetAll();}
 void setListener(Listener value){listener=value;}
 void setInteractionEndListener(Runnable value){interactionEndListener=value;}
 void setChannel(int value){channel=Math.max(0,Math.min(3,value));selected=-1;invalidate();}
 int channel(){return channel;}
 int[][] snapshot(){int[][] out=new int[4][256];for(int i=0;i<4;i++)System.arraycopy(curves[i],0,out[i],0,256);return out;}
 void resetCurrent(){reset(channel);changed(true);}
 void resetAll(){for(int c=0;c<4;c++)reset(c);changed(true);}
 boolean deleteSelected(){List<PointF> points=anchors[channel];if(selected<=0||selected>=points.size()-1)return false;points.remove(selected);selected=-1;rebuild(channel);changed(true);return true;}
 private void reset(int at){List<PointF> points=anchors[at];points.clear();points.add(new PointF(0,0));points.add(new PointF(255,255));rebuild(at);if(at==channel)selected=-1;}
 private void changed(boolean notify){invalidate();if(notify&&listener!=null)listener.onCurveChanged(snapshot());}
 private int curveColor(){return channel==1?Color.rgb(245,82,90):channel==2?Color.rgb(71,205,126):channel==3?Color.rgb(74,145,255):StudioDesign.TEXT_PRIMARY;}

 @Override protected void onDraw(Canvas canvas){super.onDraw(canvas);float w=getWidth(),h=getHeight();paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(1);paint.setColor(Color.rgb(60,64,76));for(int i=1;i<4;i++){canvas.drawLine(w*i/4f,0,w*i/4f,h,paint);canvas.drawLine(0,h*i/4f,w,h*i/4f,paint);}paint.setColor(Color.rgb(82,87,102));canvas.drawLine(0,h,w,0,paint);Path path=new Path();float lastX=0,lastY=h-curves[channel][0]*h/255f;path.moveTo(lastX,lastY);for(int x=2;x<256;x+=2){float px=x*w/255f,py=h-curves[channel][x]*h/255f;float midX=(lastX+px)*.5f,midY=(lastY+py)*.5f;path.quadTo(lastX,lastY,midX,midY);lastX=px;lastY=py;}path.quadTo(lastX,lastY,w,h-curves[channel][255]*h/255f);paint.setStrokeWidth(3);paint.setStrokeCap(Paint.Cap.ROUND);paint.setStrokeJoin(Paint.Join.ROUND);paint.setColor(curveColor());canvas.drawPath(path,paint);List<PointF> points=anchors[channel];for(int i=0;i<points.size();i++){PointF p=points.get(i);float x=p.x*w/255f,y=h-p.y*h/255f;paint.setStyle(Paint.Style.FILL);paint.setColor(i==selected?curveColor():StudioDesign.SURFACE_1);canvas.drawCircle(x,y,i==selected?10:8,paint);paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(2);paint.setColor(curveColor());canvas.drawCircle(x,y,i==selected?10:8,paint);}}

 @Override public boolean onTouchEvent(MotionEvent event){int action=event.getActionMasked();float x=Math.max(0,Math.min(255,event.getX()*255f/Math.max(1,getWidth()))),y=Math.max(0,Math.min(255,(getHeight()-event.getY())*255f/Math.max(1,getHeight())));List<PointF> points=anchors[channel];if(action==MotionEvent.ACTION_DOWN){selected=findAnchor(points,x,y);if(selected<0){float onCurve=curves[channel][Math.max(0,Math.min(255,Math.round(x)))];points.add(new PointF(x,onCurve));points.sort(Comparator.comparingDouble(p->p.x));selected=findAnchor(points,x,onCurve);rebuild(channel);changed(true);}dragTouchY=y;dragPointY=points.get(selected).y;getParent().requestDisallowInterceptTouchEvent(true);return true;}if(action==MotionEvent.ACTION_MOVE&&selected>=0){PointF point=points.get(selected);point.y=Math.max(0,Math.min(255,dragPointY+(y-dragTouchY)*.40f));if(selected==0)point.x=0;else if(selected==points.size()-1)point.x=255;else point.x=Math.max(points.get(selected-1).x+3,Math.min(points.get(selected+1).x-3,x));rebuild(channel);changed(true);return true;}if(action==MotionEvent.ACTION_UP||action==MotionEvent.ACTION_CANCEL){getParent().requestDisallowInterceptTouchEvent(false);if(interactionEndListener!=null)interactionEndListener.run();performClick();return true;}return true;}
 private int findAnchor(List<PointF> points,float x,float y){float radius=22f*255f/Math.max(180,Math.min(Math.max(1,getWidth()),Math.max(1,getHeight()))),best=radius*radius;int found=-1;for(int i=0;i<points.size();i++){PointF p=points.get(i);float dx=p.x-x,dy=p.y-y,d=dx*dx+dy*dy;if(d<=best){best=d;found=i;}}return found;}
 @Override public boolean performClick(){super.performClick();return true;}

 /** Shape-preserving cubic Hermite interpolation; smooth but avoids ringing around anchors. */
 private void rebuild(int at){List<PointF> p=anchors[at];int n=p.size();float[] delta=new float[n-1],slope=new float[n];for(int i=0;i<n-1;i++)delta[i]=(p.get(i+1).y-p.get(i).y)/Math.max(1f,p.get(i+1).x-p.get(i).x);slope[0]=delta[0];slope[n-1]=delta[n-2];for(int i=1;i<n-1;i++)slope[i]=delta[i-1]*delta[i]<=0?0:2f*delta[i-1]*delta[i]/(delta[i-1]+delta[i]);int segment=0;for(int x=0;x<256;x++){while(segment<n-2&&x>p.get(segment+1).x)segment++;PointF a=p.get(segment),b=p.get(segment+1);float width=Math.max(1f,b.x-a.x),t=Math.max(0,Math.min(1,(x-a.x)/width)),t2=t*t,t3=t2*t;float value=(2*t3-3*t2+1)*a.y+(t3-2*t2+t)*width*slope[segment]+(-2*t3+3*t2)*b.y+(t3-t2)*width*slope[segment+1];curves[at][x]=Math.max(0,Math.min(255,Math.round(value)));}}
}
