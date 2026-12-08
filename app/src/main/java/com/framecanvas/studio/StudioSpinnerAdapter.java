package com.framecanvas.studio;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.TextView;

/** Dark studio spinner rows shared by every inspector and import dialog. */
public final class StudioSpinnerAdapter extends ArrayAdapter<String> {
    private static final Typeface REGULAR=Typeface.create("sans-serif",Typeface.NORMAL);
    private static final Typeface MEDIUM=Typeface.create("sans-serif-medium",Typeface.NORMAL);
    public StudioSpinnerAdapter(Context context,String[] values){super(context,android.R.layout.simple_spinner_item,values);}
    @Override public View getView(int position,View convertView,ViewGroup parent){return row(position,convertView,false);}
    @Override public View getDropDownView(int position,View convertView,ViewGroup parent){return row(position,convertView,true);}
    private View row(int position,View convertView,boolean dropdown){
        TextView text=convertView instanceof TextView?(TextView)convertView:new TextView(getContext());
        text.setText(getItem(position));text.setTextColor(StudioDesign.TEXT_PRIMARY);text.setTextSize(13);
        text.setTypeface(dropdown?REGULAR:MEDIUM);text.setGravity(Gravity.CENTER_VERTICAL);
        text.setSingleLine(true);text.setEllipsize(TextUtils.TruncateAt.END);text.setEnabled(isEnabled(position));
        text.setPadding(StudioDesign.dp(getContext(),12),0,StudioDesign.dp(getContext(),12),0);
        text.setMinHeight(StudioDesign.dp(getContext(),44));
        if(dropdown){
            text.setBackground(StudioDesign.selectableRowBackground(getContext()));
            text.setCompoundDrawablesRelative(null,null,null,null);
        }else{
            text.setBackgroundColor(android.graphics.Color.TRANSPARENT);
            Drawable chevron=new StudioIconDrawable(getContext(),StudioIconDrawable.Icon.DOWN,StudioDesign.buttonTextColors(StudioDesign.ButtonKind.SECONDARY),14);
            text.setCompoundDrawablesRelativeWithIntrinsicBounds(null,null,chevron,null);
            text.setCompoundDrawablePadding(StudioDesign.dp(getContext(),8));
        }
        return text;
    }
}
