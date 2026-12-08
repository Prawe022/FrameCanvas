package com.framecanvas.studio;

import android.graphics.Bitmap;
import android.graphics.Color;

/** 标准测试图的数值差异检查；返回值会写入测试页和日志。 */
public final class BrushDifferenceAnalyzer {
    public static final class Result { public final double similarity,alphaDifference,edgeDifference;Result(double s,double a,double e){similarity=s;alphaDifference=a;edgeDifference=e;}@Override public String toString(){return String.format(java.util.Locale.US,"相似度=%.3f Alpha差异=%.3f 边缘差异=%.3f",similarity,alphaDifference,edgeDifference);} }
    private BrushDifferenceAnalyzer(){ }
    public static Result compare(Bitmap first,Bitmap second){int w=Math.min(first.getWidth(),second.getWidth()),h=Math.min(first.getHeight(),second.getHeight()),step=Math.max(1,Math.max(w,h)/500);double sumA=0,sumB=0,sumAA=0,sumBB=0,sumAB=0,alphaDiff=0,edgeDiff=0;long n=0;for(int y=1;y<h-1;y+=step)for(int x=1;x<w-1;x+=step){double a=Color.alpha(first.getPixel(x,y))/255.0,b=Color.alpha(second.getPixel(x,y))/255.0;sumA+=a;sumB+=b;sumAA+=a*a;sumBB+=b*b;sumAB+=a*b;alphaDiff+=Math.abs(a-b);double ea=edge(first,x,y),eb=edge(second,x,y);edgeDiff+=Math.abs(ea-eb);n++;}double numerator=sumAB-sumA*sumB/n,denominator=Math.sqrt(Math.max(1e-9,(sumAA-sumA*sumA/n)*(sumBB-sumB*sumB/n)));return new Result(Math.max(-1,Math.min(1,numerator/denominator)),alphaDiff/n,edgeDiff/n);}
    public static double alphaStdDev(Bitmap bitmap){double sum=0,sum2=0;long n=0;for(int y=0;y<bitmap.getHeight();y+=2)for(int x=0;x<bitmap.getWidth();x+=2){int a=Color.alpha(bitmap.getPixel(x,y));if(a>10){double v=a/255.0;sum+=v;sum2+=v*v;n++;}}return n==0?0:Math.sqrt(Math.max(0,sum2/n-(sum/n)*(sum/n)));}
    private static double edge(Bitmap b,int x,int y){double l=Color.alpha(b.getPixel(x-1,y))/255.0,r=Color.alpha(b.getPixel(x+1,y))/255.0,t=Color.alpha(b.getPixel(x,y-1))/255.0,d=Color.alpha(b.getPixel(x,y+1))/255.0;return Math.hypot(r-l,d-t);}
}
