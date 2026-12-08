package com.framecanvas.studio;

import android.graphics.Bitmap;
import android.graphics.RectF;
import android.opengl.GLES30;

/**
 * OpenGL ES 3.0 后端入口及 SDF shader。当前普通 View 没有独占 EGL 上下文时会明确
 * 使用解析式 Bitmap 后端；后续 GLSurfaceView/FBO 接入不需要改动触控或画笔模型。
 */
public final class OpenGLStampRenderer implements BrushRenderer {
    public static final String VERTEX_SHADER="#version 300 es\nlayout(location=0) in vec2 quad;layout(location=1) in vec2 position;layout(location=2) in float size;layout(location=3) in float opacity;uniform vec2 canvasSize;out vec2 localUv;void main(){localUv=quad*.5+.5;vec2 p=position+quad*size*.5;gl_Position=vec4(p/canvasSize*2.0-1.0,0,1);}";
    public static final String FRAGMENT_SHADER="#version 300 es\nprecision highp float;in vec2 localUv;uniform vec4 brushColor;out vec4 outColor;void main(){float d=length(localUv-.5)*2.0;float aa=fwidth(d);float coverage=1.0-smoothstep(1.0-aa,1.0+aa,d);float a=coverage*brushColor.a;outColor=vec4(brushColor.rgb*a,a);}";
    private final BitmapFallbackRenderer fallback=new BitmapFallbackRenderer();
    private boolean contextAvailable;
    @Override public void initialize(){contextAvailable=GLES30.glGetString(GLES30.GL_VERSION)!=null;fallback.initialize();}
    public boolean hasActiveGlContext(){return contextAvailable;}
    @Override public void resizeCanvas(int width,int height){fallback.resizeCanvas(width,height);}
    @Override public void setTarget(Bitmap target){fallback.setTarget(target);}
    @Override public void beginStroke(StrokePoint point){fallback.beginStroke(point);}
    @Override public void addPoint(StrokePoint point){fallback.addPoint(point);}
    @Override public void endStroke(StrokePoint point){fallback.endStroke(point);}
    @Override public void cancelStroke(){fallback.cancelStroke();}
    @Override public void render(){fallback.render();}
    @Override public void clear(){fallback.clear();}
    @Override public boolean undo(){return false;}
    @Override public boolean redo(){return false;}
    @Override public void importBrush(BrushPreset preset){fallback.importBrush(preset);}
    @Override public RectF dirtyBounds(){return fallback.dirtyBounds();}
    @Override public void release(){fallback.release();}
}
