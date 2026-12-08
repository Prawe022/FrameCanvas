package com.framecanvas.studio;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Movie;
import android.graphics.Paint;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.GradientDrawable;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.database.Cursor;
import android.os.Bundle;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import android.provider.MediaStore;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.Window;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.GridLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.PopupMenu;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;
import android.widget.ToggleButton;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Date;
import java.util.Deque;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.json.JSONObject;

public final class MainActivity extends Activity {
    private static boolean processWorkspaceActive;
    private static final int REQUEST_IMPORT_GIF = 41;
    private static final int REQUEST_EXPORT_GIF = 42;
    private static final int REQUEST_IMPORT_VIDEO = 43;
    private static final int REQUEST_OPEN_PROJECT = 44;
    private static final int REQUEST_SAVE_PROJECT = 45;
    private static final int REQUEST_EXPORT_MP4 = 46;
    private static final int REQUEST_IMPORT_BRUSH = 47;
    private static final int REQUEST_INSERT_IMAGE = 48;
    private static final int PANEL_BG = Color.rgb(24, 27, 36);
    private static final int PANEL_2 = Color.rgb(35, 39, 51);
    private static final int TEXT = Color.rgb(239, 240, 246);
    private static final int MUTED = Color.rgb(163, 168, 183);
    private static final int ACCENT = Color.rgb(124, 92, 255);

    private FrameCanvasView canvasView;
    private LinearLayout timelineStrip;
    private HorizontalScrollView timelineScroll;
    private SeekBar timelineScrollBar;
    private boolean syncingTimelineScroll;
    private final ExecutorService thumbnailExecutor = Executors.newSingleThreadExecutor();
    private volatile int thumbnailGeneration;
    private LinearLayout layerList;
    private final List<LinearLayout> timelineItems = new ArrayList<>();
    private TextView frameStatus;
    private TextView colorPreview;
    private TextView brushColorPreview;
    private TextView layerStatus;
    private TextView layerOpacityLabel;
    private SeekBar layerOpacityBar;
    private Button playButton;
    private Button activeTrackButton;
    private int selectedTrackIndex;
    private boolean timelineTrackImportPending;
    private Button toolBrushButton;
    private Button toolEraserButton;
    private Button toolPickerButton;
    private Button toolFillButton, toolShapeButton, toolSelectButton, toolTextButton, toolGuideButton, toolPenButton, toolSmoothButton;
    private Button fingerModeButton;
    private FrameLayout inspectorContent;
    private View inspectorView;
    private View layerInspectorView;
    private Button inspectorToggle;
    private final List<View> inspectorPages = new ArrayList<>();
    private ColorWheelView colorWheel;
    private TextView brushPresetLabel;
    private BrushPreviewView brushPreview;
    private GridLayout colorHistoryGrid;
    private GridLayout brushCommonColorGrid, brushHistoryColorGrid, colorCommonColorGrid;
    private final List<Integer> recentColors = new ArrayList<>();
    private LinearLayout progressPanel;
    private ProgressBar importProgress;
    private TextView importProgressLabel;
    private int fps = 12;
    private int textColor = Color.rgb(35,35,42), textStyle;
    private float textSize = 64f, textAngle, textOpacity = 1f, textLetterSpacing, textLineSpacing = 1.2f;
    private String textFont = "无衬线";
    private int loopStart;
    private int loopEnd;
    private boolean playing;
    private boolean autosaving;
    private boolean updatingLayerControls;
    private final Handler playbackHandler = new Handler(Looper.getMainLooper());
    private final Handler autosaveHandler = new Handler(Looper.getMainLooper());
    private final Handler thumbnailHandler = new Handler(Looper.getMainLooper());
    private final Runnable thumbnailRunnable = this::refreshCurrentThumbnail;
    private File autosaveFile;
    private File crashLogFile;
    private File currentManagedProject;
    private String currentProjectName;
    private boolean projectLibraryImportPending;
    private String pendingManagedImportName;
    private boolean newProjectImportResetPending;
    private String lastProjectUri;
    private final Deque<ProjectSnapshot> globalUndo = new ArrayDeque<>();
    private final Deque<ProjectSnapshot> globalRedo = new ArrayDeque<>();

