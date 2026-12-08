package com.framecanvas.studio;

import org.json.JSONObject;

/** 可序列化的统一画笔参数，Renderer 不再硬编码具体笔刷名称。 */
public final class BrushPreset {
    public enum EngineType { GPU_STAMP, LIB_MYPAINT, BITMAP_FALLBACK }
    public enum RotationMode { FIXED, STROKE, STYLUS }
    public enum BlendMode { NORMAL, MAX_ALPHA, ERASE }
    public String id="studio_inking",name="工作室勾线笔",category="勾线",shapePath="",grainPath="";
    public EngineType engineType=EngineType.GPU_STAMP;
    public float baseSize=18f,opacity=1f,flow=1f,spacing=.08f,hardness=.95f,roundness=1f,angle,scatter,sizeJitter,angleJitter,stabilization=.35f,aspectRatio=1f,grainScale=1f,grainContrast=1f,grainDepth=0f,grainRotation=0f;
    public boolean grainInvert;
    public PressureCurve sizePressureCurve=new PressureCurve(.28f,.5f,.76f,1f),opacityPressureCurve=new PressureCurve(.35f,.58f,.82f,1f),flowPressureCurve=new PressureCurve(.35f,.6f,.82f,1f);
    public BrushSettings.GrainMode grainMode=BrushSettings.GrainMode.MOVING;
    public RotationMode rotationMode=RotationMode.FIXED;
    public BlendMode blendMode=BlendMode.NORMAL;
    public boolean erase,useStrokeMask;
    public int color=0xff23232a;

    public static BrushPreset from(BrushSettings b) {
        BrushPreset p=new BrushPreset();p.id=safeId(b.presetName);p.name=b.presetName;p.category=b.type.label;p.baseSize=b.size;p.opacity=b.opacity;p.flow=b.flow;p.spacing=b.spacing;p.hardness=b.hardness;p.roundness=b.roundness;p.angle=b.angle;p.scatter=b.scatter;p.sizeJitter=b.sizeJitter;p.angleJitter=b.rotationJitter;p.stabilization=b.smoothing;p.grainMode=b.grainMode;p.grainScale=b.grainScale;p.grainDepth=b.grainStrength;p.erase=b.type==BrushSettings.Type.ERASER;p.blendMode=p.erase?BlendMode.ERASE:BlendMode.NORMAL;p.color=b.color;p.sizePressureCurve=new PressureCurve(1f-b.pressureSize*.72f,1f-b.pressureSize*.5f,1f-b.pressureSize*.24f,1f);p.opacityPressureCurve=new PressureCurve(1f-b.pressureOpacity,1f-b.pressureOpacity*.65f,1f-b.pressureOpacity*.3f,1f);
        String name=b.presetName==null?"":b.presetName;
        if(p.erase){p.shapePath="studio_round_sdf.png";p.grainPath="";}
        else if(b.type==BrushSettings.Type.PENCIL||name.contains("6B")){p.shapePath="pencil_6b_shape.png";p.grainPath="graphite_fiber.png";p.grainMode=BrushSettings.GrainMode.TEXTURIZED;p.grainDepth=Math.max(.58f,p.grainDepth);p.grainContrast=1.28f;}
        else if(name.contains("炭")||b.tipShape==BrushSettings.TipShape.CHARCOAL){p.shapePath="charcoal_shape.png";p.grainPath="charcoal_rough.png";p.grainMode=BrushSettings.GrainMode.TEXTURIZED;p.grainDepth=Math.max(.82f,p.grainDepth);p.grainContrast=1.55f;}
        else if(b.tipShape==BrushSettings.TipShape.CHISEL&&b.type==BrushSettings.Type.INKING){p.shapePath="calligraphy_flat_sdf.png";p.grainPath="";p.aspectRatio=4.5f;p.angle=-40f;p.rotationMode=RotationMode.FIXED;}
        else if(b.type==BrushSettings.Type.MARKER){p.shapePath="marker_chisel_sdf.png";p.grainPath="marker_fiber.png";p.aspectRatio=3.2f;p.angle=-28f;p.useStrokeMask=true;p.blendMode=BlendMode.MAX_ALPHA;p.grainDepth=.22f;p.grainContrast=.7f;}
        else if(name.contains("水彩")){p.shapePath="watercolor_soft_shape.png";p.grainPath="watercolor_paper.png";p.grainMode=BrushSettings.GrainMode.TEXTURIZED;p.useStrokeMask=true;p.blendMode=BlendMode.MAX_ALPHA;p.grainDepth=.5f;p.grainContrast=.9f;}
        else if(b.type==BrushSettings.Type.AIRBRUSH){p.shapePath="airbrush_radial_sdf.png";p.grainPath="";p.useStrokeMask=true;p.blendMode=BlendMode.MAX_ALPHA;}
        else {p.shapePath="studio_round_sdf.png";p.grainPath="";}
        return p;
    }
    public JSONObject toJson() throws Exception { JSONObject o=new JSONObject();o.put("id",id);o.put("name",name);o.put("category",category);o.put("engine",engineType.name());o.put("shape",shapePath);o.put("grain",grainPath);o.put("baseSize",baseSize);o.put("opacity",opacity);o.put("flow",flow);o.put("spacing",spacing);o.put("hardness",hardness);o.put("roundness",roundness);o.put("angle",angle);o.put("aspectRatio",aspectRatio);o.put("scatter",scatter);o.put("sizeJitter",sizeJitter);o.put("angleJitter",angleJitter);o.put("stabilization",stabilization);o.put("grainMode",grainMode.name());o.put("grainScale",grainScale);o.put("grainContrast",grainContrast);o.put("grainDepth",grainDepth);o.put("grainRotation",grainRotation);o.put("grainInvert",grainInvert);o.put("rotationMode",rotationMode.name());o.put("blendMode",blendMode.name());o.put("erase",erase);o.put("useStrokeMask",useStrokeMask);o.put("color",color);o.put("sizePressureCurve",sizePressureCurve.toJson());o.put("opacityPressureCurve",opacityPressureCurve.toJson());o.put("flowPressureCurve",flowPressureCurve.toJson());return o; }
    private static String safeId(String value){return value==null?"brush":Integer.toHexString(value.hashCode());}
}
