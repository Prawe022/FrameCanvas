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
import android.media.ExifInterface;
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
import android.widget.Space;
import android.widget.TextView;
import android.widget.Toast;
import android.widget.ToggleButton;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.BufferedInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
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
    private static final int REQUEST_EXPORT_CURRENT_PNG = 49;
    private static final int REQUEST_NEW_PAINTING_IMAGE = 50;
    private static final int REQUEST_SAVE_SUBJECT_DIAGNOSTIC = 51;
    private static final String MODE_ANIMATION = "animation";
    private static final String MODE_PAINTING = "painting";
    private static final int PANEL_BG = StudioDesign.BG_APP;
    private static final int PANEL_2 = StudioDesign.SURFACE_2;
    private static final int TEXT = StudioDesign.TEXT_PRIMARY;
    private static final int MUTED = StudioDesign.TEXT_SECONDARY;
    private static final int ACCENT = StudioDesign.ACCENT;

    private FrameCanvasView canvasView;
    private LinearLayout timelineStrip;
    private HorizontalScrollView timelineScroll;
    private SeekBar timelineScrollBar;
    private FrameLayout timelineContainer;
    private View timelineContent;
    private Button timelineToggle;
    private boolean timelineCollapsed;
    private boolean nudgeDockEnabled;
    private View nudgeDock,collapsedTimelineControls;
    private LinearLayout draggingTimelineItem;
    private int timelineDragTargetIndex=-1;
    private int lastTimelineSelectedIndex=-1,lastStyledLoopStart=-1,lastStyledLoopEnd=-1;
    private float timelineDragLastX;
    private float timelinePendingRawX;
    private float timelineDragOriginRawX;
    private int timelineDragOriginScrollX;
    private int timelineDragOriginIndex;
    private boolean syncingTimelineScroll;
    private final ExecutorService thumbnailExecutor = Executors.newSingleThreadExecutor();
    private final ExecutorService layerThumbnailExecutor = Executors.newSingleThreadExecutor();
    private final ExecutorService filterPreviewExecutor = Executors.newSingleThreadExecutor();
    private final ExecutorService subjectSelectionExecutor = Executors.newSingleThreadExecutor();
    private SubjectSelectionEngine subjectSelectionEngine;
    private int subjectThreshold=25,subjectSmoothing=3,subjectExpand=1,subjectNoise=1;
    private String pendingSubjectDiagnostic;
    private final Handler filterPreviewHandler = new Handler(Looper.getMainLooper());
    private volatile int filterPreviewGeneration;
    private Bitmap filterPreviewBase;
    private boolean filterPreviewWorkerBusy,filterPreviewTickScheduled;
    private LayerFilterEngine.Type pendingFilterPreviewType;
    private float pendingFilterAmount,pendingFilterSecondary,pendingFilterTertiary;
    private int[][] pendingCurvePreview;
    private volatile int thumbnailGeneration;
    private volatile int layerThumbnailGeneration;
    private LinearLayout layerList;
    private final List<LinearLayout> timelineItems = new ArrayList<>();
    private TextView frameStatus;
    private TextView colorPreview;
    private TextView brushColorPreview;
    private TextView layerStatus;
    private TextView layerOpacityLabel;
    private SeekBar layerOpacityBar;
    private Button layerAddButton,layerDuplicateButton,layerUpButton,layerDownButton,layerVisibilityButton,layerLockButton;
    private Button playButton;
    private Button undoButton,redoButton;
    private Button onionButton;
    private Button activeTrackButton;
    private Button previousFrameButton,nextFrameButton,newTrackButton;
    private int selectedTrackIndex;
    private boolean timelineTrackImportPending;
    private int pendingTrackImportIndex=-1;
    private Button toolBrushButton;
    private Button toolEraserButton;
    private Button toolPickerButton;
    private Button toolFillButton, toolShapeButton, toolSelectButton,toolSubjectButton, toolTextButton, toolGuideButton, toolPenButton, toolSmoothButton, toolImageButton,toolFilterButton;
    private Button fingerModeButton;
    private FrameLayout inspectorContent;
    private View inspectorView;
    private View layerInspectorView;
    private Button inspectorToggle;
    private Button toolsTabButton, layersTabButton;
    private FrameLayout appShell;
    private TextView statusBanner;
    private FrameLayout busyOverlay;
    private TextView busyOverlayText;
    private Button busyCancelButton;
    private volatile Thread activeProcessingThread;
    private volatile boolean processingCancelled;
    private int gifExportShortEdge=720;
    private int gifExportTargetFps=15;
    private final Handler statusHandler = new Handler(Looper.getMainLooper());
    private final Runnable hideStatusBanner = () -> { if(statusBanner!=null)statusBanner.animate().alpha(0f).translationY(dp(8)).setInterpolator(StudioDesign.EASE_OUT).setDuration(StudioDesign.ANIMATION_NORMAL).withEndAction(()->statusBanner.setVisibility(View.GONE)).start(); };
    private final List<View> inspectorPages = new ArrayList<>();
    private ColorWheelView colorWheel,brushPanelColorWheel;
    private TextView brushPresetLabel;
    private BrushPreviewView brushPreview;
    private GridLayout colorHistoryGrid;
    private GridLayout brushCommonColorGrid, brushHistoryColorGrid, colorCommonColorGrid;
    private boolean preferHistoryColorSelection;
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
    private final Handler holdFrameHandler=new Handler(Looper.getMainLooper());
    private final Handler nudgeRepeatHandler=new Handler(Looper.getMainLooper());
    private boolean nudgeRepeating;
    private float nudgeRepeatX,nudgeRepeatY;
    private final Runnable nudgeRepeatStep=new Runnable(){@Override public void run(){if(!nudgeRepeating)return;if(canvasView.nudgeActive(nudgeRepeatX,nudgeRepeatY)){canvasView.invalidate();nudgeRepeatHandler.postDelayed(this,72);}else{nudgeRepeating=false;toast("请先选中可移动的对象");}}};
    private int holdFrameDirection;
    private final Runnable holdFrameStep=new Runnable(){@Override public void run(){if(holdFrameDirection==0)return;int target=canvasView.currentIndex()+holdFrameDirection;if(target<0||target>=canvasView.frames().size()){holdFrameDirection=0;return;}selectFrame(target);keepCurrentFrameVisible(false);holdFrameHandler.postDelayed(this,Math.max(180,canvasView.currentFrame().durationMs));}};
    private final Handler autosaveHandler = new Handler(Looper.getMainLooper());
    private final Handler thumbnailHandler = new Handler(Looper.getMainLooper());
    private final Runnable thumbnailRunnable = () -> { refreshCurrentThumbnail(); refreshCurrentLayerThumbnail(); };
    private File autosaveFile;
    private File crashLogFile;
    private File importTraceFile;
    private File currentManagedProject;
    private String currentProjectName;
    private boolean projectLibraryImportPending;
    private String pendingManagedImportName;
    private String pendingPaintingProjectName;
    private String projectMode = MODE_ANIMATION;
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
        setTheme(android.R.style.Theme_Material_NoActionBar);
        super.onCreate(savedInstanceState);
        // SCREEN_ORIENTATION_SENSOR_LANDSCAPE: follow both landscape sensor
        // directions while never allowing portrait. Numeric value keeps this
        // compatible with the project's compact Android SDK resource stubs.
        setRequestedOrientation(6);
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
        importTraceFile=new File(getFilesDir(),"incomplete_import.txt");
        Thread.UncaughtExceptionHandler previous=Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((thread,error)->{
            try(java.io.PrintWriter writer=new java.io.PrintWriter(new FileOutputStream(crashLogFile))){
                Runtime runtime=Runtime.getRuntime();
                writer.println("FrameCanvas 1.0.2");
                writer.println("time="+new SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS",Locale.US).format(new Date()));
                writer.println("thread="+thread.getName());
                writer.println("device="+Build.MANUFACTURER+" "+Build.MODEL+"; Android "+Build.VERSION.RELEASE+"; API "+Build.VERSION.SDK_INT);
                writer.println("heapUsed="+(runtime.totalMemory()-runtime.freeMemory())+"; heapTotal="+runtime.totalMemory()+"; heapMax="+runtime.maxMemory());
                writer.println("storageFree="+getFilesDir().getUsableSpace());
                if(canvasView!=null){writer.println("frames="+canvasView.frames().size()+"; currentFrame="+canvasView.currentIndex()+"; canvas="+canvasView.canvasWidth()+"x"+canvasView.canvasHeight());}
                writer.println("project="+(currentManagedProject==null?"none":currentManagedProject.getName()));
                writer.println("--- stacktrace ---");
                error.printStackTrace(writer);
                writer.flush();
            }catch(Throwable ignored){}
            if(previous!=null)previous.uncaughtException(thread,error);
        });
    }

    private void showPreviousCrashLog(){
        File reportFile=crashLogFile!=null&&crashLogFile.isFile()?crashLogFile:importTraceFile;
        if(reportFile==null||!reportFile.isFile())return;
        try(FileInputStream input=new FileInputStream(reportFile);ByteArrayOutputStream output=new ByteArrayOutputStream()){
            byte[] buffer=new byte[4096];int count;while((count=input.read(buffer))>0&&output.size()<12000)output.write(buffer,0,count);
            String report=output.toString("UTF-8");reportFile.delete();
            new Handler(Looper.getMainLooper()).postDelayed(()->new AlertDialog.Builder(this).setTitle("检测到上次异常退出记录").setMessage(report).setNegativeButton("关闭",null).setPositiveButton("复制日志",(d,w)->{android.content.ClipboardManager clipboard=(android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE);clipboard.setPrimaryClip(android.content.ClipData.newPlainText("FrameCanvas crash",report));toast("闪退日志已复制");}).show(),500);
        }catch(Exception ignored){}
    }

    private void writeImportTrace(String phase,Uri uri,MediaImportOptions options,Throwable error){
        if(importTraceFile==null)return;try(java.io.PrintWriter writer=new java.io.PrintWriter(new FileOutputStream(importTraceFile))){Runtime runtime=Runtime.getRuntime();writer.println("FrameCanvas 1.0.2 GIF import watchdog");writer.println("time="+new SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS",Locale.US).format(new Date()));writer.println("phase="+phase);writer.println("uri="+String.valueOf(uri));if(options!=null)writer.println("source="+options.sourceWidth+"x"+options.sourceHeight+" fps="+options.sourceFps+" frames="+options.sourceFrames+"; target="+options.width+"x"+options.height+" fps="+options.fps);writer.println("heapUsed="+(runtime.totalMemory()-runtime.freeMemory())+"; heapTotal="+runtime.totalMemory()+"; heapMax="+runtime.maxMemory());writer.println("storageFree="+getFilesDir().getUsableSpace());writer.println("device="+Build.MANUFACTURER+" "+Build.MODEL+"; Android "+Build.VERSION.RELEASE);if(error!=null){writer.println("--- error ---");error.printStackTrace(writer);}writer.flush();}catch(Throwable ignored){}
    }
    private void clearImportTrace(){if(importTraceFile!=null&&importTraceFile.isFile())importTraceFile.delete();}

    @Override protected void onPause() {
        super.onPause();
        saveCurrentProjectUiState();
        canvasView.saveBrushSettings();
        stopPlayback();
        autosaveHandler.removeCallbacks(autosaveRunnable);
        performAutosave();
    }

    @Override protected void onDestroy() {
        endFilterPreviewSession();thumbnailGeneration++;layerThumbnailGeneration++;thumbnailExecutor.shutdownNow();layerThumbnailExecutor.shutdownNow();filterPreviewExecutor.shutdownNow();subjectSelectionExecutor.shutdownNow();if(subjectSelectionEngine!=null){try{subjectSelectionEngine.close();}catch(Exception ignored){}subjectSelectionEngine=null;}
        super.onDestroy();
    }

    @Override public void onTrimMemory(int level){super.onTrimMemory(level);if(canvasView!=null&&level>=android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW)canvasView.handleMemoryPressure();}

    private void buildInterface() {
        appShell = new FrameLayout(this);
        appShell.setBackgroundColor(StudioDesign.BG_APP);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(PANEL_BG);
        appShell.setOnApplyWindowInsetsListener((view, insets) -> {
            view.setPadding(0, insets.getSystemWindowInsetTop() + dp(6), 0, insets.getSystemWindowInsetBottom());
            return insets;
        });
        appShell.addView(root,new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,ViewGroup.LayoutParams.MATCH_PARENT));
        setContentView(appShell);
        canvasView = new FrameCanvasView(this);
        root.addView(buildTopBar(), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(StudioDesign.TOP_BAR_HEIGHT)));
        buildProgressPanel();

        LinearLayout workspace = new LinearLayout(this);
        workspace.setOrientation(LinearLayout.HORIZONTAL);
        canvasView.setListener(new FrameCanvasView.Listener() {
            @Override public void onStrokeFinished() {
                if (canvasView.brush().type != BrushSettings.Type.ERASER) recordColor(canvasView.brush().color);
                thumbnailHandler.removeCallbacks(thumbnailRunnable);
                thumbnailHandler.postDelayed(thumbnailRunnable, 40);
                scheduleAutosave();
                updateHistoryButtons();
            }
            @Override public void onFrameChanged() {
                refreshLayers();
                refreshCurrentThumbnail();
                updateHistoryButtons();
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
        workspace.addView(buildToolRail(), new LinearLayout.LayoutParams(dp(72), ViewGroup.LayoutParams.MATCH_PARENT));
        workspace.addView(canvasView, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
        inspectorToggle = iconButton(StudioIconDrawable.Icon.CHEVRON,"收起属性面板");
        inspectorToggle.setOnClickListener(v -> toggleInspector());
        FrameLayout inspectorToggleHost=new FrameLayout(this);inspectorToggleHost.setBackgroundColor(StudioDesign.SURFACE_1);FrameLayout.LayoutParams toggleParams=new FrameLayout.LayoutParams(dp(28),dp(48),Gravity.CENTER);inspectorToggleHost.addView(inspectorToggle,toggleParams);workspace.addView(inspectorToggleHost,new LinearLayout.LayoutParams(dp(28),ViewGroup.LayoutParams.MATCH_PARENT));
        inspectorView = buildInspector();
        workspace.addView(inspectorView, new LinearLayout.LayoutParams(dp(304), ViewGroup.LayoutParams.MATCH_PARENT));
        nudgeDock=buildNudgeDock();nudgeDock.setVisibility(View.GONE);workspace.addView(nudgeDock,new LinearLayout.LayoutParams(dp(174),ViewGroup.LayoutParams.MATCH_PARENT));
        root.addView(workspace, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        timelineContainer=new FrameLayout(this);timelineContainer.setBackgroundColor(StudioDesign.SURFACE_1);
        timelineContent=buildTimeline();timelineContainer.addView(timelineContent,new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,ViewGroup.LayoutParams.MATCH_PARENT));
        timelineToggle=iconButton(StudioIconDrawable.Icon.CHEVRON,"收起时间轨道");
        timelineToggle.setOnClickListener(v->toggleTimeline());
        FrameLayout.LayoutParams timelineToggleParams=new FrameLayout.LayoutParams(dp(36),dp(40),Gravity.TOP|Gravity.RIGHT);timelineToggleParams.setMargins(0,dp(4),dp(8),0);timelineContainer.addView(timelineToggle,timelineToggleParams);
        collapsedTimelineControls=buildCollapsedTimelineControls();collapsedTimelineControls.setVisibility(View.GONE);FrameLayout.LayoutParams collapsedParams=new FrameLayout.LayoutParams(dp(220),dp(58),Gravity.LEFT|Gravity.BOTTOM);collapsedParams.setMargins(dp(120),0,0,dp(4));timelineContainer.addView(collapsedTimelineControls,collapsedParams);
        root.addView(timelineContainer, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(164)));

        statusBanner=text("",12,TEXT);statusBanner.setGravity(Gravity.CENTER);statusBanner.setPadding(dp(18),0,dp(18),0);
        statusBanner.setBackground(StudioDesign.shape(this,StudioDesign.SURFACE_3,StudioDesign.RADIUS_CONTROL,StudioDesign.BORDER_STRONG,1));
        statusBanner.setElevation(dp(3));statusBanner.setVisibility(View.GONE);
        FrameLayout.LayoutParams noticeParams=new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,dp(40),Gravity.CENTER_HORIZONTAL|Gravity.BOTTOM);
        noticeParams.bottomMargin=dp(178);appShell.addView(statusBanner,noticeParams);
        progressPanel.setElevation(dp(8));FrameLayout.LayoutParams progressParams=new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,dp(34),Gravity.BOTTOM);appShell.addView(progressPanel,progressParams);

        busyOverlay=new FrameLayout(this);busyOverlay.setBackgroundColor(Color.argb(112,7,9,13));busyOverlay.setClickable(true);busyOverlay.setFocusable(true);busyOverlay.setVisibility(View.GONE);
        LinearLayout busyCard=new LinearLayout(this);busyCard.setGravity(Gravity.CENTER_VERTICAL);busyCard.setPadding(dp(18),0,dp(12),0);busyCard.setBackground(StudioDesign.shape(this,StudioDesign.SURFACE_2,StudioDesign.RADIUS_PANEL,StudioDesign.BORDER_STRONG,1));ProgressBar busySpinner=new ProgressBar(this);busySpinner.setIndeterminateTintList(android.content.res.ColorStateList.valueOf(StudioDesign.ACCENT));busyCard.addView(busySpinner,new LinearLayout.LayoutParams(dp(24),dp(24)));busyOverlayText=text("正在处理…",13,TEXT);LinearLayout.LayoutParams busyTextParams=new LinearLayout.LayoutParams(0,dp(44),1f);busyTextParams.setMargins(dp(12),0,0,0);busyCard.addView(busyOverlayText,busyTextParams);busyCancelButton=miniButton("立即中断");StudioDesign.styleButton(this,busyCancelButton,StudioDesign.ButtonKind.DANGER);busyCancelButton.setVisibility(View.GONE);busyCancelButton.setOnClickListener(v->{processingCancelled=true;for(Thread worker:Thread.getAllStackTraces().keySet()){String name=worker.getName();if(name.contains("project-save")||name.contains("gif-export")||name.contains("mp4-export"))worker.interrupt();}busyCancelButton.setEnabled(false);busyOverlayText.setText("正在立即中断…");});busyCard.addView(busyCancelButton,new LinearLayout.LayoutParams(dp(104),dp(44)));FrameLayout.LayoutParams busyCardParams=new FrameLayout.LayoutParams(dp(460),dp(72),Gravity.CENTER);busyOverlay.addView(busyCard,busyCardParams);appShell.addView(busyOverlay,new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,ViewGroup.LayoutParams.MATCH_PARENT));
    }

    private void toggleInspector() {
        boolean collapse = inspectorView.getVisibility() == View.VISIBLE;
        inspectorToggle.animate().rotation(collapse?180f:0f).setInterpolator(StudioDesign.EASE_OUT).setDuration(StudioDesign.ANIMATION_NORMAL).start();
        inspectorToggle.setTooltipText(collapse?"展开属性面板":"收起属性面板");
        if(collapse)inspectorView.animate().alpha(0f).translationX(dp(20)).setInterpolator(StudioDesign.EASE_OUT).setDuration(StudioDesign.ANIMATION_FAST).withEndAction(()->{inspectorView.setVisibility(View.GONE);if(nudgeDockEnabled&&nudgeDock!=null)nudgeDock.setVisibility(View.VISIBLE);}).start();
        else{if(nudgeDock!=null)nudgeDock.setVisibility(View.GONE);inspectorView.setVisibility(View.VISIBLE);inspectorView.setAlpha(0f);inspectorView.setTranslationX(dp(20));inspectorView.animate().alpha(1f).translationX(0f).setInterpolator(StudioDesign.EASE_OUT).setDuration(StudioDesign.ANIMATION_NORMAL).start();}
    }

    private void toggleTimeline(){
        if(isPaintingMode())return;
        if(timelineContainer==null||timelineContent==null)return;
        timelineCollapsed=!timelineCollapsed;
        LinearLayout.LayoutParams params=(LinearLayout.LayoutParams)timelineContainer.getLayoutParams();params.height=dp(timelineCollapsed?66:164);timelineContainer.setLayoutParams(params);
        timelineContent.setVisibility(timelineCollapsed?View.GONE:View.VISIBLE);if(collapsedTimelineControls!=null)collapsedTimelineControls.setVisibility(timelineCollapsed?View.VISIBLE:View.GONE);
        timelineToggle.animate().rotation(timelineCollapsed?180f:0f).setDuration(StudioDesign.ANIMATION_FAST).setInterpolator(StudioDesign.EASE_OUT).start();
        timelineToggle.setTooltipText(timelineCollapsed?"展开时间轨道":"收起时间轨道");
    }

    private boolean isPaintingMode(){return MODE_PAINTING.equals(projectMode);}

    private void applyProjectMode(String mode){
        projectMode=MODE_PAINTING.equals(mode)?MODE_PAINTING:MODE_ANIMATION;
        ProjectIO.setDefaultMode(projectMode);
        boolean animation=!isPaintingMode();
        stopPlayback();
        if(timelineContainer!=null)timelineContainer.setVisibility(animation?View.VISIBLE:View.GONE);
        if(playButton!=null)playButton.setVisibility(animation?View.VISIBLE:View.GONE);
        if(onionButton!=null)onionButton.setVisibility(animation?View.VISIBLE:View.GONE);
        if(previousFrameButton!=null)previousFrameButton.setVisibility(animation?View.VISIBLE:View.GONE);
        if(nextFrameButton!=null)nextFrameButton.setVisibility(animation?View.VISIBLE:View.GONE);
        if(newTrackButton!=null)newTrackButton.setVisibility(animation?View.VISIBLE:View.GONE);
        if(frameStatus!=null)frameStatus.setText(animation?"第 "+(canvasView.currentIndex()+1)+" / "+canvasView.frames().size()+" 帧":"绘画模式");
    }

    private View buildNudgeDock(){LinearLayout dock=new LinearLayout(this);dock.setOrientation(LinearLayout.VERTICAL);dock.setGravity(Gravity.CENTER);dock.setPadding(dp(12),dp(14),dp(12),dp(14));dock.setBackground(StudioDesign.shape(this,StudioDesign.SURFACE_1,0,StudioDesign.BORDER,1));TextView title=text("随缩放动态微调（长按连续）",12,MUTED);title.setGravity(Gravity.CENTER);dock.addView(title,new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,dp(36)));GridLayout grid=new GridLayout(this);grid.setColumnCount(3);StudioIconDrawable.Icon[] icons={null,StudioIconDrawable.Icon.UP,null,StudioIconDrawable.Icon.LEFT,null,StudioIconDrawable.Icon.RIGHT,null,StudioIconDrawable.Icon.DOWN,null};float[][] moves={{0,0},{0,-1},{0,0},{-1,0},{0,0},{1,0},{0,0},{0,1},{0,0}};for(int i=0;i<9;i++){if(icons[i]==null){Space space=new Space(this);grid.addView(space,new ViewGroup.LayoutParams(dp(48),dp(52)));continue;}final int at=i;Button button=iconButton(icons[i],"微调");bindNudgeButton(button,moves[at][0],moves[at][1]);grid.addView(button,new ViewGroup.LayoutParams(dp(48),dp(52)));}dock.addView(grid,new LinearLayout.LayoutParams(dp(144),dp(156)));return dock;}

    private void bindNudgeButton(Button button,float dx,float dy){button.setOnClickListener(v->{if(nudgeRepeating)return;float step=canvasView.zoomAwareNudgeStep();if(canvasView.nudgeActive(dx*step,dy*step)){refreshCurrentThumbnail();scheduleAutosave();}else toast("请先选中可移动的文字、形状、选区、插图或路径");});button.setOnLongClickListener(v->{float step=canvasView.zoomAwareNudgeStep();nudgeRepeatX=dx*step;nudgeRepeatY=dy*step;nudgeRepeating=true;nudgeRepeatHandler.removeCallbacks(nudgeRepeatStep);nudgeRepeatHandler.post(nudgeRepeatStep);return true;});button.setOnTouchListener((v,e)->{if((e.getActionMasked()==MotionEvent.ACTION_UP||e.getActionMasked()==MotionEvent.ACTION_CANCEL)&&nudgeRepeating){nudgeRepeating=false;nudgeRepeatHandler.removeCallbacks(nudgeRepeatStep);refreshCurrentThumbnail();scheduleAutosave();return true;}return false;});}

    private View buildCollapsedTimelineControls(){LinearLayout row=new LinearLayout(this);row.setGravity(Gravity.CENTER);row.setPadding(dp(4),dp(4),dp(4),dp(4));row.setBackground(StudioDesign.shape(this,StudioDesign.SURFACE_2,StudioDesign.RADIUS_CONTROL,StudioDesign.BORDER_STRONG,1));Button previous=toolbarButton("上一帧",StudioIconDrawable.Icon.LEFT,StudioDesign.ButtonKind.SECONDARY),next=toolbarButton("下一帧",StudioIconDrawable.Icon.RIGHT,StudioDesign.ButtonKind.SECONDARY);previous.setTextSize(13);next.setTextSize(13);previous.setPadding(dp(10),0,dp(10),0);next.setPadding(dp(10),0,dp(10),0);previous.setOnClickListener(v->moveFrameAndShow(-1));next.setOnClickListener(v->moveFrameAndShow(1));row.addView(previous,new LinearLayout.LayoutParams(dp(104),dp(50)));LinearLayout.LayoutParams nextParams=new LinearLayout.LayoutParams(dp(104),dp(50));nextParams.setMargins(dp(4),0,0,0);row.addView(next,nextParams);return row;}

    private View buildProgressPanel() {
        progressPanel = new LinearLayout(this); progressPanel.setOrientation(LinearLayout.HORIZONTAL);progressPanel.setGravity(Gravity.CENTER_VERTICAL);
        progressPanel.setPadding(dp(16),0,dp(16),0);progressPanel.setBackground(StudioDesign.shape(this,StudioDesign.SURFACE_1,0,StudioDesign.BORDER,1));
        importProgressLabel = text("正在处理…", 12, TEXT); progressPanel.addView(importProgressLabel,new LinearLayout.LayoutParams(0,dp(32),1f));
        importProgress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        importProgress.setMax(100);importProgress.setProgressTintList(android.content.res.ColorStateList.valueOf(ACCENT));importProgress.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(StudioDesign.SURFACE_4));
        progressPanel.addView(importProgress, new LinearLayout.LayoutParams(dp(360), dp(4)));
        progressPanel.setVisibility(View.GONE); return progressPanel;
    }

    private void showImportProgress(String label, int value) {
        progressPanel.bringToFront();
        if(progressPanel.getVisibility()!=View.VISIBLE){progressPanel.setAlpha(0f);progressPanel.setTranslationY(-dp(6));progressPanel.setVisibility(View.VISIBLE);progressPanel.animate().alpha(1f).translationY(0f).setInterpolator(StudioDesign.EASE_OUT).setDuration(StudioDesign.ANIMATION_FAST).start();}
        importProgressLabel.setText(label);if(busyOverlayText!=null)busyOverlayText.setText(label); importProgress.setProgress(value,true);
    }

    private void updateImportProgress(String label, int value) {
        runOnUiThread(() -> showImportProgress(label + "  " + value + "%", value));
    }

    private void hideImportProgress() { if(progressPanel!=null&&progressPanel.getVisibility()==View.VISIBLE)progressPanel.animate().alpha(0f).translationY(-dp(5)).setInterpolator(StudioDesign.EASE_OUT).setDuration(StudioDesign.ANIMATION_FAST).withEndAction(()->progressPanel.setVisibility(View.GONE)).start(); }

    private View buildTopBar() {
        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(16), 0, dp(12), 0);
        bar.setBackground(StudioDesign.shape(this,StudioDesign.SURFACE_1,0,StudioDesign.BORDER,1));
        LinearLayout brand=new LinearLayout(this);brand.setOrientation(LinearLayout.VERTICAL);brand.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = text("帧绘动画", 16, TEXT);StudioDesign.styleSectionTitle(title);
        TextView product=text("FRAME STUDIO",9,StudioDesign.TEXT_TERTIARY);product.setLetterSpacing(.14f);
        brand.addView(title,new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,dp(24)));brand.addView(product,new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,dp(16)));
        bar.addView(brand, new LinearLayout.LayoutParams(dp(132), ViewGroup.LayoutParams.MATCH_PARENT));
        LinearLayout commands = new LinearLayout(this);
        commands.setGravity(Gravity.CENTER_VERTICAL);commands.setPadding(dp(4),0,dp(4),0);
        Button file = toolbarButton("文件",StudioIconDrawable.Icon.FILE,StudioDesign.ButtonKind.SECONDARY);
        file.setOnClickListener(this::showFileMenu);
        commands.addView(file);
        Button save=toolbarButton("保存",StudioIconDrawable.Icon.SAVE,StudioDesign.ButtonKind.PRIMARY);save.setOnClickListener(v->saveManagedProjectCommand());commands.addView(save);
        Button colorPanel=toolbarButton("调色面板",StudioIconDrawable.Icon.TOOLS,StudioDesign.ButtonKind.SECONDARY);colorPanel.setOnClickListener(v->showCameraRawPanel());commands.addView(colorPanel);
        commands.addView(toolbarDivider());
        addTopCommand(commands, "清空画面",StudioIconDrawable.Icon.DELETE, v -> { canvasView.clearCurrentLayer(); refreshCurrentThumbnail(); scheduleAutosave(); });
        addTopCommand(commands, "复制画面",StudioIconDrawable.Icon.COPY, v -> copyFrameToClipboard());
        addTopCommand(commands, "粘贴画面",StudioIconDrawable.Icon.IMPORT, v -> pasteFrameAfterCurrent());
        addTopCommand(commands, "最后绘制",StudioIconDrawable.Icon.LAST, v -> {
            if (canvasView.goToLastDrawnFrame()) { refreshTimeline(); canvasView.invalidate(); }
            else toast("还没有绘制记录");
        });
        addTopCommand(commands, "复位",StudioIconDrawable.Icon.RESET, v -> canvasView.resetTransform());
        commands.addView(toolbarDivider());
        playButton = toolbarButton("播放",StudioIconDrawable.Icon.PLAY,StudioDesign.ButtonKind.SECONDARY);
        playButton.setOnClickListener(v -> togglePlayback());
        commands.addView(playButton);
        undoButton=iconButton(StudioIconDrawable.Icon.UNDO,"撤销当前帧笔画");undoButton.setOnClickListener(v->strokeUndo());commands.addView(undoButton);
        redoButton=iconButton(StudioIconDrawable.Icon.REDO,"重做当前帧笔画");redoButton.setOnClickListener(v->strokeRedo());commands.addView(redoButton);updateHistoryButtons();
        commands.addView(toolbarDivider());
        fingerModeButton = toolbarButton("手绘开启",StudioIconDrawable.Icon.HAND,StudioDesign.ButtonKind.TERTIARY);fingerModeButton.setSelected(true);
        fingerModeButton.setOnClickListener(v -> {
            boolean allowed = !canvasView.isFingerDrawingAllowed(); canvasView.setAllowFingerDrawing(allowed);
            fingerModeButton.setText(allowed ? "手绘开启" : "手绘关闭");StudioDesign.styleButton(fingerModeButton,StudioDesign.ButtonKind.TERTIARY,allowed);
        });
        commands.addView(fingerModeButton);
        onionButton=toolbarButton("洋葱皮",StudioIconDrawable.Icon.ONION,StudioDesign.ButtonKind.TERTIARY);onionButton.setSelected(canvasView.isOnionSkin());onionButton.setOnClickListener(v->showOnionSettings());commands.addView(onionButton);
        Button nudgeToggle=toolbarButton("微调",StudioIconDrawable.Icon.TOOLS,StudioDesign.ButtonKind.TERTIARY);nudgeToggle.setOnClickListener(v->{nudgeDockEnabled=!nudgeDockEnabled;StudioDesign.styleButton(nudgeToggle,StudioDesign.ButtonKind.TERTIARY,nudgeDockEnabled);if(nudgeDock!=null)nudgeDock.setVisibility(nudgeDockEnabled&&inspectorView!=null&&inspectorView.getVisibility()!=View.VISIBLE?View.VISIBLE:View.GONE);toast(nudgeDockEnabled?"微调面板已开启，收起右侧工具后显示":"微调面板已关闭");});commands.addView(nudgeToggle);
        addTopCommand(commands, "画笔设计",StudioIconDrawable.Icon.DESIGN, v -> showBrushDesignMenu());
        HorizontalScrollView commandScroll = new HorizontalScrollView(this); commandScroll.setHorizontalScrollBarEnabled(false); commandScroll.addView(commands);
        bar.addView(commandScroll, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
        frameStatus = text("第 1 / 1 帧", 12, MUTED);frameStatus.setPadding(dp(12),0,dp(12),0);
        frameStatus.setGravity(Gravity.CENTER);frameStatus.setSingleLine(true);frameStatus.setEllipsize(android.text.TextUtils.TruncateAt.END);
        frameStatus.setBackground(StudioDesign.shape(this,StudioDesign.SURFACE_2,StudioDesign.RADIUS_CONTROL,StudioDesign.BORDER,1));
        LinearLayout.LayoutParams statusParams=new LinearLayout.LayoutParams(dp(220),dp(36));statusParams.setMargins(dp(8),0,0,0);bar.addView(frameStatus,statusParams);
        return bar;
    }

    private void showFileMenu(View anchor) {
        PopupMenu menu = new PopupMenu(this, anchor);
        menu.getMenu().add(0, 1, 0, "新建项目");
        menu.getMenu().add(0, 2, 1, "项目库");
        menu.getMenu().add(0, 3, 2, "导出工程副本");
        menu.getMenu().add(0, 4, 3, "导入 GIF 素材");
        menu.getMenu().add(0, 5, 4, "导入视频素材");
        menu.getMenu().add(0, 6, 5, "导入画笔（.myb / PNG）");
        menu.getMenu().add(0, 7, 6, "导出 GIF");
        menu.getMenu().add(0, 8, 7, "导出 MP4");
        menu.getMenu().add(0, 9, 8, "导出当前帧 PNG");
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
                case 9: openSaver("image/png", "帧绘当前帧_" + stamp() + ".png", REQUEST_EXPORT_CURRENT_PNG); return true;
                default: return false;
            }
        });
        menu.show();
    }

    private void showFilterMenu(){
        endFilterPreviewSession();String[] names={"色相","饱和度","明度","对比度","色彩平衡","曲线","渐变映射","高斯模糊","动感模糊","透视模糊","网格线稿","杂色","颗粒","锐化","晕影","反向","色散","查找边缘","亮度转透明度","发光"};
        LayerFilterEngine.Type[] types=LayerFilterEngine.Type.values();
        activateTool(FrameCanvasView.ToolMode.FILTER);ScrollView scroll=new ScrollView(this);LinearLayout panel=toolPanel("调色与效果 · 当前图层");scroll.addView(panel);panel.addView(text("基础调色以 0 为原图；效果强度以 0 为关闭。所有参数实时预览。",12,MUTED));for(int i=0;i<names.length;i++){final int at=i;Button choice=panelButton(names[i]);choice.setOnClickListener(v->{if(types[at]==LayerFilterEngine.Type.CURVES)showCurvePanel();else if(types[at]==LayerFilterEngine.Type.VIGNETTE)showVignettePanel();else showFilterParameters(names[at],types[at]);});panel.addView(choice);}showToolView(scroll);
    }

    private void showCameraRawPanel(){FrameLayer layer=canvasView.currentFrame().currentLayer();if(layer.locked){toast("当前图层已锁定");return;}CameraRawProDialog.show(this,layer.bitmap(),(amount,secondary,tertiary,curves)->{Bitmap source;try{source=layer.bitmap().copy(Bitmap.Config.ARGB_8888,false);}catch(Throwable error){toast("无法读取当前图层："+safeMessage(error));return;}setBusy(true,"正在应用调色面板…");new Thread(()->{Bitmap result=null;try{result=CameraRawProDialog.render(source,amount,secondary,tertiary,curves);Bitmap ready=result;runOnUiThread(()->{try{if(canvasView.applyFilteredLayer(ready)){refreshCurrentThumbnail();refreshCurrentLayerThumbnail();scheduleAutosave();toast("调色已应用到当前图层");}else toast("调色应用失败");}finally{ready.recycle();setBusy(false,null);}});}catch(Throwable error){if(result!=null&&!result.isRecycled())result.recycle();runOnUiThread(()->{setBusy(false,null);toast("调色处理失败："+safeMessage(error));});}finally{source.recycle();}},"camera-raw-apply").start();});}

    private void showFilterParameters(String name,LayerFilterEngine.Type type){
        activateTool(FrameCanvasView.ToolMode.FILTER);beginFilterPreviewSession();boolean signed=isSignedAdjustment(type);boolean secondaryRelevant=type==LayerFilterEngine.Type.COLOR_BALANCE||type==LayerFilterEngine.Type.MOTION_BLUR||type==LayerFilterEngine.Type.GLOW;ScrollView scroll=new ScrollView(this);LinearLayout panel=toolPanel("调色 · "+name);scroll.addView(panel);TextView amountLabel=text("",13,TEXT),secondaryLabel=text("",13,MUTED);SeekBar amount=new SeekBar(this),secondary=new SeekBar(this);amount.setMax(filterAmountMax(type));amount.setProgress(filterAmountNeutral(type));secondary.setMax(filterSecondaryMax(type));secondary.setProgress(filterSecondaryNeutral(type));StudioDesign.styleSeekBar(amount);StudioDesign.styleSeekBar(secondary);Runnable update=()->{float a=amount.getProgress()/(float)amount.getMax(),b=secondary.getProgress()/(float)secondary.getMax();amountLabel.setText(filterAmountLabel(name,type,amount.getProgress()));secondaryLabel.setText(type==LayerFilterEngine.Type.COLOR_BALANCE?"绿 ↔ 洋红  "+formatSigned(secondary.getProgress()-100):type==LayerFilterEngine.Type.MOTION_BLUR?"方向  "+secondary.getProgress()+"°":"半径  "+secondary.getProgress()+" px");requestFilterPreview(type,a,b);};SeekBar.OnSeekBarChangeListener listener=new SeekBar.OnSeekBarChangeListener(){public void onStartTrackingTouch(SeekBar b){}public void onStopTrackingTouch(SeekBar b){}public void onProgressChanged(SeekBar b,int p,boolean u){update.run();}};amount.setOnSeekBarChangeListener(listener);secondary.setOnSeekBarChangeListener(listener);panel.addView(amountLabel);panel.addView(amount,new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,dp(42)));if(secondaryRelevant){panel.addView(secondaryLabel);panel.addView(secondary,new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,dp(42)));}Button reset=panelButton("复原为 0");reset.setOnClickListener(v->{amount.setProgress(filterAmountNeutral(type));secondary.setProgress(filterSecondaryNeutral(type));update.run();});panel.addView(reset);panel.addView(text("范围已按常用修图软件的保守工作区间标定；0 表示原图。",12,MUTED));Button apply=toolbarButton("应用调整",StudioIconDrawable.Icon.TOOLS,StudioDesign.ButtonKind.PRIMARY);apply.setOnClickListener(v->{float a=amount.getProgress()/(float)amount.getMax(),b=secondary.getProgress()/(float)secondary.getMax();endFilterPreviewSession();applyLayerFilter(type,a,b,name);});LinearLayout.LayoutParams ap=new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,dp(44));ap.setMargins(0,dp(12),0,dp(6));panel.addView(apply,ap);Button back=panelButton("返回调色列表");back.setOnClickListener(v->showFilterMenu());panel.addView(back);showToolView(scroll);update.run();
    }
    private static String formatSigned(int value){return (value>0?"+":"")+value;}
    private static boolean isSignedAdjustment(LayerFilterEngine.Type type){return type==LayerFilterEngine.Type.HUE||type==LayerFilterEngine.Type.SATURATION||type==LayerFilterEngine.Type.BRIGHTNESS||type==LayerFilterEngine.Type.CONTRAST||type==LayerFilterEngine.Type.COLOR_BALANCE;}
    private static int filterAmountMax(LayerFilterEngine.Type type){if(isSignedAdjustment(type))return 200;switch(type){case GAUSSIAN_BLUR:return 12;case MOTION_BLUR:return 18;case PERSPECTIVE_BLUR:return 14;case DISPERSION:return 8;default:return 100;}}
    private static int filterAmountNeutral(LayerFilterEngine.Type type){return isSignedAdjustment(type)?100:0;}
    private static int filterSecondaryMax(LayerFilterEngine.Type type){if(type==LayerFilterEngine.Type.COLOR_BALANCE)return 200;if(type==LayerFilterEngine.Type.MOTION_BLUR)return 360;if(type==LayerFilterEngine.Type.GLOW)return 14;return 100;}
    private static int filterSecondaryNeutral(LayerFilterEngine.Type type){return type==LayerFilterEngine.Type.COLOR_BALANCE?100:0;}
    private static String filterAmountLabel(String name,LayerFilterEngine.Type type,int progress){if(type==LayerFilterEngine.Type.HUE)return "色相  "+Math.round((progress-100)*1.8f)+"°";if(isSignedAdjustment(type))return name+"  "+formatSigned(progress-100);if(type==LayerFilterEngine.Type.GAUSSIAN_BLUR||type==LayerFilterEngine.Type.MOTION_BLUR||type==LayerFilterEngine.Type.PERSPECTIVE_BLUR)return name+"  "+progress+" px";if(type==LayerFilterEngine.Type.DISPERSION)return name+"  "+progress+" px";return name+"  "+progress;}

    private void showVignettePanel(){activateTool(FrameCanvasView.ToolMode.FILTER);beginFilterPreviewSession();ScrollView scroll=new ScrollView(this);LinearLayout panel=toolPanel("调色 · 晕影");scroll.addView(panel);panel.addView(text("使用类似 Camera Raw 的数量、中点和羽化控制；负值压暗边缘，正值提亮边缘。",12,MUTED));TextView amountLabel=text("数量  0",13,TEXT),midpointLabel=text("中点  50",13,MUTED),featherLabel=text("羽化  70",13,MUTED);SeekBar amount=new SeekBar(this),midpoint=new SeekBar(this),feather=new SeekBar(this);amount.setMax(200);amount.setProgress(100);midpoint.setMax(100);midpoint.setProgress(50);feather.setMax(100);feather.setProgress(70);StudioDesign.styleSeekBar(amount);StudioDesign.styleSeekBar(midpoint);StudioDesign.styleSeekBar(feather);Runnable update=()->{amountLabel.setText("数量  "+formatSigned(amount.getProgress()-100));midpointLabel.setText("中点  "+midpoint.getProgress());featherLabel.setText("羽化  "+feather.getProgress());requestFilterPreview(LayerFilterEngine.Type.VIGNETTE,amount.getProgress()/200f,midpoint.getProgress()/100f,feather.getProgress()/100f);};SeekBar.OnSeekBarChangeListener listener=new SeekBar.OnSeekBarChangeListener(){public void onStartTrackingTouch(SeekBar b){}public void onStopTrackingTouch(SeekBar b){}public void onProgressChanged(SeekBar b,int p,boolean u){update.run();}};amount.setOnSeekBarChangeListener(listener);midpoint.setOnSeekBarChangeListener(listener);feather.setOnSeekBarChangeListener(listener);panel.addView(amountLabel);panel.addView(amount,new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,dp(42)));panel.addView(midpointLabel);panel.addView(midpoint,new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,dp(42)));panel.addView(featherLabel);panel.addView(feather,new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,dp(42)));Button reset=panelButton("复原为 0");reset.setOnClickListener(v->{amount.setProgress(100);midpoint.setProgress(50);feather.setProgress(70);update.run();});panel.addView(reset);Button apply=toolbarButton("应用晕影",StudioIconDrawable.Icon.TOOLS,StudioDesign.ButtonKind.PRIMARY);apply.setOnClickListener(v->{float a=amount.getProgress()/200f,b=midpoint.getProgress()/100f,c=feather.getProgress()/100f;endFilterPreviewSession();applyLayerFilter(LayerFilterEngine.Type.VIGNETTE,a,b,c,"晕影");});panel.addView(apply,new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,dp(44)));Button back=panelButton("返回调色列表");back.setOnClickListener(v->showFilterMenu());panel.addView(back);showToolView(scroll);update.run();}

    private void showCurvePanel(){activateTool(FrameCanvasView.ToolMode.FILTER);beginFilterPreviewSession();ScrollView scroll=new ScrollView(this);LinearLayout panel=toolPanel("曲线 · 明度与 RGB");scroll.addView(panel);panel.addView(text("点击网格新增锚点，拖动锚点塑造曲线。主曲线控制整体明度，R/G/B 分别控制颜色通道。",12,MUTED));CurveEditorView editor=new CurveEditorView(this);panel.addView(editor,new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,dp(250)));LinearLayout channels=new LinearLayout(this);String[] labels={"明度","红 R","绿 G","蓝 B"};Button[] buttons=new Button[4];for(int i=0;i<4;i++){final int channel=i;buttons[i]=panelButton(labels[i]);buttons[i].setOnClickListener(v->{editor.setChannel(channel);for(int j=0;j<4;j++)styleChoiceButton(buttons[j],j==channel);});channels.addView(buttons[i],new LinearLayout.LayoutParams(0,dp(42),1));}styleChoiceButton(buttons[0],true);panel.addView(channels);editor.setListener(this::requestCurvePreview);Button deleteAnchor=panelButton("删除当前锚点");deleteAnchor.setOnClickListener(v->{if(!editor.deleteSelected())toast("请先选择一个中间锚点");});panel.addView(deleteAnchor);Button resetChannel=panelButton("复原当前通道");resetChannel.setOnClickListener(v->editor.resetCurrent());panel.addView(resetChannel);Button resetAll=panelButton("复原全部曲线");resetAll.setOnClickListener(v->editor.resetAll());panel.addView(resetAll);Button apply=toolbarButton("应用曲线",StudioIconDrawable.Icon.TOOLS,StudioDesign.ButtonKind.PRIMARY);apply.setOnClickListener(v->{int[][] curves=editor.snapshot();endFilterPreviewSession();applyCurveFilter(curves);});panel.addView(apply,new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,dp(44)));Button back=panelButton("返回调色列表");back.setOnClickListener(v->showFilterMenu());panel.addView(back);showToolView(scroll);requestCurvePreview(editor.snapshot());}

    private void beginFilterPreviewSession(){endFilterPreviewSession();FrameLayer layer=canvasView.currentFrame().currentLayer();Bitmap source=layer.bitmap();int displayed=Math.max(canvasView.getWidth(),canvasView.getHeight()),max=Math.max(720,Math.min(1080,displayed));float scale=Math.min(1f,max/(float)Math.max(source.getWidth(),source.getHeight()));int w=Math.max(1,Math.round(source.getWidth()*scale)),h=Math.max(1,Math.round(source.getHeight()*scale));filterPreviewBase=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);new Canvas(filterPreviewBase).drawBitmap(source,null,new android.graphics.Rect(0,0,w,h),new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG|Paint.DITHER_FLAG));}
    private void requestFilterPreview(LayerFilterEngine.Type type,float amount,float secondary){requestFilterPreview(type,amount,secondary,.7f);}
    private void requestFilterPreview(LayerFilterEngine.Type type,float amount,float secondary,float tertiary){filterPreviewGeneration++;pendingCurvePreview=null;if(LayerFilterEngine.supportsRealtimeMatrix(type)){pendingFilterPreviewType=null;canvasView.setLayerFilterPreview(type,amount,secondary);return;}pendingFilterPreviewType=type;pendingFilterAmount=amount;pendingFilterSecondary=secondary;pendingFilterTertiary=tertiary;scheduleFilterPreviewTick(0);}
    private void requestCurvePreview(int[][] curves){filterPreviewGeneration++;pendingFilterPreviewType=null;pendingCurvePreview=curves;scheduleFilterPreviewTick(0);}
    private void scheduleFilterPreviewTick(long delay){if(filterPreviewTickScheduled)return;filterPreviewTickScheduled=true;filterPreviewHandler.postDelayed(this::runFilterPreviewTick,delay);}
    private void runFilterPreviewTick(){filterPreviewTickScheduled=false;if(filterPreviewWorkerBusy)return;Bitmap base=filterPreviewBase;if(base==null||base.isRecycled())return;LayerFilterEngine.Type type=pendingFilterPreviewType;int[][] curves=pendingCurvePreview;if(type==null&&curves==null)return;int generation=filterPreviewGeneration;float amount=pendingFilterAmount,secondary=pendingFilterSecondary,tertiary=pendingFilterTertiary;Bitmap input=base.copy(Bitmap.Config.ARGB_8888,false);filterPreviewWorkerBusy=true;filterPreviewExecutor.execute(()->{Bitmap preview=null;try{preview=curves!=null?LayerFilterEngine.applyCurves(input,curves):LayerFilterEngine.apply(input,type,amount,secondary,tertiary);}catch(Throwable ignored){}finally{input.recycle();Bitmap ready=preview;runOnUiThread(()->{filterPreviewWorkerBusy=false;if(ready!=null){if(generation==filterPreviewGeneration)canvasView.setLayerBitmapFilterPreview(ready);else ready.recycle();}if(generation!=filterPreviewGeneration)scheduleFilterPreviewTick(0);});}});}
    private void endFilterPreviewSession(){filterPreviewGeneration++;filterPreviewHandler.removeCallbacksAndMessages(null);filterPreviewTickScheduled=false;pendingFilterPreviewType=null;pendingCurvePreview=null;if(canvasView!=null)canvasView.clearLayerFilterPreview();if(filterPreviewBase!=null&&!filterPreviewBase.isRecycled())filterPreviewBase.recycle();filterPreviewBase=null;}

    private void applyLayerFilter(LayerFilterEngine.Type type,float amount,float secondary,String name){FrameLayer layer=canvasView.currentFrame().currentLayer();if(layer.locked){toast("当前图层已锁定");return;}Bitmap source;try{source=layer.bitmap().copy(Bitmap.Config.ARGB_8888,false);}catch(Throwable e){toast("无法读取当前图层："+safeMessage(e));return;}setBusy(true,"正在应用“"+name+"”…");new Thread(()->{Bitmap filtered=null;try{filtered=LayerFilterEngine.apply(source,type,amount,secondary);Bitmap ready=filtered;runOnUiThread(()->{try{if(canvasView.applyFilteredLayer(ready)){refreshCurrentThumbnail();refreshCurrentLayerThumbnail();scheduleAutosave();toast("已应用“"+name+"”");}else toast("滤镜应用失败");}finally{ready.recycle();setBusy(false,null);}});}catch(Throwable e){if(filtered!=null&&!filtered.isRecycled())filtered.recycle();runOnUiThread(()->{setBusy(false,null);toast("滤镜处理失败："+safeMessage(e));});}finally{source.recycle();}},"layer-filter").start();}
    private void applyLayerFilter(LayerFilterEngine.Type type,float amount,float secondary,float tertiary,String name){FrameLayer layer=canvasView.currentFrame().currentLayer();if(layer.locked){toast("当前图层已锁定");return;}Bitmap source;try{source=layer.bitmap().copy(Bitmap.Config.ARGB_8888,false);}catch(Throwable e){toast("无法读取当前图层："+safeMessage(e));return;}setBusy(true,"正在应用“"+name+"”…");new Thread(()->{Bitmap filtered=null;try{filtered=LayerFilterEngine.apply(source,type,amount,secondary,tertiary);Bitmap ready=filtered;runOnUiThread(()->{try{if(canvasView.applyFilteredLayer(ready)){refreshCurrentThumbnail();refreshCurrentLayerThumbnail();scheduleAutosave();toast("已应用“"+name+"”");}else toast("滤镜应用失败");}finally{ready.recycle();setBusy(false,null);}});}catch(Throwable e){if(filtered!=null&&!filtered.isRecycled())filtered.recycle();runOnUiThread(()->{setBusy(false,null);toast("滤镜处理失败："+safeMessage(e));});}finally{source.recycle();}},"layer-filter").start();}
    private void applyCurveFilter(int[][] curves){FrameLayer layer=canvasView.currentFrame().currentLayer();if(layer.locked){toast("当前图层已锁定");return;}Bitmap source=layer.bitmap().copy(Bitmap.Config.ARGB_8888,false);setBusy(true,"正在应用曲线…");new Thread(()->{Bitmap filtered=null;try{filtered=LayerFilterEngine.applyCurves(source,curves);Bitmap ready=filtered;runOnUiThread(()->{try{if(canvasView.applyFilteredLayer(ready)){refreshCurrentThumbnail();refreshCurrentLayerThumbnail();scheduleAutosave();toast("已应用曲线");}}finally{ready.recycle();setBusy(false,null);}});}catch(Throwable error){if(filtered!=null&&!filtered.isRecycled())filtered.recycle();runOnUiThread(()->{setBusy(false,null);toast("曲线处理失败："+safeMessage(error));});}finally{source.recycle();}},"curve-filter").start();}

    private void addTopCommand(LinearLayout parent, String label,StudioIconDrawable.Icon icon, View.OnClickListener listener) {
        Button button = toolbarButton(label,icon,StudioDesign.ButtonKind.TERTIARY);
        button.setOnClickListener(listener);
        parent.addView(button);
    }

    private void showOnionSettings() {
        LinearLayout panel = new LinearLayout(this); panel.setOrientation(LinearLayout.VERTICAL); panel.setPadding(dp(StudioDesign.SPACE_2), dp(StudioDesign.SPACE_1), dp(StudioDesign.SPACE_2), dp(StudioDesign.SPACE_2));
        ToggleButton enabled = toggleControl("洋葱皮：关闭","洋葱皮：开启",canvasView.isOnionSkin()); enabled.setOnCheckedChangeListener((b, checked) -> {canvasView.setOnionSkin(checked);if(onionButton!=null)StudioDesign.styleButton(onionButton,StudioDesign.ButtonKind.TERTIARY,checked);}); panel.addView(enabled,new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,dp(StudioDesign.HEIGHT_LARGE)));
        int[] count={Math.max(canvasView.onionPrevious(),canvasView.onionNext())};String[] directions={"双帧","仅显示前帧","仅显示后帧"};Spinner direction=styledSpinner(directions);int selected=canvasView.onionPrevious()>0&&canvasView.onionNext()==0?1:canvasView.onionNext()>0&&canvasView.onionPrevious()==0?2:0;direction.setSelection(selected);direction.setOnItemSelectedListener(new SimpleItemSelectedListener(p->{int n=count[0];canvasView.setOnionRange(p==2?0:n,p==1?0:n);}));panel.addView(text("显示方向",12,MUTED));panel.addView(direction,new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,dp(44)));
        addSlider(panel, "洋葱帧数", 5, count[0], p -> {count[0]=p;int d=direction.getSelectedItemPosition();canvasView.setOnionRange(d==2?0:p,d==1?0:p);}, p -> p + " 帧");
        addSlider(panel, "洋葱皮透明度", 100, Math.round(canvasView.onionAlpha()/2.55f), p -> canvasView.setOnionAlpha(Math.round(p * 2.55f)), p -> p + "%");
        addSlider(panel, "参考图透明度", 255, canvasView.referenceAlpha(), canvasView::setReferenceAlpha, String::valueOf);
        addSlider(panel, "默认帧率", 59, Math.max(0, fps - 1), p -> fps = p + 1, p -> (p + 1) + " FPS");
        new AlertDialog.Builder(this).setTitle("洋葱皮与动画设置").setView(panel).setPositiveButton("完成",(d,w)->{saveCurrentProjectUiState();scheduleAutosave();}).show();
    }

    private View buildToolRail() {
        LinearLayout rail = new LinearLayout(this);
        rail.setOrientation(LinearLayout.VERTICAL);
        rail.setGravity(Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        rail.setPadding(dp(8), dp(8), dp(8), dp(8));
        rail.setBackground(StudioDesign.shape(this,StudioDesign.SURFACE_1,0,StudioDesign.BORDER,1));
        toolBrushButton = railButton("画笔",StudioIconDrawable.Icon.BRUSH);
        toolBrushButton.setOnClickListener(v -> {
            canvasView.setToolMode(FrameCanvasView.ToolMode.BRUSH);
            canvasView.selectDrawingBrush();
            rebuildBrushInspector(); updateToolSelection(); showInspectorPage(0);
        });
        toolEraserButton = railButton("橡皮",StudioIconDrawable.Icon.ERASER);
        toolEraserButton.setOnClickListener(v -> {
            canvasView.setToolMode(FrameCanvasView.ToolMode.BRUSH);
            canvasView.selectEraserBrush();
            rebuildBrushInspector(); updateToolSelection(); showInspectorPage(0);
        });
        toolPickerButton = railButton("吸管",StudioIconDrawable.Icon.PICKER);
        toolPickerButton.setOnClickListener(v -> {
            canvasView.setToolMode(FrameCanvasView.ToolMode.EYEDROPPER);
            updateToolSelection(); showInspectorPage(1);
        });
        toolFillButton = railButton("填充",StudioIconDrawable.Icon.FILL); toolFillButton.setOnClickListener(v -> showFillPanel());
        toolShapeButton = railButton("形状",StudioIconDrawable.Icon.SHAPE); toolShapeButton.setOnClickListener(v -> showShapePanel());
        toolSelectButton = railButton("选区",StudioIconDrawable.Icon.SELECT); toolSelectButton.setOnClickListener(v -> showSelectionPanel());
        toolSubjectButton = railButton("主体选区",StudioIconDrawable.Icon.SELECT); toolSubjectButton.setOnClickListener(v -> showSubjectSelectionPanel());
        toolTextButton = railButton("文字",StudioIconDrawable.Icon.TEXT); toolTextButton.setOnClickListener(v -> showTextPanel());
        toolGuideButton = railButton("辅助线",StudioIconDrawable.Icon.GRID); toolGuideButton.setOnClickListener(v -> showGridPanel());
        toolPenButton = railButton("钢笔",StudioIconDrawable.Icon.PEN); toolPenButton.setOnClickListener(v -> showPenPanel());
        toolSmoothButton = railButton("平滑",StudioIconDrawable.Icon.SMOOTH); toolSmoothButton.setOnClickListener(v -> showSmoothingPanel());
        toolImageButton = railButton("插图",StudioIconDrawable.Icon.IMAGE); toolImageButton.setOnClickListener(v -> openImagePicker());
        toolFilterButton = railButton("滤镜",StudioIconDrawable.Icon.TOOLS);toolFilterButton.setOnClickListener(v->showFilterMenu());
        rail.addView(toolBrushButton); rail.addView(toolEraserButton); rail.addView(toolPickerButton);
        rail.addView(toolFillButton); rail.addView(toolShapeButton); rail.addView(toolSelectButton);rail.addView(toolSubjectButton);
        rail.addView(toolTextButton); rail.addView(toolPenButton); rail.addView(toolGuideButton); rail.addView(toolSmoothButton); rail.addView(toolImageButton);rail.addView(toolFilterButton);
        updateToolSelection();
        ScrollView scroll = new ScrollView(this); scroll.setFillViewport(true); scroll.setVerticalScrollBarEnabled(true);scroll.setScrollbarFadingEnabled(false);scroll.setScrollBarStyle(View.SCROLLBARS_INSIDE_OVERLAY);scroll.addView(rail); return scroll;
    }

    private Button railButton(String label,StudioIconDrawable.Icon icon) {
        Button button = new Button(this);
        button.setText(label);
        StudioDesign.styleButton(button,StudioDesign.ButtonKind.TERTIARY,false);
        button.setTextSize(10);button.setPadding(dp(2),dp(5),dp(2),dp(4));button.setCompoundDrawablePadding(dp(2));
        setButtonIcon(button,icon,StudioDesign.ButtonKind.TERTIARY,18,true);
        button.setTooltipText(label);button.setContentDescription(label);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(dp(56), dp(52));
        params.setMargins(0, 0, 0, dp(4));
        button.setLayoutParams(params);
        button.setOnTouchListener((v,e)->{ViewParent p=v.getParent();if(p!=null)p.requestDisallowInterceptTouchEvent(e.getActionMasked()!=MotionEvent.ACTION_UP&&e.getActionMasked()!=MotionEvent.ACTION_CANCEL);int action=e.getActionMasked();if(action==MotionEvent.ACTION_DOWN)v.animate().scaleX(.975f).scaleY(.975f).alpha(.86f).setInterpolator(StudioDesign.EASE_OUT).setDuration(StudioDesign.ANIMATION_FAST/2).start();else if(action==MotionEvent.ACTION_UP||action==MotionEvent.ACTION_CANCEL)v.animate().scaleX(1f).scaleY(1f).alpha(1f).setInterpolator(StudioDesign.EASE_OUT).setDuration(StudioDesign.ANIMATION_NORMAL).start();return false;});
        return button;
    }

    private void updateToolSelection() {
        if (toolBrushButton == null) return;
        boolean picker = canvasView.toolMode() == FrameCanvasView.ToolMode.EYEDROPPER;
        boolean brushMode = canvasView.toolMode() == FrameCanvasView.ToolMode.BRUSH;
        boolean eraser = brushMode && canvasView.brush().type == BrushSettings.Type.ERASER;
        styleToolButton(toolBrushButton,brushMode&&!eraser);
        styleToolButton(toolEraserButton,eraser);
        styleToolButton(toolPickerButton,picker);
        setToolHighlight(toolFillButton, FrameCanvasView.ToolMode.FILL); setToolHighlight(toolShapeButton, FrameCanvasView.ToolMode.SHAPE);
        setToolHighlight(toolSelectButton, FrameCanvasView.ToolMode.SELECT);
        if(toolSubjectButton!=null)styleToolButton(toolSubjectButton,false);
        setToolHighlight(toolTextButton, FrameCanvasView.ToolMode.TEXT);
        setToolHighlight(toolImageButton, FrameCanvasView.ToolMode.IMAGE);
        setToolHighlight(toolFilterButton,FrameCanvasView.ToolMode.FILTER);
        if(toolGuideButton!=null)styleToolButton(toolGuideButton,canvasView.gridMode()!=FrameCanvasView.GridMode.NONE);
        setToolHighlight(toolPenButton, FrameCanvasView.ToolMode.PEN);
        if(toolSmoothButton!=null)styleToolButton(toolSmoothButton,canvasView.isSilkySmoothing());
    }

    private void activateTool(FrameCanvasView.ToolMode mode) { if(mode!=FrameCanvasView.ToolMode.FILTER)endFilterPreviewSession();canvasView.setToolMode(mode); updateToolSelection(); }
    private void setToolHighlight(Button button, FrameCanvasView.ToolMode mode) {
        if(button!=null)styleToolButton(button,canvasView.toolMode()==mode);
    }

    private void styleToolButton(Button button,boolean selected){StudioDesign.styleButton(button,StudioDesign.ButtonKind.TERTIARY,selected);button.setTextSize(10);button.setPadding(dp(2),dp(5),dp(2),dp(4));button.setCompoundDrawablePadding(dp(2));}

    private void showShapeMenu(View anchor) {
        PopupMenu menu = new PopupMenu(this, anchor);
        String[] names = {"直线", "矩形", "椭圆", "三角形", "箭头"};
        FrameCanvasView.ShapeType[] types = FrameCanvasView.ShapeType.values();
        for (int i = 0; i < names.length; i++) menu.getMenu().add(0,i,i,names[i]).setCheckable(true).setChecked(canvasView.shapeType()==types[i]);menu.getMenu().setGroupCheckable(0,true,true);
        menu.setOnMenuItemClickListener(item -> { canvasView.setShapeType(types[item.getItemId()]); activateTool(FrameCanvasView.ToolMode.SHAPE); return true; });
        menu.show();
    }

    private void showGridMenu(View anchor) {
        PopupMenu menu = new PopupMenu(this, anchor);
        String[] names = {"关闭辅助线", "小网格", "大网格", "三分构图"};
        FrameCanvasView.GridMode[] modes = FrameCanvasView.GridMode.values();
        for (int i = 0; i < names.length; i++) menu.getMenu().add(0,i,i,names[i]).setCheckable(true).setChecked(canvasView.gridMode()==modes[i]);menu.getMenu().setGroupCheckable(0,true,true);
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
        LinearLayout panel = new LinearLayout(this); panel.setOrientation(LinearLayout.VERTICAL); panel.setPadding(dp(16), dp(12), dp(16), dp(20));
        TextView heading = text(title, 15, TEXT);StudioDesign.styleSectionTitle(heading);panel.addView(heading,new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,dp(38)));return panel;
    }

    private void addToolChoice(LinearLayout panel, String label, View.OnClickListener action) {
        Button button = panelButton(label); button.setOnClickListener(action); panel.addView(button);
    }

    private void showSimpleToolPanel(String title, String hint) {
        LinearLayout panel = toolPanel(title); panel.addView(text(hint, 13, MUTED)); showToolView(panel);
    }

    private void showFillPanel() {
        activateTool(FrameCanvasView.ToolMode.FILL);
        ScrollView scroll=new ScrollView(this);LinearLayout panel = toolPanel("填充工具");scroll.addView(panel);panel.addView(text("填充颜色", 13, MUTED));
        ColorWheelView wheel = new ColorWheelView(this); wheel.setColor(canvasView.fillColor());
        TextView preview = text(String.format(Locale.US,"#%06X",canvasView.fillColor()&0xffffff),13,contrastColor(canvasView.fillColor())); preview.setGravity(Gravity.CENTER); preview.setBackground(makeRounded(canvasView.fillColor(),9));
        final GridLayout[] commonRef=new GridLayout[1],historyRef=new GridLayout[1];
        wheel.setListener((color, finished) -> { canvasView.setFillColor(color);updateColorPreview(preview,color);if(finished){markSelectedColor(commonRef[0],color);markSelectedColor(historyRef[0],color);} });
        panel.addView(wheel,new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,dp(158))); panel.addView(preview,new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,dp(42)));
        panel.addView(text("常用颜色",12,MUTED));int[] colors={Color.rgb(35,35,42),Color.WHITE,Color.rgb(235,75,75),Color.rgb(255,174,52),Color.rgb(255,223,65),Color.rgb(55,190,115),Color.rgb(60,145,245),Color.rgb(121,89,240),Color.rgb(232,87,175)};GridLayout swatches=new GridLayout(this);commonRef[0]=swatches;swatches.setColumnCount(5);
        for(int color:colors){Button b=miniButton("");b.setTag(color);b.setOnClickListener(v->{canvasView.setFillColor(color);wheel.setColor(color);updateColorPreview(preview,color);markSelectedColor(swatches,color);markSelectedColor(historyRef[0],Integer.MIN_VALUE);});GridLayout.LayoutParams lp=new GridLayout.LayoutParams();lp.width=dp(42);lp.height=dp(42);lp.setMargins(dp(3),dp(3),dp(3),dp(3));swatches.addView(b,lp);}markSelectedColor(swatches,canvasView.fillColor());panel.addView(swatches);
        panel.addView(text("最近绘画使用的颜色",12,MUTED));GridLayout history=new GridLayout(this);historyRef[0]=history;history.setColumnCount(5);for(int color:recentColors){Button b=miniButton("");b.setTag(color);b.setOnClickListener(v->{canvasView.setFillColor(color);wheel.setColor(color);updateColorPreview(preview,color);markSelectedColor(history,color);markSelectedColor(swatches,Integer.MIN_VALUE);});GridLayout.LayoutParams lp=new GridLayout.LayoutParams();lp.width=dp(42);lp.height=dp(42);lp.setMargins(dp(3),dp(3),dp(3),dp(3));history.addView(b,lp);}panel.addView(history);
        addSlider(panel,"填充透明度",100,Math.round(canvasView.fillOpacity()*100),p->canvasView.setFillOpacity(p/100f),p->p+"%"); panel.addView(text("点击闭合区域进行无缝填充",12,MUTED)); showToolView(scroll);
    }

    private void showTextPanel() {
        activateTool(FrameCanvasView.ToolMode.TEXT); ScrollView scroll=new ScrollView(this); LinearLayout panel=toolPanel("文字工具");scroll.addView(panel);
        panel.addView(text("文字颜色",13,MUTED));ColorWheelView wheel=new ColorWheelView(this);wheel.setColor(textColor);wheel.setListener((color,finished)->{textColor=color;applyTextSettings();});panel.addView(wheel,new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,dp(142)));
        String[] fontNames={"无衬线","衬线","等宽","手写"};Spinner fonts=styledSpinner(fontNames);for(int i=0;i<fontNames.length;i++)if(fontNames[i].equals(textFont))fonts.setSelection(i);fonts.setOnItemSelectedListener(new SimpleItemSelectedListener(p->{textFont=fontNames[p];applyTextSettings();}));panel.addView(fonts,new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,dp(44)));
        String[] styleNames={"常规","粗体","斜体","粗斜体"};Spinner styles=styledSpinner(styleNames);styles.setSelection(textStyle);styles.setOnItemSelectedListener(new SimpleItemSelectedListener(p->{textStyle=p;applyTextSettings();}));LinearLayout.LayoutParams styleParams=new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,dp(44));styleParams.setMargins(0,dp(8),0,0);panel.addView(styles,styleParams);
        addSlider(panel,"字号",495,Math.round(textSize)-5,p->{textSize=p+5f;applyTextSettings();},p->(p+5)+" px");addSlider(panel,"透明度",100,Math.round(textOpacity*100),p->{textOpacity=p/100f;applyTextSettings();},p->p+"%");
        addSlider(panel,"旋转角度",360,Math.round(textAngle)+180,p->{textAngle=p-180f;applyTextSettings();},p->(p-180)+"°");addSlider(panel,"字间距",100,Math.round(textLetterSpacing*100),p->{textLetterSpacing=p/100f;applyTextSettings();},p->p+"%");addSlider(panel,"行间距",100,Math.round((textLineSpacing-1f)*100),p->{textLineSpacing=1f+p/100f;applyTextSettings();},p->(100+p)+"%");
        Button deleteText=panelButton("删除当前文字");deleteText.setOnClickListener(v->{if(canvasView.deleteActiveText()){refreshCurrentThumbnail();scheduleAutosave();toast("文字已删除");}else toast("没有可删除的当前文字");});panel.addView(deleteText);
        panel.addView(text("点击画布输入文字；完成后可拖动控制框移动。",12,MUTED));showToolView(scroll);
    }

    private void applyTextSettings(){if(canvasView!=null)canvasView.updateActiveText(textFont,textSize,textAngle,textStyle,textColor,textOpacity,textLetterSpacing,textLineSpacing);}
    private void resetTextDefaults(){textColor=Color.rgb(35,35,42);textStyle=0;textSize=64f;textAngle=0f;textOpacity=1f;textLetterSpacing=0f;textLineSpacing=1.2f;textFont="无衬线";}

    private void showShapePanel() {
        ScrollView scroll=new ScrollView(this); LinearLayout panel = toolPanel("形状与独立参数"); scroll.addView(panel);
        String[] names={"直线","矩形","椭圆","三角形","箭头"}; FrameCanvasView.ShapeType[] types=FrameCanvasView.ShapeType.values();
        for(int i=0;i<types.length;i++){final FrameCanvasView.ShapeType type=types[i];Button choice=panelButton(names[i]);styleChoiceButton(choice,canvasView.shapeType()==type);choice.setOnClickListener(v->{canvasView.setShapeType(type);activateTool(FrameCanvasView.ToolMode.SHAPE);showShapePanel();});panel.addView(choice);}
        TextView shapeSection=text("当前形状参数",14,MUTED);shapeSection.setPadding(0,dp(12),0,dp(4));panel.addView(shapeSection); ColorWheelView wheel=new ColorWheelView(this);wheel.setColor(canvasView.shapeColor());wheel.setListener((color,finished)->canvasView.setShapeColor(color));panel.addView(wheel,new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,dp(142)));
        addSlider(panel,"线条粗细",200,Math.round(canvasView.shapeWidth())-1,p->canvasView.setShapeWidth(p+1),p->(p+1)+" px");
        addSlider(panel,"透明度",100,Math.round(canvasView.shapeOpacity()*100),p->canvasView.setShapeOpacity(p/100f),p->p+"%");
        if(canvasView.shapeType()!=FrameCanvasView.ShapeType.ARROW){ToggleButton dashed=toggleControl("线条：实线","线条：虚线",canvasView.shapeDashed());dashed.setOnCheckedChangeListener((b,checked)->canvasView.setShapeDashed(checked));panel.addView(dashed,new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,dp(44)));}
        if(canvasView.shapeType()==FrameCanvasView.ShapeType.RECTANGLE)addSlider(panel,"圆角半径",200,Math.round(canvasView.shapeCornerRadius()),canvasView::setCornerRadius,p->p+" px");
        if(canvasView.shapeType()==FrameCanvasView.ShapeType.ARROW){panel.addView(text("箭头样式",13,MUTED));String[] arrows={"单向箭头","双向箭头","实心箭头","连续箭头"};for(int i=0;i<arrows.length;i++){final int style=i;Button b=panelButton(arrows[i]);styleChoiceButton(b,canvasView.arrowStyle()==i);b.setOnClickListener(v->{canvasView.setArrowStyle(style);showShapePanel();});panel.addView(b);}}
        showToolView(scroll); activateTool(FrameCanvasView.ToolMode.SHAPE);
    }

    private void showGridPanel() {
        activateTool(FrameCanvasView.ToolMode.GUIDE);LinearLayout panel = toolPanel("辅助线实例"); String[] names = {"关闭辅助线", "小网格", "大网格", "三分构图"}; FrameCanvasView.GridMode[] modes = FrameCanvasView.GridMode.values();
        for (int i = 0; i < names.length; i++) { final int index = i;Button choice=panelButton(names[i]);styleChoiceButton(choice,canvasView.gridMode()==modes[i]);choice.setOnClickListener(v->{canvasView.setGridMode(modes[index]);showGridPanel();});panel.addView(choice); }
        panel.addView(text("当前选择："+names[canvasView.gridMode().ordinal()],13,MUTED));showToolView(panel);
    }

    private void showSelectionPanel() {
        ScrollView scroll=new ScrollView(this);LinearLayout panel = toolPanel("选区与变形");scroll.addView(panel);String[] selections = {"矩形选区", "椭圆选区", "套索选区"};
        ToggleButton allLayers=toggleControl("当前图层选区","全图层选区",canvasView.isSelectionAllLayers());allLayers.setOnCheckedChangeListener((b,v)->canvasView.setSelectionAllLayers(v));panel.addView(allLayers,new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,dp(44)));
        panel.addView(text("选区方式",13,MUTED));for (int i = 0; i < selections.length; i++) { final int index = i;Button choice=panelButton(selections[i]);styleChoiceButton(choice,canvasView.selectionType()==FrameCanvasView.SelectionType.values()[i]);choice.setOnClickListener(v->{canvasView.setSelectionType(FrameCanvasView.SelectionType.values()[index]);activateTool(FrameCanvasView.ToolMode.SELECT);showSelectionPanel();});panel.addView(choice); }
        panel.addView(text("变形方式", 13, MUTED)); String[] transforms = {"标准（等比例）", "自由（宽高独立）", "扭曲", "变形（16锚点）"};
        for (int i = 0; i < transforms.length; i++) { final int index = i;Button choice=panelButton(transforms[i]);styleChoiceButton(choice,canvasView.transformMode()==FrameCanvasView.TransformMode.values()[i]);choice.setOnClickListener(v->{canvasView.setTransformMode(FrameCanvasView.TransformMode.values()[index]);showSelectionPanel();});panel.addView(choice); }
        panel.addView(text("当前："+selections[canvasView.selectionType().ordinal()]+" / "+transforms[canvasView.transformMode().ordinal()],13,MUTED));
        addSelectionNudgeControls(panel);
        addSelectionClipboardActions(panel);
        showToolView(scroll); activateTool(FrameCanvasView.ToolMode.SELECT);
    }
    private void showSubjectSelectionPanel(){ScrollView scroll=new ScrollView(this);LinearLayout panel=toolPanel("主体选区");scroll.addView(panel);Button subject=toolbarButton("识别当前图层主体",StudioIconDrawable.Icon.SELECT,StudioDesign.ButtonKind.PRIMARY);subject.setOnClickListener(v->selectCurrentLayerSubject());panel.addView(subject,new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,dp(46)));panel.addView(text("离线 AI 仅分析当前帧的当前图层。识别完成后可复制，并粘贴到任意帧或图层。",12,MUTED));addSlider(panel,"识别阈值",50,subjectThreshold-25,p->subjectThreshold=p+25,p->(p+25)+"%");addSlider(panel,"边缘平滑",8,subjectSmoothing,p->subjectSmoothing=p,p->p+" px");addSlider(panel,"扩展 / 收缩",16,subjectExpand+8,p->subjectExpand=p-8,p->{int v=p-8;return (v>0?"+":"")+v+" px";});addSlider(panel,"杂点清理",10,subjectNoise,p->subjectNoise=p,p->p+"%");addSelectionNudgeControls(panel);addSelectionClipboardActions(panel);showToolView(scroll);activateTool(FrameCanvasView.ToolMode.SELECT);styleToolButton(toolSubjectButton,true);styleToolButton(toolSelectButton,false);}
    private void addSelectionClipboardActions(LinearLayout panel){addToolChoice(panel,"复制选区",v->{if(canvasView.copySelection())toast("选区已复制，可切换帧或图层后粘贴");else toast("请先创建选区");});addToolChoice(panel,"粘贴选区",v->{if(canvasView.pasteSelection()){refreshCurrentThumbnail();refreshCurrentLayerThumbnail();scheduleAutosave();toast("已粘贴到当前帧 / 当前图层");}else toast(canvasView.hasSelectionClipboard()?"当前图层已锁定":"剪贴板中没有选区");});addToolChoice(panel,"删除选区",v->{if(canvasView.deleteSelectionPixels()){refreshCurrentThumbnail();refreshCurrentLayerThumbnail();scheduleAutosave();}else toast("请先创建选区");});addToolChoice(panel,"重置当前变形",v->canvasView.resetSelectionTransform());}
    private void selectCurrentLayerSubject(){FrameLayer layer=canvasView.currentFrame().currentLayer();if(!layer.visible){toast("当前图层不可见");return;}Bitmap source;try{source=layer.bitmap().copy(Bitmap.Config.ARGB_8888,false);}catch(Throwable error){showSubjectSelectionFailure("FC-SUBJECT-001",error,0,0,"unknown");return;}final int sourceWidth=source.getWidth(),sourceHeight=source.getHeight(),threshold=subjectThreshold,smoothing=subjectSmoothing,expand=subjectExpand,noise=subjectNoise;final String sourceConfig=String.valueOf(source.getConfig());setBusy(true,"正在精细识别主体边缘…");subjectSelectionExecutor.execute(()->{try{if(subjectSelectionEngine==null)subjectSelectionEngine=new SubjectSelectionEngine(getApplicationContext());SubjectSelectionEngine.Mask mask=subjectSelectionEngine.segment(source,threshold/100f,smoothing,expand,noise);runOnUiThread(()->{setBusy(false,null);if(canvasView.setSubjectSelection(mask)){activateTool(FrameCanvasView.ToolMode.SELECT);showSubjectSelectionPanel();toast("主体选区已建立");}else showSubjectSelectionFailure("FC-SUBJECT-201",new IllegalStateException("模型已运行，但遮罩中没有可建立选区的主体区域"),sourceWidth,sourceHeight,sourceConfig);});}catch(Throwable error){String code=subjectFailureCode(error);runOnUiThread(()->{setBusy(false,null);showSubjectSelectionFailure(code,error,sourceWidth,sourceHeight,sourceConfig);});}finally{source.recycle();}});}

    private static String subjectFailureCode(Throwable error){for(Throwable cause=error;cause!=null;cause=cause.getCause()){if(cause instanceof OutOfMemoryError)return "FC-SUBJECT-101";if(cause instanceof java.util.concurrent.TimeoutException)return "FC-SUBJECT-303";String message=(cause.getClass().getName()+" "+String.valueOf(cause.getMessage())).toLowerCase(Locale.US);if(message.contains("download")||message.contains("module")||message.contains("model is not downloaded")||message.contains("模型尚未"))return "FC-SUBJECT-301";if(message.contains("google play")||message.contains("play services")||message.contains("dynamite"))return "FC-SUBJECT-302";if(message.contains("mask")||message.contains("buffer")||message.contains("遮罩"))return "FC-SUBJECT-304";}return "FC-SUBJECT-399";}
    private void showSubjectSelectionFailure(String code,Throwable error,int width,int height,String config){StringWriter trace=new StringWriter();error.printStackTrace(new PrintWriter(trace));String report="FrameCanvas 选取主体诊断报告\n"+"错误代码: "+code+"\n"+"时间: "+new SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS",Locale.US).format(new Date())+"\n"+"应用版本: "+appVersionForDiagnostic()+"\n"+"主体引擎: U2NetP ONNX Offline\n"+"Android: "+Build.VERSION.RELEASE+" / API "+Build.VERSION.SDK_INT+"\n"+"设备: "+Build.MANUFACTURER+" "+Build.MODEL+" ("+Build.DEVICE+")\n"+"ABI: "+Arrays.toString(Build.SUPPORTED_ABIS)+"\n"+"可用内存: "+(Runtime.getRuntime().freeMemory()/1024/1024)+" MB / "+(Runtime.getRuntime().maxMemory()/1024/1024)+" MB\n"+"输入图层: "+width+" x "+height+" / "+config+"\n"+"异常: "+error.getClass().getName()+": "+safeMessage(error)+"\n\n完整堆栈:\n"+trace;pendingSubjectDiagnostic=report;String internalPath=writeSubjectDiagnostic(report,code);String message="选取主体失败\n\n错误代码："+code+"\n原因："+safeMessage(error)+(internalPath==null?"":"\n\n诊断文件已生成：\n"+internalPath)+"\n\n请点击“复制错误信息”或“另存诊断文件”，然后发给我。";new AlertDialog.Builder(this).setTitle("选取主体诊断").setMessage(message).setNegativeButton("关闭",null).setNeutralButton("复制错误信息",(d,w)->{android.content.ClipboardManager clipboard=(android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE);clipboard.setPrimaryClip(android.content.ClipData.newPlainText("FrameCanvas subject diagnostic",report));toast("诊断信息已复制");}).setPositiveButton("另存诊断文件",(d,w)->openSaver("text/plain","FrameCanvas_选取主体诊断_"+stamp()+"_"+code+".txt",REQUEST_SAVE_SUBJECT_DIAGNOSTIC)).show();}
    private String appVersionForDiagnostic(){try{android.content.pm.PackageInfo info=getPackageManager().getPackageInfo(getPackageName(),0);long code=Build.VERSION.SDK_INT>=28?info.getLongVersionCode():info.versionCode;return info.versionName+" ("+code+")";}catch(Exception ignored){return "unknown";}}
    private String writeSubjectDiagnostic(String report,String code){try{File dir=new File(getExternalFilesDir(null),"diagnostics");if(!dir.exists()&&!dir.mkdirs())return null;File file=new File(dir,"subject_"+stamp()+"_"+code+".txt");try(OutputStream output=new FileOutputStream(file)){output.write(report.getBytes(StandardCharsets.UTF_8));}return file.getAbsolutePath();}catch(Throwable ignored){return null;}}

    private void showImageTransformPanel() {
        ScrollView scroll=new ScrollView(this);LinearLayout panel=toolPanel("插图变形");scroll.addView(panel);
        panel.addView(text("变形模式",13,MUTED));
        String[] transforms={"标准（等比例）","自由（宽高独立）","扭曲（8锚点）","变形（16锚点）"};
        for(int i=0;i<transforms.length;i++){
            final int index=i;Button choice=panelButton(transforms[i]);
            boolean selected=canvasView.transformMode()==FrameCanvasView.TransformMode.values()[i];
            styleChoiceButton(choice,selected);
            choice.setOnClickListener(v->{canvasView.setTransformMode(FrameCanvasView.TransformMode.values()[index]);activateTool(FrameCanvasView.ToolMode.IMAGE);showImageTransformPanel();});
            panel.addView(choice);
        }
        panel.addView(text("当前："+transforms[canvasView.transformMode().ordinal()],13,MUTED));
        addSelectionNudgeControls(panel);
        addToolChoice(panel,"删除当前插图",v->{if(canvasView.deleteSelectionPixels()){refreshCurrentThumbnail();scheduleAutosave();showSimpleToolPanel("插图","当前插图已删除");}});
        showToolView(scroll);activateTool(FrameCanvasView.ToolMode.IMAGE);
    }

    private void addSelectionNudgeControls(LinearLayout panel){panel.addView(text("位置微调（1 px）",12,MUTED));GridLayout grid=new GridLayout(this);grid.setColumnCount(4);String[] names={"↑","↓","←","→"};float[][] delta={{0,-1},{0,1},{-1,0},{1,0}};for(int i=0;i<4;i++){final int at=i;Button button=miniButton(names[i]);button.setOnClickListener(v->{if(canvasView.nudgeSelection(delta[at][0],delta[at][1])){refreshCurrentThumbnail();scheduleAutosave();}else toast("请先创建选区或插入图片");});GridLayout.LayoutParams p=new GridLayout.LayoutParams();p.width=dp(62);p.height=dp(36);p.setMargins(dp(2),dp(2),dp(2),dp(2));grid.addView(button,p);}panel.addView(grid);}

    private void showPenPanel() {
        ScrollView scroll=new ScrollView(this);LinearLayout panel=toolPanel("PS 钢笔工具");scroll.addView(panel);activateTool(FrameCanvasView.ToolMode.PEN);
        panel.addView(text("点击添加节点；拖动节点移动；长按节点切换直线/贝塞尔；蓝色手柄可调整曲线。",12,MUTED));
        ToggleButton fill=toggleControl("填充：关闭","填充：开启",canvasView.isPenFillEnabled());fill.setOnCheckedChangeListener((b,v)->canvasView.setPenFill(v));panel.addView(fill,new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,dp(44)));
        panel.addView(text("填充颜色",12,MUTED));ColorWheelView fillWheel=new ColorWheelView(this);fillWheel.setColor(canvasView.penFillColor());fillWheel.setListener((c,f)->canvasView.setPenFillColor(c));panel.addView(fillWheel,new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,dp(125)));addSlider(panel,"填充透明度",100,Math.round(canvasView.penFillOpacity()*100),p->canvasView.setPenFillOpacity(p/100f),p->p+"%");
        ToggleButton stroke=toggleControl("描边：关闭","描边：开启",canvasView.isPenStrokeEnabled());stroke.setOnCheckedChangeListener((b,v)->canvasView.setPenStroke(v));LinearLayout.LayoutParams strokeParams=new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,dp(44));strokeParams.setMargins(0,dp(12),0,0);panel.addView(stroke,strokeParams);
        panel.addView(text("描边颜色",12,MUTED));ColorWheelView strokeWheel=new ColorWheelView(this);strokeWheel.setColor(canvasView.penStrokeColor());strokeWheel.setListener((c,f)->canvasView.setPenStrokeColor(c));panel.addView(strokeWheel,new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,dp(125)));addSlider(panel,"描边透明度",100,Math.round(canvasView.penStrokeOpacity()*100),p->canvasView.setPenStrokeOpacity(p/100f),p->p+"%");addSlider(panel,"描边粗细",79,Math.max(0,Math.round(canvasView.penStrokeWidth())-1),p->canvasView.setPenStrokeWidth(p+1f),p->(p+1)+" px");
        String[] names={"实线","虚线","点线","终点箭头","双向箭头"};Spinner styles=styledSpinner(names);styles.setSelection(canvasView.penStrokeStyle());styles.setOnItemSelectedListener(new SimpleItemSelectedListener(canvasView::setPenStrokeStyle));panel.addView(styles,new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,dp(44)));
        addToolChoice(panel,"闭合路径",v->canvasView.setPenClosed(true));addToolChoice(panel,"打开路径",v->canvasView.setPenClosed(false));addToolChoice(panel,"全部转为平滑曲线",v->canvasView.smoothAllPenNodes());addToolChoice(panel,"撤销最后锚点",v->canvasView.undoPenAnchor());addToolChoice(panel,"删除选中锚点",v->canvasView.deleteSelectedPenAnchor());addToolChoice(panel,"完成并烘焙路径",v->canvasView.finishPenPath(false));addToolChoice(panel,"清除路径",v->canvasView.clearPenPath());showToolView(scroll);
    }

    private View buildInspector() {
        LinearLayout inspector = new LinearLayout(this);
        inspector.setOrientation(LinearLayout.VERTICAL);
        inspector.setBackground(StudioDesign.shape(this,StudioDesign.SURFACE_1,0,StudioDesign.BORDER,1));
        LinearLayout switcher = new LinearLayout(this); switcher.setPadding(dp(8), dp(8), dp(8), dp(6));
        toolsTabButton = miniButton("工具实例");layersTabButton = miniButton("图层");
        setButtonIcon(toolsTabButton,StudioIconDrawable.Icon.TOOLS,StudioDesign.ButtonKind.TERTIARY,17,false);setButtonIcon(layersTabButton,StudioIconDrawable.Icon.LAYERS,StudioDesign.ButtonKind.TERTIARY,17,false);
        switcher.addView(toolsTabButton, new LinearLayout.LayoutParams(0, dp(40), 1f));LinearLayout.LayoutParams layerTabParams=new LinearLayout.LayoutParams(0,dp(40),1f);layerTabParams.setMargins(dp(4),0,0,0);switcher.addView(layersTabButton,layerTabParams);
        inspector.addView(switcher, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(54)));
        inspectorContent = new FrameLayout(this);
        inspectorPages.clear();
        inspectorPages.add(buildBrushInspectorPage());
        inspectorPages.add(buildColorInspectorPage());
        FrameLayout pageHost = new FrameLayout(this); pageHost.addView(inspectorContent, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        layerInspectorView = buildLayerInspectorPage(); pageHost.addView(layerInspectorView, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        layerInspectorView.setVisibility(View.GONE); inspector.addView(pageHost, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        toolsTabButton.setOnClickListener(v -> setInspectorMode(false));
        layersTabButton.setOnClickListener(v -> setInspectorMode(true));
        setInspectorTabStyles(false);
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

    private void showSmoothingPanel(){ScrollView scroll=new ScrollView(this);LinearLayout panel=toolPanel("绘制平滑");scroll.addView(panel);ToggleButton enabled=toggleControl("绘制平滑：关闭","绘制平滑：开启",canvasView.isSilkySmoothing());enabled.setOnCheckedChangeListener((v,on)->{canvasView.setSilkySmoothing(on);updateToolSelection();});panel.addView(enabled,new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,dp(44)));TextView hint=text("绘制时显示实时轨迹；抬笔后自动替换成处理后的平滑曲线。",13,MUTED);hint.setPadding(0,dp(12),0,dp(4));panel.addView(hint);addSlider(panel,"平滑强度",300,Math.round(canvasView.smoothingStrength()*100),p->canvasView.setSmoothingStrength(p/100f),p->{float v=p/100f;return String.format(Locale.US,"%.2f  %s",v,v<1?"轻度":v<2?"强力":"极强");});showToolView(scroll);updateToolSelection();}

    private void showToolView(View view) {
        if (inspectorContent == null) return; if (view.getParent() instanceof ViewGroup) ((ViewGroup) view.getParent()).removeView(view);
        inspectorContent.setVisibility(View.VISIBLE); if (layerInspectorView != null) layerInspectorView.setVisibility(View.GONE);setInspectorTabStyles(false);
        inspectorContent.removeAllViews(); inspectorContent.addView(view, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }

    private void setInspectorMode(boolean layers){inspectorContent.setVisibility(layers?View.GONE:View.VISIBLE);layerInspectorView.setVisibility(layers?View.VISIBLE:View.GONE);setInspectorTabStyles(layers);if(layers)refreshLayers();}
    private void setInspectorTabStyles(boolean layers){if(toolsTabButton==null||layersTabButton==null)return;StudioDesign.styleButton(toolsTabButton,StudioDesign.ButtonKind.TERTIARY,!layers);StudioDesign.styleButton(layersTabButton,StudioDesign.ButtonKind.TERTIARY,layers);}

    private void showBrushDesignMenu(){new AlertDialog.Builder(this).setTitle("画笔设计").setItems(new String[]{"新建画笔","管理画笔"},(d,which)->{if(which==0)showNewBrushDesigner();else showBrushManager();}).setNegativeButton("关闭",null).show();}

    private void showNewBrushDesigner(){
        BrushSettings b=new BrushSettings();b.presetName=canvasView.nextCustomBrushName();b.color=canvasView.brush().color;b.size=52f;b.spacing=.18f;b.opacity=.78f;b.flow=.68f;b.smoothing=.10f;b.pressureSize=.55f;b.pressureOpacity=.45f;
        Dialog dialog=new Dialog(this,android.R.style.Theme_Material_NoActionBar);LinearLayout root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setBackgroundColor(StudioDesign.BG_APP);
        LinearLayout top=new LinearLayout(this);top.setGravity(Gravity.CENTER_VERTICAL);top.setPadding(dp(16),dp(8),dp(16),dp(8));top.setBackground(StudioDesign.shape(this,StudioDesign.SURFACE_1,0,StudioDesign.BORDER,1));LinearLayout titleBlock=new LinearLayout(this);titleBlock.setOrientation(LinearLayout.VERTICAL);TextView title=text("画笔设计器",18,TEXT);title.setTypeface(android.graphics.Typeface.create("sans-serif-medium",android.graphics.Typeface.NORMAL));TextView subtitle=text("设计笔尖，并实时验证笔触效果",11,MUTED);titleBlock.addView(title,new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,dp(26)));titleBlock.addView(subtitle,new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,dp(18)));top.addView(titleBlock,new LinearLayout.LayoutParams(dp(260),dp(44)));EditText name=new EditText(this);name.setHint("画笔名称");name.setText(b.presetName);StudioDesign.styleInput(name);LinearLayout.LayoutParams nameParams=new LinearLayout.LayoutParams(0,dp(44),1f);nameParams.setMargins(dp(12),0,dp(12),0);top.addView(name,nameParams);Button close=toolbarButton("退出",StudioIconDrawable.Icon.LEFT,StudioDesign.ButtonKind.TERTIARY);Button save=toolbarButton("保存画笔",StudioIconDrawable.Icon.SAVE,StudioDesign.ButtonKind.PRIMARY);top.addView(close);top.addView(save);root.addView(top,new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,dp(64)));
        LinearLayout body=new LinearLayout(this);body.setOrientation(LinearLayout.HORIZONTAL);body.setPadding(dp(12),dp(12),dp(12),dp(12));root.addView(body,new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,0,1));
        BrushTipDesignerView designer=new BrushTipDesignerView(this);designer.setDesignColor(Color.BLACK);designer.setExistingBrush(canvasView.brush());BrushTestCanvasView test=new BrushTestCanvasView(this,b);
        LinearLayout left=new LinearLayout(this);left.setOrientation(LinearLayout.HORIZONTAL);left.setBackground(StudioDesign.shape(this,StudioDesign.SURFACE_1,StudioDesign.RADIUS_PANEL,StudioDesign.BORDER,1));LinearLayout leftPanel=new LinearLayout(this);leftPanel.setOrientation(LinearLayout.VERTICAL);leftPanel.setPadding(dp(12),dp(12),dp(12),dp(16));ScrollView leftScroll=new ScrollView(this);leftScroll.setFillViewport(true);leftScroll.addView(leftPanel);left.addView(leftScroll,new LinearLayout.LayoutParams(dp(286),ViewGroup.LayoutParams.MATCH_PARENT));LinearLayout leftCanvas=new LinearLayout(this);leftCanvas.setOrientation(LinearLayout.VERTICAL);leftCanvas.setPadding(dp(16),dp(12),dp(16),dp(16));TextView designStatus=text("当前工具 · 自由绘制",13,MUTED);leftCanvas.addView(designStatus,new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,dp(34)));leftCanvas.addView(designer,new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,0,1));left.addView(leftCanvas,new LinearLayout.LayoutParams(0,ViewGroup.LayoutParams.MATCH_PARENT,1));LinearLayout.LayoutParams leftParams=new LinearLayout.LayoutParams(0,ViewGroup.LayoutParams.MATCH_PARENT,1f);leftParams.setMargins(0,0,dp(6),0);body.addView(left,leftParams);
        LinearLayout right=new LinearLayout(this);right.setOrientation(LinearLayout.HORIZONTAL);right.setBackground(StudioDesign.shape(this,StudioDesign.SURFACE_1,StudioDesign.RADIUS_PANEL,StudioDesign.BORDER,1));LinearLayout rightPanel=new LinearLayout(this);rightPanel.setOrientation(LinearLayout.VERTICAL);rightPanel.setPadding(dp(12),dp(12),dp(12),dp(16));ScrollView rightScroll=new ScrollView(this);rightScroll.setFillViewport(true);rightScroll.addView(rightPanel);right.addView(rightScroll,new LinearLayout.LayoutParams(dp(292),ViewGroup.LayoutParams.MATCH_PARENT));LinearLayout testBox=new LinearLayout(this);testBox.setOrientation(LinearLayout.VERTICAL);testBox.setPadding(dp(16),dp(12),dp(16),dp(16));LinearLayout testBar=new LinearLayout(this);testBar.setGravity(Gravity.CENTER_VERTICAL);TextView testTitle=text("笔触测试",15,TEXT);StudioDesign.styleSectionTitle(testTitle);testBar.addView(testTitle,new LinearLayout.LayoutParams(0,dp(40),1));Button testUndo=iconButton(StudioIconDrawable.Icon.UNDO,"撤销测试笔画");testUndo.setOnClickListener(v->test.undo());Button testClear=toolbarButton("清空",StudioIconDrawable.Icon.DELETE,StudioDesign.ButtonKind.TERTIARY);testClear.setOnClickListener(v->test.clearCanvas());testBar.addView(testUndo,new LinearLayout.LayoutParams(dp(40),dp(40)));testBar.addView(testClear,new LinearLayout.LayoutParams(dp(72),dp(38)));testBox.addView(testBar);testBox.addView(test,new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,0,1));right.addView(testBox,new LinearLayout.LayoutParams(0,ViewGroup.LayoutParams.MATCH_PARENT,1));LinearLayout.LayoutParams rightParams=new LinearLayout.LayoutParams(0,ViewGroup.LayoutParams.MATCH_PARENT,1f);rightParams.setMargins(dp(6),0,0,0);body.addView(right,rightParams);
        TextView toolsHeading=text("笔尖工具",15,TEXT);StudioDesign.styleSectionTitle(toolsHeading);leftPanel.addView(toolsHeading,new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,dp(32)));String[] toolNames={"自由绘制","橡皮擦","圆形","方形","三角形","星形","当前已有画笔"};BrushTipDesignerView.Mode[] modes=BrushTipDesignerView.Mode.values();Button[] designerToolButtons=new Button[toolNames.length];for(int row=0;row<(toolNames.length+1)/2;row++){LinearLayout line=new LinearLayout(this);for(int col=0;col<2;col++){int i=row*2+col;if(i>=toolNames.length){line.addView(new View(this),new LinearLayout.LayoutParams(0,dp(42),1f));continue;}Button bt=panelButton(toolNames[i]);designerToolButtons[i]=bt;styleChoiceButton(bt,i==0);final int at=i;bt.setOnClickListener(v->{designer.setMode(modes[at]);designStatus.setText("当前工具 · "+toolNames[at]);for(int j=0;j<designerToolButtons.length;j++)styleChoiceButton(designerToolButtons[j],j==at);});LinearLayout.LayoutParams toolParams=new LinearLayout.LayoutParams(0,dp(42),1f);toolParams.setMargins(dp(2),dp(2),dp(2),dp(2));line.addView(bt,toolParams);}leftPanel.addView(line);}
        ToggleButton fillMode=toggleControl("形状模式：填充","形状模式：轮廓",false);fillMode.setOnCheckedChangeListener((button,checked)->designer.toggleFilled());LinearLayout.LayoutParams fillParams=new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,dp(44));fillParams.setMargins(0,dp(8),0,0);leftPanel.addView(fillMode,fillParams);addSlider(leftPanel,"绘制/轮廓粗细",79,15,p->designer.setDrawSize(p+1),p->(p+1)+" px");addSlider(leftPanel,"绘制/轮廓透明度",99,99,p->designer.setOpacity((p+1)/100f),p->(p+1)+"%");addSlider(leftPanel,"插入形状大小",230,82,p->designer.setShapeSize(p+10),p->(p+10)+" px");
        LinearLayout designOps=new LinearLayout(this);Button undoTip=miniButton("撤销");setButtonIcon(undoTip,StudioIconDrawable.Icon.UNDO,StudioDesign.ButtonKind.TERTIARY,15,false);undoTip.setOnClickListener(v->designer.undo());Button clearTip=miniButton("清空");setButtonIcon(clearTip,StudioIconDrawable.Icon.DELETE,StudioDesign.ButtonKind.TERTIARY,15,false);clearTip.setOnClickListener(v->designer.clearTip());Button white=miniButton("移除白底");white.setOnClickListener(v->designer.removeWhite());for(Button bt:new Button[]{undoTip,clearTip,white}){LinearLayout.LayoutParams operationParams=new LinearLayout.LayoutParams(0,dp(40),1f);operationParams.setMargins(dp(2),dp(2),dp(2),dp(2));designOps.addView(bt,operationParams);}leftPanel.addView(designOps);Button apply=toolbarButton("应用笔尖到右侧测试",StudioIconDrawable.Icon.RIGHT,StudioDesign.ButtonKind.PRIMARY);apply.setOnClickListener(v->{if(b.importedTip!=null&&!b.importedTip.isRecycled())b.importedTip.recycle();b.importedTip=designer.tipBitmap();test.setBrush(b);});LinearLayout.LayoutParams applyParams=new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,dp(44));applyParams.setMargins(0,dp(8),0,0);leftPanel.addView(apply,applyParams);
        TextView parameterTitle=text("测试参数",15,TEXT);StudioDesign.styleSectionTitle(parameterTitle);rightPanel.addView(parameterTitle,new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,dp(32)));ColorWheelView testWheel=new ColorWheelView(this);testWheel.setColor(b.color);testWheel.setListener((c,f)->{b.color=c;test.setBrush(b);});rightPanel.addView(testWheel,new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,dp(122)));addSlider(rightPanel,"画笔大小",218,50,p->{b.size=p+2;test.setBrush(b);},p->(p+2)+" px");addSlider(rightPanel,"笔印间距",500,Math.round(b.spacing*100),p->{b.spacing=p/100f;test.setBrush(b);},p->p+"%");addSlider(rightPanel,"不透明度",95,73,p->{b.opacity=(p+5)/100f;test.setBrush(b);},p->(p+5)+"%");addSlider(rightPanel,"流量",95,63,p->{b.flow=(p+5)/100f;test.setBrush(b);},p->(p+5)+"%");addSlider(rightPanel,"路径平滑",75,10,p->{b.smoothing=p/100f;test.setBrush(b);},p->p+"%");addSlider(rightPanel,"压力控制大小",100,55,p->{b.pressureSize=p/100f;test.setBrush(b);},p->p+"%");addSlider(rightPanel,"压力控制深浅",100,45,p->{b.pressureOpacity=p/100f;test.setBrush(b);},p->p+"%");addSlider(rightPanel,"位置抖动",100,0,p->{b.scatter=p/100f;test.setBrush(b);},p->p+"%");addSlider(rightPanel,"大小抖动",90,0,p->{b.sizeJitter=p/100f;test.setBrush(b);},p->p+"%");addSlider(rightPanel,"角度抖动",180,0,p->{b.rotationJitter=p/180f;test.setBrush(b);},p->p+"°");
        close.setOnClickListener(v->dialog.dismiss());save.setOnClickListener(v->{String n=name.getText().toString().trim();if(n.isEmpty())n=canvasView.nextCustomBrushName();b.presetName=n;if(b.importedTip!=null&&!b.importedTip.isRecycled())b.importedTip.recycle();b.importedTip=designer.tipBitmap();b.grainMode=BrushSettings.GrainMode.TEXTURIZED;b.type=BrushSettings.Type.TEXTURE;canvasView.addCustomBrush(b);canvasView.setToolMode(FrameCanvasView.ToolMode.BRUSH);rebuildBrushInspector();updateToolSelection();dialog.dismiss();toast("已保存画笔：“"+b.presetName+"”");});
        dialog.setOnDismissListener(d->restoreMainToolInteraction());
        dialog.setContentView(root);dialog.show();Window window=dialog.getWindow();if(window!=null){window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT,ViewGroup.LayoutParams.MATCH_PARENT);window.setStatusBarColor(StudioDesign.BG_APP);window.setNavigationBarColor(StudioDesign.BG_APP);}
    }

    private void showBrushManager(){List<BrushSettings> list=canvasView.customBrushes();LinearLayout rows=new LinearLayout(this);rows.setOrientation(LinearLayout.VERTICAL);rows.setPadding(dp(16),dp(8),dp(16),dp(12));ScrollView scroll=new ScrollView(this);scroll.addView(rows);AlertDialog dialog=new AlertDialog.Builder(this).setTitle("管理画笔").setView(scroll).setNegativeButton("关闭",null).create();if(list.isEmpty()){TextView title=text("还没有自定义画笔",15,TEXT);title.setGravity(Gravity.CENTER);TextView hint=text("从“画笔设计”创建并保存后，会显示在这里。",12,MUTED);hint.setGravity(Gravity.CENTER);rows.addView(title,new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,dp(44)));rows.addView(hint,new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,dp(44)));}for(BrushSettings brush:list){LinearLayout row=new LinearLayout(this);row.setGravity(Gravity.CENTER_VERTICAL);row.setPadding(dp(10),dp(4),dp(6),dp(4));row.setBackground(StudioDesign.shape(this,StudioDesign.SURFACE_2,StudioDesign.RADIUS_CONTROL,StudioDesign.BORDER,1));TextView label=text(brush.presetName,14,TEXT);label.setSingleLine(true);label.setGravity(Gravity.CENTER_VERTICAL);row.addView(label,new LinearLayout.LayoutParams(0,dp(44),1f));Button rename=miniButton("重命名");rename.setOnClickListener(v->showBrushRenameDialog(brush.presetName,dialog));Button delete=miniButton("删除");StudioDesign.styleButton(delete,StudioDesign.ButtonKind.DANGER,false);delete.setOnClickListener(v->new AlertDialog.Builder(this).setTitle("删除画笔").setMessage("只删除“"+brush.presetName+"”，其他画笔不会受影响。").setNegativeButton("取消",null).setPositiveButton("删除",(d,w)->{canvasView.deleteCustomBrush(brush);rebuildBrushInspector();dialog.dismiss();showBrushManager();}).show());row.addView(rename,new LinearLayout.LayoutParams(dp(82),dp(38)));row.addView(delete,new LinearLayout.LayoutParams(dp(70),dp(38)));LinearLayout.LayoutParams rowParams=new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,dp(52));rowParams.setMargins(0,dp(3),0,dp(3));rows.addView(row,rowParams);}dialog.setOnDismissListener(d->restoreMainToolInteraction());dialog.show();if(dialog.getWindow()!=null)dialog.getWindow().setLayout(dp(560),ViewGroup.LayoutParams.WRAP_CONTENT);}
    private void showBrushRenameDialog(String oldName,Dialog manager){EditText name=new EditText(this);name.setText(oldName);StudioDesign.styleInput(name);new AlertDialog.Builder(this).setTitle("重命名画笔").setView(name).setNegativeButton("取消",null).setPositiveButton("确定",(d,w)->{String n=name.getText().toString().trim();if(canvasView.renameCustomBrush(oldName,n)){rebuildBrushInspector();manager.dismiss();showBrushManager();}else toast("名称为空或已经存在");}).show();}
    private void restoreMainToolInteraction(){if(canvasView!=null)canvasView.cancelTransientInput();Button[] buttons={toolBrushButton,toolEraserButton,toolPickerButton,toolFillButton,toolShapeButton,toolSelectButton,toolSubjectButton,toolTextButton,toolGuideButton,toolPenButton,toolImageButton,toolFilterButton};for(Button button:buttons)if(button!=null){button.setEnabled(true);button.setClickable(true);}updateToolSelection();}

    private View buildBrushInspectorPage() {
        ScrollView scroll = new ScrollView(this);
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(16), dp(12), dp(16), dp(22));
        scroll.addView(panel);
        boolean eraserPanel = canvasView.brush().type == BrushSettings.Type.ERASER;
        BrushSettings b = canvasView.brush(); brushPreview = null;
        if (!eraserPanel) {
        TextView colorHeading = text("颜色",15,TEXT);StudioDesign.styleSectionTitle(colorHeading);panel.addView(colorHeading,new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,dp(28)));
        brushPanelColorWheel = new ColorWheelView(this); brushPanelColorWheel.setColor(canvasView.brush().color);
        brushPanelColorWheel.setListener((color, finished) -> {
            updateColorPreview(brushColorPreview, color);
            setBrushColor(color, finished);
        });
        panel.addView(brushPanelColorWheel, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(160)));
        brushColorPreview = text(String.format(Locale.US, "#%06X", canvasView.brush().color & 0xFFFFFF), 13, contrastColor(canvasView.brush().color));
        brushColorPreview.setGravity(Gravity.CENTER);
        brushColorPreview.setBackground(makeRounded(canvasView.brush().color, 9));
        brushColorPreview.setOnClickListener(v -> showColorDialog());
        panel.addView(brushColorPreview, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(34)));
        panel.addView(buildPalette(true)); panel.addView(text("最近绘画使用的颜色", 12, MUTED));
        brushHistoryColorGrid = new GridLayout(this); brushHistoryColorGrid.setColumnCount(5);
        for (Integer color : recentColors) { Button swatch = miniButton(""); swatch.setTag(color); swatch.setOnClickListener(v -> setBrushColorFromHistory(color));GridLayout.LayoutParams swatchParams=new GridLayout.LayoutParams();swatchParams.width=dp(40);swatchParams.height=dp(40);swatchParams.setMargins(dp(3),dp(3),dp(3),dp(3));brushHistoryColorGrid.addView(swatch,swatchParams); }
        refreshColorSelectionIndicators(canvasView.brush().color);
        panel.addView(brushHistoryColorGrid);if(recentColors.isEmpty()){TextView empty=text("在画布上使用颜色后会记录在这里",11,StudioDesign.TEXT_TERTIARY);panel.addView(empty,new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,dp(32)));} panel.addView(spacer(10));
        }
        TextView parameterHeading = text(eraserPanel ? "橡皮参数" : "画笔参数",15,TEXT);StudioDesign.styleSectionTitle(parameterHeading);panel.addView(parameterHeading,new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,dp(30)));
        if (!eraserPanel) {
        brushPresetLabel = text(canvasView.brush().presetName,14,TEXT);
        brushPresetLabel.setTypeface(android.graphics.Typeface.create("sans-serif-medium",android.graphics.Typeface.NORMAL));
        panel.addView(brushPresetLabel);
        panel.addView(text("笔刷库（内置 CC0 开源笔刷）", 12, MUTED));
        BrushPresetAdapter presetAdapter = new BrushPresetAdapter(this, canvasView.brushes());
        Button brushChooser = panelButton("选择画笔：" + canvasView.brush().presetName);setButtonIcon(brushChooser,StudioIconDrawable.Icon.CHEVRON,StudioDesign.ButtonKind.SECONDARY,15,false);
        ListView brushList = new ListView(this); brushList.setAdapter(presetAdapter);
        brushList.setDivider(new android.graphics.drawable.ColorDrawable(StudioDesign.BORDER));brushList.setDividerHeight(dp(1));brushList.setVerticalScrollBarEnabled(true);brushList.setBackground(StudioDesign.shape(this,StudioDesign.SURFACE_1,StudioDesign.RADIUS_CONTROL,StudioDesign.BORDER,1));
        brushList.setScrollbarFadingEnabled(false); brushList.setScrollBarStyle(View.SCROLLBARS_INSIDE_OVERLAY);
        brushList.setSmoothScrollbarEnabled(true); brushList.setFastScrollEnabled(true);
        brushList.setOnTouchListener((v,event)->{ViewParent parent=v.getParent();if(parent!=null)parent.requestDisallowInterceptTouchEvent(event.getActionMasked()!=MotionEvent.ACTION_UP&&event.getActionMasked()!=MotionEvent.ACTION_CANCEL);return false;});
        brushList.setVisibility(View.GONE);
        panel.addView(brushChooser, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(44)));
        panel.addView(brushList, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(220)));
        brushChooser.setOnClickListener(v -> { boolean open=brushList.getVisibility()!=View.VISIBLE; brushList.setVisibility(open?View.VISIBLE:View.GONE); brushChooser.setText((open?"收起画笔：":"选择画笔：")+canvasView.brush().presetName); if(open)brushList.setSelection(presetAdapter.positionForSourceIndex(canvasView.selectedBrushIndex())); });
        brushList.setOnItemClickListener((parent, view, position, id) -> {
            if (canvasView.brush().type == BrushSettings.Type.ERASER) return;
            int sourceIndex=presetAdapter.getSourceIndex(position); if(sourceIndex==canvasView.selectedBrushIndex()){brushList.setVisibility(View.GONE);return;}
            canvasView.selectBrush(sourceIndex); canvasView.setToolMode(FrameCanvasView.ToolMode.BRUSH);
            rebuildBrushInspector(); updateToolSelection();
        });
        }
        addSlider(panel, "大小", 200, Math.max(0,Math.min(200,Math.round(b.size))), p -> { b.size = p; if (b.type == BrushSettings.Type.ERASER) ActiveBrushState.get().eraserSize = b.size; else ActiveBrushState.get().size = b.size; }, p -> p + " px");
        addFineBrushSizeButtons(panel,b);
        addSlider(panel, "透明度", 100, Math.round(b.opacity * 100), p -> b.opacity = p / 100f, p -> p + "%");
        Button expand = panelButton("展开高级画笔参数");setButtonIcon(expand,StudioIconDrawable.Icon.CHEVRON,StudioDesign.ButtonKind.SECONDARY,15,false); panel.addView(expand);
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
        expand.setOnClickListener(v -> { boolean show = advanced.getVisibility() != View.VISIBLE; advanced.setVisibility(show ? View.VISIBLE : View.GONE); expand.setText(show ? "收起高级画笔参数" : "展开高级画笔参数"); });
        panel.addView(spacer(10));
        return scroll;
    }

    private View buildLayerInspectorPage() {
        ScrollView scroll = new ScrollView(this);
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(16), dp(12), dp(16), dp(20));
        scroll.addView(panel);
        TextView heading = text("当前帧图层", 15, TEXT);StudioDesign.styleSectionTitle(heading);
        panel.addView(heading,new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,dp(28)));
        layerStatus = text("图层 1 / 1", 12, MUTED);
        panel.addView(layerStatus);
        layerList = new LinearLayout(this);
        layerList.setOrientation(LinearLayout.VERTICAL);
        panel.addView(layerList);
        GridLayout actions = new GridLayout(this);
        actions.setColumnCount(3);
        layerAddButton=addLayerAction(actions,"新建",StudioIconDrawable.Icon.PLUS,StudioDesign.ButtonKind.SECONDARY,v -> { recordGlobalChange(); canvasView.addLayer(); refreshLayers(); refreshCurrentThumbnail(); scheduleAutosave(); });
        layerDuplicateButton=addLayerAction(actions,"复制",StudioIconDrawable.Icon.COPY,StudioDesign.ButtonKind.TERTIARY,v -> { recordGlobalChange(); canvasView.duplicateLayer(); refreshLayers(); refreshCurrentThumbnail(); scheduleAutosave(); });
        addLayerAction(actions,"删除",StudioIconDrawable.Icon.DELETE,StudioDesign.ButtonKind.DANGER,v -> { recordGlobalChange();AnimationFrame frame=canvasView.currentFrame();int track=frame.currentLayer().trackId;canvasView.deleteLayer();if(track==0&&frame.hasReference())frame.setReference(null,false);refreshLayers();refreshCurrentThumbnail();scheduleAutosave(); });
        layerUpButton=addLayerAction(actions,"上移",StudioIconDrawable.Icon.UP,StudioDesign.ButtonKind.TERTIARY,v -> { recordGlobalChange(); canvasView.moveLayer(1); refreshLayers(); refreshCurrentThumbnail(); scheduleAutosave(); });
        layerDownButton=addLayerAction(actions,"下移",StudioIconDrawable.Icon.DOWN,StudioDesign.ButtonKind.TERTIARY,v -> { recordGlobalChange(); canvasView.moveLayer(-1); refreshLayers(); refreshCurrentThumbnail(); scheduleAutosave(); });
        layerVisibilityButton=addLayerAction(actions,"隐藏",StudioIconDrawable.Icon.EYE,StudioDesign.ButtonKind.TERTIARY,v -> { recordGlobalChange(); canvasView.toggleLayerVisible(); refreshLayers(); refreshCurrentThumbnail(); scheduleAutosave(); });
        layerLockButton=addLayerAction(actions,"锁定",StudioIconDrawable.Icon.LOCK,StudioDesign.ButtonKind.TERTIARY,v -> { recordGlobalChange(); canvasView.toggleLayerLocked(); refreshLayers(); scheduleAutosave(); });
        addLayerAction(actions,"合并向下",StudioIconDrawable.Icon.LAYERS,StudioDesign.ButtonKind.TERTIARY,v->{if(canvasView.mergeLayerDown()){refreshLayers();refreshCurrentThumbnail();scheduleAutosave();}else toast("底部图层无法继续向下合并");});
        addLayerAction(actions,"复制到帧",StudioIconDrawable.Icon.COPY,StudioDesign.ButtonKind.TERTIARY,v->showCopyLayerToFrameDialog());
        addLayerAction(actions,"复制到上帧",StudioIconDrawable.Icon.UP,StudioDesign.ButtonKind.TERTIARY,v->copyLayerToAdjacentAndJump(-1));
        addLayerAction(actions,"复制到下帧",StudioIconDrawable.Icon.DOWN,StudioDesign.ButtonKind.TERTIARY,v->copyLayerToAdjacentAndJump(1));
        LinearLayout.LayoutParams actionParams=new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,ViewGroup.LayoutParams.WRAP_CONTENT);actionParams.setMargins(0,dp(12),0,dp(12));panel.addView(actions,actionParams);
        layerOpacityLabel = text("图层透明度 100%", 12, MUTED);
        panel.addView(layerOpacityLabel);
        layerOpacityBar = new SeekBar(this);
        layerOpacityBar.setMax(255); layerOpacityBar.setProgress(255);
        StudioDesign.styleSeekBar(layerOpacityBar);
        layerOpacityBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                layerOpacityLabel.setText("图层透明度 " + Math.round(progress * 100f / 255f) + "%");
                if (fromUser && !updatingLayerControls) canvasView.setLayerOpacity(progress);
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) { if (!updatingLayerControls) canvasView.checkpointLayerStructure(); }
            @Override public void onStopTrackingTouch(SeekBar seekBar) { refreshCurrentThumbnail(); scheduleAutosave(); }
        });
        panel.addView(layerOpacityBar);
        return scroll;
    }

    private View buildColorInspectorPage() {
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(12), dp(10), dp(12), dp(12));
        TextView heading = text("颜色圆盘", 15, TEXT);StudioDesign.styleSectionTitle(heading);
        page.addView(heading,new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,dp(30)));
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

    private Button addLayerAction(GridLayout grid,String label,StudioIconDrawable.Icon icon,StudioDesign.ButtonKind kind,View.OnClickListener listener) {
        Button button = miniButton(label);
        StudioDesign.styleButton(button,kind,false);setButtonIcon(button,icon,kind,15,false);button.setCompoundDrawablePadding(dp(4));
        button.setOnClickListener(listener);
        GridLayout.LayoutParams params = new GridLayout.LayoutParams();
        params.width = dp(86); params.height = dp(38); params.setMargins(dp(2), dp(2), dp(2), dp(2));
        grid.addView(button, params);
        return button;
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
            params.width = dp(40); params.height = dp(40); params.setMargins(dp(3), dp(3), dp(3), dp(3));
            grid.addView(swatch, params);
        }
        markSelectedColor(grid, canvasView.brush().color);
        if (brushPanel) brushCommonColorGrid = grid; else colorCommonColorGrid = grid;
        return grid;
    }

    private void markSelectedColor(GridLayout grid, int selected) {
        for (int i=0;i<grid.getChildCount();i++) { View child=grid.getChildAt(i); if (!(child instanceof Button) || !(child.getTag() instanceof Integer)) continue;
            int color=(Integer)child.getTag(); boolean active=color==selected; Button button=(Button)child;
            GradientDrawable background=makeRounded(color,20); background.setStroke(dp(active?2:1),active?StudioDesign.ACCENT:Color.argb(70,255,255,255)); button.setBackground(background);
            button.setText(active?"✓":""); button.setTextColor(contrastColor(color)); button.setTextSize(16);
        }
    }

    private View buildTimeline() {
        LinearLayout area = new LinearLayout(this);
        area.setOrientation(LinearLayout.HORIZONTAL);
        area.setGravity(Gravity.CENTER_VERTICAL);
        area.setPadding(dp(8), dp(6), dp(8), dp(6));
        area.setBackground(StudioDesign.shape(this,StudioDesign.SURFACE_1,0,StudioDesign.BORDER,1));
        GridLayout actions = new GridLayout(this);
        actions.setColumnCount(4);
        addTimelineAction(actions,"空白帧",StudioIconDrawable.Icon.PLUS,StudioDesign.ButtonKind.SECONDARY,v -> { recordGlobalChange(); canvasView.addBlankFrame(defaultDuration()); loopEnd++; refreshTimeline(); scheduleAutosave(); });
        addTimelineAction(actions,"复制下帧",StudioIconDrawable.Icon.COPY,StudioDesign.ButtonKind.TERTIARY,v -> copyDrawingToNext());
        addTimelineAction(actions,"复制上帧",StudioIconDrawable.Icon.COPY,StudioDesign.ButtonKind.TERTIARY,v->copyDrawingToPrevious());
        addTimelineAction(actions,"删除帧",StudioIconDrawable.Icon.DELETE,StudioDesign.ButtonKind.DANGER,v -> { thumbnailGeneration++; deleteCurrentTrackFrame(); });
        addTimelineAction(actions,"帧时长",StudioIconDrawable.Icon.DURATION,StudioDesign.ButtonKind.TERTIARY,v -> showDurationDialog());
        previousFrameButton=addTimelineAction(actions,"上一帧",StudioIconDrawable.Icon.LEFT,StudioDesign.ButtonKind.TERTIARY,v -> moveFrameAndShow(-1));
        nextFrameButton=addTimelineAction(actions,"下一帧",StudioIconDrawable.Icon.RIGHT,StudioDesign.ButtonKind.TERTIARY,v -> moveFrameAndShow(1));
        bindHoldFramePlayback(previousFrameButton,-1);bindHoldFramePlayback(nextFrameButton,1);
        addTimelineAction(actions,"定位当前帧",StudioIconDrawable.Icon.LAST,StudioDesign.ButtonKind.TERTIARY,v->keepCurrentFrameVisible(false));
        addTimelineAction(actions,"循环起点",StudioIconDrawable.Icon.LOOP_START,StudioDesign.ButtonKind.TERTIARY,v -> { loopStart = canvasView.currentIndex(); if (loopEnd < loopStart) loopEnd = loopStart; updateTimelineSelection(); scheduleAutosave(); });
        addTimelineAction(actions,"循环终点",StudioIconDrawable.Icon.LOOP_END,StudioDesign.ButtonKind.TERTIARY,v -> { loopEnd = canvasView.currentIndex(); if (loopStart > loopEnd) loopStart = loopEnd; updateTimelineSelection(); scheduleAutosave(); });
        addTimelineAction(actions,"全区循环",StudioIconDrawable.Icon.LOOP_ALL,StudioDesign.ButtonKind.TERTIARY,v -> { loopStart = 0; loopEnd = canvasView.frames().size() - 1; updateTimelineSelection(); scheduleAutosave(); });
        activeTrackButton = addTimelineAction(actions,"轨道 1",StudioIconDrawable.Icon.TRACK,StudioDesign.ButtonKind.TERTIARY,v -> showTrackSelector());
        newTrackButton=null;
        LinearLayout.LayoutParams actionAreaParams=new LinearLayout.LayoutParams(dp(408),ViewGroup.LayoutParams.MATCH_PARENT);actionAreaParams.setMargins(0,0,dp(10),0);area.addView(actions,actionAreaParams);
        View timelineDivider=new View(this);timelineDivider.setBackgroundColor(StudioDesign.BORDER);area.addView(timelineDivider,new LinearLayout.LayoutParams(dp(1),ViewGroup.LayoutParams.MATCH_PARENT));
        LinearLayout timelineArea=new LinearLayout(this);timelineArea.setOrientation(LinearLayout.VERTICAL);
        timelineScrollBar=new SeekBar(this);timelineScrollBar.setMax(1);timelineScrollBar.setProgress(0);
        StudioDesign.styleSeekBar(timelineScrollBar);
        timelineScrollBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onStartTrackingTouch(SeekBar b){}public void onStopTrackingTouch(SeekBar b){}public void onProgressChanged(SeekBar b,int progress,boolean fromUser){if(fromUser&&timelineScroll!=null){syncingTimelineScroll=true;timelineScroll.scrollTo(progress,0);syncingTimelineScroll=false;}}});
        LinearLayout.LayoutParams scrubParams=new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,dp(24));scrubParams.setMargins(dp(12),0,dp(12),0);timelineArea.addView(timelineScrollBar,scrubParams);
        timelineScroll = new HorizontalScrollView(this);
        timelineScroll.setOnTouchListener((v,event)->{if(draggingTimelineItem==null)return false;if(event.getActionMasked()==MotionEvent.ACTION_MOVE){moveDraggedTimelineFrame(event.getRawX(),draggingTimelineItem);return true;}if(event.getActionMasked()==MotionEvent.ACTION_UP||event.getActionMasked()==MotionEvent.ACTION_CANCEL){finishTimelineFrameDrag(draggingTimelineItem);return true;}return true;});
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

    private Button addTimelineAction(GridLayout grid,String label,StudioIconDrawable.Icon icon,StudioDesign.ButtonKind kind,View.OnClickListener listener) {
        Button button = miniButton(label);
        StudioDesign.styleButton(button,kind,false);setButtonIcon(button,icon,kind,18,false);button.setCompoundDrawablePadding(dp(6));button.setTextSize(11);
        button.setOnClickListener(listener);
        GridLayout.LayoutParams params = new GridLayout.LayoutParams();
        params.width = dp(98); params.height = dp(40); params.setMargins(dp(2), dp(2), dp(2), dp(2));
        grid.addView(button, params);
        return button;
    }

    private int trackCount() { int count=1;for(AnimationFrame frame:canvasView.frames())for(FrameLayer layer:frame.layers)count=Math.max(count,layer.trackId+1);return count; }

    private int firstLayerInTrack(AnimationFrame frame,int track){for(int i=0;i<frame.layers.size();i++)if(frame.layers.get(i).trackId==track)return i;return -1;}
    private void normalizeTrackLayers(){int count=trackCount();for(AnimationFrame frame:canvasView.frames()){for(int track=0;track<count;track++)if(firstLayerInTrack(frame,track)<0){FrameLayer layer=new FrameLayer("图层 1",frame.width(),frame.height());layer.trackId=track;frame.layers.add(layer);}java.util.Collections.sort(frame.layers,(a,b)->Integer.compare(a.trackId,b.trackId));frame.selectedLayer=Math.max(0,Math.min(frame.selectedLayer,frame.layers.size()-1));}}

    private void updateActiveTrackButton() {
        selectedTrackIndex = Math.max(0, Math.min(selectedTrackIndex, trackCount() - 1));
        if (activeTrackButton != null) {
            activeTrackButton.setText("轨道 " + (selectedTrackIndex + 1) + (isTimelineTrackVisible(selectedTrackIndex)?"":"（隐藏）"));
            styleChoiceButton(activeTrackButton,true);
        }
    }

    private boolean isTimelineTrackVisible(int index){for(AnimationFrame frame:canvasView.frames()){for(FrameLayer layer:frame.layers)if(layer.trackId==index&&layer.visible)return true;if(index==0&&frame.hasReference()&&frame.isReferenceVisible())return true;}return false;}

    private void setTimelineTrackVisible(int index,boolean visible){normalizeTrackLayers();if(index<0||index>=trackCount())return;for(AnimationFrame frame:canvasView.frames()){for(FrameLayer layer:frame.layers)if(layer.trackId==index)layer.visible=visible;if(index==0)frame.setReferenceVisible(visible);frame.invalidatePreview();}canvasView.invalidate();updateActiveTrackButton();refreshLayers();refreshTimeline();scheduleAutosave();toast("轨道 "+(index+1)+(visible?" 已显示":" 已隐藏"));}

    private void showTrackSelector() {
        normalizeTrackLayers();LinearLayout rows=new LinearLayout(this);rows.setOrientation(LinearLayout.VERTICAL);rows.setPadding(dp(16),dp(8),dp(16),dp(12));
        TextView hint=text("上方轨道覆盖下方轨道。选择、隐藏或调整顺序。",13,MUTED);rows.addView(hint,new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,dp(36)));
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("轨道管理").setView(rows).setNegativeButton("关闭",null).create();
        int count=trackCount();for(int display=count-1;display>=0;display--){final int index=display;boolean visible=isTimelineTrackVisible(index);LinearLayout row=new LinearLayout(this);row.setGravity(Gravity.CENTER_VERTICAL);row.setPadding(dp(6),dp(4),dp(6),dp(4));row.setBackground(StudioDesign.shape(this,StudioDesign.SURFACE_2,StudioDesign.RADIUS_CONTROL,StudioDesign.BORDER,1));Button select=miniButton("轨道 "+(index+1)+(index==count-1?" · 顶层":index==0?" · 底层":"")+(visible?"":" · 已隐藏"));styleChoiceButton(select,index==selectedTrackIndex);select.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);select.setOnClickListener(v->{selectTimelineTrack(index);dialog.dismiss();});Button visibility=iconButton(visible?StudioIconDrawable.Icon.EYE:StudioIconDrawable.Icon.EYE_OFF,visible?"隐藏轨道":"显示轨道"),up=iconButton(StudioIconDrawable.Icon.UP,"轨道上移"),down=iconButton(StudioIconDrawable.Icon.DOWN,"轨道下移"),delete=iconButton(StudioIconDrawable.Icon.DELETE,"删除轨道");StudioDesign.styleButton(delete,StudioDesign.ButtonKind.DANGER,false);visibility.setOnClickListener(v->{setTimelineTrackVisible(index,!visible);dialog.dismiss();showTrackSelector();});up.setEnabled(index<count-1);down.setEnabled(index>0);up.setOnClickListener(v->{moveTimelineTrack(index,1);dialog.dismiss();showTrackSelector();});down.setOnClickListener(v->{moveTimelineTrack(index,-1);dialog.dismiss();showTrackSelector();});delete.setEnabled(count>1);delete.setOnClickListener(v->new AlertDialog.Builder(this).setTitle("删除轨道 "+(index+1)).setMessage("将删除该轨道在所有帧中的画面，确定继续吗？").setNegativeButton("取消",null).setPositiveButton("删除",(d,w)->{deleteTimelineTrack(index);dialog.dismiss();showTrackSelector();}).show());row.addView(select,new LinearLayout.LayoutParams(0,dp(40),1f));row.addView(visibility,new LinearLayout.LayoutParams(dp(42),dp(40)));row.addView(up,new LinearLayout.LayoutParams(dp(42),dp(40)));row.addView(down,new LinearLayout.LayoutParams(dp(42),dp(40)));row.addView(delete,new LinearLayout.LayoutParams(dp(42),dp(40)));LinearLayout.LayoutParams rowParams=new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,dp(48));rowParams.setMargins(0,dp(3),0,dp(3));rows.addView(row,rowParams);}
        LinearLayout trackActions=new LinearLayout(this);trackActions.setGravity(Gravity.CENTER_VERTICAL);Button create=toolbarButton("新建空白轨道",StudioIconDrawable.Icon.PLUS,StudioDesign.ButtonKind.PRIMARY),importTrack=toolbarButton("导入素材到当前轨道",StudioIconDrawable.Icon.IMPORT,StudioDesign.ButtonKind.SECONDARY);create.setOnClickListener(v->{dialog.dismiss();addTimelineTrack();showTrackSelector();});importTrack.setOnClickListener(v->{dialog.dismiss();showTrackImportChoice();});trackActions.addView(create,new LinearLayout.LayoutParams(0,dp(44),1f));LinearLayout.LayoutParams importParams=new LinearLayout.LayoutParams(0,dp(44),1f);importParams.setMargins(dp(8),0,0,0);trackActions.addView(importTrack,importParams);LinearLayout.LayoutParams actionParams=new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,dp(54));actionParams.setMargins(0,dp(10),0,0);rows.addView(trackActions,actionParams);dialog.show();if(dialog.getWindow()!=null)dialog.getWindow().setLayout(dp(680),ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    private void selectTimelineTrack(int index){selectedTrackIndex=Math.max(0,Math.min(index,trackCount()-1));normalizeTrackLayers();for(AnimationFrame frame:canvasView.frames()){int layer=firstLayerInTrack(frame,selectedTrackIndex);frame.selectedLayer=layer>=0?layer:0;}canvasView.invalidate();refreshLayers();updateActiveTrackButton();}

    private void addTimelineTrack() {
        normalizeTrackLayers();
        int newIndex = trackCount();
        if (newIndex >= 32) { toast("最多支持 32 条轨道"); return; }
        for (AnimationFrame frame : canvasView.frames()) {
            FrameLayer layer=new FrameLayer("图层 1", frame.width(), frame.height());layer.trackId=newIndex;frame.layers.add(layer);
            frame.selectedLayer = frame.layers.size()-1; frame.invalidatePreview();
        }
        selectedTrackIndex = newIndex; updateActiveTrackButton(); refreshLayers(); refreshTimeline(); scheduleAutosave();
        toast("已添加轨道 " + (newIndex + 1));
    }

    private void deleteTimelineTrack(int index){normalizeTrackLayers();if(trackCount()<=1||index<0||index>=trackCount())return;for(AnimationFrame frame:canvasView.frames()){if(index==0&&frame.hasReference())frame.setReference(null,false);for(int i=frame.layers.size()-1;i>=0;i--){FrameLayer layer=frame.layers.get(i);if(layer.trackId==index){frame.layers.remove(i);layer.recycle();}else if(layer.trackId>index)layer.trackId--;}frame.selectedLayer=0;frame.invalidatePreview();}selectedTrackIndex=Math.max(0,Math.min(selectedTrackIndex>index?selectedTrackIndex-1:selectedTrackIndex,trackCount()-1));selectTimelineTrack(selectedTrackIndex);refreshTimeline();scheduleAutosave();}

    private void moveTimelineTrack(int index,int direction){normalizeTrackLayers();int target=index+direction;if(index<0||target<0||index>=trackCount()||target>=trackCount())return;for(AnimationFrame frame:canvasView.frames()){for(FrameLayer layer:frame.layers){if(layer.trackId==index)layer.trackId=target;else if(layer.trackId==target)layer.trackId=index;}java.util.Collections.sort(frame.layers,(a,b)->Integer.compare(a.trackId,b.trackId));frame.invalidatePreview();}if(selectedTrackIndex==index)selectedTrackIndex=target;else if(selectedTrackIndex==target)selectedTrackIndex=index;selectTimelineTrack(selectedTrackIndex);refreshTimeline();scheduleAutosave();}

    private void deleteCurrentTrackFrame(){recordGlobalChange();thumbnailGeneration++;canvasView.deleteCurrentFrame();clampLoop();refreshTimeline();keepCurrentFrameVisible(false);scheduleAutosave();toast("已删除当前帧");}

    private void showTrackImportChoice() {
        timelineTrackImportPending = true;
        pendingTrackImportIndex=selectedTrackIndex;
        new AlertDialog.Builder(this).setTitle("导入到轨道 " + (selectedTrackIndex + 1))
                .setItems(new String[]{"导入 GIF", "导入视频"}, (d, which) -> { if (which == 0) openGifPicker(); else openVideoPicker(); })
                .setNegativeButton("取消", (d,w) -> {timelineTrackImportPending = false;pendingTrackImportIndex=-1;}).show();
    }

    private void copyDrawingToNext() {
        recordGlobalChange();
        if (canvasView.copyDrawingToNextFrame()) loopEnd++;
        refreshTimeline(); keepCurrentFrameVisible(false); scheduleAutosave(); toast("已复制当前绘画到下一帧");
    }
    private void copyDrawingToPrevious(){if(!canvasView.copyDrawingToPreviousFrame()){toast("当前已经是第一帧");return;}refreshTimeline();keepCurrentFrameVisible(false);scheduleAutosave();toast("已复制当前画面到上一帧");}
    private void bindHoldFramePlayback(Button button,int direction){button.setOnLongClickListener(v->{holdFrameDirection=direction;holdFrameHandler.removeCallbacks(holdFrameStep);holdFrameHandler.post(holdFrameStep);return true;});button.setOnTouchListener((v,e)->{if((e.getActionMasked()==MotionEvent.ACTION_UP||e.getActionMasked()==MotionEvent.ACTION_CANCEL)&&holdFrameDirection!=0){holdFrameDirection=0;holdFrameHandler.removeCallbacks(holdFrameStep);return true;}return false;});}

    private void showCopyLayerToFrameDialog(){int count=canvasView.frames().size();String[] names=new String[count];for(int i=0;i<count;i++)names[i]="第 "+(i+1)+" 帧"+(i==canvasView.currentIndex()?"（当前）":"");new AlertDialog.Builder(this).setTitle("复制当前图层到").setItems(names,(d,which)->{if(canvasView.copyCurrentLayerToFrame(which)){int selected=canvasView.frames().get(which).selectedLayer;selectedTrackIndex=canvasView.frames().get(which).layers.get(selected).trackId;selectFrame(which);refreshTimeline();refreshLayers();keepCurrentFrameVisible(false);scheduleAutosave();toast("图层已复制并跳转到目标帧");}else toast("目标帧图层已满");}).setNegativeButton("取消",null).show();}
    private void copyLayerToAdjacentAndJump(int direction){int target=canvasView.currentIndex()+direction;if(!canvasView.copyCurrentLayerToAdjacentFrame(direction)){toast(direction<0?"没有上一帧或目标图层已满":"没有下一帧或目标图层已满");return;}forceTimelineThumbnail(target);int selected=canvasView.frames().get(target).selectedLayer;selectedTrackIndex=canvasView.frames().get(target).layers.get(selected).trackId;selectFrame(target);refreshLayers();updateTimelineSelection();keepCurrentFrameVisible(false);scheduleAutosave();toast(direction<0?"已复制并跳转到上一帧":"已复制并跳转到下一帧");}

    private void copyFrameToClipboard() {
        if (!canvasView.copyCurrentFrameToClipboard()) { toast("复制画面失败"); return; }
        toast("已复制第 " + (canvasView.currentIndex() + 1) + " 帧画面");
    }

    private void pasteFrameAfterCurrent() {
        if (!canvasView.pasteClipboardFrameAfterCurrent()) { toast("请先复制画面，且画布尺寸必须一致"); return; }
        loopEnd++;
        thumbnailGeneration++;
        refreshTimeline();
        refreshLayers();
        keepCurrentFrameVisible(false);
        scheduleAutosave();
        toast("已粘贴到当前帧后面");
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

    private void rebindTimelineItemActions(){for(LinearLayout item:timelineItems)bindTimelineItemActions(item);}

    private void bindTimelineItemActions(LinearLayout item){
        item.setOnClickListener(v->{if(draggingTimelineItem==null)selectTimelineItem(item);});
        item.setOnLongClickListener(v->{selectTimelineItem(item);draggingTimelineItem=item;timelineDragOriginRawX=timelinePendingRawX;timelineDragLastX=timelinePendingRawX;timelineDragOriginScrollX=timelineScroll==null?0:timelineScroll.getScrollX();timelineDragOriginIndex=canvasView.currentIndex();timelineDragTargetIndex=timelineDragOriginIndex;requestTimelineDragInterception(item,true);item.setElevation(dp(12));item.animate().scaleX(1.06f).scaleY(1.06f).alpha(.94f).setDuration(120).setInterpolator(StudioDesign.EASE_OUT).start();toast("左右拖动可移动此帧");return true;});
        item.setOnTouchListener((v,event)->{
            if(event.getActionMasked()==MotionEvent.ACTION_DOWN){timelinePendingRawX=event.getRawX();int preloadIndex=timelineItems.indexOf(item);canvasView.preloadFrame(preloadIndex);}
            if(draggingTimelineItem!=item)return false;
            if(event.getActionMasked()==MotionEvent.ACTION_MOVE){moveDraggedTimelineFrame(event.getRawX(),item);return true;}
            if(event.getActionMasked()==MotionEvent.ACTION_UP||event.getActionMasked()==MotionEvent.ACTION_CANCEL){finishTimelineFrameDrag(item);return true;}
            return true;
        });
    }

    private void requestTimelineDragInterception(View child,boolean disallow){for(ViewParent p=child.getParent();p!=null;p=p.getParent())p.requestDisallowInterceptTouchEvent(disallow);}
    private void moveDraggedTimelineFrame(float rawX,View item){
        timelineDragLastX=rawX;
        int edge=dp(72);
        if(timelineScroll!=null){int[] location=new int[2];timelineScroll.getLocationOnScreen(location);float local=rawX-location[0];if(local<edge)timelineScroll.scrollBy(-dp(14),0);else if(local>timelineScroll.getWidth()-edge)timelineScroll.scrollBy(dp(14),0);}
        float scrollDelta=timelineScroll==null?0:timelineScroll.getScrollX()-timelineDragOriginScrollX;
        float dx=rawX-timelineDragOriginRawX+scrollDelta,cell=Math.max(1f,item.getWidth()+dp(8));
        int nextTarget=Math.max(0,Math.min(canvasView.frames().size()-1,timelineDragOriginIndex+Math.round(dx/cell)));
        item.setTranslationX(dx);
        if(nextTarget!=timelineDragTargetIndex){timelineDragTargetIndex=nextTarget;item.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK);for(int i=0;i<timelineItems.size();i++){View other=timelineItems.get(i);if(other==item)continue;float shift=(nextTarget>timelineDragOriginIndex&&i>timelineDragOriginIndex&&i<=nextTarget)?-cell:(nextTarget<timelineDragOriginIndex&&i>=nextTarget&&i<timelineDragOriginIndex)?cell:0f;if(Math.abs(other.getTranslationX()-shift)>.5f){other.animate().cancel();other.animate().translationX(shift).setDuration(150).setInterpolator(StudioDesign.EASE_OUT).withLayer().start();}}}
    }
    private void finishTimelineFrameDrag(View item){
        final int delta=timelineDragTargetIndex-timelineDragOriginIndex;
        final float cell=Math.max(1f,item.getWidth()+dp(8));
        requestTimelineDragInterception(item,false);draggingTimelineItem=null;timelineDragTargetIndex=-1;
        item.animate().cancel();item.animate().translationX(delta*cell).scaleX(1f).scaleY(1f).alpha(1f).setDuration(150).setInterpolator(StudioDesign.EASE_OUT).withLayer().withEndAction(()->{
            if(delta!=0&&canvasView.moveCurrentFrame(delta)){thumbnailGeneration++;refreshTimeline();keepCurrentFrameVisible(false);scheduleAutosave();}
            item.setElevation(0);for(View frame:timelineItems){frame.animate().cancel();frame.setTranslationX(0);frame.setScaleX(1f);frame.setScaleY(1f);frame.setAlpha(1f);}
        }).start();
    }

    private void strokeUndo() {
        if (!canvasView.undo()) toast("当前图层没有可撤销的笔画");
        else { refreshCurrentThumbnail(); scheduleAutosave(); }
        updateHistoryButtons();
    }

    private void strokeRedo() {
        if (!canvasView.redo()) toast("当前图层没有可重做的笔画");
        else { refreshCurrentThumbnail(); scheduleAutosave(); }
        updateHistoryButtons();
    }

    private void updateHistoryButtons(){if(canvasView==null)return;if(undoButton!=null)undoButton.setEnabled(canvasView.canUndo());if(redoButton!=null)redoButton.setEnabled(canvasView.canRedo());}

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
        List<AnimationFrame> frames = canvasView.frames();
        while(timelineItems.size()>frames.size()){LinearLayout removed=timelineItems.remove(timelineItems.size()-1);if(removed.getChildCount()>0&&removed.getChildAt(0) instanceof ImageView)recycleImageView((ImageView)removed.getChildAt(0));timelineStrip.removeView(removed);}
        while(timelineItems.size()<frames.size()){LinearLayout item=createTimelineItem();timelineItems.add(item);LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(dp(118),dp(106));params.setMargins(dp(4),dp(3),dp(4),0);timelineStrip.addView(item,params);}
        for (int i=0;i<frames.size();i++) {
            LinearLayout item=timelineItems.get(i);ImageView thumb=(ImageView)item.getChildAt(0);TextView number=(TextView)item.getChildAt(1);
            AnimationFrame frame = frames.get(i);
            if(thumb.getTag()!=frame||!(thumb.getDrawable() instanceof BitmapDrawable)){recycleImageView(thumb);thumb.setTag(frame);if(frame.hasPreview()){thumb.setPadding(0,0,0,0);thumb.setScaleType(ImageView.ScaleType.CENTER_CROP);thumb.setBackgroundColor(Color.TRANSPARENT);thumb.setImageBitmap(makeThumbnail(frame));thumb.setContentDescription("第 "+(i+1)+" 帧预览");}else{thumb.setScaleType(ImageView.ScaleType.CENTER_INSIDE);thumb.setPadding(dp(38),dp(18),dp(38),dp(18));thumb.setImageDrawable(new StudioIconDrawable(this,StudioIconDrawable.Icon.IMAGE,android.content.res.ColorStateList.valueOf(StudioDesign.TEXT_TERTIARY),20));thumb.setBackgroundColor(StudioDesign.SURFACE_3);thumb.setContentDescription("第 "+(i+1)+" 帧预览正在载入");queueThumbnail(frame,i,generation);}}
            number.setText((i+1)+" · "+frame.durationMs+"ms");
        }
        clampLoop(); updateTimelineSelection();if(layerInspectorView!=null&&layerInspectorView.getVisibility()==View.VISIBLE)refreshLayers();
        updateActiveTrackButton();
        updateTimelineScrollRange();
    }
    private void forceTimelineThumbnail(int index){thumbnailGeneration++;if(index>=0&&index<timelineItems.size()){View row=timelineItems.get(index);if(row instanceof ViewGroup&&((ViewGroup)row).getChildCount()>0){View first=((ViewGroup)row).getChildAt(0);if(first instanceof ImageView){recycleImageView((ImageView)first);first.setTag(null);}}}refreshTimeline();}

    private LinearLayout createTimelineItem(){LinearLayout item=new LinearLayout(this);item.setOrientation(LinearLayout.VERTICAL);item.setGravity(Gravity.CENTER);item.setPadding(dp(5),dp(5),dp(5),dp(3));item.setBackground(StudioDesign.shape(this,StudioDesign.SURFACE_2,StudioDesign.RADIUS_CONTROL,StudioDesign.BORDER,1));ImageView thumb=new ImageView(this);thumb.setScaleType(ImageView.ScaleType.CENTER_CROP);item.addView(thumb,new LinearLayout.LayoutParams(dp(106),dp(68)));TextView number=text("",11,MUTED);number.setGravity(Gravity.CENTER);item.addView(number,new LinearLayout.LayoutParams(dp(106),dp(28)));bindTimelineItemActions(item);return item;}

    private void updateTimelineScrollRange(){if(timelineScroll==null||timelineScrollBar==null||timelineStrip==null)return;timelineScroll.post(()->{int max=Math.max(0,timelineStrip.getWidth()-timelineScroll.getWidth());timelineScrollBar.setMax(Math.max(1,max));timelineScrollBar.setProgress(Math.min(max,timelineScroll.getScrollX()));timelineScrollBar.setEnabled(max>0);});}

    private void queueThumbnail(AnimationFrame frame, int index, int generation) {
        thumbnailExecutor.execute(() -> {
            if (generation != thumbnailGeneration || Thread.currentThread().isInterrupted()) return;
            if (frame == canvasView.currentFrame() && canvasView.isDrawing()) return;
            Bitmap preview;
            try { preview = frame.previewBitmap(); } catch (Exception ignored) { runOnUiThread(()->{if(generation==thumbnailGeneration&&index<timelineItems.size())timelineItems.get(index).getChildAt(0).setContentDescription("帧预览载入失败");});return; }
            runOnUiThread(() -> {
                if (generation != thumbnailGeneration || index >= timelineItems.size()) { preview.recycle(); return; }
                ImageView image = (ImageView) timelineItems.get(index).getChildAt(0);
                if(image.getTag()!=frame){preview.recycle();return;}
                recycleImageView(image);image.setPadding(0,0,0,0);image.setScaleType(ImageView.ScaleType.CENTER_CROP);image.setBackgroundColor(Color.TRANSPARENT);image.setImageBitmap(preview);image.setContentDescription("第 "+(index+1)+" 帧预览");
            });
        });
    }

    private void refreshCurrentThumbnail() {
        if (timelineItems.isEmpty()) return;
        int index = canvasView.currentIndex();
        if (index < 0 || index >= timelineItems.size() || index >= canvasView.frames().size()) return;
        ImageView image = (ImageView) timelineItems.get(index).getChildAt(0);
        AnimationFrame frame=canvasView.frames().get(index);int generation=++thumbnailGeneration;
        recycleImageView(image);image.setTag(frame);image.setScaleType(ImageView.ScaleType.CENTER_INSIDE);image.setImageDrawable(new StudioIconDrawable(this,StudioIconDrawable.Icon.IMAGE,android.content.res.ColorStateList.valueOf(StudioDesign.TEXT_TERTIARY),20));image.setContentDescription("第 "+(index+1)+" 帧预览正在更新");queueThumbnail(frame,index,generation);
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

    private void selectFrame(int index) { if(index<0||index>=canvasView.frames().size()||index==canvasView.currentIndex())return;canvasView.selectFrameSilently(index);int trackLayer=firstLayerInTrack(canvasView.currentFrame(),selectedTrackIndex);canvasView.currentFrame().selectedLayer=trackLayer>=0?trackLayer:0;canvasView.invalidate();updateTimelineSelection(); if(layerInspectorView!=null&&layerInspectorView.getVisibility()==View.VISIBLE)refreshLayers(); updateActiveTrackButton(); if (playing) keepCurrentFrameVisible(); }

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
            if(i!=selected&&i!=lastTimelineSelectedIndex&&i!=loopStart&&i!=loopEnd&&i!=lastStyledLoopStart&&i!=lastStyledLoopEnd)continue;
            int color=i==selected?StudioDesign.ACCENT_SOFT:(i>=loopStart&&i<=loopEnd?StudioDesign.SURFACE_3:StudioDesign.SURFACE_2);
            GradientDrawable marker=makeRounded(color,StudioDesign.RADIUS_CONTROL);
            int strokeColor=i==selected?StudioDesign.ACCENT:(i==loopStart&&i==loopEnd?StudioDesign.WARNING:i==loopStart?StudioDesign.SUCCESS:i==loopEnd?StudioDesign.WARNING:StudioDesign.BORDER);
            marker.setStroke(dp(i==selected?2:1),strokeColor);
            timelineItems.get(i).setBackground(marker);
            if(timelineItems.get(i).getChildCount()>1&&timelineItems.get(i).getChildAt(1) instanceof TextView){TextView label=(TextView)timelineItems.get(i).getChildAt(1);String loopMark=i==loopStart&&i==loopEnd?"环":i==loopStart?"始":i==loopEnd?"终":"";label.setText((loopMark.isEmpty()?"":loopMark+"  ")+(i+1)+" · "+canvasView.frames().get(i).durationMs+"ms");label.setTextColor(i==selected?StudioDesign.TEXT_PRIMARY:i==loopStart?StudioDesign.SUCCESS:i==loopEnd?StudioDesign.WARNING:StudioDesign.TEXT_SECONDARY);}
            String markerDescription=i==loopStart&&i==loopEnd?"，循环起点和终点":i==loopStart?"，循环起点":i==loopEnd?"，循环终点":"";timelineItems.get(i).setContentDescription("第 "+(i+1)+" 帧"+markerDescription);
        }
        lastTimelineSelectedIndex=selected;lastStyledLoopStart=loopStart;lastStyledLoopEnd=loopEnd;
        int duration = canvasView.currentFrame().durationMs;
        frameStatus.setText("第 " + (selected + 1) + " / " + canvasView.frames().size() + " 帧 · " + duration + "ms · 循环 " + (loopStart + 1) + "–" + (loopEnd + 1));
        if(previousFrameButton!=null)previousFrameButton.setEnabled(selected>0);if(nextFrameButton!=null)nextFrameButton.setEnabled(selected<canvasView.frames().size()-1);if(newTrackButton!=null)newTrackButton.setEnabled(trackCount()<32);
    }

    private void refreshLayers() {
        if (layerList == null || canvasView == null) return;
        final int layerGeneration=++layerThumbnailGeneration;
        recycleLayerThumbnails();
        layerList.removeAllViews();
        AnimationFrame frame = canvasView.currentFrame();
        final List<Integer> trackLayers=new ArrayList<>();for(int i=0;i<frame.layers.size();i++)if(frame.layers.get(i).trackId==selectedTrackIndex)trackLayers.add(i);
        for (int i = frame.layers.size() - 1; i >= 0; i--) {
            if(frame.layers.get(i).trackId!=selectedTrackIndex)continue;
            final int index = i;
            FrameLayer layer = frame.layers.get(i);
            LinearLayout row=new LinearLayout(this);row.setOrientation(LinearLayout.HORIZONTAL);row.setGravity(Gravity.CENTER_VERTICAL);row.setPadding(dp(6),dp(4),dp(4),dp(4));
            boolean active=i==frame.selectedLayer;row.setBackground(StudioDesign.shape(this,active?StudioDesign.ACCENT_SOFT:StudioDesign.SURFACE_2,StudioDesign.RADIUS_CONTROL,active?StudioDesign.ACCENT:StudioDesign.BORDER,1));
            ImageView thumbnail=new ImageView(this);thumbnail.setTag(layer);thumbnail.setScaleType(ImageView.ScaleType.CENTER_INSIDE);thumbnail.setPadding(dp(14),dp(8),dp(14),dp(8));thumbnail.setBackgroundColor(StudioDesign.SURFACE_3);thumbnail.setImageDrawable(new StudioIconDrawable(this,StudioIconDrawable.Icon.LAYERS,android.content.res.ColorStateList.valueOf(StudioDesign.TEXT_TERTIARY),16));thumbnail.setContentDescription(layer.name+" 缩略图正在载入");row.addView(thumbnail,new LinearLayout.LayoutParams(dp(48),dp(36)));queueLayerThumbnail(layer,thumbnail,layerGeneration);
            LinearLayout copy=new LinearLayout(this);copy.setOrientation(LinearLayout.VERTICAL);copy.setPadding(dp(10),0,dp(4),0);TextView label=text(layer.name,13,active?TEXT:MUTED);label.setSingleLine(true);TextView metadata=text((layer.visible?"可见":"已隐藏")+(layer.locked?" · 已锁定":""),11,MUTED);copy.addView(label,new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,dp(22)));copy.addView(metadata,new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,dp(16)));row.addView(copy,new LinearLayout.LayoutParams(0,dp(40),1f));
            Button visibility=iconButton(layer.visible?StudioIconDrawable.Icon.EYE:StudioIconDrawable.Icon.EYE_OFF,layer.visible?"隐藏图层":"显示图层");visibility.setOnClickListener(v->{recordGlobalChange();canvasView.toggleLayerVisible(index);refreshLayers();refreshCurrentThumbnail();scheduleAutosave();});row.addView(visibility,new LinearLayout.LayoutParams(dp(38),dp(34)));
            Button lock=iconButton(layer.locked?StudioIconDrawable.Icon.LOCK:StudioIconDrawable.Icon.UNLOCK,layer.locked?"解锁图层":"锁定图层");lock.setOnClickListener(v->{recordGlobalChange();canvasView.selectLayer(index);canvasView.toggleLayerLocked();refreshLayers();scheduleAutosave();});row.addView(lock,new LinearLayout.LayoutParams(dp(38),dp(34)));
            View.OnClickListener select=v->{if(canvasView.currentFrame().selectedLayer!=index)recordGlobalChange();canvasView.selectLayer(index);refreshLayers();updateActiveTrackButton();};row.setOnClickListener(select);
            installLayerDrag(row,index,trackLayers,select);
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,dp(48));
            params.setMargins(0,dp(3),0,dp(3));
            layerList.addView(row, params);
        }
        FrameLayer selected = frame.currentLayer();
        int localIndex=Math.max(0,trackLayers.indexOf(frame.selectedLayer));layerStatus.setText("图层 " + (localIndex + 1) + " / " + trackLayers.size() + (selected.locked ? " · 已锁定" : ""));
        if(layerAddButton!=null)layerAddButton.setEnabled(frame.layers.size()<32);if(layerDuplicateButton!=null)layerDuplicateButton.setEnabled(frame.layers.size()<32);if(layerUpButton!=null)layerUpButton.setEnabled(localIndex<trackLayers.size()-1);if(layerDownButton!=null)layerDownButton.setEnabled(localIndex>0);
        if(layerVisibilityButton!=null){layerVisibilityButton.setText(selected.visible?"隐藏":"显示");setButtonIcon(layerVisibilityButton,selected.visible?StudioIconDrawable.Icon.EYE:StudioIconDrawable.Icon.EYE_OFF,StudioDesign.ButtonKind.TERTIARY,15,false);StudioDesign.styleButton(layerVisibilityButton,StudioDesign.ButtonKind.TERTIARY,!selected.visible);}
        if(layerLockButton!=null){layerLockButton.setText(selected.locked?"解锁":"锁定");setButtonIcon(layerLockButton,selected.locked?StudioIconDrawable.Icon.LOCK:StudioIconDrawable.Icon.UNLOCK,StudioDesign.ButtonKind.TERTIARY,15,false);StudioDesign.styleButton(layerLockButton,StudioDesign.ButtonKind.TERTIARY,selected.locked);}
        updatingLayerControls = true;
        layerOpacityBar.setProgress(selected.opacity);
        layerOpacityLabel.setText("图层透明度 " + Math.round(selected.opacity * 100f / 255f) + "%");
        updatingLayerControls = false;
    }

    private void installLayerDrag(View row,int modelIndex,List<Integer> modelIndices,View.OnClickListener click){
        final int layerCount=modelIndices.size(),localModelIndex=Math.max(0,modelIndices.indexOf(modelIndex));
        final Handler handler=new Handler(Looper.getMainLooper());
        final float[] downY={0f};final boolean[] dragging={false};final int displayStart=layerCount-1-localModelIndex;final int[] displayTarget={displayStart};
        final Runnable begin=()->{dragging[0]=true;requestLayerDragInterception(row,true);row.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS);row.setElevation(dp(10));row.animate().scaleX(1.035f).scaleY(1.035f).alpha(.94f).setDuration(120).setInterpolator(StudioDesign.EASE_OUT).withLayer().start();};
        row.setOnTouchListener((v,event)->{
            switch(event.getActionMasked()){
                case MotionEvent.ACTION_DOWN:
                    downY[0]=event.getRawY();displayTarget[0]=displayStart;dragging[0]=false;requestLayerDragInterception(row,true);handler.postDelayed(begin,360);return true;
                case MotionEvent.ACTION_MOVE:
                    float dy=event.getRawY()-downY[0];
                    if(!dragging[0]&&Math.abs(dy)>dp(10)){handler.removeCallbacks(begin);requestLayerDragInterception(row,false);}
                    if(dragging[0]){
                        int nextTarget=Math.max(0,Math.min(layerCount-1,displayStart+Math.round(dy/(float)dp(54))));
                        float min=-displayStart*dp(54),max=(layerCount-1-displayStart)*dp(54);
                        row.setTranslationY(Math.max(min,Math.min(max,dy)));row.setElevation(dp(8));
                        if(nextTarget!=displayTarget[0]){displayTarget[0]=nextTarget;row.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK);for(int i=0;i<layerList.getChildCount();i++){View other=layerList.getChildAt(i);if(other==row)continue;float shift=(nextTarget>displayStart&&i>displayStart&&i<=nextTarget)?-dp(54):(nextTarget<displayStart&&i>=nextTarget&&i<displayStart)?dp(54):0f;if(Math.abs(other.getTranslationY()-shift)>.5f){other.animate().cancel();other.animate().translationY(shift).setDuration(150).setInterpolator(StudioDesign.EASE_OUT).withLayer().start();}}}
                    }
                    return true;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    handler.removeCallbacks(begin);
                    requestLayerDragInterception(row,false);
                    if(dragging[0]){
                        final int finalDisplay=displayTarget[0],modelTarget=modelIndices.get(layerCount-1-finalDisplay);row.animate().cancel();row.animate().translationY((finalDisplay-displayStart)*dp(54)).scaleX(1f).scaleY(1f).alpha(1f).setDuration(150).setInterpolator(StudioDesign.EASE_OUT).withLayer().withEndAction(()->{
                            if(modelTarget!=modelIndex&&canvasView.moveLayerTo(modelIndex,modelTarget)){refreshLayers();refreshCurrentThumbnail();scheduleAutosave();}else{row.setElevation(0);for(int i=0;i<layerList.getChildCount();i++){View child=layerList.getChildAt(i);child.animate().cancel();child.setTranslationY(0);child.setScaleX(1f);child.setScaleY(1f);child.setAlpha(1f);}}
                        }).start();
                    }else if(event.getActionMasked()==MotionEvent.ACTION_UP&&Math.abs(event.getRawY()-downY[0])<dp(10))click.onClick(v);
                    return true;
            }
            return false;
        });
    }

    private void requestLayerDragInterception(View child,boolean disallow){for(ViewParent parent=child.getParent();parent!=null;parent=parent.getParent())parent.requestDisallowInterceptTouchEvent(disallow);}

    private void queueLayerThumbnail(FrameLayer layer,ImageView view,int generation){layerThumbnailExecutor.execute(()->{Bitmap bitmap;try{bitmap=layer.safeThumbnailBitmap(dp(48),dp(34));}catch(Exception ignored){return;}runOnUiThread(()->{if(generation!=layerThumbnailGeneration||!view.isAttachedToWindow()){bitmap.recycle();return;}recycleImageView(view);view.setPadding(0,0,0,0);view.setImageBitmap(bitmap);view.setContentDescription(layer.name+" 缩略图");});});}
    private void refreshCurrentLayerThumbnail(){if(layerInspectorView==null||layerInspectorView.getVisibility()!=View.VISIBLE||layerList==null)return;FrameLayer selected=canvasView.currentFrame().currentLayer();for(int i=0;i<layerList.getChildCount();i++){View row=layerList.getChildAt(i);if(!(row instanceof ViewGroup)||((ViewGroup)row).getChildCount()==0)continue;View first=((ViewGroup)row).getChildAt(0);if(first instanceof ImageView&&first.getTag()==selected){queueLayerThumbnail(selected,(ImageView)first,layerThumbnailGeneration);return;}}}
    private void recycleLayerThumbnails(){if(layerList==null)return;for(int i=0;i<layerList.getChildCount();i++){View row=layerList.getChildAt(i);if(row instanceof ViewGroup&&((ViewGroup)row).getChildCount()>0&&((ViewGroup)row).getChildAt(0) instanceof ImageView)recycleImageView((ImageView)((ViewGroup)row).getChildAt(0));}}

    private void togglePlayback() {
        if (playing) { stopPlayback(); return; }
        clampLoop();
        if (canvasView.currentIndex() < loopStart || canvasView.currentIndex() > loopEnd) selectFrame(loopStart);
        playing = true;canvasView.setPlaybackMode(true);canvasView.setEnabled(false); playButton.setText("暂停");setButtonIcon(playButton,StudioIconDrawable.Icon.PAUSE,StudioDesign.ButtonKind.PRIMARY,17,false);StudioDesign.styleButton(playButton,StudioDesign.ButtonKind.PRIMARY,true);
        playbackHandler.postDelayed(playbackTick, canvasView.currentFrame().durationMs);
    }

    private void stopPlayback() {
        playing = false; playbackHandler.removeCallbacks(playbackTick);
        if (canvasView != null){canvasView.setPlaybackMode(false);canvasView.setEnabled(true);}
        if (playButton != null) {playButton.setText("播放");setButtonIcon(playButton,StudioIconDrawable.Icon.PLAY,StudioDesign.ButtonKind.SECONDARY,17,false);StudioDesign.styleButton(playButton,StudioDesign.ButtonKind.SECONDARY,false);}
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
        StudioDesign.styleInput(input);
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
        StudioDesign.styleInput(input);
        new AlertDialog.Builder(this).setTitle("重命名图层").setView(input).setNegativeButton("取消", null)
                .setPositiveButton("保存", (d, w) -> {
                    String value = input.getText().toString().trim();
                    if (!value.isEmpty()) { recordGlobalChange(); frame.checkpointStructure(); frame.layers.get(index).name = value; }
                    refreshLayers(); scheduleAutosave();
                }).show();
    }

    private void showNewProjectDialog() {
        showProjectModeChoice();
    }

    private EditText numberInput(String hint, String value) {
        EditText input = new EditText(this);
        input.setHint(hint); input.setText(value); input.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        StudioDesign.styleInput(input);LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,dp(StudioDesign.HEIGHT_LARGE));params.setMargins(0,dp(4),0,dp(4));input.setLayoutParams(params);
        return input;
    }

    private void openGifPicker() { openPicker("image/gif", REQUEST_IMPORT_GIF); }
    private void openVideoPicker() { openPicker("video/*", REQUEST_IMPORT_VIDEO); }
    private void openImagePicker() {
        openImagePicker(REQUEST_INSERT_IMAGE);
    }
    private void openImagePicker(int requestCode) {
        stopPlayback(); Intent intent;
        if (Build.VERSION.SDK_INT >= 33) intent = new Intent(MediaStore.ACTION_PICK_IMAGES);
        else intent = new Intent(Intent.ACTION_PICK, MediaStore.Images.Media.EXTERNAL_CONTENT_URI);
        intent.setType("image/*"); startActivityForResult(intent, requestCode);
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
    private void openGifExporter() {
        stopPlayback();int width=canvasView.currentFrame().width(),height=canvasView.currentFrame().height();
        LinearLayout panel=new LinearLayout(this);panel.setOrientation(LinearLayout.VERTICAL);panel.setPadding(dp(20),dp(8),dp(20),0);
        panel.addView(text("兼容模式会保持原比例，降低GIF解码像素量，避免其他软件提示文件过大。",12,MUTED),new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,dp(44)));
        panel.addView(text("导出尺寸",12,MUTED));String[] sizes={"兼容 720p（推荐）","轻量 480p","原始分辨率 "+width+"×"+height};Spinner size=styledSpinner(sizes);panel.addView(size,new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,dp(44)));
        panel.addView(text("导出帧率",12,MUTED));String[] rates={"15 FPS（推荐）","12 FPS","24 FPS","保留原帧时长"};Spinner rate=styledSpinner(rates);panel.addView(rate,new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,dp(44)));
        new AlertDialog.Builder(this).setTitle("GIF 导出设置").setView(panel).setNegativeButton("取消",null).setPositiveButton("选择保存位置",(d,w)->{gifExportShortEdge=size.getSelectedItemPosition()==0?720:size.getSelectedItemPosition()==1?480:0;gifExportTargetFps=rate.getSelectedItemPosition()==0?15:rate.getSelectedItemPosition()==1?12:rate.getSelectedItemPosition()==2?24:0;openSaver("image/gif","帧绘动画_"+stamp()+".gif",REQUEST_EXPORT_GIF);}).show();
    }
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
        if (resultCode != RESULT_OK || data == null || data.getData() == null) {if(projectLibraryImportPending&&(requestCode==REQUEST_IMPORT_GIF||requestCode==REQUEST_IMPORT_VIDEO)){projectLibraryImportPending=false;showProjectBrowser();}if(requestCode==REQUEST_NEW_PAINTING_IMAGE){pendingPaintingProjectName=null;showProjectBrowser();}if(requestCode==REQUEST_IMPORT_GIF||requestCode==REQUEST_IMPORT_VIDEO)timelineTrackImportPending=false;return;}
        Uri uri = data.getData();
        if(requestCode==REQUEST_SAVE_SUBJECT_DIAGNOSTIC){String report=pendingSubjectDiagnostic;if(report==null)return;try(OutputStream output=getContentResolver().openOutputStream(uri,"wt")){if(output==null)throw new IOException("无法打开保存位置");output.write(report.getBytes(StandardCharsets.UTF_8));pendingSubjectDiagnostic=null;toast("选取主体诊断文件已保存");}catch(Exception error){toast("诊断文件保存失败："+safeMessage(error));}return;}
        if(projectLibraryImportPending&&(requestCode==REQUEST_IMPORT_GIF||requestCode==REQUEST_IMPORT_VIDEO)){requestImportedProjectName(uri,requestCode==REQUEST_IMPORT_GIF);return;}
        if (requestCode == REQUEST_OPEN_PROJECT || requestCode == REQUEST_SAVE_PROJECT) rememberProjectUri(uri, data.getFlags());
        if (requestCode == REQUEST_IMPORT_GIF) prepareMediaImport(uri,true);
        else if (requestCode == REQUEST_IMPORT_VIDEO) prepareMediaImport(uri,false);
        else if (requestCode == REQUEST_OPEN_PROJECT) loadProject(uri);
        else if (requestCode == REQUEST_SAVE_PROJECT) saveProject(uri);
        else if (requestCode == REQUEST_EXPORT_GIF) exportGif(uri);
        else if (requestCode == REQUEST_EXPORT_MP4) exportMp4(uri);
        else if (requestCode == REQUEST_EXPORT_CURRENT_PNG) exportCurrentFramePng(uri);
        else if (requestCode == REQUEST_IMPORT_BRUSH) importBrush(uri);
        else if (requestCode == REQUEST_INSERT_IMAGE) insertImage(uri);
        else if (requestCode == REQUEST_NEW_PAINTING_IMAGE) showPaintingImageOptions(uri);
    }

    private void insertImage(Uri uri) {
        final int requiredWidth=canvasView.currentFrame().width(),requiredHeight=canvasView.currentFrame().height();
        setBusy(true,"正在优化并插入图片…");
        new Thread(()->{try{BitmapFactory.Options bounds=new BitmapFactory.Options();bounds.inJustDecodeBounds=true;try(InputStream input=getContentResolver().openInputStream(uri)){BitmapFactory.decodeStream(input,null,bounds);}int sample=1;while(bounds.outWidth/(sample*2)>=requiredWidth&&bounds.outHeight/(sample*2)>=requiredHeight)sample*=2;BitmapFactory.Options options=new BitmapFactory.Options();options.inSampleSize=Math.max(1,sample);options.inPreferredConfig=Bitmap.Config.ARGB_8888;options.inMutable=false;Bitmap bitmap;try(InputStream input=getContentResolver().openInputStream(uri)){bitmap=BitmapFactory.decodeStream(input,null,options);}if(bitmap==null)throw new IllegalArgumentException("图片无法解析");runOnUiThread(()->{try{canvasView.insertImage(bitmap);refreshCurrentThumbnail();scheduleAutosave();showImageTransformPanel();setBusy(false,null);toast("图片已插入当前帧的当前图层");}finally{bitmap.recycle();}});}catch(Exception e){runOnUiThread(()->{setBusy(false,null);toast("插入图片失败："+safeMessage(e));});}},"image-decode").start();
    }

    private void showTextInsertDialog(float x, float y) {
        EditText input=new EditText(this);input.setHint("输入文字（支持换行）");StudioDesign.styleInput(input);input.setSingleLine(false);input.setMinLines(3);input.setGravity(Gravity.TOP|Gravity.START);input.setPadding(dp(12),dp(10),dp(12),dp(10));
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

    private String nextProjectCopyName(String sourceName){String base=sourceName+" 副本";if(!managedProjectFile(base).exists())return base;for(int i=2;;i++){String candidate=base+" "+i;if(!managedProjectFile(candidate).exists())return candidate;}}
    private void copyManagedProject(File source,String sourceName){
        String copyName=nextProjectCopyName(sourceName);File target=managedProjectFile(copyName),sourcePreview=managedPreviewFile(source),targetPreview=managedPreviewFile(target);
        beginCancelableTask("正在复制项目…");showImportProgress("正在复制“"+sourceName+"”…",3);
        new Thread(()->{try{
            copyFileWithProgress(source,target,5,88);
            if(processingCancelled)throw new java.util.concurrent.CancellationException();
            if(sourcePreview.isFile())copyFileWithProgress(sourcePreview,targetPreview,89,97);
            String savedState=getSharedPreferences("project_ui_states",MODE_PRIVATE).getString(projectUiStateKey(source),null);
            if(savedState!=null)getSharedPreferences("project_ui_states",MODE_PRIVATE).edit().putString(projectUiStateKey(target),savedState).apply();
            runOnUiThread(()->{hideImportProgress();setBusy(false,null);toast("已复制为“"+copyName+"”");showProjectBrowser();});
        }catch(java.util.concurrent.CancellationException cancelled){target.delete();targetPreview.delete();runOnUiThread(()->{hideImportProgress();setBusy(false,null);toast("已中断复制");showProjectBrowser();});}
        catch(Exception error){target.delete();targetPreview.delete();runOnUiThread(()->{hideImportProgress();setBusy(false,null);toast("复制项目失败："+safeMessage(error));showProjectBrowser();});}},"project-copy").start();
    }
    private void copyFileWithProgress(File source,File target,int progressStart,int progressEnd)throws IOException{
        long length=Math.max(1,source.length()),copied=0;byte[] buffer=new byte[256*1024];
        try(InputStream input=new BufferedInputStream(new FileInputStream(source),buffer.length);OutputStream output=new java.io.BufferedOutputStream(new FileOutputStream(target),buffer.length)){
            int count;while((count=input.read(buffer))>=0){if(processingCancelled||Thread.currentThread().isInterrupted())throw new java.util.concurrent.CancellationException();output.write(buffer,0,count);copied+=count;updateImportProgress("正在复制项目",progressStart+(int)((progressEnd-progressStart)*Math.min(length,copied)/length));}output.flush();
        }
    }

    private String projectUiStateKey(File file){return "project."+Integer.toHexString(file.getAbsolutePath().hashCode());}
    private void saveCurrentProjectUiState(){if(currentManagedProject==null||canvasView==null)return;try{JSONObject state=new JSONObject();state.put("frame",canvasView.currentIndex());state.put("track",selectedTrackIndex);state.put("tool",canvasView.toolMode().name());state.put("grid",canvasView.gridMode().name());state.put("smooth",canvasView.isSilkySmoothing());state.put("smoothStrength",canvasView.smoothingStrength());state.put("finger",canvasView.isFingerDrawingAllowed());state.put("onion",canvasView.isOnionSkin());state.put("onionPrevious",canvasView.onionPrevious());state.put("onionNext",canvasView.onionNext());state.put("onionAlpha",canvasView.onionAlpha());state.put("referenceAlpha",canvasView.referenceAlpha());state.put("brushes",canvasView.exportBrushProjectState());getSharedPreferences("project_ui_states",MODE_PRIVATE).edit().putString(projectUiStateKey(currentManagedProject),state.toString()).apply();}catch(Exception ignored){}}
    private void restoreProjectUiState(File file){resetProjectUiState();try{String saved=getSharedPreferences("project_ui_states",MODE_PRIVATE).getString(projectUiStateKey(file),"");if(saved.isEmpty())return;JSONObject state=new JSONObject(saved);canvasView.importBrushProjectState(state.optString("brushes",""));try{canvasView.setGridMode(FrameCanvasView.GridMode.valueOf(state.optString("grid","NONE")));}catch(Exception ignored){}canvasView.setSilkySmoothing(state.optBoolean("smooth",false));canvasView.setSmoothingStrength((float)state.optDouble("smoothStrength",1.35));canvasView.setAllowFingerDrawing(state.optBoolean("finger",true));canvasView.setOnionSkin(state.optBoolean("onion",true));canvasView.setOnionRange(state.optInt("onionPrevious",2),state.optInt("onionNext",1));canvasView.setOnionAlpha(state.optInt("onionAlpha",42));canvasView.setReferenceAlpha(state.optInt("referenceAlpha",255));selectedTrackIndex=Math.max(0,Math.min(state.optInt("track",0),trackCount()-1));try{canvasView.setToolMode(FrameCanvasView.ToolMode.valueOf(state.optString("tool","BRUSH")));}catch(Exception ignored){}canvasView.selectFrame(Math.max(0,Math.min(state.optInt("frame",0),canvasView.frames().size()-1)));int trackLayer=firstLayerInTrack(canvasView.currentFrame(),selectedTrackIndex);canvasView.currentFrame().selectedLayer=trackLayer>=0?trackLayer:0;rebuildBrushInspector();updateToolSelection();refreshTimeline();syncPersistentTopStates();}catch(Exception ignored){}}
    private void resetProjectUiState(){canvasView.resetBrushProjectState();canvasView.setToolMode(FrameCanvasView.ToolMode.BRUSH);canvasView.setGridMode(FrameCanvasView.GridMode.NONE);canvasView.setSilkySmoothing(false);canvasView.setSmoothingStrength(1.35f);canvasView.setAllowFingerDrawing(true);canvasView.setOnionSkin(true);canvasView.setOnionRange(2,1);canvasView.setOnionAlpha(42);canvasView.setReferenceAlpha(255);selectedTrackIndex=0;syncPersistentTopStates();}

    private void syncPersistentTopStates(){
        if(canvasView==null)return;
        if(fingerModeButton!=null){boolean finger=canvasView.isFingerDrawingAllowed();fingerModeButton.setText(finger?"手绘开启":"手绘关闭");StudioDesign.styleButton(fingerModeButton,StudioDesign.ButtonKind.TERTIARY,finger);}
        if(onionButton!=null)StudioDesign.styleButton(onionButton,StudioDesign.ButtonKind.TERTIARY,canvasView.isOnionSkin());
    }

    private void showProjectBrowser(){
        if(canvasView!=null)canvasView.clearSessionUndoHistory();
        Dialog dialog=new Dialog(this,android.R.style.Theme_Material_NoActionBar);
        LinearLayout root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setPadding(dp(32),dp(24),dp(32),dp(24));root.setBackgroundColor(StudioDesign.BG_APP);
        LinearLayout header=new LinearLayout(this);header.setOrientation(LinearLayout.VERTICAL);TextView heading=text("项目",22,TEXT);heading.setTypeface(android.graphics.Typeface.create("sans-serif-medium",android.graphics.Typeface.NORMAL));TextView subtitle=text("选择已有项目，或创建新的动画工作区",13,MUTED);header.addView(heading,new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,dp(32)));header.addView(subtitle,new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,dp(24)));root.addView(header,new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,dp(64)));
        GridLayout grid=new GridLayout(this);int screenWidth=getResources().getDisplayMetrics().widthPixels;int columns=Math.max(2,Math.min(5,screenWidth/dp(246)));grid.setColumnCount(columns);grid.setAlignmentMode(GridLayout.ALIGN_BOUNDS);ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.addView(grid);root.addView(scroll,new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,0,1f));
        File[] files=managedProjectDirectory().listFiles((dir,name)->name.endsWith(".framecanvas"));if(files==null)files=new File[0];Arrays.sort(files,(a,b)->Long.compare(b.lastModified(),a.lastModified()));
        if(files.length==0){LinearLayout empty=new LinearLayout(this);empty.setOrientation(LinearLayout.VERTICAL);empty.setGravity(Gravity.CENTER);TextView emptyTitle=text("还没有项目",16,TEXT);emptyTitle.setGravity(Gravity.CENTER);emptyTitle.setTypeface(android.graphics.Typeface.create("sans-serif-medium",android.graphics.Typeface.NORMAL));TextView emptyBody=text("创建空白画布，或从 GIF / 视频开始",13,MUTED);emptyBody.setGravity(Gravity.CENTER);empty.addView(emptyTitle,new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,dp(30)));empty.addView(emptyBody,new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,dp(28)));GridLayout.LayoutParams ep=new GridLayout.LayoutParams();ep.width=Math.max(dp(480),screenWidth-dp(96));ep.height=dp(190);grid.addView(empty,ep);}
        int available=Math.max(dp(440),screenWidth-dp(64));int cardWidth=Math.max(dp(204),available/columns-dp(16));
        for(File file:files){
            String name=file.getName().substring(0,file.getName().length()-12);LinearLayout card=new LinearLayout(this);card.setOrientation(LinearLayout.VERTICAL);card.setPadding(dp(6),dp(6),dp(6),dp(6));card.setBackground(StudioDesign.shape(this,StudioDesign.SURFACE_2,StudioDesign.RADIUS_PANEL,StudioDesign.BORDER,1));card.setFocusable(true);card.setClickable(true);StudioDesign.installPressFeedback(card);
            ImageView cover=new ImageView(this);cover.setScaleType(ImageView.ScaleType.CENTER_INSIDE);cover.setPadding(dp(48),dp(36),dp(48),dp(36));cover.setImageDrawable(new StudioIconDrawable(this,StudioIconDrawable.Icon.FILE,android.content.res.ColorStateList.valueOf(StudioDesign.TEXT_TERTIARY),28));cover.setBackgroundColor(StudioDesign.SURFACE_3);cover.setContentDescription(name+" 项目封面，正在载入");loadProjectCover(file,cover);card.addView(cover,new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,dp(126)));
            LinearLayout caption=new LinearLayout(this);caption.setGravity(Gravity.CENTER_VERTICAL);caption.setPadding(dp(8),dp(2),0,0);LinearLayout textBlock=new LinearLayout(this);textBlock.setOrientation(LinearLayout.VERTICAL);TextView title=text(name,14,TEXT);title.setSingleLine(true);title.setEllipsize(android.text.TextUtils.TruncateAt.END);title.setTypeface(android.graphics.Typeface.create("sans-serif-medium",android.graphics.Typeface.NORMAL));TextView modified=text(new java.text.SimpleDateFormat("MM-dd  HH:mm",Locale.getDefault()).format(new Date(file.lastModified())),11,MUTED);textBlock.addView(title,new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,dp(23)));textBlock.addView(modified,new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,dp(19)));caption.addView(textBlock,new LinearLayout.LayoutParams(0,dp(44),1f));Button duplicate=iconButton(StudioIconDrawable.Icon.COPY,"复制 "+name);caption.addView(duplicate,new LinearLayout.LayoutParams(dp(40),dp(40)));Button delete=iconButton(StudioIconDrawable.Icon.DELETE,"删除 "+name);StudioDesign.styleButton(delete,StudioDesign.ButtonKind.DANGER,false);caption.addView(delete,new LinearLayout.LayoutParams(dp(40),dp(40)));card.addView(caption);
            View.OnClickListener open=v->{dialog.dismiss();loadManagedProject(file,name);};card.setOnClickListener(open);cover.setOnClickListener(open);title.setOnClickListener(open);duplicate.setOnClickListener(v->{dialog.dismiss();copyManagedProject(file,name);});delete.setOnClickListener(v->new AlertDialog.Builder(this).setTitle("删除项目").setMessage("确定删除“"+name+"”吗？此操作无法撤销。").setNegativeButton("取消",null).setPositiveButton("删除",(d,w)->{file.delete();managedPreviewFile(file).delete();dialog.dismiss();showProjectBrowser();}).show());GridLayout.LayoutParams cp=new GridLayout.LayoutParams();cp.width=cardWidth;cp.height=dp(184);cp.setMargins(dp(8),dp(8),dp(8),dp(8));grid.addView(card,cp);
        }
        LinearLayout footer=new LinearLayout(this);footer.setGravity(Gravity.CENTER_VERTICAL|Gravity.END);footer.setPadding(0,dp(12),0,0);Button create=toolbarButton("新建项目",StudioIconDrawable.Icon.PLUS,StudioDesign.ButtonKind.PRIMARY);footer.addView(create,new LinearLayout.LayoutParams(dp(160),dp(44)));root.addView(footer,new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,dp(64)));create.setOnClickListener(v->{dialog.dismiss();showProjectModeChoice();});dialog.setContentView(root);dialog.setCancelable(false);dialog.show();Window window=dialog.getWindow();if(window!=null){window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT,ViewGroup.LayoutParams.MATCH_PARENT);window.setStatusBarColor(StudioDesign.BG_APP);window.setNavigationBarColor(StudioDesign.BG_APP);}
    }

    private void showManagedNewProjectDialog(String mode){LinearLayout content=new LinearLayout(this);content.setOrientation(LinearLayout.VERTICAL);content.setPadding(dp(24),dp(8),dp(24),dp(4));EditText name=new EditText(this);name.setHint("项目名称");name.setText(nextDefaultProjectName());StudioDesign.styleInput(name);String[] presets={"1920 × 1080 · 16:9","1280 × 720 · 16:9","1080 × 1080 · 1:1","2048 × 1536 · 4:3","1080 × 1350 · 4:5","自定义"};Spinner resolution=styledSpinner(presets);EditText width=numberInput("宽度","1920"),height=numberInput("高度","1080");resolution.setOnItemSelectedListener(new SimpleItemSelectedListener(p->{int[][] sizes={{1920,1080},{1280,720},{1080,1080},{2048,1536},{1080,1350}};if(p<sizes.length){width.setText(String.valueOf(sizes[p][0]));height.setText(String.valueOf(sizes[p][1]));}}));content.addView(name,new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,dp(44)));LinearLayout.LayoutParams resolutionParams=new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,dp(44));resolutionParams.setMargins(0,dp(8),0,dp(4));content.addView(resolution,resolutionParams);content.addView(width);content.addView(height);new AlertDialog.Builder(this).setTitle(MODE_PAINTING.equals(mode)?"创建绘画项目":"创建动画项目").setView(content).setNegativeButton("返回",(d,w)->showProjectModeChoice()).setPositiveButton("创建",(d,w)->{try{String projectName=name.getText().toString().trim();int cw=Integer.parseInt(width.getText().toString()),ch=Integer.parseInt(height.getText().toString());if(projectName.isEmpty()||cw<64||ch<64||cw>4096||ch>4096||(long)cw*ch>12_000_000L){toast("请填写名称和有效画布尺寸");showProjectBrowser();return;}File file=managedProjectFile(projectName);if(file.exists()){toast("项目名称已经存在");showProjectBrowser();return;}resetProjectUiState();List<AnimationFrame> frames=new ArrayList<>();AnimationFrame frame=new AnimationFrame(cw,ch);frame.durationMs=defaultDuration();frames.add(frame);canvasView.setFrames(frames);loopStart=loopEnd=0;currentProjectName=projectName;currentManagedProject=file;applyProjectMode(mode);refreshTimeline();saveManagedProject(file,true);}catch(Exception e){toast("无法创建项目");showProjectBrowser();}}).show();}

    private void showProjectImportChoice(){new AlertDialog.Builder(this).setTitle("导入为新项目").setItems(new String[]{"导入 GIF","导入视频"},(d,which)->{projectLibraryImportPending=true;if(which==0)openGifPicker();else openVideoPicker();}).setNegativeButton("返回",(d,w)->showProjectBrowser()).show();}
    private void requestImportedProjectName(Uri uri,boolean gif){EditText name=new EditText(this);name.setText(nextDefaultProjectName());name.setSelectAllOnFocus(true);StudioDesign.styleInput(name);new AlertDialog.Builder(this).setTitle("输入项目名称").setView(name).setNegativeButton("返回",(d,w)->{projectLibraryImportPending=false;showProjectBrowser();}).setPositiveButton("开始导入",(d,w)->{String value=name.getText().toString().trim();if(value.isEmpty())value=nextDefaultProjectName();if(managedProjectFile(value).exists()){toast("项目名称已经存在");projectLibraryImportPending=false;showProjectBrowser();return;}newProjectImportResetPending=true;pendingManagedImportName=value;projectLibraryImportPending=false;prepareMediaImport(uri,gif);}).show();}

    private void loadProjectCover(File file,ImageView view){File preview=managedPreviewFile(file);Bitmap ready=BitmapFactory.decodeFile(preview.getAbsolutePath());if(ready!=null){applyProjectCover(view,ready);return;}thumbnailExecutor.execute(()->{List<AnimationFrame> frames=null;try(InputStream input=new FileInputStream(file)){ProjectIO.Project project=ProjectIO.load(input);frames=project.frames;Bitmap composite=frames.get(0).composite(StudioDesign.SURFACE_2);Bitmap cover=scaleProjectCover(composite);composite.recycle();try(OutputStream output=new FileOutputStream(preview)){cover.compress(Bitmap.CompressFormat.PNG,100,output);}runOnUiThread(()->applyProjectCover(view,cover));}catch(Exception ignored){runOnUiThread(()->view.setContentDescription("项目封面载入失败"));}finally{if(frames!=null)ProjectIO.recycle(frames);}});}
    private void applyProjectCover(ImageView view,Bitmap cover){view.setPadding(0,0,0,0);view.setScaleType(ImageView.ScaleType.CENTER_CROP);view.setImageBitmap(cover);view.setContentDescription("项目封面");}
    private Bitmap scaleProjectCover(Bitmap source){int width=480,height=270;Bitmap output=Bitmap.createBitmap(width,height,Bitmap.Config.ARGB_8888);Canvas canvas=new Canvas(output);canvas.drawColor(StudioDesign.SURFACE_2);float scale=Math.min((float)width/source.getWidth(),(float)height/source.getHeight());float w=source.getWidth()*scale,h=source.getHeight()*scale;Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);canvas.drawBitmap(source,null,new android.graphics.RectF((width-w)/2f,(height-h)/2f,(width+w)/2f,(height+h)/2f),paint);return output;}

    private void saveManagedProjectCommand(){if(currentManagedProject!=null){saveManagedProject(currentManagedProject,true);return;}EditText input=new EditText(this);input.setHint("项目名称");StudioDesign.styleInput(input);new AlertDialog.Builder(this).setTitle("保存项目").setView(input).setNegativeButton("取消",null).setPositiveButton("保存",(d,w)->{String name=input.getText().toString().trim();if(name.isEmpty()){toast("请输入项目名称");return;}File file=managedProjectFile(name);if(file.exists()){toast("项目名称已经存在");return;}currentProjectName=name;currentManagedProject=file;saveManagedProject(file,true);}).show();}

    private void saveManagedProject(File file,boolean notify){beginCancelableTask("正在保存项目…");showImportProgress("正在准备保存项目…",2);List<AnimationFrame> source=new ArrayList<>(canvasView.frames());updateImportProgress("正在准备保存项目",8);int saveFps=fps,saveStart=loopStart,saveEnd=loopEnd;new Thread(()->{File temporary=new File(file.getParentFile(),file.getName()+".tmp");try(OutputStream output=new FileOutputStream(temporary)){writeManagedPreview(file,source.get(0));ProjectIO.save(output,source,saveFps,saveStart,saveEnd,p->{if(processingCancelled)throw new java.util.concurrent.CancellationException();updateImportProgress("正在保存项目",p);});if(processingCancelled)throw new java.util.concurrent.CancellationException();if(file.exists()&&!file.delete())throw new IllegalStateException("无法覆盖项目");if(!temporary.renameTo(file))throw new IllegalStateException("无法完成保存");runOnUiThread(()->{hideImportProgress();setBusy(false,null);canvasView.invalidate();if(notify)toast("项目“"+currentProjectName+"”已保存");});}catch(java.util.concurrent.CancellationException e){runOnUiThread(()->{hideImportProgress();setBusy(false,null);toast("已中断保存，原项目未被覆盖");});}catch(Exception e){runOnUiThread(()->failBusy("项目保存失败："+safeMessage(e)));}finally{if(temporary.exists())temporary.delete();}},"managed-project-save").start();}

    private void writeManagedPreview(File project,AnimationFrame frame)throws Exception{Bitmap composite=frame.composite(StudioDesign.SURFACE_2);Bitmap cover=scaleProjectCover(composite);composite.recycle();try(OutputStream output=new FileOutputStream(managedPreviewFile(project))){if(!cover.compress(Bitmap.CompressFormat.PNG,100,output))throw new IllegalStateException("无法保存项目封面");}finally{cover.recycle();}}

    private void loadManagedProject(File file,String name){saveCurrentProjectUiState();setBusy(true,"正在打开项目…");showImportProgress("正在读取项目…",5);new Thread(()->{try(InputStream input=new FileInputStream(file)){updateImportProgress("正在解析项目",24);ProjectIO.Project project=ProjectIO.load(input);updateImportProgress("正在恢复画布与图层",88);runOnUiThread(()->{currentManagedProject=file;currentProjectName=name;applyProject(project,"项目“"+name+"”已打开");restoreProjectUiState(file);hideImportProgress();});}catch(Exception e){runOnUiThread(()->{hideImportProgress();failBusy("项目打开失败："+safeMessage(e));showProjectBrowser();});}},"managed-project-load").start();}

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

    private void showProjectModeChoice(){
        LinearLayout root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setPadding(dp(28),dp(24),dp(28),dp(22));root.setBackgroundColor(StudioDesign.BG_APP);
        TextView heading=text("选择创作工作区",24,TEXT);heading.setTypeface(android.graphics.Typeface.create("sans-serif-medium",0));root.addView(heading,new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,dp(44)));root.addView(text("绘画模式专注单幅作品；动画模式保留完整的 1.0.2 时间线。",13,MUTED),new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,dp(38)));
        LinearLayout cards=new LinearLayout(this);root.addView(cards,new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,0,1f));final AlertDialog[] holder=new AlertDialog[1];View painting=buildProjectModeCard(false,()->holder[0].dismiss()),animation=buildProjectModeCard(true,()->holder[0].dismiss());LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,ViewGroup.LayoutParams.MATCH_PARENT,1f);lp.setMargins(0,dp(8),dp(8),dp(4));cards.addView(painting,lp);LinearLayout.LayoutParams rp=new LinearLayout.LayoutParams(0,ViewGroup.LayoutParams.MATCH_PARENT,1f);rp.setMargins(dp(8),dp(8),0,dp(4));cards.addView(animation,rp);
        Button back=toolbarButton("返回项目库",StudioIconDrawable.Icon.LEFT,StudioDesign.ButtonKind.TERTIARY);back.setOnClickListener(v->{holder[0].dismiss();showProjectBrowser();});root.addView(back,new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,dp(44)));AlertDialog dialog=new AlertDialog.Builder(this).setView(root).create();holder[0]=dialog;dialog.setOnCancelListener(d->showProjectBrowser());dialog.show();if(dialog.getWindow()!=null){dialog.getWindow().setLayout(Math.min(dp(900),getResources().getDisplayMetrics().widthPixels-dp(48)),Math.min(dp(590),getResources().getDisplayMetrics().heightPixels-dp(56)));dialog.getWindow().setBackgroundDrawable(StudioDesign.shape(this,StudioDesign.BG_APP,StudioDesign.RADIUS_PANEL,StudioDesign.BORDER_STRONG,1));}
    }

    private View buildProjectModeCard(boolean animation,Runnable dismiss){LinearLayout card=new LinearLayout(this);card.setOrientation(LinearLayout.VERTICAL);card.setPadding(dp(22),dp(20),dp(22),dp(18));card.setBackground(StudioDesign.shape(this,StudioDesign.SURFACE_2,StudioDesign.RADIUS_PANEL,animation?StudioDesign.ACCENT:StudioDesign.BORDER_STRONG,animation?2:1));card.setElevation(dp(3));ImageView icon=new ImageView(this);icon.setPadding(dp(10),dp(10),dp(10),dp(10));icon.setImageDrawable(new StudioIconDrawable(this,animation?StudioIconDrawable.Icon.PLAY:StudioIconDrawable.Icon.BRUSH,android.content.res.ColorStateList.valueOf(animation?ACCENT:TEXT),28));card.addView(icon,new LinearLayout.LayoutParams(dp(54),dp(54)));TextView title=text(animation?"动画模式":"绘画模式",20,TEXT);title.setTypeface(android.graphics.Typeface.create("sans-serif-medium",0));card.addView(title,new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,dp(40)));card.addView(text(animation?"逐帧、多轨时间线、洋葱皮，并支持 GIF / 视频导入。":"单画布多图层绘制，可从原图或优化图片开始。",13,MUTED),new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,dp(70)));String[] features=animation?new String[]{"时间线与多轨道","GIF / 视频素材","播放、洋葱皮与导出"}:new String[]{"纯净单画布工作区","图片原图或优化导入","完整图层、笔刷与变形"};for(String feature:features)card.addView(text("✓  "+feature,12,TEXT),new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,dp(34)));card.addView(new Space(this),new LinearLayout.LayoutParams(1,0,1f));Button blank=toolbarButton("创建空白画布",StudioIconDrawable.Icon.PLUS,StudioDesign.ButtonKind.PRIMARY);blank.setOnClickListener(v->{dismiss.run();showManagedNewProjectDialog(animation?MODE_ANIMATION:MODE_PAINTING);});card.addView(blank,new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,dp(44)));Button imported=toolbarButton(animation?"导入 GIF / 视频":"从图片开始",StudioIconDrawable.Icon.IMPORT,StudioDesign.ButtonKind.SECONDARY);imported.setOnClickListener(v->{dismiss.run();if(animation)showProjectImportChoice();else requestPaintingProjectName();});LinearLayout.LayoutParams ip=new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,dp(42));ip.setMargins(0,dp(8),0,0);card.addView(imported,ip);return card;}

    private void requestPaintingProjectName(){EditText name=new EditText(this);name.setText(nextDefaultProjectName());name.setSelectAllOnFocus(true);StudioDesign.styleInput(name);new AlertDialog.Builder(this).setTitle("图片项目名称").setView(name).setNegativeButton("返回",(d,w)->showProjectModeChoice()).setPositiveButton("选择图片",(d,w)->{String value=name.getText().toString().trim();if(value.isEmpty())value=nextDefaultProjectName();if(managedProjectFile(value).exists()){toast("项目名称已经存在");showProjectBrowser();return;}pendingPaintingProjectName=value;openImagePicker(REQUEST_NEW_PAINTING_IMAGE);}).show();}
    private void showPaintingImageOptions(Uri uri){new AlertDialog.Builder(this).setTitle("图片导入方式").setItems(new String[]{"保持原图 · 不压缩","优化尺寸 · 最长边不超过 2048"},(d,which)->createPaintingProjectFromImage(uri,which==1)).setNegativeButton("取消",(d,w)->{pendingPaintingProjectName=null;showProjectBrowser();}).show();}
    private void createPaintingProjectFromImage(Uri uri,boolean compress){
        final String name=pendingPaintingProjectName;pendingPaintingProjectName=null;if(name==null){showProjectBrowser();return;}setBusy(true,"正在导入图片…");
        new Thread(()->{Bitmap decoded=null,source=null,bitmap=null;try{
            int orientation=readImageOrientation(uri);
            try(InputStream input=getContentResolver().openInputStream(uri)){decoded=BitmapFactory.decodeStream(input);}
            if(decoded==null)throw new IllegalArgumentException("图片无法解析");source=applyImageOrientation(decoded,orientation);if(source!=decoded){decoded.recycle();decoded=null;}
            int width=source.getWidth(),height=source.getHeight();if(!compress&&(width>4096||height>4096||(long)width*height>12_000_000L))throw new IllegalArgumentException("原图超过安全上限，请选择优化尺寸");float scale=compress?Math.min(1f,Math.min(2048f/Math.max(width,height),(float)Math.sqrt(12_000_000d/((double)width*height)))):1f;int tw=Math.max(64,Math.round(width*scale)),th=Math.max(64,Math.round(height*scale));bitmap=(tw==width&&th==height)?source:Bitmap.createScaledBitmap(source,tw,th,true);AnimationFrame frame=new AnimationFrame(tw,th);new Canvas(frame.layers.get(0).editBitmap()).drawBitmap(bitmap,0,0,new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG));List<AnimationFrame> frames=new ArrayList<>();frames.add(frame);File file=managedProjectFile(name);runOnUiThread(()->{resetProjectUiState();canvasView.setFrames(frames);loopStart=loopEnd=0;currentProjectName=name;currentManagedProject=file;applyProjectMode(MODE_PAINTING);refreshTimeline();saveManagedProject(file,true);});
        }catch(Exception e){runOnUiThread(()->{failBusy("图片导入失败："+safeMessage(e));showProjectBrowser();});}finally{if(bitmap!=null&&bitmap!=source)bitmap.recycle();if(source!=null)source.recycle();if(decoded!=null&&!decoded.isRecycled())decoded.recycle();}},"painting-image-import").start();
    }
    private int readImageOrientation(Uri uri){try(InputStream input=getContentResolver().openInputStream(uri)){if(input==null)return ExifInterface.ORIENTATION_NORMAL;return new ExifInterface(input).getAttributeInt(ExifInterface.TAG_ORIENTATION,ExifInterface.ORIENTATION_NORMAL);}catch(Exception ignored){return ExifInterface.ORIENTATION_NORMAL;}}
    private static Bitmap applyImageOrientation(Bitmap source,int orientation){android.graphics.Matrix matrix=new android.graphics.Matrix();switch(orientation){case ExifInterface.ORIENTATION_FLIP_HORIZONTAL:matrix.setScale(-1,1);break;case ExifInterface.ORIENTATION_ROTATE_180:matrix.setRotate(180);break;case ExifInterface.ORIENTATION_FLIP_VERTICAL:matrix.setScale(1,-1);break;case ExifInterface.ORIENTATION_TRANSPOSE:matrix.setRotate(90);matrix.postScale(-1,1);break;case ExifInterface.ORIENTATION_ROTATE_90:matrix.setRotate(90);break;case ExifInterface.ORIENTATION_TRANSVERSE:matrix.setRotate(-90);matrix.postScale(-1,1);break;case ExifInterface.ORIENTATION_ROTATE_270:matrix.setRotate(-90);break;default:return source;}return Bitmap.createBitmap(source,0,0,source.getWidth(),source.getHeight(),matrix,true);}

    private static final class MediaImportOptions {
        int width, height, fps, sourceWidth, sourceHeight, sourceFps, sourceFrames, durationMs, sourceRotation;
    }

    private void prepareMediaImport(Uri uri, boolean gif) {
        setBusy(true, "正在读取素材信息…");
        new Thread(() -> {
            try {
                MediaImportOptions info = new MediaImportOptions();
                if (gif) {
                    int[] size; try(InputStream input=getContentResolver().openInputStream(uri)){if(input==null)throw new IllegalStateException("无法读取 GIF");size=GifTimeline.dimensions(input);}
                    GifTimeline timeline;try(InputStream input=getContentResolver().openInputStream(uri)){if(input==null)throw new IllegalStateException("无法读取 GIF");timeline=GifTimeline.parse(input);}
                    info.sourceWidth=size[0];info.sourceHeight=size[1];info.sourceFrames=Math.max(1,timeline.timesMs.length);int duration=0;for(int delay:timeline.delaysMs)duration+=delay;info.durationMs=Math.max(1,duration);info.sourceFps=Math.max(1,Math.round(info.sourceFrames*1000f/info.durationMs));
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
        String[] presets={
                "保持原始分辨率",
                automaticPresetLabel("1080p",automaticSizes[1],info),
                automaticPresetLabel("720p",automaticSizes[2],info),
                automaticPresetLabel("360p",automaticSizes[3],info),
                "自定义分辨率"
        };Spinner preset=styledSpinner(presets);panel.addView(preset,new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,dp(44)));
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

    private void cancelMediaImport(){timelineTrackImportPending=false;pendingTrackImportIndex=-1;if(newProjectImportResetPending){newProjectImportResetPending=false;pendingManagedImportName=null;showProjectBrowser();}}

    private void importGif(Uri uri, MediaImportOptions options) {
        writeImportTrace("START",uri,options,null);
        setBusy(true, "正在拆分 GIF…");
        showImportProgress("正在读取原始 GIF…", 2);
        new Thread(() -> {
            List<AnimationFrame> imported = new ArrayList<>();
            File sourceFile=null;
            try (InputStream input = getContentResolver().openInputStream(uri)) {
                if (input == null) throw new IllegalStateException("无法读取文件");
                writeImportTrace("STREAM_TO_DISK",uri,options,null);
                sourceFile=FrameDiskCache.writeSource(input,".gif",1024L*1024L*1024L);
                writeImportTrace("GIF_HEADER_AND_TIMELINE size="+sourceFile.length(),uri,options,null);
                updateImportProgress("正在解析全部帧", 35);
                int[] sourceSize;try(InputStream headerInput=new BufferedInputStream(new FileInputStream(sourceFile),64*1024)){sourceSize=GifTimeline.dimensions(headerInput);}
                int width = options.width, height = options.height;
                GifTimeline timeline = GifTimeline.parse(sourceFile);
                int duration=0;for(int delay:timeline.delaysMs)duration+=delay;duration=Math.max(1,duration);
                boolean preserveTiming=options.fps==options.sourceFps;
                int count = preserveTiming&&timeline.timesMs.length>0?timeline.timesMs.length:Math.max(1,(int)Math.ceil(duration*options.fps/1000d));
                writeImportTrace("CREATE_SHARED_SOURCE frames="+count+" duration="+duration,uri,options,null);
                // Decode sequentially before applying to UI. Keeping Android Movie attached to
                // the timeline retains the complete animation while thumbnails are rendered.
                Movie gifMovie;try(InputStream movieInput=new BufferedInputStream(new FileInputStream(sourceFile),64*1024)){gifMovie=Movie.decodeStream(movieInput);}
                if(gifMovie==null)throw new IOException("GIF 无法解码");
                for (int i = 0; i < count; i++) {
                    AnimationFrame frame = new AnimationFrame(width, height);
                    frame.durationMs = preserveTiming&&timeline.delaysMs.length==count?timeline.delaysMs[i]:Math.max(10,Math.round(1000f/options.fps));
                    int timeMs = preserveTiming&&timeline.timesMs.length==count?timeline.timesMs[i]:(count==1?0:(int)((long)i*duration/count));
                    Bitmap decoded=renderGifFrame(gifMovie,timeMs,width,height);
                    try{frame.layers.get(0).setCacheFile(FrameDiskCache.writeRaw(decoded));}finally{decoded.recycle();}
                    imported.add(frame);
                    if(i%Math.max(1,count/20)==0)writeImportTrace("INDEX_FRAME="+i+"/"+count,uri,options,null);
                    if (i % Math.max(1, count / 30) == 0) updateImportProgress("正在建立无损帧索引", 40 + i * 55 / count);
                }
                gifMovie=null;
                System.gc();
                FrameDiskCache.delete(sourceFile);sourceFile=null;
                writeImportTrace("APPLY_TO_UI_DISK_BACKED frames="+imported.size(),uri,options,null);
                runOnUiThread(() -> {
                    try {
                        fps=options.fps;
                        acceptImported(imported, "已导入 " + imported.size() + " 个 GIF 帧");
                        clearImportTrace();
                    } catch (Throwable uiError) {
                        writeImportTrace("APPLY_TO_UI_FAILURE frames="+imported.size(),uri,options,uiError);
                        failBusy("GIF 应用到工程失败：" + safeMessage(uiError));
                    }
                });
            } catch (Throwable e) { writeImportTrace("CAUGHT_FAILURE",uri,options,e);ProjectIO.recycle(imported);FrameDiskCache.delete(sourceFile);runOnUiThread(() -> failBusy("GIF 导入失败：" + safeMessage(e))); }
        }, "gif-import").start();
    }

    private static Bitmap renderGifFrame(Movie movie,int timeMs,int width,int height){
        Bitmap output=Bitmap.createBitmap(width,height,Bitmap.Config.ARGB_8888);Canvas canvas=new Canvas(output);canvas.drawColor(Color.WHITE);
        int sourceWidth=Math.max(1,movie.width()),sourceHeight=Math.max(1,movie.height());float scale=Math.min(width/(float)sourceWidth,height/(float)sourceHeight);
        Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG|Paint.DITHER_FLAG);canvas.save();canvas.translate((width-sourceWidth*scale)/2f,(height-sourceHeight*scale)/2f);canvas.scale(scale,scale);movie.setTime(Math.max(0,timeMs));movie.draw(canvas,0,0,paint);canvas.restore();return output;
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
                    frame.durationMs = Math.max(10,Math.round(1000f/options.fps));frame.layers.get(0).setBitmap(reference);imported.add(frame);
                    pendingWrites.add(cacheWorkers.submit(frame.layers.get(0)::cacheAndRelease));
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
        if(newProjectImportResetPending){resetProjectUiState();newProjectImportResetPending=false;applyProjectMode(MODE_ANIMATION);} recordGlobalChange(); canvasView.setFrames(imported); loopStart = 0; loopEnd = imported.size() - 1;
        hideImportProgress(); setBusy(false, null); refreshTimeline(); scheduleAutosave(); toast(message);
        if(pendingManagedImportName!=null){currentProjectName=pendingManagedImportName;currentManagedProject=managedProjectFile(currentProjectName);pendingManagedImportName=null;saveManagedProject(currentManagedProject,true);}
    }

    private void insertImportedIntoTrack(List<AnimationFrame> imported, String message) {
        timelineTrackImportPending=false;
        final int importTrack=Math.max(0,pendingTrackImportIndex>=0?pendingTrackImportIndex:selectedTrackIndex);pendingTrackImportIndex=-1;
        int start=canvasView.currentIndex(),tracks=Math.max(trackCount(),importTrack+1);
        int canvasWidth=canvasView.currentFrame().width(),canvasHeight=canvasView.currentFrame().height();
        while(canvasView.frames().size()<start+imported.size()){
            AnimationFrame frame=new AnimationFrame(canvasWidth,canvasHeight);frame.durationMs=Math.max(10,Math.round(1000f/fps));
            for(int track=1;track<tracks;track++){FrameLayer layer=new FrameLayer("图层 1",canvasWidth,canvasHeight);layer.trackId=track;frame.layers.add(layer);}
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
                for(int track=0;track<tracks;track++)if(firstLayerInTrack(target,track)<0){FrameLayer layer=new FrameLayer("图层 1",canvasWidth,canvasHeight);layer.trackId=track;target.layers.add(layer);}
                Bitmap source=incoming.composite(Color.TRANSPARENT);incoming.cacheAndRelease();
                int destinationIndex=firstLayerInTrack(target,importTrack);Bitmap destination=target.layers.get(destinationIndex).editBitmap();destination.eraseColor(Color.TRANSPARENT);
                float scale=Math.min((float)canvasWidth/source.getWidth(),(float)canvasHeight/source.getHeight()),w=source.getWidth()*scale,h=source.getHeight()*scale;
                new Canvas(destination).drawBitmap(source,null,new android.graphics.RectF((canvasWidth-w)/2f,(canvasHeight-h)/2f,(canvasWidth+w)/2f,(canvasHeight+h)/2f),paint);source.recycle();
                target.durationMs=incoming.durationMs;target.selectedLayer=destinationIndex;target.invalidatePreview();
                position[0]++;updateImportProgress("正在逐帧写入轨道",Math.min(98,5+position[0]*93/imported.size()));
                insertionHandler.post(this);
            }catch(Throwable error){ProjectIO.recycle(imported);failBusy("轨道素材插入失败："+safeMessage(error));}
        }});
    }

    private void saveProject(Uri uri) {
        setBusy(true, "正在保存分层工程…");
        showImportProgress("正在准备保存项目…", 2);
        List<AnimationFrame> copy = new ArrayList<>(canvasView.frames());
        updateImportProgress("正在准备保存项目", 8);
        int saveFps = fps, saveStart = loopStart, saveEnd = loopEnd;
        new Thread(() -> {
            try (OutputStream output = getContentResolver().openOutputStream(uri)) {
                if (output == null) throw new IllegalStateException("无法创建工程文件");
                ProjectIO.save(output, copy, saveFps, saveStart, saveEnd, p -> updateImportProgress("正在保存项目", p));
                runOnUiThread(() -> { hideImportProgress(); setBusy(false, null); toast("分层工程已保存"); });
            } catch (Exception e) { runOnUiThread(() -> failBusy("保存失败：" + safeMessage(e))); }
            finally { runOnUiThread(canvasView::invalidate); }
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
        applyProjectMode(project.mode); setBusy(false, null); refreshTimeline(); toast(message);
    }

    private void exportCurrentFramePng(Uri uri){
        beginCancelableTask("正在导出当前帧 PNG…");showImportProgress("正在合成当前帧…",10);
        Bitmap frame;
        try{frame=canvasView.currentFrame().composite(Color.TRANSPARENT);}catch(Throwable error){failBusy("当前帧合成失败："+safeMessage(error));return;}
        new Thread(()->{
            try(OutputStream output=getContentResolver().openOutputStream(uri)){
                if(output==null)throw new IOException("无法创建 PNG 文件");
                if(processingCancelled)throw new java.util.concurrent.CancellationException();updateImportProgress("正在写入 PNG",55);
                if(!frame.compress(Bitmap.CompressFormat.PNG,100,output))throw new IOException("PNG 编码失败");output.flush();
                if(processingCancelled)throw new java.util.concurrent.CancellationException();
                runOnUiThread(()->{hideImportProgress();setBusy(false,null);toast("当前帧 PNG 已保存");});
            }catch(java.util.concurrent.CancellationException cancelled){runOnUiThread(()->{hideImportProgress();setBusy(false,null);toast("已中断 PNG 导出");});}
            catch(Exception error){runOnUiThread(()->failBusy("PNG 导出失败："+safeMessage(error)));}
            finally{frame.recycle();}
        },"png-frame-export").start();
    }

    private void exportGif(Uri uri) {
        beginCancelableTask("正在合成 GIF…");
        showImportProgress("正在准备导出 GIF…", 2);
        List<AnimationFrame> copy = ProjectIO.snapshot(canvasView.frames());
        final int exportShortEdge=gifExportShortEdge,exportTargetFps=gifExportTargetFps;
        new Thread(() -> {
            try (OutputStream output = getContentResolver().openOutputStream(uri)) {
                if (output == null) throw new IllegalStateException("无法创建 GIF 文件");
                int[] dimensions=gifExportDimensions(copy.get(0).width(),copy.get(0).height(),exportShortEdge);List<Integer> exportIndices=new ArrayList<>(),exportDelays=new ArrayList<>();buildGifExportSchedule(copy,exportTargetFps,exportIndices,exportDelays);
                try (GifEncoder encoder = new GifEncoder(output, dimensions[0], dimensions[1], exportTargetFps>0?exportTargetFps:fps)) {
                    for (int i = 0; i < exportIndices.size(); i++) {
                        if(processingCancelled)throw new java.util.concurrent.CancellationException();
                        AnimationFrame frame = copy.get(exportIndices.get(i));Bitmap composite=frame.composite(Color.WHITE),encoded=composite;
                        if(composite.getWidth()!=dimensions[0]||composite.getHeight()!=dimensions[1])encoded=Bitmap.createScaledBitmap(composite,dimensions[0],dimensions[1],true);
                        encoder.writeFrame(encoded,exportDelays.get(i));if(encoded!=composite)encoded.recycle();composite.recycle();frame.cacheAndRelease();
                        updateImportProgress("正在导出 GIF", 5 + (i + 1) * 93 / exportIndices.size());
                    }
                }
                runOnUiThread(() -> { hideImportProgress(); setBusy(false, null); toast("GIF 已保存"); });
            } catch (java.util.concurrent.CancellationException e) { runOnUiThread(() -> {hideImportProgress();setBusy(false,null);toast("已中断 GIF 导出");}); }
            catch (Exception e) { runOnUiThread(() -> failBusy("GIF 导出失败：" + safeMessage(e))); }
            finally { ProjectIO.recycle(copy); }
        }, "gif-export").start();
    }

    private static int[] gifExportDimensions(int width,int height,int shortEdge){if(shortEdge<=0)return new int[]{width,height};float scale=Math.min(1f,shortEdge/(float)Math.min(width,height));int longLimit=shortEdge>=720?1280:854;scale=Math.min(scale,longLimit/(float)Math.max(width,height));return new int[]{Math.max(1,Math.round(width*scale)),Math.max(1,Math.round(height*scale))};}
    private static void buildGifExportSchedule(List<AnimationFrame> frames,int targetFps,List<Integer> indices,List<Integer> delays){if(targetFps<=0){for(int i=0;i<frames.size();i++){indices.add(i);delays.add(Math.max(20,frames.get(i).durationMs));}return;}int total=0;for(AnimationFrame frame:frames)total+=Math.max(20,frame.durationMs);int interval=Math.max(20,Math.round(1000f/targetFps)),time=0,source=0,sourceEnd=Math.max(20,frames.get(0).durationMs);while(time<total){int duration=Math.min(interval,total-time),sample=Math.min(total-1,time+duration/2);while(source<frames.size()-1&&sample>=sourceEnd){source++;sourceEnd+=Math.max(20,frames.get(source).durationMs);}if(!indices.isEmpty()&&indices.get(indices.size()-1)==source)delays.set(delays.size()-1,delays.get(delays.size()-1)+duration);else{indices.add(source);delays.add(duration);}time+=duration;}}

    private void exportMp4(Uri uri) {
        beginCancelableTask("正在编码 MP4…");
        showImportProgress("正在启动硬件编码器…", 2);
        List<AnimationFrame> exportFrames = new ArrayList<>(canvasView.frames());
        int exportFps = fps;
        new Thread(() -> {
            try (ParcelFileDescriptor file = getContentResolver().openFileDescriptor(uri, "rw")) {
                if (file == null) throw new IllegalStateException("无法创建 MP4 文件");
                Mp4Encoder.encode(file.getFileDescriptor(), exportFrames, exportFps,
                        p -> {if(processingCancelled)throw new java.util.concurrent.CancellationException();updateImportProgress("正在高速导出 MP4", p);});
                runOnUiThread(() -> { hideImportProgress(); setBusy(false, null); toast("MP4 已保存"); });
            } catch (java.util.concurrent.CancellationException e) { runOnUiThread(() -> {hideImportProgress();setBusy(false,null);toast("已中断 MP4 导出");}); }
            catch (Exception e) { runOnUiThread(() -> failBusy("MP4 导出失败：" + safeMessage(e))); }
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
        List<AnimationFrame> source = new ArrayList<>(canvasView.frames());
        int saveFps = fps, saveStart = loopStart, saveEnd = loopEnd;
        new Thread(() -> {
            List<AnimationFrame> copy = null;
            File temporary = new File(getFilesDir(), "autosave.framecanvas.tmp");
            try {
                copy = ProjectIO.snapshot(source);
                try (OutputStream output = new FileOutputStream(temporary)) {
                    ProjectIO.save(output, copy, saveFps, saveStart, saveEnd);
                    if (autosaveFile.exists() && !autosaveFile.delete()) throw new IllegalStateException("无法更新自动保存");
                    if (!temporary.renameTo(autosaveFile)) throw new IllegalStateException("无法完成自动保存");
                }
            } catch (Exception ignored) { }
            finally { if (temporary.exists()) temporary.delete(); if(copy!=null)ProjectIO.recycle(copy); runOnUiThread(() -> autosaving = false); }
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

    private void beginCancelableTask(String message){processingCancelled=false;setBusy(true,message);if(busyCancelButton!=null){busyCancelButton.setEnabled(true);busyCancelButton.setVisibility(View.VISIBLE);}}
    private void setBusy(boolean busy,String message){canvasView.setEnabled(!busy);if(!busy&&busyCancelButton!=null)busyCancelButton.setVisibility(View.GONE);if(busyOverlay!=null){busyOverlay.animate().cancel();if(busy){if(message!=null&&busyOverlayText!=null)busyOverlayText.setText(message);busyOverlay.setAlpha(0f);busyOverlay.setVisibility(View.VISIBLE);busyOverlay.bringToFront();busyOverlay.animate().alpha(1f).setInterpolator(StudioDesign.EASE_OUT).setDuration(StudioDesign.ANIMATION_FAST).start();}else if(busyOverlay.getVisibility()==View.VISIBLE)busyOverlay.animate().alpha(0f).setInterpolator(StudioDesign.EASE_OUT).setDuration(StudioDesign.ANIMATION_FAST).withEndAction(()->busyOverlay.setVisibility(View.GONE)).start();}if(message!=null)toast(message);}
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
        StudioDesign.styleInput(hex);LinearLayout.LayoutParams hexParams=new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,dp(44));hexParams.setMargins(0,dp(8),0,0);content.addView(hex,hexParams);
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
        TextView title = text(label + "  " + value,12,MUTED);parent.addView(title,new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,dp(26)));
        SeekBar bar = new SeekBar(this); bar.setMax(255); bar.setProgress(value);StudioDesign.styleSeekBar(bar);
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) { title.setText(label + "  " + progress); }
            @Override public void onStartTrackingTouch(SeekBar seekBar) { }
            @Override public void onStopTrackingTouch(SeekBar seekBar) { }
        });
        parent.addView(bar,new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,dp(30))); return bar;
    }

    private void setBrushColor(int color) {
        preferHistoryColorSelection = false;
        applyBrushColor(color, true);
    }

    private void setBrushColor(int color, boolean finished) {
        preferHistoryColorSelection = false;
        applyBrushColor(color, finished);
    }

    private void setBrushColorFromHistory(int color) {
        preferHistoryColorSelection = true;
        applyBrushColor(color, true);
    }

    private void applyBrushColor(int color, boolean finished) {
        canvasView.brush().color = color;
        ActiveBrushState.get().color = color;
        canvasView.setFillColor(color);
        updateColorPreview(brushColorPreview, color);
        updateColorPreview(colorPreview, color);
        if (colorWheel != null && colorWheel.getColor() != color) colorWheel.setColor(color);
        if (brushPanelColorWheel != null && brushPanelColorWheel.getColor() != color) brushPanelColorWheel.setColor(color);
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
        markColorGroup(brushCommonColorGrid, brushHistoryColorGrid, color);
        markColorGroup(colorCommonColorGrid, colorHistoryGrid, color);
    }

    private void markColorGroup(GridLayout common, GridLayout history, int color) {
        boolean inCommon = gridContainsColor(common, color);
        boolean inHistory = gridContainsColor(history, color);
        boolean selectHistory = inHistory && (preferHistoryColorSelection || !inCommon);
        if (common != null) markSelectedColor(common, !selectHistory && inCommon ? color : Integer.MIN_VALUE);
        if (history != null) markSelectedColor(history, selectHistory ? color : Integer.MIN_VALUE);
    }

    private boolean gridContainsColor(GridLayout grid, int color) {
        if (grid == null) return false;
        for (int i = 0; i < grid.getChildCount(); i++) {
            Object tag = grid.getChildAt(i).getTag();
            if (tag instanceof Integer && ((Integer) tag) == color) return true;
        }
        return false;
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
        if(!recentColors.isEmpty()&&recentColors.get(0)==color)return;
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
            swatch.setOnClickListener(v -> setBrushColorFromHistory(color));
            GridLayout.LayoutParams params=new GridLayout.LayoutParams();params.width=dp(40);params.height=dp(40);params.setMargins(dp(3),dp(3),dp(3),dp(3));brushHistoryColorGrid.addView(swatch,params);
        }
        refreshColorSelectionIndicators(canvasView.brush().color);
    }

    private void refreshColorHistory() {
        if (colorHistoryGrid == null) return; colorHistoryGrid.removeAllViews();
        for (int color : recentColors) {
            Button swatch = new Button(this); swatch.setTag(color); swatch.setPadding(0,0,0,0); swatch.setOnClickListener(v -> setBrushColorFromHistory(color));
            GridLayout.LayoutParams params = new GridLayout.LayoutParams(); params.width = dp(42); params.height = dp(42); params.setMargins(dp(3), dp(3), dp(3), dp(3));
            colorHistoryGrid.addView(swatch, params);
        }
        refreshColorSelectionIndicators(canvasView.brush().color);
    }

    private void addSlider(LinearLayout panel, String title, int max, int initial, ProgressAction action, ProgressLabel valueLabel) {
        LinearLayout heading = new LinearLayout(this); heading.setOrientation(LinearLayout.HORIZONTAL);
        TextView name = text(title, 12, MUTED); TextView value = text(valueLabel.label(initial), 12, TEXT); value.setGravity(Gravity.END);
        value.setTypeface(android.graphics.Typeface.create("sans-serif-medium",android.graphics.Typeface.NORMAL));
        heading.addView(name, new LinearLayout.LayoutParams(0, dp(24), 1f));
        heading.addView(value, new LinearLayout.LayoutParams(dp(76), dp(24)));LinearLayout.LayoutParams headingParams=new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,dp(24));headingParams.setMargins(0,dp(8),0,0);panel.addView(heading,headingParams);
        SeekBar bar = new SeekBar(this); bar.setMax(max); bar.setProgress(initial);
        StudioDesign.styleSeekBar(bar);
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                action.apply(progress);
                value.setText(valueLabel.label(progress));
                if (brushPreview != null) brushPreview.invalidate();
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) { }
            @Override public void onStopTrackingTouch(SeekBar seekBar) { canvasView.saveBrushSettings(); }
        });
        panel.addView(bar, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(30)));
    }

    private void addFineBrushSizeButtons(LinearLayout panel,BrushSettings brush){
        TextView label=text("0–15 px 精确选择",12,MUTED);label.setPadding(0,dp(4),0,0);panel.addView(label,new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,dp(28)));
        GridLayout grid=new GridLayout(this);grid.setColumnCount(4);
        for(int value=0;value<=15;value++){final int size=value;Button button=miniButton(String.valueOf(size));StudioDesign.styleButton(button,StudioDesign.ButtonKind.TERTIARY,Math.round(brush.size)==size);button.setOnClickListener(v->{BrushSettings current=canvasView.brush();current.size=size;if(current.type==BrushSettings.Type.ERASER)ActiveBrushState.get().eraserSize=size;else ActiveBrushState.get().size=size;canvasView.saveBrushSettings();canvasView.invalidate();rebuildBrushInspector();toast("画笔大小："+size+" px");});GridLayout.LayoutParams p=new GridLayout.LayoutParams();p.width=dp(62);p.height=dp(32);p.setMargins(dp(2),dp(2),dp(2),dp(2));grid.addView(button,p);}
        panel.addView(grid);
    }

    private Button toolbarButton(String label) {
        return toolbarButton(label,null,StudioDesign.ButtonKind.SECONDARY);
    }

    private Button toolbarButton(String label,StudioIconDrawable.Icon icon,StudioDesign.ButtonKind kind) {
        Button button=new Button(this);button.setText(label);StudioDesign.styleButton(button,kind,false);
        if(icon!=null)setButtonIcon(button,icon,kind,17,false);
        button.setCompoundDrawablePadding(dp(6));button.setTooltipText(label);button.setContentDescription(label);
        LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,dp(StudioDesign.HEIGHT_CONTROL));params.setMargins(dp(3),0,dp(3),0);button.setLayoutParams(params);
        button.setMinWidth(dp(label==null||label.isEmpty()?40:64));return button;
    }

    private Button iconButton(StudioIconDrawable.Icon icon,String tooltip){Button button=toolbarButton("",icon,StudioDesign.ButtonKind.TERTIARY);button.setTooltipText(tooltip);button.setContentDescription(tooltip);button.setMinWidth(dp(40));button.setPadding(0,0,0,0);return button;}

    private void setButtonIcon(Button button,StudioIconDrawable.Icon icon,StudioDesign.ButtonKind kind,int size,boolean top){
        StudioIconDrawable drawable=new StudioIconDrawable(this,icon,StudioDesign.buttonTextColors(kind),size);
        if(top)button.setCompoundDrawablesWithIntrinsicBounds(null,drawable,null,null);else button.setCompoundDrawablesWithIntrinsicBounds(drawable,null,null,null);
    }

    private View toolbarDivider(){View line=new View(this);line.setBackgroundColor(StudioDesign.BORDER);LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(dp(1),dp(22));params.setMargins(dp(7),0,dp(7),0);line.setLayoutParams(params);return line;}

    private ToggleButton toggleControl(String off,String on,boolean checked){ToggleButton toggle=new ToggleButton(this);toggle.setTextOff(off);toggle.setTextOn(on);toggle.setChecked(checked);StudioDesign.styleToggle(toggle);return toggle;}

    private Spinner styledSpinner(String[] values){Spinner spinner=new Spinner(this);spinner.setAdapter(new StudioSpinnerAdapter(this,values));StudioDesign.styleSpinner(spinner);return spinner;
    }

    private Button panelButton(String label) {
        Button button = toolbarButton(label);
        StudioDesign.styleButton(button,StudioDesign.ButtonKind.SECONDARY,false);LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,dp(StudioDesign.HEIGHT_LARGE));params.setMargins(0,dp(3),0,dp(3));button.setLayoutParams(params);return button;
    }

    private void styleChoiceButton(Button button,boolean selected){StudioDesign.styleButton(button,StudioDesign.ButtonKind.TERTIARY,selected);button.setSelected(selected);}

    private Button miniButton(String label) {
        Button button = new Button(this);
        button.setText(label);StudioDesign.styleButton(button,StudioDesign.ButtonKind.TERTIARY,false);button.setTextSize(11);button.setPadding(dp(8),0,dp(8),0);button.setTooltipText(label);return button;
    }

    private TextView text(String value, int sp, int color) {
        TextView view = new TextView(this);
        view.setText(value);StudioDesign.styleText(view,sp,color);view.setGravity(Gravity.CENTER_VERTICAL);return view;
    }

    private View spacer(int sizeDp) {
        View view = new View(this); view.setLayoutParams(new LinearLayout.LayoutParams(1, dp(sizeDp))); return view;
    }

    private GradientDrawable makeRounded(int color, int radiusDp) {
        return StudioDesign.shape(this,color,radiusDp);
    }

    private int dp(int value) { return Math.round(value * getResources().getDisplayMetrics().density); }
    private int contrastColor(int color) {
        double luminance = 0.299 * Color.red(color) + 0.587 * Color.green(color) + 0.114 * Color.blue(color);
        return luminance > 150 ? Color.BLACK : Color.WHITE;
    }
    private void toast(String message) {
        if(Looper.myLooper()!=Looper.getMainLooper()){runOnUiThread(()->toast(message));return;}
        if(statusBanner==null){Toast.makeText(this,message,Toast.LENGTH_SHORT).show();return;}
        boolean error=message.contains("失败")||message.contains("错误")||message.contains("无法")||message.contains("损坏");
        boolean success=!error&&(message.contains("已保存")||message.contains("已导入")||message.contains("已完成")||message.contains("成功")||message.contains("已添加")||message.contains("已复制")||message.contains("已恢复")||message.contains("已打开")||message.contains("已删除")||message.contains("已清空"));
        int fill=error?StudioDesign.DANGER_SOFT:success?StudioDesign.SUCCESS_SOFT:StudioDesign.SURFACE_3;int stroke=error?StudioDesign.DANGER:success?StudioDesign.SUCCESS:StudioDesign.BORDER_STRONG;
        statusHandler.removeCallbacks(hideStatusBanner);statusBanner.animate().cancel();statusBanner.setText(message);statusBanner.setContentDescription((error?"错误：":success?"完成：":"提示：")+message);statusBanner.setTextColor(error?Color.rgb(255,212,216):TEXT);
        statusBanner.setBackground(StudioDesign.shape(this,fill,StudioDesign.RADIUS_CONTROL,stroke,1));
        statusBanner.setAlpha(0f);statusBanner.setTranslationY(dp(8));statusBanner.setVisibility(View.VISIBLE);statusBanner.animate().alpha(1f).translationY(0f).setInterpolator(StudioDesign.EASE_OUT).setDuration(StudioDesign.ANIMATION_FAST).start();statusHandler.postDelayed(hideStatusBanner,2800);
    }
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
