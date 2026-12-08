package com.framecanvas.studio;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.util.Base64;

import org.json.JSONObject;
import org.json.JSONArray;

import java.io.InputStream;
import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Independent, in-memory brush presets backed by the bundled CC0 MyPaint set. */
public final class BrushLibrary {
    private static final List<String> CURATED=Arrays.asList("pen.myb","dry_brush.myb","pencil.myb","charcoal.myb","calligraphy.myb","marker_fat.myb","marker_small.myb","brush.myb","rounded.myb","blur.myb","pointy_ink.myb");
    private final List<BrushSettings> presets = new ArrayList<>();
    private final List<BrushSettings> customPresets = new ArrayList<>();
    private final Map<String, BrushSettings> defaults = new HashMap<>();
    private final SharedPreferences preferences;
    private int selected;
    private int lastDrawing;
    private int eraser = -1;

    public BrushLibrary(Context context) {
        preferences = context.getSharedPreferences("brush_settings", Context.MODE_PRIVATE);
        loadBundled(context);
        loadCustom();
        if (presets.isEmpty()) addFallbacks();
        for (BrushSettings brush : presets) defaults.put(brush.presetName, brush.copyValues());
        for (BrushSettings brush : presets) restore(brush);
        for (int i = 0; i < presets.size(); i++) {
            if (presets.get(i).type == BrushSettings.Type.ERASER) {
                eraser = i; presets.get(i).scatter = 0f; presets.get(i).sizeJitter = 0f; presets.get(i).pressureSize = 0f;
            }
        }
        selected = Math.max(0, find("工作室墨线"));
        lastDrawing = selected;
        ActiveBrushState.get().capture(current());
    }

    public List<BrushSettings> presets() { return presets; }
    public BrushSettings current() { return presets.get(selected); }
    public int selectedIndex() { return selected; }

    public void select(int index) {
        if (index < 0 || index >= presets.size() || index == selected) return;
        save(current());
        ActiveBrushState.get().capture(current());
        selected = index;
        ActiveBrushState.get().apply(current());
        if (current().type != BrushSettings.Type.ERASER) lastDrawing = selected;
    }

    public void selectDrawing() { select(lastDrawing); }
    public void selectEraser() {
        if (eraser < 0) {
            BrushSettings value = new BrushSettings();
            value.presetName = "橡皮擦";
            value.type = BrushSettings.Type.ERASER;
            value.size = 42f;
            value.hardness = 0.92f;
            value.flow = 1f;
            value.opacity = 1f;
            value.pressureSize = 0f;
            eraser = presets.size();
            presets.add(value);
        }
        select(eraser);
    }

    public void addAndSelect(BrushSettings value) {
        save(current());
        ActiveBrushState.get().capture(current()); ActiveBrushState.get().apply(value);
        presets.add(value);
        selected = presets.size() - 1;
        if (value.type == BrushSettings.Type.ERASER) eraser = selected;
        else lastDrawing = selected;
    }

    public List<BrushSettings> customPresets(){return new ArrayList<>(customPresets);}
    public String nextCustomName(){int n=1;while(find("画笔"+n)>0)n++;return "画笔"+n;}
    public void addCustom(BrushSettings value){customPresets.add(value);addAndSelect(value);defaults.put(value.presetName,value.copyValues());persistCustom();}
    public boolean deleteCustom(String name){for(int i=0;i<customPresets.size();i++)if(name.equals(customPresets.get(i).presetName)){BrushSettings b=customPresets.remove(i);int at=presets.indexOf(b);if(at>=0){presets.remove(at);if(selected>=presets.size())selected=Math.max(0,presets.size()-1);else if(selected>at)selected--;lastDrawing=selected;}persistCustom();return true;}return false;}
    public boolean deleteCustom(BrushSettings target){int customIndex=customPresets.indexOf(target);if(customIndex<0)return false;customPresets.remove(customIndex);int at=presets.indexOf(target);if(at>=0){presets.remove(at);if(selected==at)selected=Math.max(0,Math.min(lastDrawing,presets.size()-1));else if(selected>at)selected--;lastDrawing=Math.max(0,Math.min(lastDrawing>at?lastDrawing-1:lastDrawing,presets.size()-1));}target.clearImportedTip();persistCustom();return true;}
    public boolean renameCustom(String oldName,String newName){if(newName==null||newName.trim().isEmpty()||(!oldName.equals(newName)&&find(newName)>0))return false;for(BrushSettings b:customPresets)if(oldName.equals(b.presetName)){defaults.remove(oldName);b.presetName=newName.trim();defaults.put(b.presetName,b.copyValues());persistCustom();return true;}return false;}

