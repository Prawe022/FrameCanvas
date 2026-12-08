package com.framecanvas.studio;

import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.ColorMatrix;
import java.util.Random;

final class LayerFilterEngine {
    enum Type { HUE, SATURATION, BRIGHTNESS, CONTRAST, COLOR_BALANCE, CURVES, GRADIENT_MAP, GAUSSIAN_BLUR, MOTION_BLUR, PERSPECTIVE_BLUR, GRID_LINE_ART, NOISE, GRAIN, SHARPEN, VIGNETTE, INVERT, DISPERSION, FIND_EDGES, LUMINANCE_TO_ALPHA, GLOW }
    private static int clamp(int v){return Math.max(0,Math.min(255,v));}
    private static float clamp01(float v){return Math.max(0f,Math.min(1f,v));}

    static Bitmap apply(Bitmap source,Type type,float amount,float secondary){
        return apply(source,type,amount,secondary,.7f);
    }
    static Bitmap apply(Bitmap source,Type type,float amount,float secondary,float tertiary){
        int w=source.getWidth(),h=source.getHeight();int[] p=new int[w*h];source.getPixels(p,0,w,0,0,w,h);int[] out;
        if(isNeutral(type,amount,secondary)&&(type!=Type.COLOR_BALANCE||Math.abs(tertiary-.5f)<.0001f))return bitmap(p,w,h);
        if(supportsRealtimeMatrix(type))return bitmap(applyColorMatrix(p,previewMatrix(type,amount,secondary,tertiary).getArray()),w,h);
        switch(type){
            case GAUSSIAN_BLUR:return bitmap(boxBlur(p,w,h,Math.max(1,Math.round(amount*12f))),w,h);
            case MOTION_BLUR:return bitmap(motionBlur(p,w,h,Math.max(1,Math.round(amount*18f)),secondary*360f),w,h);
            case PERSPECTIVE_BLUR:return bitmap(perspectiveBlur(p,w,h,Math.max(1,Math.round(amount*14f))),w,h);
            case GRID_LINE_ART:return bitmap(lineArt(p,w,h,amount),w,h);
            case NOISE:return bitmap(noise(p,w,h,amount,false),w,h);
            case GRAIN:return bitmap(noise(p,w,h,amount*.55f,true),w,h);
            case SHARPEN:return bitmap(sharpen(p,w,h,amount*1.2f),w,h);
            case VIGNETTE:return bitmap(vignette(p,w,h,amount,secondary,tertiary),w,h);
            case DISPERSION:return bitmap(dispersion(p,w,h,Math.max(1,Math.round(amount*8f))),w,h);
            case FIND_EDGES:return bitmap(edges(p,w,h,amount),w,h);
            case GLOW:out=boxBlur(p,w,h,Math.max(1,Math.round(secondary*14f)));return bitmap(screenBlend(p,out,amount*.72f),w,h);
            default:out=new int[p.length];for(int i=0;i<p.length;i++)out[i]=color(p[i],type,amount,secondary);return bitmap(out,w,h);
        }
    }
    private static boolean isNeutral(Type type,float amount,float secondary){switch(type){case HUE:case SATURATION:case BRIGHTNESS:case CONTRAST:return Math.abs(amount-.5f)<.0001f;case COLOR_BALANCE:case CURVES:return Math.abs(amount-.5f)<.0001f&&Math.abs(secondary-.5f)<.0001f;default:return amount<=.0001f;}}
    static Bitmap applyCurves(Bitmap source,int[][] curves){int w=source.getWidth(),h=source.getHeight();int[] pixels=new int[w*h];source.getPixels(pixels,0,w,0,0,w,h);for(int i=0;i<pixels.length;i++){int color=pixels[i],alpha=Color.alpha(color);if(alpha==0)continue;int r=curves[0][Color.red(color)],g=curves[0][Color.green(color)],b=curves[0][Color.blue(color)];pixels[i]=Color.argb(alpha,curves[1][r],curves[2][g],curves[3][b]);}return bitmap(pixels,w,h);}

