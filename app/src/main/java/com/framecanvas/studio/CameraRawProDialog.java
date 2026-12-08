package com.framecanvas.studio;

import android.app.Dialog;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Shader;
import android.graphics.drawable.ColorDrawable;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Full-screen, non-destructive Camera Raw style editor for the current layer. */
final class CameraRawProDialog {
    interface Listener { void onApply(float[] a,float[] b,float[] c,int[][] curves); }
    private final Context context;
    private final Listener listener;
    private final float[] a=new float[LayerFilterEngine.Type.values().length];
    private final float[] b=new float[a.length],c=new float[a.length];
    private final List<Runnable> resets=new ArrayList<>();
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private Bitmap fastBase,qualityBase,displayedResult;
    private TransformImage preview;
    private TextView status;
    private CurveEditorView curveEditor;
    private int[][] curves=identityCurves();
    private int generation;
    private boolean running,closed,pending,pendingQuality,pixelPreviewEnabled;

    static void show(Context context,Bitmap source,Listener listener){new CameraRawProDialog(context,source,listener).show();}

    private CameraRawProDialog(Context context,Bitmap source,Listener listener){
        this.context=context;this.listener=listener;
        int screenW=context.getResources().getDisplayMetrics().widthPixels,screenH=context.getResources().getDisplayMetrics().heightPixels;
        int fitPreviewMax=Math.max(960,Math.max(screenW-dp(410),screenH-dp(90)));
        fastBase=scaled(source,fitPreviewMax);qualityBase=scaled(source,Math.max(screenW,screenH));
        for(int i=0;i<a.length;i++){LayerFilterEngine.Type t=LayerFilterEngine.Type.values()[i];a[i]=neutralA(t);b[i]=neutralB(t);c[i]=neutralC(t);}
    }

    private void show(){
        Dialog dialog=new Dialog(context);dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout root=new LinearLayout(context);root.setOrientation(LinearLayout.VERTICAL);root.setPadding(dp(16),dp(10),dp(16),dp(12));root.setBackgroundColor(StudioDesign.BG_APP);
        LinearLayout header=row();
        LinearLayout titles=new LinearLayout(context);titles.setOrientation(LinearLayout.VERTICAL);titles.addView(text("调色面板",21,StudioDesign.TEXT_PRIMARY));titles.addView(text("CAMERA RAW · 当前帧 / 当前图层 · 非破坏实时预览",11,StudioDesign.TEXT_SECONDARY));
        header.addView(titles,new LinearLayout.LayoutParams(0,dp(54),1));
        Button resetView=button("复位视图"),resetAll=button("复原参数"),cancel=button("取消"),ok=button("确认应用");
        header.addView(resetView,size(100,42));header.addView(resetAll,size(100,42));header.addView(cancel,size(78,42));header.addView(ok,size(116,42));root.addView(header,new LinearLayout.LayoutParams(-1,dp(60)));
        LinearLayout body=row();preview=new TransformImage(context);preview.setBackgroundColor(0xff090a0e);preview.show(qualityBase);body.addView(preview,new LinearLayout.LayoutParams(0,-1,1));
        ScrollView scroll=new ScrollView(context);LinearLayout controls=new LinearLayout(context);controls.setOrientation(LinearLayout.VERTICAL);controls.setPadding(dp(16),dp(8),dp(12),dp(24));
        status=text("实时预览就绪 · 双指缩放/旋转，单指拖动画面",12,StudioDesign.TEXT_SECONDARY);controls.addView(status,new LinearLayout.LayoutParams(-1,dp(34)));
        addBasic(controls);addColorBalance(controls);addCurves(controls);addEffects(controls);scroll.addView(controls);body.addView(scroll,new LinearLayout.LayoutParams(dp(370),-1));root.addView(body,new LinearLayout.LayoutParams(-1,0,1));
        dialog.setContentView(root);dialog.setOnDismissListener(x->close());
        resetView.setOnClickListener(v->preview.resetTransform());
        resetAll.setOnClickListener(v->{for(Runnable r:resets)r.run();curveEditor.resetAll();curves=curveEditor.snapshot();request(false);});
        cancel.setOnClickListener(v->dialog.dismiss());ok.setOnClickListener(v->{float[] aa=a.clone(),bb=b.clone(),cc=c.clone();int[][] cv=copyCurves(curves);dialog.dismiss();listener.onApply(aa,bb,cc,cv);});
        dialog.show();Window w=dialog.getWindow();if(w!=null){w.setLayout(-1,-1);w.setBackgroundDrawable(new ColorDrawable(StudioDesign.BG_APP));w.setStatusBarColor(StudioDesign.BG_APP);w.setNavigationBarColor(StudioDesign.BG_APP);}
    }

