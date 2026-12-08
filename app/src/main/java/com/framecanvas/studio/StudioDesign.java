package com.framecanvas.studio;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.graphics.drawable.StateListDrawable;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.TouchDelegate;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.SeekBar;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.ToggleButton;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.WeakHashMap;

/** Shared 2026 studio design tokens and reusable component styling. */
public final class StudioDesign {
    private StudioDesign() { }

    // Neutral surfaces
    public static final int BG_APP = Color.rgb(16,18,23);
    public static final int BG_CANVAS = Color.rgb(21,24,30);
    public static final int SURFACE_1 = Color.rgb(24,27,34);
    public static final int SURFACE_2 = Color.rgb(30,34,43);
    public static final int SURFACE_3 = Color.rgb(38,43,54);
    public static final int SURFACE_4 = Color.rgb(47,53,66);
    public static final int BORDER = Color.rgb(52,58,71);
    public static final int BORDER_STRONG = Color.rgb(67,74,90);

    // Content and semantic colors
    public static final int TEXT_PRIMARY = Color.rgb(241,243,247);
    public static final int TEXT_SECONDARY = Color.rgb(170,177,190);
    public static final int TEXT_TERTIARY = Color.rgb(113,122,138);
    public static final int ACCENT = Color.rgb(112,132,229);
    public static final int ACCENT_HOVER = Color.rgb(126,145,238);
    public static final int ACCENT_PRESSED = Color.rgb(93,111,204);
    public static final int ACCENT_SOFT = Color.rgb(41,47,70);
    public static final int SUCCESS = Color.rgb(103,179,133);
    public static final int SUCCESS_SOFT = Color.rgb(32,55,46);
    public static final int WARNING = Color.rgb(204,157,87);
    public static final int WARNING_SOFT = Color.rgb(61,49,32);
    public static final int DANGER = Color.rgb(205,105,116);
    public static final int DANGER_SOFT = Color.rgb(62,39,45);

    // 8pt spacing system with 4pt half-step
    public static final int SPACE_0_5 = 4;
    public static final int SPACE_1 = 8;
    public static final int SPACE_1_5 = 12;
    public static final int SPACE_2 = 16;
    public static final int SPACE_3 = 24;
    public static final int SPACE_4 = 32;

    public static final int RADIUS_SMALL = 7;
    public static final int RADIUS_CONTROL = 10;
    public static final int RADIUS_PANEL = 14;
    public static final int RADIUS_DIALOG = 16;
    public static final int HEIGHT_COMPACT = 32;
    public static final int HEIGHT_CONTROL = 44;
    public static final int HEIGHT_LARGE = 48;
    public static final int TOP_BAR_HEIGHT = 60;
    public static final int ANIMATION_FAST = 160;
    public static final int ANIMATION_NORMAL = 220;
    public static final int TYPE_PAGE_TITLE = 20;
    public static final int TYPE_SECTION = 15;
    public static final int TYPE_BODY = 14;
    public static final int TYPE_LABEL = 12;
    public static final int TYPE_CAPTION = 11;
    public static final int ICON_STANDARD = 20;
    public static final int TOUCH_TARGET = 44;
    public static final int ELEVATION_POPUP = 6;
    public static final int ELEVATION_DIALOG = 10;
    public static final android.view.animation.Interpolator EASE_OUT = new android.view.animation.PathInterpolator(.2f,0f,0f,1f);

    public enum ButtonKind { PRIMARY, SECONDARY, TERTIARY, DANGER }

    public static int dp(Context context, float value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }

    public static GradientDrawable shape(Context context,int fill,int radiusDp) {
        return shape(context,fill,radiusDp,Color.TRANSPARENT,0);
    }

    public static GradientDrawable shape(Context context,int fill,int radiusDp,int stroke,int strokeDp) {
        GradientDrawable drawable=new GradientDrawable();
        drawable.setColor(fill);
        drawable.setCornerRadius(dp(context,radiusDp));
        if(strokeDp>0)drawable.setStroke(dp(context,strokeDp),stroke);
        return drawable;
    }

