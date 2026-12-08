package com.framecanvas.studio;

/** 按路径长度重新采样；采样密度不依赖 MotionEvent 数量。 */
public final class FixedDistanceSampler {
    public interface Sink { void accept(StrokePoint point); }
    private final StrokePoint previous=new StrokePoint(),sample=new StrokePoint();
    private boolean ready;private float remaining;
    public void reset(){ready=false;remaining=0f;}
    public void begin(StrokePoint point,Sink sink){previous.copyFrom(point);ready=true;remaining=0f;sink.accept(previous);}
    public void add(StrokePoint point,float brushSize,float spacing,Sink sink){if(!ready){begin(point,sink);return;}float dx=point.x-previous.x,dy=point.y-previous.y,distance=(float)Math.hypot(dx,dy);if(distance<.001f){previous.copyFrom(point);return;}float step=Math.max(.55f,brushSize*Math.max(.015f,Math.min(.5f,spacing)));float cursor=remaining<=0f?step:remaining;while(cursor<=distance){float t=cursor/distance;sample.set(previous.x+dx*t,previous.y+dy*t,lerp(previous.pressure,point.pressure,t),lerp(previous.tilt,point.tilt,t),angleLerp(previous.orientation,point.orientation,t),previous.timestamp+(long)((point.timestamp-previous.timestamp)*t));sink.accept(sample);cursor+=step;}remaining=cursor-distance;previous.copyFrom(point);}
    private static float lerp(float a,float b,float t){return a+(b-a)*t;}
    private static float angleLerp(float a,float b,float t){float d=b-a;while(d>(float)Math.PI)d-=2f*(float)Math.PI;while(d<-(float)Math.PI)d+=2f*(float)Math.PI;return a+d*t;}
}