    private void addBasic(LinearLayout p){
        section(p,"基本调整");
        TextView hueLabel=text("色相   0°",13,StudioDesign.TEXT_PRIMARY);HueStrip hue=new HueStrip(context,value->{a[LayerFilterEngine.Type.HUE.ordinal()]=value;hueLabel.setText("色相   "+String.format(Locale.US,"%+d°",Math.round(value*360f-180f)));applyMatrix();});p.addView(hueLabel,new LinearLayout.LayoutParams(-1,dp(28)));p.addView(hue,new LinearLayout.LayoutParams(-1,dp(50)));resets.add(()->hue.setValue(.5f));
        slider(p,"饱和度",LayerFilterEngine.Type.SATURATION,200,100,0,x->x-100,"");
        slider(p,"明度",LayerFilterEngine.Type.BRIGHTNESS,200,100,0,x->x-100,"");
        slider(p,"对比度",LayerFilterEngine.Type.CONTRAST,200,100,0,x->x-100,"");
    }
    private void addColorBalance(LinearLayout p){
        section(p,"色彩平衡");
        addBalanceStrip(p,"青色  ←  红色  →",0,0xff28c8d0,0xffff5560);
        addBalanceStrip(p,"洋红  ←  绿色  →",1,0xffd950c4,0xff4bd27a);
        addBalanceStrip(p,"黄色  ←  蓝色  →",2,0xffffd44c,0xff4b83ff);
    }
    private void addBalanceStrip(LinearLayout parent,String name,int slot,int left,int right){int index=LayerFilterEngine.Type.COLOR_BALANCE.ordinal();TextView label=text(name+"   0",13,StudioDesign.TEXT_PRIMARY);BalanceStrip strip=new BalanceStrip(context,left,right,value->{if(slot==0)a[index]=value;else if(slot==1)b[index]=value;else c[index]=value;label.setText(name+"   "+String.format(Locale.US,"%+d",Math.round((value-.5f)*200)));applyMatrix();});parent.addView(label,new LinearLayout.LayoutParams(-1,dp(27)));parent.addView(strip,new LinearLayout.LayoutParams(-1,dp(48)));resets.add(strip::reset);}
    private void addCurves(LinearLayout p){
        section(p,"点曲线 · 精细模式（拖动位移按 40% 响应）");curveEditor=new CurveEditorView(context);curveEditor.setListener(value->{curves=value;request(true);});curveEditor.setInteractionEndListener(()->request(false));p.addView(curveEditor,new LinearLayout.LayoutParams(-1,dp(250)));
        LinearLayout channels=row();String[] names={"明度","红","绿","蓝"};for(int i=0;i<4;i++){final int at=i;Button q=button(names[i]);q.setOnClickListener(v->curveEditor.setChannel(at));channels.addView(q,new LinearLayout.LayoutParams(0,dp(40),1));}p.addView(channels);
        LinearLayout actions=row();Button delete=button("删除锚点"),reset=button("复原当前曲线");delete.setOnClickListener(v->curveEditor.deleteSelected());reset.setOnClickListener(v->curveEditor.resetCurrent());actions.addView(delete,new LinearLayout.LayoutParams(0,dp(40),1));actions.addView(reset,new LinearLayout.LayoutParams(0,dp(40),1));p.addView(actions);
    }
    private void addEffects(LinearLayout p){
        section(p,"效果与细节");
        slider(p,"杂色",LayerFilterEngine.Type.NOISE,100,0,0,x->x,"");
        slider(p,"颗粒",LayerFilterEngine.Type.GRAIN,100,0,0,x->x,"");
        slider(p,"锐化",LayerFilterEngine.Type.SHARPEN,100,0,0,x->x,"");
        slider(p,"晕影数量",LayerFilterEngine.Type.VIGNETTE,200,100,0,x->x-100,"");
        slider(p,"晕影中点",LayerFilterEngine.Type.VIGNETTE,100,50,1,x->x,"");
        slider(p,"晕影羽化",LayerFilterEngine.Type.VIGNETTE,100,70,2,x->x,"");
        slider(p,"反向",LayerFilterEngine.Type.INVERT,100,0,0,x->x,"");
        slider(p,"色散",LayerFilterEngine.Type.DISPERSION,8,0,0,x->x," px");
    }