    private void loadCustom(){try{JSONArray a=new JSONArray(preferences.getString("custom_brushes","[]"));for(int i=0;i<a.length();i++){JSONObject o=a.getJSONObject(i);BrushSettings b=new BrushSettings();b.presetName=o.optString("name","画笔"+(i+1));b.size=(float)o.optDouble("size",18);b.hardness=(float)o.optDouble("hardness",.88);b.flow=(float)o.optDouble("flow",.82);b.opacity=(float)o.optDouble("opacity",1);b.spacing=(float)o.optDouble("spacing",.12);b.smoothing=(float)o.optDouble("smoothing",.25);b.scatter=(float)o.optDouble("scatter",0);b.sizeJitter=(float)o.optDouble("sizeJitter",0);b.rotationJitter=(float)o.optDouble("rotationJitter",0);b.pressureSize=(float)o.optDouble("pressureSize",.65);b.pressureOpacity=(float)o.optDouble("pressureOpacity",.25);b.grainStrength=(float)o.optDouble("grainStrength",0);b.grainScale=(float)o.optDouble("grainScale",1);b.roundness=(float)o.optDouble("roundness",1);b.color=o.optInt("color",b.color);try{b.type=BrushSettings.Type.valueOf(o.optString("type","INKING"));}catch(Exception ignored){}try{b.tipShape=BrushSettings.TipShape.valueOf(o.optString("tip","ROUND"));}catch(Exception ignored){}try{b.grainKind=BrushSettings.GrainKind.valueOf(o.optString("grain","NONE"));}catch(Exception ignored){}b.grainMode=BrushSettings.GrainMode.TEXTURIZED;b.importedTip=decodeTip(o.optString("tipPng",""));customPresets.add(b);presets.add(b);}}catch(Exception ignored){}}
    private void persistCustom(){JSONArray a=new JSONArray();try{for(BrushSettings b:customPresets){JSONObject o=new JSONObject();o.put("name",b.presetName);o.put("size",b.size);o.put("hardness",b.hardness);o.put("flow",b.flow);o.put("opacity",b.opacity);o.put("spacing",b.spacing);o.put("smoothing",b.smoothing);o.put("scatter",b.scatter);o.put("sizeJitter",b.sizeJitter);o.put("rotationJitter",b.rotationJitter);o.put("pressureSize",b.pressureSize);o.put("pressureOpacity",b.pressureOpacity);o.put("grainStrength",b.grainStrength);o.put("grainScale",b.grainScale);o.put("roundness",b.roundness);o.put("color",b.color);o.put("type",b.type.name());o.put("tip",b.tipShape.name());o.put("grain",b.grainKind.name());o.put("tipPng",encodeTip(b.importedTip));a.put(o);}}catch(Exception ignored){}preferences.edit().putString("custom_brushes",a.toString()).apply();}
    private static String encodeTip(Bitmap b){if(b==null||b.isRecycled())return "";ByteArrayOutputStream out=new ByteArrayOutputStream();b.compress(Bitmap.CompressFormat.PNG,100,out);return Base64.encodeToString(out.toByteArray(),Base64.NO_WRAP);}
    private static Bitmap decodeTip(String s){try{if(s==null||s.isEmpty())return null;byte[] raw=Base64.decode(s,Base64.DEFAULT);return BitmapFactory.decodeByteArray(raw,0,raw.length);}catch(Exception e){return null;}}

    public void saveCurrent() { save(current()); }

    public String exportProjectState() {
        JSONArray array=new JSONArray();
        try { for(BrushSettings brush:presets){JSONObject value=new JSONObject();value.put("name",brush.presetName);writeValues(value,brush);array.put(value);}JSONObject root=new JSONObject();root.put("brushes",array);root.put("selected",current().presetName);return root.toString(); }
        catch(Exception ignored){return "";}
    }

    public void importProjectState(String encoded) {
        resetProjectState();
        if(encoded==null||encoded.isEmpty())return;
        try { JSONObject root=new JSONObject(encoded);JSONArray array=root.optJSONArray("brushes");if(array!=null)for(int i=0;i<array.length();i++){JSONObject value=array.getJSONObject(i);int at=find(value.optString("name",""));if(at>=0&&at<presets.size())readValues(value,presets.get(at));}int at=find(root.optString("selected",""));selected=Math.max(0,Math.min(at,presets.size()-1));if(current().type!=BrushSettings.Type.ERASER)lastDrawing=selected;ActiveBrushState.get().capture(current()); }
        catch(Exception ignored){}
    }