    static boolean supportsRealtimeMatrix(Type type){return type==Type.HUE||type==Type.SATURATION||type==Type.BRIGHTNESS||type==Type.CONTRAST||type==Type.COLOR_BALANCE||type==Type.GRADIENT_MAP||type==Type.INVERT;}
    static ColorMatrix previewMatrix(Type type,float value){return previewMatrix(type,value,.5f);}
    static ColorMatrix previewMatrix(Type type,float value,float secondary,float tertiary){
        if(type!=Type.COLOR_BALANCE)return previewMatrix(type,value,secondary);
        float r=(value-.5f)*72f,g=(secondary-.5f)*72f,b=(tertiary-.5f)*72f;
        ColorMatrix matrix=new ColorMatrix();
        matrix.set(new float[]{1,0,0,0,r-g*.5f-b*.5f,0,1,0,0,g-r*.5f-b*.5f,0,0,1,0,b-r*.5f-g*.5f,0,0,0,1,0});
        return matrix;
    }
    static ColorMatrix previewMatrix(Type type,float value,float secondary){ColorMatrix matrix=new ColorMatrix();if(type==Type.SATURATION){matrix.setSaturation(Math.max(0f,value*2f));return matrix;}if(type==Type.BRIGHTNESS){float scale=.65f+value*.70f;matrix.setScale(scale,scale,scale,1);return matrix;}if(type==Type.CONTRAST){float scale=.625f+value*.75f,offset=128f*(1-scale);matrix.set(new float[]{scale,0,0,0,offset,0,scale,0,0,offset,0,0,scale,0,offset,0,0,0,1,0});return matrix;}if(type==Type.COLOR_BALANCE){float d=(value-.5f)*72f,e=(secondary-.5f)*72f;matrix.set(new float[]{1,0,0,0,d-e*.5f,0,1,0,0,e,0,0,1,0,-d-e*.5f,0,0,0,1,0});return matrix;}if(type==Type.INVERT){float s=1f-2f*value,o=255f*value;matrix.set(new float[]{s,0,0,0,o,0,s,0,0,o,0,0,s,0,o,0,0,0,1,0});return matrix;}if(type==Type.GRADIENT_MAP){float lr=.2126f,lg=.7152f,lb=.0722f,m=value;int low=Color.rgb(18,28,58),high=Color.rgb(255,188,92);float dr=Color.red(high)-Color.red(low),dg=Color.green(high)-Color.green(low),db=Color.blue(high)-Color.blue(low);matrix.set(new float[]{1-m+m*dr*lr/255f,m*dr*lg/255f,m*dr*lb/255f,0,m*Color.red(low),m*dg*lr/255f,1-m+m*dg*lg/255f,m*dg*lb/255f,0,m*Color.green(low),m*db*lr/255f,m*db*lg/255f,1-m+m*db*lb/255f,0,m*Color.blue(low),0,0,0,1,0});return matrix;}if(type!=Type.HUE)return matrix;float radians=(value-.5f)*(float)(Math.PI*2d),cos=(float)Math.cos(radians),sin=(float)Math.sin(radians),lr=.213f,lg=.715f,lb=.072f;matrix.set(new float[]{lr+cos*(1-lr)+sin*(-lr),lg+cos*(-lg)+sin*(-lg),lb+cos*(-lb)+sin*(1-lb),0,0,lr+cos*(-lr)+sin*.143f,lg+cos*(1-lg)+sin*.140f,lb+cos*(-lb)+sin*(-.283f),0,0,lr+cos*(-lr)+sin*(-(1-lr)),lg+cos*(-lg)+sin*lg,lb+cos*(1-lb)+sin*lb,0,0,0,0,0,1,0});return matrix;}
    private static int[] applyColorMatrix(int[] source,float[] m){int[] out=new int[source.length];for(int i=0;i<source.length;i++){int c=source[i],r=Color.red(c),g=Color.green(c),b=Color.blue(c),a=Color.alpha(c);out[i]=Color.argb(clamp(Math.round(r*m[15]+g*m[16]+b*m[17]+a*m[18]+m[19])),clamp(Math.round(r*m[0]+g*m[1]+b*m[2]+a*m[3]+m[4])),clamp(Math.round(r*m[5]+g*m[6]+b*m[7]+a*m[8]+m[9])),clamp(Math.round(r*m[10]+g*m[11]+b*m[12]+a*m[13]+m[14])));}return out;}