    private interface Display {int value(int p);}
    private void slider(LinearLayout parent,String name,LayerFilterEngine.Type type,int max,int initial,int slot,Display display,String suffix){
        int index=type.ordinal();TextView label=text("",13,StudioDesign.TEXT_PRIMARY);SeekBar seek=new SeekBar(context);seek.setMax(max);seek.setProgress(initial);StudioDesign.styleSeekBar(seek);
        Runnable update=()->{float value=seek.getProgress()/(float)Math.max(1,max);if(slot==0)a[index]=value;else if(slot==1)b[index]=value;else c[index]=value;int shown=display.value(seek.getProgress());label.setText(name+"   "+(shown>0?"+":"")+shown+suffix);};
        boolean matrix=LayerFilterEngine.supportsRealtimeMatrix(type);
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onStartTrackingTouch(SeekBar s){}public void onStopTrackingTouch(SeekBar s){if(!matrix)request(false);}public void onProgressChanged(SeekBar s,int x,boolean user){update.run();if(user){if(matrix)applyMatrix();else request(true);}}});update.run();resets.add(()->seek.setProgress(initial));parent.addView(label,new LinearLayout.LayoutParams(-1,dp(27)));parent.addView(seek,new LinearLayout.LayoutParams(-1,dp(38)));
    }

    private void request(boolean fast){
        synchronized(this){generation++;}
        applyMatrix();if(!hasPixelEffects()){pixelPreviewEnabled=false;showPreviewBitmap(qualityBase,null);status.setText("实时预览 · 原始显示分辨率");return;}
        pixelPreviewEnabled=true;
        synchronized(this){pending=true;pendingQuality|=!fast;if(running)return;running=true;}
        runNext();
    }
    private void runNext(){
        final int token;final boolean quality;final float[] aa=a.clone(),bb=b.clone(),cc=c.clone();final int[][] cv=copyCurves(curves);final Bitmap source;
        synchronized(this){token=generation;quality=pendingQuality;pending=false;pendingQuality=false;source=quality?qualityBase:fastBase;}
        status.setText(quality?"正在生成精细预览…":"实时追踪参数…");
        worker.execute(()->{Bitmap result=renderPixels(source,aa,bb,cc,cv);preview.post(()->{if(closed){result.recycle();return;}synchronized(this){if(pixelPreviewEnabled){showPreviewBitmap(result,result);status.setText(quality?"精细预览已更新":"实时预览 · 正在追踪");}else result.recycle();if(pending){runNext();}else running=false;}applyMatrix();});});
    }
    private void applyMatrix(){if(preview==null)return;ColorMatrix all=new ColorMatrix();for(LayerFilterEngine.Type t:LayerFilterEngine.Type.values())if(LayerFilterEngine.supportsRealtimeMatrix(t)&&!neutral(t,a[t.ordinal()],b[t.ordinal()],c[t.ordinal()]))all.postConcat(LayerFilterEngine.previewMatrix(t,a[t.ordinal()],b[t.ordinal()],c[t.ordinal()]));preview.setColorFilter(new ColorMatrixColorFilter(all));preview.invalidate();}
    private boolean hasPixelEffects(){if(!curvesNeutral(curves))return true;for(LayerFilterEngine.Type t:LayerFilterEngine.Type.values())if(!LayerFilterEngine.supportsRealtimeMatrix(t)&&t!=LayerFilterEngine.Type.CURVES&&!neutral(t,a[t.ordinal()],b[t.ordinal()],c[t.ordinal()]))return true;return false;}

    static Bitmap render(Bitmap source,float[] a,float[] b,float[] c,int[][] curves){Bitmap current=source.copy(Bitmap.Config.ARGB_8888,false);for(LayerFilterEngine.Type t:LayerFilterEngine.Type.values()){if(t==LayerFilterEngine.Type.CURVES){if(!curvesNeutral(curves)){Bitmap next=LayerFilterEngine.applyCurves(current,curves);current.recycle();current=next;}continue;}int i=t.ordinal();if(neutral(t,a[i],b[i],c[i]))continue;Bitmap next=LayerFilterEngine.apply(current,t,a[i],b[i],c[i]);current.recycle();current=next;}return current;}
    private static Bitmap renderPixels(Bitmap source,float[] a,float[] b,float[] c,int[][] curves){Bitmap current=source.copy(Bitmap.Config.ARGB_8888,false);for(LayerFilterEngine.Type t:LayerFilterEngine.Type.values()){if(LayerFilterEngine.supportsRealtimeMatrix(t))continue;if(t==LayerFilterEngine.Type.CURVES){if(!curvesNeutral(curves)){Bitmap n=LayerFilterEngine.applyCurves(current,curves);current.recycle();current=n;}continue;}int i=t.ordinal();if(neutral(t,a[i],b[i],c[i]))continue;Bitmap n=LayerFilterEngine.apply(current,t,a[i],b[i],c[i]);current.recycle();current=n;}return current;}
    private void showPreviewBitmap(Bitmap bitmap,Bitmap owned){if(displayedResult!=null&&displayedResult!=owned&&!displayedResult.isRecycled())displayedResult.recycle();displayedResult=owned;preview.show(bitmap);}
    private void close(){closed=true;worker.shutdownNow();if(displayedResult!=null&&!displayedResult.isRecycled())displayedResult.recycle();if(fastBase!=null&&fastBase!=qualityBase&&!fastBase.isRecycled())fastBase.recycle();if(qualityBase!=null&&!qualityBase.isRecycled())qualityBase.recycle();fastBase=null;qualityBase=null;displayedResult=null;}

    private static boolean neutral(LayerFilterEngine.Type t,float a,float b,float c){if(t==LayerFilterEngine.Type.HUE||t==LayerFilterEngine.Type.SATURATION||t==LayerFilterEngine.Type.BRIGHTNESS||t==LayerFilterEngine.Type.CONTRAST)return Math.abs(a-.5f)<.001f;if(t==LayerFilterEngine.Type.COLOR_BALANCE)return Math.abs(a-.5f)<.001f&&Math.abs(b-.5f)<.001f&&Math.abs(c-.5f)<.001f;if(t==LayerFilterEngine.Type.VIGNETTE)return Math.abs(a-.5f)<.001f;return a<.001f;}
    private static float neutralA(LayerFilterEngine.Type t){return t==LayerFilterEngine.Type.HUE||t==LayerFilterEngine.Type.SATURATION||t==LayerFilterEngine.Type.BRIGHTNESS||t==LayerFilterEngine.Type.CONTRAST||t==LayerFilterEngine.Type.COLOR_BALANCE||t==LayerFilterEngine.Type.VIGNETTE?.5f:0f;}
    private static float neutralB(LayerFilterEngine.Type t){return t==LayerFilterEngine.Type.COLOR_BALANCE||t==LayerFilterEngine.Type.VIGNETTE?.5f:0f;}
    private static float neutralC(LayerFilterEngine.Type t){return t==LayerFilterEngine.Type.COLOR_BALANCE?.5f:t==LayerFilterEngine.Type.VIGNETTE?.7f:0f;}
    private static Bitmap scaled(Bitmap source,int max){float s=Math.min(1f,max/(float)Math.max(source.getWidth(),source.getHeight()));int w=Math.max(1,Math.round(source.getWidth()*s)),h=Math.max(1,Math.round(source.getHeight()*s));Bitmap out=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);new Canvas(out).drawBitmap(source,null,new android.graphics.Rect(0,0,w,h),new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG|Paint.DITHER_FLAG));return out;}
    private static int[][] identityCurves(){int[][] x=new int[4][256];for(int c=0;c<4;c++)for(int i=0;i<256;i++)x[c][i]=i;return x;}
    private static int[][] copyCurves(int[][] x){int[][] out=new int[4][256];for(int i=0;i<4;i++)System.arraycopy(x[i],0,out[i],0,256);return out;}
    private static boolean curvesNeutral(int[][] x){for(int c=0;c<4;c++)for(int i=0;i<256;i++)if(x[c][i]!=i)return false;return true;}
    private LinearLayout row(){LinearLayout x=new LinearLayout(context);x.setGravity(Gravity.CENTER_VERTICAL);return x;}
    private void section(LinearLayout p,String value){TextView x=text(value,15,StudioDesign.TEXT_PRIMARY);x.setPadding(0,dp(14),0,dp(5));p.addView(x);}
    private TextView text(String value,int sp,int color){TextView x=new TextView(context);x.setText(value);x.setTextSize(sp);x.setTextColor(color);x.setGravity(Gravity.CENTER_VERTICAL);return x;}
    private Button button(String value){Button x=new Button(context);x.setText(value);x.setTextColor(StudioDesign.TEXT_PRIMARY);x.setTextSize(13);StudioDesign.styleButton(context,x,StudioDesign.ButtonKind.SECONDARY);return x;}
    private LinearLayout.LayoutParams size(int w,int h){LinearLayout.LayoutParams x=new LinearLayout.LayoutParams(dp(w),dp(h));x.setMargins(dp(4),0,0,0);return x;}
    private int dp(int v){return Math.round(v*context.getResources().getDisplayMetrics().density);}

    private static final class TransformImage extends ImageView {
        private final ScaleGestureDetector scale;private final Matrix transform=new Matrix();private float lastX,lastY,lastAngle,currentScale=1f;private boolean rotating,ready;private int bitmapWidth,bitmapHeight;
        TransformImage(Context c){super(c);setScaleType(ScaleType.MATRIX);scale=new ScaleGestureDetector(c,new ScaleGestureDetector.SimpleOnScaleGestureListener(){public boolean onScale(ScaleGestureDetector d){float factor=d.getScaleFactor(),next=Math.max(.5f,Math.min(8f,currentScale*factor));factor=next/currentScale;currentScale=next;transform.postScale(factor,factor,d.getFocusX(),d.getFocusY());setImageMatrix(transform);return true;}});setClickable(true);}
        void show(Bitmap bitmap){
            int oldWidth=bitmapWidth,oldHeight=bitmapHeight;
            bitmapWidth=bitmap==null?0:bitmap.getWidth();bitmapHeight=bitmap==null?0:bitmap.getHeight();
            super.setImageBitmap(bitmap);
            if(ready&&oldWidth>0&&oldHeight>0&&bitmapWidth>0&&bitmapHeight>0){
                // Preserve the exact screen-space view when preview resolution changes.
                transform.preScale(oldWidth/(float)bitmapWidth,oldHeight/(float)bitmapHeight);
                setImageMatrix(transform);
            }else post(this::resetTransform);
        }
        protected void onSizeChanged(int w,int h,int oldw,int oldh){super.onSizeChanged(w,h,oldw,oldh);ready=false;post(this::resetTransform);}
        void resetTransform(){if(getDrawable()==null||getWidth()<1||getHeight()<1)return;float dw=getDrawable().getIntrinsicWidth(),dh=getDrawable().getIntrinsicHeight(),fit=Math.min(getWidth()/dw,getHeight()/dh);transform.reset();transform.postScale(fit,fit);transform.postTranslate((getWidth()-dw*fit)*.5f,(getHeight()-dh*fit)*.5f);currentScale=1f;setImageMatrix(transform);ready=true;}
        public boolean onTouchEvent(MotionEvent e){scale.onTouchEvent(e);int action=e.getActionMasked();if(action==MotionEvent.ACTION_DOWN){lastX=e.getX();lastY=e.getY();rotating=false;return true;}if(action==MotionEvent.ACTION_POINTER_DOWN&&e.getPointerCount()>=2){lastAngle=angle(e);rotating=true;return true;}if(action==MotionEvent.ACTION_POINTER_UP){int keep=e.getActionIndex()==0?1:0;if(keep<e.getPointerCount()){lastX=e.getX(keep);lastY=e.getY(keep);}rotating=false;return true;}if(action==MotionEvent.ACTION_MOVE){if(e.getPointerCount()>=2){float now=angle(e);if(rotating){float cx=(e.getX(0)+e.getX(1))*.5f,cy=(e.getY(0)+e.getY(1))*.5f;transform.postRotate(now-lastAngle,cx,cy);setImageMatrix(transform);}lastAngle=now;rotating=true;}else if(!scale.isInProgress()){float x=e.getX(),y=e.getY();transform.postTranslate(x-lastX,y-lastY);setImageMatrix(transform);lastX=x;lastY=y;}return true;}if(action==MotionEvent.ACTION_UP||action==MotionEvent.ACTION_CANCEL){performClick();rotating=false;return true;}return true;}
        private static float angle(MotionEvent e){return (float)Math.toDegrees(Math.atan2(e.getY(1)-e.getY(0),e.getX(1)-e.getX(0)));}
        public boolean performClick(){super.performClick();return true;}
    }
    private interface HueListener{void changed(float value);}
    private static final class HueStrip extends View{
        private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);private final HueListener listener;private float value=.5f;
        HueStrip(Context c,HueListener l){super(c);listener=l;setLayerType(View.LAYER_TYPE_SOFTWARE,null);}
        void setValue(float v){value=Math.max(0,Math.min(1,v));invalidate();listener.changed(value);}
        protected void onDraw(Canvas canvas){float pad=12,getW=getWidth()-pad*2,top=12,bottom=getHeight()-12;int[] colors={Color.RED,Color.YELLOW,Color.GREEN,Color.CYAN,Color.BLUE,Color.MAGENTA,Color.RED};paint.setShader(new LinearGradient(pad,0,pad+getW,0,colors,null,Shader.TileMode.CLAMP));canvas.drawRoundRect(pad,top,pad+getW,bottom,10,10,paint);paint.setShader(null);float x=pad+value*getW;paint.setStyle(Paint.Style.FILL);paint.setColor(Color.WHITE);canvas.drawCircle(x,(top+bottom)/2,11,paint);paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(3);paint.setColor(0xff20222a);canvas.drawCircle(x,(top+bottom)/2,11,paint);paint.setStyle(Paint.Style.FILL);}
        public boolean onTouchEvent(MotionEvent e){if(e.getActionMasked()==MotionEvent.ACTION_DOWN||e.getActionMasked()==MotionEvent.ACTION_MOVE){setValue((e.getX()-12)/Math.max(1f,getWidth()-24));getParent().requestDisallowInterceptTouchEvent(true);return true;}if(e.getActionMasked()==MotionEvent.ACTION_UP||e.getActionMasked()==MotionEvent.ACTION_CANCEL){getParent().requestDisallowInterceptTouchEvent(false);performClick();return true;}return true;}public boolean performClick(){super.performClick();return true;}
    }
    private interface BalanceValueListener{void changed(float value);}
    private static final class BalanceStrip extends View{
        private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);private final int left,right;private final BalanceValueListener listener;private float value=.5f;
        BalanceStrip(Context c,int left,int right,BalanceValueListener listener){super(c);this.left=left;this.right=right;this.listener=listener;setLayerType(View.LAYER_TYPE_SOFTWARE,null);}
        void reset(){setValue(.5f);}private void setValue(float v){value=Math.max(0,Math.min(1,v));invalidate();listener.changed(value);}
        protected void onDraw(Canvas canvas){float pad=12,w=getWidth()-24,top=11,bottom=getHeight()-11;paint.setShader(new LinearGradient(pad,0,pad+w,0,new int[]{left,0xff777a82,right},null,Shader.TileMode.CLAMP));canvas.drawRoundRect(pad,top,pad+w,bottom,10,10,paint);paint.setShader(null);float x=pad+value*w;paint.setColor(Color.WHITE);canvas.drawCircle(x,(top+bottom)*.5f,10,paint);paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(3);paint.setColor(0xff20222a);canvas.drawCircle(x,(top+bottom)*.5f,10,paint);paint.setStyle(Paint.Style.FILL);}
        public boolean onTouchEvent(MotionEvent e){if(e.getActionMasked()==MotionEvent.ACTION_DOWN||e.getActionMasked()==MotionEvent.ACTION_MOVE){setValue((e.getX()-12)/Math.max(1f,getWidth()-24));getParent().requestDisallowInterceptTouchEvent(true);return true;}if(e.getActionMasked()==MotionEvent.ACTION_UP||e.getActionMasked()==MotionEvent.ACTION_CANCEL){getParent().requestDisallowInterceptTouchEvent(false);performClick();return true;}return true;}public boolean performClick(){super.performClick();return true;}
    }
    private interface BalanceListener{void changed(float x,float y);}
    private static final class BalancePad extends View{
        private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);private final BalanceListener listener;private float x=.5f,y=.5f;
        BalancePad(Context c,BalanceListener l){super(c);listener=l;setLayerType(View.LAYER_TYPE_SOFTWARE,null);}
        void reset(){x=y=.5f;invalidate();listener.changed(x,y);}
        protected void onDraw(Canvas canvas){float m=12,w=getWidth()-m*2,h=getHeight()-m*2;p.setShader(new LinearGradient(m,0,m+w,0,new int[]{0xff25c9cf,0xff808080,0xffff5964},null,Shader.TileMode.CLAMP));canvas.drawRoundRect(m,m,m+w,m+h,14,14,p);p.setShader(new LinearGradient(0,m,0,m+h,new int[]{0xff55d880,0x00808080,0xffd94fc5},null,Shader.TileMode.CLAMP));canvas.drawRoundRect(m,m,m+w,m+h,14,14,p);p.setShader(null);p.setColor(Color.WHITE);canvas.drawCircle(m+x*w,m+y*h,12,p);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(3);p.setColor(0xff17191f);canvas.drawCircle(m+x*w,m+y*h,12,p);p.setStyle(Paint.Style.FILL);}
        public boolean onTouchEvent(MotionEvent e){if(e.getActionMasked()==MotionEvent.ACTION_DOWN||e.getActionMasked()==MotionEvent.ACTION_MOVE){x=Math.max(0,Math.min(1,(e.getX()-12)/Math.max(1f,getWidth()-24)));y=Math.max(0,Math.min(1,(e.getY()-12)/Math.max(1f,getHeight()-24)));invalidate();listener.changed(x,y);getParent().requestDisallowInterceptTouchEvent(true);return true;}if(e.getActionMasked()==MotionEvent.ACTION_UP||e.getActionMasked()==MotionEvent.ACTION_CANCEL){getParent().requestDisallowInterceptTouchEvent(false);performClick();return true;}return true;}public boolean performClick(){super.performClick();return true;}
    }
}