    public void resetProjectState() {
        for(BrushSettings brush:presets){BrushSettings original=defaults.get(brush.presetName);if(original!=null)brush.copyValuesFrom(original);}
        selected=Math.max(0,find("硬圆画笔"));lastDrawing=selected;ActiveBrushState.get().capture(current());
    }

    private static void writeValues(JSONObject value,BrushSettings brush)throws Exception{value.put("size",brush.size);value.put("hardness",brush.hardness);value.put("flow",brush.flow);value.put("opacity",brush.opacity);value.put("spacing",brush.spacing);value.put("smoothing",brush.smoothing);value.put("scatter",brush.scatter);value.put("sizeJitter",brush.sizeJitter);value.put("angle",brush.angle);value.put("roundness",brush.roundness);value.put("pressureSize",brush.pressureSize);value.put("pressureOpacity",brush.pressureOpacity);value.put("color",brush.color);value.put("grainStrength",brush.grainStrength);value.put("grainScale",brush.grainScale);value.put("rotationJitter",brush.rotationJitter);value.put("followStroke",brush.followStroke);value.put("tiltInfluence",brush.tiltInfluence);}
    private static void readValues(JSONObject value,BrushSettings brush){brush.size=(float)value.optDouble("size",brush.size);brush.hardness=(float)value.optDouble("hardness",brush.hardness);brush.flow=(float)value.optDouble("flow",brush.flow);brush.opacity=(float)value.optDouble("opacity",brush.opacity);brush.spacing=(float)value.optDouble("spacing",brush.spacing);brush.smoothing=(float)value.optDouble("smoothing",brush.smoothing);brush.scatter=(float)value.optDouble("scatter",brush.scatter);brush.sizeJitter=(float)value.optDouble("sizeJitter",brush.sizeJitter);brush.angle=(float)value.optDouble("angle",brush.angle);brush.roundness=(float)value.optDouble("roundness",brush.roundness);brush.pressureSize=(float)value.optDouble("pressureSize",brush.pressureSize);brush.pressureOpacity=(float)value.optDouble("pressureOpacity",brush.pressureOpacity);brush.color=value.optInt("color",brush.color);brush.grainStrength=(float)value.optDouble("grainStrength",brush.grainStrength);brush.grainScale=(float)value.optDouble("grainScale",brush.grainScale);brush.rotationJitter=(float)value.optDouble("rotationJitter",brush.rotationJitter);brush.followStroke=(float)value.optDouble("followStroke",brush.followStroke);brush.tiltInfluence=(float)value.optDouble("tiltInfluence",brush.tiltInfluence);}

    public void resetCurrent() {
        BrushSettings brush = current(); float size = brush.size; int color = brush.color;
        BrushSettings original = defaults.get(brush.presetName);
        if (original == null) { original = new BrushSettings(); original.presetName = brush.presetName; original.type = brush.type; }
        brush.copyValuesFrom(original); brush.color = color; brush.size = size; ActiveBrushState.get().capture(brush); save(brush);
    }

    private void loadBundled(Context context) {
        try {
            String[] files = context.getAssets().list("brushes");
            if (files == null) return;
            List<String> names = new ArrayList<>(Arrays.asList(files));
            names.removeIf(name -> !CURATED.contains(name));
            names.sort(Comparator.comparingInt(BrushLibrary::rank).thenComparing(String::compareTo));
            for (String file : names) {
                BrushSettings brush = new BrushSettings();
                try (InputStream input = context.getAssets().open("brushes/" + file)) {
                    BrushPresetIO.importMyPaint(input, displayName(file), brush);
                    applyStyle(file, brush);
                    presets.add(brush);
                } catch (Exception ignored) { }
            }
        } catch (Exception ignored) { }
    }

    private int find(String name) {
        for (int i = 0; i < presets.size(); i++) if (name.equals(presets.get(i).presetName)) return i;
        return 0;
    }

