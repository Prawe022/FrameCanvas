package com.framecanvas.studio;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONObject;

import java.io.InputStream;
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
    private final Map<String, BrushSettings> defaults = new HashMap<>();
    private final SharedPreferences preferences;
    private int selected;
    private int lastDrawing;
    private int eraser = -1;

    public BrushLibrary(Context context) {
        preferences = context.getSharedPreferences("brush_settings", Context.MODE_PRIVATE);
        loadBundled(context);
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

    public void saveCurrent() { save(current()); }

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