    public static Drawable surface(Context context,int level,boolean border) {
        int color=level<=1?SURFACE_1:level==2?SURFACE_2:SURFACE_3;
        return shape(context,color,0,border?BORDER:Color.TRANSPARENT,border?1:0);
    }

    public static void styleButton(Button button,ButtonKind kind,boolean selected) {
        button.setAllCaps(false);
        button.setMinHeight(0);button.setMinimumHeight(0);button.setMinWidth(0);button.setMinimumWidth(0);
        button.setGravity(Gravity.CENTER);
        button.setIncludeFontPadding(false);
        button.setTextSize(12);
        button.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
        button.setLetterSpacing(.01f);
        button.setPadding(dp(button.getContext(),12),0,dp(button.getContext(),12),0);
        button.setElevation(0);button.setTranslationZ(0);button.setStateListAnimator(null);
        button.setSelected(selected);
        button.setBackground(buttonBackground(button.getContext(),kind));
        ColorStateList colors=buttonTextColors(kind);
        button.setTextColor(colors);
        for(Drawable drawable:button.getCompoundDrawables())if(drawable instanceof StudioIconDrawable)((StudioIconDrawable)drawable).setColors(colors);
        installPressFeedback(button);
    }
    public static void styleButton(android.content.Context ignored,Button button,ButtonKind kind){styleButton(button,kind,false);}

    private static Drawable buttonBackground(Context context,ButtonKind kind) {
        int normal,hover,pressed,selected,selectedBorder;
        switch(kind){
            case PRIMARY: normal=ACCENT;hover=ACCENT_HOVER;pressed=ACCENT_PRESSED;selected=ACCENT;selectedBorder=ACCENT;break;
            case DANGER: normal=Color.TRANSPARENT;hover=DANGER_SOFT;pressed=Color.rgb(76,43,50);selected=DANGER_SOFT;selectedBorder=DANGER;break;
            case TERTIARY: normal=SURFACE_1;hover=SURFACE_2;pressed=SURFACE_3;selected=ACCENT_SOFT;selectedBorder=Color.argb(175,Color.red(ACCENT),Color.green(ACCENT),Color.blue(ACCENT));break;
            default: normal=SURFACE_3;hover=SURFACE_4;pressed=Color.rgb(55,61,75);selected=ACCENT_SOFT;selectedBorder=Color.argb(175,Color.red(ACCENT),Color.green(ACCENT),Color.blue(ACCENT));
        }
        StateListDrawable list=new StateListDrawable();
        list.addState(new int[]{-android.R.attr.state_enabled},shape(context,SURFACE_1,RADIUS_CONTROL,BORDER,1));
        list.addState(new int[]{android.R.attr.state_pressed},shape(context,pressed,RADIUS_CONTROL,kind==ButtonKind.PRIMARY?pressed:BORDER_STRONG,1));
        list.addState(new int[]{android.R.attr.state_selected},shape(context,selected,RADIUS_CONTROL,selectedBorder,1));
        list.addState(new int[]{android.R.attr.state_focused},shape(context,hover,RADIUS_CONTROL,BORDER_STRONG,1));
        list.addState(new int[]{android.R.attr.state_hovered},shape(context,hover,RADIUS_CONTROL,kind==ButtonKind.TERTIARY?Color.TRANSPARENT:BORDER_STRONG,kind==ButtonKind.TERTIARY?0:1));
        list.addState(new int[]{},shape(context,normal,RADIUS_CONTROL,kind==ButtonKind.PRIMARY?ACCENT_PRESSED:BORDER,1));
        return ripple(context,list,RADIUS_CONTROL,kind==ButtonKind.PRIMARY?Color.argb(42,255,255,255):Color.argb(30,205,212,255));
    }

    public static ColorStateList buttonTextColors(ButtonKind kind) {
        int normal=kind==ButtonKind.PRIMARY?Color.WHITE:kind==ButtonKind.DANGER?DANGER:TEXT_PRIMARY;
        int selected=kind==ButtonKind.PRIMARY?Color.WHITE:kind==ButtonKind.DANGER?DANGER:Color.rgb(205,212,255);
        return new ColorStateList(
                new int[][]{{-android.R.attr.state_enabled},{android.R.attr.state_pressed},{android.R.attr.state_selected},{android.R.attr.state_focused},{}},
                new int[]{TEXT_TERTIARY,kind==ButtonKind.DANGER?DANGER:TEXT_PRIMARY,selected,TEXT_PRIMARY,normal});
    }