    private static void applyStyle(String file, BrushSettings brush) {
        brush.scatter=0f;brush.sizeJitter=0f;brush.rotationJitter=0f;brush.grainStrength=0f;brush.grainKind=BrushSettings.GrainKind.NONE;brush.tipShape=BrushSettings.TipShape.ROUND;brush.spacing=Math.min(brush.spacing,.1f);
        if(file.equals("pen.myb")){brush.presetName="硬圆画笔";brush.type=BrushSettings.Type.INKING;brush.tipShape=BrushSettings.TipShape.ROUND;brush.hardness=1f;brush.flow=1f;brush.opacity=1f;brush.spacing=.045f;brush.smoothing=.32f;brush.scatter=0f;brush.sizeJitter=0f;brush.angle=0f;brush.roundness=1f;brush.pressureSize=.82f;brush.pressureOpacity=0f;brush.rotationJitter=0f;brush.followStroke=0f;brush.grainStrength=0f;brush.grainKind=BrushSettings.GrainKind.NONE;}
        else if(file.equals("pointy_ink.myb")){brush.presetName="真实书写弹性钢笔";brush.type=BrushSettings.Type.INKING;brush.size=11f;brush.tipShape=BrushSettings.TipShape.CHISEL;brush.hardness=.945f;brush.flow=.94f;brush.opacity=1f;brush.pressureSize=.42f;brush.pressureOpacity=0f;brush.spacing=.14f;brush.smoothing=.14f;brush.angle=42f;brush.roundness=.24f;brush.scatter=0f;brush.sizeJitter=0f;brush.rotationJitter=0f;brush.grainStrength=0f;}
        else if(file.equals("pencil.myb")){brush.presetName="铅笔2";brush.type=BrushSettings.Type.PENCIL;brush.size=8.5f;brush.tipShape=BrushSettings.TipShape.PENCIL;brush.grainKind=BrushSettings.GrainKind.PAPER;brush.grainStrength=.72f;brush.grainScale=2f;brush.grainMode=BrushSettings.GrainMode.TEXTURIZED;brush.flow=.66f;brush.opacity=.92f;brush.hardness=.74f;brush.pressureSize=.68f;brush.pressureOpacity=.82f;brush.tiltInfluence=0f;brush.spacing=.18f;brush.smoothing=.16f;brush.scatter=0f;brush.sizeJitter=0f;brush.rotationJitter=0f;brush.roundness=1f;brush.followStroke=0f;}
        else if(file.equals("charcoal.myb")){brush.presetName="真实纸纹圆头蜡笔";brush.type=BrushSettings.Type.TEXTURE;brush.size=18f;brush.tipShape=BrushSettings.TipShape.ROUND;brush.grainKind=BrushSettings.GrainKind.CANVAS;brush.grainStrength=.78f;brush.grainScale=3.2f;brush.grainMode=BrushSettings.GrainMode.TEXTURIZED;brush.flow=.88f;brush.opacity=.95f;brush.hardness=.94f;brush.pressureSize=.28f;brush.pressureOpacity=.42f;brush.spacing=.14f;brush.smoothing=.16f;brush.scatter=0f;brush.sizeJitter=0f;brush.rotationJitter=0f;brush.roundness=1f;}
        else if(file.equals("calligraphy.myb")){brush.presetName="粉笔1";brush.type=BrushSettings.Type.TEXTURE;brush.size=14f;brush.tipShape=BrushSettings.TipShape.ROUND;brush.grainKind=BrushSettings.GrainKind.CHARCOAL;brush.grainStrength=.9f;brush.grainScale=2.5f;brush.grainMode=BrushSettings.GrainMode.TEXTURIZED;brush.flow=.75f;brush.opacity=.9f;brush.hardness=.85f;brush.pressureSize=.35f;brush.pressureOpacity=.55f;brush.spacing=.16f;brush.smoothing=.18f;brush.scatter=0f;brush.sizeJitter=0f;brush.rotationJitter=0f;brush.roundness=1f;}
        else if(file.equals("marker_fat.myb")){brush.presetName="粉笔2";brush.type=BrushSettings.Type.TEXTURE;brush.size=16f;brush.tipShape=BrushSettings.TipShape.ROUND;brush.grainKind=BrushSettings.GrainKind.CHARCOAL;brush.grainStrength=.62f;brush.grainScale=3.8f;brush.grainMode=BrushSettings.GrainMode.TEXTURIZED;brush.flow=.78f;brush.opacity=.90f;brush.hardness=.88f;brush.pressureSize=.18f;brush.pressureOpacity=.34f;brush.spacing=.15f;brush.smoothing=.14f;brush.scatter=0f;brush.sizeJitter=0f;brush.rotationJitter=0f;brush.roundness=1f;}
        else if(file.equals("marker_small.myb")){brush.presetName="像素笔";brush.type=BrushSettings.Type.INKING;brush.size=14f;brush.tipShape=BrushSettings.TipShape.CHISEL;brush.grainKind=BrushSettings.GrainKind.NONE;brush.grainStrength=0f;brush.flow=1f;brush.opacity=1f;brush.hardness=1f;brush.pressureSize=.62f;brush.pressureOpacity=.10f;brush.spacing=.10f;brush.smoothing=.02f;brush.scatter=0f;brush.sizeJitter=0f;brush.rotationJitter=0f;brush.roundness=1f;brush.angle=0f;brush.followStroke=0f;}
        else if(file.equals("brush.myb")){brush.presetName="真实酒精马克笔";brush.type=BrushSettings.Type.TEXTURE;brush.size=18f;brush.tipShape=BrushSettings.TipShape.ROUND;brush.grainKind=BrushSettings.GrainKind.CANVAS;brush.grainStrength=.26f;brush.grainScale=2.8f;brush.grainMode=BrushSettings.GrainMode.TEXTURIZED;brush.flow=.62f;brush.opacity=.68f;brush.hardness=.92f;brush.pressureSize=.42f;brush.pressureOpacity=.42f;brush.spacing=.12f;brush.smoothing=.12f;brush.scatter=0f;brush.sizeJitter=0f;brush.rotationJitter=0f;brush.roundness=1f;brush.angle=0f;}
        else if(file.equals("rounded.myb")){brush.presetName="真实圆珠笔";brush.type=BrushSettings.Type.INKING;brush.size=4.2f;brush.tipShape=BrushSettings.TipShape.ROUND;brush.grainKind=BrushSettings.GrainKind.PAPER;brush.grainStrength=.08f;brush.grainScale=1.5f;brush.grainMode=BrushSettings.GrainMode.TEXTURIZED;brush.flow=.88f;brush.opacity=.94f;brush.hardness=.97f;brush.pressureSize=.10f;brush.pressureOpacity=.78f;brush.spacing=.10f;brush.smoothing=.10f;brush.scatter=0f;brush.sizeJitter=0f;brush.rotationJitter=0f;brush.roundness=1f;brush.angle=0f;brush.followStroke=0f;}
        else if(file.equals("dry_brush.myb")){brush.presetName="铅笔1";brush.type=BrushSettings.Type.PENCIL;brush.size=8.5f;brush.tipShape=BrushSettings.TipShape.PENCIL;brush.grainKind=BrushSettings.GrainKind.PAPER;brush.grainStrength=.78f;brush.grainScale=.68f;brush.grainMode=BrushSettings.GrainMode.TEXTURIZED;brush.flow=.58f;brush.opacity=.92f;brush.hardness=.62f;brush.pressureSize=.78f;brush.pressureOpacity=0f;brush.spacing=.16f;brush.smoothing=.22f;brush.roundness=1f;brush.scatter=0f;brush.sizeJitter=0f;brush.rotationJitter=0f;}
        else if(file.equals("blur.myb")){brush.presetName="真实喷漆笔";brush.type=BrushSettings.Type.AIRBRUSH;brush.size=34f;brush.tipShape=BrushSettings.TipShape.AIRBRUSH;brush.grainKind=BrushSettings.GrainKind.CANVAS;brush.grainStrength=.72f;brush.grainScale=4.2f;brush.grainMode=BrushSettings.GrainMode.TEXTURIZED;brush.hardness=.32f;brush.flow=.52f;brush.opacity=.58f;brush.pressureSize=.58f;brush.pressureOpacity=.54f;brush.spacing=.10f;brush.smoothing=.10f;brush.scatter=.06f;brush.sizeJitter=.04f;brush.rotationJitter=.08f;brush.roundness=1f;}
        else if(file.equals("ink_eraser.myb")){brush.type=BrushSettings.Type.ERASER;brush.tipShape=BrushSettings.TipShape.ROUND;brush.hardness=.9f;brush.flow=1f;brush.opacity=1f;brush.scatter=0f;brush.sizeJitter=0f;brush.pressureSize=0f;brush.pressureOpacity=0f;}
    }

