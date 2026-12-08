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
    private static final List<String> CURATED=Arrays.asList("pen.myb","pointy_ink.myb","pencil.myb","charcoal.myb","calligraphy.myb","marker_fat.myb","dry_brush.myb","blur.myb","open_2b_pencil.myb","open_ballpen.myb","open_chalk.myb","open_watercolor.myb","open_spray.myb","open_fur.myb","ink_eraser.myb");
    private final List<BrushSettings> presets = new ArrayList<>();
    private final Map<String, BrushSettings> defaults = new HashMap<>();
    private final SharedPreferences preferences;
    private final Context appContext;
    private int selected;
    private int lastDrawing;
    private int eraser = -1;

    public BrushLibrary(Context context) {
        appContext = context.getApplicationContext();
        preferences = context.getSharedPreferences("brush_settings", Context.MODE_PRIVATE);
        loadBundled(context);
        addCoreAnalyticBrushes();
        presets.addAll(BrushPackIO.loadInstalled(appContext));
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

    public int installAllAndSelect(List<BrushSettings> values) throws Exception {
        if (values == null || values.isEmpty()) return 0;
        save(current());
        ActiveBrushState.get().capture(current());
        int installed = 0;
        for (BrushSettings value : values) {
            if (value == null || value.type == BrushSettings.Type.ERASER) continue;
            value.presetName = uniqueName(value.presetName);
            ActiveBrushState.get().apply(value);
            BrushPackIO.saveInstalled(appContext, value);
            presets.add(value);
            defaults.put(value.presetName, value.copyValues());
            selected = presets.size() - 1;
            lastDrawing = selected;
            installed++;
        }
        return installed;
    }

    private String uniqueName(String requested) {
        String base = requested == null || requested.trim().isEmpty() ? "导入笔刷" : requested.trim();
        String candidate = base;
        int suffix = 2;
        while (containsName(candidate)) candidate = base + " (" + suffix++ + ")";
        return candidate;
    }

    private boolean containsName(String name) {
        for (BrushSettings brush : presets) if (name.equals(brush.presetName)) return true;
        return false;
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

    private void addCoreAnalyticBrushes() {
        if (!containsName("单线笔")) {
            BrushSettings monoline=new BrushSettings();monoline.presetName="单线笔";monoline.type=BrushSettings.Type.INKING;monoline.tipShape=BrushSettings.TipShape.ROUND;monoline.size=12f;monoline.hardness=1f;monoline.flow=1f;monoline.opacity=1f;monoline.spacing=.06f;monoline.smoothing=.28f;monoline.pressureSize=.03f;monoline.pressureOpacity=0f;presets.add(monoline);
        }
        if (!containsName("技术针管笔")) {
            BrushSettings technical=new BrushSettings();technical.presetName="技术针管笔";technical.type=BrushSettings.Type.INKING;technical.tipShape=BrushSettings.TipShape.ROUND;technical.size=3f;technical.hardness=1f;technical.flow=1f;technical.opacity=1f;technical.spacing=.045f;technical.smoothing=.42f;technical.pressureSize=.08f;technical.pressureOpacity=0f;presets.add(technical);
        }
    }

    private static void applyStyle(String file, BrushSettings brush) {
        brush.scatter=0f;brush.sizeJitter=0f;brush.rotationJitter=0f;brush.grainStrength=0f;brush.grainKind=BrushSettings.GrainKind.NONE;brush.tipShape=BrushSettings.TipShape.ROUND;brush.spacing=Math.min(brush.spacing,.1f);
        if(file.equals("pen.myb")){brush.type=BrushSettings.Type.INKING;brush.hardness=.94f;brush.flow=.94f;brush.pressureSize=.35f;brush.pressureOpacity=.08f;brush.smoothing=.42f;}
        else if(file.equals("pointy_ink.myb")){brush.type=BrushSettings.Type.INKING;brush.tipShape=BrushSettings.TipShape.POINTED;brush.hardness=.9f;brush.flow=.9f;brush.pressureSize=1f;brush.pressureOpacity=.22f;brush.spacing=.055f;brush.smoothing=.5f;}
        else if(file.equals("pencil.myb")){brush.type=BrushSettings.Type.PENCIL;brush.tipShape=BrushSettings.TipShape.PENCIL;brush.grainKind=BrushSettings.GrainKind.PAPER;brush.grainStrength=.82f;brush.grainScale=.72f;brush.grainMode=BrushSettings.GrainMode.TEXTURIZED;brush.flow=.5f;brush.opacity=.9f;brush.hardness=.72f;brush.pressureSize=.18f;brush.pressureOpacity=.92f;brush.tiltInfluence=.62f;brush.spacing=.07f;}
        else if(file.equals("charcoal.myb")){brush.type=BrushSettings.Type.TEXTURE;brush.tipShape=BrushSettings.TipShape.CHARCOAL;brush.grainKind=BrushSettings.GrainKind.CHARCOAL;brush.grainStrength=.88f;brush.grainScale=1.35f;brush.flow=.68f;brush.hardness=.58f;brush.pressureSize=.35f;brush.pressureOpacity=.78f;brush.rotationJitter=.16f;brush.spacing=.09f;}
        else if(file.equals("calligraphy.myb")){brush.type=BrushSettings.Type.INKING;brush.tipShape=BrushSettings.TipShape.CHISEL;brush.hardness=.96f;brush.roundness=.28f;brush.angle=-35f;brush.flow=.96f;brush.pressureSize=.28f;brush.pressureOpacity=.08f;brush.tiltInfluence=.18f;brush.spacing=.045f;}
        else if(file.equals("marker_fat.myb")){brush.type=BrushSettings.Type.MARKER;brush.tipShape=BrushSettings.TipShape.CHISEL;brush.hardness=.94f;brush.roundness=.42f;brush.angle=-22f;brush.flow=.68f;brush.pressureSize=.06f;brush.pressureOpacity=.12f;brush.spacing=.045f;}
        else if(file.equals("dry_brush.myb")){brush.type=BrushSettings.Type.TEXTURE;brush.tipShape=BrushSettings.TipShape.BRISTLE;brush.grainKind=BrushSettings.GrainKind.BRISTLE;brush.grainStrength=.92f;brush.grainScale=.85f;brush.roundness=.5f;brush.followStroke=1f;brush.flow=.72f;brush.pressureSize=.4f;brush.pressureOpacity=.6f;brush.spacing=.065f;}
        else if(file.equals("blur.myb")){brush.type=BrushSettings.Type.AIRBRUSH;brush.tipShape=BrushSettings.TipShape.AIRBRUSH;brush.hardness=.08f;brush.flow=.2f;brush.pressureSize=.12f;brush.pressureOpacity=.75f;brush.spacing=.07f;}
        else if(file.equals("open_2b_pencil.myb")){brush.type=BrushSettings.Type.PENCIL;brush.tipShape=BrushSettings.TipShape.PENCIL;brush.grainKind=BrushSettings.GrainKind.PAPER;brush.grainMode=BrushSettings.GrainMode.TEXTURIZED;brush.grainStrength=.68f;brush.grainScale=.62f;brush.hardness=.62f;brush.flow=.44f;brush.pressureSize=.24f;brush.pressureOpacity=.94f;brush.tiltInfluence=.72f;brush.spacing=.06f;}
        else if(file.equals("open_ballpen.myb")){brush.type=BrushSettings.Type.INKING;brush.tipShape=BrushSettings.TipShape.POINTED;brush.hardness=.98f;brush.flow=.9f;brush.pressureSize=.18f;brush.pressureOpacity=.3f;brush.spacing=.035f;brush.smoothing=.55f;}
        else if(file.equals("open_chalk.myb")){brush.type=BrushSettings.Type.TEXTURE;brush.tipShape=BrushSettings.TipShape.CHARCOAL;brush.grainKind=BrushSettings.GrainKind.CANVAS;brush.grainMode=BrushSettings.GrainMode.TEXTURIZED;brush.grainStrength=.9f;brush.grainScale=1.1f;brush.hardness=.52f;brush.flow=.62f;brush.pressureSize=.32f;brush.pressureOpacity=.8f;brush.rotationJitter=.12f;brush.spacing=.075f;}
        else if(file.equals("open_watercolor.myb")){brush.type=BrushSettings.Type.TEXTURE;brush.tipShape=BrushSettings.TipShape.BRISTLE;brush.grainKind=BrushSettings.GrainKind.PAPER;brush.grainMode=BrushSettings.GrainMode.MOVING;brush.grainStrength=.62f;brush.grainScale=1.45f;brush.hardness=.2f;brush.flow=.2f;brush.opacity=.64f;brush.pressureSize=.48f;brush.pressureOpacity=.85f;brush.followStroke=.72f;brush.spacing=.045f;}
        else if(file.equals("open_spray.myb")){brush.type=BrushSettings.Type.AIRBRUSH;brush.tipShape=BrushSettings.TipShape.AIRBRUSH;brush.grainKind=BrushSettings.GrainKind.NONE;brush.hardness=.12f;brush.flow=.18f;brush.scatter=.85f;brush.sizeJitter=.42f;brush.pressureSize=.3f;brush.pressureOpacity=.78f;brush.spacing=.055f;}
        else if(file.equals("open_fur.myb")){brush.type=BrushSettings.Type.TEXTURE;brush.tipShape=BrushSettings.TipShape.BRISTLE;brush.grainKind=BrushSettings.GrainKind.BRISTLE;brush.grainMode=BrushSettings.GrainMode.MOVING;brush.grainStrength=.95f;brush.grainScale=.72f;brush.roundness=.28f;brush.flow=.7f;brush.scatter=.16f;brush.sizeJitter=.18f;brush.rotationJitter=.08f;brush.followStroke=1f;brush.spacing=.085f;}
        else if(file.equals("ink_eraser.myb")){brush.type=BrushSettings.Type.ERASER;brush.tipShape=BrushSettings.TipShape.ROUND;brush.hardness=.9f;brush.flow=1f;brush.opacity=1f;brush.scatter=0f;brush.sizeJitter=0f;brush.pressureSize=0f;brush.pressureOpacity=0f;}
    }

    private static int rank(String name) {
        String[] order = {"pen.myb","pointy_ink.myb","pencil.myb","open_2b_pencil.myb","open_ballpen.myb","charcoal.myb","open_chalk.myb","calligraphy.myb","marker_fat.myb","dry_brush.myb","open_watercolor.myb","open_spray.myb","open_fur.myb","blur.myb","ink_eraser.myb"};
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
        names.put("open_2b_pencil.myb", "开源 2B 铅笔"); names.put("open_ballpen.myb", "开源圆珠笔");
        names.put("open_chalk.myb", "开源粉笔"); names.put("open_watercolor.myb", "开源表现水彩");
        names.put("open_spray.myb", "开源颗粒喷枪"); names.put("open_fur.myb", "开源毛发笔");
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
