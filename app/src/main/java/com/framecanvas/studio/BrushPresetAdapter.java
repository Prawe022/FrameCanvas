package com.framecanvas.studio;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.DashPathEffect;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.List;

/** Brush-library rows with a live stroke preview, similar to desktop/tablet paint apps. */
public final class BrushPresetAdapter extends BaseAdapter {
    private final Context context;
    private final List<BrushSettings> brushes;

    public BrushPresetAdapter(Context context, List<BrushSettings> brushes) {
        this.context = context;
        this.brushes = brushes;
    }

    @Override public int getCount() { int count=0; for(BrushSettings b:brushes) if(b.type!=BrushSettings.Type.ERASER) count++; return count; }
    public int getSourceIndex(int position) { int visible=0; for(int i=0;i<brushes.size();i++) if(brushes.get(i).type!=BrushSettings.Type.ERASER){if(visible++==position)return i;} return 0; }
    public int positionForSourceIndex(int source) { int visible=0; for(int i=0;i<brushes.size();i++) if(brushes.get(i).type!=BrushSettings.Type.ERASER){if(i==source)return visible;visible++;} return 0; }
    @Override public BrushSettings getItem(int position) { return brushes.get(getSourceIndex(position)); }
    @Override public long getItemId(int position) { return getSourceIndex(position); }

    @Override public View getView(int position, View convertView, ViewGroup parent) {
        TextView label = convertView instanceof TextView ? (TextView) convertView : new TextView(context);
        label.setText(getItem(position).presetName);
        label.setTextColor(Color.WHITE);
        label.setTextSize(15);
        label.setGravity(Gravity.CENTER_VERTICAL);
        label.setPadding(dp(12), 0, dp(8), 0);
        return label;
    }

    @Override public View getDropDownView(int position, View convertView, ViewGroup parent) {
        BrushRowView row = convertView instanceof BrushRowView ? (BrushRowView) convertView : new BrushRowView(context);
        row.bind(getItem(position)); return row;
    }

    /** Allocation-free row: no Bitmap and no brush-engine work while scrolling. */
    private static final class BrushRowView extends View {
        private static final DashPathEffect PAPER_DASH=new DashPathEffect(new float[]{8,2,3,1},0),CHARCOAL_DASH=new DashPathEffect(new float[]{14,3,5,2},0),BRISTLE_DASH=new DashPathEffect(new float[]{22,2},0);
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path(); private BrushSettings brush; private final float density;
        BrushRowView(Context context) { super(context); density=context.getResources().getDisplayMetrics().density; setMinimumHeight(Math.round(62*density)); }
        void bind(BrushSettings value) { brush=value; invalidate(); }
        @Override protected void onDraw(Canvas c) {
            c.drawColor(Color.rgb(55,58,68)); if(brush==null)return;
            float left=10*density,right=Math.min(getWidth()*.58f,170*density),mid=getHeight()*.52f;
            paint.setStyle(Paint.Style.STROKE);paint.setPathEffect(null);paint.setStrokeCap(brush.tipShape==BrushSettings.TipShape.CHISEL?Paint.Cap.SQUARE:Paint.Cap.ROUND); paint.setStrokeJoin(Paint.Join.ROUND);
            paint.setStrokeWidth(Math.max(2*density,Math.min(13*density,brush.size*.16f*density))); paint.setColor(brush.type==BrushSettings.Type.ERASER?Color.rgb(190,194,205):Color.WHITE); paint.setAlpha(Math.max(90,Math.round(255*brush.opacity)));
            path.reset(); path.moveTo(left,mid); path.cubicTo(left+(right-left)*.28f,mid-10*density,left+(right-left)*.62f,mid+10*density,right,mid-2*density);
            if(brush.tipShape==BrushSettings.TipShape.AIRBRUSH){float base=paint.getStrokeWidth();for(int i=3;i>=0;i--){paint.setStrokeWidth(base*(1f+i*.85f));paint.setAlpha(28+i*18);c.drawPath(path,paint);}paint.setStrokeWidth(base);}
            else if(brush.grainKind==BrushSettings.GrainKind.BRISTLE){float base=Math.max(1f,paint.getStrokeWidth()*.15f);paint.setPathEffect(BRISTLE_DASH);for(int i=-3;i<=3;i++){paint.setStrokeWidth(base*(i%2==0?1.3f:.7f));paint.setAlpha(105+Math.abs(i)*15);c.save();c.translate(0,i*1.45f*density);c.drawPath(path,paint);c.restore();}}
            else if(brush.grainKind==BrushSettings.GrainKind.CHARCOAL){paint.setPathEffect(CHARCOAL_DASH);paint.setAlpha(185);c.drawPath(path,paint);paint.setStrokeWidth(Math.max(1f,paint.getStrokeWidth()*.38f));paint.setAlpha(120);c.save();c.translate(0,3*density);c.drawPath(path,paint);c.restore();}
            else if(brush.grainKind==BrushSettings.GrainKind.PAPER){paint.setPathEffect(PAPER_DASH);paint.setAlpha(175);c.drawPath(path,paint);paint.setStrokeWidth(Math.max(1f,paint.getStrokeWidth()*.32f));paint.setAlpha(95);paint.setPathEffect(null);c.drawPath(path,paint);}
            else c.drawPath(path,paint);
            paint.setPathEffect(null);
            paint.setStyle(Paint.Style.FILL); paint.setAlpha(255); paint.setTextSize(14*density); paint.setColor(Color.WHITE); c.drawText(brush.presetName,right+14*density,mid+5*density,paint);
        }
    }

    private int dp(int value) { return Math.round(value * context.getResources().getDisplayMetrics().density); }
}