    public static void styleToggle(ToggleButton toggle) {
        toggle.setAllCaps(false);toggle.setTextSize(12);toggle.setGravity(Gravity.CENTER);
        toggle.setIncludeFontPadding(false);toggle.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
        toggle.setPadding(dp(toggle.getContext(),12),0,dp(toggle.getContext(),12),0);
        toggle.setMinHeight(0);toggle.setMinimumHeight(0);toggle.setMinWidth(0);toggle.setMinimumWidth(0);
        toggle.setStateListAnimator(null);toggle.setElevation(0);
        StateListDrawable background=new StateListDrawable();
        background.addState(new int[]{-android.R.attr.state_enabled},shape(toggle.getContext(),SURFACE_1,RADIUS_CONTROL,BORDER,1));
        background.addState(new int[]{android.R.attr.state_pressed},shape(toggle.getContext(),SURFACE_4,RADIUS_CONTROL,BORDER_STRONG,1));
        background.addState(new int[]{android.R.attr.state_checked},shape(toggle.getContext(),ACCENT_SOFT,RADIUS_CONTROL,ACCENT,1));
        background.addState(new int[]{android.R.attr.state_focused},shape(toggle.getContext(),SURFACE_4,RADIUS_CONTROL,BORDER_STRONG,1));
        background.addState(new int[]{},shape(toggle.getContext(),SURFACE_3,RADIUS_CONTROL,BORDER,1));
        toggle.setBackground(ripple(toggle.getContext(),background,RADIUS_CONTROL,Color.argb(30,205,212,255)));
        toggle.setTextColor(new ColorStateList(new int[][]{{-android.R.attr.state_enabled},{android.R.attr.state_pressed},{android.R.attr.state_checked},{}},new int[]{TEXT_TERTIARY,TEXT_PRIMARY,Color.rgb(211,217,255),TEXT_SECONDARY}));
        installPressFeedback(toggle);
    }

    public static void styleSeekBar(SeekBar bar) {
        int[][] states={{-android.R.attr.state_enabled},{}};
        bar.setProgressTintList(new ColorStateList(states,new int[]{TEXT_TERTIARY,ACCENT}));
        bar.setThumbTintList(new ColorStateList(states,new int[]{TEXT_TERTIARY,ACCENT_HOVER}));
        bar.setProgressBackgroundTintList(new ColorStateList(states,new int[]{SURFACE_3,SURFACE_4}));
        bar.setSplitTrack(false);
        bar.setMinimumHeight(dp(bar.getContext(),HEIGHT_COMPACT));
        bar.setPadding(0,0,0,0);
    }

    public static void styleSpinner(Spinner spinner) {
        spinner.setBackground(buttonBackground(spinner.getContext(),ButtonKind.SECONDARY));
        spinner.setPopupBackgroundDrawable(shape(spinner.getContext(),SURFACE_2,RADIUS_CONTROL,BORDER,1));
        spinner.setPadding(dp(spinner.getContext(),12),0,dp(spinner.getContext(),8),0);
        spinner.setMinimumHeight(dp(spinner.getContext(),HEIGHT_LARGE));
        spinner.setElevation(0);spinner.setFocusable(true);spinner.setClickable(true);
        spinner.setTooltipText("展开选项");
    }

    public static Drawable selectableRowBackground(Context context) {
        StateListDrawable list=new StateListDrawable();
        list.addState(new int[]{-android.R.attr.state_enabled},shape(context,SURFACE_1,0));
        list.addState(new int[]{android.R.attr.state_pressed},shape(context,ACCENT_SOFT,0));
        list.addState(new int[]{android.R.attr.state_selected},shape(context,ACCENT_SOFT,0));
        list.addState(new int[]{android.R.attr.state_hovered},shape(context,SURFACE_3,0));
        list.addState(new int[]{},shape(context,SURFACE_2,0));
        return ripple(context,list,0,Color.argb(26,205,212,255));
    }

