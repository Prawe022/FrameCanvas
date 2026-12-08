package com.framecanvas.studio;

/** One Euro 实时滤波：低速抑制抖动，高速降低延迟；压力不由速度伪造。 */
public final class OneEuroStrokeFilter {
    private final Axis x=new Axis(),y=new Axis(),pressure=new Axis(),tilt=new Axis(),orientation=new Axis();
    private long lastTime;
    private float lastOrientation;
    public void reset(){x.reset();y.reset();pressure.reset();tilt.reset();orientation.reset();lastTime=0;lastOrientation=0f;}
    public StrokePoint filter(StrokePoint input,float stability,StrokePoint output){float s=Math.max(0f,Math.min(1f,stability));float dt=lastTime==0?1f/120f:Math.max(1f/1000f,Math.min(.05f,(input.timestamp-lastTime)/1000f));lastTime=input.timestamp;float minCutoff=18f*(1f-s)+.75f*s,beta=.9f*(1f-s)+.04f*s;float angle=unwrap(lastOrientation,input.orientation);lastOrientation=angle;output.set(x.apply(input.x,dt,minCutoff,beta),y.apply(input.y,dt,minCutoff,beta),clamp(pressure.apply(normalizePressure(input.pressure),dt,2.4f,.08f),.03f,1f),clamp(tilt.apply(input.tilt,dt,3f,.08f),0f,1.57f),orientation.apply(angle,dt,3f,.08f),input.timestamp);return output;}
    private static float normalizePressure(float p){return p>.001f?clamp(p,.03f,1f):.5f;}
    private static float unwrap(float previous,float current){float delta=current-previous;while(delta>(float)Math.PI)delta-=2f*(float)Math.PI;while(delta<-(float)Math.PI)delta+=2f*(float)Math.PI;return previous+delta;}
    private static float clamp(float v,float lo,float hi){return Math.max(lo,Math.min(hi,v));}
    private static final class Axis{boolean ready;float value,derivative;void reset(){ready=false;}float apply(float raw,float dt,float minCutoff,float beta){if(!ready){ready=true;value=raw;derivative=0f;return raw;}float dAlpha=alpha(1f,dt);float rawD=(raw-value)/dt;derivative+=dAlpha*(rawD-derivative);float cutoff=minCutoff+beta*Math.abs(derivative);float a=alpha(cutoff,dt);value+=a*(raw-value);return value;}private static float alpha(float cutoff,float dt){float tau=1f/(2f*(float)Math.PI*Math.max(.001f,cutoff));return 1f/(1f+tau/dt);}}
}
