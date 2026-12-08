package com.framecanvas.studio;

import android.graphics.Canvas;

/** 旧项目兼容入口；新增高质量笔刷不会默认走此后端。 */
public final class LegacyStampBrushRenderer {
    private final StampBrushEngine legacy=new StampBrushEngine();
    public void setSilky(boolean enabled){legacy.setSilky(enabled);}public void prepare(BrushSettings brush){legacy.prepare(brush);}
    public void begin(Canvas canvas,BrushSettings brush,float x,float y,float pressure,float tilt,float orientation){legacy.begin(canvas,brush,x,y,pressure,tilt,orientation);}
    public void begin(Canvas canvas,BrushSettings brush,float x,float y,float pressure){legacy.begin(canvas,brush,x,y,pressure);}
    public void move(float x,float y,float pressure,float tilt,float orientation){legacy.move(x,y,pressure,tilt,orientation);}public void move(float x,float y,float pressure){legacy.move(x,y,pressure);}
    public void end(float x,float y,float pressure){legacy.end(x,y,pressure);}public void cancel(){legacy.cancel();}
    public static float footprintFactor(BrushSettings brush,float pressure){return StampBrushEngine.footprintFactor(brush,pressure);}
}