    public static void styleInput(EditText input) {
        input.setTextColor(TEXT_PRIMARY);input.setHintTextColor(TEXT_TERTIARY);input.setTextSize(13);
        input.setPadding(dp(input.getContext(),12),0,dp(input.getContext(),12),0);
        StateListDrawable background=new StateListDrawable();
        background.addState(new int[]{-android.R.attr.state_enabled},shape(input.getContext(),SURFACE_1,RADIUS_CONTROL,BORDER,1));
        background.addState(new int[]{android.R.attr.state_focused},shape(input.getContext(),SURFACE_2,RADIUS_CONTROL,ACCENT,1));
        background.addState(new int[]{},shape(input.getContext(),SURFACE_2,RADIUS_CONTROL,BORDER,1));
        input.setBackground(background);input.setHighlightColor(Color.argb(90,Color.red(ACCENT),Color.green(ACCENT),Color.blue(ACCENT)));
        input.setMinimumHeight(dp(input.getContext(),HEIGHT_LARGE));
    }

    public static void styleText(TextView view,int sizeSp,int color) {
        view.setTextSize(sizeSp);view.setTextColor(color);view.setIncludeFontPadding(false);
        view.setTypeface(Typeface.create("sans-serif",Typeface.NORMAL));view.setLetterSpacing(sizeSp<=11?.015f:.005f);
    }

    public static void styleSectionTitle(TextView view) {
        view.setTextSize(15);view.setTextColor(TEXT_PRIMARY);view.setIncludeFontPadding(false);
        view.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));view.setLetterSpacing(.01f);
    }

    public static void installPressFeedback(View view) {
        view.setOnTouchListener((v,event)->{
            if(!v.isEnabled())return false;
            int action=event.getActionMasked();
            if(action==MotionEvent.ACTION_DOWN)v.animate().scaleX(.98f).scaleY(.98f).alpha(.94f).setInterpolator(EASE_OUT).setDuration(ANIMATION_FAST/2).start();
            else if(action==MotionEvent.ACTION_UP||action==MotionEvent.ACTION_CANCEL)v.animate().scaleX(1f).scaleY(1f).alpha(1f).setInterpolator(EASE_OUT).setDuration(ANIMATION_NORMAL).start();
            return false;
        });
        expandTouchTarget(view,TOUCH_TARGET);
    }

    private static final WeakHashMap<ViewGroup,TouchDelegateGroup> TOUCH_GROUPS=new WeakHashMap<>();
    /** Keeps compact visuals while guaranteeing a tablet-friendly hit target. */
    public static void expandTouchTarget(View view,int minimumDp){
        view.post(()->{
            if(!(view.getParent() instanceof ViewGroup)||view.getWidth()<=0||view.getHeight()<=0)return;
            ViewGroup parent=(ViewGroup)view.getParent();int minimum=dp(view.getContext(),minimumDp);
            Rect bounds=new Rect();view.getHitRect(bounds);
            int growX=Math.max(0,(minimum-bounds.width()+1)/2),growY=Math.max(0,(minimum-bounds.height()+1)/2);
            bounds.inset(-growX,-growY);
            TouchDelegateGroup group=TOUCH_GROUPS.get(parent);
            if(group==null){group=new TouchDelegateGroup(parent);TOUCH_GROUPS.put(parent,group);parent.setTouchDelegate(group);}
            group.put(view,new TouchDelegate(bounds,view));
        });
    }

    private static final class TouchDelegateGroup extends TouchDelegate{
        private final Map<View,TouchDelegate> delegates=new LinkedHashMap<>();
        TouchDelegateGroup(View source){super(new Rect(),source);}
        void put(View child,TouchDelegate delegate){delegates.put(child,delegate);}
        @Override public boolean onTouchEvent(MotionEvent event){for(TouchDelegate delegate:delegates.values())if(delegate.onTouchEvent(event))return true;return false;}
    }

    private static Drawable ripple(Context context,Drawable content,int radiusDp,int color) {
        GradientDrawable mask=shape(context,Color.WHITE,radiusDp);
        return new RippleDrawable(ColorStateList.valueOf(color),content,mask);
    }
}