    private final Runnable playbackTick = new Runnable() {
        @Override public void run() {
            if (!playing) return;
            clampLoop();
            int next = canvasView.currentIndex() + 1;
            if (next > loopEnd || next < loopStart) next = loopStart;
            selectFrame(next);
            playbackHandler.postDelayed(this, canvasView.currentFrame().durationMs);
        }
    };
    private final Runnable autosaveRunnable = this::performAutosave;

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        installCrashLogger();
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        getWindow().setStatusBarColor(PANEL_BG);
        getWindow().setNavigationBarColor(PANEL_BG);
        autosaveFile = new File(getFilesDir(), "autosave.framecanvas");
        lastProjectUri = getSharedPreferences("ui_state", MODE_PRIVATE).getString("last_project_uri", null);
        loadRecentColors();
        buildInterface();
        loopEnd = canvasView.frames().size() - 1;
        refreshTimeline();
        if(!processWorkspaceActive){processWorkspaceActive=true;showProjectBrowser();}else restoreAutosave();
        showPreviousCrashLog();
    }

    private void installCrashLogger(){
        crashLogFile=new File(getFilesDir(),"last_crash.txt");
        Thread.UncaughtExceptionHandler previous=Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((thread,error)->{
            try(java.io.PrintWriter writer=new java.io.PrintWriter(new FileOutputStream(crashLogFile))){writer.println("FrameCanvas 0.48.41.7");writer.println(thread.getName());error.printStackTrace(writer);}catch(Throwable ignored){}
            if(previous!=null)previous.uncaughtException(thread,error);
        });
    }

    private void showPreviousCrashLog(){
        if(crashLogFile==null||!crashLogFile.isFile())return;
        try(FileInputStream input=new FileInputStream(crashLogFile);ByteArrayOutputStream output=new ByteArrayOutputStream()){
            byte[] buffer=new byte[4096];int count;while((count=input.read(buffer))>0&&output.size()<12000)output.write(buffer,0,count);
            String report=output.toString("UTF-8");crashLogFile.delete();
            new Handler(Looper.getMainLooper()).postDelayed(()->new AlertDialog.Builder(this).setTitle("检测到上次闪退原因").setMessage(report).setNegativeButton("关闭",null).setPositiveButton("复制日志",(d,w)->{android.content.ClipboardManager clipboard=(android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE);clipboard.setPrimaryClip(android.content.ClipData.newPlainText("FrameCanvas crash",report));toast("闪退日志已复制");}).show(),500);
        }catch(Exception ignored){}
    }

    @Override protected void onPause() {
        super.onPause();
        saveCurrentProjectUiState();
        canvasView.saveBrushSettings();
        stopPlayback();
        autosaveHandler.removeCallbacks(autosaveRunnable);
        performAutosave();
    }

    @Override protected void onDestroy() {
        thumbnailGeneration++; thumbnailExecutor.shutdownNow();
        super.onDestroy();
    }

    private void buildInterface() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(PANEL_BG);
        root.setOnApplyWindowInsetsListener((view, insets) -> {
            view.setPadding(0, insets.getSystemWindowInsetTop() + dp(6), 0, insets.getSystemWindowInsetBottom());
            return insets;
        });
        setContentView(root);
        root.addView(buildTopBar(), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(58)));
        root.addView(buildProgressPanel());

        LinearLayout workspace = new LinearLayout(this);
        workspace.setOrientation(LinearLayout.HORIZONTAL);
        canvasView = new FrameCanvasView(this);
        canvasView.setListener(new FrameCanvasView.Listener() {
            @Override public void onStrokeFinished() {
                if (canvasView.brush().type != BrushSettings.Type.ERASER) recordColor(canvasView.brush().color);
                thumbnailHandler.removeCallbacks(thumbnailRunnable);
                thumbnailHandler.postDelayed(thumbnailRunnable, 120);
                scheduleAutosave();
            }
            @Override public void onFrameChanged() {
                refreshLayers();
                refreshCurrentThumbnail();
            }
            @Override public void onColorSampled(int color, boolean finished) {
                setBrushColor(color, finished);
                if (finished) {
                    canvasView.setToolMode(FrameCanvasView.ToolMode.BRUSH);
                    canvasView.selectDrawingBrush();
                    rebuildBrushInspector();
                    updateToolSelection();
                    showInspectorPage(0);
                }
            }
            @Override public void onTextRequested(float x, float y) { if(canvasView.hasActiveText()){canvasView.finishActiveText();resetTextDefaults();showTextPanel();}showTextInsertDialog(x, y); }
        });
        workspace.addView(buildToolRail(), new LinearLayout.LayoutParams(dp(66), ViewGroup.LayoutParams.MATCH_PARENT));
        workspace.addView(canvasView, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
        inspectorToggle = miniButton("▶");
        inspectorToggle.setOnClickListener(v -> toggleInspector());
        workspace.addView(inspectorToggle, new LinearLayout.LayoutParams(dp(30), ViewGroup.LayoutParams.MATCH_PARENT));
        inspectorView = buildInspector();
        workspace.addView(inspectorView, new LinearLayout.LayoutParams(dp(294), ViewGroup.LayoutParams.MATCH_PARENT));
        root.addView(workspace, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        root.addView(buildTimeline(), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(154)));
    }

    private void toggleInspector() {
        boolean collapse = inspectorView.getVisibility() == View.VISIBLE;
        inspectorView.setVisibility(collapse ? View.GONE : View.VISIBLE);
        inspectorToggle.setText(collapse ? "◀" : "▶");
    }

    private View buildProgressPanel() {
        progressPanel = new LinearLayout(this); progressPanel.setOrientation(LinearLayout.VERTICAL);
        progressPanel.setPadding(dp(14), dp(4), dp(14), dp(6)); progressPanel.setBackgroundColor(PANEL_2);
        importProgressLabel = text("正在导入…", 12, TEXT); progressPanel.addView(importProgressLabel);
        importProgress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        importProgress.setMax(100); progressPanel.addView(importProgress, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(12)));
        progressPanel.setVisibility(View.GONE); return progressPanel;
    }

    private void showImportProgress(String label, int value) {
        progressPanel.setVisibility(View.VISIBLE); importProgressLabel.setText(label); importProgress.setProgress(value);
    }

    private void updateImportProgress(String label, int value) {
        runOnUiThread(() -> showImportProgress(label + "  " + value + "%", value));
    }

    private void hideImportProgress() { if (progressPanel != null) progressPanel.setVisibility(View.GONE); }

    private View buildTopBar() {
        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(12), 0, dp(12), 0);
        bar.setBackgroundColor(PANEL_BG);
        TextView title = text("帧绘动画", 18, TEXT);
        title.setTypeface(title.getTypeface(), 1);
        bar.addView(title, new LinearLayout.LayoutParams(dp(116), ViewGroup.LayoutParams.MATCH_PARENT));
        LinearLayout commands = new LinearLayout(this);
        commands.setGravity(Gravity.CENTER_VERTICAL);
        Button file = toolbarButton("文件");
        file.setOnClickListener(this::showFileMenu);
        commands.addView(file);
        addTopCommand(commands, "保存项目", v -> saveManagedProjectCommand());
        addTopCommand(commands, "复制到下帧", v -> copyDrawingToNext());
        addTopCommand(commands, "最后绘制帧", v -> {
            if (canvasView.goToLastDrawnFrame()) { refreshTimeline(); canvasView.invalidate(); }
            else toast("还没有绘制记录");
        });
        addTopCommand(commands, "复位视图", v -> canvasView.resetTransform());
        playButton = toolbarButton("播放");
        playButton.setOnClickListener(v -> togglePlayback());
        commands.addView(playButton);
        addTopCommand(commands, "↶", v -> strokeUndo());
        addTopCommand(commands, "↷", v -> strokeRedo());
        fingerModeButton = toolbarButton("手绘:开");
        fingerModeButton.setOnClickListener(v -> {
            boolean allowed = !canvasView.isFingerDrawingAllowed(); canvasView.setAllowFingerDrawing(allowed);
            fingerModeButton.setText(allowed ? "手绘:开" : "手绘:关");
        });
        commands.addView(fingerModeButton);
        addTopCommand(commands, "洋葱皮", v -> showOnionSettings());
        addTopCommand(commands, "画笔设计", v -> showBrushDesignMenu());
        HorizontalScrollView commandScroll = new HorizontalScrollView(this); commandScroll.setHorizontalScrollBarEnabled(false); commandScroll.addView(commands);
        bar.addView(commandScroll, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
        frameStatus = text("第 1 / 1 帧", 13, MUTED);
        frameStatus.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        bar.addView(frameStatus, new LinearLayout.LayoutParams(dp(205), ViewGroup.LayoutParams.MATCH_PARENT));
        return bar;
    }

    private void showFileMenu(View anchor) {
        PopupMenu menu = new PopupMenu(this, anchor);
        menu.getMenu().add(0, 1, 0, "新建工程");
        menu.getMenu().add(0, 2, 1, "打开工程");
        menu.getMenu().add(0, 3, 2, "保存工程");
        menu.getMenu().add(0, 4, 3, "导入 GIF 参考");
        menu.getMenu().add(0, 5, 4, "导入视频参考");
        menu.getMenu().add(0, 6, 5, "导入画笔（.myb / PNG）");
        menu.getMenu().add(0, 7, 6, "导出 GIF");
        menu.getMenu().add(0, 8, 7, "导出 MP4");
        menu.setOnMenuItemClickListener(item -> {
            switch (item.getItemId()) {
                case 1: showNewProjectDialog(); return true;
                case 2: saveCurrentProjectUiState(); showProjectBrowser(); return true;
                case 3: openProjectSaver(); return true;
                case 4: openGifPicker(); return true;
                case 5: openVideoPicker(); return true;
                case 6: openBrushPicker(); return true;
                case 7: openGifExporter(); return true;
                case 8: openMp4Exporter(); return true;
                default: return false;
            }
        });
        menu.show();
    }

    private void addTopCommand(LinearLayout parent, String label, View.OnClickListener listener) {
        Button button = toolbarButton(label);
        button.setOnClickListener(listener);
        parent.addView(button);
    }

    private void showOnionSettings() {
        LinearLayout panel = new LinearLayout(this); panel.setOrientation(LinearLayout.VERTICAL); panel.setPadding(dp(18), dp(8), dp(18), dp(8));
        ToggleButton enabled = new ToggleButton(this); enabled.setTextOn("洋葱皮：开启"); enabled.setTextOff("洋葱皮：关闭"); enabled.setChecked(canvasView.isOnionSkin()); enabled.setOnCheckedChangeListener((b, checked) -> canvasView.setOnionSkin(checked)); panel.addView(enabled);
        addSlider(panel, "洋葱帧数", 5, 2, p -> canvasView.setOnionRange(p, p), p -> p + " 帧");
        addSlider(panel, "洋葱皮透明度", 100, 35, p -> canvasView.setOnionAlpha(Math.round(p * 2.55f)), p -> p + "%");
        addSlider(panel, "参考图透明度", 255, 255, canvasView::setReferenceAlpha, String::valueOf);
        addSlider(panel, "默认帧率", 59, Math.max(0, fps - 1), p -> fps = p + 1, p -> (p + 1) + " FPS");
        new AlertDialog.Builder(this).setTitle("洋葱皮与动画设置").setView(panel).setPositiveButton("完成", null).show();
    }

    private View buildToolRail() {
        LinearLayout rail = new LinearLayout(this);
        rail.setOrientation(LinearLayout.VERTICAL);
        rail.setGravity(Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        rail.setPadding(dp(6), dp(10), dp(6), dp(8));
        rail.setBackgroundColor(Color.rgb(20, 22, 30));
        toolBrushButton = railButton("画笔");
        toolBrushButton.setOnClickListener(v -> {
            canvasView.setToolMode(FrameCanvasView.ToolMode.BRUSH);
            canvasView.selectDrawingBrush();
            rebuildBrushInspector(); updateToolSelection(); showInspectorPage(0);
        });
        toolEraserButton = railButton("橡皮");
        toolEraserButton.setOnClickListener(v -> {
            canvasView.setToolMode(FrameCanvasView.ToolMode.BRUSH);
            canvasView.selectEraserBrush();
            rebuildBrushInspector(); updateToolSelection(); showInspectorPage(0);
        });
        toolPickerButton = railButton("吸管");
        toolPickerButton.setOnClickListener(v -> {
            canvasView.setToolMode(FrameCanvasView.ToolMode.EYEDROPPER);
            updateToolSelection(); showInspectorPage(1);
        });
        toolFillButton = railButton("填充"); toolFillButton.setOnClickListener(v -> showFillPanel());
        toolShapeButton = railButton("形状"); toolShapeButton.setOnClickListener(v -> showShapePanel());
        toolSelectButton = railButton("选区"); toolSelectButton.setOnClickListener(v -> showSelectionPanel());
        toolTextButton = railButton("文字"); toolTextButton.setOnClickListener(v -> showTextPanel());
        toolGuideButton = railButton("辅助线"); toolGuideButton.setOnClickListener(v -> showGridPanel());
        toolPenButton = railButton("钢笔"); toolPenButton.setOnClickListener(v -> showPenPanel());
        toolSmoothButton = railButton("绘制平滑"); toolSmoothButton.setOnClickListener(v -> showSmoothingPanel());
        Button insertImage = railButton("插图"); insertImage.setOnClickListener(v -> openImagePicker());
        rail.addView(toolBrushButton); rail.addView(toolEraserButton); rail.addView(toolPickerButton);
        rail.addView(toolFillButton); rail.addView(toolShapeButton); rail.addView(toolSelectButton);
        rail.addView(toolTextButton); rail.addView(toolPenButton); rail.addView(toolGuideButton); rail.addView(toolSmoothButton); rail.addView(insertImage);
        updateToolSelection();
        ScrollView scroll = new ScrollView(this); scroll.setFillViewport(true); scroll.setVerticalScrollBarEnabled(false); scroll.addView(rail); return scroll;
    }

    private Button railButton(String label) {
        Button button = new Button(this);
        button.setText(label);
        button.setTextSize(11);
        button.setTextColor(TEXT);
        button.setAllCaps(false);
        button.setPadding(0, 0, 0, 0);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(dp(58), dp(48));
        params.setMargins(0, 0, 0, dp(3));
        button.setLayoutParams(params);
        button.setBackground(makeRounded(Color.rgb(43, 47, 60), 12));
        button.setOnTouchListener((v,e)->{ViewParent p=v.getParent();if(p!=null)p.requestDisallowInterceptTouchEvent(e.getActionMasked()!=MotionEvent.ACTION_UP&&e.getActionMasked()!=MotionEvent.ACTION_CANCEL);return false;});
        return button;
    }

    private void updateToolSelection() {
        if (toolBrushButton == null) return;
        boolean picker = canvasView.toolMode() == FrameCanvasView.ToolMode.EYEDROPPER;
        boolean brushMode = canvasView.toolMode() == FrameCanvasView.ToolMode.BRUSH;
        boolean eraser = brushMode && canvasView.brush().type == BrushSettings.Type.ERASER;
        toolBrushButton.setBackground(makeRounded(brushMode && !eraser ? ACCENT : Color.rgb(43, 47, 60), 12));
        toolEraserButton.setBackground(makeRounded(eraser ? ACCENT : Color.rgb(43, 47, 60), 12));
        toolPickerButton.setBackground(makeRounded(picker ? ACCENT : Color.rgb(43, 47, 60), 12));
        setToolHighlight(toolFillButton, FrameCanvasView.ToolMode.FILL); setToolHighlight(toolShapeButton, FrameCanvasView.ToolMode.SHAPE);
        setToolHighlight(toolSelectButton, FrameCanvasView.ToolMode.SELECT);
        setToolHighlight(toolTextButton, FrameCanvasView.ToolMode.TEXT);
        if(toolGuideButton!=null)toolGuideButton.setBackground(makeRounded(canvasView.gridMode()!=FrameCanvasView.GridMode.NONE?ACCENT:Color.rgb(43,47,60),12));
        setToolHighlight(toolPenButton, FrameCanvasView.ToolMode.PEN);
        if(toolSmoothButton!=null)toolSmoothButton.setBackground(makeRounded(canvasView.isSilkySmoothing()?ACCENT:Color.rgb(43,47,60),12));
    }

    private void activateTool(FrameCanvasView.ToolMode mode) { canvasView.setToolMode(mode); updateToolSelection(); }
    private void setToolHighlight(Button button, FrameCanvasView.ToolMode mode) {
        if (button != null) button.setBackground(makeRounded(canvasView.toolMode() == mode ? ACCENT : Color.rgb(43, 47, 60), 12));
    }

    private void showShapeMenu(View anchor) {
        PopupMenu menu = new PopupMenu(this, anchor);
        String[] names = {"直线", "矩形", "椭圆", "三角形", "箭头"};
        FrameCanvasView.ShapeType[] types = FrameCanvasView.ShapeType.values();
        for (int i = 0; i < names.length; i++) menu.getMenu().add(0, i, i, names[i]);
        menu.setOnMenuItemClickListener(item -> { canvasView.setShapeType(types[item.getItemId()]); activateTool(FrameCanvasView.ToolMode.SHAPE); return true; });
        menu.show();
    }

    private void showGridMenu(View anchor) {
        PopupMenu menu = new PopupMenu(this, anchor);
        String[] names = {"关闭辅助线", "小网格", "大网格", "三分构图"};
        FrameCanvasView.GridMode[] modes = FrameCanvasView.GridMode.values();
        for (int i = 0; i < names.length; i++) menu.getMenu().add(0, i, i, names[i]);
        menu.setOnMenuItemClickListener(item -> { canvasView.setGridMode(modes[item.getItemId()]); return true; }); menu.show();
    }

    private void showSelectionMenu(View anchor) {
        PopupMenu menu = new PopupMenu(this, anchor);
        menu.getMenu().add(0, 0, 0, "矩形选区"); menu.getMenu().add(0, 1, 1, "套索选区"); menu.getMenu().add(0, 2, 2, "手绘选区");
        menu.getMenu().add(1, 10, 3, "标准变形"); menu.getMenu().add(1, 11, 4, "自由变形");
        menu.getMenu().add(1, 12, 5, "扭曲"); menu.getMenu().add(1, 13, 6, "变形(16锚点)");
        menu.setOnMenuItemClickListener(item -> {
            if (item.getItemId() < 3) canvasView.setSelectionType(FrameCanvasView.SelectionType.values()[item.getItemId()]);
            else canvasView.setTransformMode(FrameCanvasView.TransformMode.values()[item.getItemId() - 10]);
            activateTool(FrameCanvasView.ToolMode.SELECT); return true;
        }); menu.show();
    }

    private void showPenMenu(View anchor) {
        PopupMenu menu = new PopupMenu(this, anchor);
        menu.getMenu().add(0, 0, 0, "绘制锚点/曲线"); menu.getMenu().add(0, 1, 1, "描边完成");
        menu.getMenu().add(0, 2, 2, "填充完成"); menu.getMenu().add(0, 3, 3, "清除路径");
        menu.setOnMenuItemClickListener(item -> {
            if (item.getItemId() == 1) canvasView.finishPenPath(false);
            else if (item.getItemId() == 2) canvasView.finishPenPath(true);
            else if (item.getItemId() == 3) canvasView.clearPenPath();
            else activateTool(FrameCanvasView.ToolMode.PEN); return true;
        }); menu.show();
    }

    private LinearLayout toolPanel(String title) {
        LinearLayout panel = new LinearLayout(this); panel.setOrientation(LinearLayout.VERTICAL); panel.setPadding(dp(14), dp(10), dp(14), dp(12));
        TextView heading = text(title, 17, TEXT); heading.setTypeface(heading.getTypeface(), 1); panel.addView(heading); return panel;
    }

    private void addToolChoice(LinearLayout panel, String label, View.OnClickListener action) {
        Button button = panelButton(label); button.setOnClickListener(action); panel.addView(button);
    }

    private void showSimpleToolPanel(String title, String hint) {
        LinearLayout panel = toolPanel(title); panel.addView(text(hint, 13, MUTED)); showToolView(panel);
    }

    private void showFillPanel() {
        canvasView.setFillColor(ActiveBrushState.get().color); activateTool(FrameCanvasView.ToolMode.FILL);
        LinearLayout panel = toolPanel("填充工具"); panel.addView(text("填充颜色", 13, MUTED));
        ColorWheelView wheel = new ColorWheelView(this); wheel.setColor(canvasView.fillColor());
        TextView preview = text(String.format(Locale.US,"#%06X",canvasView.fillColor()&0xffffff),13,contrastColor(canvasView.fillColor())); preview.setGravity(Gravity.CENTER); preview.setBackground(makeRounded(canvasView.fillColor(),9));
        wheel.setListener((color, finished) -> { canvasView.setFillColor(color); preview.setText(String.format(Locale.US,"#%06X",color&0xffffff)); preview.setTextColor(contrastColor(color)); preview.setBackground(makeRounded(color,9)); });
        panel.addView(wheel,new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,dp(158))); panel.addView(preview,new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,dp(42)));
        int[] colors={Color.BLACK,Color.WHITE,Color.RED,Color.rgb(255,174,52),Color.YELLOW,Color.GREEN,Color.BLUE,Color.rgb(121,89,240),Color.MAGENTA}; GridLayout swatches=new GridLayout(this); swatches.setColumnCount(5);
        for(int color:colors){Button b=miniButton("");b.setTag(color);b.setOnClickListener(v->{canvasView.setFillColor(color);wheel.setColor(color);preview.setText(String.format(Locale.US,"#%06X",color&0xffffff));preview.setTextColor(contrastColor(color));preview.setBackground(makeRounded(color,9));markSelectedColor(swatches,color);});GridLayout.LayoutParams lp=new GridLayout.LayoutParams();lp.width=dp(42);lp.height=dp(42);lp.setMargins(dp(3),dp(3),dp(3),dp(3));swatches.addView(b,lp);} markSelectedColor(swatches,canvasView.fillColor()); panel.addView(swatches);
        addSlider(panel,"填充透明度",100,Math.round(canvasView.fillOpacity()*100),p->canvasView.setFillOpacity(p/100f),p->p+"%"); panel.addView(text("点击闭合区域进行无缝填充",12,MUTED)); showToolView(panel);
    }

    private void showTextPanel() {
        activateTool(FrameCanvasView.ToolMode.TEXT); ScrollView scroll=new ScrollView(this); LinearLayout panel=toolPanel("文字工具");scroll.addView(panel);
        panel.addView(text("文字颜色",13,MUTED));ColorWheelView wheel=new ColorWheelView(this);wheel.setColor(textColor);wheel.setListener((color,finished)->{textColor=color;applyTextSettings();});panel.addView(wheel,new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,dp(142)));
        Spinner fonts=new Spinner(this);String[] fontNames={"无衬线","衬线","等宽","手写"};fonts.setAdapter(new android.widget.ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,fontNames));for(int i=0;i<fontNames.length;i++)if(fontNames[i].equals(textFont))fonts.setSelection(i);fonts.setOnItemSelectedListener(new SimpleItemSelectedListener(p->{textFont=fontNames[p];applyTextSettings();}));panel.addView(fonts,new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,dp(44)));
        Spinner styles=new Spinner(this);String[] styleNames={"常规","粗体","斜体","粗斜体"};styles.setAdapter(new android.widget.ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,styleNames));styles.setSelection(textStyle);styles.setOnItemSelectedListener(new SimpleItemSelectedListener(p->{textStyle=p;applyTextSettings();}));panel.addView(styles,new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,dp(44)));
        addSlider(panel,"字号",495,Math.round(textSize)-5,p->{textSize=p+5f;applyTextSettings();},p->(p+5)+" px");addSlider(panel,"透明度",100,Math.round(textOpacity*100),p->{textOpacity=p/100f;applyTextSettings();},p->p+"%");
        addSlider(panel,"旋转角度",360,Math.round(textAngle)+180,p->{textAngle=p-180f;applyTextSettings();},p->(p-180)+"°");addSlider(panel,"字间距",100,Math.round(textLetterSpacing*100),p->{textLetterSpacing=p/100f;applyTextSettings();},p->p+"%");addSlider(panel,"行间距",100,Math.round((textLineSpacing-1f)*100),p->{textLineSpacing=1f+p/100f;applyTextSettings();},p->(100+p)+"%");
        Button deleteText=panelButton("删除当前文字");deleteText.setOnClickListener(v->{if(canvasView.deleteActiveText()){refreshCurrentThumbnail();scheduleAutosave();toast("文字已删除");}else toast("没有可删除的当前文字");});panel.addView(deleteText);
        panel.addView(text("点击画布输入文字；完成后可拖动控制框移动。",12,MUTED));showToolView(scroll);
    }

    private void applyTextSettings(){if(canvasView!=null)canvasView.updateActiveText(textFont,textSize,textAngle,textStyle,textColor,textOpacity,textLetterSpacing,textLineSpacing);}
    private void resetTextDefaults(){textColor=Color.rgb(35,35,42);textStyle=0;textSize=64f;textAngle=0f;textOpacity=1f;textLetterSpacing=0f;textLineSpacing=1.2f;textFont="无衬线";}

    private void showShapePanel() {
        ScrollView scroll=new ScrollView(this); LinearLayout panel = toolPanel("形状与独立参数"); scroll.addView(panel);
        String[] names={"╱ 直线","□ 矩形","○ 椭圆","△ 三角形","→ 箭头"}; FrameCanvasView.ShapeType[] types=FrameCanvasView.ShapeType.values();
        for(int i=0;i<types.length;i++){final FrameCanvasView.ShapeType type=types[i];Button choice=panelButton(names[i]);boolean selected=canvasView.shapeType()==type;choice.setSelected(selected);choice.setBackground(makeRounded(selected?ACCENT:Color.rgb(49,53,68),9));choice.setOnClickListener(v->{canvasView.setShapeType(type);activateTool(FrameCanvasView.ToolMode.SHAPE);showShapePanel();});panel.addView(choice);}
        panel.addView(text("当前形状参数",14,MUTED)); ColorWheelView wheel=new ColorWheelView(this);wheel.setColor(canvasView.shapeColor());wheel.setListener((color,finished)->canvasView.setShapeColor(color));panel.addView(wheel,new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,dp(142)));
        addSlider(panel,"线条粗细",200,Math.round(canvasView.shapeWidth())-1,p->canvasView.setShapeWidth(p+1),p->(p+1)+" px");
        addSlider(panel,"透明度",100,Math.round(canvasView.shapeOpacity()*100),p->canvasView.setShapeOpacity(p/100f),p->p+"%");
        if(canvasView.shapeType()!=FrameCanvasView.ShapeType.ARROW){ToggleButton dashed=new ToggleButton(this);dashed.setTextOn("线条：虚线");dashed.setTextOff("线条：实线");dashed.setChecked(canvasView.shapeDashed());dashed.setOnCheckedChangeListener((b,checked)->canvasView.setShapeDashed(checked));panel.addView(dashed,new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,dp(42)));}
        if(canvasView.shapeType()==FrameCanvasView.ShapeType.RECTANGLE)addSlider(panel,"圆角半径",200,Math.round(canvasView.shapeCornerRadius()),canvasView::setCornerRadius,p->p+" px");
        if(canvasView.shapeType()==FrameCanvasView.ShapeType.ARROW){panel.addView(text("箭头样式",13,MUTED));String[] arrows={"→ 单向箭头","↔ 双向箭头","➤ 实心箭头","» 连续箭头"};for(int i=0;i<arrows.length;i++){final int style=i;Button b=panelButton(arrows[i]);b.setBackground(makeRounded(canvasView.arrowStyle()==i?ACCENT:Color.rgb(49,53,68),9));b.setOnClickListener(v->{canvasView.setArrowStyle(style);showShapePanel();});panel.addView(b);}}
        showToolView(scroll); activateTool(FrameCanvasView.ToolMode.SHAPE);
    }

    private void showGridPanel() {
        activateTool(FrameCanvasView.ToolMode.GUIDE);LinearLayout panel = toolPanel("辅助线实例"); String[] names = {"关闭辅助线", "▦ 小网格", "▦ 大网格", "# 三分构图"}; FrameCanvasView.GridMode[] modes = FrameCanvasView.GridMode.values();
        for (int i = 0; i < names.length; i++) { final int index = i;Button choice=panelButton(names[i]);boolean selected=canvasView.gridMode()==modes[i];choice.setSelected(selected);choice.setBackground(makeRounded(selected?ACCENT:Color.rgb(49,53,68),9));choice.setOnClickListener(v->{canvasView.setGridMode(modes[index]);showGridPanel();});panel.addView(choice); }
        panel.addView(text("当前选择："+names[canvasView.gridMode().ordinal()],13,MUTED));showToolView(panel);
    }

    private void showSelectionPanel() {
        LinearLayout panel = toolPanel("选区与变形"); String[] selections = {"▭ 矩形选区", "○ 椭圆选区", "〰 套索选区"};
        panel.addView(text("选区方式",13,MUTED));for (int i = 0; i < selections.length; i++) { final int index = i;Button choice=panelButton(selections[i]);boolean selected=canvasView.selectionType()==FrameCanvasView.SelectionType.values()[i];choice.setBackground(makeRounded(selected?ACCENT:Color.rgb(49,53,68),9));choice.setOnClickListener(v->{canvasView.setSelectionType(FrameCanvasView.SelectionType.values()[index]);activateTool(FrameCanvasView.ToolMode.SELECT);showSelectionPanel();});panel.addView(choice); }
        panel.addView(text("变形方式", 13, MUTED)); String[] transforms = {"标准（等比例）", "自由（宽高独立）", "扭曲", "变形（16锚点）"};
        for (int i = 0; i < transforms.length; i++) { final int index = i;Button choice=panelButton(transforms[i]);boolean selected=canvasView.transformMode()==FrameCanvasView.TransformMode.values()[i];choice.setBackground(makeRounded(selected?ACCENT:Color.rgb(49,53,68),9));choice.setOnClickListener(v->{canvasView.setTransformMode(FrameCanvasView.TransformMode.values()[index]);showSelectionPanel();});panel.addView(choice); }
        panel.addView(text("当前："+selections[canvasView.selectionType().ordinal()]+" / "+transforms[canvasView.transformMode().ordinal()],13,MUTED));
        addToolChoice(panel,"复制选区",v->{if(canvasView.copySelection()){refreshCurrentThumbnail();scheduleAutosave();}else toast("请先创建选区");});addToolChoice(panel,"删除选区内容",v->{if(canvasView.deleteSelectionPixels()){refreshCurrentThumbnail();scheduleAutosave();}else toast("请先创建选区");});addToolChoice(panel,"重置当前变形",v->canvasView.resetSelectionTransform());
        showToolView(panel); activateTool(FrameCanvasView.ToolMode.SELECT);
    }

    private void showImageTransformPanel() {
        LinearLayout panel=toolPanel("插图变形");
        panel.addView(text("变形模式",13,MUTED));
        String[] transforms={"标准（等比例）","自由（宽高独立）","扭曲（8锚点）","变形（16锚点）"};
        for(int i=0;i<transforms.length;i++){
            final int index=i;Button choice=panelButton(transforms[i]);
            boolean selected=canvasView.transformMode()==FrameCanvasView.TransformMode.values()[i];
            choice.setSelected(selected);choice.setBackground(makeRounded(selected?ACCENT:Color.rgb(49,53,68),9));
            choice.setOnClickListener(v->{canvasView.setTransformMode(FrameCanvasView.TransformMode.values()[index]);activateTool(FrameCanvasView.ToolMode.SELECT);showImageTransformPanel();});
            panel.addView(choice);
        }
        panel.addView(text("当前："+transforms[canvasView.transformMode().ordinal()],13,MUTED));
        addToolChoice(panel,"删除当前插图",v->{if(canvasView.deleteSelectionPixels()){refreshCurrentThumbnail();scheduleAutosave();showSimpleToolPanel("插图","当前插图已删除");}});
        showToolView(panel);activateTool(FrameCanvasView.ToolMode.SELECT);
    }

    private void showPenPanel() {
        ScrollView scroll=new ScrollView(this);LinearLayout panel=toolPanel("PS 钢笔工具");scroll.addView(panel);activateTool(FrameCanvasView.ToolMode.PEN);
        panel.addView(text("点击添加节点；拖动节点移动；长按节点切换直线/贝塞尔；蓝色手柄可调整曲线。",12,MUTED));
        ToggleButton fill=new ToggleButton(this);fill.setTextOn("填充：开启");fill.setTextOff("填充：关闭");fill.setOnCheckedChangeListener((b,v)->canvasView.setPenFill(v));panel.addView(fill);
        panel.addView(text("填充颜色",12,MUTED));ColorWheelView fillWheel=new ColorWheelView(this);fillWheel.setColor(Color.rgb(79,140,255));fillWheel.setListener((c,f)->canvasView.setPenFillColor(c));panel.addView(fillWheel,new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,dp(125)));addSlider(panel,"填充透明度",100,35,p->canvasView.setPenFillOpacity(p/100f),p->p+"%");
        ToggleButton stroke=new ToggleButton(this);stroke.setTextOn("描边：开启");stroke.setTextOff("描边：关闭");stroke.setChecked(true);stroke.setOnCheckedChangeListener((b,v)->canvasView.setPenStroke(v));panel.addView(stroke);
        panel.addView(text("描边颜色",12,MUTED));ColorWheelView strokeWheel=new ColorWheelView(this);strokeWheel.setColor(Color.rgb(17,24,39));strokeWheel.setListener((c,f)->canvasView.setPenStrokeColor(c));panel.addView(strokeWheel,new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,dp(125)));addSlider(panel,"描边透明度",100,100,p->canvasView.setPenStrokeOpacity(p/100f),p->p+"%");addSlider(panel,"描边粗细",79,3,p->canvasView.setPenStrokeWidth(p+1f),p->(p+1)+" px");
        Spinner styles=new Spinner(this);String[] names={"实线","虚线","点线","终点箭头","双向箭头"};styles.setAdapter(new android.widget.ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,names));styles.setOnItemSelectedListener(new SimpleItemSelectedListener(canvasView::setPenStrokeStyle));panel.addView(styles,new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,dp(44)));
        addToolChoice(panel,"闭合路径",v->canvasView.setPenClosed(true));addToolChoice(panel,"打开路径",v->canvasView.setPenClosed(false));addToolChoice(panel,"全部转为平滑曲线",v->canvasView.smoothAllPenNodes());addToolChoice(panel,"撤销最后锚点",v->canvasView.undoPenAnchor());addToolChoice(panel,"删除选中锚点",v->canvasView.deleteSelectedPenAnchor());addToolChoice(panel,"完成并烘焙路径",v->canvasView.finishPenPath(false));addToolChoice(panel,"清除路径",v->canvasView.clearPenPath());showToolView(scroll);
    }

    private View buildInspector() {
        LinearLayout inspector = new LinearLayout(this);
        inspector.setOrientation(LinearLayout.VERTICAL);
        inspector.setBackgroundColor(PANEL_2);
        LinearLayout switcher = new LinearLayout(this); switcher.setPadding(dp(8), dp(6), dp(8), dp(6));
        Button toolsButton = miniButton("工具实例"); Button layersButton = miniButton("图层");
        switcher.addView(toolsButton, new LinearLayout.LayoutParams(0, dp(42), 1f)); switcher.addView(layersButton, new LinearLayout.LayoutParams(0, dp(42), 1f));
        inspector.addView(switcher, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(54)));
        inspectorContent = new FrameLayout(this);
        inspectorPages.clear();
        inspectorPages.add(buildBrushInspectorPage());
        inspectorPages.add(buildColorInspectorPage());
        FrameLayout pageHost = new FrameLayout(this); pageHost.addView(inspectorContent, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        layerInspectorView = buildLayerInspectorPage(); pageHost.addView(layerInspectorView, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        layerInspectorView.setVisibility(View.GONE); inspector.addView(pageHost, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        toolsButton.setOnClickListener(v -> { inspectorContent.setVisibility(View.VISIBLE); layerInspectorView.setVisibility(View.GONE); toolsButton.setBackground(makeRounded(ACCENT, 9)); layersButton.setBackground(makeRounded(Color.rgb(52, 56, 70), 9)); });
        layersButton.setOnClickListener(v -> { inspectorContent.setVisibility(View.GONE); layerInspectorView.setVisibility(View.VISIBLE); refreshLayers(); layersButton.setBackground(makeRounded(ACCENT, 9)); toolsButton.setBackground(makeRounded(Color.rgb(52, 56, 70), 9)); });
        toolsButton.setBackground(makeRounded(ACCENT, 9));
        showInspectorPage(0);
        refreshLayers();
        return inspector;
    }

    private void showInspectorPage(int index) {
        if (inspectorPages.isEmpty()) return;
        int safe = Math.max(0, Math.min(index, inspectorPages.size() - 1));
        showToolView(inspectorPages.get(safe));
        if (safe == 1 && colorWheel != null) colorWheel.setColor(canvasView.brush().color);
    }

    private void rebuildBrushInspector() {
        if (inspectorContent == null || inspectorPages.isEmpty()) return;
        View replacement = buildBrushInspectorPage();
        inspectorPages.set(0, replacement);
        showInspectorPage(0);
    }

    private void showSmoothingPanel(){ScrollView scroll=new ScrollView(this);LinearLayout panel=toolPanel("绘制平滑");scroll.addView(panel);ToggleButton enabled=new ToggleButton(this);enabled.setTextOn("绘制平滑：开启");enabled.setTextOff("绘制平滑：关闭");enabled.setChecked(canvasView.isSilkySmoothing());enabled.setOnCheckedChangeListener((v,on)->{canvasView.setSilkySmoothing(on);updateToolSelection();});panel.addView(enabled,new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,dp(48)));panel.addView(text("绘制时显示实时轨迹；抬笔后自动替换成处理后的平滑曲线。",13,MUTED));addSlider(panel,"平滑强度",300,Math.round(canvasView.smoothingStrength()*100),p->canvasView.setSmoothingStrength(p/100f),p->{float v=p/100f;return String.format(Locale.US,"%.2f  %s",v,v<1?"轻度":v<2?"强力":"极强");});showToolView(scroll);updateToolSelection();}

    private void showToolView(View view) {
        if (inspectorContent == null) return; if (view.getParent() instanceof ViewGroup) ((ViewGroup) view.getParent()).removeView(view);
        inspectorContent.setVisibility(View.VISIBLE); if (layerInspectorView != null) layerInspectorView.setVisibility(View.GONE);
        inspectorContent.removeAllViews(); inspectorContent.addView(view, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }

    private void showBrushDesignMenu(){new AlertDialog.Builder(this).setTitle("画笔设计").setItems(new String[]{"新建画笔","管理画笔"},(d,which)->{if(which==0)showNewBrushDesigner();else showBrushManager();}).setNegativeButton("关闭",null).show();}

    private void showNewBrushDesigner(){
        BrushSettings b=new BrushSettings();b.presetName=canvasView.nextCustomBrushName();b.color=canvasView.brush().color;b.size=52f;b.spacing=.18f;b.opacity=.78f;b.flow=.68f;b.smoothing=.10f;b.pressureSize=.55f;b.pressureOpacity=.45f;
        Dialog dialog=new Dialog(this,android.R.style.Theme_DeviceDefault_NoActionBar_Fullscreen);LinearLayout root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setBackgroundColor(Color.rgb(25,28,36));
        LinearLayout top=new LinearLayout(this);top.setGravity(Gravity.CENTER_VERTICAL);top.setPadding(dp(12),dp(5),dp(12),dp(5));TextView title=text("自定义画笔设计器",19,TEXT);title.setTypeface(title.getTypeface(),1);top.addView(title,new LinearLayout.LayoutParams(dp(210),dp(48)));EditText name=new EditText(this);name.setHint("画笔名称");name.setText(b.presetName);name.setTextColor(TEXT);top.addView(name,new LinearLayout.LayoutParams(0,dp(48),1));Button close=toolbarButton("退出");Button save=toolbarButton("保存画笔");top.addView(close);top.addView(save);root.addView(top,new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,dp(58)));
        LinearLayout body=new LinearLayout(this);body.setOrientation(LinearLayout.HORIZONTAL);body.setPadding(dp(6),dp(4),dp(6),dp(6));root.addView(body,new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,0,1));
        BrushTipDesignerView designer=new BrushTipDesignerView(this);designer.setDesignColor(Color.BLACK);BrushTestCanvasView test=new BrushTestCanvasView(this,b);
        LinearLayout left=new LinearLayout(this);left.setOrientation(LinearLayout.HORIZONTAL);left.setBackgroundColor(PANEL_BG);LinearLayout leftPanel=new LinearLayout(this);leftPanel.setOrientation(LinearLayout.VERTICAL);leftPanel.setPadding(dp(8),dp(6),dp(12),dp(10));ScrollView leftScroll=new ScrollView(this);leftScroll.addView(leftPanel);left.addView(leftScroll,new LinearLayout.LayoutParams(dp(270),ViewGroup.LayoutParams.MATCH_PARENT));LinearLayout leftCanvas=new LinearLayout(this);leftCanvas.setOrientation(LinearLayout.VERTICAL);leftCanvas.setPadding(dp(8),dp(4),dp(8),dp(8));TextView designStatus=text("画笔设计 · 当前工具：自由绘制",15,TEXT);leftCanvas.addView(designStatus,new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,dp(38)));leftCanvas.addView(designer,new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,0,1));left.addView(leftCanvas,new LinearLayout.LayoutParams(0,ViewGroup.LayoutParams.MATCH_PARENT,1));body.addView(left,new LinearLayout.LayoutParams(0,ViewGroup.LayoutParams.MATCH_PARENT,1));
        LinearLayout right=new LinearLayout(this);right.setOrientation(LinearLayout.HORIZONTAL);right.setBackgroundColor(PANEL_BG);LinearLayout rightPanel=new LinearLayout(this);rightPanel.setOrientation(LinearLayout.VERTICAL);rightPanel.setPadding(dp(10),dp(6),dp(12),dp(10));ScrollView rightScroll=new ScrollView(this);rightScroll.addView(rightPanel);right.addView(rightScroll,new LinearLayout.LayoutParams(dp(285),ViewGroup.LayoutParams.MATCH_PARENT));LinearLayout testBox=new LinearLayout(this);testBox.setOrientation(LinearLayout.VERTICAL);testBox.setPadding(dp(8),dp(4),dp(8),dp(8));LinearLayout testBar=new LinearLayout(this);testBar.setGravity(Gravity.CENTER_VERTICAL);testBar.addView(text("连续 Stamp 测试画布",15,TEXT),new LinearLayout.LayoutParams(0,dp(40),1));Button testUndo=miniButton("撤销");testUndo.setOnClickListener(v->test.undo());Button testClear=miniButton("清空");testClear.setOnClickListener(v->test.clearCanvas());testBar.addView(testUndo,new LinearLayout.LayoutParams(dp(70),dp(38)));testBar.addView(testClear,new LinearLayout.LayoutParams(dp(70),dp(38)));testBox.addView(testBar);testBox.addView(test,new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,0,1));right.addView(testBox,new LinearLayout.LayoutParams(0,ViewGroup.LayoutParams.MATCH_PARENT,1));body.addView(right,new LinearLayout.LayoutParams(0,ViewGroup.LayoutParams.MATCH_PARENT,1));
        leftPanel.addView(text("绘制工具",16,TEXT));String[] toolNames={"自由绘制","橡皮擦","圆形","方形","三角形","星形"};BrushTipDesignerView.Mode[] modes=BrushTipDesignerView.Mode.values();for(int row=0;row<3;row++){LinearLayout line=new LinearLayout(this);for(int col=0;col<2;col++){int i=row*2+col;Button bt=panelButton(toolNames[i]);final int at=i;bt.setOnClickListener(v->{designer.setMode(modes[at]);designStatus.setText("画笔设计 · 当前工具："+toolNames[at]);});line.addView(bt,new LinearLayout.LayoutParams(0,dp(43),1));}leftPanel.addView(line);}
        Button fillMode=panelButton("形状模式：填充");fillMode.setOnClickListener(v->fillMode.setText(designer.toggleFilled()?"形状模式：填充":"形状模式：轮廓"));leftPanel.addView(fillMode);addSlider(leftPanel,"绘制/轮廓粗细",79,15,p->designer.setDrawSize(p+1),p->(p+1)+" px");addSlider(leftPanel,"绘制/轮廓透明度",99,99,p->designer.setOpacity((p+1)/100f),p->(p+1)+"%");addSlider(leftPanel,"插入形状大小",230,82,p->designer.setShapeSize(p+10),p->(p+10)+" px");
        LinearLayout designOps=new LinearLayout(this);Button undoTip=miniButton("撤销");undoTip.setOnClickListener(v->designer.undo());Button clearTip=miniButton("清空");clearTip.setOnClickListener(v->designer.clearTip());Button white=miniButton("白色转透明");white.setOnClickListener(v->designer.removeWhite());for(Button bt:new Button[]{undoTip,clearTip,white})designOps.addView(bt,new LinearLayout.LayoutParams(0,dp(43),1));leftPanel.addView(designOps);Button apply=panelButton("应用笔尖到右侧测试");apply.setOnClickListener(v->{if(b.importedTip!=null&&!b.importedTip.isRecycled())b.importedTip.recycle();b.importedTip=designer.tipBitmap();test.setBrush(b);});leftPanel.addView(apply);
        rightPanel.addView(text("画笔测试参数",16,TEXT));ColorWheelView testWheel=new ColorWheelView(this);testWheel.setColor(b.color);testWheel.setListener((c,f)->{b.color=c;test.setBrush(b);});rightPanel.addView(testWheel,new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,dp(130)));addSlider(rightPanel,"画笔大小",218,50,p->{b.size=p+2;test.setBrush(b);},p->(p+2)+" px");addSlider(rightPanel,"笔印间距",118,16,p->{b.spacing=(p+2)/100f;test.setBrush(b);},p->(p+2)+"%");addSlider(rightPanel,"不透明度",95,73,p->{b.opacity=(p+5)/100f;test.setBrush(b);},p->(p+5)+"%");addSlider(rightPanel,"流量",95,63,p->{b.flow=(p+5)/100f;test.setBrush(b);},p->(p+5)+"%");addSlider(rightPanel,"路径平滑",75,10,p->{b.smoothing=p/100f;test.setBrush(b);},p->p+"%");addSlider(rightPanel,"压力控制大小",100,55,p->{b.pressureSize=p/100f;test.setBrush(b);},p->p+"%");addSlider(rightPanel,"压力控制深浅",100,45,p->{b.pressureOpacity=p/100f;test.setBrush(b);},p->p+"%");addSlider(rightPanel,"位置抖动",100,0,p->{b.scatter=p/100f;test.setBrush(b);},p->p+"%");addSlider(rightPanel,"大小抖动",90,0,p->{b.sizeJitter=p/100f;test.setBrush(b);},p->p+"%");addSlider(rightPanel,"角度抖动",180,0,p->{b.rotationJitter=p/180f;test.setBrush(b);},p->p+"°");
        close.setOnClickListener(v->dialog.dismiss());save.setOnClickListener(v->{String n=name.getText().toString().trim();if(n.isEmpty())n=canvasView.nextCustomBrushName();b.presetName=n;if(b.importedTip!=null&&!b.importedTip.isRecycled())b.importedTip.recycle();b.importedTip=designer.tipBitmap();b.grainMode=BrushSettings.GrainMode.TEXTURIZED;b.type=BrushSettings.Type.TEXTURE;canvasView.addCustomBrush(b);canvasView.setToolMode(FrameCanvasView.ToolMode.BRUSH);rebuildBrushInspector();updateToolSelection();dialog.dismiss();toast("已保存画笔：“"+b.presetName+"”");});
        dialog.setOnDismissListener(d->restoreMainToolInteraction());
        dialog.setContentView(root);Window window=dialog.getWindow();if(window!=null){window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT,ViewGroup.LayoutParams.MATCH_PARENT);window.setStatusBarColor(Color.rgb(18,20,27));window.setNavigationBarColor(Color.rgb(18,20,27));}dialog.show();if(dialog.getWindow()!=null)dialog.getWindow().setLayout(ViewGroup.LayoutParams.MATCH_PARENT,ViewGroup.LayoutParams.MATCH_PARENT);
    }

    private void showBrushManager(){List<BrushSettings> list=canvasView.customBrushes();if(list.isEmpty()){toast("还没有自定义画笔");return;}LinearLayout rows=new LinearLayout(this);rows.setOrientation(LinearLayout.VERTICAL);rows.setPadding(dp(16),dp(8),dp(16),dp(12));ScrollView scroll=new ScrollView(this);scroll.addView(rows);AlertDialog dialog=new AlertDialog.Builder(this).setTitle("管理画笔").setView(scroll).setNegativeButton("关闭",null).create();for(BrushSettings brush:list){LinearLayout row=new LinearLayout(this);row.setGravity(Gravity.CENTER_VERTICAL);row.setPadding(dp(8),dp(3),dp(8),dp(3));TextView label=text(brush.presetName,16,Color.BLACK);label.setSingleLine(true);label.setGravity(Gravity.CENTER_VERTICAL);row.addView(label,new LinearLayout.LayoutParams(dp(230),dp(50)));Button delete=miniButton("删除画笔");delete.setOnClickListener(v->new AlertDialog.Builder(this).setTitle("删除画笔").setMessage("只删除“"+brush.presetName+"”，其他画笔不会受影响。").setNegativeButton("取消",null).setPositiveButton("删除",(d,w)->{canvasView.deleteCustomBrush(brush);rebuildBrushInspector();dialog.dismiss();showBrushManager();}).show());Button rename=miniButton("重命名");rename.setOnClickListener(v->showBrushRenameDialog(brush.presetName,dialog));row.addView(delete,new LinearLayout.LayoutParams(dp(105),dp(42)));row.addView(rename,new LinearLayout.LayoutParams(dp(95),dp(42)));rows.addView(row);}dialog.setOnDismissListener(d->restoreMainToolInteraction());dialog.show();if(dialog.getWindow()!=null)dialog.getWindow().setLayout(dp(500),ViewGroup.LayoutParams.WRAP_CONTENT);}
    private void showBrushRenameDialog(String oldName,Dialog manager){EditText name=new EditText(this);name.setText(oldName);new AlertDialog.Builder(this).setTitle("重命名画笔").setView(name).setNegativeButton("取消",null).setPositiveButton("确定",(d,w)->{String n=name.getText().toString().trim();if(canvasView.renameCustomBrush(oldName,n)){rebuildBrushInspector();manager.dismiss();showBrushManager();}else toast("名称为空或已经存在");}).show();}
    private void restoreMainToolInteraction(){if(canvasView!=null)canvasView.cancelTransientInput();Button[] buttons={toolBrushButton,toolEraserButton,toolPickerButton,toolFillButton,toolShapeButton,toolSelectButton,toolTextButton,toolGuideButton,toolPenButton};for(Button button:buttons)if(button!=null){button.setEnabled(true);button.setClickable(true);}updateToolSelection();}

    private View buildBrushInspectorPage() {
        ScrollView scroll = new ScrollView(this);
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(16), dp(12), dp(16), dp(22));
        scroll.addView(panel);
        boolean eraserPanel = canvasView.brush().type == BrushSettings.Type.ERASER;
        BrushSettings b = canvasView.brush(); brushPreview = null;
        if (!eraserPanel) {
        TextView colorHeading = text("颜色", 17, TEXT); colorHeading.setTypeface(colorHeading.getTypeface(), 1); panel.addView(colorHeading);
        ColorWheelView brushColorWheel = new ColorWheelView(this); brushColorWheel.setColor(canvasView.brush().color);
        brushColorWheel.setListener((color, finished) -> {
            updateColorPreview(brushColorPreview, color);
            setBrushColor(color, finished);
        });
        panel.addView(brushColorWheel, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(108)));
        brushColorPreview = text(String.format(Locale.US, "#%06X", canvasView.brush().color & 0xFFFFFF), 13, contrastColor(canvasView.brush().color));
        brushColorPreview.setGravity(Gravity.CENTER);
        brushColorPreview.setBackground(makeRounded(canvasView.brush().color, 9));
        brushColorPreview.setOnClickListener(v -> showColorDialog());
        panel.addView(brushColorPreview, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(34)));
        panel.addView(buildPalette(true)); panel.addView(text("最近绘画使用的颜色", 12, MUTED));
        brushHistoryColorGrid = new GridLayout(this); brushHistoryColorGrid.setColumnCount(5);
        for (Integer color : recentColors) { Button swatch = miniButton(""); swatch.setTag(color); swatch.setOnClickListener(v -> setBrushColor(color, true)); brushHistoryColorGrid.addView(swatch, new ViewGroup.LayoutParams(dp(34), dp(28))); }
        markSelectedColor(brushHistoryColorGrid, canvasView.brush().color);
        panel.addView(brushHistoryColorGrid); panel.addView(spacer(10));
        }
        TextView parameterHeading = text(eraserPanel ? "橡皮参数" : "画笔参数", 17, TEXT); parameterHeading.setTypeface(parameterHeading.getTypeface(), 1); panel.addView(parameterHeading);
        if (!eraserPanel) {
        brushPresetLabel = text(canvasView.brush().presetName, 17, TEXT);
        brushPresetLabel.setTypeface(brushPresetLabel.getTypeface(), 1);
        panel.addView(brushPresetLabel);
        panel.addView(text("笔刷库（内置 CC0 开源笔刷）", 12, MUTED));
        BrushPresetAdapter presetAdapter = new BrushPresetAdapter(this, canvasView.brushes());
        Button brushChooser = panelButton("选择画笔：" + canvasView.brush().presetName + " ▼");
        ListView brushList = new ListView(this); brushList.setAdapter(presetAdapter);
        brushList.setDividerHeight(dp(1)); brushList.setVerticalScrollBarEnabled(true);
        brushList.setScrollbarFadingEnabled(false); brushList.setScrollBarStyle(View.SCROLLBARS_INSIDE_OVERLAY);
        brushList.setSmoothScrollbarEnabled(true); brushList.setFastScrollEnabled(true);
        brushList.setOnTouchListener((v,event)->{ViewParent parent=v.getParent();if(parent!=null)parent.requestDisallowInterceptTouchEvent(event.getActionMasked()!=MotionEvent.ACTION_UP&&event.getActionMasked()!=MotionEvent.ACTION_CANCEL);return false;});
        brushList.setVisibility(View.GONE);
        panel.addView(brushChooser, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(44)));
        panel.addView(brushList, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(220)));
        brushChooser.setOnClickListener(v -> { boolean open=brushList.getVisibility()!=View.VISIBLE; brushList.setVisibility(open?View.VISIBLE:View.GONE); brushChooser.setText((open?"收起画笔：":"选择画笔：")+canvasView.brush().presetName+(open?" ▲":" ▼")); if(open)brushList.setSelection(presetAdapter.positionForSourceIndex(canvasView.selectedBrushIndex())); });
        brushList.setOnItemClickListener((parent, view, position, id) -> {
            if (canvasView.brush().type == BrushSettings.Type.ERASER) return;
            int sourceIndex=presetAdapter.getSourceIndex(position); if(sourceIndex==canvasView.selectedBrushIndex()){brushList.setVisibility(View.GONE);return;}
            canvasView.selectBrush(sourceIndex); canvasView.setToolMode(FrameCanvasView.ToolMode.BRUSH);
            rebuildBrushInspector(); updateToolSelection();
        });
        }
        addSlider(panel, "大小", 499, Math.round(b.size) - 1, p -> { b.size = p + 1f; if (b.type == BrushSettings.Type.ERASER) ActiveBrushState.get().eraserSize = b.size; else ActiveBrushState.get().size = b.size; }, p -> (p + 1) + " px");
        addSlider(panel, "透明度", 100, Math.round(b.opacity * 100), p -> b.opacity = p / 100f, p -> p + "%");
        Button expand = panelButton("展开高级画笔参数 ▼"); panel.addView(expand);
        Button resetBrush = panelButton("重置当前画笔参数");
        resetBrush.setOnClickListener(v -> { canvasView.resetCurrentBrush(); rebuildBrushInspector(); toast("当前画笔参数已重置"); });
        panel.addView(resetBrush);
        LinearLayout advanced = new LinearLayout(this); advanced.setOrientation(LinearLayout.VERTICAL); advanced.setVisibility(View.GONE);
        addSlider(advanced, "硬度", 100, Math.round(b.hardness * 100), p -> b.hardness = p / 100f, p -> p + "%");
        addSlider(advanced, "流量", 100, Math.round(b.flow * 100), p -> b.flow = p / 100f, p -> p + "%");
        addSlider(advanced, "间距", 98, Math.max(0, Math.round(b.spacing * 100) - 2), p -> b.spacing = (p + 2) / 100f, p -> (p + 2) + "%");
        addSlider(advanced, "线条稳定", 92, Math.round(b.smoothing * 100), p -> b.smoothing = p / 100f, p -> p + "%");
        addSlider(advanced, "散布", 200, Math.round(b.scatter * 100), p -> b.scatter = p / 100f, p -> p + "%");
        addSlider(advanced, "大小抖动", 100, Math.round(b.sizeJitter * 100), p -> b.sizeJitter = p / 100f, p -> p + "%");
        addSlider(advanced, "笔尖圆度", 100, Math.round(b.roundness * 100), p -> b.roundness = Math.max(0.08f, p / 100f), p -> p + "%");
        addSlider(advanced, "压力→大小", 100, Math.round(b.pressureSize * 100), p -> b.pressureSize = p / 100f, p -> p + "%");
        addSlider(advanced, "压力→透明", 100, Math.round(b.pressureOpacity * 100), p -> b.pressureOpacity = p / 100f, p -> p + "%");
        panel.addView(advanced);
        expand.setOnClickListener(v -> { boolean show = advanced.getVisibility() != View.VISIBLE; advanced.setVisibility(show ? View.VISIBLE : View.GONE); expand.setText(show ? "收起高级画笔参数 ▲" : "展开高级画笔参数 ▼"); });
        panel.addView(spacer(10));
        return scroll;
    }

    private View buildLayerInspectorPage() {
        ScrollView scroll = new ScrollView(this);
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(14), dp(12), dp(14), dp(20));
        scroll.addView(panel);
        TextView heading = text("当前帧图层", 17, TEXT);
        heading.setTypeface(heading.getTypeface(), 1);
        panel.addView(heading);
        layerStatus = text("图层 1 / 1", 12, MUTED);
        panel.addView(layerStatus);
        layerList = new LinearLayout(this);
        layerList.setOrientation(LinearLayout.VERTICAL);
        panel.addView(layerList);
        GridLayout actions = new GridLayout(this);
        actions.setColumnCount(4);
        addLayerAction(actions, "+ 图层", v -> { recordGlobalChange(); canvasView.addLayer(); refreshLayers(); refreshCurrentThumbnail(); scheduleAutosave(); });
        addLayerAction(actions, "复制", v -> { recordGlobalChange(); canvasView.duplicateLayer(); refreshLayers(); refreshCurrentThumbnail(); scheduleAutosave(); });
        addLayerAction(actions, "删除", v -> { recordGlobalChange(); canvasView.deleteLayer(); refreshLayers(); refreshCurrentThumbnail(); scheduleAutosave(); });
        addLayerAction(actions, "上移", v -> { recordGlobalChange(); canvasView.moveLayer(1); refreshLayers(); refreshCurrentThumbnail(); scheduleAutosave(); });
        addLayerAction(actions, "下移", v -> { recordGlobalChange(); canvasView.moveLayer(-1); refreshLayers(); refreshCurrentThumbnail(); scheduleAutosave(); });
        addLayerAction(actions, "显示", v -> { recordGlobalChange(); canvasView.toggleLayerVisible(); refreshLayers(); refreshCurrentThumbnail(); scheduleAutosave(); });
        addLayerAction(actions, "锁定", v -> { recordGlobalChange(); canvasView.toggleLayerLocked(); refreshLayers(); scheduleAutosave(); });
        panel.addView(actions);
        layerOpacityLabel = text("图层透明度 100%", 12, MUTED);
        panel.addView(layerOpacityLabel);
        layerOpacityBar = new SeekBar(this);
        layerOpacityBar.setMax(255); layerOpacityBar.setProgress(255);
        layerOpacityBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                layerOpacityLabel.setText("图层透明度 " + Math.round(progress * 100f / 255f) + "%");
                if (fromUser && !updatingLayerControls) canvasView.setLayerOpacity(progress);
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) { if (!updatingLayerControls) recordGlobalChange(); }
            @Override public void onStopTrackingTouch(SeekBar seekBar) { refreshCurrentThumbnail(); scheduleAutosave(); }
        });
        panel.addView(layerOpacityBar);
        return scroll;
    }

    private View buildColorInspectorPage() {
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(12), dp(10), dp(12), dp(12));
        TextView heading = text("颜色圆盘", 17, TEXT);
        heading.setTypeface(heading.getTypeface(), 1);
        page.addView(heading);
        colorWheel = new ColorWheelView(this);
        colorWheel.setColor(canvasView.brush().color);
        colorWheel.setListener((color, finished) -> setBrushColor(color, finished));
        page.addView(colorWheel, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        colorPreview = text("#23232A", 13, Color.WHITE);
        colorPreview.setGravity(Gravity.CENTER);
        colorPreview.setBackground(makeRounded(canvasView.brush().color, 9));
        colorPreview.setOnClickListener(v -> showColorDialog());
        page.addView(colorPreview, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(42)));
        page.addView(buildPalette(false));
        page.addView(text("最近使用的 10 个颜色", 12, MUTED));
        colorHistoryGrid = new GridLayout(this); colorHistoryGrid.setColumnCount(5); page.addView(colorHistoryGrid);
        refreshColorHistory();
        TextView hint = text("吸管：选择左侧“吸管”，在画布上按住并移动，松开后自动回到画笔。", 12, MUTED);
        page.addView(hint);
        return page;
    }

    private void addLayerAction(GridLayout grid, String label, View.OnClickListener listener) {
        Button button = miniButton(label);
        button.setOnClickListener(listener);
        GridLayout.LayoutParams params = new GridLayout.LayoutParams();
        params.width = dp(88); params.height = dp(34); params.setMargins(dp(2), dp(2), dp(2), dp(2));
        grid.addView(button, params);
    }

    private View buildPalette(boolean brushPanel) {
        int[] colors = { Color.rgb(35, 35, 42), Color.WHITE, Color.rgb(235, 75, 75),
                Color.rgb(255, 174, 52), Color.rgb(255, 223, 65), Color.rgb(55, 190, 115),
                Color.rgb(60, 145, 245), Color.rgb(121, 89, 240), Color.rgb(232, 87, 175) };
        GridLayout grid = new GridLayout(this);
        grid.setColumnCount(5);
        grid.setPadding(0, dp(6), 0, dp(6));
        for (int color : colors) {
            Button swatch = new Button(this);
            swatch.setTag(color); swatch.setPadding(0,0,0,0);
            swatch.setContentDescription(String.format(Locale.US, "#%06X", 0xFFFFFF & color));
            swatch.setOnClickListener(v -> setBrushColor(color));
            GridLayout.LayoutParams params = new GridLayout.LayoutParams();
            params.width = dp(34); params.height = dp(34); params.setMargins(dp(2), dp(2), dp(2), dp(2));
            grid.addView(swatch, params);
        }
        markSelectedColor(grid, canvasView.brush().color);
        if (brushPanel) brushCommonColorGrid = grid; else colorCommonColorGrid = grid;
        return grid;
    }

    private void markSelectedColor(GridLayout grid, int selected) {
        for (int i=0;i<grid.getChildCount();i++) { View child=grid.getChildAt(i); if (!(child instanceof Button) || !(child.getTag() instanceof Integer)) continue;
            int color=(Integer)child.getTag(); boolean active=color==selected; Button button=(Button)child;
            GradientDrawable background=makeRounded(color, active?10:16); background.setStroke(dp(active?3:1), active?contrastColor(color):Color.argb(90,255,255,255)); button.setBackground(background);
            button.setText(active?"✓":""); button.setTextColor(contrastColor(color)); button.setTextSize(18); button.setTypeface(button.getTypeface(), active?1:0);
        }
    }

    private View buildTimeline() {
        LinearLayout area = new LinearLayout(this);
        area.setOrientation(LinearLayout.HORIZONTAL);
        area.setGravity(Gravity.CENTER_VERTICAL);
        area.setPadding(dp(8), dp(6), dp(8), dp(6));
        area.setBackgroundColor(Color.rgb(20, 22, 30));
        GridLayout actions = new GridLayout(this);
        actions.setColumnCount(4);
        addTimelineAction(actions, "+ 空白", v -> { recordGlobalChange(); canvasView.addBlankFrame(defaultDuration()); loopEnd++; refreshTimeline(); scheduleAutosave(); });
        addTimelineAction(actions, "绘画→下帧", v -> copyDrawingToNext());
        addTimelineAction(actions, "删除", v -> { thumbnailGeneration++; deleteCurrentTrackFrame(); });
        addTimelineAction(actions, "帧时长", v -> showDurationDialog());
        addTimelineAction(actions, "← 移帧", v -> moveFrameAndShow(-1));
        addTimelineAction(actions, "移帧 →", v -> moveFrameAndShow(1));
        addTimelineAction(actions, "循环起点", v -> { loopStart = canvasView.currentIndex(); if (loopEnd < loopStart) loopEnd = loopStart; updateTimelineSelection(); scheduleAutosave(); });
        addTimelineAction(actions, "循环终点", v -> { loopEnd = canvasView.currentIndex(); if (loopStart > loopEnd) loopStart = loopEnd; updateTimelineSelection(); scheduleAutosave(); });
        addTimelineAction(actions, "全区循环", v -> { loopStart = 0; loopEnd = canvasView.frames().size() - 1; updateTimelineSelection(); scheduleAutosave(); });
        activeTrackButton = addTimelineAction(actions, "轨道 1", v -> showTrackSelector());
        addTimelineAction(actions, "+ 新轨道", v -> addTimelineTrack());
        addTimelineAction(actions, "导入轨道素材", v -> showTrackImportChoice());
        area.addView(actions, new LinearLayout.LayoutParams(dp(376), ViewGroup.LayoutParams.MATCH_PARENT));
        LinearLayout timelineArea=new LinearLayout(this);timelineArea.setOrientation(LinearLayout.VERTICAL);
        timelineScrollBar=new SeekBar(this);timelineScrollBar.setMax(1);timelineScrollBar.setProgress(0);
        timelineScrollBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onStartTrackingTouch(SeekBar b){}public void onStopTrackingTouch(SeekBar b){}public void onProgressChanged(SeekBar b,int progress,boolean fromUser){if(fromUser&&timelineScroll!=null){syncingTimelineScroll=true;timelineScroll.scrollTo(progress,0);syncingTimelineScroll=false;}}});
        timelineArea.addView(timelineScrollBar,new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,dp(26)));
        timelineScroll = new HorizontalScrollView(this);
        timelineScroll.setFillViewport(true);
        timelineScroll.setLayerType(View.LAYER_TYPE_HARDWARE,null);
        timelineScroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        timelineScroll.setHorizontalFadingEdgeEnabled(false);
        if(Build.VERSION.SDK_INT>=23)timelineScroll.setOnScrollChangeListener((v,x,y,oldX,oldY)->{if(!syncingTimelineScroll&&timelineScrollBar!=null)timelineScrollBar.setProgress(Math.min(timelineScrollBar.getMax(),x));});
        timelineStrip = new LinearLayout(this);
        timelineStrip.setOrientation(LinearLayout.HORIZONTAL);
        timelineStrip.setGravity(Gravity.CENTER_VERTICAL);
        timelineScroll.addView(timelineStrip);
        timelineArea.addView(timelineScroll,new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,0,1f));
        area.addView(timelineArea, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
        return area;
    }

    private Button addTimelineAction(GridLayout grid, String label, View.OnClickListener listener) {
        Button button = miniButton(label);
        button.setOnClickListener(listener);
        button.setOnTouchListener((v,e)->{if(e.getActionMasked()==MotionEvent.ACTION_DOWN){v.setBackground(makeRounded(ACCENT,8));v.animate().scaleX(.96f).scaleY(.96f).setDuration(35).start();}else if(e.getActionMasked()==MotionEvent.ACTION_UP||e.getActionMasked()==MotionEvent.ACTION_CANCEL){v.setBackground(makeRounded(v==activeTrackButton?ACCENT:PANEL_2,8));v.animate().scaleX(1f).scaleY(1f).setDuration(45).start();}return false;});
        GridLayout.LayoutParams params = new GridLayout.LayoutParams();
        params.width = dp(90); params.height = dp(42); params.setMargins(dp(2), dp(2), dp(2), dp(2));
        grid.addView(button, params);
        return button;
    }

    private int trackCount() { int count=1;for(AnimationFrame frame:canvasView.frames())count=Math.max(count,frame.layers.size());return count; }

    private void normalizeTrackLayers(){int count=trackCount();for(AnimationFrame frame:canvasView.frames())while(frame.layers.size()<count)frame.layers.add(new FrameLayer("轨道 "+(frame.layers.size()+1),frame.width(),frame.height()));}

    private void updateActiveTrackButton() {
        selectedTrackIndex = Math.max(0, Math.min(selectedTrackIndex, trackCount() - 1));
        if (activeTrackButton != null) {
            activeTrackButton.setText("轨道 " + (selectedTrackIndex + 1) + (isTimelineTrackVisible(selectedTrackIndex)?"":"（隐藏）"));
            activeTrackButton.setBackground(makeRounded(ACCENT, 8));
        }
    }

    private boolean isTimelineTrackVisible(int index){for(AnimationFrame frame:canvasView.frames()){if(index<frame.layers.size()&&frame.layers.get(index).visible)return true;if(index==0&&frame.hasReference()&&frame.isReferenceVisible())return true;}return false;}

    private void setTimelineTrackVisible(int index,boolean visible){normalizeTrackLayers();if(index<0||index>=trackCount())return;for(AnimationFrame frame:canvasView.frames()){frame.layers.get(index).visible=visible;if(index==0)frame.setReferenceVisible(visible);frame.invalidatePreview();}canvasView.invalidate();updateActiveTrackButton();refreshLayers();refreshTimeline();scheduleAutosave();toast("轨道 "+(index+1)+(visible?" 已显示":" 已隐藏"));}

    private void showTrackSelector() {
        normalizeTrackLayers();LinearLayout rows=new LinearLayout(this);rows.setOrientation(LinearLayout.VERTICAL);rows.setPadding(dp(14),dp(6),dp(14),dp(10));
        TextView hint=text("越靠上显示层级越高；轨道内容覆盖下方轨道。",13,MUTED);rows.addView(hint);
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("轨道管理").setView(rows).setNegativeButton("关闭",null).create();
        int count=trackCount();for(int display=count-1;display>=0;display--){final int index=display;boolean visible=isTimelineTrackVisible(index);LinearLayout row=new LinearLayout(this);row.setGravity(Gravity.CENTER_VERTICAL);row.setPadding(0,dp(3),0,dp(3));Button select=miniButton("轨道 "+(index+1)+(visible?"":"（已隐藏）")+(index==count-1?"（顶层）":index==0?"（底层）":""));select.setBackground(makeRounded(index==selectedTrackIndex?ACCENT:PANEL_2,8));select.setOnClickListener(v->{selectTimelineTrack(index);dialog.dismiss();});Button visibility=miniButton(visible?"隐藏":"显示"),up=miniButton("上移"),down=miniButton("下移"),delete=miniButton("删除");visibility.setBackground(makeRounded(visible?PANEL_2:Color.rgb(82,76,118),8));visibility.setOnClickListener(v->{setTimelineTrackVisible(index,!visible);dialog.dismiss();showTrackSelector();});up.setEnabled(index<count-1);down.setEnabled(index>0);up.setOnClickListener(v->{moveTimelineTrack(index,1);dialog.dismiss();showTrackSelector();});down.setOnClickListener(v->{moveTimelineTrack(index,-1);dialog.dismiss();showTrackSelector();});delete.setEnabled(count>1);delete.setOnClickListener(v->new AlertDialog.Builder(this).setTitle("删除轨道 "+(index+1)).setMessage("将删除该轨道在所有帧中的画面，确定继续吗？").setNegativeButton("取消",null).setPositiveButton("删除",(d,w)->{deleteTimelineTrack(index);dialog.dismiss();showTrackSelector();}).show());row.addView(select,new LinearLayout.LayoutParams(0,dp(44),1f));row.addView(visibility,new LinearLayout.LayoutParams(dp(70),dp(40)));row.addView(up,new LinearLayout.LayoutParams(dp(62),dp(40)));row.addView(down,new LinearLayout.LayoutParams(dp(62),dp(40)));row.addView(delete,new LinearLayout.LayoutParams(dp(62),dp(40)));rows.addView(row);}
        Button create=panelButton("＋ 新建空白轨道");create.setOnClickListener(v->{dialog.dismiss();addTimelineTrack();showTrackSelector();});rows.addView(create);dialog.show();if(dialog.getWindow()!=null)dialog.getWindow().setLayout(dp(720),ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    private void selectTimelineTrack(int index){selectedTrackIndex=Math.max(0,Math.min(index,trackCount()-1));for(AnimationFrame frame:canvasView.frames())frame.selectedLayer=Math.min(selectedTrackIndex,frame.layers.size()-1);canvasView.invalidate();refreshLayers();updateActiveTrackButton();}

    private void addTimelineTrack() {
        normalizeTrackLayers();
        int newIndex = trackCount();
        if (newIndex >= 32) { toast("最多支持 32 条轨道"); return; }
        for (AnimationFrame frame : canvasView.frames()) {
            frame.layers.add(new FrameLayer("轨道 " + (newIndex + 1), frame.width(), frame.height()));
            frame.selectedLayer = newIndex; frame.invalidatePreview();
        }
        selectedTrackIndex = newIndex; updateActiveTrackButton(); refreshLayers(); refreshTimeline(); scheduleAutosave();
        toast("已添加轨道 " + (newIndex + 1));
    }

    private void deleteTimelineTrack(int index){normalizeTrackLayers();if(trackCount()<=1||index<0||index>=trackCount())return;for(AnimationFrame frame:canvasView.frames()){if(index==0&&frame.hasReference())frame.setReference(null,false);if(index<frame.layers.size())frame.layers.remove(index).recycle();frame.selectedLayer=Math.max(0,Math.min(frame.selectedLayer>index?frame.selectedLayer-1:frame.selectedLayer,frame.layers.size()-1));frame.invalidatePreview();}selectedTrackIndex=Math.max(0,Math.min(selectedTrackIndex>index?selectedTrackIndex-1:selectedTrackIndex,trackCount()-1));selectTimelineTrack(selectedTrackIndex);refreshTimeline();scheduleAutosave();}

    private void moveTimelineTrack(int index,int direction){normalizeTrackLayers();int target=index+direction;if(index<0||target<0||index>=trackCount()||target>=trackCount())return;for(AnimationFrame frame:canvasView.frames()){FrameLayer moving=frame.layers.remove(index);frame.layers.add(target,moving);frame.invalidatePreview();}if(selectedTrackIndex==index)selectedTrackIndex=target;else if(selectedTrackIndex==target)selectedTrackIndex=index;selectTimelineTrack(selectedTrackIndex);refreshTimeline();scheduleAutosave();}

    private void deleteCurrentTrackFrame(){AnimationFrame frame=canvasView.currentFrame();if(trackCount()<=1){recordGlobalChange();thumbnailGeneration++;canvasView.deleteCurrentFrame();clampLoop();refreshTimeline();scheduleAutosave();return;}normalizeTrackLayers();int index=Math.max(0,Math.min(selectedTrackIndex,frame.layers.size()-1));frame.selectedLayer=index;if(!frame.clearLayerWithoutAllocation(index)){toast("当前轨道的这一帧已经是空白");return;}thumbnailGeneration++;canvasView.invalidate();refreshCurrentThumbnail();refreshLayers();scheduleAutosave();toast("已清空轨道 "+(index+1)+" 的当前帧");}

    private void showTrackImportChoice() {
        timelineTrackImportPending = true;
        new AlertDialog.Builder(this).setTitle("导入到轨道 " + (selectedTrackIndex + 1))
                .setItems(new String[]{"导入 GIF", "导入视频"}, (d, which) -> { if (which == 0) openGifPicker(); else openVideoPicker(); })
                .setNegativeButton("取消", (d,w) -> timelineTrackImportPending = false).show();
    }

    private void copyDrawingToNext() {
        recordGlobalChange();
        if (canvasView.copyDrawingToNextFrame()) loopEnd++;
        refreshTimeline(); scheduleAutosave(); toast("已复制当前绘画到下一帧");
    }

    private void moveFrameAndShow(int direction) {
        int target=canvasView.currentIndex()+direction;
        if(target<0||target>=canvasView.frames().size()){toast(direction<0?"已经是第一帧":"已经是最后一帧");return;}
        selectFrame(target);
        canvasView.invalidate();
        keepCurrentFrameVisible(false);
        scheduleAutosave();
    }

    private void selectTimelineItem(LinearLayout item){int index=timelineItems.indexOf(item);if(index>=0&&index<canvasView.frames().size())selectFrame(index);}

    private void rebindTimelineItemActions(){for(LinearLayout item:timelineItems){item.setOnClickListener(v->selectTimelineItem(item));item.setOnLongClickListener(v->{selectTimelineItem(item);showDurationDialog();return true;});}}

    private void strokeUndo() {
        if (!canvasView.undo()) toast("当前图层没有可撤销的笔画");
        else { refreshCurrentThumbnail(); scheduleAutosave(); }
    }

    private void strokeRedo() {
        if (!canvasView.redo()) toast("当前图层没有可重做的笔画");
        else { refreshCurrentThumbnail(); scheduleAutosave(); }
    }

    private void recordGlobalChange() {
        // Project-wide history intentionally disabled; undo/redo now stays on the current frame.
    }

    private ProjectSnapshot captureProjectSnapshot() {
        return new ProjectSnapshot(ProjectIO.snapshot(canvasView.frames()), fps, loopStart, loopEnd, canvasView.currentIndex());
    }

    private void globalUndoAction() {
        if (globalUndo.isEmpty()) { toast("没有可撤销的项目操作"); return; }
        globalRedo.push(captureProjectSnapshot()); applyProjectSnapshot(globalUndo.pop());
    }

    private void globalRedoAction() {
        if (globalRedo.isEmpty()) { toast("没有可重做的项目操作"); return; }
        globalUndo.push(captureProjectSnapshot()); applyProjectSnapshot(globalRedo.pop());
    }

    private void applyProjectSnapshot(ProjectSnapshot snapshot) {
        stopPlayback(); canvasView.setFrames(snapshot.frames); snapshot.frames = new ArrayList<>();
        fps = snapshot.fps; loopStart = snapshot.loopStart; loopEnd = snapshot.loopEnd;
        canvasView.selectFrame(snapshot.selectedFrame); refreshTimeline(); scheduleAutosave();
    }

    private static void recycleSnapshot(ProjectSnapshot snapshot) { ProjectIO.recycle(snapshot.frames); snapshot.frames.clear(); }

    private static final class ProjectSnapshot {
        List<AnimationFrame> frames; final int fps, loopStart, loopEnd, selectedFrame;
        ProjectSnapshot(List<AnimationFrame> frames, int fps, int loopStart, int loopEnd, int selectedFrame) {
            this.frames = frames; this.fps = fps; this.loopStart = loopStart; this.loopEnd = loopEnd; this.selectedFrame = selectedFrame;
        }
    }

    private void refreshTimeline() {
        if (timelineStrip == null) return;
        final int generation = ++thumbnailGeneration;
        recycleTimelineThumbnails();
        timelineStrip.removeAllViews();
        timelineItems.clear();
        List<AnimationFrame> frames = canvasView.frames();
        for (int i = 0; i < frames.size(); i++) {
            final int index = i;
            LinearLayout item = new LinearLayout(this);
            item.setOrientation(LinearLayout.VERTICAL);
            item.setGravity(Gravity.CENTER);
            item.setPadding(dp(5), dp(5), dp(5), dp(3));
            ImageView thumb = new ImageView(this);
            thumb.setScaleType(ImageView.ScaleType.CENTER_CROP);
            AnimationFrame frame = frames.get(i);
            if (frame.hasPreview()) thumb.setImageBitmap(makeThumbnail(frame));
            else { thumb.setBackgroundColor(Color.rgb(45, 49, 62)); queueThumbnail(frame, index, generation); }
            item.addView(thumb, new LinearLayout.LayoutParams(dp(106), dp(68)));
            TextView number = text((i + 1) + " · " + frames.get(i).durationMs + "ms", 11, TEXT);
            number.setGravity(Gravity.CENTER);
            item.addView(number, new LinearLayout.LayoutParams(dp(106), dp(30)));
            item.setOnClickListener(v -> selectTimelineItem(item));
            item.setOnLongClickListener(v -> { selectTimelineItem(item); showDurationDialog(); return true; });
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(dp(118), dp(112));
            params.setMargins(dp(3), 0, dp(3), 0);
            timelineStrip.addView(item, params);
            timelineItems.add(item);
        }
        clampLoop(); updateTimelineSelection(); refreshLayers();
        updateActiveTrackButton();
        updateTimelineScrollRange();
    }

    private void updateTimelineScrollRange(){if(timelineScroll==null||timelineScrollBar==null||timelineStrip==null)return;timelineScroll.post(()->{int max=Math.max(0,timelineStrip.getWidth()-timelineScroll.getWidth());timelineScrollBar.setMax(Math.max(1,max));timelineScrollBar.setProgress(Math.min(max,timelineScroll.getScrollX()));timelineScrollBar.setEnabled(max>0);});}

    private void queueThumbnail(AnimationFrame frame, int index, int generation) {
        thumbnailExecutor.execute(() -> {
            if (generation != thumbnailGeneration || Thread.currentThread().isInterrupted()) return;
            if (frame == canvasView.currentFrame() && canvasView.isDrawing()) return;
            Bitmap preview;
            try { preview = frame.previewBitmap(); } catch (Exception ignored) { return; }
            runOnUiThread(() -> {
                if (generation != thumbnailGeneration || index >= timelineItems.size()) { preview.recycle(); return; }
                ImageView image = (ImageView) timelineItems.get(index).getChildAt(0);
                recycleImageView(image); image.setBackgroundColor(Color.TRANSPARENT); image.setImageBitmap(preview);
            });
        });
    }

    private void refreshCurrentThumbnail() {
        if (timelineItems.isEmpty()) return;
        int index = canvasView.currentIndex();
        if (index < 0 || index >= timelineItems.size() || index >= canvasView.frames().size()) return;
        ImageView image = (ImageView) timelineItems.get(index).getChildAt(0);
        recycleImageView(image);
        image.setImageBitmap(makeThumbnail(canvasView.frames().get(index)));
        TextView label = (TextView) timelineItems.get(index).getChildAt(1);
        label.setText((index + 1) + " · " + canvasView.currentFrame().durationMs + "ms");
        updateTimelineSelection();
    }

    private Bitmap makeThumbnail(AnimationFrame frame) {
        return frame.previewBitmap();
    }

    private void recycleTimelineThumbnails() {
        for (LinearLayout item : timelineItems) {
            if (item.getChildCount() > 0 && item.getChildAt(0) instanceof ImageView) {
                recycleImageView((ImageView) item.getChildAt(0));
            }
        }
    }

    private void recycleImageView(ImageView view) {
        if (view.getDrawable() instanceof BitmapDrawable) {
            Bitmap bitmap = ((BitmapDrawable) view.getDrawable()).getBitmap();
            view.setImageDrawable(null);
            if (bitmap != null && !bitmap.isRecycled()) bitmap.recycle();
        }
    }

    private void selectFrame(int index) { if(index<0||index>=canvasView.frames().size())return;canvasView.selectFrameSilently(index); canvasView.currentFrame().selectedLayer=Math.min(selectedTrackIndex,canvasView.currentFrame().layers.size()-1); canvasView.invalidate();updateTimelineSelection(); refreshLayers(); updateActiveTrackButton(); if (playing) keepCurrentFrameVisible(); }

    private void keepCurrentFrameVisible() { keepCurrentFrameVisible(true); }
    private void keepCurrentFrameVisible(boolean smooth) {
        if (timelineScroll == null || timelineItems.isEmpty()) return;
        int index = canvasView.currentIndex();
        if (index < 0 || index >= timelineItems.size()) return;
        View item = timelineItems.get(index);
        timelineScroll.post(() -> {int x=Math.max(0,item.getLeft()+item.getWidth()/2-timelineScroll.getWidth()/2);if(smooth)timelineScroll.smoothScrollTo(x,0);else timelineScroll.scrollTo(x,0);});
    }

    private void updateTimelineSelection() {
        if (frameStatus == null) return;
        int selected = canvasView.currentIndex();
        int visibleCount=Math.min(timelineItems.size(),canvasView.frames().size());
        for (int i = 0; i < visibleCount; i++) {
            int color = i == selected ? ACCENT : (i >= loopStart && i <= loopEnd ? Color.rgb(52, 57, 75) : PANEL_2);
            GradientDrawable marker=makeRounded(color,10);
            if(i==loopStart&&i==loopEnd)marker.setStroke(dp(4),Color.rgb(255,210,70));
            else if(i==loopStart)marker.setStroke(dp(4),Color.rgb(65,210,125));
            else if(i==loopEnd)marker.setStroke(dp(4),Color.rgb(255,145,70));
            timelineItems.get(i).setBackground(marker);
            if(timelineItems.get(i).getChildCount()>1&&timelineItems.get(i).getChildAt(1) instanceof TextView){String mark=i==loopStart&&i==loopEnd?"起点/终点 · ":i==loopStart?"起点 · ":i==loopEnd?"终点 · ":"";((TextView)timelineItems.get(i).getChildAt(1)).setText(mark+(i+1)+" · "+canvasView.frames().get(i).durationMs+"ms");}
        }
        int duration = canvasView.currentFrame().durationMs;
        frameStatus.setText("第 " + (selected + 1) + " / " + canvasView.frames().size() + " 帧 · " + duration + "ms · 循环 " + (loopStart + 1) + "–" + (loopEnd + 1));
    }

    private void refreshLayers() {
        if (layerList == null || canvasView == null) return;
        recycleLayerThumbnails();
        layerList.removeAllViews();
        AnimationFrame frame = canvasView.currentFrame();
        for (int i = frame.layers.size() - 1; i >= 0; i--) {
            final int index = i;
            FrameLayer layer = frame.layers.get(i);
            String flags = (layer.visible ? "● " : "○ ") + (layer.locked ? "[锁] " : "") + layer.name;
            LinearLayout row=new LinearLayout(this);row.setOrientation(LinearLayout.HORIZONTAL);row.setGravity(Gravity.CENTER_VERTICAL);row.setPadding(dp(4),dp(2),dp(4),dp(2));
            row.setBackground(makeRounded(i == frame.selectedLayer ? ACCENT : Color.rgb(49, 53, 68), 8));
            ImageView thumbnail=new ImageView(this);thumbnail.setScaleType(ImageView.ScaleType.CENTER_INSIDE);thumbnail.setBackgroundColor(Color.rgb(38,41,52));thumbnail.setImageBitmap(makeLayerThumbnail(layer));row.addView(thumbnail,new LinearLayout.LayoutParams(dp(48),dp(34)));
            Button label=panelButton(flags);label.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);label.setBackgroundColor(Color.TRANSPARENT);row.addView(label,new LinearLayout.LayoutParams(0,dp(38),1f));
            View.OnClickListener select=v->{if(canvasView.currentFrame().selectedLayer!=index)recordGlobalChange();canvasView.selectLayer(index);refreshLayers();};row.setOnClickListener(select);label.setOnClickListener(select);
            View.OnLongClickListener rename=v->{showRenameLayerDialog(index);return true;};row.setOnLongClickListener(rename);label.setOnLongClickListener(rename);
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(38));
            params.setMargins(0, dp(2), 0, dp(2));
            layerList.addView(row, params);
        }
        FrameLayer selected = frame.currentLayer();
        layerStatus.setText("图层 " + (frame.selectedLayer + 1) + " / " + frame.layers.size() + (selected.locked ? " · 已锁定" : ""));
        updatingLayerControls = true;
        layerOpacityBar.setProgress(selected.opacity);
        layerOpacityLabel.setText("图层透明度 " + Math.round(selected.opacity * 100f / 255f) + "%");
        updatingLayerControls = false;
    }

    private Bitmap makeLayerThumbnail(FrameLayer layer){return layer.thumbnailBitmap(dp(48),dp(34));}
    private void recycleLayerThumbnails(){if(layerList==null)return;for(int i=0;i<layerList.getChildCount();i++){View row=layerList.getChildAt(i);if(row instanceof ViewGroup&&((ViewGroup)row).getChildCount()>0&&((ViewGroup)row).getChildAt(0) instanceof ImageView)recycleImageView((ImageView)((ViewGroup)row).getChildAt(0));}}

    private void togglePlayback() {
        if (playing) { stopPlayback(); return; }
        clampLoop();
        if (canvasView.currentIndex() < loopStart || canvasView.currentIndex() > loopEnd) selectFrame(loopStart);
        playing = true; canvasView.setEnabled(false); playButton.setText("暂停");
        playbackHandler.postDelayed(playbackTick, canvasView.currentFrame().durationMs);
    }

    private void stopPlayback() {
        playing = false; playbackHandler.removeCallbacks(playbackTick);
        if (canvasView != null) canvasView.setEnabled(true);
        if (playButton != null) playButton.setText("播放");
    }

    private void clampLoop() {
        int last = Math.max(0, canvasView.frames().size() - 1);
        loopStart = Math.max(0, Math.min(loopStart, last));
        loopEnd = Math.max(loopStart, Math.min(loopEnd, last));
    }

    private int defaultDuration() { return Math.max(20, Math.round(1000f / Math.max(1, fps))); }

    private void applyFpsToAll() {
        recordGlobalChange();
        int duration = defaultDuration();
        for (AnimationFrame frame : canvasView.frames()) frame.durationMs = duration;
        refreshTimeline(); scheduleAutosave(); toast("已将全部帧设为 " + fps + " FPS");
    }

    private void showDurationDialog() {
        EditText input = new EditText(this);
        input.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        input.setText(String.valueOf(canvasView.currentFrame().durationMs));
        input.setSelectAllOnFocus(true);
        new AlertDialog.Builder(this).setTitle("当前帧持续时间（20–10000 毫秒）").setView(input)
                .setNegativeButton("取消", null).setPositiveButton("应用", (d, w) -> {
                    try {
                        int value = Math.max(20, Math.min(10_000, Integer.parseInt(input.getText().toString())));
                        recordGlobalChange(); canvasView.currentFrame().durationMs = value; refreshCurrentThumbnail(); scheduleAutosave();
                    } catch (NumberFormatException e) { toast("请输入有效数字"); }
                }).show();
    }

    private void showRenameLayerDialog(int index) {
        AnimationFrame frame = canvasView.currentFrame();
        if (index < 0 || index >= frame.layers.size()) return;
        EditText input = new EditText(this);
        input.setText(frame.layers.get(index).name); input.setSelectAllOnFocus(true);
        new AlertDialog.Builder(this).setTitle("重命名图层").setView(input).setNegativeButton("取消", null)
                .setPositiveButton("保存", (d, w) -> {
                    String value = input.getText().toString().trim();
                    if (!value.isEmpty()) { recordGlobalChange(); frame.layers.get(index).name = value; }
                    refreshLayers(); scheduleAutosave();
                }).show();
    }

    private void showNewProjectDialog() {
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(24), dp(6), dp(24), 0);
        EditText width = numberInput("宽度，例如 1280", "1280");
        EditText height = numberInput("高度，例如 720", "720");
        content.addView(width); content.addView(height);
        new AlertDialog.Builder(this).setTitle("新建动画工程").setView(content).setNegativeButton("取消", null)
                .setPositiveButton("新建", (d, w) -> {
                    try {
                        int cw = Integer.parseInt(width.getText().toString());
                        int ch = Integer.parseInt(height.getText().toString());
                        if (cw < 64 || ch < 64 || cw > 4096 || ch > 4096 || (long) cw * ch > 12_000_000L) {
                            toast("尺寸需在 64–4096 之间，且不超过 1200 万像素"); return;
                        }
                        List<AnimationFrame> frames = new ArrayList<>();
                        AnimationFrame frame = new AnimationFrame(cw, ch);
                        frame.durationMs = defaultDuration(); frames.add(frame);
                        recordGlobalChange(); canvasView.setFrames(frames); loopStart = 0; loopEnd = 0;
                        refreshTimeline(); scheduleAutosave();
                    } catch (NumberFormatException e) { toast("请输入有效尺寸"); }
                }).show();
    }

    private EditText numberInput(String hint, String value) {
        EditText input = new EditText(this);
        input.setHint(hint); input.setText(value); input.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        return input;
    }

    private void openGifPicker() { openPicker("image/gif", REQUEST_IMPORT_GIF); }
    private void openVideoPicker() { openPicker("video/*", REQUEST_IMPORT_VIDEO); }
    private void openImagePicker() {
        stopPlayback(); Intent intent;
        if (Build.VERSION.SDK_INT >= 33) intent = new Intent(MediaStore.ACTION_PICK_IMAGES);
        else intent = new Intent(Intent.ACTION_PICK, MediaStore.Images.Media.EXTERNAL_CONTENT_URI);
        intent.setType("image/*"); startActivityForResult(intent, REQUEST_INSERT_IMAGE);
    }
    private void openProjectPicker() { openPicker("application/zip", REQUEST_OPEN_PROJECT); }
    private void openBrushPicker() {
        stopPlayback();
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        intent.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"application/json", "application/octet-stream", "image/png"});
        startActivityForResult(intent, REQUEST_IMPORT_BRUSH);
    }

    private void openPicker(String type, int request) {
        stopPlayback();
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE); intent.setType(type);
        if (request == REQUEST_OPEN_PROJECT) intent.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"application/zip", "application/octet-stream"});
        startActivityForResult(intent, request);
    }

    private void openProjectSaver() { openSaver("application/zip", "帧绘工程_" + stamp() + ".framecanvas", REQUEST_SAVE_PROJECT); }
    private void openGifExporter() { openSaver("image/gif", "帧绘动画_" + stamp() + ".gif", REQUEST_EXPORT_GIF); }
    private void openMp4Exporter() { openSaver("video/mp4", "帧绘动画_" + stamp() + ".mp4", REQUEST_EXPORT_MP4); }

    private void openSaver(String type, String name, int request) {
        stopPlayback();
        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE); intent.setType(type); intent.putExtra(Intent.EXTRA_TITLE, name);
        startActivityForResult(intent, request);
    }

    private String stamp() { return new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date()); }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != RESULT_OK || data == null || data.getData() == null) {if(projectLibraryImportPending&&(requestCode==REQUEST_IMPORT_GIF||requestCode==REQUEST_IMPORT_VIDEO)){projectLibraryImportPending=false;showProjectBrowser();}if(requestCode==REQUEST_IMPORT_GIF||requestCode==REQUEST_IMPORT_VIDEO)timelineTrackImportPending=false;return;}
        Uri uri = data.getData();
        if(projectLibraryImportPending&&(requestCode==REQUEST_IMPORT_GIF||requestCode==REQUEST_IMPORT_VIDEO)){requestImportedProjectName(uri,requestCode==REQUEST_IMPORT_GIF);return;}
        if (requestCode == REQUEST_OPEN_PROJECT || requestCode == REQUEST_SAVE_PROJECT) rememberProjectUri(uri, data.getFlags());
        if (requestCode == REQUEST_IMPORT_GIF) prepareMediaImport(uri,true);
        else if (requestCode == REQUEST_IMPORT_VIDEO) prepareMediaImport(uri,false);
        else if (requestCode == REQUEST_OPEN_PROJECT) loadProject(uri);
        else if (requestCode == REQUEST_SAVE_PROJECT) saveProject(uri);
        else if (requestCode == REQUEST_EXPORT_GIF) exportGif(uri);
        else if (requestCode == REQUEST_EXPORT_MP4) exportMp4(uri);
        else if (requestCode == REQUEST_IMPORT_BRUSH) importBrush(uri);
        else if (requestCode == REQUEST_INSERT_IMAGE) insertImage(uri);
    }

    private void insertImage(Uri uri) {
        try (InputStream input = getContentResolver().openInputStream(uri)) {
            Bitmap bitmap = BitmapFactory.decodeStream(input);
            if (bitmap == null) throw new IllegalArgumentException("图片无法解析");
            canvasView.insertImage(bitmap); bitmap.recycle(); refreshCurrentThumbnail(); scheduleAutosave();showImageTransformPanel();
            toast("图片已插入当前帧的当前图层");
        } catch (Exception e) { toast("插入图片失败：" + safeMessage(e)); }
    }

    private void showTextInsertDialog(float x, float y) {
        EditText input=new EditText(this);input.setHint("输入文字（支持换行）");input.setMinLines(2);
        new AlertDialog.Builder(this).setTitle("输入文字").setView(input).setNegativeButton("取消",null).setPositiveButton("完成",(dialog,which)->{
            canvasView.insertText(input.getText().toString(),x,y,textFont,textSize,textAngle,textStyle,textColor,textOpacity,textLetterSpacing,textLineSpacing);refreshCurrentThumbnail();scheduleAutosave();
        }).show();
    }

    private void saveProjectDirect() {
        if (lastProjectUri == null) openProjectSaver(); else saveProject(Uri.parse(lastProjectUri));
    }

    private File managedProjectDirectory(){File directory=new File(getFilesDir(),"projects");if(!directory.exists())directory.mkdirs();return directory;}
    private File managedProjectFile(String name){String safe=name.trim().replaceAll("[\\\\/:*?\"<>|]","_");return new File(managedProjectDirectory(),safe+".framecanvas");}
    private File managedPreviewFile(File project){return new File(project.getAbsolutePath()+".preview.png");}
    private String nextDefaultProjectName(){for(int i=1;;i++){String name="项目"+i;if(!managedProjectFile(name).exists())return name;}}

    private String projectUiStateKey(File file){return "project."+Integer.toHexString(file.getAbsolutePath().hashCode());}
    private void saveCurrentProjectUiState(){if(currentManagedProject==null||canvasView==null)return;try{JSONObject state=new JSONObject();state.put("frame",canvasView.currentIndex());state.put("track",selectedTrackIndex);state.put("tool",canvasView.toolMode().name());state.put("grid",canvasView.gridMode().name());state.put("smooth",canvasView.isSilkySmoothing());state.put("smoothStrength",canvasView.smoothingStrength());state.put("finger",canvasView.isFingerDrawingAllowed());state.put("onion",canvasView.isOnionSkin());state.put("onionPrevious",canvasView.onionPrevious());state.put("onionNext",canvasView.onionNext());state.put("onionAlpha",canvasView.onionAlpha());state.put("referenceAlpha",canvasView.referenceAlpha());state.put("brushes",canvasView.exportBrushProjectState());getSharedPreferences("project_ui_states",MODE_PRIVATE).edit().putString(projectUiStateKey(currentManagedProject),state.toString()).apply();}catch(Exception ignored){}}
    private void restoreProjectUiState(File file){resetProjectUiState();try{String saved=getSharedPreferences("project_ui_states",MODE_PRIVATE).getString(projectUiStateKey(file),"");if(saved.isEmpty())return;JSONObject state=new JSONObject(saved);canvasView.importBrushProjectState(state.optString("brushes",""));try{canvasView.setGridMode(FrameCanvasView.GridMode.valueOf(state.optString("grid","NONE")));}catch(Exception ignored){}canvasView.setSilkySmoothing(state.optBoolean("smooth",false));canvasView.setSmoothingStrength((float)state.optDouble("smoothStrength",1.35));canvasView.setAllowFingerDrawing(state.optBoolean("finger",true));canvasView.setOnionSkin(state.optBoolean("onion",true));canvasView.setOnionRange(state.optInt("onionPrevious",2),state.optInt("onionNext",1));canvasView.setOnionAlpha(state.optInt("onionAlpha",42));canvasView.setReferenceAlpha(state.optInt("referenceAlpha",255));selectedTrackIndex=Math.max(0,Math.min(state.optInt("track",0),trackCount()-1));try{canvasView.setToolMode(FrameCanvasView.ToolMode.valueOf(state.optString("tool","BRUSH")));}catch(Exception ignored){}canvasView.selectFrame(Math.max(0,Math.min(state.optInt("frame",0),canvasView.frames().size()-1)));canvasView.currentFrame().selectedLayer=Math.min(selectedTrackIndex,canvasView.currentFrame().layers.size()-1);rebuildBrushInspector();updateToolSelection();refreshTimeline();}catch(Exception ignored){}}
    private void resetProjectUiState(){canvasView.resetBrushProjectState();canvasView.setToolMode(FrameCanvasView.ToolMode.BRUSH);canvasView.setGridMode(FrameCanvasView.GridMode.NONE);canvasView.setSilkySmoothing(false);canvasView.setSmoothingStrength(1.35f);canvasView.setAllowFingerDrawing(true);canvasView.setOnionSkin(true);canvasView.setOnionRange(2,1);canvasView.setOnionAlpha(42);canvasView.setReferenceAlpha(255);selectedTrackIndex=0;}

    private void showProjectBrowser(){
        Dialog dialog=new Dialog(this,android.R.style.Theme_Material_NoActionBar);LinearLayout root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setPadding(dp(28),dp(22),dp(28),dp(20));root.setBackgroundColor(PANEL_BG);
        TextView heading=text("选择项目",24,TEXT);heading.setTypeface(heading.getTypeface(),1);root.addView(heading,new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,dp(52)));
        GridLayout grid=new GridLayout(this);grid.setColumnCount(4);grid.setAlignmentMode(GridLayout.ALIGN_BOUNDS);ScrollView scroll=new ScrollView(this);scroll.addView(grid);root.addView(scroll,new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,0,1f));
        File[] files=managedProjectDirectory().listFiles((dir,name)->name.endsWith(".framecanvas"));if(files==null)files=new File[0];Arrays.sort(files,(a,b)->Long.compare(b.lastModified(),a.lastModified()));
        if(files.length==0){TextView empty=text("还没有项目，请从下方创建或导入",15,MUTED);GridLayout.LayoutParams ep=new GridLayout.LayoutParams();ep.width=dp(800);ep.height=dp(90);grid.addView(empty,ep);}
        for(File file:files){String name=file.getName().substring(0,file.getName().length()-12);LinearLayout card=new LinearLayout(this);card.setOrientation(LinearLayout.VERTICAL);card.setPadding(dp(6),dp(6),dp(6),dp(6));card.setBackground(makeRounded(Color.rgb(43,47,60),12));ImageView cover=new ImageView(this);cover.setScaleType(ImageView.ScaleType.CENTER_CROP);cover.setBackgroundColor(Color.rgb(33,36,46));loadProjectCover(file,cover);card.addView(cover,new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,dp(118)));LinearLayout caption=new LinearLayout(this);caption.setGravity(Gravity.CENTER_VERTICAL);TextView title=text(name,14,TEXT);title.setGravity(Gravity.CENTER_VERTICAL);Button delete=miniButton("×");caption.addView(title,new LinearLayout.LayoutParams(0,dp(38),1f));caption.addView(delete,new LinearLayout.LayoutParams(dp(40),dp(34)));card.addView(caption);View.OnClickListener open=v->{dialog.dismiss();loadManagedProject(file,name);};card.setOnClickListener(open);cover.setOnClickListener(open);title.setOnClickListener(open);delete.setOnClickListener(v->new AlertDialog.Builder(this).setTitle("删除项目").setMessage("确定删除“"+name+"”吗？").setNegativeButton("取消",null).setPositiveButton("删除",(d,w)->{file.delete();managedPreviewFile(file).delete();dialog.dismiss();showProjectBrowser();}).show());GridLayout.LayoutParams cp=new GridLayout.LayoutParams();cp.width=dp(218);cp.height=dp(174);cp.setMargins(dp(8),dp(8),dp(8),dp(8));grid.addView(card,cp);}
        LinearLayout footer=new LinearLayout(this);footer.setGravity(Gravity.CENTER);Button create=panelButton("＋ 创建项目"),importButton=panelButton("导入 GIF / 视频");footer.addView(create,new LinearLayout.LayoutParams(0,dp(52),1f));LinearLayout.LayoutParams ip=new LinearLayout.LayoutParams(0,dp(52),1f);ip.setMargins(dp(16),0,0,0);footer.addView(importButton,ip);root.addView(footer,new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,dp(60)));create.setOnClickListener(v->{dialog.dismiss();showManagedNewProjectDialog();});importButton.setOnClickListener(v->{dialog.dismiss();showProjectImportChoice();});dialog.setContentView(root);dialog.setCancelable(false);dialog.show();Window window=dialog.getWindow();if(window!=null)window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT,ViewGroup.LayoutParams.MATCH_PARENT);
    }

    private void showManagedNewProjectDialog(){LinearLayout content=new LinearLayout(this);content.setOrientation(LinearLayout.VERTICAL);content.setPadding(dp(24),dp(6),dp(24),0);EditText name=new EditText(this);name.setHint("项目名称");name.setText(nextDefaultProjectName());Spinner resolution=new Spinner(this);String[] presets={"1920 × 1080","1280 × 720","1080 × 1080","2048 × 1536","自定义"};resolution.setAdapter(new android.widget.ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,presets));EditText width=numberInput("宽度","1920"),height=numberInput("高度","1080");resolution.setOnItemSelectedListener(new SimpleItemSelectedListener(p->{int[][] sizes={{1920,1080},{1280,720},{1080,1080},{2048,1536}};if(p<sizes.length){width.setText(String.valueOf(sizes[p][0]));height.setText(String.valueOf(sizes[p][1]));}}));content.addView(name);content.addView(resolution);content.addView(width);content.addView(height);new AlertDialog.Builder(this).setTitle("创建项目 / 选择分辨率").setView(content).setNegativeButton("返回",(d,w)->showProjectBrowser()).setPositiveButton("创建",(d,w)->{try{String projectName=name.getText().toString().trim();int cw=Integer.parseInt(width.getText().toString()),ch=Integer.parseInt(height.getText().toString());if(projectName.isEmpty()||cw<64||ch<64||cw>4096||ch>4096||(long)cw*ch>12_000_000L){toast("请填写名称和有效画布尺寸");showProjectBrowser();return;}File file=managedProjectFile(projectName);if(file.exists()){toast("项目名称已经存在");showProjectBrowser();return;}resetProjectUiState();List<AnimationFrame> frames=new ArrayList<>();AnimationFrame frame=new AnimationFrame(cw,ch);frame.durationMs=defaultDuration();frames.add(frame);canvasView.setFrames(frames);loopStart=loopEnd=0;currentProjectName=projectName;currentManagedProject=file;refreshTimeline();saveManagedProject(file,true);}catch(Exception e){toast("无法创建项目");showProjectBrowser();}}).show();}

    private void showProjectImportChoice(){new AlertDialog.Builder(this).setTitle("导入为新项目").setItems(new String[]{"导入 GIF","导入视频"},(d,which)->{projectLibraryImportPending=true;if(which==0)openGifPicker();else openVideoPicker();}).setNegativeButton("返回",(d,w)->showProjectBrowser()).show();}
    private void requestImportedProjectName(Uri uri,boolean gif){EditText name=new EditText(this);name.setText(nextDefaultProjectName());name.setSelectAllOnFocus(true);new AlertDialog.Builder(this).setTitle("输入项目名称").setView(name).setNegativeButton("返回",(d,w)->{projectLibraryImportPending=false;showProjectBrowser();}).setPositiveButton("开始导入",(d,w)->{String value=name.getText().toString().trim();if(value.isEmpty())value=nextDefaultProjectName();if(managedProjectFile(value).exists()){toast("项目名称已经存在");projectLibraryImportPending=false;showProjectBrowser();return;}newProjectImportResetPending=true;pendingManagedImportName=value;projectLibraryImportPending=false;prepareMediaImport(uri,gif);}).show();}

    private void loadProjectCover(File file,ImageView view){File preview=managedPreviewFile(file);Bitmap ready=BitmapFactory.decodeFile(preview.getAbsolutePath());if(ready!=null){view.setImageBitmap(ready);return;}thumbnailExecutor.execute(()->{List<AnimationFrame> frames=null;try(InputStream input=new FileInputStream(file)){ProjectIO.Project project=ProjectIO.load(input);frames=project.frames;Bitmap composite=frames.get(0).composite(Color.rgb(32,35,44));Bitmap cover=scaleProjectCover(composite);composite.recycle();try(OutputStream output=new FileOutputStream(preview)){cover.compress(Bitmap.CompressFormat.PNG,100,output);}runOnUiThread(()->view.setImageBitmap(cover));}catch(Exception ignored){}finally{if(frames!=null)ProjectIO.recycle(frames);}});}
    private Bitmap scaleProjectCover(Bitmap source){int width=480,height=270;Bitmap output=Bitmap.createBitmap(width,height,Bitmap.Config.ARGB_8888);Canvas canvas=new Canvas(output);canvas.drawColor(Color.rgb(32,35,44));float scale=Math.min((float)width/source.getWidth(),(float)height/source.getHeight());float w=source.getWidth()*scale,h=source.getHeight()*scale;Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);canvas.drawBitmap(source,null,new android.graphics.RectF((width-w)/2f,(height-h)/2f,(width+w)/2f,(height+h)/2f),paint);return output;}

    private void saveManagedProjectCommand(){if(currentManagedProject!=null){saveManagedProject(currentManagedProject,true);return;}EditText input=new EditText(this);input.setHint("项目名称");new AlertDialog.Builder(this).setTitle("保存项目").setView(input).setNegativeButton("取消",null).setPositiveButton("保存",(d,w)->{String name=input.getText().toString().trim();if(name.isEmpty()){toast("请输入项目名称");return;}File file=managedProjectFile(name);if(file.exists()){toast("项目名称已经存在");return;}currentProjectName=name;currentManagedProject=file;saveManagedProject(file,true);}).show();}

    private void saveManagedProject(File file,boolean notify){setBusy(true,"正在保存项目…");showImportProgress("正在准备保存项目…",2);List<AnimationFrame> copy=ProjectIO.snapshot(canvasView.frames());updateImportProgress("正在准备保存项目",8);int saveFps=fps,saveStart=loopStart,saveEnd=loopEnd;new Thread(()->{File temporary=new File(file.getParentFile(),file.getName()+".tmp");try(OutputStream output=new FileOutputStream(temporary)){writeManagedPreview(file,copy.get(0));ProjectIO.save(output,copy,saveFps,saveStart,saveEnd,p->updateImportProgress("正在保存项目",p));if(file.exists()&&!file.delete())throw new IllegalStateException("无法覆盖项目");if(!temporary.renameTo(file))throw new IllegalStateException("无法完成保存");runOnUiThread(()->{hideImportProgress();setBusy(false,null);if(notify)toast("项目“"+currentProjectName+"”已保存");});}catch(Exception e){runOnUiThread(()->failBusy("项目保存失败："+safeMessage(e)));}finally{if(temporary.exists())temporary.delete();ProjectIO.recycle(copy);}},"managed-project-save").start();}

    private void writeManagedPreview(File project,AnimationFrame frame)throws Exception{Bitmap composite=frame.composite(Color.rgb(32,35,44));Bitmap cover=scaleProjectCover(composite);composite.recycle();try(OutputStream output=new FileOutputStream(managedPreviewFile(project))){if(!cover.compress(Bitmap.CompressFormat.PNG,100,output))throw new IllegalStateException("无法保存项目封面");}finally{cover.recycle();}}

    private void loadManagedProject(File file,String name){saveCurrentProjectUiState();setBusy(true,"正在打开项目…");new Thread(()->{try(InputStream input=new FileInputStream(file)){ProjectIO.Project project=ProjectIO.load(input);runOnUiThread(()->{currentManagedProject=file;currentProjectName=name;applyProject(project,"项目“"+name+"”已打开");restoreProjectUiState(file);});}catch(Exception e){runOnUiThread(()->{failBusy("项目打开失败："+safeMessage(e));showProjectBrowser();});}},"managed-project-load").start();}

    private void rememberProjectUri(Uri uri, int flags) {
        try { getContentResolver().takePersistableUriPermission(uri, flags & (Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION)); }
        catch (Exception ignored) { }
        lastProjectUri = uri.toString();
        getSharedPreferences("ui_state", MODE_PRIVATE).edit().putString("last_project_uri", lastProjectUri).apply();
    }

    private void importBrush(Uri uri) {
        String name = displayName(uri);
        String lower = name.toLowerCase(Locale.US);
        BrushSettings importedBrush = new BrushSettings();
        importedBrush.color = canvasView.brush().color;
        try {
            if (lower.endsWith(".png")) {
                try (InputStream input = getContentResolver().openInputStream(uri)) {
                    if (input == null) throw new IllegalStateException("无法读取笔尖图片");
                    Bitmap bitmap = BitmapFactory.decodeStream(input);
                    if (bitmap == null) throw new IllegalArgumentException("PNG 笔尖无法解析");
                    BrushPresetIO.importTip(bitmap, name, importedBrush);
                    bitmap.recycle();
                }
            } else {
                try (InputStream input = getContentResolver().openInputStream(uri)) {
                    if (input == null) throw new IllegalStateException("无法读取笔刷文件");
                    BrushPresetIO.importMyPaint(input, name, importedBrush);
                }
            }
            canvasView.addImportedBrush(importedBrush);
            canvasView.setToolMode(FrameCanvasView.ToolMode.BRUSH);
            rebuildBrushInspector();
            updateToolSelection();
            toast("已导入笔刷：“" + canvasView.brush().presetName + "”。支持 MyPaint 常用参数子集。");
        } catch (Exception e) {
            toast("笔刷导入失败：" + safeMessage(e) + "。当前支持 .myb 和 PNG 笔尖。");
        }
    }

    private String displayName(Uri uri) {
        try (Cursor cursor = getContentResolver().query(uri, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                int index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (index >= 0) return cursor.getString(index);
            }
        } catch (Exception ignored) { }
        String segment = uri.getLastPathSegment();
        return segment == null ? "ImportedBrush.myb" : segment;
    }

    private static final class MediaImportOptions {
        int width, height, fps, sourceWidth, sourceHeight, sourceFps, sourceFrames, durationMs, sourceRotation;
    }

    private void prepareMediaImport(Uri uri, boolean gif) {
        setBusy(true, "正在读取素材信息…");
        new Thread(() -> {
            try {
                MediaImportOptions info = new MediaImportOptions();
                if (gif) {
                    byte[] data;
                    try (InputStream input=getContentResolver().openInputStream(uri);ByteArrayOutputStream out=new ByteArrayOutputStream()) { byte[] b=new byte[32768];int n;while((n=input.read(b))>=0)out.write(b,0,n);data=out.toByteArray(); }
                    Movie movie=Movie.decodeByteArray(data,0,data.length);if(movie==null)throw new IllegalArgumentException("GIF 无法解析");
                    GifTimeline timeline=GifTimeline.parse(data);info.sourceWidth=movie.width();info.sourceHeight=movie.height();info.durationMs=Math.max(1,movie.duration());info.sourceFrames=Math.max(1,timeline.timesMs.length);info.sourceFps=Math.max(1,Math.round(info.sourceFrames*1000f/info.durationMs));
                } else {
                    MediaMetadataRetriever retriever=new MediaMetadataRetriever();
                    try(ParcelFileDescriptor fd=getContentResolver().openFileDescriptor(uri,"r")){
                        if(fd==null)throw new IllegalStateException("无法读取视频");
                        retriever.setDataSource(fd.getFileDescriptor());
                        info.sourceWidth=Integer.parseInt(retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH));
                        info.sourceHeight=Integer.parseInt(retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT));
                        String rotationValue=retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION);
                        int rotation=rotationValue==null?0:Integer.parseInt(rotationValue);
                        info.sourceRotation=rotation;
                        if(rotation==90||rotation==270){int swap=info.sourceWidth;info.sourceWidth=info.sourceHeight;info.sourceHeight=swap;}
                        info.durationMs=Integer.parseInt(retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION));
                        String count=retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_FRAME_COUNT);
                        String rate=retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_CAPTURE_FRAMERATE);
                        info.sourceFrames=count==null?Math.max(1,Math.round(info.durationMs/1000f*30)):Math.max(1,Integer.parseInt(count));
                        info.sourceFps=rate==null?Math.max(1,Math.round(info.sourceFrames*1000f/info.durationMs)):Math.max(1,Math.round(Float.parseFloat(rate)));
                    }finally{retriever.release();}
                }
                info.width=info.sourceWidth;info.height=info.sourceHeight;info.fps=Math.min(60,info.sourceFps);
                runOnUiThread(()->{setBusy(false,null);showMediaImportOptions(uri,gif,info);});
            } catch(Exception e) { runOnUiThread(()->{timelineTrackImportPending=false;failBusy("读取素材信息失败："+safeMessage(e));}); }
        },"media-probe").start();
    }

    private void showMediaImportOptions(Uri uri, boolean gif, MediaImportOptions info) {
        LinearLayout panel=new LinearLayout(this);panel.setOrientation(LinearLayout.VERTICAL);panel.setPadding(dp(20),dp(6),dp(20),0);
        TextView source=text("原始："+info.sourceWidth+" × "+info.sourceHeight+" · "+info.sourceFps+" FPS · "+info.sourceFrames+" 帧",14,TEXT);panel.addView(source);
        int[][] automaticSizes={
                {info.sourceWidth,info.sourceHeight},
                mediaResolutionForShortEdge(info.sourceWidth,info.sourceHeight,1080),
                mediaResolutionForShortEdge(info.sourceWidth,info.sourceHeight,720),
                mediaResolutionForShortEdge(info.sourceWidth,info.sourceHeight,360)
        };
        Spinner preset=new Spinner(this);String[] presets={
                "保持原始分辨率",
                automaticPresetLabel("1080p",automaticSizes[1],info),
                automaticPresetLabel("720p",automaticSizes[2],info),
                automaticPresetLabel("360p",automaticSizes[3],info),
                "自定义分辨率"
        };preset.setAdapter(new android.widget.ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,presets));panel.addView(preset);
        EditText width=numberInput("宽度",String.valueOf(info.width)),height=numberInput("高度",String.valueOf(info.height)),rate=numberInput("帧率",String.valueOf(info.fps));panel.addView(width);panel.addView(height);panel.addView(rate);
        TextView result=text("",14,ACCENT);panel.addView(result);
        Runnable refresh=()->{try{int w=Integer.parseInt(width.getText().toString()),h=Integer.parseInt(height.getText().toString()),f=Math.max(1,Integer.parseInt(rate.getText().toString()));int count=Math.max(1,(int)Math.ceil(info.durationMs*f/1000d));boolean original=w==info.sourceWidth&&h==info.sourceHeight&&f==info.sourceFps;boolean sameRatio=hasMatchingAspectRatio(w,h,info.sourceWidth,info.sourceHeight);String note=original?"（保持原始）":sameRatio?"（保持原比例，无拉伸）":"（等比适配，不拉伸）";result.setText("导入后："+w+" × "+h+" · "+f+" FPS · "+count+" 帧"+note);}catch(Exception ignored){result.setText("请输入有效参数");}};
        android.text.TextWatcher watcher=new android.text.TextWatcher(){public void beforeTextChanged(CharSequence s,int st,int c,int a){}public void onTextChanged(CharSequence s,int st,int b,int c){refresh.run();}public void afterTextChanged(android.text.Editable e){}};width.addTextChangedListener(watcher);height.addTextChangedListener(watcher);rate.addTextChangedListener(watcher);
        preset.setOnItemSelectedListener(new SimpleItemSelectedListener(p->{if(p<automaticSizes.length){width.setText(String.valueOf(automaticSizes[p][0]));height.setText(String.valueOf(automaticSizes[p][1]));}refresh.run();}));refresh.run();
        new AlertDialog.Builder(this).setTitle(timelineTrackImportPending?"插入素材到当前轨道":"导入素材设置").setView(panel).setNegativeButton("取消",(d,w)->cancelMediaImport()).setPositiveButton("开始导入",(d,w)->{try{info.width=Integer.parseInt(width.getText().toString());info.height=Integer.parseInt(height.getText().toString());info.fps=Integer.parseInt(rate.getText().toString());long targetFrames=(long)Math.ceil(info.durationMs*info.fps/1000d);if(info.width<64||info.height<64||info.width>4096||info.height>4096||info.fps<1||info.fps>60)throw new Exception();if(targetFrames>10000){toast("当前设置将生成 "+targetFrames+" 帧，请降低帧率到 10000 帧以内");return;}if(gif)importGif(uri,info);else importVideo(uri,info);}catch(Exception e){cancelMediaImport();toast("请输入有效分辨率和 1–60 FPS");}}).show();
    }

    private static int[] mediaResolutionForShortEdge(int sourceWidth,int sourceHeight,int targetShortEdge){
        int safeWidth=Math.max(2,sourceWidth),safeHeight=Math.max(2,sourceHeight);
        float scale=Math.min(1f,targetShortEdge/(float)Math.min(safeWidth,safeHeight));
        scale=Math.min(scale,4096f/Math.max(safeWidth,safeHeight));
        return new int[]{evenMediaDimension(safeWidth*scale),evenMediaDimension(safeHeight*scale)};
    }

    private static int evenMediaDimension(float value){
        int rounded=Math.max(2,Math.round(value));
        return (rounded&1)==0?rounded:Math.max(2,rounded-1);
    }

    private static String automaticPresetLabel(String tier,int[] size,MediaImportOptions info){
        String suffix=size[0]==info.sourceWidth&&size[1]==info.sourceHeight?"（不放大）":"";
        return "自动 "+tier+" · "+size[0]+" × "+size[1]+suffix;
    }

    private static boolean hasMatchingAspectRatio(int width,int height,int sourceWidth,int sourceHeight){
        if(width<=0||height<=0||sourceWidth<=0||sourceHeight<=0)return false;
        double ratio=width/(double)height,sourceRatio=sourceWidth/(double)sourceHeight;
        return Math.abs(ratio-sourceRatio)/sourceRatio<0.003d;
    }

    private void cancelMediaImport(){timelineTrackImportPending=false;if(newProjectImportResetPending){newProjectImportResetPending=false;pendingManagedImportName=null;showProjectBrowser();}}

    private void importGif(Uri uri, MediaImportOptions options) {
        setBusy(true, "正在拆分 GIF…");
        showImportProgress("正在读取原始 GIF…", 2);
        new Thread(() -> {
            List<AnimationFrame> imported = new ArrayList<>();
            try (InputStream input = getContentResolver().openInputStream(uri); ByteArrayOutputStream bytes = new ByteArrayOutputStream()) {
                if (input == null) throw new IllegalStateException("无法读取文件");
                byte[] buffer = new byte[32 * 1024]; int read;
                while ((read = input.read(buffer)) >= 0) bytes.write(buffer, 0, read);
                byte[] gif = bytes.toByteArray();
                updateImportProgress("正在解析全部帧", 35);
                Movie movie = Movie.decodeByteArray(gif, 0, gif.length);
                if (movie == null || movie.width() <= 0 || movie.height() <= 0) throw new IllegalArgumentException("GIF 文件无法解析");
                int sourceWidth = movie.width(), sourceHeight = movie.height();
                int duration = movie.duration() > 0 ? movie.duration() : 1000;
                int width = options.width, height = options.height;
                GifTimeline timeline = GifTimeline.parse(gif);
                boolean preserveTiming=options.fps==options.sourceFps;
                int count = preserveTiming&&timeline.timesMs.length>0?timeline.timesMs.length:Math.max(1,(int)Math.ceil(duration*options.fps/1000d));
                GifFrameSource.Shared gifSource = GifFrameSource.create(gif, movie);
                for (int i = 0; i < count; i++) {
                    AnimationFrame frame = new AnimationFrame(width, height);
                    frame.durationMs = preserveTiming&&timeline.delaysMs.length==count?timeline.delaysMs[i]:Math.max(10,Math.round(1000f/options.fps));
                    int timeMs = preserveTiming&&timeline.timesMs.length==count?timeline.timesMs[i]:(count==1?0:(int)((long)i*duration/count));
                    frame.setGifSource(GifFrameSource.at(gifSource, timeMs));
                    imported.add(frame);
                    if (i % Math.max(1, count / 30) == 0) updateImportProgress("正在建立无损帧索引", 40 + i * 55 / count);
                }
                runOnUiThread(() -> { fps=options.fps; acceptImported(imported, "已导入 " + imported.size() + " 个 GIF 帧"); });
            } catch (Exception e) { ProjectIO.recycle(imported); runOnUiThread(() -> failBusy("GIF 导入失败：" + safeMessage(e))); }
        }, "gif-import").start();
    }

    private void importVideo(Uri uri, MediaImportOptions options) {
        setBusy(true, "正在高速导入视频…");
        showImportProgress("正在启动硬件视频解码…", 2);
        new Thread(() -> {
            List<AnimationFrame> imported = new ArrayList<>();
            MediaMetadataRetriever retriever = new MediaMetadataRetriever();
            ExecutorService cacheWorkers=Executors.newFixedThreadPool(Math.min(2,Math.max(1,Runtime.getRuntime().availableProcessors()-1)));
            List<java.util.concurrent.Future<?>> pendingWrites=new ArrayList<>();
            try (ParcelFileDescriptor file = getContentResolver().openFileDescriptor(uri, "r")) {
                if (file == null) throw new IllegalStateException("无法读取视频");
                retriever.setDataSource(file.getFileDescriptor());
                String durationValue = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION);
                long durationMs = durationValue == null ? 0 : Long.parseLong(durationValue);
                if (durationMs <= 0) throw new IllegalArgumentException("无法取得视频时长");
                int width = options.width, height = options.height;
                int count = Math.max(1,(int)Math.ceil(durationMs*options.fps/1000d));
                for (int i = 0; i < count; i++) {
                    long timeUs = Math.min(durationMs * 1000L - 1, (long) i * durationMs * 1000L / count);
                    Bitmap source;try{source=decodeVideoFrame(retriever,Math.max(0,timeUs),options,width,height);}catch(RuntimeException decodeError){continue;}
                    if (source == null) continue;
                    Bitmap oriented=orientVideoFrame(source,options);
                    if(oriented!=source)source.recycle();
                    Bitmap scaled = scaleBitmapToFit(oriented, width, height);
                    Bitmap reference=scaled;if(scaled!=oriented)oriented.recycle();
                    AnimationFrame frame = new AnimationFrame(width, height);
                    frame.durationMs = Math.max(10,Math.round(1000f/options.fps));frame.setReference(reference,false);imported.add(frame);
                    pendingWrites.add(cacheWorkers.submit(frame::cacheVideoReferenceAndRelease));
                    if(pendingWrites.size()>=3)pendingWrites.remove(0).get();
                    if (i % Math.max(1, count / 50) == 0) updateImportProgress("硬件解码并行无损缓存", 5 + i * 90 / count);
                }
                for(java.util.concurrent.Future<?> write:pendingWrites)write.get();
                if (imported.isEmpty()) throw new IllegalArgumentException("视频中没有可读取的画面");
                runOnUiThread(() -> { fps=options.fps; acceptImported(imported, "已导入 " + imported.size() + " 个视频帧"); });
            } catch (Exception e) { stopVideoCacheWorkers(cacheWorkers);ProjectIO.recycle(imported);runOnUiThread(() -> failBusy("视频导入失败：" + safeMessage(e))); }
            finally { stopVideoCacheWorkers(cacheWorkers);try { retriever.release(); } catch (Exception ignored) { } }
        }, "video-import").start();
    }

    private static Bitmap decodeVideoFrame(MediaMetadataRetriever retriever,long timeUs,MediaImportOptions options,int targetWidth,int targetHeight){
        if(Build.VERSION.SDK_INT>=27){
            float scale=Math.min(targetWidth/(float)Math.max(1,options.sourceWidth),targetHeight/(float)Math.max(1,options.sourceHeight));
            int decodedWidth=Math.max(2,Math.round(options.sourceWidth*scale)),decodedHeight=Math.max(2,Math.round(options.sourceHeight*scale));
            return retriever.getScaledFrameAtTime(timeUs,MediaMetadataRetriever.OPTION_CLOSEST,decodedWidth,decodedHeight);
        }
        return retriever.getFrameAtTime(timeUs,MediaMetadataRetriever.OPTION_CLOSEST);
    }

    private static void stopVideoCacheWorkers(ExecutorService workers){
        if(workers==null)return;workers.shutdown();
        try{if(!workers.awaitTermination(10,java.util.concurrent.TimeUnit.SECONDS))workers.shutdownNow();}
        catch(InterruptedException interrupted){workers.shutdownNow();Thread.currentThread().interrupt();}
    }

    private static Bitmap scaleBitmapToFit(Bitmap source,int width,int height){
        if(source.getWidth()==width&&source.getHeight()==height)return source;
        Bitmap output=Bitmap.createBitmap(width,height,Bitmap.Config.ARGB_8888);
        Canvas canvas=new Canvas(output);
        canvas.drawColor(Color.TRANSPARENT,android.graphics.PorterDuff.Mode.CLEAR);
        float scale=Math.min(width/(float)source.getWidth(),height/(float)source.getHeight());
        float drawnWidth=source.getWidth()*scale,drawnHeight=source.getHeight()*scale;
        android.graphics.RectF target=new android.graphics.RectF((width-drawnWidth)/2f,(height-drawnHeight)/2f,(width+drawnWidth)/2f,(height+drawnHeight)/2f);
        Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG|Paint.DITHER_FLAG);
        canvas.drawBitmap(source,null,target,paint);
        return output;
    }

    private static Bitmap orientVideoFrame(Bitmap source,MediaImportOptions options){
        boolean sourcePortrait=source.getHeight()>source.getWidth();
        boolean expectedPortrait=options.sourceHeight>options.sourceWidth;
        if(sourcePortrait==expectedPortrait||options.sourceWidth==options.sourceHeight)return source;
        int rotation=options.sourceRotation==270?270:90;
        android.graphics.Matrix matrix=new android.graphics.Matrix();matrix.postRotate(rotation);
        return Bitmap.createBitmap(source,0,0,source.getWidth(),source.getHeight(),matrix,true);
    }

    private void acceptImported(List<AnimationFrame> imported, String message) {
        if (timelineTrackImportPending) { insertImportedIntoTrack(imported, message); return; }
        if(newProjectImportResetPending){resetProjectUiState();newProjectImportResetPending=false;} recordGlobalChange(); canvasView.setFrames(imported); loopStart = 0; loopEnd = imported.size() - 1;
        hideImportProgress(); setBusy(false, null); refreshTimeline(); scheduleAutosave(); toast(message);
        if(pendingManagedImportName!=null){currentProjectName=pendingManagedImportName;currentManagedProject=managedProjectFile(currentProjectName);pendingManagedImportName=null;saveManagedProject(currentManagedProject,true);}
    }

    private void insertImportedIntoTrack(List<AnimationFrame> imported, String message) {
        timelineTrackImportPending=false;
        int start=canvasView.currentIndex(),tracks=Math.max(trackCount(),selectedTrackIndex+1);
        int canvasWidth=canvasView.currentFrame().width(),canvasHeight=canvasView.currentFrame().height();
        while(canvasView.frames().size()<start+imported.size()){
            AnimationFrame frame=new AnimationFrame(canvasWidth,canvasHeight);frame.durationMs=Math.max(10,Math.round(1000f/fps));
            while(frame.layers.size()<tracks)frame.layers.add(new FrameLayer("轨道 "+(frame.layers.size()+1),canvasWidth,canvasHeight));
            canvasView.frames().add(frame);
        }
        Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
        Handler insertionHandler=new Handler(Looper.getMainLooper());
        final int[] position={0};
        insertionHandler.post(new Runnable(){@Override public void run(){
            int i=position[0];
            if(i>=imported.size()){
                ProjectIO.recycle(imported);loopEnd=canvasView.frames().size()-1;canvasView.selectFrame(start);hideImportProgress();setBusy(false,null);refreshTimeline();scheduleAutosave();toast(message+"，已从当前帧插入轨道 "+(selectedTrackIndex+1));return;
            }
            try{
                AnimationFrame incoming=imported.get(i),target=canvasView.frames().get(start+i);
                while(target.layers.size()<tracks)target.layers.add(new FrameLayer("轨道 "+(target.layers.size()+1),canvasWidth,canvasHeight));
                Bitmap source=incoming.composite(Color.TRANSPARENT);incoming.cacheAndRelease();
                Bitmap destination=target.layers.get(selectedTrackIndex).editBitmap();
                float scale=Math.min((float)canvasWidth/source.getWidth(),(float)canvasHeight/source.getHeight()),w=source.getWidth()*scale,h=source.getHeight()*scale;
                new Canvas(destination).drawBitmap(source,null,new android.graphics.RectF((canvasWidth-w)/2f,(canvasHeight-h)/2f,(canvasWidth+w)/2f,(canvasHeight+h)/2f),paint);source.recycle();
                target.durationMs=incoming.durationMs;target.selectedLayer=selectedTrackIndex;target.invalidatePreview();target.cacheAndRelease();
                position[0]++;updateImportProgress("正在逐帧写入轨道",Math.min(98,5+position[0]*93/imported.size()));
                insertionHandler.post(this);
            }catch(Throwable error){ProjectIO.recycle(imported);failBusy("轨道素材插入失败："+safeMessage(error));}
        }});
    }

    private void saveProject(Uri uri) {
        setBusy(true, "正在保存分层工程…");
        showImportProgress("正在准备保存项目…", 2);
        List<AnimationFrame> copy = ProjectIO.snapshot(canvasView.frames());
        updateImportProgress("正在准备保存项目", 8);
        int saveFps = fps, saveStart = loopStart, saveEnd = loopEnd;
        new Thread(() -> {
            try (OutputStream output = getContentResolver().openOutputStream(uri)) {
                if (output == null) throw new IllegalStateException("无法创建工程文件");
                ProjectIO.save(output, copy, saveFps, saveStart, saveEnd, p -> updateImportProgress("正在保存项目", p));
                runOnUiThread(() -> { hideImportProgress(); setBusy(false, null); toast("分层工程已保存"); });
            } catch (Exception e) { runOnUiThread(() -> failBusy("保存失败：" + safeMessage(e))); }
            finally { ProjectIO.recycle(copy); }
        }, "project-save").start();
    }

    private void loadProject(Uri uri) {
        setBusy(true, "正在打开工程…");
        new Thread(() -> {
            try (InputStream input = getContentResolver().openInputStream(uri)) {
                if (input == null) throw new IllegalStateException("无法读取工程文件");
                ProjectIO.Project project = ProjectIO.load(input);
                runOnUiThread(() -> applyProject(project, "工程已打开"));
            } catch (Exception e) { runOnUiThread(() -> failBusy("打开失败：" + safeMessage(e))); }
        }, "project-load").start();
    }

    private void applyProject(ProjectIO.Project project, String message) {
        canvasView.setFrames(project.frames); fps = project.fps; loopStart = project.loopStart; loopEnd = project.loopEnd;
        setBusy(false, null); refreshTimeline(); toast(message);
    }

    private void exportGif(Uri uri) {
        setBusy(true, "正在合成 GIF…");
        showImportProgress("正在准备导出 GIF…", 2);
        List<AnimationFrame> copy = ProjectIO.snapshot(canvasView.frames());
        new Thread(() -> {
            try (OutputStream output = getContentResolver().openOutputStream(uri)) {
                if (output == null) throw new IllegalStateException("无法创建 GIF 文件");
                try (GifEncoder encoder = new GifEncoder(output, copy.get(0).width(), copy.get(0).height(), fps)) {
                    for (int i = 0; i < copy.size(); i++) {
                        AnimationFrame frame = copy.get(i);
                        Bitmap composite = frame.composite(Color.WHITE);
                        encoder.writeFrame(composite, frame.durationMs); composite.recycle(); frame.cacheAndRelease();
                        updateImportProgress("正在导出 GIF", 5 + (i + 1) * 93 / copy.size());
                    }
                }
                runOnUiThread(() -> { hideImportProgress(); setBusy(false, null); toast("GIF 已保存"); });
            } catch (Exception e) { runOnUiThread(() -> failBusy("GIF 导出失败：" + safeMessage(e))); }
            finally { ProjectIO.recycle(copy); }
        }, "gif-export").start();
    }

    private void exportMp4(Uri uri) {
        setBusy(true, "正在编码 MP4…");
        showImportProgress("正在启动硬件编码器…", 2);
        List<AnimationFrame> exportFrames = new ArrayList<>(canvasView.frames());
        int exportFps = fps;
        new Thread(() -> {
            try (ParcelFileDescriptor file = getContentResolver().openFileDescriptor(uri, "rw")) {
                if (file == null) throw new IllegalStateException("无法创建 MP4 文件");
                Mp4Encoder.encode(file.getFileDescriptor(), exportFrames, exportFps,
                        p -> updateImportProgress("正在高速导出 MP4", p));
                runOnUiThread(() -> { hideImportProgress(); setBusy(false, null); toast("MP4 已保存"); });
            } catch (Exception e) { runOnUiThread(() -> failBusy("MP4 导出失败：" + safeMessage(e))); }
            finally { runOnUiThread(canvasView::invalidate); }
        }, "mp4-export").start();
    }

    private void scheduleAutosave() {
        autosaveHandler.removeCallbacks(autosaveRunnable);
        autosaveHandler.postDelayed(autosaveRunnable, 1800);
    }

    private void performAutosave() {
        if (autosaving || canvasView == null) return;
        if (canvasView.isDrawing()) { autosaveHandler.postDelayed(autosaveRunnable, 1000); return; }
        autosaving = true;
        List<AnimationFrame> copy = ProjectIO.snapshot(canvasView.frames());
        int saveFps = fps, saveStart = loopStart, saveEnd = loopEnd;
        new Thread(() -> {
            File temporary = new File(getFilesDir(), "autosave.framecanvas.tmp");
            try (OutputStream output = new FileOutputStream(temporary)) {
                ProjectIO.save(output, copy, saveFps, saveStart, saveEnd);
                if (autosaveFile.exists() && !autosaveFile.delete()) throw new IllegalStateException("无法更新自动保存");
                if (!temporary.renameTo(autosaveFile)) throw new IllegalStateException("无法完成自动保存");
            } catch (Exception ignored) { }
            finally { if (temporary.exists()) temporary.delete(); ProjectIO.recycle(copy); runOnUiThread(() -> autosaving = false); }
        }, "project-autosave").start();
    }

    private void restoreAutosave() {
        if (!autosaveFile.isFile() || autosaveFile.length() == 0) return;
        setBusy(true, "正在恢复自动保存…");
        new Thread(() -> {
            try (InputStream input = new FileInputStream(autosaveFile)) {
                ProjectIO.Project project = ProjectIO.load(input);
                runOnUiThread(() -> applyProject(project, "已恢复上次自动保存"));
            } catch (Exception e) { runOnUiThread(() -> setBusy(false, null)); }
        }, "autosave-restore").start();
    }

    private void setBusy(boolean busy, String message) { canvasView.setEnabled(!busy); if (message != null) toast(message); }
    private void failBusy(String message) { hideImportProgress(); setBusy(false, null); toast(message); }

    private void showColorDialog() {
        int current = canvasView.brush().color;
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL); content.setPadding(dp(22), dp(8), dp(22), 0);
        SeekBar red = colorSlider(content, "红 R", Color.red(current));
        SeekBar green = colorSlider(content, "绿 G", Color.green(current));
        SeekBar blue = colorSlider(content, "蓝 B", Color.blue(current));
        EditText hex = new EditText(this);
        hex.setHint("十六进制，例如 7C5CFF"); hex.setText(String.format(Locale.US, "%06X", current & 0xFFFFFF));
        content.addView(hex);
        new AlertDialog.Builder(this).setTitle("自定义画笔颜色").setView(content).setNegativeButton("取消", null)
                .setPositiveButton("应用", (dialog, which) -> {
                    String value = hex.getText().toString().trim().replace("#", "");
                    try {
                        if (value.length() == 6) setBrushColor(Color.parseColor("#" + value));
                        else setBrushColor(Color.rgb(red.getProgress(), green.getProgress(), blue.getProgress()));
                    } catch (IllegalArgumentException ignored) { setBrushColor(Color.rgb(red.getProgress(), green.getProgress(), blue.getProgress())); }
                }).show();
    }

    private SeekBar colorSlider(LinearLayout parent, String label, int value) {
        TextView title = text(label + "  " + value, 13, Color.DKGRAY); parent.addView(title);
        SeekBar bar = new SeekBar(this); bar.setMax(255); bar.setProgress(value);
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) { title.setText(label + "  " + progress); }
            @Override public void onStartTrackingTouch(SeekBar seekBar) { }
            @Override public void onStopTrackingTouch(SeekBar seekBar) { }
        });
        parent.addView(bar); return bar;
    }

    private void setBrushColor(int color) {
        setBrushColor(color, true);
    }

    private void setBrushColor(int color, boolean finished) {
        canvasView.brush().color = color;
        ActiveBrushState.get().color = color;
        updateColorPreview(brushColorPreview, color);
        updateColorPreview(colorPreview, color);
        if (colorWheel != null && colorWheel.getColor() != color) colorWheel.setColor(color);
        if (finished) {
            refreshColorSelectionIndicators(color);
            canvasView.saveBrushSettings();
        }
    }

    private void updateColorPreview(TextView preview, int color) {
        if (preview == null) return;
        preview.setText(String.format(Locale.US, "#%06X", color & 0xFFFFFF));
        preview.setTextColor(contrastColor(color));
        preview.setBackground(makeRounded(color, 10));
        preview.invalidate();
    }

    private void refreshColorSelectionIndicators(int color) {
        if (brushCommonColorGrid != null) markSelectedColor(brushCommonColorGrid, color);
        if (brushHistoryColorGrid != null) markSelectedColor(brushHistoryColorGrid, color);
        if (colorCommonColorGrid != null) markSelectedColor(colorCommonColorGrid, color);
        if (colorHistoryGrid != null) markSelectedColor(colorHistoryGrid, color);
    }

    private void loadRecentColors() {
        android.content.SharedPreferences state = getSharedPreferences("ui_state", MODE_PRIVATE);
        if (!state.getBoolean("paint_only_color_history", false)) {
            state.edit().remove("recent_colors").putBoolean("paint_only_color_history", true).apply(); return;
        }
        String saved = state.getString("recent_colors", "");
        for (String value : saved.split(",")) try { if (!value.isEmpty()) recentColors.add((int) Long.parseLong(value, 16)); } catch (Exception ignored) { }
    }

    private void recordColor(int color) {
        recentColors.remove(Integer.valueOf(color)); recentColors.add(0, color);
        while (recentColors.size() > 10) recentColors.remove(recentColors.size() - 1);
        StringBuilder saved = new StringBuilder();
        for (int value : recentColors) { if (saved.length() > 0) saved.append(','); saved.append(Integer.toHexString(value)); }
        getSharedPreferences("ui_state", MODE_PRIVATE).edit().putString("recent_colors", saved.toString()).apply();
        refreshColorHistory();
        refreshBrushColorHistory();
    }

    private void refreshBrushColorHistory() {
        if (brushHistoryColorGrid == null) return;
        brushHistoryColorGrid.removeAllViews();
        for (int color : recentColors) {
            Button swatch = miniButton("");
            swatch.setTag(color);
            swatch.setOnClickListener(v -> setBrushColor(color, true));
            brushHistoryColorGrid.addView(swatch, new ViewGroup.LayoutParams(dp(34), dp(28)));
        }
        markSelectedColor(brushHistoryColorGrid, canvasView.brush().color);
    }

    private void refreshColorHistory() {
        if (colorHistoryGrid == null) return; colorHistoryGrid.removeAllViews();
        for (int color : recentColors) {
            Button swatch = new Button(this); swatch.setTag(color); swatch.setPadding(0,0,0,0); swatch.setOnClickListener(v -> { setBrushColor(color); markSelectedColor(colorHistoryGrid, color); });
            GridLayout.LayoutParams params = new GridLayout.LayoutParams(); params.width = dp(42); params.height = dp(42); params.setMargins(dp(3), dp(3), dp(3), dp(3));
            colorHistoryGrid.addView(swatch, params);
        }
        markSelectedColor(colorHistoryGrid, canvasView.brush().color);
    }

    private void addSlider(LinearLayout panel, String title, int max, int initial, ProgressAction action, ProgressLabel valueLabel) {
        LinearLayout heading = new LinearLayout(this); heading.setOrientation(LinearLayout.HORIZONTAL);
        TextView name = text(title, 12, MUTED); TextView value = text(valueLabel.label(initial), 12, TEXT); value.setGravity(Gravity.END);
        heading.addView(name, new LinearLayout.LayoutParams(0, dp(28), 1f));
        heading.addView(value, new LinearLayout.LayoutParams(dp(76), dp(28))); panel.addView(heading);
        SeekBar bar = new SeekBar(this); bar.setMax(max); bar.setProgress(initial);
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                action.apply(progress);
                value.setText(valueLabel.label(progress));
                if (brushPreview != null) brushPreview.invalidate();
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) { }
            @Override public void onStopTrackingTouch(SeekBar seekBar) { canvasView.saveBrushSettings(); }
        });
        panel.addView(bar, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(34)));
    }

    private Button toolbarButton(String label) {
        Button button = new Button(this);
        button.setText(label); button.setTextColor(TEXT); button.setTextSize(11); button.setAllCaps(false);
        button.setPadding(dp(4), 0, dp(4), 0); button.setBackground(makeRounded(Color.rgb(49, 53, 68), 8));
        button.setOnTouchListener((v, event) -> { if (event.getActionMasked() == android.view.MotionEvent.ACTION_DOWN) { v.animate().scaleX(.97f).scaleY(.97f).setDuration(35).start(); v.setAlpha(.82f); } else if (event.getActionMasked() == android.view.MotionEvent.ACTION_UP || event.getActionMasked() == android.view.MotionEvent.ACTION_CANCEL) { v.animate().scaleX(1f).scaleY(1f).setDuration(45).start(); v.setAlpha(1f); } return false; });
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(dp(74), dp(32));
        params.setMargins(dp(2), 0, dp(2), 0); button.setLayoutParams(params); return button;
    }

    private Button panelButton(String label) {
        Button button = toolbarButton(label);
        button.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(42))); return button;
    }

    private Button miniButton(String label) {
        Button button = new Button(this);
        button.setText(label); button.setTextColor(TEXT); button.setTextSize(11); button.setAllCaps(false);
        button.setPadding(0, 0, 0, 0); button.setBackground(makeRounded(PANEL_2, 8)); return button;
    }

    private TextView text(String value, int sp, int color) {
        TextView view = new TextView(this);
        view.setText(value); view.setTextSize(sp); view.setTextColor(color); view.setGravity(Gravity.CENTER_VERTICAL); return view;
    }

    private View spacer(int sizeDp) {
        View view = new View(this); view.setLayoutParams(new LinearLayout.LayoutParams(1, dp(sizeDp))); return view;
    }

    private GradientDrawable makeRounded(int color, int radiusDp) {
        GradientDrawable background = new GradientDrawable();
        background.setColor(color); background.setCornerRadius(dp(radiusDp)); return background;
    }

    private int dp(int value) { return Math.round(value * getResources().getDisplayMetrics().density); }
    private int contrastColor(int color) {
        double luminance = 0.299 * Color.red(color) + 0.587 * Color.green(color) + 0.114 * Color.blue(color);
        return luminance > 150 ? Color.BLACK : Color.WHITE;
    }
    private void toast(String message) { Toast.makeText(this, message, Toast.LENGTH_LONG).show(); }
    private String safeMessage(Throwable throwable) {
        String message = throwable.getMessage();
        return message == null || message.trim().isEmpty() ? throwable.getClass().getSimpleName() : message;
    }

    private interface ProgressAction { void apply(int progress); }
    private interface ProgressLabel { String label(int progress); }
    private static final class SimpleItemSelectedListener implements android.widget.AdapterView.OnItemSelectedListener {
        private final ProgressAction action;
        SimpleItemSelectedListener(ProgressAction action) { this.action = action; }
        @Override public void onItemSelected(android.widget.AdapterView<?> parent, View view, int position, long id) { action.apply(position); }
        @Override public void onNothingSelected(android.widget.AdapterView<?> parent) { }
    }
}
