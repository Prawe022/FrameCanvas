package com.framecanvas.studio;

import org.json.JSONArray;

/** 轻量压感曲线，使用分段线性插值，导入后无需每点创建对象。 */
public final class PressureCurve {
    private final float[] values;
    public PressureCurve(float... values) { this.values=values==null||values.length<2?new float[]{0f,1f}:values.clone(); }
    public float map(float pressure) { float p=Math.max(0f,Math.min(1f,pressure));float position=p*(values.length-1);int left=Math.min(values.length-2,(int)position);float t=position-left;return values[left]+(values[left+1]-values[left])*t; }
    public JSONArray toJson() throws Exception {JSONArray out=new JSONArray();for(float value:values)out.put(value);return out;}
}