    private static int rank(String name) {
        String[] order = {"pen.myb","pointy_ink.myb","rounded.myb","marker_small.myb","brush.myb","blur.myb","pencil.myb","charcoal.myb","calligraphy.myb","marker_fat.myb","dry_brush.myb","ink_eraser.myb"};
        for (int i = 0; i < order.length; i++) if (order[i].equals(name)) return i;
        return 100;
    }

    private static String displayName(String file) {
        Map<String, String> names = new HashMap<>();
        names.put("pen.myb", "工作室墨线"); names.put("pencil.myb", "6B 石墨铅笔");
        names.put("pointy_ink.myb", "压感勾线"); names.put("slow_ink.myb", "柔边墨线");
        names.put("rounded.myb", "圆珠笔"); names.put("marker_small.myb", "细马克笔");
        names.put("marker_fat.myb", "酒精马克笔"); names.put("calligraphy.myb", "斜头书法笔");
        names.put("brush.myb", "圆头画笔"); names.put("dry_brush.myb", "干画笔");
        names.put("charcoal.myb", "天然炭笔"); names.put("dry_brush.myb", "鬃毛干刷");names.put("textured_ink.myb", "纹理墨线");
        names.put("blur.myb", "柔边喷枪"); names.put("ink_eraser.myb", "橡皮擦");
        String translated = names.get(file);
        if (translated != null) return translated;
        return file.substring(0, file.length() - 4).replace('_', ' ').replace('+', ' ');
    }

