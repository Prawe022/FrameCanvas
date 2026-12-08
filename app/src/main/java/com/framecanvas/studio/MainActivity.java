package com.framecanvas.studio;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Movie;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.GradientDrawable;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.database.Cursor;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.GridLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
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
import java.util.Date;
import java.util.List;
import java.util.Locale;

public final class MainActivity extends Activity {
    private static final int REQUEST_IMPORT_GIF = 41;
    private static final int REQUEST_EXPORT_GIF = 42;
    private static final int REQUEST_IMPORT_VIDEO = 43;
    private static final int REQUEST_OPEN_PROJECT = 44;
    private static final int REQUEST_SAVE_PROJECT = 45;
    private static final int REQUEST_EXPORT_MP4 = 46;
    private static final int REQUEST_IMPORT_BRUSH = 47;
    private static final int PANEL_BG = Color.rgb(24, 27, 36);
    private static final int PANEL_2 = Color.rgb(35, 39, 51);
    private static final int TEXT = Color.rgb(239, 240, 246);
    private static final int MUTED = Color.rgb(163, 168, 183);
    private static final int ACCENT = Color.rgb(124, 92, 255);

    private FrameCanvasView canvasView;
    private LinearLayout timelineStrip;
    private LinearLayout layerList;
    private final List<LinearLayout> timelineItems = new ArrayList<>();
    private TextView frameStatus;
    private TextView colorPreview;
    private TextView layerStatus;
    private TextView layerOpacityLabel;
    private SeekBar layerOpacityBar;
    private Button playButton;
    private Button toolBrushButton;
    private Button toolEraserButton;
    private Button toolPickerButton;
    private FrameLayout inspectorContent;
    private final List<View> inspectorPages = new ArrayList<>();
    private ColorWheelView colorWheel;
    private TextView brushPresetLabel;
    private BrushPreviewView brushPreview;
    private int fps = 12;
    private int loopStart;
    private int loopEnd;
    private boolean playing;
    private boolean autosaving;
    private boolean updatingLayerControls;
    private final Handler playbackHandler = new Handler(Looper.getMainLooper());
    private final Handler autosaveHandler = new Handler(Looper.getMainLooper());
    private File autosaveFile;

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
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        getWindow().setStatusBarColor(PANEL_BG);
        getWindow().setNavigationBarColor(PANEL_BG);
        autosaveFile = new File(getFilesDir(), "autosave.framecanvas");
        buildInterface();
        loopEnd = canvasView.frames().size() - 1;
        refreshTimeline();
        restoreAutosave();
    }

    @Override protected void onPause() {
        super.onPause();
        stopPlayback();
        autosaveHandler.removeCallbacks(autosaveRunnable);
        performAutosave();
    }

    private void buildInterface() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(PANEL_BG);
        setContentView(root);
        root.addView(buildTopBar(), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(58)));

        LinearLayout workspace = new LinearLayout(this);
        workspace.setOrientation(LinearLayout.HORIZONTAL);
        canvasView = new FrameCanvasView(this);
        canvasView.setListener(new FrameCanvasView.Listener() {
            @Override public void onStrokeFinished() {
                refreshCurrentThumbnail();
                scheduleAutosave();
            }
            @Override public void onFrameChanged() {
                refreshLayers();
                refreshCurrentThumbnail();
            }
            @Override public void onColorSampled(int color, boolean finished) {
                setBrushColor(color);
                if (finished) {
                    canvasView.setToolMode(FrameCanvasView.ToolMode.BRUSH);
                    if (canvasView.brush().type == BrushSettings.Type.ERASER) canvasView.brush().type = BrushSettings.Type.INKING;
                    updateToolSelection();
                    showInspectorPage(2);
                }
            }
        });
        workspace.addView(buildToolRail(), new LinearLayout.LayoutParams(dp(66), ViewGroup.LayoutParams.MATCH_PARENT));
        workspace.addView(canvasView, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
        workspace.addView(buildInspector(), new LinearLayout.LayoutParams(dp(294), ViewGroup.LayoutParams.MATCH_PARENT));
        root.addView(workspace, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        root.addView(buildTimeline(), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(154)));
    }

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
        playButton = toolbarButton("播放");
        playButton.setOnClickListener(v -> togglePlayback());
        commands.addView(playButton);
        addTopCommand(commands, "撤销", v -> { canvasView.undo(); refreshLayers(); scheduleAutosave(); });
        addTopCommand(commands, "重做", v -> { canvasView.redo(); refreshLayers(); scheduleAutosave(); });
        addTopCommand(commands, "复位视图", v -> canvasView.resetTransform());
        bar.addView(commands);
        frameStatus = text("第 1 / 1 帧", 13, MUTED);
        frameStatus.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        bar.addView(frameStatus, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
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
                case 2: openProjectPicker(); return true;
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

    private View buildToolRail() {
        LinearLayout rail = new LinearLayout(this);
        rail.setOrientation(LinearLayout.VERTICAL);
        rail.setGravity(Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        rail.setPadding(dp(6), dp(10), dp(6), dp(8));
        rail.setBackgroundColor(Color.rgb(20, 22, 30));
        toolBrushButton = railButton("画笔");
        toolBrushButton.setOnClickListener(v -> {
            canvasView.setToolMode(FrameCanvasView.ToolMode.BRUSH);
            if (canvasView.brush().type == BrushSettings.Type.ERASER) canvasView.brush().type = BrushSettings.Type.INKING;
            updateToolSelection(); showInspectorPage(0);
        });
        toolEraserButton = railButton("橡皮");
        toolEraserButton.setOnClickListener(v -> {
            canvasView.setToolMode(FrameCanvasView.ToolMode.BRUSH);
            canvasView.brush().type = BrushSettings.Type.ERASER;
            updateToolSelection(); showInspectorPage(0);
        });
        toolPickerButton = railButton("吸管");
        toolPickerButton.setOnClickListener(v -> {
            canvasView.setToolMode(FrameCanvasView.ToolMode.EYEDROPPER);
            updateToolSelection();
        });
        Button color = railButton("颜色");
        color.setOnClickListener(v -> showInspectorPage(2));
        Button layers = railButton("图层");
        layers.setOnClickListener(v -> showInspectorPage(1));
        Button undo = railButton("撤销");
        undo.setOnClickListener(v -> { canvasView.undo(); scheduleAutosave(); });
        Button redo = railButton("重做");
        redo.setOnClickListener(v -> { canvasView.redo(); scheduleAutosave(); });
        rail.addView(toolBrushButton); rail.addView(toolEraserButton); rail.addView(toolPickerButton);
        rail.addView(color); rail.addView(layers); rail.addView(undo); rail.addView(redo);
        updateToolSelection();
        return rail;
    }

    private Button railButton(String label) {
        Button button = new Button(this);
        button.setText(label);
        button.setTextSize(11);
        button.setTextColor(TEXT);
        button.setAllCaps(false);
        button.setPadding(0, 0, 0, 0);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(dp(54), dp(48));
        params.setMargins(0, 0, 0, dp(6));
        button.setLayoutParams(params);
        button.setBackground(makeRounded(Color.rgb(43, 47, 60), 12));
        return button;
    }

    private void updateToolSelection() {
        if (toolBrushButton == null) return;
        boolean picker = canvasView.toolMode() == FrameCanvasView.ToolMode.EYEDROPPER;
        boolean eraser = !picker && canvasView.brush().type == BrushSettings.Type.ERASER;
        toolBrushButton.setBackground(makeRounded(!picker && !eraser ? ACCENT : Color.rgb(43, 47, 60), 12));
        toolEraserButton.setBackground(makeRounded(eraser ? ACCENT : Color.rgb(43, 47, 60), 12));
        toolPickerButton.setBackground(makeRounded(picker ? ACCENT : Color.rgb(43, 47, 60), 12));
    }

    private View buildInspector() {
        LinearLayout inspector = new LinearLayout(this);
        inspector.setOrientation(LinearLayout.VERTICAL);
        inspector.setBackgroundColor(PANEL_2);
        LinearLayout tabs = new LinearLayout(this);
        tabs.setGravity(Gravity.CENTER);
        String[] labels = {"画笔", "图层", "颜色"};
        for (int i = 0; i < labels.length; i++) {
            final int page = i;
            Button tab = miniButton(labels[i]);
            tab.setOnClickListener(v -> showInspectorPage(page));
            tabs.addView(tab, new LinearLayout.LayoutParams(0, dp(44), 1f));
        }
        inspector.addView(tabs, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(48)));
        inspectorContent = new FrameLayout(this);
        inspectorPages.clear();
        inspectorPages.add(buildBrushInspectorPage());
        inspectorPages.add(buildLayerInspectorPage());
        inspectorPages.add(buildColorInspectorPage());
        for (View page : inspectorPages) inspectorContent.addView(page, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        inspector.addView(inspectorContent, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        showInspectorPage(0);
        refreshLayers();
        return inspector;
    }

    private void showInspectorPage(int index) {
        if (inspectorPages.isEmpty()) return;
        for (int i = 0; i < inspectorPages.size(); i++) inspectorPages.get(i).setVisibility(i == index ? View.VISIBLE : View.GONE);
        if (index == 1) refreshLayers();
        if (index == 2 && colorWheel != null) colorWheel.setColor(canvasView.brush().color);
    }

    private void rebuildBrushInspector() {
        if (inspectorContent == null || inspectorPages.isEmpty()) return;
        View previous = inspectorPages.get(0);
        inspectorContent.removeView(previous);
        View replacement = buildBrushInspectorPage();
        inspectorPages.set(0, replacement);
        inspectorContent.addView(replacement, 0, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        showInspectorPage(0);
    }

    private View buildBrushInspectorPage() {
        ScrollView scroll = new ScrollView(this);
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(16), dp(12), dp(16), dp(22));
        scroll.addView(panel);
        brushPresetLabel = text(canvasView.brush().presetName, 17, TEXT);
        brushPresetLabel.setTypeface(brushPresetLabel.getTypeface(), 1);
        panel.addView(brushPresetLabel);
        Button importer = panelButton("导入 .myb 或 PNG 笔尖");
        importer.setOnClickListener(v -> openBrushPicker());
        panel.addView(importer);
        brushPreview = new BrushPreviewView(this, canvasView.brush());
        LinearLayout.LayoutParams previewParams = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(86));
        previewParams.setMargins(0, dp(8), 0, dp(8));
        panel.addView(brushPreview, previewParams);
        panel.addView(text("笔刷类型", 12, MUTED));
        BrushSettings b = canvasView.brush();
        Spinner spinner = new Spinner(this);
        spinner.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, BrushSettings.Type.values()));
        spinner.setSelection(b.type.ordinal());
        spinner.setBackgroundColor(Color.rgb(58, 62, 78));
        spinner.setOnItemSelectedListener(new SimpleItemSelectedListener(position -> {
            canvasView.brush().type = BrushSettings.Type.values()[position];
            canvasView.setToolMode(FrameCanvasView.ToolMode.BRUSH);
            updateToolSelection();
            if (brushPreview != null) brushPreview.invalidate();
        }));
        panel.addView(spinner, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(44)));
        addSlider(panel, "大小", 499, Math.round(b.size) - 1, p -> b.size = p + 1f, p -> (p + 1) + " px");
        addSlider(panel, "硬度", 100, Math.round(b.hardness * 100), p -> b.hardness = p / 100f, p -> p + "%");
        addSlider(panel, "流量", 100, Math.round(b.flow * 100), p -> b.flow = p / 100f, p -> p + "%");
        addSlider(panel, "透明度", 100, Math.round(b.opacity * 100), p -> b.opacity = p / 100f, p -> p + "%");
        addSlider(panel, "间距", 98, Math.max(0, Math.round(b.spacing * 100) - 2), p -> b.spacing = (p + 2) / 100f, p -> (p + 2) + "%");
        addSlider(panel, "线条稳定", 92, Math.round(b.smoothing * 100), p -> b.smoothing = p / 100f, p -> p + "%");
        addSlider(panel, "散布", 200, Math.round(b.scatter * 100), p -> b.scatter = p / 100f, p -> p + "%");
        addSlider(panel, "大小抖动", 100, Math.round(b.sizeJitter * 100), p -> b.sizeJitter = p / 100f, p -> p + "%");
        addSlider(panel, "笔尖圆度", 100, Math.round(b.roundness * 100), p -> b.roundness = Math.max(0.08f, p / 100f), p -> p + "%");
        addSlider(panel, "压力→大小", 100, Math.round(b.pressureSize * 100), p -> b.pressureSize = p / 100f, p -> p + "%");
        addSlider(panel, "压力→透明", 100, Math.round(b.pressureOpacity * 100), p -> b.pressureOpacity = p / 100f, p -> p + "%");
        panel.addView(spacer(10));
        ToggleButton onion = new ToggleButton(this);
        onion.setTextOn("洋葱皮：开启"); onion.setTextOff("洋葱皮：关闭"); onion.setChecked(true);
        onion.setTextColor(TEXT); onion.setBackground(makeRounded(ACCENT, 9));
        onion.setOnCheckedChangeListener((buttonView, checked) -> canvasView.setOnionSkin(checked));
        panel.addView(onion, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(42)));
        addSlider(panel, "洋葱帧", 5, 2, p -> canvasView.setOnionRange(p, 1), p -> p + " 帧");
        addSlider(panel, "参考图透明度", 255, 150, canvasView::setReferenceAlpha, String::valueOf);
        addSlider(panel, "默认帧率", 59, 11, p -> fps = p + 1, p -> (p + 1) + " FPS");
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
        actions.setColumnCount(3);
        addLayerAction(actions, "+ 图层", v -> { canvasView.addLayer(); refreshLayers(); refreshCurrentThumbnail(); scheduleAutosave(); });
        addLayerAction(actions, "复制", v -> { canvasView.duplicateLayer(); refreshLayers(); refreshCurrentThumbnail(); scheduleAutosave(); });
        addLayerAction(actions, "删除", v -> { canvasView.deleteLayer(); refreshLayers(); refreshCurrentThumbnail(); scheduleAutosave(); });
        addLayerAction(actions, "上移", v -> { canvasView.moveLayer(1); refreshLayers(); refreshCurrentThumbnail(); scheduleAutosave(); });
        addLayerAction(actions, "下移", v -> { canvasView.moveLayer(-1); refreshLayers(); refreshCurrentThumbnail(); scheduleAutosave(); });
        addLayerAction(actions, "显示", v -> { canvasView.toggleLayerVisible(); refreshLayers(); refreshCurrentThumbnail(); scheduleAutosave(); });
        addLayerAction(actions, "锁定", v -> { canvasView.toggleLayerLocked(); refreshLayers(); scheduleAutosave(); });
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
            @Override public void onStartTrackingTouch(SeekBar seekBar) { }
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
        colorWheel.setListener((color, finished) -> setBrushColor(color));
        page.addView(colorWheel, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        colorPreview = text("#23232A", 13, Color.WHITE);
        colorPreview.setGravity(Gravity.CENTER);
        colorPreview.setBackground(makeRounded(canvasView.brush().color, 9));
        colorPreview.setOnClickListener(v -> showColorDialog());
        page.addView(colorPreview, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(42)));
        page.addView(buildPalette());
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

    private View buildPalette() {
        int[] colors = { Color.rgb(35, 35, 42), Color.WHITE, Color.rgb(235, 75, 75),
                Color.rgb(255, 174, 52), Color.rgb(255, 223, 65), Color.rgb(55, 190, 115),
                Color.rgb(60, 145, 245), Color.rgb(121, 89, 240), Color.rgb(232, 87, 175) };
        GridLayout grid = new GridLayout(this);
        grid.setColumnCount(5);
        grid.setPadding(0, dp(6), 0, dp(6));
        for (int color : colors) {
            Button swatch = new Button(this);
            swatch.setContentDescription(String.format(Locale.US, "#%06X", 0xFFFFFF & color));
            swatch.setBackground(makeRounded(color, 16));
            swatch.setOnClickListener(v -> setBrushColor(color));
            GridLayout.LayoutParams params = new GridLayout.LayoutParams();
            params.width = dp(42); params.height = dp(42); params.setMargins(dp(3), dp(3), dp(3), dp(3));
            grid.addView(swatch, params);
        }
        return grid;
    }

    private View buildTimeline() {
        LinearLayout area = new LinearLayout(this);
        area.setOrientation(LinearLayout.HORIZONTAL);
        area.setGravity(Gravity.CENTER_VERTICAL);
        area.setPadding(dp(8), dp(6), dp(8), dp(6));
        area.setBackgroundColor(Color.rgb(20, 22, 30));
        GridLayout actions = new GridLayout(this);
        actions.setColumnCount(3);
        addTimelineAction(actions, "+ 空白", v -> { canvasView.addBlankFrame(defaultDuration()); loopEnd++; refreshTimeline(); scheduleAutosave(); });
        addTimelineAction(actions, "复制", v -> { canvasView.duplicateFrame(); loopEnd++; refreshTimeline(); scheduleAutosave(); });
        addTimelineAction(actions, "删除", v -> { canvasView.deleteCurrentFrame(); clampLoop(); refreshTimeline(); scheduleAutosave(); });
        addTimelineAction(actions, "帧时长", v -> showDurationDialog());
        addTimelineAction(actions, "← 移帧", v -> { canvasView.moveCurrentFrame(-1); refreshTimeline(); scheduleAutosave(); });
        addTimelineAction(actions, "移帧 →", v -> { canvasView.moveCurrentFrame(1); refreshTimeline(); scheduleAutosave(); });
        addTimelineAction(actions, "循环起点", v -> { loopStart = canvasView.currentIndex(); if (loopEnd < loopStart) loopEnd = loopStart; updateTimelineSelection(); scheduleAutosave(); });
        addTimelineAction(actions, "循环终点", v -> { loopEnd = canvasView.currentIndex(); if (loopStart > loopEnd) loopStart = loopEnd; updateTimelineSelection(); scheduleAutosave(); });
        addTimelineAction(actions, "全区循环", v -> { loopStart = 0; loopEnd = canvasView.frames().size() - 1; updateTimelineSelection(); scheduleAutosave(); });
        area.addView(actions, new LinearLayout.LayoutParams(dp(282), ViewGroup.LayoutParams.MATCH_PARENT));
        HorizontalScrollView horizontal = new HorizontalScrollView(this);
        horizontal.setFillViewport(true);
        timelineStrip = new LinearLayout(this);
        timelineStrip.setOrientation(LinearLayout.HORIZONTAL);
        timelineStrip.setGravity(Gravity.CENTER_VERTICAL);
        horizontal.addView(timelineStrip);
        area.addView(horizontal, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
        return area;
    }

    private void addTimelineAction(GridLayout grid, String label, View.OnClickListener listener) {
        Button button = miniButton(label);
        button.setOnClickListener(listener);
        GridLayout.LayoutParams params = new GridLayout.LayoutParams();
        params.width = dp(90); params.height = dp(42); params.setMargins(dp(2), dp(2), dp(2), dp(2));
        grid.addView(button, params);
    }

    private void refreshTimeline() {
        if (timelineStrip == null) return;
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
            thumb.setImageBitmap(makeThumbnail(frames.get(i)));
            item.addView(thumb, new LinearLayout.LayoutParams(dp(106), dp(82)));
            TextView number = text((i + 1) + " · " + frames.get(i).durationMs + "ms", 11, TEXT);
            number.setGravity(Gravity.CENTER);
            item.addView(number, new LinearLayout.LayoutParams(dp(106), dp(30)));
            item.setOnClickListener(v -> selectFrame(index));
            item.setOnLongClickListener(v -> { selectFrame(index); showDurationDialog(); return true; });
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(dp(118), dp(126));
            params.setMargins(dp(3), 0, dp(3), 0);
            timelineStrip.addView(item, params);
            timelineItems.add(item);
        }
        clampLoop(); updateTimelineSelection(); refreshLayers();
    }

    private void refreshCurrentThumbnail() {
        if (timelineItems.isEmpty()) return;
        int index = canvasView.currentIndex();
        if (index < 0 || index >= timelineItems.size()) return;
        ImageView image = (ImageView) timelineItems.get(index).getChildAt(0);
        recycleImageView(image);
        image.setImageBitmap(makeThumbnail(canvasView.frames().get(index)));
        TextView label = (TextView) timelineItems.get(index).getChildAt(1);
        label.setText((index + 1) + " · " + canvasView.currentFrame().durationMs + "ms");
        updateTimelineSelection();
    }

    private Bitmap makeThumbnail(AnimationFrame frame) {
        Bitmap composite = frame.composite(Color.WHITE);
        Bitmap thumb = Bitmap.createScaledBitmap(composite, 212, 164, true);
        if (thumb != composite) composite.recycle();
        return thumb;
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

    private void selectFrame(int index) { canvasView.selectFrame(index); updateTimelineSelection(); refreshLayers(); }

    private void updateTimelineSelection() {
        if (frameStatus == null) return;
        int selected = canvasView.currentIndex();
        for (int i = 0; i < timelineItems.size(); i++) {
            int color = i == selected ? ACCENT : (i >= loopStart && i <= loopEnd ? Color.rgb(52, 57, 75) : PANEL_2);
            timelineItems.get(i).setBackground(makeRounded(color, 10));
        }
        int duration = canvasView.currentFrame().durationMs;
        frameStatus.setText("第 " + (selected + 1) + " / " + canvasView.frames().size() + " 帧 · " + duration + "ms · 循环 " + (loopStart + 1) + "–" + (loopEnd + 1));
    }

    private void refreshLayers() {
        if (layerList == null || canvasView == null) return;
        layerList.removeAllViews();
        AnimationFrame frame = canvasView.currentFrame();
        for (int i = frame.layers.size() - 1; i >= 0; i--) {
            final int index = i;
            FrameLayer layer = frame.layers.get(i);
            String flags = (layer.visible ? "● " : "○ ") + (layer.locked ? "[锁] " : "") + layer.name;
            Button row = panelButton(flags);
            row.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
            row.setBackground(makeRounded(i == frame.selectedLayer ? ACCENT : Color.rgb(49, 53, 68), 8));
            row.setOnClickListener(v -> { canvasView.selectLayer(index); refreshLayers(); });
            row.setOnLongClickListener(v -> { showRenameLayerDialog(index); return true; });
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
                        canvasView.currentFrame().durationMs = value; refreshCurrentThumbnail(); scheduleAutosave();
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
                    if (!value.isEmpty()) frame.layers.get(index).name = value;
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
                        canvasView.setFrames(frames); loopStart = 0; loopEnd = 0;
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
        if (resultCode != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        if (requestCode == REQUEST_IMPORT_GIF) importGif(uri);
        else if (requestCode == REQUEST_IMPORT_VIDEO) importVideo(uri);
        else if (requestCode == REQUEST_OPEN_PROJECT) loadProject(uri);
        else if (requestCode == REQUEST_SAVE_PROJECT) saveProject(uri);
        else if (requestCode == REQUEST_EXPORT_GIF) exportGif(uri);
        else if (requestCode == REQUEST_EXPORT_MP4) exportMp4(uri);
        else if (requestCode == REQUEST_IMPORT_BRUSH) importBrush(uri);
    }

    private void importBrush(Uri uri) {
        String name = displayName(uri);
        String lower = name.toLowerCase(Locale.US);
        try {
            if (lower.endsWith(".png")) {
                try (InputStream input = getContentResolver().openInputStream(uri)) {
                    if (input == null) throw new IllegalStateException("无法读取笔尖图片");
                    Bitmap bitmap = BitmapFactory.decodeStream(input);
                    if (bitmap == null) throw new IllegalArgumentException("PNG 笔尖无法解析");
                    BrushPresetIO.importTip(bitmap, name, canvasView.brush());
                    bitmap.recycle();
                }
            } else {
                try (InputStream input = getContentResolver().openInputStream(uri)) {
                    if (input == null) throw new IllegalStateException("无法读取笔刷文件");
                    BrushPresetIO.importMyPaint(input, name, canvasView.brush());
                }
            }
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

    private void importGif(Uri uri) {
        setBusy(true, "正在拆分 GIF…");
        new Thread(() -> {
            List<AnimationFrame> imported = new ArrayList<>();
            try (InputStream input = getContentResolver().openInputStream(uri); ByteArrayOutputStream bytes = new ByteArrayOutputStream()) {
                if (input == null) throw new IllegalStateException("无法读取文件");
                byte[] buffer = new byte[32 * 1024]; int read;
                while ((read = input.read(buffer)) >= 0) bytes.write(buffer, 0, read);
                byte[] gif = bytes.toByteArray();
                Movie movie = Movie.decodeByteArray(gif, 0, gif.length);
                if (movie == null || movie.width() <= 0 || movie.height() <= 0) throw new IllegalArgumentException("GIF 文件无法解析");
                int sourceWidth = movie.width(), sourceHeight = movie.height();
                int duration = movie.duration() > 0 ? movie.duration() : 1000;
                int count = Math.min(120, Math.max(1, (int) Math.ceil(duration / (double) defaultDuration())));
                double targetPixels = importPixelBudget(count);
                double scale = Math.min(1d, Math.sqrt(targetPixels / ((double) sourceWidth * sourceHeight)));
                scale = Math.min(scale, 1600d / Math.max(sourceWidth, sourceHeight));
                int width = Math.max(1, (int) Math.round(sourceWidth * scale));
                int height = Math.max(1, (int) Math.round(sourceHeight * scale));
                for (int i = 0; i < count; i++) {
                    AnimationFrame frame = new AnimationFrame(width, height);
                    frame.durationMs = Math.max(20, duration / count);
                    frame.reference = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
                    Canvas target = new Canvas(frame.reference); target.drawColor(Color.WHITE);
                    movie.setTime(count == 1 ? 0 : (int) ((long) i * duration / count));
                    target.scale((float) width / sourceWidth, (float) height / sourceHeight); movie.draw(target, 0, 0);
                    imported.add(frame);
                }
                runOnUiThread(() -> acceptImported(imported, "已导入 " + imported.size() + " 个 GIF 采样帧"));
            } catch (Exception e) { ProjectIO.recycle(imported); runOnUiThread(() -> failBusy("GIF 导入失败：" + safeMessage(e))); }
        }, "gif-import").start();
    }

    private void importVideo(Uri uri) {
        setBusy(true, "正在从视频采样画面…");
        new Thread(() -> {
            List<AnimationFrame> imported = new ArrayList<>();
            MediaMetadataRetriever retriever = new MediaMetadataRetriever();
            try (ParcelFileDescriptor file = getContentResolver().openFileDescriptor(uri, "r")) {
                if (file == null) throw new IllegalStateException("无法读取视频");
                retriever.setDataSource(file.getFileDescriptor());
                String durationValue = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION);
                long durationMs = durationValue == null ? 0 : Long.parseLong(durationValue);
                if (durationMs <= 0) throw new IllegalArgumentException("无法取得视频时长");
                int count = Math.min(120, Math.max(1, (int) Math.ceil(durationMs / (double) defaultDuration())));
                for (int i = 0; i < count; i++) {
                    long timeUs = Math.min(durationMs * 1000L - 1, i * 1_000_000L / Math.max(1, fps));
                    Bitmap source = retriever.getFrameAtTime(Math.max(0, timeUs), MediaMetadataRetriever.OPTION_CLOSEST);
                    if (source == null) continue;
                    double targetPixels = importPixelBudget(count);
                    double scale = Math.min(1d, Math.sqrt(targetPixels / ((double) source.getWidth() * source.getHeight())));
                    scale = Math.min(scale, 1600d / Math.max(source.getWidth(), source.getHeight()));
                    int width = Math.max(2, (int) Math.round(source.getWidth() * scale));
                    int height = Math.max(2, (int) Math.round(source.getHeight() * scale));
                    Bitmap scaled = Bitmap.createScaledBitmap(source, width, height, true);
                    Bitmap reference = scaled.copy(Bitmap.Config.ARGB_8888, true);
                    if (scaled != source) scaled.recycle();
                    source.recycle();
                    AnimationFrame frame = new AnimationFrame(width, height);
                    frame.durationMs = defaultDuration(); frame.reference = reference; imported.add(frame);
                }
                if (imported.isEmpty()) throw new IllegalArgumentException("视频中没有可读取的画面");
                boolean limited = count >= 120;
                runOnUiThread(() -> acceptImported(imported, "已导入 " + imported.size() + " 个视频采样帧" + (limited ? "（达到 120 帧上限）" : "")));
            } catch (Exception e) { ProjectIO.recycle(imported); runOnUiThread(() -> failBusy("视频导入失败：" + safeMessage(e))); }
            finally { try { retriever.release(); } catch (Exception ignored) { } }
        }, "video-import").start();
    }

    private void acceptImported(List<AnimationFrame> imported, String message) {
        canvasView.setFrames(imported); loopStart = 0; loopEnd = imported.size() - 1;
        setBusy(false, null); refreshTimeline(); scheduleAutosave(); toast(message);
    }

    private double importPixelBudget(int frameCount) {
        double heapBudget = Runtime.getRuntime().maxMemory() * 0.32d;
        return Math.max(90_000d, Math.min(1_000_000d, heapBudget / (Math.max(1, frameCount) * 8d)));
    }

    private void saveProject(Uri uri) {
        setBusy(true, "正在保存分层工程…");
        List<AnimationFrame> copy = ProjectIO.snapshot(canvasView.frames());
        int saveFps = fps, saveStart = loopStart, saveEnd = loopEnd;
        new Thread(() -> {
            try (OutputStream output = getContentResolver().openOutputStream(uri)) {
                if (output == null) throw new IllegalStateException("无法创建工程文件");
                ProjectIO.save(output, copy, saveFps, saveStart, saveEnd);
                runOnUiThread(() -> { setBusy(false, null); toast("分层工程已保存"); });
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
        List<AnimationFrame> copy = ProjectIO.snapshot(canvasView.frames());
        new Thread(() -> {
            try (OutputStream output = getContentResolver().openOutputStream(uri)) {
                if (output == null) throw new IllegalStateException("无法创建 GIF 文件");
                try (GifEncoder encoder = new GifEncoder(output, copy.get(0).width(), copy.get(0).height(), fps)) {
                    for (AnimationFrame frame : copy) {
                        Bitmap composite = frame.composite(Color.WHITE);
                        encoder.writeFrame(composite, frame.durationMs); composite.recycle();
                    }
                }
                runOnUiThread(() -> { setBusy(false, null); toast("GIF 已保存"); });
            } catch (Exception e) { runOnUiThread(() -> failBusy("GIF 导出失败：" + safeMessage(e))); }
            finally { ProjectIO.recycle(copy); }
        }, "gif-export").start();
    }

    private void exportMp4(Uri uri) {
        setBusy(true, "正在编码 MP4…");
        List<AnimationFrame> copy = ProjectIO.snapshot(canvasView.frames());
        int exportFps = fps;
        new Thread(() -> {
            try (ParcelFileDescriptor file = getContentResolver().openFileDescriptor(uri, "rw")) {
                if (file == null) throw new IllegalStateException("无法创建 MP4 文件");
                Mp4Encoder.encode(file.getFileDescriptor(), copy, exportFps);
                runOnUiThread(() -> { setBusy(false, null); toast("MP4 已保存"); });
            } catch (Exception e) { runOnUiThread(() -> failBusy("MP4 导出失败：" + safeMessage(e))); }
            finally { ProjectIO.recycle(copy); }
        }, "mp4-export").start();
    }

    private void scheduleAutosave() {
        autosaveHandler.removeCallbacks(autosaveRunnable);
        autosaveHandler.postDelayed(autosaveRunnable, 1800);
    }

    private void performAutosave() {
        if (autosaving || canvasView == null) return;
        autosaving = true;
        List<AnimationFrame> copy = ProjectIO.snapshot(canvasView.frames());
        int saveFps = fps, saveStart = loopStart, saveEnd = loopEnd;
        new Thread(() -> {
            try (OutputStream output = new FileOutputStream(autosaveFile)) {
                ProjectIO.save(output, copy, saveFps, saveStart, saveEnd);
            } catch (Exception ignored) { }
            finally { ProjectIO.recycle(copy); runOnUiThread(() -> autosaving = false); }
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
    private void failBusy(String message) { setBusy(false, null); toast(message); }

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
        canvasView.brush().color = color;
        if (colorPreview != null) {
            colorPreview.setText(String.format(Locale.US, "#%06X", color & 0xFFFFFF));
            colorPreview.setTextColor(contrastColor(color));
            colorPreview.setBackground(makeRounded(color, 10));
        }
        if (colorWheel != null && colorWheel.getColor() != color) colorWheel.setColor(color);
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
            @Override public void onStopTrackingTouch(SeekBar seekBar) { }
        });
        panel.addView(bar, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(34)));
    }

    private Button toolbarButton(String label) {
        Button button = new Button(this);
        button.setText(label); button.setTextColor(TEXT); button.setTextSize(12); button.setAllCaps(false);
        button.setPadding(dp(7), 0, dp(7), 0); button.setBackground(makeRounded(Color.rgb(49, 53, 68), 9));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(dp(86), dp(40));
        params.setMargins(dp(3), 0, dp(3), 0); button.setLayoutParams(params); return button;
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
