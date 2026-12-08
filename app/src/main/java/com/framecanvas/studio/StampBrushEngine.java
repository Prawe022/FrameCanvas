package com.framecanvas.studio;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.PorterDuffXfermode;
import android.graphics.RectF;
import android.graphics.BitmapShader;
import android.graphics.Matrix;
import android.graphics.Path;
import android.graphics.Shader;

import java.util.Random;
import java.util.LinkedHashMap;
import java.util.Map;

/** Distance-resampled Shape + Grain stamp engine. All textures are prepared before a stroke. */
public final class StampBrushEngine {
    private static final int TIP_SIDE=256,VARIANTS=4,MAX_CACHED_TIP_SETS=5;
    private static final LinkedHashMap<Integer,Bitmap[]> TIP_CACHE=new LinkedHashMap<>(8,.75f,true);
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.DITHER_FLAG|Paint.FILTER_BITMAP_FLAG);
    private final RectF destination=new RectF();
    private final Random random=new Random();
    private Bitmap[] tips;
    private Canvas target;private BrushSettings settings;private int tipKey;
    private float downX,downY,inputX,inputY,curveX,curveY,lastPressure,stablePressure,lastTilt,lastOrientation;
    private float distanceToNext;private int stampIndex;private boolean moved,silky;
    private final Paint pencilOuter=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.DITHER_FLAG|Paint.FILTER_BITMAP_FLAG),pencilCore=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.DITHER_FLAG|Paint.FILTER_BITMAP_FLAG);
    private Bitmap pencilOuterTexture,pencilCoreTexture;private float pencilX,pencilY,pencilPressure,pencilTextureDistance;private int pencilOuterBaseAlpha;

    public void setSilky(boolean enabled){silky=enabled;}
    public void prepare(BrushSettings brush){settings=brush;ensureTips();}

    public void begin(Canvas canvas,BrushSettings brush,float x,float y,float pressure){begin(canvas,brush,x,y,pressure,0f,0f);}
    public void begin(Canvas canvas,BrushSettings brush,float x,float y,float pressure,float tilt,float orientation){target=canvas;settings=brush;random.setSeed(System.nanoTime());downX=inputX=curveX=x;downY=inputY=curveY=y;stablePressure=normalizePressure(pressure);lastPressure=stablePressure;lastTilt=tilt;lastOrientation=orientation;distanceToNext=0f;stampIndex=0;moved=false;if(brush.type==BrushSettings.Type.PENCIL){pencilX=x;pencilY=y;pencilPressure=stablePressure;pencilTextureDistance=0f;configurePencil();}else{ensureTips();configurePaint();}}

    public void move(float x,float y,float pressure){move(x,y,pressure,lastTilt,lastOrientation);}
    public void move(float rawX,float rawY,float pressure,float tilt,float orientation){
        if(target==null)return;if(settings.type==BrushSettings.Type.PENCIL){movePencil(rawX,rawY,pressure);return;}float p=filteredPressure(pressure),smoothing=Math.max(0f,Math.min(.95f,settings.smoothing));float follow=Math.max(.24f,1f-smoothing*(silky?.78f:.62f));float x=inputX+(rawX-inputX)*follow,y=inputY+(rawY-inputY)*follow;
        if(Math.hypot(x-inputX,y-inputY)<.015f)return;float midX=(inputX+x)*.5f,midY=(inputY+y)*.5f;stampQuadratic(curveX,curveY,inputX,inputY,midX,midY,lastPressure,p,lastTilt,tilt,lastOrientation,orientation);curveX=midX;curveY=midY;inputX=x;inputY=y;lastPressure=p;lastTilt=tilt;lastOrientation=orientation;moved=true;
    }

    public void end(float rawX,float rawY,float pressure){
        if(target==null)return;if(settings.type==BrushSettings.Type.PENCIL){movePencil(rawX,rawY,pressure);target=null;return;}float p=pressure>.01f?filteredPressure(pressure):lastPressure;
        if(!moved)drawDab(rawX,rawY,p,lastTilt,lastOrientation,0f);else{float endX=(inputX+rawX)*.5f,endY=(inputY+rawY)*.5f;stampQuadratic(curveX,curveY,inputX,inputY,endX,endY,lastPressure,p,lastTilt,lastTilt,lastOrientation,lastOrientation);stampSegment(endX,endY,rawX,rawY,p,p,lastTilt,lastTilt,lastOrientation,lastOrientation);}
        target=null;
    }
    public void cancel(){target=null;}

    private void movePencil(float rawX,float rawY,float pressure){float p=filteredPressure(pressure),follow=Math.max(.22f,1f-settings.smoothing*.74f),x=inputX+(rawX-inputX)*follow,y=inputY+(rawY-inputY)*follow,dx=x-pencilX,dy=y-pencilY,dist=(float)Math.hypot(dx,dy);inputX=x;inputY=y;if(dist<.01f)return;float step=Math.max(1.25f,Math.min(4f,settings.size*Math.max(.08f,settings.spacing)));int count=Math.max(1,Math.min(72,(int)Math.ceil(dist/step)));float sx=pencilX,sy=pencilY,sp=pencilPressure;for(int i=1;i<=count;i++){float t=i/(float)count,nx=sx+dx*t,ny=sy+dy*t,np=sp+(p-sp)*t;drawPencilBand(pencilX,pencilY,nx,ny,pencilPressure,np);pencilX=nx;pencilY=ny;pencilPressure=np;}moved=true;}

    private void drawPencilBand(float x1,float y1,float x2,float y2,float p1,float p2){float dx=x2-x1,dy=y2-y1,len=(float)Math.hypot(dx,dy);if(len<.001f)return;float nx=-dy/len,ny=dx/len,w1=settings.size*sizeFactor(p1)*.5f,w2=settings.size*sizeFactor(p2)*.5f,angle=(float)Math.toDegrees(Math.atan2(dy,dx)),diameter=w1+w2;float edgeDensity=Math.max(.28f,Math.min(1f,(float)Math.pow(8.5f/Math.max(8.5f,diameter),.55f)));pencilOuter.setAlpha(Math.round(pencilOuterBaseAlpha*edgeDensity));drawBandLayer(x1,y1,x2,y2,nx,ny,w1,w2,pencilOuter,1f,angle,pencilTextureDistance);drawBandLayer(x1,y1,x2,y2,nx,ny,w1,w2,pencilCore,Math.max(.2f,Math.min(.9f,.58f+settings.hardness*.12f)),angle,pencilTextureDistance);pencilTextureDistance+=len;}

    private void drawBandLayer(float x1,float y1,float x2,float y2,float nx,float ny,float w1,float w2,Paint p,float ratio,float angle,float distanceStart){Path q=new Path();q.moveTo(x1+nx*w1*ratio,y1+ny*w1*ratio);q.lineTo(x2+nx*w2*ratio,y2+ny*w2*ratio);q.lineTo(x2-nx*w2*ratio,y2-ny*w2*ratio);q.lineTo(x1-nx*w1*ratio,y1-ny*w1*ratio);q.close();Shader shader=p.getShader();if(shader!=null){float grainSize=22f,averageWidth=Math.max(.7f,(w1+w2)*ratio);Matrix m=new Matrix();m.setTranslate(-distanceStart/grainSize*96f,-16f);m.postScale(grainSize/96f,averageWidth/16f);m.postRotate(angle);m.postTranslate(x1,y1);shader.setLocalMatrix(m);}target.drawPath(q,p);}

    private void configurePencil(){if(pencilOuterTexture==null){pencilOuterTexture=makeGraphite(96,32,.68f,.78f,.13f,13579,false);pencilCoreTexture=makeGraphite(96,32,.84f,.78f,.13f,97531,true);}float base=settings.opacity*settings.flow*.88f;pencilOuter.reset();pencilOuter.setAntiAlias(true);pencilOuter.setDither(true);pencilOuter.setShader(new BitmapShader(pencilOuterTexture,Shader.TileMode.REPEAT,Shader.TileMode.REPEAT));pencilOuter.setColorFilter(new PorterDuffColorFilter(settings.color,PorterDuff.Mode.SRC_IN));pencilOuterBaseAlpha=Math.round(255f*base*.56f);pencilOuter.setAlpha(pencilOuterBaseAlpha);pencilCore.reset();pencilCore.setAntiAlias(true);pencilCore.setDither(true);pencilCore.setShader(new BitmapShader(pencilCoreTexture,Shader.TileMode.REPEAT,Shader.TileMode.REPEAT));pencilCore.setColorFilter(new PorterDuffColorFilter(settings.color,PorterDuff.Mode.SRC_IN));pencilCore.setAlpha(Math.round(255f*base*(.40f+settings.hardness*.42f)));}

    private static Bitmap makeGraphite(int width,int height,float density,float grain,float breakup,int seed,boolean core){Bitmap b=Bitmap.createBitmap(width,height,Bitmap.Config.ARGB_8888);int[] px=new int[width*height];Random r=new Random(seed);for(int y=0;y<height;y++){float vertical=y/(float)Math.max(1,height-1),edge=(float)Math.pow(Math.max(0f,1f-Math.abs(vertical*2f-1f)),core?.36f:.70f);for(int x=0;x<width;x++){float n=.46f+r.nextFloat()*.54f;if(r.nextFloat()>density)n*=.30f;if(r.nextFloat()<breakup*(core?.55f:1f))n*=.03f+r.nextFloat()*.19f;if(r.nextFloat()<grain*.12f)n=Math.min(1f,n+.25f+r.nextFloat()*.30f);int a=Math.max(0,Math.min(255,Math.round(edge*n*(core?.92f:.72f)*255f)));px[y*width+x]=Color.argb(a,255,255,255);}}b.setPixels(px,0,width,0,0,width,height);return b;}

    private void stampQuadratic(float x0,float y0,float cx,float cy,float x1,float y1,float p0,float p1,float tilt0,float tilt1,float orientation0,float orientation1){float estimate=(float)(Math.hypot(cx-x0,cy-y0)+Math.hypot(x1-cx,y1-cy));int steps=Math.max(1,Math.min(12,(int)Math.ceil(estimate/4f)));float px=x0,py=y0,pp=p0,pt=tilt0,po=orientation0;for(int i=1;i<=steps;i++){float t=i/(float)steps,u=1f-t,nx=u*u*x0+2f*u*t*cx+t*t*x1,ny=u*u*y0+2f*u*t*cy+t*t*y1,np=p0+(p1-p0)*t,nt=tilt0+(tilt1-tilt0)*t,no=orientation0+(orientation1-orientation0)*t;stampSegment(px,py,nx,ny,pp,np,pt,nt,po,no);px=nx;py=ny;pp=np;pt=nt;po=no;}}

    private void stampSegment(float x1,float y1,float x2,float y2,float p1,float p2,float tilt1,float tilt2,float orientation1,float orientation2){float dx=x2-x1,dy=y2-y1,distance=(float)Math.hypot(dx,dy);if(distance<.001f)return;float direction=(float)Math.toDegrees(Math.atan2(dy,dx));float cursor=distanceToNext;while(cursor<=distance){float t=cursor/distance,p=p1+(p2-p1)*t;drawDab(x1+dx*t,y1+dy*t,p,tilt1+(tilt2-tilt1)*t,orientation1+(orientation2-orientation1)*t,direction);float diameter=Math.max(.7f,settings.size*sizeFactor(p));cursor+=Math.max(.65f,diameter*Math.max(.018f,Math.min(.3f,settings.spacing)));}distanceToNext=Math.max(0f,cursor-distance);}

    private void drawDab(float x,float y,float pressure,float tilt,float orientation,float pathAngle){
        float jitter=1f+(random.nextFloat()*2f-1f)*settings.sizeJitter,diameter=Math.max(.7f,settings.size*sizeFactor(pressure)*Math.max(.08f,jitter));float scatterRadius=diameter*settings.scatter;if(scatterRadius>0f){double a=random.nextDouble()*Math.PI*2d;float r=scatterRadius*(float)Math.sqrt(random.nextDouble());x+=Math.cos(a)*r;y+=Math.sin(a)*r;}
        float curve=pressureCurve(settings,pressure),pressureAlpha=(1f-settings.pressureOpacity)+curve*settings.pressureOpacity,tiltAlpha=1f-settings.tiltInfluence*Math.max(0f,Math.min(1f,tilt))*.28f;float typeFlow=settings.type==BrushSettings.Type.AIRBRUSH?.3f:settings.type==BrushSettings.Type.MARKER?.72f:settings.grainKind==BrushSettings.GrainKind.CHARCOAL?.78f:settings.grainKind==BrushSettings.GrainKind.BRISTLE?.74f:1f;int alpha=Math.max(1,Math.min(255,Math.round(255f*settings.opacity*settings.flow*pressureAlpha*tiltAlpha*typeFlow)));paint.setAlpha(settings.type==BrushSettings.Type.ERASER?255:alpha);
        float rotation=settings.angle+pathAngle*settings.followStroke+(float)Math.toDegrees(orientation)*settings.tiltInfluence+(random.nextFloat()*2f-1f)*180f*settings.rotationJitter;float halfW=diameter*.5f,tiltStretch=1f+Math.max(0f,tilt)*settings.tiltInfluence*.45f,halfH=halfW*Math.max(.08f,Math.min(1f,settings.roundness))/tiltStretch;
        int variant;if(settings.grainMode==BrushSettings.GrainMode.TEXTURIZED){float scale=Math.max(.15f,settings.grainScale)*32f;variant=(Math.abs((int)Math.floor(x/scale)*31+(int)Math.floor(y/scale)*17))&(VARIANTS-1);}else variant=(stampIndex++)&(VARIANTS-1);
        target.save();target.translate(x,y);target.rotate(rotation);destination.set(-halfW,-halfH,halfW,halfH);target.drawBitmap(tips[variant],null,destination,paint);target.restore();
    }

    private void configurePaint(){paint.reset();paint.setAntiAlias(true);paint.setDither(true);paint.setFilterBitmap(true);if(settings.type==BrushSettings.Type.ERASER)paint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_OUT));else paint.setColorFilter(new PorterDuffColorFilter(settings.color,PorterDuff.Mode.SRC_IN));}
    public static float footprintFactor(BrushSettings brush,float pressure){if(brush.pressureSize<=.001f)return 1f;float curve=pressureCurve(brush,pressure);return 1f-brush.pressureSize*(1f-curve)*.78f;}
    private float sizeFactor(float pressure){return footprintFactor(settings,pressure);}
    private static float pressureCurve(BrushSettings brush,float pressure){float p=Math.max(.03f,Math.min(1f,pressure));return brush.type==BrushSettings.Type.PENCIL?.12f+.88f*(float)Math.pow(p,1.48):.16f+.84f*(float)Math.pow(p,1.45);}
    private static float normalizePressure(float pressure){return pressure>.01f?Math.max(.03f,Math.min(1f,pressure)):.35f;}
    private float filteredPressure(float raw){if(raw<=.01f)return stablePressure;float value=Math.max(.03f,Math.min(1f,raw));stablePressure=stablePressure*.72f+value*.28f;return stablePressure;}

    private void ensureTips(){int key=31*settings.type.ordinal()+settings.tipShape.ordinal();key=31*key+settings.grainKind.ordinal();key=31*key+Math.round(settings.hardness*100f);key=31*key+Math.round(settings.grainStrength*100f);key=31*key+Math.round(settings.grainScale*100f);key=31*key+System.identityHashCode(settings.importedTip);if(tips!=null&&tips[0]!=null&&!tips[0].isRecycled()&&key==tipKey)return;synchronized(TIP_CACHE){Bitmap[] cached=TIP_CACHE.get(key);if(cached!=null&&cached[0]!=null&&!cached[0].isRecycled()){tips=cached;tipKey=key;return;}}Bitmap[] generated=new Bitmap[VARIANTS];for(int i=0;i<VARIANTS;i++)generated[i]=makeTip(settings,i);synchronized(TIP_CACHE){TIP_CACHE.put(key,generated);while(TIP_CACHE.size()>MAX_CACHED_TIP_SETS){Map.Entry<Integer,Bitmap[]> eldest=TIP_CACHE.entrySet().iterator().next();TIP_CACHE.remove(eldest.getKey());for(Bitmap bitmap:eldest.getValue())if(bitmap!=null&&!bitmap.isRecycled())bitmap.recycle();}}tips=generated;tipKey=key;}

    private static Bitmap makeTip(BrushSettings brush,int variant){int[] pixels=new int[TIP_SIDE*TIP_SIDE],imported=null;if(brush.importedTip!=null&&!brush.importedTip.isRecycled()){Bitmap scaled=Bitmap.createScaledBitmap(brush.importedTip,TIP_SIDE,TIP_SIDE,true);imported=new int[pixels.length];scaled.getPixels(imported,0,TIP_SIDE,0,0,TIP_SIDE,TIP_SIDE);if(scaled!=brush.importedTip)scaled.recycle();}for(int y=0;y<TIP_SIDE;y++)for(int x=0;x<TIP_SIDE;x++){float nx=(x+.5f-TIP_SIDE*.5f)/(TIP_SIDE*.5f),ny=(y+.5f-TIP_SIDE*.5f)/(TIP_SIDE*.5f),shape;if(imported!=null){int c=imported[y*TIP_SIDE+x],a=Color.alpha(c),lum=Math.round(.299f*Color.red(c)+.587f*Color.green(c)+.114f*Color.blue(c));shape=(a<250?a:255-lum)/255f;}else shape=shapeAlpha(brush,nx,ny,x,y,variant);float grain=grainAlpha(brush,x,y,variant);int alpha=Math.max(0,Math.min(255,Math.round(shape*grain*255f)));pixels[y*TIP_SIDE+x]=Color.argb(alpha,255,255,255);}Bitmap result=Bitmap.createBitmap(TIP_SIDE,TIP_SIDE,Bitmap.Config.ARGB_8888);result.setPixels(pixels,0,TIP_SIDE,0,0,TIP_SIDE,TIP_SIDE);return result;}

    private static float shapeAlpha(BrushSettings brush,float x,float y,int px,int py,int variant){float distance;switch(brush.tipShape){case CHISEL:distance=superEllipse(x,y,7f);break;case POINTED:distance=superEllipse(x,y,1.45f);break;case PENCIL:{float edge=(smoothNoise(px,py,9f,variant*19)-.5f)*.085f;distance=(float)Math.hypot(x,y)+edge;break;}case CHARCOAL:{float edge=(smoothNoise(px,py,22f,variant*31)-.5f)*.18f;distance=superEllipse(x,y,2.4f)+edge;break;}case BRISTLE:distance=superEllipse(x,y,3.5f);break;case AIRBRUSH:distance=(float)Math.hypot(x,y);if(distance>=1f)return 0f;return (float)Math.pow(1f-distance,2.4f);default:distance=(float)Math.hypot(x,y);}float edgeWidth=Math.max(2f/TIP_SIDE,(1f-Math.max(.02f,Math.min(.995f,brush.hardness))));return 1f-smoothStep(1f-edgeWidth,1f,distance);}
    private static float grainAlpha(BrushSettings brush,int x,int y,int variant){if(brush.grainStrength<=.001f||brush.grainKind==BrushSettings.GrainKind.NONE)return 1f;float scale=Math.max(.35f,brush.grainScale),sx=x/scale,sy=y/scale;float fine=smoothNoise(sx,sy,3.2f,variant*53),medium=smoothNoise(sx,sy,11f,variant*97),coarse=smoothNoise(sx,sy,34f,variant*131),texture;switch(brush.grainKind){case PAPER:{float fiber=.5f+.5f*(float)Math.sin(sy*.12f+smoothNoise(sx,0,26f,7)*5f);texture=.2f+.33f*fine+.27f*medium+.2f*fiber;texture*=.2f+.8f*smoothStep(.05f,.19f,fine);break;}case CHARCOAL:texture=.1f+.25f*fine+.34f*medium+.31f*coarse;texture*=.08f+.92f*smoothStep(.13f,.34f,medium)*smoothStep(.035f,.14f,fine);break;case BRISTLE:{float stripe=(float)Math.pow(.5f+.5f*Math.sin(sx*.16f+variant),2.2);texture=.08f+.62f*stripe+.3f*medium;texture*=.12f+.88f*smoothStep(.1f,.29f,coarse);break;}case CANVAS:{float weave=(.5f+.5f*(float)Math.sin(sx*.13f))*(.5f+.5f*(float)Math.sin(sy*.13f));texture=.28f+.42f*weave+.3f*medium;break;}default:texture=1f;}return Math.max(.015f,1f-brush.grainStrength*(1f-texture));}
    private static float superEllipse(float x,float y,float power){return(float)Math.pow(Math.pow(Math.abs(x),power)+Math.pow(Math.abs(y),power),1d/power);}
    private static float smoothNoise(float x,float y,float cell,int seed){float px=x/Math.max(1f,cell),py=y/Math.max(1f,cell);int ix=(int)Math.floor(px),iy=(int)Math.floor(py);float fx=px-ix,fy=py-iy;fx=fx*fx*(3f-2f*fx);fy=fy*fy*(3f-2f*fy);float a=noisePoint(ix,iy,seed),b=noisePoint(ix+1,iy,seed),c=noisePoint(ix,iy+1,seed),d=noisePoint(ix+1,iy+1,seed);return(a+(b-a)*fx)+(c+(d-c)*fx-a-(b-a)*fx)*fy;}
    private static float noisePoint(int x,int y,int seed){return(hash(x+seed*17,y-seed*23)&0xffff)/65535f;}
    private static float smoothStep(float low,float high,float value){float t=Math.max(0f,Math.min(1f,(value-low)/Math.max(.0001f,high-low)));return t*t*(3f-2f*t);}
    private static int hash(int x,int y){int value=x*374761393+y*668265263;value=(value^(value>>>13))*1274126177;return value^(value>>>16);}
}
