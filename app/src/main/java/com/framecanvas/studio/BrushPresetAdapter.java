package com.framecanvas.studio;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import android.graphics.drawable.StateListDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.BaseAdapter;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.List;

/** Lightweight brush-library rows with an allocation-free stroke preview. */
public final class BrushPresetAdapter extends BaseAdapter {
    private final Context context;
    private final List<BrushSettings> brushes;

    public BrushPresetAdapter(Context context,List<BrushSettings> brushes) {
        this.context=context;
        this.brushes=brushes;
    }

    @Override public int getCount() { int count=0;for(BrushSettings brush:brushes)if(brush.type!=BrushSettings.Type.ERASER)count++;return count; }
    public int getSourceIndex(int position) { int visible=0;for(int i=0;i<brushes.size();i++)if(brushes.get(i).type!=BrushSettings.Type.ERASER){if(visible++==position)return i;}return 0; }
    public int positionForSourceIndex(int source) { int visible=0;for(int i=0;i<brushes.size();i++)if(brushes.get(i).type!=BrushSettings.Type.ERASER){if(i==source)return visible;visible++;}return 0; }
    @Override public BrushSettings getItem(int position) { return brushes.get(getSourceIndex(position)); }
    @Override public long getItemId(int position) { return getSourceIndex(position); }

    @Override public View getView(int position,View convertView,ViewGroup parent) {
        return bindRow(position,convertView,parent,true);
    }

    @Override public View getDropDownView(int position,View convertView,ViewGroup parent) {
        return bindRow(position,convertView,parent,false);
    }

