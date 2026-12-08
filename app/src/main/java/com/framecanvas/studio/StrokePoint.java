package com.framecanvas.studio;

/** 统一的触控笔采样点；对象可复用，避免移动事件中持续分配。 */
public final class StrokePoint {
    public float x, y, pressure, tilt, orientation;
    public long timestamp;

    public StrokePoint set(float x, float y, float pressure, float tilt, float orientation, long timestamp) {
        this.x=x; this.y=y; this.pressure=pressure; this.tilt=tilt; this.orientation=orientation; this.timestamp=timestamp;
        return this;
    }

    public StrokePoint copyFrom(StrokePoint source) {
        return set(source.x,source.y,source.pressure,source.tilt,source.orientation,source.timestamp);
    }
}