    private static int color(int c,Type type,float a,float b){int alpha=Color.alpha(c);if(alpha==0)return c;float r=Color.red(c),g=Color.green(c),bl=Color.blue(c);
        switch(type){
            case HUE:{float[] hsv=new float[3];Color.RGBToHSV((int)r,(int)g,(int)bl,hsv);hsv[0]=(hsv[0]+(a-.5f)*360f+360f)%360f;return Color.HSVToColor(alpha,hsv);}
            case SATURATION:{float[] hsv=new float[3];Color.RGBToHSV((int)r,(int)g,(int)bl,hsv);hsv[1]=clamp01(hsv[1]*Math.max(0f,a*2f));return Color.HSVToColor(alpha,hsv);}
            case BRIGHTNESS:{float gamma=(float)Math.pow(2,-(a-.5f)*2f);r=255f*(float)Math.pow(r/255f,gamma);g=255f*(float)Math.pow(g/255f,gamma);bl=255f*(float)Math.pow(bl/255f,gamma);break;}
            case CONTRAST:{float f=(float)Math.pow(2,(a-.5f)*1.5f);r=(r-128)*f+128;g=(g-128)*f+128;bl=(bl-128)*f+128;break;}
            case COLOR_BALANCE:{float d=(a-.5f)*72f,e=(b-.5f)*72f;r+=d;bl-=d;g+=e;r-=e*.5f;bl-=e*.5f;break;}
            case CURVES:{float gamma=(float)Math.pow(4,.5f-a);r=255f*(float)Math.pow(r/255f,gamma);g=255f*(float)Math.pow(g/255f,gamma);bl=255f*(float)Math.pow(bl/255f,gamma);float contrast=(b-.5f)*1.5f;r=(r-128)*(1+contrast)+128;g=(g-128)*(1+contrast)+128;bl=(bl-128)*(1+contrast)+128;break;}
            case GRADIENT_MAP:{int y=clamp(Math.round(.2126f*r+.7152f*g+.0722f*bl));int low=Color.rgb(18,28,58),high=Color.rgb(255,188,92);float t=y/255f;r=Color.red(low)*(1-t)+Color.red(high)*t;g=Color.green(low)*(1-t)+Color.green(high)*t;bl=Color.blue(low)*(1-t)+Color.blue(high)*t;float mix=a;r=Color.red(c)*(1-mix)+r*mix;g=Color.green(c)*(1-mix)+g*mix;bl=Color.blue(c)*(1-mix)+bl*mix;break;}
            case INVERT:r=r*(1-a)+(255-r)*a;g=g*(1-a)+(255-g)*a;bl=bl*(1-a)+(255-bl)*a;break;
            case LUMINANCE_TO_ALPHA:{int y=clamp(Math.round(.2126f*r+.7152f*g+.0722f*bl));return Color.argb(Math.round(alpha*((1-a)+a*(1-y/255f))),Color.red(c),Color.green(c),Color.blue(c));}
            default:break;
        }return Color.argb(alpha,clamp(Math.round(r)),clamp(Math.round(g)),clamp(Math.round(bl)));
    }
    private static Bitmap bitmap(int[] p,int w,int h){Bitmap b=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);b.setPixels(p,0,w,0,0,w,h);return b;}
    private static int[] boxBlur(int[] src,int w,int h,int radius){radius=Math.min(radius,32);if(radius<=0)return src.clone();int[] tmp=new int[src.length],out=new int[src.length];int window=radius*2+1;for(int y=0;y<h;y++){long aa=0,rr=0,gg=0,bb=0;for(int k=-radius;k<=radius;k++){int c=src[y*w+Math.max(0,Math.min(w-1,k))];aa+=Color.alpha(c);rr+=Color.red(c);gg+=Color.green(c);bb+=Color.blue(c);}for(int x=0;x<w;x++){tmp[y*w+x]=Color.argb((int)(aa/window),(int)(rr/window),(int)(gg/window),(int)(bb/window));int remove=src[y*w+Math.max(0,x-radius)],add=src[y*w+Math.min(w-1,x+radius+1)];aa+=Color.alpha(add)-Color.alpha(remove);rr+=Color.red(add)-Color.red(remove);gg+=Color.green(add)-Color.green(remove);bb+=Color.blue(add)-Color.blue(remove);}}for(int x=0;x<w;x++){long aa=0,rr=0,gg=0,bb=0;for(int k=-radius;k<=radius;k++){int c=tmp[Math.max(0,Math.min(h-1,k))*w+x];aa+=Color.alpha(c);rr+=Color.red(c);gg+=Color.green(c);bb+=Color.blue(c);}for(int y=0;y<h;y++){out[y*w+x]=Color.argb((int)(aa/window),(int)(rr/window),(int)(gg/window),(int)(bb/window));int remove=tmp[Math.max(0,y-radius)*w+x],add=tmp[Math.min(h-1,y+radius+1)*w+x];aa+=Color.alpha(add)-Color.alpha(remove);rr+=Color.red(add)-Color.red(remove);gg+=Color.green(add)-Color.green(remove);bb+=Color.blue(add)-Color.blue(remove);}}return out;}
    private static int[] motionBlur(int[] s,int w,int h,int radius,float angle){int[] o=new int[s.length];double dx=Math.cos(Math.toRadians(angle)),dy=Math.sin(Math.toRadians(angle));for(int y=0;y<h;y++)for(int x=0;x<w;x++){long a=0,r=0,g=0,b=0;int n=0;for(int k=-radius;k<=radius;k++){int xx=Math.round((float)(x+k*dx)),yy=Math.round((float)(y+k*dy));if(xx<0||yy<0||xx>=w||yy>=h)continue;int c=s[yy*w+xx];a+=Color.alpha(c);r+=Color.red(c);g+=Color.green(c);b+=Color.blue(c);n++;}o[y*w+x]=Color.argb((int)(a/n),(int)(r/n),(int)(g/n),(int)(b/n));}return o;}
    private static int[] perspectiveBlur(int[] s,int w,int h,int max){int[] o=new int[s.length];for(int y=0;y<h;y++){int radius=Math.max(0,Math.round(max*y/(float)Math.max(1,h-1)));for(int x=0;x<w;x++){long a=0,r=0,g=0,b=0;int n=0;for(int k=-radius;k<=radius;k++){int xx=Math.max(0,Math.min(w-1,x+k)),c=s[y*w+xx];a+=Color.alpha(c);r+=Color.red(c);g+=Color.green(c);b+=Color.blue(c);n++;}o[y*w+x]=Color.argb((int)(a/n),(int)(r/n),(int)(g/n),(int)(b/n));}}return o;}
    private static int[] edges(int[] s,int w,int h,float mix){int[] o=s.clone();for(int y=1;y<h-1;y++)for(int x=1;x<w-1;x++){int gx=lum(s[y*w+x+1])-lum(s[y*w+x-1]),gy=lum(s[(y+1)*w+x])-lum(s[(y-1)*w+x]);int e=clamp((int)Math.hypot(gx,gy));int c=s[y*w+x],v=clamp(Math.round(lum(c)*(1-mix)+e*mix));o[y*w+x]=Color.argb(Color.alpha(c),v,v,v);}return o;}
    private static int[] lineArt(int[] s,int w,int h,float a){int[] e=edges(s,w,h,1);for(int i=0;i<e.length;i++){int v=255-clamp(Math.round(Color.red(e[i])*(.8f+a*1.8f)));e[i]=Color.argb(Color.alpha(s[i]),v,v,v);}return e;}
    private static int[] noise(int[] s,int w,int h,float a,boolean mono){int[] o=s.clone();Random random=new Random(0xFCA102L);int range=Math.round(a*30);for(int i=0;i<o.length;i++){int c=s[i];if(Color.alpha(c)==0)continue;int nr=random.nextInt(range*2+1)-range,ng=mono?nr:random.nextInt(range*2+1)-range,nb=mono?nr:random.nextInt(range*2+1)-range;o[i]=Color.argb(Color.alpha(c),clamp(Color.red(c)+nr),clamp(Color.green(c)+ng),clamp(Color.blue(c)+nb));}return o;}
    private static int[] sharpen(int[] s,int w,int h,float amount){int[] blur=boxBlur(s,w,h,1),o=new int[s.length];for(int i=0;i<o.length;i++){int c=s[i],d=blur[i];o[i]=Color.argb(Color.alpha(c),clamp(Math.round(Color.red(c)+(Color.red(c)-Color.red(d))*amount)),clamp(Math.round(Color.green(c)+(Color.green(c)-Color.green(d))*amount)),clamp(Math.round(Color.blue(c)+(Color.blue(c)-Color.blue(d))*amount)));}return o;}
    private static int[] vignette(int[] s,int w,int h,float amount,float midpoint,float feather){int[] o=s.clone();float strength=(amount-.5f)*2f;if(Math.abs(strength)<.0001f)return o;float start=.18f+clamp01(midpoint)*.55f,soft=.08f+clamp01(feather)*.55f,cx=(w-1)*.5f,cy=(h-1)*.5f,rx=Math.max(1f,cx),ry=Math.max(1f,cy);for(int y=0;y<h;y++)for(int x=0;x<w;x++){int i=y*w+x,c=s[i],alpha=Color.alpha(c);if(alpha==0)continue;float nx=(x-cx)/rx,ny=(y-cy)/ry,d=(float)Math.sqrt(nx*nx+ny*ny),t=clamp01((d-start)/soft);t=t*t*(3f-2f*t);float r=Color.red(c),g=Color.green(c),b=Color.blue(c);if(strength<0f){float scale=1f+strength*.65f*t;r*=scale;g*=scale;b*=scale;}else{float mix=strength*.45f*t;r+=(255f-r)*mix;g+=(255f-g)*mix;b+=(255f-b)*mix;}o[i]=Color.argb(alpha,clamp(Math.round(r)),clamp(Math.round(g)),clamp(Math.round(b)));}return o;}
    private static int[] dispersion(int[] s,int w,int h,int d){int[] o=new int[s.length];for(int y=0;y<h;y++)for(int x=0;x<w;x++){int r=s[y*w+Math.max(0,x-d)],g=s[y*w+x],b=s[y*w+Math.min(w-1,x+d)];o[y*w+x]=Color.argb(Color.alpha(g),Color.red(r),Color.green(g),Color.blue(b));}return o;}
    private static int[] screenBlend(int[] base,int[] glow,float mix){int[] o=new int[base.length];for(int i=0;i<o.length;i++){int a=base[i],b=glow[i];int r=255-(255-Color.red(a))*(255-Color.red(b))/255,g=255-(255-Color.green(a))*(255-Color.green(b))/255,bl=255-(255-Color.blue(a))*(255-Color.blue(b))/255;o[i]=Color.argb(Color.alpha(a),clamp(Math.round(Color.red(a)*(1-mix)+r*mix)),clamp(Math.round(Color.green(a)*(1-mix)+g*mix)),clamp(Math.round(Color.blue(a)*(1-mix)+bl*mix)));}return o;}
    private static int lum(int c){return clamp(Math.round(.2126f*Color.red(c)+.7152f*Color.green(c)+.0722f*Color.blue(c)));}
}