    private void addFallbacks() {
        BrushSettings pen = new BrushSettings(); pen.presetName = "钢笔"; presets.add(pen);
        BrushSettings eraserBrush = new BrushSettings(); eraserBrush.presetName = "橡皮擦";
        eraserBrush.type = BrushSettings.Type.ERASER; eraserBrush.size = 42f; presets.add(eraserBrush);
    }

    private void restore(BrushSettings brush) {
        String saved = preferences.getString("brush." + brush.presetName, null);
        if (saved == null) return;
        try {
            JSONObject value = new JSONObject(saved);
            brush.size = (float) value.optDouble("size", brush.size);
            brush.hardness = (float) value.optDouble("hardness", brush.hardness);
            brush.flow = (float) value.optDouble("flow", brush.flow);
            brush.opacity = (float) value.optDouble("opacity", brush.opacity);
            brush.spacing = (float) value.optDouble("spacing", brush.spacing);
            brush.smoothing = (float) value.optDouble("smoothing", brush.smoothing);
            brush.scatter = (float) value.optDouble("scatter", brush.scatter);
            brush.sizeJitter = (float) value.optDouble("sizeJitter", brush.sizeJitter);
            brush.angle = (float) value.optDouble("angle", brush.angle);
            brush.roundness = (float) value.optDouble("roundness", brush.roundness);
            brush.pressureSize = (float) value.optDouble("pressureSize", brush.pressureSize);
            brush.pressureOpacity = (float) value.optDouble("pressureOpacity", brush.pressureOpacity);
            brush.grainStrength=(float)value.optDouble("grainStrength",brush.grainStrength);brush.grainScale=(float)value.optDouble("grainScale",brush.grainScale);brush.rotationJitter=(float)value.optDouble("rotationJitter",brush.rotationJitter);brush.followStroke=(float)value.optDouble("followStroke",brush.followStroke);brush.tiltInfluence=(float)value.optDouble("tiltInfluence",brush.tiltInfluence);try{brush.grainMode=BrushSettings.GrainMode.valueOf(value.optString("grainMode",brush.grainMode.name()));}catch(Exception ignored2){}
            try{brush.tipShape=BrushSettings.TipShape.valueOf(value.optString("tipShape",brush.tipShape.name()));}catch(Exception ignored2){}try{brush.grainKind=BrushSettings.GrainKind.valueOf(value.optString("grainKind",brush.grainKind.name()));}catch(Exception ignored2){}
        } catch (Exception ignored) { }
    }

    private void save(BrushSettings brush) {
        try {
            JSONObject value = new JSONObject();
            value.put("size", brush.size); value.put("hardness", brush.hardness);
            value.put("flow", brush.flow); value.put("opacity", brush.opacity);
            value.put("spacing", brush.spacing); value.put("smoothing", brush.smoothing);
            value.put("scatter", brush.scatter); value.put("sizeJitter", brush.sizeJitter);
            value.put("angle", brush.angle); value.put("roundness", brush.roundness);
            value.put("pressureSize", brush.pressureSize); value.put("pressureOpacity", brush.pressureOpacity);
            value.put("grainStrength",brush.grainStrength);value.put("grainScale",brush.grainScale);value.put("rotationJitter",brush.rotationJitter);value.put("followStroke",brush.followStroke);value.put("tiltInfluence",brush.tiltInfluence);value.put("grainMode",brush.grainMode.name());
            value.put("tipShape",brush.tipShape.name());value.put("grainKind",brush.grainKind.name());
            preferences.edit().putString("brush." + brush.presetName, value.toString()).apply();
        } catch (Exception ignored) { }
    }
}