    private View bindRow(int position,View convertView,ViewGroup parent,boolean compact) {
        ViewHolder holder;
        LinearLayout row;
        if(convertView instanceof LinearLayout && convertView.getTag() instanceof ViewHolder) {
            row=(LinearLayout)convertView;
            holder=(ViewHolder)convertView.getTag();
        } else {
            row=new LinearLayout(context);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(8),dp(4),dp(12),dp(4));
            row.setBackground(rowBackground());

            StrokePreview preview=new StrokePreview(context);
            LinearLayout.LayoutParams previewParams=new LinearLayout.LayoutParams(dp(124),ViewGroup.LayoutParams.MATCH_PARENT);
            previewParams.setMargins(0,0,dp(12),0);
            row.addView(preview,previewParams);

            TextView label=new TextView(context);
            StudioDesign.styleText(label,13,StudioDesign.TEXT_PRIMARY);
            label.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
            label.setGravity(Gravity.CENTER_VERTICAL);
            label.setSingleLine(true);
            label.setEllipsize(android.text.TextUtils.TruncateAt.END);
            row.addView(label,new LinearLayout.LayoutParams(0,ViewGroup.LayoutParams.MATCH_PARENT,1f));

            holder=new ViewHolder(preview,label);
            row.setTag(holder);
        }
        row.setMinimumHeight(dp(compact?44:54));
        BrushSettings brush=getItem(position);
        holder.preview.bind(brush);
        holder.label.setText(brush.presetName);
        holder.label.setContentDescription("画笔："+brush.presetName);
        row.setSelected(parent instanceof AdapterView && ((AdapterView<?>)parent).getSelectedItemPosition()==position);
        return row;
    }

    private StateListDrawable rowBackground() {
        StateListDrawable states=new StateListDrawable();
        states.addState(new int[]{android.R.attr.state_pressed},StudioDesign.shape(context,StudioDesign.SURFACE_4,StudioDesign.RADIUS_SMALL,StudioDesign.BORDER_STRONG,1));
        states.addState(new int[]{android.R.attr.state_selected},StudioDesign.shape(context,StudioDesign.ACCENT_SOFT,StudioDesign.RADIUS_SMALL,StudioDesign.ACCENT,1));
        states.addState(new int[]{},StudioDesign.shape(context,StudioDesign.SURFACE_2,StudioDesign.RADIUS_SMALL,StudioDesign.BORDER,1));
        return states;
    }

    private static final class ViewHolder {
        final StrokePreview preview;
        final TextView label;
        ViewHolder(StrokePreview preview,TextView label){this.preview=preview;this.label=label;}
    }

    /** Paint/Path objects are allocated once with the recycled row, never while binding. */
    private static final class StrokePreview extends View {
        private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint background=new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint border=new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path=new Path();
        private final DashPathEffect paperDash,charcoalDash,bristleDash;
        private final float density;
        private BrushSettings brush;

        StrokePreview(Context context) {
            super(context);
            density=context.getResources().getDisplayMetrics().density;
            paperDash=new DashPathEffect(new float[]{8*density,2*density,3*density,density},0);
            charcoalDash=new DashPathEffect(new float[]{14*density,3*density,5*density,2*density},0);
            bristleDash=new DashPathEffect(new float[]{22*density,2*density},0);
            background.setColor(StudioDesign.SURFACE_3);
            border.setColor(StudioDesign.BORDER);
            border.setStyle(Paint.Style.STROKE);
            border.setStrokeWidth(Math.max(1f,density));
        }

        void bind(BrushSettings value) { brush=value;invalidate(); }

        @Override protected void onDraw(Canvas canvas) {
            float radius=StudioDesign.dp(getContext(),StudioDesign.RADIUS_SMALL);
            canvas.drawRoundRect(0,0,getWidth(),getHeight(),radius,radius,background);
            canvas.drawRoundRect(border.getStrokeWidth()/2f,border.getStrokeWidth()/2f,getWidth()-border.getStrokeWidth()/2f,getHeight()-border.getStrokeWidth()/2f,radius,radius,border);
            if(brush==null)return;
            float left=10*density,right=Math.max(left+1,getWidth()-10*density),mid=getHeight()*.52f;
            paint.setStyle(Paint.Style.STROKE);
            paint.setPathEffect(null);
            paint.setStrokeCap(brush.tipShape==BrushSettings.TipShape.CHISEL?Paint.Cap.SQUARE:Paint.Cap.ROUND);
            paint.setStrokeJoin(Paint.Join.ROUND);
            paint.setStrokeWidth(Math.max(2*density,Math.min(11*density,brush.size*.13f*density)));
            paint.setColor(StudioDesign.TEXT_PRIMARY);
            paint.setAlpha(Math.max(95,Math.round(255*brush.opacity)));
            path.reset();
            path.moveTo(left,mid);
            path.cubicTo(left+(right-left)*.28f,mid-7*density,left+(right-left)*.62f,mid+7*density,right,mid-2*density);
            if(brush.tipShape==BrushSettings.TipShape.AIRBRUSH) {
                float base=paint.getStrokeWidth();
                for(int i=3;i>=0;i--){paint.setStrokeWidth(base*(1f+i*.72f));paint.setAlpha(24+i*18);canvas.drawPath(path,paint);}
                paint.setStrokeWidth(base);
            } else if(brush.grainKind==BrushSettings.GrainKind.BRISTLE) {
                float base=Math.max(1f,paint.getStrokeWidth()*.15f);paint.setPathEffect(bristleDash);
                for(int i=-3;i<=3;i++){paint.setStrokeWidth(base*(i%2==0?1.3f:.7f));paint.setAlpha(105+Math.abs(i)*15);canvas.save();canvas.translate(0,i*1.35f*density);canvas.drawPath(path,paint);canvas.restore();}
            } else if(brush.grainKind==BrushSettings.GrainKind.CHARCOAL) {
                paint.setPathEffect(charcoalDash);paint.setAlpha(185);canvas.drawPath(path,paint);paint.setStrokeWidth(Math.max(1f,paint.getStrokeWidth()*.38f));paint.setAlpha(115);canvas.save();canvas.translate(0,3*density);canvas.drawPath(path,paint);canvas.restore();
            } else if(brush.grainKind==BrushSettings.GrainKind.PAPER) {
                paint.setPathEffect(paperDash);paint.setAlpha(175);canvas.drawPath(path,paint);paint.setStrokeWidth(Math.max(1f,paint.getStrokeWidth()*.32f));paint.setAlpha(90);paint.setPathEffect(null);canvas.drawPath(path,paint);
            } else {
                canvas.drawPath(path,paint);
            }
            paint.setPathEffect(null);
        }
    }

    private int dp(float value) { return StudioDesign.dp(context,value); }
}
