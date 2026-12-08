package com.framecanvas.studio;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Region;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.DashPathEffect;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class FrameCanvasView extends View {
    public enum ToolMode { BRUSH, EYEDROPPER, FILL, SHAPE, SELECT, TEXT, GUIDE, PEN, IMAGE, FILTER }
    public enum ShapeType { LINE, RECTANGLE, OVAL, TRIANGLE, ARROW }
    public enum GridMode { NONE, SMALL, LARGE, THIRDS }
    public enum SelectionType { RECTANGLE, ELLIPSE, LASSO }
    public enum TransformMode { STANDARD, FREE, DISTORT, WARP }

    public interface Listener {
        void onStrokeFinished();
        void onFrameChanged();
        void onColorSampled(int color, boolean finished);
        void onTextRequested(float x, float y);
    }

    private final Paint bitmapPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private ColorMatrixColorFilter liveLayerFilter;
    private Bitmap liveLayerBitmapPreview;
    private AnimationFrame liveLayerPreviewFrame;
    private final Paint checkerPaint = new Paint();
    private BitmapShader checkerShader;
    private final Paint framePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint cursorPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final StampBrushEngine brushEngine = new StampBrushEngine();
    private final Matrix canvasToView = new Matrix();
    private final Matrix viewToCanvas = new Matrix();
    private final RectF destination = new RectF();
    private final float[] touchPoint = new float[2];
    private final float[] cursorPoint = new float[2];
    private final float[] matrixValues = new float[9];
    private boolean matrixValid;
    private int matrixViewWidth, matrixViewHeight, matrixCanvasWidth, matrixCanvasHeight;
    private float matrixScale, matrixRotation, matrixOffsetX, matrixOffsetY;
    private final List<AnimationFrame> frames = new ArrayList<>();
    private final List<AnimationFrame> warmFrames = new ArrayList<>();
    private final List<AnimationFrame> preloadPending = new ArrayList<>();
    private volatile int frameSetGeneration;
    private final ExecutorService frameCacheExecutor=Executors.newSingleThreadExecutor(r->{Thread t=new Thread(r,"frame-disk-cache");t.setPriority(Thread.MIN_PRIORITY);return t;});
    private final ExecutorService displayPreloadExecutor=Executors.newFixedThreadPool(2,r->{Thread t=new Thread(r,"frame-preload");t.setPriority(Thread.NORM_PRIORITY-1);return t;});
    private BrushLibrary brushLibrary;

    private AnimationFrame current;
    private Bitmap staticLayerUnderlay;
    private Bitmap staticLayerOverlay;
    private AnimationFrame staticLayerFrame;
    private long staticLayerKey=Long.MIN_VALUE;
    private AnimationFrame frameClipboard;
    private int currentIndex;
    private AnimationFrame lastDrawnFrame;
    private float lastX;
    private float lastY;
    private float lastPressure = 1f;
    private boolean drawing;
    private boolean playbackMode;
    private float strokeTravel;
    private boolean lastStrokeWasTap;
    private long lastStrokeEndMs;
    private AnimationFrame lastStrokeFrame;
    private int lastStrokeLayer = -1;
    private boolean transforming;
    private boolean onionSkin = true;
    private int onionPrevious = 2;
    private int onionNext = 1;
    private int onionAlpha = 42;
    private int referenceAlpha = 255;
    private float userScale = 1f;
    private float userRotation;
    private float userOffsetX;
    private float userOffsetY;
    private float gestureDistance;
    private float gestureAngle;
    private float gestureMidX;
    private float gestureMidY;
    private float gestureStartScale;
    private float gestureStartRotation;
    private float gestureStartOffsetX;
    private float gestureStartOffsetY;
    private Listener listener;
    private ToolMode toolMode = ToolMode.BRUSH;
    private float cursorCanvasX;
    private float cursorCanvasY;
    private boolean cursorVisible;
    private float cursorPressure = 1f;
    private boolean cursorHovering;
    private int cursorSampleColor = StudioDesign.TEXT_PRIMARY;
    private int drawingToolType = MotionEvent.TOOL_TYPE_UNKNOWN;
    private boolean silkySmoothing;
    private float smoothingStrength = 1.35f;
    private Bitmap smoothingStrokeSnapshot;
    private final List<SmoothPoint> smoothingStrokePoints = new ArrayList<>();
    private boolean allowFingerDrawing = true;
    private boolean fingerPanning;
    private GridMode gridMode = GridMode.NONE;
    private SelectionType selectionType = SelectionType.RECTANGLE;
    private boolean selectionAllLayers;
    private TransformMode transformMode = TransformMode.STANDARD;
    private final Path selectionPath = new Path();
    private final Path selectionContentPath = new Path();
    private final Path selectionSourceClipLocal = new Path();
    private final Path transformOriginalContentPath = new Path();
    private boolean selectionMoving;
    private boolean selectionScaling;
    private final RectF scaleOriginalSelection = new RectF();
    private float scaleAnchorX, scaleAnchorY;
    private float selectionAngle,selectionRotateStart,selectionPointerStart;
    private int selectionHandleIndex=-1;
    private final Path transformOriginalPath=new Path();
    private float[] selectionMesh,selectionMoveStartMesh;
    private Bitmap selectionMeshSource,selectionMeshBase;private boolean selectionMeshBaseOwned=true;
    private ShapeType shapeType = ShapeType.LINE;
    private Bitmap activeShapeBase;
    private final RectF activeShapeBounds=new RectF();
    private boolean activeShape;
    private int activeShapeHandle=-1;
    private float[] activeShapePoints;
    private boolean activeShapeRotating;
    private float activeShapeRotatePointer;
    private float activeShapeRotateCenterX,activeShapeRotateCenterY;
    private float[] activeShapeRotateStartPoints;
    private final int[] shapeColors = new int[ShapeType.values().length];
    private final float[] shapeWidths = new float[ShapeType.values().length];
    private final float[] shapeOpacities = new float[ShapeType.values().length];
    private final boolean[] shapeDashed = new boolean[ShapeType.values().length];
    private final float[] shapeCornerRadii = new float[ShapeType.values().length];
    private final int[] arrowStyles = new int[ShapeType.values().length];
    private int fillColor = Color.rgb(35, 35, 42);
    private float fillOpacity = 1f;
    private boolean toolGesture;
    private float toolStartX, toolStartY, toolEndX, toolEndY;
    private final RectF selection = new RectF();
    private final List<float[]> guides = new ArrayList<>();
    private Bitmap moveOriginal;
    private Bitmap insertedImageBase;
    private boolean transformPreviewActive;
    private final RectF imagePreviewRect=new RectF();
    private final float[] imagePreviewVertices=new float[8];
    // A selection is captured once. Later transforms must never sample pixels
    // underneath its new position.
    private Bitmap selectionObjectBitmap, selectionBaseBitmap;
    private Bitmap selectionClipboardBitmap;
    private final Path selectionClipboardPath=new Path();
    private float selectionObjectOffsetX,selectionObjectOffsetY,selectionGestureStartOffsetX,selectionGestureStartOffsetY;
    private final List<FrameLayer> allSelectionLayers=new ArrayList<>();
    private final List<Bitmap> allSelectionObjects=new ArrayList<>(),allSelectionBases=new ArrayList<>();
    private boolean activeText,constrainActiveTextOnNextRender;
    private float activeTextMoveStartX,activeTextMoveStartY,activeTextScaleStartSize;
    private Bitmap activeTextBase;
    private String activeTextValue,activeTextFont;
    private float activeTextX,activeTextY,activeTextSize,activeTextAngle,activeTextOpacity,activeTextLetter,activeTextLine;
    private int activeTextStyle,activeTextColor;
    private boolean selectionRotating;
    private long lastTransformRenderNanos;
    private float rotateStartPointer,rotateStartValue;
    private static final class PenNode { float x,y,inX,inY,outX,outY; boolean smooth; PenNode(float x,float y){this.x=x;this.y=y;} }
    private final List<PenNode> penAnchors = new ArrayList<>();
    private final Path penPath = new Path();
    private int selectedPenNode=-1,penDragPart=-1; private float penDownX,penDownY;private long penDownTime;private boolean penClosed;
    private float penMoveLastX,penMoveLastY;
    private boolean penFillEnabled,penStrokeEnabled=true;private int penFillColor=Color.rgb(79,140,255),penStrokeColor=Color.rgb(17,24,39);private float penFillOpacity=.35f,penStrokeOpacity=1f,penStrokeWidth=4f;private int penStrokeStyle;

    public FrameCanvasView(Context context) { super(context); init(); }
    public FrameCanvasView(Context context, AttributeSet attrs) { super(context, attrs); init(); }

    private void init() {
        FrameDiskCache.initialize(getContext());
        setBackgroundColor(StudioDesign.BG_CANVAS);
        setLayerType(View.LAYER_TYPE_HARDWARE, null);
        frames.add(new AnimationFrame(1280, 720));
        current = frames.get(0);
        warmFrames.add(current);
        brushLibrary = new BrushLibrary(getContext());
        brushEngine.prepare(brushLibrary.current());
        for (int i=0;i<ShapeType.values().length;i++) { shapeColors[i]=Color.rgb(35,35,42); shapeWidths[i]=12f; shapeOpacities[i]=1f; shapeCornerRadii[i]=36f; }
    }

    public void setListener(Listener listener) { this.listener = listener; }
    public BrushSettings brush() { return brushLibrary.current(); }
    public List<BrushSettings> brushes() { return brushLibrary.presets(); }
    public int selectedBrushIndex() { return brushLibrary.selectedIndex(); }
    public void selectBrush(int index) { brushLibrary.select(index);brushEngine.prepare(brush());invalidate(); }
    public void selectDrawingBrush() { brushLibrary.selectDrawing();brushEngine.prepare(brush());invalidate(); }
    public void selectEraserBrush() { brushLibrary.selectEraser();brushEngine.prepare(brush());invalidate(); }
    public void addImportedBrush(BrushSettings brush) { brushLibrary.addAndSelect(brush);brushEngine.prepare(brush());invalidate(); }
    public List<BrushSettings> customBrushes(){return brushLibrary.customPresets();}
    public String nextCustomBrushName(){return brushLibrary.nextCustomName();}
    public void addCustomBrush(BrushSettings brush){brushLibrary.addCustom(brush);brushEngine.prepare(brush());invalidate();}
    public boolean deleteCustomBrush(String name){boolean ok=brushLibrary.deleteCustom(name);brushEngine.prepare(brush());invalidate();return ok;}
    public boolean deleteCustomBrush(BrushSettings target){boolean ok=brushLibrary.deleteCustom(target);brushEngine.prepare(brush());invalidate();return ok;}
    public void cancelTransientInput(){brushEngine.cancel();drawing=false;transforming=false;toolGesture=false;cursorVisible=false;if(smoothingStrokeSnapshot!=null&&!smoothingStrokeSnapshot.isRecycled())smoothingStrokeSnapshot.recycle();smoothingStrokeSnapshot=null;smoothingStrokePoints.clear();setEnabled(true);setClickable(true);requestFocus();invalidate();}
    public boolean renameCustomBrush(String oldName,String newName){return brushLibrary.renameCustom(oldName,newName);}
    public void saveBrushSettings() { brushLibrary.saveCurrent(); }
    public String exportBrushProjectState(){return brushLibrary.exportProjectState();}
    public void importBrushProjectState(String value){brushLibrary.importProjectState(value);brushEngine.prepare(brush());invalidate();}
    public void resetBrushProjectState(){brushLibrary.resetProjectState();brushEngine.prepare(brush());invalidate();}
    public void resetCurrentBrush() { brushLibrary.resetCurrent(); invalidate(); }
    public void setSilkySmoothing(boolean enabled) { silkySmoothing = enabled; brushEngine.setSilky(enabled); }
    public boolean isSilkySmoothing() { return silkySmoothing; }
    public void setSmoothingStrength(float value){smoothingStrength=Math.max(0f,Math.min(3f,value));}
    public float smoothingStrength(){return smoothingStrength;}
    public boolean isDrawing() { return drawing; }
    public void setShapeType(ShapeType type) { shapeType = type; }
    public ShapeType shapeType() { return shapeType; }
    public void setCornerRadius(float radius) { shapeCornerRadii[shapeType.ordinal()] = Math.max(0f, radius); if(activeShape)renderActiveShape();invalidate(); }
    public float shapeCornerRadius() { return shapeCornerRadii[shapeType.ordinal()]; }
    public void setShapeColor(int color) { shapeColors[shapeType.ordinal()] = color; if(activeShape)renderActiveShape();invalidate(); }
    public int shapeColor() { return shapeColors[shapeType.ordinal()]; }
    public void setShapeWidth(float width) { shapeWidths[shapeType.ordinal()] = Math.max(1f,width); if(activeShape)renderActiveShape();invalidate(); }
    public float shapeWidth() { return shapeWidths[shapeType.ordinal()]; }
    public void setShapeOpacity(float opacity) { shapeOpacities[shapeType.ordinal()] = Math.max(0f,Math.min(1f,opacity)); if(activeShape)renderActiveShape();invalidate(); }
    public float shapeOpacity() { return shapeOpacities[shapeType.ordinal()]; }
    public void setShapeDashed(boolean dashed) { shapeDashed[shapeType.ordinal()] = dashed; if(activeShape)renderActiveShape();invalidate(); }
    public boolean shapeDashed() { return shapeDashed[shapeType.ordinal()]; }
    public void setArrowStyle(int style) { arrowStyles[shapeType.ordinal()] = Math.max(0,Math.min(3,style)); }
    public int arrowStyle() { return arrowStyles[shapeType.ordinal()]; }
    public void setFillColor(int color) { fillColor = color; }
    public int fillColor() { return fillColor; }
    public void setFillOpacity(float opacity) { fillOpacity = Math.max(0f, Math.min(1f, opacity)); }
    public float fillOpacity() { return fillOpacity; }
    public void setAllowFingerDrawing(boolean allowed) { allowFingerDrawing = allowed; }
    public boolean isFingerDrawingAllowed() { return allowFingerDrawing; }
    public void setGridMode(GridMode mode) { gridMode = mode; invalidate(); }
    public GridMode gridMode() { return gridMode; }
    public void setSelectionType(SelectionType type) { selectionType = type; clearSelection(); }
    public SelectionType selectionType(){return selectionType;}
    public void setSelectionAllLayers(boolean value){selectionAllLayers=value;clearSelection();}
    public boolean isSelectionAllLayers(){return selectionAllLayers;}
    public void setTransformMode(TransformMode mode) {
        if (mode == transformMode) return;
        normalizeSelectionForModeSwitch();
        transformMode = mode;
        selectionMesh = null;
        recycleSelectionMeshCache();
        invalidate();
    }
    public TransformMode transformMode(){return transformMode;}
    public void clearSelection() { transformPreviewActive=false;selection.setEmpty();selectionPath.reset();selectionContentPath.reset();selectionSourceClipLocal.reset();transformOriginalContentPath.reset();selectionAngle=0f;selectionObjectOffsetX=selectionObjectOffsetY=selectionGestureStartOffsetX=selectionGestureStartOffsetY=0f;transformMode=TransformMode.STANDARD;selectionMesh=null;selectionHandleIndex=-1;recycleSelectionMeshCache();recycleBitmap(selectionObjectBitmap);selectionObjectBitmap=null;recycleBitmap(selectionBaseBitmap);selectionBaseBitmap=null;clearAllSelectionCache();if(insertedImageBase!=null&&!insertedImageBase.isRecycled())insertedImageBase.recycle();insertedImageBase=null;invalidate(); }
    public boolean setSubjectSelection(SubjectSelectionEngine.Mask mask){if(mask==null||mask.width<1||mask.height<1||mask.foreground.length!=mask.width*mask.height)return false;int selected=0;Region region=new Region();for(int y=0;y<mask.height;y++){int x=0;while(x<mask.width){while(x<mask.width&&!mask.foreground[y*mask.width+x])x++;int left=x;while(x<mask.width&&mask.foreground[y*mask.width+x])x++;if(left<x){selected+=x-left;region.op(new Rect(left,y,x,y+1),Region.Op.UNION);}}}if(selected<Math.max(12,mask.foreground.length/2000))return false;Path boundary=new Path();if(!region.getBoundaryPath(boundary))return false;Matrix scale=new Matrix();scale.setScale(canvasWidth()/(float)mask.width,canvasHeight()/(float)mask.height);boundary.transform(scale);clearSelection();selectionAllLayers=false;toolMode=ToolMode.SELECT;selectionType=SelectionType.LASSO;selectionPath.set(boundary);selectionContentPath.set(boundary);selectionPath.computeBounds(selection,true);updateSelectionContentClip();postInvalidateOnAnimation();return !selection.isEmpty();}
    private void clearAllSelectionCache(){for(Bitmap b:allSelectionObjects)recycleBitmap(b);for(Bitmap b:allSelectionBases)recycleBitmap(b);allSelectionObjects.clear();allSelectionBases.clear();allSelectionLayers.clear();}
    private static void recycleBitmap(Bitmap bitmap){if(bitmap!=null&&!bitmap.isRecycled())bitmap.recycle();}
    private void replaceSelectionObject(Bitmap bitmap){if(selectionObjectBitmap!=bitmap)recycleBitmap(selectionObjectBitmap);selectionObjectBitmap=bitmap;}
    private void ensureSelectionObjectCaptured(){
        if(toolMode!=ToolMode.SELECT||selection.isEmpty()||selectionObjectBitmap!=null)return;
        Bitmap original=selectionAllLayers?current.transparentComposite():current.currentLayer().bitmap();
        selectionObjectBitmap=Bitmap.createBitmap(canvasWidth(),canvasHeight(),Bitmap.Config.ARGB_8888);
        selectionObjectOffsetX=selectionObjectOffsetY=0f;
        Canvas objectCanvas=new Canvas(selectionObjectBitmap);objectCanvas.save();objectCanvas.clipPath(selectionContentPath);objectCanvas.drawBitmap(original,0,0,null);objectCanvas.restore();
        if(selectionAllLayers){current.checkpointStructure();clearAllSelectionCache();for(FrameLayer layer:current.layers)if(layer.visible){Bitmap source=layer.bitmap();Bitmap object=Bitmap.createBitmap(canvasWidth(),canvasHeight(),Bitmap.Config.ARGB_8888);Canvas oc=new Canvas(object);oc.save();oc.clipPath(selectionContentPath);oc.drawBitmap(source,0,0,null);oc.restore();Bitmap base=source.copy(Bitmap.Config.ARGB_8888,true);Canvas bc=new Canvas(base);bc.save();bc.clipPath(selectionContentPath);bc.drawColor(Color.TRANSPARENT,PorterDuff.Mode.CLEAR);bc.restore();allSelectionLayers.add(layer);allSelectionObjects.add(object);allSelectionBases.add(base);}selectionBaseBitmap=Bitmap.createBitmap(canvasWidth(),canvasHeight(),Bitmap.Config.ARGB_8888);if(!original.isRecycled())original.recycle();}
        else{selectionBaseBitmap=current.currentLayer().bitmap().copy(Bitmap.Config.ARGB_8888,true);Canvas baseCanvas=new Canvas(selectionBaseBitmap);baseCanvas.save();baseCanvas.clipPath(selectionContentPath);baseCanvas.drawColor(Color.TRANSPARENT,PorterDuff.Mode.CLEAR);baseCanvas.restore();}
    }
    private Bitmap snapshotTransformObject(){
        if(toolMode==ToolMode.SELECT){ensureSelectionObjectCaptured();if(selectionObjectBitmap!=null)return selectionObjectBitmap.copy(Bitmap.Config.ARGB_8888,true);}
        return current.currentLayer().bitmap().copy(Bitmap.Config.ARGB_8888,true);
    }
    private void recycleSelectionMeshCache(){if(selectionMeshSource!=null){selectionMeshSource.recycle();selectionMeshSource=null;}if(selectionMeshBase!=null&&selectionMeshBaseOwned&&!selectionMeshBase.isRecycled())selectionMeshBase.recycle();selectionMeshBase=null;selectionMeshBaseOwned=true;}
    public boolean deleteActiveText() { if(!activeText)return false;if(activeTextBase!=null){Bitmap target=current.currentLayer().editBitmap();target.eraseColor(Color.TRANSPARENT);new Canvas(target).drawBitmap(activeTextBase,0,0,null);activeTextBase.recycle();activeTextBase=null;}activeText=false;clearSelection();finishToolEdit();return true; }
    public boolean hasActiveText(){return activeText;}
    public void finishActiveText(){activeText=false;if(activeTextBase!=null){activeTextBase.recycle();activeTextBase=null;}clearSelection();}
    public void updateActiveText(String font,float size,float angle,int style,int color,float opacity,float letter,float line){if(!activeText)return;activeTextFont=font;activeTextSize=size;activeTextAngle=angle;activeTextStyle=style;activeTextColor=color;activeTextOpacity=opacity;activeTextLetter=letter;activeTextLine=line;renderActiveText();}
    public void setToolMode(ToolMode mode) { if(toolMode==ToolMode.PEN&&mode!=ToolMode.PEN)commitPenOnToolSwitch();if(toolMode==ToolMode.SHAPE&&mode!=ToolMode.SHAPE)clearActiveShape();if (((toolMode == ToolMode.SELECT || toolMode == ToolMode.IMAGE) && mode != toolMode) || (toolMode == ToolMode.TEXT && mode != ToolMode.TEXT)) clearSelection(); if(toolMode==ToolMode.TEXT&&mode!=ToolMode.TEXT)activeText=false; toolMode = mode; }
    private void clearActiveShape(){activeShape=false;activeShapeHandle=-1;activeShapeRotating=false;activeShapePoints=null;activeShapeRotateStartPoints=null;recycleBitmap(activeShapeBase);activeShapeBase=null;invalidate();}
    public ToolMode toolMode() { return toolMode; }
    public List<AnimationFrame> frames() { return frames; }
    public AnimationFrame currentFrame() { return current; }
    public void clearSessionUndoHistory(){for(AnimationFrame frame:frames)frame.releaseHistory();}
    public void handleMemoryPressure(){for(AnimationFrame frame:frames)if(frame!=current){frame.releaseHistory();if(!warmFrames.contains(frame))cacheFrameInBackground(frame);}}
    public int currentIndex() { return currentIndex; }
    /** Keeps each nudge visually obvious while preserving precision at high zoom. */
    public float zoomAwareNudgeStep(){return Math.max(.5f,Math.min(64f,8f/Math.max(.125f,userScale)));}
    public void preloadFrame(int index){
        if(index<0||index>=frames.size())return;AnimationFrame frame=frames.get(index);keepFrameWarm(frame);final int generation=frameSetGeneration;
        synchronized(preloadPending){if(preloadPending.contains(frame))return;preloadPending.add(frame);}
        displayPreloadExecutor.execute(()->{try{if(generation==frameSetGeneration)frame.warmForDisplay();}catch(Throwable ignored){}finally{synchronized(preloadPending){preloadPending.remove(frame);}if(generation==frameSetGeneration)post(this::invalidate);}});
    }

    private void preloadOnionFrames(){
        if(!onionSkin||currentIndex<0)return;
        for(int distance=1;distance<=onionPrevious;distance++)preloadFrame(currentIndex-distance);
        for(int distance=1;distance<=onionNext;distance++)preloadFrame(currentIndex+distance);
    }
    public boolean goToLastDrawnFrame() {
        int index = frames.indexOf(lastDrawnFrame);
        if (index < 0) return false;
        selectFrame(index); return true;
    }
    public int canvasWidth() { return current.width(); }
    public int canvasHeight() { return current.height(); }

    public void setFrames(List<AnimationFrame> imported) {
        frameSetGeneration++;
        clearFrameClipboard();
        warmFrames.clear();
        for (AnimationFrame frame : frames) frame.recycle();
        frames.clear();
        current = null;
        currentIndex = -1;
        frames.addAll(imported);
        if (frames.isEmpty()) frames.add(new AnimationFrame(1280, 720));
        resetTransform();
        selectFrame(0);
    }

    public void selectFrame(int index) {
        selectFrame(index, true);
    }

    public void selectFrameSilently(int index) {
        selectFrame(index, false);
    }

    private void selectFrame(int index, boolean notifyListener) {
        if (frames.isEmpty()) return;
        int target = Math.max(0, Math.min(index, frames.size() - 1));
        if (currentIndex == target && current == frames.get(target)) {
            keepFrameWarm(current);
            preloadOnionFrames();
            invalidate();
            return;
        }
        AnimationFrame previous = current;
        // Shape and inserted-image handles belong to the source frame only.
        // Commit their pixels, then discard transient geometry before switching.
        if(toolMode==ToolMode.SHAPE&&activeShape)clearActiveShape();
        if(toolMode==ToolMode.IMAGE&&!selection.isEmpty())clearSelection();
        currentIndex = target;
        current = frames.get(currentIndex);
        // Keep the selection geometry, but discard pixels captured from the previous frame.
        if(toolMode==ToolMode.SELECT&&!selection.isEmpty()){recycleBitmap(selectionObjectBitmap);selectionObjectBitmap=null;recycleBitmap(selectionBaseBitmap);selectionBaseBitmap=null;recycleBitmap(moveOriginal);moveOriginal=null;recycleSelectionMeshCache();selectionMesh=null;selectionMoving=selectionScaling=selectionRotating=false;}
        keepFrameWarm(previous);
        keepFrameWarm(current);
        preloadOnionFrames();
        trimWarmFrames();
        invalidate();
        if (notifyListener && listener != null) listener.onFrameChanged();
    }

    private void keepFrameWarm(AnimationFrame frame) {
        if (frame == null) return;
        warmFrames.remove(frame);
        warmFrames.add(frame);
    }

    private void trimWarmFrames() {
        long pixels = Math.max(1L, (long) canvasWidth() * canvasHeight());
        int baseLimit=Math.max(3,Math.min(6,(int)(8_000_000L/pixels)));
        int onionLimit=onionSkin?Math.min(5,1+onionPrevious+onionNext):1;
        int limit=Math.max(baseLimit,onionLimit);
        while (warmFrames.size() > limit) {
            AnimationFrame frame = warmFrames.remove(0);
            if (frame != current && frames.contains(frame)) cacheFrameInBackground(frame);
        }
    }
    private void cacheFrameInBackground(AnimationFrame frame){frameCacheExecutor.execute(()->{
        synchronized(FrameCanvasView.this){if(frame==current||warmFrames.contains(frame)||!frames.contains(frame))return;}
        try{frame.releaseHistory();frame.cacheAndRelease();}catch(Throwable ignored){}
        // The frame may have become an onion neighbour while the disk write was
        // running. Reload it immediately instead of leaving a warm entry empty.
        post(()->{int index=frames.indexOf(frame);if(index>=0&&warmFrames.contains(frame))preloadFrame(index);});
    });}

    public void addBlankFrame(int durationMs) {
        AnimationFrame frame = new AnimationFrame(canvasWidth(), canvasHeight());
        frame.durationMs = durationMs;
        frames.add(currentIndex + 1, frame);
        selectFrame(currentIndex + 1);
    }

    public void duplicateFrame() {
        frames.add(currentIndex + 1, current.duplicate());
        selectFrame(currentIndex + 1);
    }

    public boolean copyCurrentFrameToClipboard() {
        if (current == null) return false;
        clearFrameClipboard();
        frameClipboard = current.duplicate();
        return true;
    }

    public boolean pasteClipboardFrameAfterCurrent() {
        if (frameClipboard == null || current == null || frameClipboard.width() != canvasWidth() || frameClipboard.height() != canvasHeight()) return false;
        AnimationFrame pasted = frameClipboard.duplicate();
        frames.add(currentIndex + 1, pasted);
        selectFrame(currentIndex + 1);
        return true;
    }

    private void clearFrameClipboard() {
        if (frameClipboard != null) frameClipboard.recycle();
        frameClipboard = null;
    }

    /** Copies the current drawing to the next frame while keeping that frame's reference image. */
    public boolean copyDrawingToNextFrame() {
        if (currentIndex + 1 >= frames.size()) {
            frames.add(currentIndex + 1, current.duplicate());
            selectFrame(currentIndex + 1);
            return true;
        }
        AnimationFrame source = current;
        AnimationFrame destination = frames.get(currentIndex + 1);
        destination.replaceDrawingFrom(source);
        selectFrame(currentIndex + 1);
        return false;
    }

    public void deleteCurrentFrame() {
        if (frames.size() == 1) {
            current.clearAllContentWithoutAllocation();
        } else {
            AnimationFrame removed = frames.remove(currentIndex);
            warmFrames.remove(removed);
            currentIndex = Math.min(currentIndex, frames.size() - 1);
            current = frames.get(currentIndex);
            keepFrameWarm(current);
            if(lastDrawnFrame==removed)lastDrawnFrame=null;
            postDelayed(removed::recycle,2000);
        }
        invalidate();
    }

    public boolean moveCurrentFrame(int direction) {
        int target = currentIndex + direction;
        if (target < 0 || target >= frames.size()) return false;
        AnimationFrame moving = frames.remove(currentIndex);
        frames.add(target, moving);
        currentIndex=target;current=moving;invalidate();return true;
    }

    public void addLayer() { current.addLayer(); notifyFrameChanged(); }
    public void duplicateLayer() { current.duplicateLayer(); notifyFrameChanged(); }
    public void deleteLayer() { current.deleteLayer(); notifyFrameChanged(); }
    /** Clear only the editable current layer and retain a checkpoint for undo. */
    public void clearCurrentLayer() { if(current.currentLayer().locked||!current.currentLayer().visible)return;current.checkpoint();current.currentLayer().clearWithoutAllocation();current.invalidatePreview();notifyFrameChanged();invalidate(); }
    public boolean applyFilteredLayer(Bitmap filtered){if(filtered==null||filtered.isRecycled()||current.currentLayer().locked||filtered.getWidth()!=canvasWidth()||filtered.getHeight()!=canvasHeight())return false;current.checkpointLowMemory();Bitmap target=current.currentLayer().editBitmap();target.eraseColor(Color.TRANSPARENT);new Canvas(target).drawBitmap(filtered,0,0,null);clearSelection();finishToolEdit();return true;}
    public void clearLayerFilterPreview(){liveLayerFilter=null;if(liveLayerBitmapPreview!=null&&!liveLayerBitmapPreview.isRecycled())liveLayerBitmapPreview.recycle();liveLayerBitmapPreview=null;liveLayerPreviewFrame=null;postInvalidateOnAnimation();}
    public void setLayerBitmapFilterPreview(Bitmap preview){Bitmap old=liveLayerBitmapPreview;liveLayerBitmapPreview=preview;liveLayerPreviewFrame=current;liveLayerFilter=null;if(old!=null&&old!=preview&&!old.isRecycled())old.recycle();postInvalidateOnAnimation();}
    public void setLayerFilterPreview(LayerFilterEngine.Type type,float value){
        setLayerFilterPreview(type,value,.5f);
    }
    public void setLayerFilterPreview(LayerFilterEngine.Type type,float value,float secondary){if(!LayerFilterEngine.supportsRealtimeMatrix(type)){clearLayerFilterPreview();return;}liveLayerFilter=new ColorMatrixColorFilter(LayerFilterEngine.previewMatrix(type,value,secondary));postInvalidateOnAnimation();}
    public void moveLayer(int direction) { current.moveLayer(direction); notifyFrameChanged(); }
    public boolean moveLayerTo(int from,int target) { boolean changed=current.moveLayerTo(from,target);if(changed)notifyFrameChanged();return changed; }
    public void selectLayer(int index) {
        current.selectedLayer = Math.max(0, Math.min(index, current.layers.size() - 1));
        notifyFrameChanged();
    }
    public void toggleLayerVisible() {
        FrameLayer layer = current.currentLayer();
        current.checkpointStructure();
        layer.visible = !layer.visible;
        notifyFrameChanged();
    }
    public boolean toggleLayerVisible(int index) { boolean changed=current.toggleLayerVisible(index);if(changed){notifyFrameChanged();invalidate();}return changed; }
    public void toggleLayerLocked() {
        FrameLayer layer = current.currentLayer();
        current.checkpointStructure();
        layer.locked = !layer.locked;
        notifyFrameChanged();
    }
    public void setLayerOpacity(int opacity) {
        current.currentLayer().opacity = Math.max(0, Math.min(255, opacity));
        notifyFrameChanged();
    }
    public void checkpointLayerStructure(){current.checkpointStructure();}
    public boolean mergeLayerDown(){boolean ok=current.mergeLayerDown();if(ok)notifyFrameChanged();return ok;}
    public boolean copyCurrentLayerToFrame(int targetIndex){if(targetIndex<0||targetIndex>=frames.size())return false;AnimationFrame target=frames.get(targetIndex);if(target.layers.size()>=32)return false;target.checkpointStructure();FrameLayer copy=current.currentLayer().duplicate();int at=target.layers.size();target.layers.add(copy);target.selectedLayer=at;target.invalidatePreview();return true;}
    public boolean copyCurrentLayerToAdjacentFrame(int direction){return copyCurrentLayerToFrame(currentIndex+direction);}
    public boolean copyDrawingToPreviousFrame(){if(currentIndex<=0)return false;AnimationFrame destination=frames.get(currentIndex-1);destination.replaceDrawingFrom(current);selectFrame(currentIndex-1);return true;}

    public void setOnionSkin(boolean enabled) { onionSkin = enabled;if(enabled){preloadOnionFrames();trimWarmFrames();}invalidate(); }
    public boolean isOnionSkin() { return onionSkin; }
    public int onionPrevious(){return onionPrevious;} public int onionNext(){return onionNext;} public int onionAlpha(){return onionAlpha;} public int referenceAlpha(){return referenceAlpha;}
    public void setOnionRange(int previous, int next) {
        onionPrevious = Math.max(0, Math.min(5, previous));
        onionNext = Math.max(0, Math.min(5, next));
        if(onionSkin){preloadOnionFrames();trimWarmFrames();}
        invalidate();
    }
    public void setOnionAlpha(int alpha) { onionAlpha = Math.max(0, Math.min(255, alpha)); invalidate(); }
    public void setReferenceAlpha(int alpha) { referenceAlpha = Math.max(0, Math.min(255, alpha)); invalidate(); }
    public boolean undo() { boolean ok = current.undo(); if(ok){clearSelection();clearActiveShape();} notifyFrameChanged(); return ok; }
    public boolean redo() { boolean ok = current.redo(); if(ok){clearSelection();clearActiveShape();} notifyFrameChanged(); return ok; }
    public boolean canUndo() { return current != null && current.canUndo(); }
    public boolean canRedo() { return current != null && current.canRedo(); }

    public void resetTransform() {
        transforming = false;
        userScale = 1f;
        userRotation = 0f;
        userOffsetX = 0f;
        userOffsetY = 0f;
        postInvalidateOnAnimation();
    }

    private void notifyFrameChanged() {
        current.invalidatePreview();
        invalidate();
        if (listener != null) listener.onFrameChanged();
    }

    private boolean drawCachedLayers(Canvas canvas){
        int selected=current.selectedLayer;if(current.layers.size()<2||selected<0||selected>=current.layers.size())return false;long key=selected;
        for(int i=0;i<current.layers.size();i++)if(i!=selected)key=key*31+current.layers.get(i).renderVersion();
        if(staticLayerUnderlay==null||staticLayerOverlay==null||staticLayerFrame!=current||staticLayerKey!=key){
            if(staticLayerUnderlay!=null&&!staticLayerUnderlay.isRecycled())staticLayerUnderlay.recycle();if(staticLayerOverlay!=null&&!staticLayerOverlay.isRecycled())staticLayerOverlay.recycle();
            staticLayerUnderlay=Bitmap.createBitmap(canvasWidth(),canvasHeight(),Bitmap.Config.ARGB_8888);staticLayerOverlay=Bitmap.createBitmap(canvasWidth(),canvasHeight(),Bitmap.Config.ARGB_8888);
            Canvas below=new Canvas(staticLayerUnderlay),above=new Canvas(staticLayerOverlay);for(int i=0;i<selected;i++)current.layers.get(i).drawTo(below,bitmapPaint,255,true);for(int i=selected+1;i<current.layers.size();i++)current.layers.get(i).drawTo(above,bitmapPaint,255,true);staticLayerFrame=current;staticLayerKey=key;
        }
        bitmapPaint.setAlpha(255);bitmapPaint.setColorFilter(null);canvas.drawBitmap(staticLayerUnderlay,0,0,bitmapPaint);drawCurrentLayerPreview(canvas,current.layers.get(selected));bitmapPaint.setColorFilter(null);canvas.drawBitmap(staticLayerOverlay,0,0,bitmapPaint);return true;
    }
    private void drawCurrentLayerPreview(Canvas canvas,FrameLayer layer){if(liveLayerBitmapPreview!=null&&!liveLayerBitmapPreview.isRecycled()&&liveLayerPreviewFrame==current){bitmapPaint.setColorFilter(null);bitmapPaint.setAlpha(layer.opacity);canvas.drawBitmap(liveLayerBitmapPreview,null,new Rect(0,0,canvasWidth(),canvasHeight()),bitmapPaint);bitmapPaint.setAlpha(255);}else{bitmapPaint.setColorFilter(liveLayerFilter);layer.drawTo(canvas,bitmapPaint,255,true);bitmapPaint.setColorFilter(null);}}
    private void drawLayersWithFilterPreview(Canvas canvas){int selected=current.selectedLayer;for(int i=0;i<current.layers.size();i++){FrameLayer layer=current.layers.get(i);if(i==selected)drawCurrentLayerPreview(canvas,layer);else layer.drawTo(canvas,bitmapPaint,255,true);}bitmapPaint.setAlpha(255);bitmapPaint.setColorFilter(null);}

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        updateMatrices();
        canvas.save();
        canvas.concat(canvasToView);
        drawCanvasBackdrop(canvas);
        canvas.clipRect(0, 0, canvasWidth(), canvasHeight());
        Bitmap reference = current.isReferenceVisible() ? current.referenceBitmap() : null;
        if (reference != null) {
            bitmapPaint.setAlpha(referenceAlpha);
            canvas.drawBitmap(reference, 0, 0, bitmapPaint);
        }
        if (onionSkin) drawOnionFrames(canvas);
        bitmapPaint.setAlpha(255);
        if(transformPreviewActive&&(toolMode==ToolMode.IMAGE||toolMode==ToolMode.SELECT)&&selectionMeshSource!=null&&selectionMeshBase!=null)drawTransformPreview(canvas);else if(!drawCachedLayers(canvas))drawLayersWithFilterPreview(canvas);
        if(playbackMode)drawGrid(canvas);else drawWorkspaceOverlays(canvas);
        canvas.restore();
        if(!playbackMode&&!selection.isEmpty()){canvas.save();canvas.concat(canvasToView);drawSelectionOverlay(canvas);canvas.restore();}
        if(!playbackMode)drawToolCursor(canvas);
    }

    public void setPlaybackMode(boolean value){if(playbackMode==value)return;playbackMode=value;cursorVisible=false;invalidate();}

    private void drawWorkspaceOverlays(Canvas canvas) {
        cursorPaint.setAntiAlias(true); cursorPaint.setStyle(Paint.Style.STROKE);
        cursorPaint.setStrokeWidth(2f / Math.max(0.25f, userScale)); cursorPaint.setColor(StudioDesign.ACCENT);
        drawGrid(canvas);
        if (toolMode == ToolMode.SHAPE && toolGesture && !selectionScaling && !activeShape && !activeShapeRotating) {
            Paint preview = shapePaint(150); drawShape(canvas, toolStartX, toolStartY, toolEndX, toolEndY, preview);
        }
        if(toolMode==ToolMode.SHAPE&&activeShape){cursorPaint.setStyle(Paint.Style.STROKE);cursorPaint.setStrokeWidth(1.5f/Math.max(.25f,userScale));cursorPaint.setColor(StudioDesign.ACCENT);cursorPaint.setPathEffect(new DashPathEffect(new float[]{7f/Math.max(.25f,userScale),5f/Math.max(.25f,userScale)},0));float[] q=shapeControlPoints();Path outline=new Path();outline.moveTo(q[0],q[1]);for(int i=1;i<q.length/2;i++)outline.lineTo(q[i*2],q[i*2+1]);if(shapeType!=ShapeType.LINE&&shapeType!=ShapeType.ARROW)outline.close();canvas.drawPath(outline,cursorPaint);cursorPaint.setPathEffect(null);for(int i=0;i<q.length/2;i++)drawControlHandle(canvas,q[i*2],q[i*2+1],13f/Math.max(.25f,userScale),activeShapeHandle==i);float[] rp=shapeRotationPoint();canvas.drawLine(activeShapeBounds.centerX(),activeShapeBounds.centerY(),rp[0],rp[1],cursorPaint);drawControlHandle(canvas,rp[0],rp[1],14f/Math.max(.25f,userScale),activeShapeHandle==99);}
        if (!penAnchors.isEmpty()) {
            drawPenStyled(canvas,255,true);cursorPaint.setStrokeWidth(1.5f/Math.max(.25f,userScale));
            if(penClosed){RectF bounds=new RectF();penPath.computeBounds(bounds,true);cursorPaint.setStyle(Paint.Style.STROKE);cursorPaint.setStrokeWidth(1.2f/Math.max(.25f,userScale));cursorPaint.setColor(StudioDesign.ACCENT);cursorPaint.setPathEffect(new DashPathEffect(new float[]{8f/Math.max(.25f,userScale),6f/Math.max(.25f,userScale)},0));canvas.drawRect(bounds,cursorPaint);cursorPaint.setPathEffect(null);}
            for(int i=0;i<penAnchors.size();i++){PenNode n=penAnchors.get(i);if(i==selectedPenNode&&n.smooth){cursorPaint.setStyle(Paint.Style.STROKE);cursorPaint.setColor(StudioDesign.ACCENT);canvas.drawLine(n.x+n.inX,n.y+n.inY,n.x+n.outX,n.y+n.outY,cursorPaint);cursorPaint.setStyle(Paint.Style.FILL);canvas.drawCircle(n.x+n.inX,n.y+n.inY,6f/Math.max(.25f,userScale),cursorPaint);canvas.drawCircle(n.x+n.outX,n.y+n.outY,6f/Math.max(.25f,userScale),cursorPaint);}cursorPaint.setStyle(Paint.Style.FILL);cursorPaint.setColor(i==selectedPenNode?StudioDesign.WARNING:StudioDesign.TEXT_PRIMARY);canvas.drawCircle(n.x,n.y,7f/Math.max(.25f,userScale),cursorPaint);}
        }
    }

    private void beginTransformPreview(){if((toolMode!=ToolMode.IMAGE&&toolMode!=ToolMode.SELECT)||selectionAllLayers||selectionMeshSource==null||selectionMeshBase==null)return;transformPreviewActive=true;setTransformPreview(selection,selectionAngle);}
    private void setTransformPreview(RectF rect,float angle){imagePreviewRect.set(rect);selection.set(rect);float[] v=imagePreviewVertices;v[0]=rect.left;v[1]=rect.top;v[2]=rect.right;v[3]=rect.top;v[4]=rect.left;v[5]=rect.bottom;v[6]=rect.right;v[7]=rect.bottom;if(Math.abs(angle)>.001f){Matrix rotation=new Matrix();rotation.setRotate(angle,rect.centerX(),rect.centerY());rotation.mapPoints(v);}selectionPath.reset();selectionPath.moveTo(v[0],v[1]);selectionPath.lineTo(v[2],v[3]);selectionPath.lineTo(v[6],v[7]);selectionPath.lineTo(v[4],v[5]);selectionPath.close();selectionContentPath.set(selectionPath);postInvalidateOnAnimation();}
    private void drawTransformPreview(Canvas canvas){int selected=current.selectedLayer;for(int i=0;i<current.layers.size();i++){FrameLayer layer=current.layers.get(i);if(i!=selected){layer.drawTo(canvas,bitmapPaint,255,true);continue;}bitmapPaint.setAlpha(layer.opacity);canvas.drawBitmap(selectionMeshBase,0,0,bitmapPaint);Paint filtered=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG|Paint.DITHER_FLAG);filtered.setAlpha(layer.opacity);canvas.drawBitmapMesh(selectionMeshSource,1,1,imagePreviewVertices,0,null,0,filtered);}bitmapPaint.setAlpha(255);}
    private void commitTransformPreview(){if(!transformPreviewActive)return;RectF dirty=new RectF();transformOriginalPath.computeBounds(dirty,true);RectF targetBounds=new RectF();selectionPath.computeBounds(targetBounds,true);dirty.union(targetBounds);current.checkpointRegion(dirty.left,dirty.top,dirty.right,dirty.bottom);transformPreviewActive=false;applyScale(new RectF(imagePreviewRect));}
    private void checkpointTransformIfImmediate(){if(selectionAllLayers||transformMode==TransformMode.DISTORT||transformMode==TransformMode.WARP)current.checkpoint();}

    private void drawSelectionOverlay(Canvas canvas){cursorPaint.setAntiAlias(true);cursorPaint.setStyle(Paint.Style.STROKE);cursorPaint.setColor(withAlpha(StudioDesign.BG_APP,220));cursorPaint.setStrokeWidth(3f/Math.max(.25f,userScale));canvas.drawPath(selectionPath,cursorPaint);cursorPaint.setColor(StudioDesign.ACCENT);cursorPaint.setStrokeWidth(1.4f/Math.max(.25f,userScale));cursorPaint.setPathEffect(new DashPathEffect(new float[]{7f/Math.max(.25f,userScale),5f/Math.max(.25f,userScale)},0));canvas.drawPath(selectionPath,cursorPaint);cursorPaint.setPathEffect(null);drawTransformHandles(canvas);}

    private void drawTransformHandles(Canvas canvas) {
        cursorPaint.setStyle(Paint.Style.FILL);cursorPaint.setColor(StudioDesign.ACCENT);
        if(activeText&&toolMode==ToolMode.TEXT){float[] p=textHandlePoints();for(int i=0;i<4;i++)drawControlHandle(canvas,p[i*2],p[i*2+1],13f/Math.max(.25f,userScale),selectionHandleIndex==i);cursorPaint.setStyle(Paint.Style.STROKE);cursorPaint.setStrokeWidth(2f/Math.max(.25f,userScale));cursorPaint.setColor(StudioDesign.ACCENT);canvas.drawLine(p[8],p[9],p[10],p[11],cursorPaint);drawControlHandle(canvas,p[10],p[11],14f/Math.max(.25f,userScale),selectionRotating);return;}
        float[] points=selectionControlPoints();int handles=(points.length-4)/2;
        if(transformMode==TransformMode.WARP){cursorPaint.setStyle(Paint.Style.STROKE);cursorPaint.setStrokeWidth(1f/Math.max(.25f,userScale));for(int row=0;row<4;row++)for(int col=0;col<3;col++){int a=(row*4+col)*2,b=a+2;canvas.drawLine(points[a],points[a+1],points[b],points[b+1],cursorPaint);}for(int col=0;col<4;col++)for(int row=0;row<3;row++){int a=(row*4+col)*2,b=a+8;canvas.drawLine(points[a],points[a+1],points[b],points[b+1],cursorPaint);}}
        for(int i=0;i<handles;i++)drawControlHandle(canvas,points[i*2],points[i*2+1],12.5f/Math.max(.25f,userScale),selectionHandleIndex==i);
        int connector=handles*2;cursorPaint.setStyle(Paint.Style.STROKE);cursorPaint.setStrokeWidth(2f/Math.max(.25f,userScale));cursorPaint.setColor(StudioDesign.ACCENT);canvas.drawLine(points[connector],points[connector+1],points[connector+2],points[connector+3],cursorPaint);drawControlHandle(canvas,points[connector+2],points[connector+3],14f/Math.max(.25f,userScale),selectionRotating);
    }

    private void drawControlHandle(Canvas canvas,float x,float y,float radius,boolean active){cursorPaint.setStyle(Paint.Style.FILL);cursorPaint.setColor(active?StudioDesign.ACCENT:StudioDesign.SURFACE_1);canvas.drawCircle(x,y,radius,cursorPaint);cursorPaint.setStyle(Paint.Style.STROKE);cursorPaint.setStrokeWidth(1.5f/Math.max(.25f,userScale));cursorPaint.setColor(active?StudioDesign.TEXT_PRIMARY:StudioDesign.ACCENT);canvas.drawCircle(x,y,radius,cursorPaint);}

    private float[] textHandlePoints(){float[] p={selection.left,selection.top,selection.right,selection.top,selection.right,selection.bottom,selection.left,selection.bottom,selection.centerX(),selection.top,selection.centerX(),selection.top-42f/Math.max(.25f,userScale)};Matrix m=new Matrix();m.setRotate(activeTextAngle,selection.centerX(),selection.centerY());m.mapPoints(p);return p;}
    private float[] selectionControlPoints(){
        float l=selection.left,t=selection.top,r=selection.right,b=selection.bottom,cx=selection.centerX(),cy=selection.centerY();
        float[] p;
        if(transformMode==TransformMode.STANDARD){
            p=new float[]{l,t,r,t,r,b,l,b,cx,t,cx,t-42f/Math.max(.25f,userScale)};
        }else if(transformMode==TransformMode.FREE){
            p=new float[]{l,t,cx,t,r,t,r,cy,r,b,cx,b,l,b,l,cy,cx,t,cx,t-42f/Math.max(.25f,userScale)};
        }else if(transformMode==TransformMode.DISTORT){
            p=new float[20];int[] order={0,1,2,5,8,7,6,3};int at=0;
            if(selectionMesh!=null)for(int index:order){p[at++]=selectionMesh[index*2];p[at++]=selectionMesh[index*2+1];}
            else{float[] boundary={l,t,cx,t,r,t,r,cy,r,b,cx,b,l,b,l,cy};System.arraycopy(boundary,0,p,0,16);at=16;}
            RectF bounds=selectionMesh!=null?selectionMeshLocalBounds():selection;p[at++]=bounds.centerX();p[at++]=bounds.top;p[at++]=bounds.centerX();p[at]=bounds.top-42f/Math.max(.25f,userScale);
        }else{
            p=new float[36];int at=0;
            if(selectionMesh!=null){System.arraycopy(selectionMesh,0,p,0,32);at=32;}
            else for(int row=0;row<4;row++)for(int col=0;col<4;col++){p[at++]=l+selection.width()*col/3f;p[at++]=t+selection.height()*row/3f;}
            RectF bounds=selectionMesh!=null?selectionMeshLocalBounds():selection;p[at++]=bounds.centerX();p[at++]=bounds.top;p[at++]=bounds.centerX();p[at]=bounds.top-42f/Math.max(.25f,userScale);
        }
        Matrix m=new Matrix();m.setRotate(selectionAngle,selection.centerX(),selection.centerY());m.mapPoints(p);return p;
    }

    private void drawGrid(Canvas canvas) {
        if (gridMode == GridMode.NONE) return;
        cursorPaint.setColor(withAlpha(StudioDesign.ACCENT, 62)); cursorPaint.setStrokeWidth(.85f / Math.max(0.25f, userScale));
        if (gridMode == GridMode.THIRDS) {
            for (int i = 1; i < 3; i++) { canvas.drawLine(canvasWidth() * i / 3f, 0, canvasWidth() * i / 3f, canvasHeight(), cursorPaint); canvas.drawLine(0, canvasHeight() * i / 3f, canvasWidth(), canvasHeight() * i / 3f, cursorPaint); }
            return;
        }
        int step = gridMode == GridMode.SMALL ? 50 : 120;
        for (int x = step; x < canvasWidth(); x += step) canvas.drawLine(x, 0, x, canvasHeight(), cursorPaint);
        for (int y = step; y < canvasHeight(); y += step) canvas.drawLine(0, y, canvasWidth(), y, cursorPaint);
    }

    private void drawToolCursor(Canvas canvas) {
        if (!cursorVisible) return;
        float density=getResources().getDisplayMetrics().density;
        cursorPoint[0]=cursorCanvasX;cursorPoint[1]=cursorCanvasY;canvasToView.mapPoints(cursorPoint);float[] point=cursorPoint;
        if (toolMode == ToolMode.EYEDROPPER) {
            canvas.save(); canvas.translate(point[0], point[1]);
            float panelLeft=point[0]+160*density>getWidth()?-150*density:45*density,panelRight=point[0]+160*density>getWidth()?-45*density:150*density;float panelTop=point[1]-46*density<0?20*density:-42*density,panelBottom=panelTop+77*density;
            cursorPaint.setStyle(Paint.Style.STROKE);cursorPaint.setStrokeWidth(4f*density);cursorPaint.setColor(withAlpha(StudioDesign.BG_APP,215));
            canvas.drawLine(-24*density,24*density,20*density,-20*density,cursorPaint);canvas.drawCircle(27*density,-27*density,13*density,cursorPaint);
            cursorPaint.setStrokeWidth(2f*density);cursorPaint.setColor(StudioDesign.TEXT_PRIMARY);canvas.drawLine(-24*density,24*density,20*density,-20*density,cursorPaint);canvas.drawCircle(27*density,-27*density,13*density,cursorPaint);
            cursorPaint.setStyle(Paint.Style.FILL);cursorPaint.setColor(cursorSampleColor);canvas.drawRoundRect(panelLeft,panelTop,panelRight,panelBottom,12*density,12*density,cursorPaint);
            cursorPaint.setStyle(Paint.Style.STROKE);cursorPaint.setStrokeWidth(2f*density);cursorPaint.setColor(StudioDesign.TEXT_PRIMARY);canvas.drawRoundRect(panelLeft,panelTop,panelRight,panelBottom,12*density,12*density,cursorPaint);
            canvas.restore(); return;
        }
        if (toolMode != ToolMode.BRUSH) return;
        canvasToView.getValues(matrixValues);
        float scale = (float) Math.hypot(matrixValues[Matrix.MSCALE_X], matrixValues[Matrix.MSKEW_Y]);
        // Cursor represents the configured physical diameter. Keeping it pressure-
        // independent prevents Xiaomi stylus hover/contact size jumps.
        float pressureFactor=cursorHovering?1f:StampBrushEngine.footprintFactor(brush(),cursorPressure);float halfW = Math.max(4f*density, brush().size * pressureFactor * scale * 0.5f);
        float halfH = halfW * Math.max(0.08f, Math.min(1f, brush().roundness));
        canvas.save(); canvas.translate(point[0], point[1]); canvas.rotate(userRotation + brush().angle);
        RectF outline = new RectF(-halfW, -halfH, halfW, halfH);
        cursorPaint.setStyle(Paint.Style.STROKE);cursorPaint.setStrokeWidth(4f*density);cursorPaint.setColor(withAlpha(StudioDesign.BG_APP,215));canvas.drawOval(outline,cursorPaint);
        cursorPaint.setStrokeWidth(2f*density);cursorPaint.setColor(StudioDesign.TEXT_PRIMARY);canvas.drawOval(outline,cursorPaint);canvas.restore();
    }

    private void drawCanvasBackdrop(Canvas canvas) {
        framePaint.setStyle(Paint.Style.FILL);
        framePaint.setColor(StudioDesign.TEXT_PRIMARY);
        framePaint.clearShadowLayer();
        canvas.drawRect(0, 0, canvasWidth(), canvasHeight(), framePaint);
        if(checkerShader==null){Bitmap tile=Bitmap.createBitmap(64,64,Bitmap.Config.RGB_565);Canvas tc=new Canvas(tile);Paint tp=new Paint();tp.setColor(Color.rgb(250,250,252));tc.drawRect(0,0,64,64,tp);tp.setColor(Color.rgb(237,238,242));tc.drawRect(32,0,64,32,tp);tc.drawRect(0,32,32,64,tp);checkerShader=new BitmapShader(tile,Shader.TileMode.REPEAT,Shader.TileMode.REPEAT);}
        checkerPaint.setStyle(Paint.Style.FILL);checkerPaint.setShader(checkerShader);canvas.drawRect(0,0,canvasWidth(),canvasHeight(),checkerPaint);checkerPaint.setShader(null);
        framePaint.setStyle(Paint.Style.STROKE);
        framePaint.setStrokeWidth(2f / Math.max(0.25f, userScale));
        framePaint.setColor(withAlpha(StudioDesign.BORDER_STRONG, 210));
        canvas.drawRect(0, 0, canvasWidth(), canvasHeight(), framePaint);
    }

    private static int withAlpha(int color,int alpha) {
        return Color.argb(Math.max(0,Math.min(255,alpha)),Color.red(color),Color.green(color),Color.blue(color));
    }

    private void drawOnionFrames(Canvas canvas) {
        for (int distance = onionPrevious; distance >= 1; distance--) {
            int index = currentIndex - distance;
            if (index < 0) continue;
            bitmapPaint.setAlpha(Math.max(6, onionAlpha / distance));
            frames.get(index).drawOnionLayers(canvas, bitmapPaint, Math.max(6, onionAlpha / distance));
        }
        for (int distance = onionNext; distance >= 1; distance--) {
            int index = currentIndex + distance;
            if (index >= frames.size()) continue;
            bitmapPaint.setAlpha(Math.max(5, (onionAlpha * 3 / 4) / distance));
            frames.get(index).drawOnionLayers(canvas, bitmapPaint, Math.max(5, (onionAlpha * 3 / 4) / distance));
        }
    }

    private void updateMatrices() {
        float cw = canvasWidth();
        float ch = canvasHeight();
        int vw=getWidth(),vh=getHeight(),icw=Math.round(cw),ich=Math.round(ch);
        if(matrixValid&&matrixViewWidth==vw&&matrixViewHeight==vh&&matrixCanvasWidth==icw&&matrixCanvasHeight==ich&&matrixScale==userScale&&matrixRotation==userRotation&&matrixOffsetX==userOffsetX&&matrixOffsetY==userOffsetY)return;
        matrixValid=true;matrixViewWidth=vw;matrixViewHeight=vh;matrixCanvasWidth=icw;matrixCanvasHeight=ich;matrixScale=userScale;matrixRotation=userRotation;matrixOffsetX=userOffsetX;matrixOffsetY=userOffsetY;
        float baseScale = Math.min(getWidth() / cw, getHeight() / ch) * 0.94f;
        canvasToView.reset();
        canvasToView.postTranslate(-cw / 2f, -ch / 2f);
        canvasToView.postScale(baseScale * userScale, baseScale * userScale);
        canvasToView.postRotate(userRotation);
        canvasToView.postTranslate(getWidth() / 2f + userOffsetX, getHeight() / 2f + userOffsetY);
        canvasToView.invert(viewToCanvas);
        destination.set(0, 0, cw, ch);
        canvasToView.mapRect(destination);
    }

    @Override public boolean onTouchEvent(MotionEvent event) {
        if (!isEnabled()) return false;
        updateMatrices();
        int action = event.getActionMasked();

        if (!allowFingerDrawing && event.getToolType(0) == MotionEvent.TOOL_TYPE_FINGER) {
            if (action == MotionEvent.ACTION_POINTER_DOWN && event.getPointerCount() >= 2) { fingerPanning = false; beginTransform(event); return true; }
            if (action == MotionEvent.ACTION_MOVE && transforming && event.getPointerCount() >= 2) { updateTransform(event); return true; }
            if (action == MotionEvent.ACTION_DOWN) {
                fingerPanning = true; gestureMidX = event.getX(); gestureMidY = event.getY();
                gestureStartOffsetX = userOffsetX; gestureStartOffsetY = userOffsetY; return true;
            }
            if (action == MotionEvent.ACTION_MOVE && fingerPanning) {
                userOffsetX = gestureStartOffsetX + event.getX() - gestureMidX;
                userOffsetY = gestureStartOffsetY + event.getY() - gestureMidY; postInvalidateOnAnimation(); return true;
            }
            if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL || action == MotionEvent.ACTION_POINTER_UP) {
                fingerPanning = false; transforming = false; return true;
            }
            return true;
        }

        if (action == MotionEvent.ACTION_POINTER_DOWN && event.getPointerCount() >= 2) {
            if (drawing) {
                if (drawingToolType == MotionEvent.TOOL_TYPE_STYLUS || drawingToolType == MotionEvent.TOOL_TYPE_ERASER) return true;
                brushEngine.cancel(); drawing = false; current.undo(); current.invalidatePreview(); invalidate();
            }
            beginTransform(event);
            return true;
        }
        if (action == MotionEvent.ACTION_MOVE && transforming && event.getPointerCount() >= 2) {
            updateTransform(event);
            return true;
        }
        if (action == MotionEvent.ACTION_POINTER_UP) {
            transforming = false;
            return true;
        }
        if (transforming) return true;

        touchPoint[0]=event.getX();touchPoint[1]=event.getY();viewToCanvas.mapPoints(touchPoint);
        float x = touchPoint[0];
        float y = touchPoint[1];
        cursorCanvasX = x; cursorCanvasY = y; cursorVisible = true; cursorHovering = false; cursorPressure = event.getPressure();
        boolean inside = x >= 0 && y >= 0 && x < canvasWidth() && y < canvasHeight();
        if (inside && toolMode == ToolMode.EYEDROPPER) cursorSampleColor = sampleColor((int) x, (int) y);
        if (toolMode != ToolMode.BRUSH && toolMode != ToolMode.EYEDROPPER)
            return handleEditTool(action, x, y, inside);

        switch (action) {
            case MotionEvent.ACTION_DOWN:
                if (toolMode == ToolMode.EYEDROPPER) {
                    if (inside && listener != null) listener.onColorSampled(sampleColor((int) x, (int) y), false);
                    return inside;
                }
                if (!inside || current.currentLayer().locked) return false;
                if(!current.currentLayer().visible){android.widget.Toast.makeText(getContext(),"该图层已隐藏",android.widget.Toast.LENGTH_SHORT).show();return true;}
                long now = System.currentTimeMillis();
                boolean mergeRapidDots = lastStrokeWasTap && now - lastStrokeEndMs < 450
                        && lastStrokeFrame == current && lastStrokeLayer == current.selectedLayer;
                float undoRadius=brushUndoRadius();if (!mergeRapidDots) current.beginTileCheckpoint(x,y,undoRadius);else current.extendTileCheckpoint(x,y,undoRadius);
                drawing = true;
                strokeTravel = 0f;
                smoothingStrokePoints.clear();
                if(silkySmoothing&&brush().type!=BrushSettings.Type.ERASER){if(smoothingStrokeSnapshot!=null&&!smoothingStrokeSnapshot.isRecycled())smoothingStrokeSnapshot.recycle();smoothingStrokeSnapshot=current.currentLayer().bitmap().copy(Bitmap.Config.ARGB_8888,true);smoothingStrokePoints.add(new SmoothPoint(x,y,event.getPressure()));}
                drawingToolType = event.getToolType(0);
                lastX = x;
                lastY = y;
                lastPressure = event.getPressure();
                brushEngine.begin(new Canvas(current.currentLayer().editBitmap()),brush(),x,y,event.getPressure(),event.getAxisValue(MotionEvent.AXIS_TILT),event.getAxisValue(MotionEvent.AXIS_ORIENTATION));
                invalidate();
                return true;
            case MotionEvent.ACTION_MOVE:
                if (toolMode == ToolMode.EYEDROPPER) {
                    if (inside && listener != null) listener.onColorSampled(sampleColor((int) x, (int) y), false);
                    invalidate();
                    return true;
                }
                if (!drawing) return false;
                strokeTravel += (float)Math.hypot(x-lastX,y-lastY);
                int history = event.getHistorySize();
                int historyStride = Math.max(1, (history + 1) / 2);
                for (int i = historyStride - 1; i < history; i += historyStride) {
                    touchPoint[0]=event.getHistoricalX(i);touchPoint[1]=event.getHistoricalY(i);viewToCanvas.mapPoints(touchPoint);
                    current.extendTileCheckpointSegment(lastX,lastY,touchPoint[0],touchPoint[1],brushUndoRadius());
                    brushEngine.move(touchPoint[0],touchPoint[1],event.getHistoricalPressure(i),event.getHistoricalAxisValue(MotionEvent.AXIS_TILT,i),event.getHistoricalAxisValue(MotionEvent.AXIS_ORIENTATION,i));
                    lastX = touchPoint[0];
                    lastY = touchPoint[1];
                    lastPressure = event.getHistoricalPressure(i);
                    if(silkySmoothing&&brush().type!=BrushSettings.Type.ERASER)addSmoothingPoint(touchPoint[0],touchPoint[1],event.getHistoricalPressure(i));
                }
                current.extendTileCheckpointSegment(lastX,lastY,x,y,brushUndoRadius());brushEngine.move(x,y,event.getPressure(),event.getAxisValue(MotionEvent.AXIS_TILT),event.getAxisValue(MotionEvent.AXIS_ORIENTATION));
                lastX = x;
                lastY = y;
                lastPressure = event.getPressure();
                if(silkySmoothing&&brush().type!=BrushSettings.Type.ERASER)addSmoothingPoint(x,y,event.getPressure());
                postInvalidateOnAnimation();
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                if (toolMode == ToolMode.EYEDROPPER) {
                    if (inside && listener != null) listener.onColorSampled(sampleColor((int) x, (int) y), true);
                    return true;
                }
                if (drawing) { if(silkySmoothing&&brush().type!=BrushSettings.Type.ERASER)addSmoothingPoint(x,y,event.getPressure());finishStroke(true); return true; }
                break;
        }
        return true;
    }

    private float brushUndoRadius(){return Math.max(10f,brush().size*1.8f+12f);}

    private boolean handleEditTool(int action, float x, float y, boolean inside) {
        if(toolMode==ToolMode.PEN)return handlePenTouch(action,x,y,inside);
        if (action == MotionEvent.ACTION_DOWN) {
            boolean outsideSelectionInteraction=toolMode==ToolMode.SELECT||(!selection.isEmpty()&&(toolMode==ToolMode.IMAGE||toolMode==ToolMode.TEXT));
            if (!inside&&!outsideSelectionInteraction) return false;
            if(!current.currentLayer().visible){android.widget.Toast.makeText(getContext(),"该图层已隐藏",android.widget.Toast.LENGTH_SHORT).show();return true;}
            if (toolMode == ToolMode.FILL) {
                current.checkpoint(); floodFill(current.currentLayer().editBitmap(), (int) x, (int) y, fillColor); finishToolEdit(); return true;
            }
            if (toolMode == ToolMode.TEXT) {
                if (activeText && !selection.isEmpty()) {
                    float hit=34f/Math.max(.25f,userScale);float[] hp=textHandlePoints();if(Math.hypot(x-hp[10],y-hp[11])<=hit){selectionRotating=true;selectionMoving=false;selectionScaling=false;toolGesture=true;toolStartX=toolEndX=x;toolStartY=toolEndY=y;rotateStartPointer=(float)Math.toDegrees(Math.atan2(y-selection.centerY(),x-selection.centerX()));rotateStartValue=activeTextAngle;return true;}
                    int corner=-1;for(int i=0;i<4;i++)if(Math.hypot(x-hp[i*2],y-hp[i*2+1])<=hit){corner=i;break;}boolean nearLeft=corner==0||corner==3,nearRight=corner==1||corner==2,nearTop=corner==0||corner==1,nearBottom=corner==2||corner==3;
                    if((nearLeft||nearRight)&&(nearTop||nearBottom)){current.checkpoint();scaleOriginalSelection.set(selection);activeTextScaleStartSize=activeTextSize;scaleAnchorX=nearLeft?selection.right:selection.left;scaleAnchorY=nearTop?selection.bottom:selection.top;selectionScaling=true;selectionMoving=false;toolStartX=toolEndX=x;toolStartY=toolEndY=y;toolGesture=true;return true;}
                    float[] local={x,y};Matrix inverse=new Matrix(),rotation=new Matrix();rotation.setRotate(activeTextAngle,selection.centerX(),selection.centerY());rotation.invert(inverse);inverse.mapPoints(local);if(selection.contains(local[0],local[1])){current.checkpoint();activeTextMoveStartX=activeTextX;activeTextMoveStartY=activeTextY;scaleOriginalSelection.set(selection);selectionMoving=true;selectionScaling=false;toolStartX=toolEndX=x;toolStartY=toolEndY=y;toolGesture=true;return true;}
                }
                if (inside&&listener != null) listener.onTextRequested(x, y); return inside;
            }
            if(toolMode==ToolMode.SHAPE&&activeShape){float hit=34f/Math.max(.25f,userScale);float[] rp=shapeRotationPoint();if(Math.hypot(x-rp[0],y-rp[1])<=hit){current.checkpoint();activeShapeHandle=99;activeShapeRotating=true;activeShapeRotateStartPoints=activeShapePoints.clone();activeShapeRotateCenterX=activeShapeBounds.centerX();activeShapeRotateCenterY=activeShapeBounds.centerY();activeShapeRotatePointer=(float)Math.atan2(y-activeShapeRotateCenterY,x-activeShapeRotateCenterX);toolGesture=true;return true;}float[] c=shapeControlPoints();for(int i=0;i<c.length/2;i++)if(Math.hypot(x-c[i*2],y-c[i*2+1])<=hit){current.checkpoint();activeShapeHandle=i;selectionScaling=true;toolStartX=toolEndX=x;toolStartY=toolEndY=y;toolGesture=true;return true;}clearActiveShape();}
            toolStartX = toolEndX = x; toolStartY = toolEndY = y; toolGesture = true;
            if (toolMode == ToolMode.SHAPE) {current.checkpoint();activeShapeBase=current.currentLayer().bitmap().copy(Bitmap.Config.ARGB_8888,true);}
            if (toolMode == ToolMode.SELECT || toolMode == ToolMode.IMAGE) {
                if(!selection.isEmpty()){float hit=34f/Math.max(.25f,userScale);float[] controls=selectionControlPoints();int handles=(controls.length-4)/2;if(Math.hypot(x-controls[handles*2+2],y-controls[handles*2+3])<=hit){checkpointTransformIfImmediate();moveOriginal=snapshotTransformObject();scaleOriginalSelection.set(selection);transformOriginalPath.set(selectionPath);transformOriginalContentPath.set(selectionContentPath);selectionRotating=true;selectionScaling=false;selectionMoving=false;toolGesture=true;selectionPointerStart=(float)Math.toDegrees(Math.atan2(y-selection.centerY(),x-selection.centerX()));selectionRotateStart=selectionAngle;if(!selectionAllLayers){if(selectionMeshSource==null||selectionMeshBase==null)prepareRectTransformSource();beginTransformPreview();}invalidate();return true;}selectionHandleIndex=hitSelectionHandle(x,y,hit);if(selectionHandleIndex>=0){checkpointTransformIfImmediate();moveOriginal=snapshotTransformObject();scaleOriginalSelection.set(selection);transformOriginalPath.set(selectionPath);transformOriginalContentPath.set(selectionContentPath);float[] local=mapCanvasToSelectionLocal(x,y);scaleAnchorX=local[0]<selection.centerX()?selection.right:selection.left;scaleAnchorY=local[1]<selection.centerY()?selection.bottom:selection.top;if(transformMode==TransformMode.DISTORT||transformMode==TransformMode.WARP){if(!hasCompatibleSelectionMesh())prepareSelectionMesh();}else if(selectionMeshSource==null||selectionMeshBase==null)prepareRectTransformSource();selectionScaling=true;selectionMoving=false;selectionRotating=false;toolStartX=toolEndX=x;toolStartY=toolEndY=y;toolGesture=true;if(!selectionAllLayers&&transformMode!=TransformMode.DISTORT&&transformMode!=TransformMode.WARP)beginTransformPreview();return true;}}
                float[] localPoint={x,y};Matrix inv=new Matrix(),rot=new Matrix();rot.setRotate(selectionAngle,selection.centerX(),selection.centerY());rot.invert(inv);inv.mapPoints(localPoint);if (!selection.isEmpty() && selection.contains(localPoint[0],localPoint[1])) {
                    checkpointTransformIfImmediate(); moveOriginal = snapshotTransformObject();scaleOriginalSelection.set(selection);transformOriginalPath.set(selectionPath);transformOriginalContentPath.set(selectionContentPath);selectionGestureStartOffsetX=selectionObjectOffsetX;selectionGestureStartOffsetY=selectionObjectOffsetY;if(!selectionAllLayers&&(selectionMeshSource==null||selectionMeshBase==null))prepareRectTransformSource();selectionMoveStartMesh=selectionMesh==null?null:selectionMesh.clone(); selectionMoving = true;if(!selectionAllLayers)beginTransformPreview();
                } else if (toolMode == ToolMode.SELECT) {
                    clearSelection(); selectionPath.moveTo(x, y); selection.set(x, y, x, y); selectionMoving = false;
                } else {
                    toolGesture = false;
                }
            }
            invalidate(); return true;
        }
        if (action == MotionEvent.ACTION_MOVE && toolGesture) {
            toolEndX = x; toolEndY = y;
            if((toolMode==ToolMode.IMAGE||toolMode==ToolMode.SELECT)&&transformPreviewActive){
                if(selectionRotating){float now=(float)Math.toDegrees(Math.atan2(y-scaleOriginalSelection.centerY(),x-scaleOriginalSelection.centerX()));selectionAngle=selectionRotateStart+now-selectionPointerStart;setTransformPreview(scaleOriginalSelection,selectionAngle);return true;}
                if(selectionScaling){float[] local=mapCanvasToSelectionLocal(x,y);RectF target=transformMode==TransformMode.STANDARD?standardSelectionTarget(selectionHandleIndex,local[0],local[1]):freeSelectionTarget(selectionHandleIndex,local[0],local[1]);if(target.width()>=5&&target.height()>=5)setTransformPreview(target,selectionAngle);return true;}
                if(selectionMoving){RectF target=new RectF(scaleOriginalSelection);target.offset(toolEndX-toolStartX,toolEndY-toolStartY);setTransformPreview(target,selectionAngle);return true;}
            }
            // MotionEvent can arrive at 120–240 Hz. Full-canvas bitmap transforms faster than
            // the display refresh only waste work and cause a growing input backlog.
            if((toolMode==ToolMode.IMAGE||toolMode==ToolMode.SELECT)&&(selectionMoving||selectionScaling||selectionRotating)){
                long now=System.nanoTime();if(now-lastTransformRenderNanos<16_000_000L){postInvalidateOnAnimation();return true;}lastTransformRenderNanos=now;
            }
            if((toolMode==ToolMode.SELECT||toolMode==ToolMode.IMAGE)&&selectionRotating){float now=(float)Math.toDegrees(Math.atan2(y-scaleOriginalSelection.centerY(),x-scaleOriginalSelection.centerX()));applySelectionRotation(selectionRotateStart+now-selectionPointerStart);invalidate();return true;}
            if(toolMode==ToolMode.SHAPE&&activeShapeRotating){rotateActiveShape((float)Math.atan2(y-activeShapeRotateCenterY,x-activeShapeRotateCenterX)-activeShapeRotatePointer);renderActiveShape();invalidate();return true;}
            if(toolMode==ToolMode.SHAPE&&selectionScaling){activeShapePoints[activeShapeHandle*2]=x;activeShapePoints[activeShapeHandle*2+1]=y;updateActiveShapeBounds();renderActiveShape();invalidate();return true;}
            if((toolMode==ToolMode.SELECT||toolMode==ToolMode.IMAGE)&&selectionScaling){if(transformMode==TransformMode.DISTORT||transformMode==TransformMode.WARP)applyMeshHandle(selectionHandleIndex,x,y);else{float[] local=mapCanvasToSelectionLocal(x,y);RectF target=transformMode==TransformMode.STANDARD?standardSelectionTarget(selectionHandleIndex,local[0],local[1]):freeSelectionTarget(selectionHandleIndex,local[0],local[1]);if(target.width()>=5&&target.height()>=5)applyScale(target);}invalidate();return true;}
            if(toolMode==ToolMode.TEXT&&selectionRotating){float now=(float)Math.toDegrees(Math.atan2(y-selection.centerY(),x-selection.centerX()));activeTextAngle=rotateStartValue+now-rotateStartPointer;renderActiveText();return true;}
            if(toolMode==ToolMode.TEXT&&selectionScaling){RectF target=proportionalTarget(x,y);if(target.width()>=8&&target.height()>=8){float ratio=target.width()/Math.max(1f,scaleOriginalSelection.width());activeTextSize=activeTextScaleStartSize*ratio;activeTextX=target.left;activeTextY=target.top+activeTextSize;renderActiveText();}invalidate();return true;}
            if(toolMode==ToolMode.TEXT&&selectionMoving){moveActiveTextPreview(toolEndX-toolStartX,toolEndY-toolStartY);invalidate();return true;}
            if ((toolMode == ToolMode.SELECT || toolMode == ToolMode.IMAGE) && selectionMoving) moveActiveSelectionPreview(toolEndX-toolStartX,toolEndY-toolStartY);
            else if (toolMode == ToolMode.SELECT) updateSelectionPath(x, y);
            invalidate(); return true;
        }
        if ((action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) && toolGesture) {
            toolEndX = x; toolEndY = y;
            if((toolMode==ToolMode.IMAGE||toolMode==ToolMode.SELECT)&&transformPreviewActive){commitTransformPreview();finishToolEdit();toolGesture=false;selectionMoving=false;selectionScaling=false;selectionRotating=false;selectionHandleIndex=-1;selectionMoveStartMesh=null;if(moveOriginal!=null){moveOriginal.recycle();moveOriginal=null;}invalidate();return true;}
            if(toolMode==ToolMode.TEXT&&(selectionMoving||selectionScaling||selectionRotating)){
                if(selectionMoving)moveActiveTextPreview(toolEndX-toolStartX,toolEndY-toolStartY);
                else if(selectionScaling){RectF target=proportionalTarget(x,y);if(target.width()>=8&&target.height()>=8){float ratio=target.width()/Math.max(1f,scaleOriginalSelection.width());activeTextSize=activeTextScaleStartSize*ratio;activeTextX=target.left;activeTextY=target.top+activeTextSize;renderActiveText();}}finishToolEdit();
            } else if (toolMode == ToolMode.SHAPE) {
                if(selectionScaling||activeShapeRotating)renderActiveShape();else{initializeActiveShape(toolStartX,toolStartY,toolEndX,toolEndY);renderActiveShape();}activeShapeRotating=false; finishToolEdit();
            } else if((toolMode==ToolMode.SELECT||toolMode==ToolMode.IMAGE)&&(selectionScaling||selectionRotating)){finishToolEdit();
            } else if ((toolMode == ToolMode.SELECT || toolMode == ToolMode.IMAGE) && selectionMoving) {
                float dx=toolEndX-toolStartX,dy=toolEndY-toolStartY;
                moveActiveSelectionPreview(dx,dy);
                finishToolEdit();
            } else if (toolMode == ToolMode.SELECT) {updateSelectionPath(x, y);updateSelectionContentClip();}
            toolGesture = false; selectionMoving=false;selectionScaling=false;selectionRotating=false;selectionHandleIndex=-1;selectionMoveStartMesh=null;if (moveOriginal != null) { moveOriginal.recycle(); moveOriginal = null; } invalidate(); return true;
        }
        return true;
    }

    private void updateSelectionPath(float x, float y) {
        if (selectionType == SelectionType.RECTANGLE) {
            selection.set(normalized(toolStartX, toolStartY, x, y)); selectionPath.reset(); selectionPath.addRect(selection, Path.Direction.CW);
        } else if(selectionType==SelectionType.ELLIPSE){selection.set(normalized(toolStartX,toolStartY,x,y));selectionPath.reset();selectionPath.addOval(selection,Path.Direction.CW);
        } else {
            selectionPath.lineTo(x, y); selectionPath.computeBounds(selection, true);
        }
    }

    private void updateSelectionContentClip(){
        // Path.op() can return false for the very complex, multi-contour path produced by
        // subject segmentation.  Returning false does not mean the original selection is
        // empty, so never erase it here: that left a visible subject outline while copy
        // silently clipped against an empty path and produced a transparent clipboard.
        Path original=new Path(selectionPath);
        selectionContentPath.set(original);
        Path canvasBounds=new Path();
        canvasBounds.addRect(0,0,canvasWidth(),canvasHeight(),Path.Direction.CW);
        Path clipped=new Path(original);
        if(clipped.op(canvasBounds,Path.Op.INTERSECT)&&!clipped.isEmpty())selectionContentPath.set(clipped);
        else selectionContentPath.set(original);
    }

    /** Copies only selected pixels to an app clipboard; it never edits the source layer. */
    public boolean copySelection(){
        if(selection.isEmpty())return false;
        // Older/complex selections may reach this point with no cached content path.
        // Rebuild it from the visible path so a successful copy can never be transparent
        // merely because the clipping operation failed.
        if(selectionContentPath.isEmpty())updateSelectionContentClip();
        if(selectionContentPath.isEmpty())return false;
        recycleBitmap(selectionClipboardBitmap);
        selectionClipboardBitmap=Bitmap.createBitmap(canvasWidth(),canvasHeight(),Bitmap.Config.ARGB_8888);
        Canvas out=new Canvas(selectionClipboardBitmap);out.save();out.clipPath(selectionContentPath);out.drawBitmap(current.currentLayer().bitmap(),0,0,null);out.restore();
        selectionClipboardPath.set(selectionContentPath);
        return true;
    }
    /** Pastes the saved selection into whichever frame/layer is currently active. */
    public boolean pasteSelection(){
        if(selectionClipboardBitmap==null||selectionClipboardBitmap.isRecycled()||current.currentLayer().locked)return false;
        current.checkpoint();new Canvas(current.currentLayer().editBitmap()).drawBitmap(selectionClipboardBitmap,0,0,null);
        clearSelection();toolMode=ToolMode.SELECT;selectionType=SelectionType.LASSO;selectionPath.set(selectionClipboardPath);selectionContentPath.set(selectionClipboardPath);selectionPath.computeBounds(selection,true);updateSelectionContentClip();finishToolEdit();postInvalidateOnAnimation();return true;
    }
    public boolean hasSelectionClipboard(){return selectionClipboardBitmap!=null&&!selectionClipboardBitmap.isRecycled();}
    public boolean deleteSelectionPixels(){if(selection.isEmpty())return false;current.checkpoint();Bitmap target=current.currentLayer().editBitmap();if(toolMode==ToolMode.IMAGE&&insertedImageBase!=null){target.eraseColor(Color.TRANSPARENT);new Canvas(target).drawBitmap(insertedImageBase,0,0,null);}else if(toolMode==ToolMode.SELECT&&selectionBaseBitmap!=null){target.eraseColor(Color.TRANSPARENT);new Canvas(target).drawBitmap(selectionBaseBitmap,0,0,null);}else{Canvas c=new Canvas(target);c.save();c.clipPath(selectionContentPath);c.drawColor(Color.TRANSPARENT,PorterDuff.Mode.CLEAR);c.restore();}clearSelection();finishToolEdit();return true;}
    public boolean nudgeSelection(float dx,float dy){
        if(selection.isEmpty()||(toolMode!=ToolMode.SELECT&&toolMode!=ToolMode.IMAGE))return false;
        current.checkpoint();
        if(selectionAllLayers){moveOriginal=snapshotTransformObject();scaleOriginalSelection.set(selection);transformOriginalPath.set(selectionPath);transformOriginalContentPath.set(selectionContentPath);selectionGestureStartOffsetX=selectionObjectOffsetX;selectionGestureStartOffsetY=selectionObjectOffsetY;applyMove(dx,dy);selection.offset(dx,dy);Matrix offset=new Matrix();offset.setTranslate(dx,dy);selectionPath.transform(offset);selectionContentPath.transform(offset);recycleBitmap(moveOriginal);moveOriginal=null;finishToolEdit();return true;}
        if(selectionMeshSource==null||selectionMeshBase==null){moveOriginal=snapshotTransformObject();prepareRectTransformSource();recycleBitmap(moveOriginal);moveOriginal=null;}
        if(selectionMesh!=null&&selectionMeshSource!=null){for(int i=0;i<selectionMesh.length;i+=2){selectionMesh[i]+=dx;selectionMesh[i+1]+=dy;}renderSelectionMesh();selection.set(selectionMeshLocalBounds());}
        else if(selectionMeshSource!=null&&selectionMeshBase!=null){RectF moved=new RectF(selection);moved.offset(dx,dy);applyScale(moved);}
        else return false;
        finishToolEdit();return true;
    }
    public boolean nudgeActive(float dx,float dy){
        if((toolMode==ToolMode.SELECT||toolMode==ToolMode.IMAGE)&&!selection.isEmpty())return nudgeSelection(dx,dy);
        if(toolMode==ToolMode.SHAPE&&activeShape&&activeShapePoints!=null){current.checkpoint();for(int i=0;i<activeShapePoints.length;i+=2){activeShapePoints[i]+=dx;activeShapePoints[i+1]+=dy;}updateActiveShapeBounds();renderActiveShape();finishToolEdit();return true;}
        if(toolMode==ToolMode.TEXT&&activeText){current.checkpoint();activeTextX+=dx;activeTextY+=dy;selection.offset(dx,dy);Matrix m=new Matrix();m.setTranslate(dx,dy);selectionPath.transform(m);selectionContentPath.transform(m);renderActiveText();finishToolEdit();return true;}
        if(toolMode==ToolMode.PEN&&!penAnchors.isEmpty()){current.checkpoint();for(PenNode n:penAnchors){n.x+=dx;n.y+=dy;}rebuildPenPath();finishToolEdit();invalidate();return true;}
        return false;
    }
    public void resetSelectionTransform(){normalizeSelectionForModeSwitch();transformMode=TransformMode.STANDARD;selectionMesh=null;recycleSelectionMeshCache();invalidate();}

    private void normalizeSelectionForModeSwitch(){
        if(selection.isEmpty())return;
        float angle=selectionAngle;
        if(selectionContentPath.isEmpty())selectionContentPath.set(selectionPath);
        Path localPath=new Path(selectionContentPath);
        Matrix inverseRotation=new Matrix();inverseRotation.setRotate(-angle);
        localPath.transform(inverseRotation);
        RectF localBounds=new RectF();localPath.computeBounds(localBounds,true);
        if(localBounds.width()<1f||localBounds.height()<1f){localBounds.set(selection);inverseRotation.mapRect(localBounds);}
        float[] center={localBounds.centerX(),localBounds.centerY()};
        Matrix forwardRotation=new Matrix();forwardRotation.setRotate(angle);forwardRotation.mapPoints(center);
        float width=Math.max(1f,localBounds.width()+4f),height=Math.max(1f,localBounds.height()+4f);
        selection.set(center[0]-width*.5f,center[1]-height*.5f,center[0]+width*.5f,center[1]+height*.5f);
        // Keep the committed angle. Every mode receives a fresh oriented bounding
        // rectangle around the complete deformed path instead of the old mode's mesh.
        selectionAngle=angle;
        selectionPath.reset();selectionPath.addRect(selection,Path.Direction.CW);if(Math.abs(angle)>.001f){Matrix displayRotation=new Matrix();displayRotation.setRotate(angle,selection.centerX(),selection.centerY());selectionPath.transform(displayRotation);}
    }

    private Paint shapePaint(int alpha) {
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
        paint.setStyle(Paint.Style.STROKE); paint.setStrokeCap(Paint.Cap.ROUND); paint.setStrokeJoin(Paint.Join.ROUND);
        int index=shapeType.ordinal(); paint.setStrokeWidth(shapeWidths[index]); paint.setColor(shapeColors[index]); paint.setAlpha(Math.round(alpha * shapeOpacities[index]));
        if (shapeDashed[index] && shapeType != ShapeType.ARROW) paint.setPathEffect(new DashPathEffect(new float[]{shapeWidths[index]*2.5f,shapeWidths[index]*1.5f},0));
        return paint;
    }

    private void drawShape(Canvas canvas, float x1, float y1, float x2, float y2, Paint paint) {
        RectF box = normalized(x1, y1, x2, y2);
        if (shapeType == ShapeType.LINE) canvas.drawLine(x1, y1, x2, y2, paint);
        else if (shapeType == ShapeType.RECTANGLE) { float r=shapeCornerRadii[shapeType.ordinal()]; if(r>0)canvas.drawRoundRect(box,r,r,paint);else canvas.drawRect(box,paint); }
        else if (shapeType == ShapeType.OVAL) canvas.drawOval(box, paint);
        else if (shapeType == ShapeType.TRIANGLE) {
            Path path = new Path(); path.moveTo((x1 + x2) / 2f, y1); path.lineTo(x2, y2); path.lineTo(x1, y2); path.close(); canvas.drawPath(path, paint);
        } else {
            canvas.drawLine(x1, y1, x2, y2, paint);
            double angle = Math.atan2(y2 - y1, x2 - x1); float size = Math.max(12f, shapeWidths[shapeType.ordinal()] * 3f);
            int arrowStyle=arrowStyles[shapeType.ordinal()];
            if(arrowStyle==1){canvas.drawLine(x1,y1,x1+(float)Math.cos(angle-.55)*size,y1+(float)Math.sin(angle-.55)*size,paint);canvas.drawLine(x1,y1,x1+(float)Math.cos(angle+.55)*size,y1+(float)Math.sin(angle+.55)*size,paint);}
            canvas.drawLine(x2, y2, x2 - (float) Math.cos(angle - 0.55) * (float) size, y2 - (float) Math.sin(angle - 0.55) * (float) size, paint);
            canvas.drawLine(x2, y2, x2 - (float) Math.cos(angle + 0.55) * (float) size, y2 - (float) Math.sin(angle + 0.55) * (float) size, paint);
            if(arrowStyle==2){Path head=new Path();head.moveTo(x2,y2);head.lineTo(x2-(float)Math.cos(angle-.55)*size,y2-(float)Math.sin(angle-.55)*size);head.lineTo(x2-(float)Math.cos(angle+.55)*size,y2-(float)Math.sin(angle+.55)*size);head.close();Paint fill=new Paint(paint);fill.setStyle(Paint.Style.FILL);canvas.drawPath(head,fill);}
            if(arrowStyle==3){float midX=(x1+x2)/2f,midY=(y1+y2)/2f;canvas.drawLine(midX,midY,midX-(float)Math.cos(angle-.55)*size*.65f,midY-(float)Math.sin(angle-.55)*size*.65f,paint);canvas.drawLine(midX,midY,midX-(float)Math.cos(angle+.55)*size*.65f,midY-(float)Math.sin(angle+.55)*size*.65f,paint);}
        }
    }

    private void renderActiveShape(){if(activeShapeBase==null||activeShapePoints==null)return;Bitmap target=current.currentLayer().editBitmap();target.eraseColor(Color.TRANSPARENT);Canvas canvas=new Canvas(target);canvas.drawBitmap(activeShapeBase,0,0,null);Paint p=shapePaint(255);if(shapeType==ShapeType.LINE||shapeType==ShapeType.ARROW)drawShape(canvas,activeShapePoints[0],activeShapePoints[1],activeShapePoints[2],activeShapePoints[3],p);else if(shapeType==ShapeType.TRIANGLE){Path path=new Path();path.moveTo(activeShapePoints[0],activeShapePoints[1]);path.lineTo(activeShapePoints[2],activeShapePoints[3]);path.lineTo(activeShapePoints[4],activeShapePoints[5]);path.close();canvas.drawPath(path,p);}else if(shapeType==ShapeType.RECTANGLE){Path path=new Path();path.moveTo(activeShapePoints[0],activeShapePoints[1]);for(int i=1;i<4;i++)path.lineTo(activeShapePoints[i*2],activeShapePoints[i*2+1]);path.close();canvas.drawPath(path,p);}else{float cx=0,cy=0;for(int i=0;i<4;i++){cx+=activeShapePoints[i*2];cy+=activeShapePoints[i*2+1];}cx/=4;cy/=4;float w=(float)Math.hypot(activeShapePoints[2]-activeShapePoints[0],activeShapePoints[3]-activeShapePoints[1]),h=(float)Math.hypot(activeShapePoints[4]-activeShapePoints[2],activeShapePoints[5]-activeShapePoints[3]),a=(float)Math.toDegrees(Math.atan2(activeShapePoints[3]-activeShapePoints[1],activeShapePoints[2]-activeShapePoints[0]));canvas.save();canvas.rotate(a,cx,cy);canvas.drawOval(new RectF(cx-w/2,cy-h/2,cx+w/2,cy+h/2),p);canvas.restore();}activeShape=true;current.invalidatePreview();}
    private void initializeActiveShape(float x1,float y1,float x2,float y2){if(shapeType==ShapeType.LINE||shapeType==ShapeType.ARROW)activeShapePoints=new float[]{x1,y1,x2,y2};else if(shapeType==ShapeType.TRIANGLE)activeShapePoints=new float[]{(x1+x2)/2,y1,x2,y2,x1,y2};else activeShapePoints=new float[]{x1,y1,x2,y1,x2,y2,x1,y2};updateActiveShapeBounds();activeShape=true;}
    private float[] shapeControlPoints(){return activeShapePoints==null?new float[0]:activeShapePoints;}
    private void updateActiveShapeBounds(){activeShapeBounds.setEmpty();for(int i=0;i<activeShapePoints.length;i+=2){if(i==0)activeShapeBounds.set(activeShapePoints[i],activeShapePoints[i+1],activeShapePoints[i],activeShapePoints[i+1]);else activeShapeBounds.union(activeShapePoints[i],activeShapePoints[i+1]);}}
    private float[] shapeRotationPoint(){float cx=activeShapeBounds.centerX(),cy=activeShapeBounds.centerY(),top=activeShapeBounds.top-36f/Math.max(.25f,userScale);return new float[]{cx,top};}
    private void rotateActiveShape(float delta){if(activeShapeRotateStartPoints==null)return;float cx=activeShapeRotateCenterX,cy=activeShapeRotateCenterY,s=(float)Math.sin(delta),c=(float)Math.cos(delta);for(int i=0;i<activeShapePoints.length;i+=2){float dx=activeShapeRotateStartPoints[i]-cx,dy=activeShapeRotateStartPoints[i+1]-cy;activeShapePoints[i]=cx+dx*c-dy*s;activeShapePoints[i+1]=cy+dx*s+dy*c;}updateActiveShapeBounds();}

    private void moveActiveTextPreview(float dx,float dy){activeTextX=activeTextMoveStartX+dx;activeTextY=activeTextMoveStartY+dy;renderActiveText();}

    private void moveActiveSelectionPreview(float dx,float dy){
        if(selectionAllLayers){applyMove(dx,dy);selection.set(scaleOriginalSelection);selection.offset(dx,dy);selectionPath.set(transformOriginalPath);selectionContentPath.set(transformOriginalContentPath);Matrix offset=new Matrix();offset.setTranslate(dx,dy);selectionPath.transform(offset);selectionContentPath.transform(offset);return;}
        if(selectionMesh!=null&&selectionMeshSource!=null&&selectionMoveStartMesh!=null&&selectionMesh.length==selectionMoveStartMesh.length){for(int i=0;i<selectionMesh.length;i+=2){selectionMesh[i]=selectionMoveStartMesh[i]+dx;selectionMesh[i+1]=selectionMoveStartMesh[i+1]+dy;}renderSelectionMesh();selection.set(selectionMeshLocalBounds());return;}
        if(selectionMeshSource!=null&&selectionMeshBase!=null){RectF moved=new RectF(scaleOriginalSelection);moved.offset(dx,dy);applyScale(moved);return;}
        applyMove(dx,dy);selection.set(scaleOriginalSelection);selection.offset(dx,dy);selectionPath.set(transformOriginalPath);selectionContentPath.set(transformOriginalContentPath);Matrix offset=new Matrix();offset.setTranslate(dx,dy);selectionPath.transform(offset);selectionContentPath.transform(offset);
    }

    private void applyMove(float dx, float dy) {
        if (moveOriginal == null) return;
        if(toolMode==ToolMode.SELECT&&selectionAllLayers&&!allSelectionLayers.isEmpty()){
            float totalX=selectionGestureStartOffsetX+dx,totalY=selectionGestureStartOffsetY+dy;for(int i=0;i<allSelectionLayers.size();i++){Bitmap targetBitmap=allSelectionLayers.get(i).editBitmap();targetBitmap.eraseColor(Color.TRANSPARENT);Canvas target=new Canvas(targetBitmap);target.drawBitmap(allSelectionBases.get(i),0,0,null);target.save();target.translate(totalX,totalY);target.drawBitmap(allSelectionObjects.get(i),0,0,null);target.restore();}selectionObjectOffsetX=totalX;selectionObjectOffsetY=totalY;current.invalidatePreview();return;
        }
        Bitmap targetBitmap = current.currentLayer().editBitmap(); Canvas target = new Canvas(targetBitmap);
        targetBitmap.eraseColor(Color.TRANSPARENT);
        Bitmap fixedBase=toolMode==ToolMode.IMAGE?insertedImageBase:(toolMode==ToolMode.SELECT?selectionBaseBitmap:null);
        if(fixedBase!=null)target.drawBitmap(fixedBase,0,0,null);
        else if (selection.isEmpty()) target.drawBitmap(moveOriginal, dx, dy, null);
        else {
            target.drawBitmap(moveOriginal, 0, 0, null);
            target.save(); target.clipPath(selectionContentPath); target.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR); target.restore();
        }
        if(!selection.isEmpty()){target.save();target.translate(dx,dy);target.clipPath(selectionContentPath);target.drawBitmap(moveOriginal,0,0,null);target.restore();}
        if(toolMode==ToolMode.SELECT){Bitmap object=Bitmap.createBitmap(canvasWidth(),canvasHeight(),Bitmap.Config.ARGB_8888);Canvas oc=new Canvas(object);oc.save();oc.translate(dx,dy);oc.clipPath(selectionContentPath);oc.drawBitmap(moveOriginal,0,0,null);oc.restore();replaceSelectionObject(object);}
    }

    private void applyScale(RectF targetRect) {
        if(toolMode==ToolMode.SELECT&&selectionAllLayers&&!allSelectionLayers.isEmpty()){
            Rect source=new Rect(Math.max(0,(int)scaleOriginalSelection.left),Math.max(0,(int)scaleOriginalSelection.top),Math.min(canvasWidth(),(int)Math.ceil(scaleOriginalSelection.right)),Math.min(canvasHeight(),(int)Math.ceil(scaleOriginalSelection.bottom)));Paint filtered=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG|Paint.DITHER_FLAG);
            for(int i=0;i<allSelectionLayers.size();i++){Bitmap target=allSelectionLayers.get(i).editBitmap();target.eraseColor(Color.TRANSPARENT);Canvas c=new Canvas(target);c.drawBitmap(allSelectionBases.get(i),0,0,null);c.drawBitmap(allSelectionObjects.get(i),source,targetRect,filtered);}
            Bitmap object=Bitmap.createBitmap(canvasWidth(),canvasHeight(),Bitmap.Config.ARGB_8888);new Canvas(object).drawBitmap(selectionObjectBitmap,source,targetRect,filtered);replaceSelectionObject(object);selection.set(targetRect);selectionPath.reset();selectionPath.addRect(selection,Path.Direction.CW);selectionContentPath.set(selectionPath);current.invalidatePreview();return;
        }
        if((toolMode==ToolMode.SELECT||toolMode==ToolMode.IMAGE)&&selectionMeshSource!=null&&selectionMeshBase!=null&&transformMode!=TransformMode.DISTORT&&transformMode!=TransformMode.WARP){
            Bitmap targetBitmap=current.currentLayer().editBitmap();targetBitmap.eraseColor(Color.TRANSPARENT);Canvas canvas=new Canvas(targetBitmap);canvas.drawBitmap(selectionMeshBase,0,0,null);
            float[] vertices={targetRect.left,targetRect.top,targetRect.right,targetRect.top,targetRect.left,targetRect.bottom,targetRect.right,targetRect.bottom};
            if(Math.abs(selectionAngle)>.001f){Matrix rotation=new Matrix();rotation.setRotate(selectionAngle,targetRect.centerX(),targetRect.centerY());rotation.mapPoints(vertices);}
            Paint filtered=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG|Paint.DITHER_FLAG);canvas.drawBitmapMesh(selectionMeshSource,1,1,vertices,0,null,0,filtered);
            if(toolMode==ToolMode.SELECT){Bitmap object=Bitmap.createBitmap(canvasWidth(),canvasHeight(),Bitmap.Config.ARGB_8888);new Canvas(object).drawBitmapMesh(selectionMeshSource,1,1,vertices,0,null,0,filtered);replaceSelectionObject(object);}
            selection.set(targetRect);selectionPath.reset();selectionPath.moveTo(vertices[0],vertices[1]);selectionPath.lineTo(vertices[2],vertices[3]);selectionPath.lineTo(vertices[6],vertices[7]);selectionPath.lineTo(vertices[4],vertices[5]);selectionPath.close();float[] sourceVertices={0,0,selectionMeshSource.getWidth(),0,0,selectionMeshSource.getHeight(),selectionMeshSource.getWidth(),selectionMeshSource.getHeight()};Matrix contentMatrix=new Matrix();if(contentMatrix.setPolyToPoly(sourceVertices,0,vertices,0,4)){selectionContentPath.set(selectionSourceClipLocal);selectionContentPath.transform(contentMatrix);}else selectionContentPath.set(selectionPath);current.invalidatePreview();return;
        }
        if(moveOriginal==null)return;Bitmap targetBitmap=current.currentLayer().editBitmap();Canvas target=new Canvas(targetBitmap);targetBitmap.eraseColor(Color.TRANSPARENT);target.drawBitmap(moveOriginal,0,0,null);
        Paint clear=new Paint(Paint.ANTI_ALIAS_FLAG);clear.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.CLEAR));target.drawRect(scaleOriginalSelection,clear);
        Rect source=new Rect(Math.max(0,(int)scaleOriginalSelection.left),Math.max(0,(int)scaleOriginalSelection.top),Math.min(canvasWidth(),(int)Math.ceil(scaleOriginalSelection.right)),Math.min(canvasHeight(),(int)Math.ceil(scaleOriginalSelection.bottom)));
        Paint filtered=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG|Paint.DITHER_FLAG);target.drawBitmap(moveOriginal,source,targetRect,filtered);selection.set(targetRect);selectionPath.reset();selectionPath.addRect(selection,Path.Direction.CW);
    }

    private RectF proportionalTarget(float x,float y){float ratio=Math.max(Math.abs(x-scaleAnchorX)/Math.max(1f,scaleOriginalSelection.width()),Math.abs(y-scaleAnchorY)/Math.max(1f,scaleOriginalSelection.height()));float w=Math.max(8f,scaleOriginalSelection.width()*ratio),h=Math.max(8f,scaleOriginalSelection.height()*ratio);float endX=scaleAnchorX+(x>=scaleAnchorX?w:-w),endY=scaleAnchorY+(y>=scaleAnchorY?h:-h);return normalized(scaleAnchorX,scaleAnchorY,endX,endY);}
    private RectF standardSelectionTarget(int handle,float x,float y){RectF r=new RectF(scaleOriginalSelection);float[][] corners={{r.left,r.top},{r.right,r.top},{r.right,r.bottom},{r.left,r.bottom}};int[] opposite={2,3,0,1};int h=Math.max(0,Math.min(3,handle)),o=opposite[h];float ox=corners[o][0],oy=corners[o][1],aspect=Math.max(.0001f,r.width()/Math.max(.0001f,r.height()));float rawW=Math.max(5f,Math.abs(x-ox)),rawH=Math.max(5f,Math.abs(y-oy)),w,hg;if(rawW/rawH>=aspect){w=rawW;hg=w/aspect;}else{hg=rawH;w=hg*aspect;}float sx=(h==0||h==3)?-1f:1f,sy=(h==0||h==1)?-1f:1f;return normalized(ox,oy,ox+sx*w,oy+sy*hg);}
    private int hitSelectionHandle(float x,float y,float hit){float[] p=selectionControlPoints();int handles=(p.length-4)/2;for(int i=0;i<handles;i++)if(Math.hypot(x-p[i*2],y-p[i*2+1])<=hit)return i;return -1;}
    private RectF freeSelectionTarget(int handle,float x,float y){RectF r=new RectF(scaleOriginalSelection);float min=5f;if(handle==0||handle==6||handle==7)r.left=Math.min(x,r.right-min);if(handle==2||handle==3||handle==4)r.right=Math.max(x,r.left+min);if(handle==0||handle==1||handle==2)r.top=Math.min(y,r.bottom-min);if(handle==4||handle==5||handle==6)r.bottom=Math.max(y,r.top+min);return r;}
    private boolean hasCompatibleSelectionMesh(){int count=transformMode==TransformMode.WARP?4:3;return selectionMesh!=null&&selectionMesh.length==count*count*2&&selectionMeshSource!=null&&selectionMeshBase!=null;}
    private float[] mapCanvasToSelectionLocal(float x,float y){float[] point={x,y};if(Math.abs(selectionAngle)>.001f){Matrix rotation=new Matrix(),inverse=new Matrix();rotation.setRotate(selectionAngle,selection.centerX(),selection.centerY());if(rotation.invert(inverse))inverse.mapPoints(point);}return point;}
    private float[] selectionDisplayMesh(){if(selectionMesh==null)return null;float[] result=selectionMesh.clone();if(Math.abs(selectionAngle)>.001f){Matrix rotation=new Matrix();rotation.setRotate(selectionAngle,selection.centerX(),selection.centerY());rotation.mapPoints(result);}return result;}
    private RectF selectionMeshLocalBounds(){if(selectionMesh==null||selectionMesh.length<2)return new RectF(selection);float left=selectionMesh[0],top=selectionMesh[1],right=left,bottom=top;for(int i=2;i<selectionMesh.length;i+=2){left=Math.min(left,selectionMesh[i]);top=Math.min(top,selectionMesh[i+1]);right=Math.max(right,selectionMesh[i]);bottom=Math.max(bottom,selectionMesh[i+1]);}return new RectF(left,top,right,bottom);}
    private boolean prepareSelectionTransformSource(){
        recycleSelectionMeshCache();
        if(moveOriginal==null||selection.isEmpty())return false;
        int width=Math.max(1,(int)Math.ceil(selection.width())),height=Math.max(1,(int)Math.ceil(selection.height()));
        selectionMeshSource=Bitmap.createBitmap(width,height,Bitmap.Config.ARGB_8888);
        float[] sourceCorners={selection.left,selection.top,selection.right,selection.top,selection.right,selection.bottom,selection.left,selection.bottom};
        if(Math.abs(selectionAngle)>.001f){Matrix rotation=new Matrix();rotation.setRotate(selectionAngle,selection.centerX(),selection.centerY());rotation.mapPoints(sourceCorners);}
        float[] localCorners={0,0,width,0,width,height,0,height};
        Matrix sceneToLocal=new Matrix();sceneToLocal.setPolyToPoly(sourceCorners,0,localCorners,0,4);
        Canvas sourceCanvas=new Canvas(selectionMeshSource);Paint filtered=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG|Paint.DITHER_FLAG);selectionSourceClipLocal.set(selectionContentPath);selectionSourceClipLocal.transform(sceneToLocal);sourceCanvas.save();sourceCanvas.clipPath(selectionSourceClipLocal);sourceCanvas.drawBitmap(moveOriginal,sceneToLocal,filtered);sourceCanvas.restore();
        if(toolMode==ToolMode.IMAGE&&insertedImageBase!=null){selectionMeshBase=insertedImageBase;selectionMeshBaseOwned=false;}else if(toolMode==ToolMode.SELECT&&selectionBaseBitmap!=null){selectionMeshBase=selectionBaseBitmap.copy(Bitmap.Config.ARGB_8888,true);selectionMeshBaseOwned=true;}else{selectionMeshBase=moveOriginal.copy(Bitmap.Config.ARGB_8888,true);selectionMeshBaseOwned=true;Canvas base=new Canvas(selectionMeshBase);base.save();base.clipPath(selectionContentPath);base.drawColor(Color.TRANSPARENT,PorterDuff.Mode.CLEAR);base.restore();}
        return true;
    }
    private void prepareRectTransformSource(){selectionMesh=null;prepareSelectionTransformSource();}
    private void prepareSelectionMesh(){
        if(!prepareSelectionTransformSource())return;
        int count=transformMode==TransformMode.WARP?4:3;selectionMesh=new float[count*count*2];int at=0;for(int row=0;row<count;row++)for(int col=0;col<count;col++){selectionMesh[at++]=selection.left+selection.width()*col/(count-1f);selectionMesh[at++]=selection.top+selection.height()*row/(count-1f);}
    }
    private void applyMeshHandle(int visibleIndex,float x,float y){if(!hasCompatibleSelectionMesh())return;int count=transformMode==TransformMode.WARP?4:3,meshIndex;if(count==3){int[] map={0,1,2,5,8,7,6,3};meshIndex=map[Math.max(0,Math.min(7,visibleIndex))];}else meshIndex=Math.max(0,Math.min(15,visibleIndex));float[] local=mapCanvasToSelectionLocal(x,y);selectionMesh[meshIndex*2]=local[0];selectionMesh[meshIndex*2+1]=local[1];if(count==3){int[] boundary={0,1,2,5,8,7,6,3};float cx=0,cy=0;for(int index:boundary){cx+=selectionMesh[index*2];cy+=selectionMesh[index*2+1];}selectionMesh[8]=cx/8f;selectionMesh[9]=cy/8f;}renderSelectionMesh();}
    private void renderSelectionMesh(){if(!hasCompatibleSelectionMesh())return;int count=transformMode==TransformMode.WARP?4:3;float[] display=selectionDisplayMesh();Bitmap target=current.currentLayer().editBitmap();target.eraseColor(Color.TRANSPARENT);Canvas c=new Canvas(target);c.drawBitmap(selectionMeshBase,0,0,null);Paint p=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG|Paint.DITHER_FLAG);c.drawBitmapMesh(selectionMeshSource,count-1,count-1,display,0,null,0,p);if(toolMode==ToolMode.SELECT){Bitmap object=Bitmap.createBitmap(canvasWidth(),canvasHeight(),Bitmap.Config.ARGB_8888);new Canvas(object).drawBitmapMesh(selectionMeshSource,count-1,count-1,display,0,null,0,p);replaceSelectionObject(object);}int[] boundary=count==4?new int[]{0,1,2,3,7,11,15,14,13,12,8,4}:new int[]{0,1,2,5,8,7,6,3};selectionPath.reset();for(int i=0;i<boundary.length;i++){int idx=boundary[i]*2;if(i==0)selectionPath.moveTo(display[idx],display[idx+1]);else selectionPath.lineTo(display[idx],display[idx+1]);}selectionPath.close();selectionContentPath.set(selectionPath);current.invalidatePreview();}
    private void applySelectionRotation(float angle){if(moveOriginal==null)return;if(toolMode==ToolMode.SELECT&&selectionAllLayers&&!allSelectionLayers.isEmpty()){float delta=angle-selectionRotateStart;for(int i=0;i<allSelectionLayers.size();i++){Bitmap target=allSelectionLayers.get(i).editBitmap();target.eraseColor(Color.TRANSPARENT);Canvas c=new Canvas(target);c.drawBitmap(allSelectionBases.get(i),0,0,null);c.save();c.rotate(delta,scaleOriginalSelection.centerX(),scaleOriginalSelection.centerY());c.drawBitmap(allSelectionObjects.get(i),0,0,null);c.restore();}Bitmap object=Bitmap.createBitmap(canvasWidth(),canvasHeight(),Bitmap.Config.ARGB_8888);Canvas oc=new Canvas(object);oc.save();oc.rotate(delta,scaleOriginalSelection.centerX(),scaleOriginalSelection.centerY());oc.drawBitmap(selectionObjectBitmap,0,0,null);oc.restore();replaceSelectionObject(object);selectionPath.set(transformOriginalPath);selectionContentPath.set(transformOriginalContentPath);Matrix m=new Matrix();m.setRotate(delta,scaleOriginalSelection.centerX(),scaleOriginalSelection.centerY());selectionPath.transform(m);selectionContentPath.transform(m);selectionAngle=angle;current.invalidatePreview();return;}if(hasCompatibleSelectionMesh()){selectionAngle=angle;renderSelectionMesh();return;}if(selectionMeshSource!=null&&selectionMeshBase!=null){selectionAngle=angle;applyScale(scaleOriginalSelection);return;}Bitmap targetBitmap=current.currentLayer().editBitmap();Canvas c=new Canvas(targetBitmap);targetBitmap.eraseColor(Color.TRANSPARENT);Bitmap fixedBase=toolMode==ToolMode.IMAGE?insertedImageBase:(toolMode==ToolMode.SELECT?selectionBaseBitmap:null);if(fixedBase!=null)c.drawBitmap(fixedBase,0,0,null);else{c.drawBitmap(moveOriginal,0,0,null);c.save();c.clipPath(transformOriginalContentPath);c.drawColor(Color.TRANSPARENT,PorterDuff.Mode.CLEAR);c.restore();}float delta=angle-selectionRotateStart;c.save();c.rotate(delta,scaleOriginalSelection.centerX(),scaleOriginalSelection.centerY());c.clipPath(transformOriginalContentPath);c.drawBitmap(moveOriginal,0,0,null);c.restore();if(toolMode==ToolMode.SELECT){Bitmap object=Bitmap.createBitmap(canvasWidth(),canvasHeight(),Bitmap.Config.ARGB_8888);Canvas oc=new Canvas(object);oc.save();oc.rotate(delta,scaleOriginalSelection.centerX(),scaleOriginalSelection.centerY());oc.clipPath(transformOriginalContentPath);oc.drawBitmap(moveOriginal,0,0,null);oc.restore();replaceSelectionObject(object);}selectionPath.set(transformOriginalPath);selectionContentPath.set(transformOriginalContentPath);Matrix m=new Matrix();m.setRotate(delta,scaleOriginalSelection.centerX(),scaleOriginalSelection.centerY());selectionPath.transform(m);selectionContentPath.transform(m);selectionAngle=angle;}

    private void addGuide(float x1, float y1, float x2, float y2) {
        if (Math.abs(x2 - x1) > Math.abs(y2 - y1)) guides.add(new float[]{0, y2, canvasWidth(), y2});
        else guides.add(new float[]{x2, 0, x2, canvasHeight()});
    }

    private static RectF normalized(float x1, float y1, float x2, float y2) {
        return new RectF(Math.min(x1, x2), Math.min(y1, y2), Math.max(x1, x2), Math.max(y1, y2));
    }

    private void floodFill(Bitmap bitmap, int startX, int startY, int replacementRgb) {
        int width = bitmap.getWidth(), height = bitmap.getHeight();
        if (startX < 0 || startY < 0 || startX >= width || startY >= height) return;
        int[] pixels = new int[width * height]; bitmap.getPixels(pixels, 0, width, 0, 0, width, height);
        int seed = startY * width + startX, target = pixels[seed];
        int replacement = Color.argb(Math.round(255f * fillOpacity), Color.red(replacementRgb), Color.green(replacementRgb), Color.blue(replacementRgb));
        if (target == replacement) return;
        int[] stack = new int[pixels.length]; int top = 0; stack[top++] = seed; pixels[seed] = replacement;
        while (top > 0) {
            int index = stack[--top], px = index % width, py = index / width;
            if (px > 0 && pixels[index - 1] != replacement && fillMatches(target, pixels[index - 1])) { pixels[index - 1] = replacement; stack[top++] = index - 1; }
            if (px + 1 < width && pixels[index + 1] != replacement && fillMatches(target, pixels[index + 1])) { pixels[index + 1] = replacement; stack[top++] = index + 1; }
            if (py > 0 && pixels[index - width] != replacement && fillMatches(target, pixels[index - width])) { pixels[index - width] = replacement; stack[top++] = index - width; }
            if (py + 1 < height && pixels[index + width] != replacement && fillMatches(target, pixels[index + width])) { pixels[index + width] = replacement; stack[top++] = index + width; }
        }
        bitmap.setPixels(pixels, 0, width, 0, 0, width, height);
        bleedFillEdges(bitmap, replacement);
    }

    private static void bleedFillEdges(Bitmap bitmap, int replacement) {
        int w=bitmap.getWidth(),h=bitmap.getHeight(); int[] p=new int[w*h]; bitmap.getPixels(p,0,w,0,0,w,h); int[] out=p.clone();
        for(int pass=0;pass<2;pass++){ System.arraycopy(p,0,out,0,p.length); for(int y=1;y<h-1;y++) for(int x=1;x<w-1;x++){int i=y*w+x;if(p[i]==replacement)continue; if(Color.alpha(p[i])<220 && (p[i-1]==replacement||p[i+1]==replacement||p[i-w]==replacement||p[i+w]==replacement)) out[i]=replacement;} int[] swap=p;p=out;out=swap; }
        bitmap.setPixels(p,0,w,0,0,w,h);
    }

    private static boolean fillMatches(int seed, int value) {
        if (Color.alpha(seed) < 24) return Color.alpha(value) < 110;
        return Math.abs(Color.alpha(seed) - Color.alpha(value)) < 40 && Math.abs(Color.red(seed) - Color.red(value)) < 28
                && Math.abs(Color.green(seed) - Color.green(value)) < 28 && Math.abs(Color.blue(seed) - Color.blue(value)) < 28;
    }

    public void insertText(String text, float x, float y, String fontName, float size, float angle, int style, int color, float opacity, float letterSpacing, float lineSpacing) {
        if (text == null || text.isEmpty()) return;
        current.checkpoint();if(activeTextBase!=null)activeTextBase.recycle();activeTextBase=current.currentLayer().bitmap().copy(Bitmap.Config.ARGB_8888,true);activeTextValue=text;activeTextFont=fontName;activeTextX=x;activeTextY=y;activeTextSize=size;activeTextAngle=angle;activeTextStyle=style;activeTextColor=color;activeTextOpacity=opacity;activeTextLetter=letterSpacing;activeTextLine=lineSpacing;activeText=true;constrainActiveTextOnNextRender=true;renderActiveText();
    }

    private void renderActiveText(){if(!activeText||activeTextBase==null)return;float x=activeTextX,y=activeTextY,size=activeTextSize,angle=activeTextAngle,lineSpacing=activeTextLine;String text=activeTextValue,fontName=activeTextFont;Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
        paint.setColor(activeTextColor); paint.setAlpha(Math.round(255f * activeTextOpacity)); paint.setTextSize(Math.max(8f, size)); paint.setLetterSpacing(Math.max(0f,activeTextLetter));
        if ("衬线".equals(fontName)) paint.setTypeface(Typeface.SERIF); else if ("等宽".equals(fontName)) paint.setTypeface(Typeface.MONOSPACE); else if ("手写".equals(fontName)) paint.setTypeface(Typeface.create("cursive",Typeface.NORMAL)); else paint.setTypeface(Typeface.SANS_SERIF);
        paint.setTypeface(Typeface.create(paint.getTypeface(), activeTextStyle));Bitmap target=current.currentLayer().editBitmap();target.eraseColor(Color.TRANSPARENT);Canvas canvas=new Canvas(target);canvas.drawBitmap(activeTextBase,0,0,null);String[] lines=text.split("\\n",-1);float maxWidth=1f;
        for(String line:lines)maxWidth=Math.max(maxWidth,paint.measureText(line));float totalHeight=Math.max(size,size*((lines.length-1)*lineSpacing+1.25f));
        if(constrainActiveTextOnNextRender){float fit=Math.min(1f,Math.min((canvasWidth()-8f)/Math.max(1f,maxWidth),(canvasHeight()-8f)/Math.max(1f,totalHeight)));if(fit<1f){size*=fit;paint.setTextSize(size);maxWidth=1f;for(String line:lines)maxWidth=Math.max(maxWidth,paint.measureText(line));totalHeight=Math.max(size,size*((lines.length-1)*lineSpacing+1.25f));}x=Math.max(4f,Math.min(x,canvasWidth()-maxWidth-4f));y=Math.max(size+4f,Math.min(y,canvasHeight()-totalHeight+size-4f));constrainActiveTextOnNextRender=false;}activeTextX=x;activeTextY=y;activeTextSize=size;
        selection.set(x,y-size,x+maxWidth,y-size+totalHeight);canvas.save();canvas.rotate(angle,selection.centerX(),selection.centerY());for(int i=0;i<lines.length;i++)canvas.drawText(lines[i],x,y+i*size*lineSpacing,paint);canvas.restore(); finishToolEdit();
        updateTextSelectionPath();toolMode=ToolMode.TEXT;current.invalidatePreview();invalidate();
    }

    private void updateTextSelectionPath(){selectionPath.reset();selectionPath.addRect(selection,Path.Direction.CW);Matrix m=new Matrix();m.setRotate(activeTextAngle,selection.centerX(),selection.centerY());selectionPath.transform(m);}

    public void insertImage(Bitmap source) {
        clearSelection();
        current.checkpointLowMemory();insertedImageBase=current.currentLayer().bitmap().copy(Bitmap.Config.ARGB_8888,true); float scale = Math.min(1f, Math.min((float) canvasWidth() / source.getWidth(), (float) canvasHeight() / source.getHeight()));
        int width = Math.max(1, Math.round(source.getWidth() * scale)), height = Math.max(1, Math.round(source.getHeight() * scale));
        RectF destination = new RectF((canvasWidth() - width) / 2f, (canvasHeight() - height) / 2f, (canvasWidth() + width) / 2f, (canvasHeight() + height) / 2f);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG);
        new Canvas(current.currentLayer().editBitmap()).drawBitmap(source, null, destination, paint); finishToolEdit();
        selection.set(destination); selectionPath.reset(); selectionPath.addRect(selection, Path.Direction.CW);selectionContentPath.set(selectionPath); toolMode = ToolMode.IMAGE;
        selectionMeshSource=Bitmap.createBitmap(width,height,Bitmap.Config.ARGB_8888);new Canvas(selectionMeshSource).drawBitmap(source,null,new Rect(0,0,width,height),paint);selectionMeshBase=insertedImageBase;selectionMeshBaseOwned=false;
    }

    private boolean handlePenTouch(int action,float x,float y,boolean inside){
        float hit=24f/Math.max(.25f,userScale);
        if(action==MotionEvent.ACTION_DOWN){
            if(!inside)return false;penDownX=penMoveLastX=x;penDownY=penMoveLastY=y;penDownTime=System.currentTimeMillis();penDragPart=-1;
            for(int i=0;i<penAnchors.size();i++){PenNode n=penAnchors.get(i);
                if(!penClosed&&i==0&&penAnchors.size()>=3&&selectedPenNode==penAnchors.size()-1&&Math.hypot(x-n.x,y-n.y)<hit){penClosed=true;selectedPenNode=0;penDragPart=-2;rebuildPenPath();invalidate();return true;}
                if(i==selectedPenNode&&n.smooth&&Math.hypot(x-(n.x+n.inX),y-(n.y+n.inY))<hit){penDragPart=1;break;}
                if(i==selectedPenNode&&n.smooth&&Math.hypot(x-(n.x+n.outX),y-(n.y+n.outY))<hit){penDragPart=2;break;}
                if(Math.hypot(x-n.x,y-n.y)<hit){selectedPenNode=i;penDragPart=0;break;}
            }
            if(penDragPart<0&&penClosed){int segment=nearestPenSegment(x,y,hit);if(segment>=0){penAnchors.add(segment+1,new PenNode(x,y));selectedPenNode=segment+1;penDragPart=0;}else if(pointInsidePenPath(x,y)){selectedPenNode=-1;penDragPart=3;}else{selectedPenNode=-1;penDragPart=-2;}}
            else if(penDragPart<0){penAnchors.add(new PenNode(x,y));selectedPenNode=penAnchors.size()-1;penDragPart=0;}
            rebuildPenPath();invalidate();return true;
        }
        if(action==MotionEvent.ACTION_MOVE&&penDragPart==3){float dx=x-penMoveLastX,dy=y-penMoveLastY;for(PenNode n:penAnchors){n.x+=dx;n.y+=dy;}penMoveLastX=x;penMoveLastY=y;rebuildPenPath();invalidate();return true;}
        if(action==MotionEvent.ACTION_MOVE&&selectedPenNode>=0&&penDragPart>=0){PenNode n=penAnchors.get(selectedPenNode);if(penDragPart==0){n.x=x;n.y=y;}else if(penDragPart==1){n.inX=x-n.x;n.inY=y-n.y;if(n.smooth){n.outX=-n.inX;n.outY=-n.inY;}}else if(penDragPart==2){n.outX=x-n.x;n.outY=y-n.y;if(n.smooth){n.inX=-n.outX;n.inY=-n.outY;}}rebuildPenPath();invalidate();return true;}
        if(action==MotionEvent.ACTION_UP||action==MotionEvent.ACTION_CANCEL){if(selectedPenNode>=0&&penDragPart==0&&System.currentTimeMillis()-penDownTime>=500&&Math.hypot(x-penDownX,y-penDownY)<hit)togglePenNodeCurve(selectedPenNode);penDragPart=-1;invalidate();return true;}return true;
    }
    private boolean pointInsidePenPath(float x,float y){RectF b=new RectF();penPath.computeBounds(b,true);Region clip=new Region((int)Math.floor(b.left)-1,(int)Math.floor(b.top)-1,(int)Math.ceil(b.right)+1,(int)Math.ceil(b.bottom)+1),region=new Region();region.setPath(penPath,clip);return region.contains(Math.round(x),Math.round(y));}
    private int nearestPenSegment(float x,float y,float tolerance){int best=-1;float distance=tolerance;for(int i=0;i<penAnchors.size();i++){PenNode a=penAnchors.get(i),b=penAnchors.get((i+1)%penAnchors.size());float dx=b.x-a.x,dy=b.y-a.y,t=((x-a.x)*dx+(y-a.y)*dy)/Math.max(.001f,dx*dx+dy*dy);t=Math.max(0,Math.min(1,t));float d=(float)Math.hypot(x-(a.x+t*dx),y-(a.y+t*dy));if(d<distance){distance=d;best=i;}}return best;}
    private void togglePenNodeCurve(int index){PenNode n=penAnchors.get(index);n.smooth=!n.smooth;if(n.smooth&&n.inX==0&&n.outX==0){float len=50f;n.inX=-len;n.outX=len;}else if(!n.smooth){n.inX=n.inY=n.outX=n.outY=0;}rebuildPenPath();}
    private void rebuildPenPath(){penPath.reset();if(penAnchors.isEmpty())return;PenNode first=penAnchors.get(0);penPath.moveTo(first.x,first.y);for(int i=1;i<penAnchors.size();i++)appendPenSegment(penAnchors.get(i-1),penAnchors.get(i));if(penClosed&&penAnchors.size()>=3){appendPenSegment(penAnchors.get(penAnchors.size()-1),first);penPath.close();}}
    private void appendPenSegment(PenNode a,PenNode b){if(a.smooth||b.smooth)penPath.cubicTo(a.x+a.outX,a.y+a.outY,b.x+b.inX,b.y+b.inY,b.x,b.y);else penPath.lineTo(b.x,b.y);}
    private Paint penPaint(boolean fill,int alpha){Paint p=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.DITHER_FLAG);p.setStyle(fill?Paint.Style.FILL:Paint.Style.STROKE);p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeJoin(Paint.Join.ROUND);p.setColor(fill?penFillColor:penStrokeColor);p.setAlpha(Math.round(alpha*(fill?penFillOpacity:penStrokeOpacity)));p.setStrokeWidth(penStrokeWidth);if(!fill&&penStrokeStyle==1)p.setPathEffect(new DashPathEffect(new float[]{penStrokeWidth*3,penStrokeWidth*2},0));if(!fill&&penStrokeStyle==2)p.setPathEffect(new DashPathEffect(new float[]{penStrokeWidth*.5f,penStrokeWidth*1.8f},0));return p;}
    private void drawPenStyled(Canvas c,int alpha,boolean preview){if(penFillEnabled&&penClosed)c.drawPath(penPath,penPaint(true,alpha));if(penStrokeEnabled){Paint p=penPaint(false,alpha);c.drawPath(penPath,p);if(!penClosed&&penStrokeStyle>=3&&penAnchors.size()>1){if(penStrokeStyle==4)drawPenArrow(c,penAnchors.get(1),penAnchors.get(0),p);drawPenArrow(c,penAnchors.get(penAnchors.size()-2),penAnchors.get(penAnchors.size()-1),p);}}else if(preview){Paint guide=new Paint(Paint.ANTI_ALIAS_FLAG);guide.setStyle(Paint.Style.STROKE);guide.setStrokeWidth(1.2f/Math.max(.25f,userScale));guide.setColor(StudioDesign.ACCENT);guide.setStrokeCap(Paint.Cap.ROUND);guide.setStrokeJoin(Paint.Join.ROUND);c.drawPath(penPath,guide);}}
    private void drawPenArrow(Canvas c,PenNode from,PenNode to,Paint p){double a=Math.atan2(to.y-from.y,to.x-from.x);float len=Math.max(14f,penStrokeWidth*4f);Path h=new Path();h.moveTo(to.x,to.y);h.lineTo(to.x-(float)Math.cos(a-.55)*len,to.y-(float)Math.sin(a-.55)*len);h.moveTo(to.x,to.y);h.lineTo(to.x-(float)Math.cos(a+.55)*len,to.y-(float)Math.sin(a+.55)*len);c.drawPath(h,p);}
    public void setPenClosed(boolean value){penClosed=value&&penAnchors.size()>=3;rebuildPenPath();invalidate();}public void smoothAllPenNodes(){for(int i=0;i<penAnchors.size();i++){PenNode n=penAnchors.get(i);PenNode prev=i>0?penAnchors.get(i-1):(penClosed?penAnchors.get(penAnchors.size()-1):null),next=i+1<penAnchors.size()?penAnchors.get(i+1):(penClosed?penAnchors.get(0):null);if(prev==null&&next==null)continue;n.smooth=true;float dx=next!=null&&prev!=null?next.x-prev.x:next!=null?next.x-n.x:n.x-prev.x,dy=next!=null&&prev!=null?next.y-prev.y:next!=null?next.y-n.y:n.y-prev.y,len=(float)Math.hypot(dx,dy);if(len>0){float h=50f;n.outX=dx/len*h;n.outY=dy/len*h;n.inX=-n.outX;n.inY=-n.outY;}}rebuildPenPath();invalidate();}
    public void undoPenAnchor(){if(!penAnchors.isEmpty()){penAnchors.remove(penAnchors.size()-1);selectedPenNode=Math.min(selectedPenNode,penAnchors.size()-1);rebuildPenPath();invalidate();}}public void deleteSelectedPenAnchor(){if(selectedPenNode>=0&&selectedPenNode<penAnchors.size()){penAnchors.remove(selectedPenNode);selectedPenNode=-1;rebuildPenPath();invalidate();}}
    public void setPenFill(boolean enabled){penFillEnabled=enabled;invalidate();}public void setPenFillColor(int c){penFillColor=c;invalidate();}public void setPenFillOpacity(float v){penFillOpacity=v;invalidate();}public void setPenStroke(boolean enabled){penStrokeEnabled=enabled;invalidate();}public void setPenStrokeColor(int c){penStrokeColor=c;invalidate();}public void setPenStrokeOpacity(float v){penStrokeOpacity=v;invalidate();}public void setPenStrokeWidth(float v){penStrokeWidth=v;invalidate();}public void setPenStrokeStyle(int v){penStrokeStyle=v;invalidate();}
    public boolean isPenFillEnabled(){return penFillEnabled;}public int penFillColor(){return penFillColor;}public float penFillOpacity(){return penFillOpacity;}public boolean isPenStrokeEnabled(){return penStrokeEnabled;}public int penStrokeColor(){return penStrokeColor;}public float penStrokeOpacity(){return penStrokeOpacity;}public float penStrokeWidth(){return penStrokeWidth;}public int penStrokeStyle(){return penStrokeStyle;}
    public void clearPenPath() { penAnchors.clear();selectedPenNode=-1;penClosed=false;penPath.reset(); invalidate(); }
    private void commitPenOnToolSwitch(){if(penAnchors.size()<2){clearPenPath();return;}if(penStrokeEnabled||(penFillEnabled&&penClosed)){current.checkpoint();drawPenStyled(new Canvas(current.currentLayer().editBitmap()),255,false);clearPenPath();finishToolEdit();}else clearPenPath();}
    public void finishPenPath(boolean fill) {if(penAnchors.size()<2)return;if(fill){penFillEnabled=true;setPenClosed(true);}if(penStrokeEnabled||(penFillEnabled&&penClosed)){current.checkpoint();drawPenStyled(new Canvas(current.currentLayer().editBitmap()),255,false);}clearPenPath();finishToolEdit();}

    private void finishToolEdit() {
        lastDrawnFrame = current; current.invalidatePreview();
        // Editing (including nudge) can overlap an older background eviction.
        // Reassert and reload all onion neighbours before the next draw.
        if(onionSkin)preloadOnionFrames();
        invalidate();
        if (listener != null) listener.onStrokeFinished();
    }

    @Override public boolean onHoverEvent(MotionEvent event) {
        updateMatrices();
        if (event.getActionMasked() == MotionEvent.ACTION_HOVER_EXIT) cursorVisible = false;
        else {
            touchPoint[0]=event.getX();touchPoint[1]=event.getY();viewToCanvas.mapPoints(touchPoint);
            cursorCanvasX = touchPoint[0]; cursorCanvasY = touchPoint[1]; cursorVisible = true;
            cursorHovering = true; cursorPressure = 1f;
            if (toolMode == ToolMode.EYEDROPPER && touchPoint[0] >= 0 && touchPoint[1] >= 0 && touchPoint[0] < canvasWidth() && touchPoint[1] < canvasHeight())
                cursorSampleColor = sampleColor((int) touchPoint[0], (int) touchPoint[1]);
        }
        invalidate(); return true;
    }

    private void beginTransform(MotionEvent event) {
        transforming = true;
        gestureDistance = distance(event);
        gestureAngle = angle(event);
        gestureMidX = (event.getX(0) + event.getX(1)) / 2f;
        gestureMidY = (event.getY(0) + event.getY(1)) / 2f;
        gestureStartScale = userScale;
        gestureStartRotation = userRotation;
        gestureStartOffsetX = userOffsetX;
        gestureStartOffsetY = userOffsetY;
    }

    private void updateTransform(MotionEvent event) {
        float nowDistance = Math.max(1f, distance(event));
        float nowAngle = angle(event);
        float midX = (event.getX(0) + event.getX(1)) / 2f;
        float midY = (event.getY(0) + event.getY(1)) / 2f;
        userScale = Math.max(0.25f, Math.min(12f, gestureStartScale * nowDistance / Math.max(1f, gestureDistance)));
        userRotation = gestureStartRotation + nowAngle - gestureAngle;
        userOffsetX = gestureStartOffsetX + midX - gestureMidX;
        userOffsetY = gestureStartOffsetY + midY - gestureMidY;
        invalidate();
    }

    private static float distance(MotionEvent event) {
        return (float) Math.hypot(event.getX(1) - event.getX(0), event.getY(1) - event.getY(0));
    }

    private static float angle(MotionEvent event) {
        return (float) Math.toDegrees(Math.atan2(event.getY(1) - event.getY(0), event.getX(1) - event.getX(0)));
    }

    private void finishStroke(boolean notify) {
        brushEngine.end(lastX, lastY, lastPressure);
        if(silkySmoothing&&smoothingStrokeSnapshot!=null&&smoothingStrokePoints.size()>=3)redrawSmoothedStroke();
        if(smoothingStrokeSnapshot!=null&&!smoothingStrokeSnapshot.isRecycled())smoothingStrokeSnapshot.recycle();smoothingStrokeSnapshot=null;smoothingStrokePoints.clear();
        drawing = false;
        lastStrokeWasTap = strokeTravel < Math.max(2f, brush().size * .12f);
        lastStrokeEndMs = System.currentTimeMillis();
        lastStrokeFrame = current;
        lastStrokeLayer = current.selectedLayer;
        lastDrawnFrame = current;
        current.invalidatePreview();
        if (notify && listener != null) listener.onStrokeFinished();
        invalidate();
    }

    private void addSmoothingPoint(float x,float y,float p){float pressure=p>.01f?p:.68f;if(!smoothingStrokePoints.isEmpty()){SmoothPoint last=smoothingStrokePoints.get(smoothingStrokePoints.size()-1);if(Math.hypot(x-last.x,y-last.y)<Math.max(.45f,brush().size*.035f))return;}smoothingStrokePoints.add(new SmoothPoint(x,y,pressure));}
    private void redrawSmoothedStroke(){List<SmoothPoint> corrected=smoothPath(smoothingStrokePoints,smoothingStrength,brush().size);if(corrected.size()<2)return;Bitmap bitmap=current.currentLayer().editBitmap();bitmap.eraseColor(Color.TRANSPARENT);new Canvas(bitmap).drawBitmap(smoothingStrokeSnapshot,0,0,null);brushEngine.setSilky(false);SmoothPoint first=corrected.get(0);brushEngine.begin(new Canvas(bitmap),brush(),first.x,first.y,first.p);for(int i=1;i<corrected.size();i++){SmoothPoint q=corrected.get(i);brushEngine.move(q.x,q.y,q.p);}SmoothPoint last=corrected.get(corrected.size()-1);brushEngine.end(last.x,last.y,last.p);brushEngine.setSilky(true);}
    private static List<SmoothPoint> smoothPath(List<SmoothPoint> input,float strength,float brushSize){float level=Math.max(0f,Math.min(3f,strength))/3f;if(input.size()<3||level<=.001f)return new ArrayList<>(input);List<SmoothPoint> a=filterNear(input,.75f+level*(4.5f+brushSize*.055f));if(a.size()<3)return a;a=resample(a,Math.max(.8f,1.15f+level*2.25f));a=relax(a,1+Math.round(level*11f),.25f+level*.64f,1+(int)(level*4f));List<SmoothPoint> fallback=a;a=rdp(a,.35f+level*7.5f+level*brushSize*.18f);if(a.size()<3&&fallback.size()>=3){SmoothPoint start=fallback.get(0),end=fallback.get(fallback.size()-1),best=fallback.get(1);float distance=-1;for(int i=1;i<fallback.size()-1;i++){float d=segmentDistance(fallback.get(i),start,end);if(d>distance){distance=d;best=fallback.get(i);}}a=new ArrayList<>();a.add(start);a.add(best);a.add(end);}a=chaikin(a,2+Math.round(level*6f),.16f+level*.13f);a=relax(a,1+Math.round(level*4f),.18f+level*.38f,1+(int)(level*2f));return resample(a,Math.max(.42f,brushSize*(.082f-level*.032f)));}
    private static List<SmoothPoint> filterNear(List<SmoothPoint> p,float min){List<SmoothPoint> out=new ArrayList<>();out.add(p.get(0));for(int i=1;i<p.size()-1;i++)if(distance(out.get(out.size()-1),p.get(i))>=min)out.add(p.get(i));SmoothPoint end=p.get(p.size()-1);if(distance(out.get(out.size()-1),end)>.01f)out.add(end);else out.set(out.size()-1,end);return out;}
    private static List<SmoothPoint> resample(List<SmoothPoint> p,float spacing){if(p.size()<2)return new ArrayList<>(p);List<SmoothPoint> out=new ArrayList<>();out.add(p.get(0));float accumulated=0;SmoothPoint previous=p.get(0);for(int i=1;i<p.size();i++){SmoothPoint end=p.get(i),start=previous;float length=distance(start,end);while(length>1e-5f&&accumulated+length>=spacing){float t=(spacing-accumulated)/length;SmoothPoint n=lerp(start,end,t);out.add(n);start=n;length=distance(start,end);accumulated=0;if(out.size()>2400)return out;}accumulated+=length;previous=end;}SmoothPoint end=p.get(p.size()-1);if(distance(out.get(out.size()-1),end)>.1f)out.add(end);return out;}
    private static List<SmoothPoint> relax(List<SmoothPoint> p,int passes,float alpha,int radius){List<SmoothPoint> result=new ArrayList<>(p);for(int pass=0;pass<passes&&result.size()>2;pass++){List<SmoothPoint> source=result;result=new ArrayList<>();result.add(source.get(0));for(int i=1;i<source.size()-1;i++){int begin=Math.max(0,i-radius),end=Math.min(source.size()-1,i+radius);float x=0,y=0,pr=0;for(int j=begin;j<=end;j++){x+=source.get(j).x;y+=source.get(j).y;pr+=source.get(j).p;}float count=end-begin+1;SmoothPoint q=source.get(i);result.add(new SmoothPoint(q.x*(1-alpha)+x/count*alpha,q.y*(1-alpha)+y/count*alpha,q.p*(1-alpha)+pr/count*alpha));}result.add(source.get(source.size()-1));}return result;}
    private static List<SmoothPoint> chaikin(List<SmoothPoint> p,int iterations,float ratio){List<SmoothPoint> result=new ArrayList<>(p);iterations=Math.min(iterations,6);for(int pass=0;pass<iterations&&result.size()>2;pass++){List<SmoothPoint> source=result;result=new ArrayList<>();result.add(source.get(0));for(int i=0;i<source.size()-1;i++){SmoothPoint a=source.get(i),b=source.get(i+1);result.add(lerp(a,b,ratio));result.add(lerp(a,b,1-ratio));if(result.size()>1800)break;}result.add(source.get(source.size()-1));}return result;}
    private static List<SmoothPoint> rdp(List<SmoothPoint> p,float epsilon){if(p.size()<=2)return new ArrayList<>(p);float max=0;int index=0;for(int i=1;i<p.size()-1;i++){float d=segmentDistance(p.get(i),p.get(0),p.get(p.size()-1));if(d>max){max=d;index=i;}}if(max<=epsilon){List<SmoothPoint> out=new ArrayList<>();out.add(p.get(0));out.add(p.get(p.size()-1));return out;}List<SmoothPoint> left=rdp(new ArrayList<>(p.subList(0,index+1)),epsilon),right=rdp(new ArrayList<>(p.subList(index,p.size())),epsilon);left.remove(left.size()-1);left.addAll(right);return left;}
    private static float segmentDistance(SmoothPoint p,SmoothPoint a,SmoothPoint b){float dx=b.x-a.x,dy=b.y-a.y,l=dx*dx+dy*dy;if(l<1e-7f)return distance(p,a);float t=Math.max(0,Math.min(1,((p.x-a.x)*dx+(p.y-a.y)*dy)/l)),x=a.x+dx*t,y=a.y+dy*t;return(float)Math.hypot(p.x-x,p.y-y);}
    private static float distance(SmoothPoint a,SmoothPoint b){return(float)Math.hypot(a.x-b.x,a.y-b.y);}private static SmoothPoint lerp(SmoothPoint a,SmoothPoint b,float t){return new SmoothPoint(a.x+(b.x-a.x)*t,a.y+(b.y-a.y)*t,a.p+(b.p-a.p)*t);}private static final class SmoothPoint{final float x,y,p;SmoothPoint(float x,float y,float p){this.x=x;this.y=y;this.p=p;}}

    private int sampleColor(int x, int y) {
        x = Math.max(0, Math.min(canvasWidth() - 1, x));
        y = Math.max(0, Math.min(canvasHeight() - 1, y));
        int result = Color.WHITE;
        Bitmap reference = current.referenceBitmap();
        if (reference != null) result = blend(result, reference.getPixel(x, y), referenceAlpha);
        for (FrameLayer layer : current.layers) {
            if (layer.visible && layer.hasPixels()) result = blend(result, layer.bitmap().getPixel(x, y), layer.opacity);
        }
        return Color.rgb(Color.red(result), Color.green(result), Color.blue(result));
    }

    private static int blend(int background, int foreground, int groupAlpha) {
        float alpha = Color.alpha(foreground) / 255f * groupAlpha / 255f;
        float inverse = 1f - alpha;
        return Color.rgb(
                Math.round(Color.red(foreground) * alpha + Color.red(background) * inverse),
                Math.round(Color.green(foreground) * alpha + Color.green(background) * inverse),
                Math.round(Color.blue(foreground) * alpha + Color.blue(background) * inverse));
    }
}
