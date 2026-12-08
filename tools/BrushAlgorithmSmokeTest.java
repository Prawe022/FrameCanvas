package com.framecanvas.studio;

/** 无 Android 依赖的采样/滤波冒烟测试，可直接用 JDK 运行。 */
public final class BrushAlgorithmSmokeTest {
    public static void main(String[] args) {
        int fast=count(false),slow=count(true);
        if(fast!=slow)throw new AssertionError("快慢输入采样数不同: "+fast+" / "+slow);
        OneEuroStrokeFilter filter=new OneEuroStrokeFilter();StrokePoint out=new StrokePoint();
        filter.filter(new StrokePoint().set(0,0,0,0,6.27f,1),.5f,out);
        filter.filter(new StrokePoint().set(1,0,0,0,.01f,9),.5f,out);
        if(out.pressure<.03f||out.pressure>1f)throw new AssertionError("默认压力未归一化");
        float wrapped=Math.abs((float)Math.atan2(Math.sin(out.orientation),Math.cos(out.orientation)));
        if(wrapped>.5f)throw new AssertionError("方向跨零插值错误: "+out.orientation);
        System.out.println("PASS fast="+fast+" slow="+slow+" pressure="+out.pressure+" orientation="+out.orientation);
    }
    private static int count(boolean manyEvents){FixedDistanceSampler sampler=new FixedDistanceSampler();final int[] count={0};FixedDistanceSampler.Sink sink=p->count[0]++;sampler.begin(new StrokePoint().set(0,0,.5f,0,0,0),sink);if(manyEvents){for(int x=1;x<=100;x++)sampler.add(new StrokePoint().set(x,0,.5f,0,0,x),10f,.1f,sink);}else sampler.add(new StrokePoint().set(100,0,.5f,0,0,100),10f,.1f,sink);return count[0];}
}
