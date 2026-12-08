package com.framecanvas.studio;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Movie;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.GridLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;
import android.widget.ToggleButton;

import java.io.ByteArrayOutputStream;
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
    private static final int PANEL_BG = Color.rgb(24, 27, 36);
    private static final int PANEL_2 = Color.rgb(35, 39, 51);
    private static final int TEXT = Color.rgb(239, 240, 246);
    private static final int MUTED = Color.rgb(163, 168, 183);
    private static final int ACCENT = Color.rgb(124, 92, 255);

    private FrameCanvasView canvasView;
    private LinearLayout timelineStrip;
    private final List<LinearLayout> timelineItems = new ArrayList<>();
    private TextView frameStatus;
    private TextView colorPreview;
    private int fps = 12;
    private boolean playing;
    private final Handler playbackHandler = new Handler(Looper.getMainLooper());
    private final Runnable playbackTick = new Runnable() {
        @Override public void run() {
            if (!playing) return;
            int next = (canvasView.currentIndex() + 1) % canvasView.frames().size();
            selectFrame(next);
            playbackHandler.postDelayed(this, Math.max(24, 1000L / fps));
        }
    };

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        getWindow().setStatusBarColor(PANEL_BG);
        getWindow().setNavigationBarColor(PANEL_BG);
        buildInterface();
        refreshTimeline();
    }

    @Override protected void onPause() {
        super.onPause();
        stopPlayback();
    }

    private void buildInterface() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(PANEL_BG);
        setContentView(root);

        root.addView(buildTopBar(), new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(56)));

        LinearLayout workspace = new LinearLayout(this);
        workspace.setOrientation(LinearLayout.HORIZONTAL);
        canvasView = new FrameCanvasView(this);
        canvasView.setListener(this::refreshCurrentThumbnail);
        workspace.addView(canvasView, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.MATCH_PARENT, 1f));
        workspace.addView(buildBrushPanel(), new LinearLayout.LayoutParams(
                dp(292), ViewGroup.LayoutParams.MATCH_PARENT));
        root.addView(workspace, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        root.addView(buildTimeline(), new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(132)));
    }

    private View buildTopBar() {
        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(12), 0, dp(12), 0);
        bar.setBackgroundColor(PANEL_BG);

        TextView title = text("逐帧画布", 19, TEXT);
        title.setTypeface(title.getTypeface(), 1);
        bar.addView(title, new LinearLayout.LayoutParams(dp(124),
                ViewGroup.LayoutParams.MATCH_PARENT));

        Button importButton = toolbarButton("导入 GIF");
        importButton.setOnClickListener(v -> openGifPicker());
        bar.addView(importButton);

        Button exportButton = toolbarButton("导出 GIF");
        exportButton.setOnClickListener(v -> openGifExporter());
        bar.addView(exportButton);

        Button playButton = toolbarButton("播放/暂停");
        playButton.setOnClickListener(v -> togglePlayback());
        bar.addView(playButton);

        Button undo = toolbarButton("撤销");
        undo.setOnClickListener(v -> { canvasView.undo(); refreshCurrentThumbnail(); });
        bar.addView(undo);

        Button redo = toolbarButton("重做");
        redo.setOnClickListener(v -> { canvasView.redo(); refreshCurrentThumbnail(); });
        bar.addView(redo);

        frameStatus = text("第 1 / 1 帧", 14, MUTED);
        frameStatus.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        bar.addView(frameStatus, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.MATCH_PARENT, 1f));
        return bar;
    }

    private View buildBrushPanel() {
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(PANEL_2);
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(18), dp(14), dp(18), dp(20));
        scroll.addView(panel);

        TextView heading = text("画笔工作室", 18, TEXT);
        heading.setTypeface(heading.getTypeface(), 1);
        panel.addView(heading);
        panel.addView(spacer(10));

        panel.addView(text("画笔种类", 13, MUTED));
        Spinner spinner = new Spinner(this);
        ArrayAdapter<BrushSettings.Type> adapter = new ArrayAdapter<>(this,
                android.R.layout.simple_spinner_dropdown_item, BrushSettings.Type.values());
        spinner.setAdapter(adapter);
        spinner.setSelection(0);
        spinner.setBackgroundColor(Color.rgb(58, 62, 78));
        spinner.setOnItemSelectedListener(new SimpleItemSelectedListener(position -> {
            canvasView.brush().type = BrushSettings.Type.values()[position];
        }));
        panel.addView(spinner, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(48)));

        addSlider(panel, "画笔大小", 159, 17,
                progress -> canvasView.brush().size = progress + 1f,
                progress -> (progress + 1) + " px");
        addSlider(panel, "画笔深度 / 硬度", 100, 85,
                progress -> canvasView.brush().hardness = progress / 100f,
                progress -> progress + "%");
        addSlider(panel, "画笔流量", 100, 100,
                progress -> canvasView.brush().flow = progress / 100f,
                progress -> progress + "%");
        addSlider(panel, "画笔透明度", 100, 100,
                progress -> canvasView.brush().opacity = progress / 100f,
                progress -> progress + "%");

        panel.addView(spacer(8));
        panel.addView(text("画笔颜色", 13, MUTED));
        colorPreview = text("#23232A", 14, TEXT);
        colorPreview.setGravity(Gravity.CENTER);
        colorPreview.setBackground(makeRounded(canvasView.brush().color, 10));
        panel.addView(colorPreview, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(44)));
        panel.addView(buildPalette());

        Button customColor = panelButton("自定义 RGB 颜色");
        customColor.setOnClickListener(v -> showColorDialog());
        panel.addView(customColor);

        ToggleButton onion = new ToggleButton(this);
        onion.setTextOn("洋葱皮：开");
        onion.setTextOff("洋葱皮：关");
        onion.setChecked(true);
        onion.setTextColor(TEXT);
        onion.setBackground(makeRounded(Color.rgb(63, 68, 85), 10));
        onion.setOnCheckedChangeListener((buttonView, isChecked) -> canvasView.setOnionSkin(isChecked));
        LinearLayout.LayoutParams toggleParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(46));
        toggleParams.topMargin = dp(12);
        panel.addView(onion, toggleParams);

        addSlider(panel, "播放帧率", 23, 11,
                progress -> fps = progress + 1,
                progress -> (progress + 1) + " FPS");

        TextView hint = text("支持手指与小米触控笔。触控笔压力会影响笔触粗细。GIF 最多导入 60 个采样帧，以控制平板内存。", 12, MUTED);
        hint.setPadding(0, dp(14), 0, 0);
        panel.addView(hint);
        return scroll;
    }

    private View buildPalette() {
        int[] colors = {
                Color.rgb(35, 35, 42), Color.WHITE, Color.rgb(235, 75, 75),
                Color.rgb(255, 174, 52), Color.rgb(255, 223, 65), Color.rgb(55, 190, 115),
                Color.rgb(60, 145, 245), Color.rgb(121, 89, 240), Color.rgb(232, 87, 175)
        };
        GridLayout grid = new GridLayout(this);
        grid.setColumnCount(5);
        grid.setPadding(0, dp(8), 0, dp(8));
        for (int color : colors) {
            Button swatch = new Button(this);
            swatch.setContentDescription(String.format(Locale.US, "#%06X", 0xFFFFFF & color));
            swatch.setBackground(makeRounded(color, 18));
            swatch.setOnClickListener(v -> setBrushColor(color));
            GridLayout.LayoutParams params = new GridLayout.LayoutParams();
            params.width = dp(42);
            params.height = dp(42);
            params.setMargins(dp(3), dp(3), dp(3), dp(3));
            grid.addView(swatch, params);
        }
        return grid;
    }

    private View buildTimeline() {
        LinearLayout area = new LinearLayout(this);
        area.setOrientation(LinearLayout.HORIZONTAL);
        area.setGravity(Gravity.CENTER_VERTICAL);
        area.setPadding(dp(10), dp(8), dp(10), dp(8));
        area.setBackgroundColor(Color.rgb(20, 22, 30));

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.VERTICAL);
        actions.setGravity(Gravity.CENTER);
        Button add = miniButton("＋ 空白帧");
        add.setOnClickListener(v -> { canvasView.addBlankFrame(); refreshTimeline(); });
        Button duplicate = miniButton("⧉ 复制帧");
        duplicate.setOnClickListener(v -> { canvasView.duplicateFrame(); refreshTimeline(); });
        Button delete = miniButton("－ 删除帧");
        delete.setOnClickListener(v -> { canvasView.deleteCurrentFrame(); refreshTimeline(); });
        actions.addView(add);
        actions.addView(duplicate);
        actions.addView(delete);
        area.addView(actions, new LinearLayout.LayoutParams(dp(116),
                ViewGroup.LayoutParams.MATCH_PARENT));

        HorizontalScrollView horizontal = new HorizontalScrollView(this);
        horizontal.setFillViewport(true);
        timelineStrip = new LinearLayout(this);
        timelineStrip.setOrientation(LinearLayout.HORIZONTAL);
        timelineStrip.setGravity(Gravity.CENTER_VERTICAL);
        horizontal.addView(timelineStrip);
        area.addView(horizontal, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.MATCH_PARENT, 1f));
        return area;
    }

    private void refreshTimeline() {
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
            item.addView(thumb, new LinearLayout.LayoutParams(dp(106), dp(72)));
            TextView number = text(String.valueOf(i + 1), 12, TEXT);
            number.setGravity(Gravity.CENTER);
            item.addView(number, new LinearLayout.LayoutParams(dp(106), dp(24)));
            item.setOnClickListener(v -> selectFrame(index));
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(dp(118), dp(108));
            params.setMargins(dp(3), 0, dp(3), 0);
            timelineStrip.addView(item, params);
            timelineItems.add(item);
        }
        updateTimelineSelection();
    }

    private void refreshCurrentThumbnail() {
        int index = canvasView.currentIndex();
        if (index < 0 || index >= timelineItems.size()) return;
        LinearLayout item = timelineItems.get(index);
        ImageView image = (ImageView) item.getChildAt(0);
        image.setImageBitmap(makeThumbnail(canvasView.frames().get(index)));
    }

    private Bitmap makeThumbnail(AnimationFrame frame) {
        Bitmap composite = frame.composite(Color.WHITE);
        Bitmap thumb = Bitmap.createScaledBitmap(composite, 212, 144, true);
        if (thumb != composite) composite.recycle();
        return thumb;
    }

    private void selectFrame(int index) {
        canvasView.selectFrame(index);
        updateTimelineSelection();
    }

    private void updateTimelineSelection() {
        int selected = canvasView.currentIndex();
        for (int i = 0; i < timelineItems.size(); i++) {
            timelineItems.get(i).setBackground(makeRounded(i == selected ? ACCENT : PANEL_2, 10));
        }
        frameStatus.setText("第 " + (selected + 1) + " / " + canvasView.frames().size() + " 帧");
    }

    private void togglePlayback() {
        if (playing) {
            stopPlayback();
        } else {
            playing = true;
            canvasView.setEnabled(false);
            playbackHandler.post(playbackTick);
        }
    }

    private void stopPlayback() {
        playing = false;
        playbackHandler.removeCallbacks(playbackTick);
        if (canvasView != null) canvasView.setEnabled(true);
    }

    private void openGifPicker() {
        stopPlayback();
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("image/gif");
        startActivityForResult(intent, REQUEST_IMPORT_GIF);
    }

    private void openGifExporter() {
        stopPlayback();
        String stamp = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date());
        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("image/gif");
        intent.putExtra(Intent.EXTRA_TITLE, "逐帧画布_" + stamp + ".gif");
        startActivityForResult(intent, REQUEST_EXPORT_GIF);
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != RESULT_OK || data == null || data.getData() == null) return;
        if (requestCode == REQUEST_IMPORT_GIF) importGif(data.getData());
        if (requestCode == REQUEST_EXPORT_GIF) exportGif(data.getData());
    }

    private void importGif(Uri uri) {
        canvasView.setEnabled(false);
        toast("正在拆分 GIF 帧…");
        new Thread(() -> {
            List<AnimationFrame> imported = new ArrayList<>();
            try (InputStream input = getContentResolver().openInputStream(uri);
                 ByteArrayOutputStream bytes = new ByteArrayOutputStream()) {
                if (input == null) throw new IllegalStateException("无法读取文件");
                byte[] buffer = new byte[32 * 1024];
                int read;
                while ((read = input.read(buffer)) >= 0) bytes.write(buffer, 0, read);
                byte[] gif = bytes.toByteArray();
                Movie movie = Movie.decodeByteArray(gif, 0, gif.length);
                if (movie == null || movie.width() <= 0 || movie.height() <= 0) {
                    throw new IllegalArgumentException("这不是可解析的 GIF 文件");
                }

                int sourceWidth = movie.width();
                int sourceHeight = movie.height();
                double scale = Math.min(1d, Math.sqrt(500_000d / ((double) sourceWidth * sourceHeight)));
                scale = Math.min(scale, 1280d / Math.max(sourceWidth, sourceHeight));
                int width = Math.max(1, (int) Math.round(sourceWidth * scale));
                int height = Math.max(1, (int) Math.round(sourceHeight * scale));
                int duration = movie.duration() > 0 ? movie.duration() : 1000;
                int naturalCount = Math.max(1, (int) Math.ceil(duration / (1000d / fps)));
                int count = Math.min(60, naturalCount);

                for (int i = 0; i < count; i++) {
                    AnimationFrame frame = new AnimationFrame(width, height);
                    frame.reference = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
                    Canvas target = new Canvas(frame.reference);
                    target.drawColor(Color.WHITE);
                    int time = count == 1 ? 0 : (int) ((long) i * duration / count);
                    movie.setTime(time);
                    target.scale((float) width / sourceWidth, (float) height / sourceHeight);
                    movie.draw(target, 0, 0);
                    imported.add(frame);
                }
                runOnUiThread(() -> {
                    canvasView.setFrames(imported);
                    canvasView.setEnabled(true);
                    refreshTimeline();
                    toast("已导入 " + imported.size() + " 个 GIF 采样帧");
                });
            } catch (Exception e) {
                for (AnimationFrame frame : imported) frame.recycle();
                runOnUiThread(() -> {
                    canvasView.setEnabled(true);
                    toast("导入失败：" + safeMessage(e));
                });
            }
        }, "gif-import").start();
    }

    private void exportGif(Uri uri) {
        canvasView.setEnabled(false);
        toast("正在合成 GIF…");
        new Thread(() -> {
            try (OutputStream output = getContentResolver().openOutputStream(uri);
                 GifEncoder encoder = new GifEncoder(output, canvasView.canvasWidth(),
                         canvasView.canvasHeight(), fps)) {
                if (output == null) throw new IllegalStateException("无法创建输出文件");
                for (AnimationFrame frame : canvasView.frames()) {
                    Bitmap composite = frame.composite(Color.WHITE);
                    encoder.writeFrame(composite);
                    composite.recycle();
                }
                runOnUiThread(() -> {
                    canvasView.setEnabled(true);
                    toast("GIF 已保存");
                });
            } catch (Exception e) {
                runOnUiThread(() -> {
                    canvasView.setEnabled(true);
                    toast("导出失败：" + safeMessage(e));
                });
            }
        }, "gif-export").start();
    }

    private void showColorDialog() {
        int current = canvasView.brush().color;
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(22), dp(8), dp(22), 0);
        SeekBar red = colorSlider(content, "红 R", Color.red(current));
        SeekBar green = colorSlider(content, "绿 G", Color.green(current));
        SeekBar blue = colorSlider(content, "蓝 B", Color.blue(current));
        EditText hex = new EditText(this);
        hex.setHint("十六进制，例如 7C5CFF");
        hex.setText(String.format(Locale.US, "%06X", current & 0xFFFFFF));
        content.addView(hex);

        new AlertDialog.Builder(this)
                .setTitle("自定义画笔颜色")
                .setView(content)
                .setNegativeButton("取消", null)
                .setPositiveButton("应用", (dialog, which) -> {
                    String value = hex.getText().toString().trim().replace("#", "");
                    try {
                        if (value.length() == 6) setBrushColor(Color.parseColor("#" + value));
                        else setBrushColor(Color.rgb(red.getProgress(), green.getProgress(), blue.getProgress()));
                    } catch (IllegalArgumentException ignored) {
                        setBrushColor(Color.rgb(red.getProgress(), green.getProgress(), blue.getProgress()));
                    }
                }).show();
    }

    private SeekBar colorSlider(LinearLayout parent, String label, int value) {
        TextView title = text(label + "  " + value, 13, Color.DKGRAY);
        parent.addView(title);
        SeekBar bar = new SeekBar(this);
        bar.setMax(255);
        bar.setProgress(value);
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                title.setText(label + "  " + progress);
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) { }
            @Override public void onStopTrackingTouch(SeekBar seekBar) { }
        });
        parent.addView(bar);
        return bar;
    }

    private void setBrushColor(int color) {
        canvasView.brush().color = color;
        colorPreview.setText(String.format(Locale.US, "#%06X", color & 0xFFFFFF));
        colorPreview.setTextColor(contrastColor(color));
        colorPreview.setBackground(makeRounded(color, 10));
    }

    private void addSlider(LinearLayout panel, String title, int max, int initial,
                           ProgressAction action, ProgressLabel valueLabel) {
        LinearLayout heading = new LinearLayout(this);
        heading.setOrientation(LinearLayout.HORIZONTAL);
        TextView name = text(title, 13, MUTED);
        TextView value = text(valueLabel.label(initial), 12, TEXT);
        value.setGravity(Gravity.END);
        heading.addView(name, new LinearLayout.LayoutParams(0, dp(30), 1f));
        heading.addView(value, new LinearLayout.LayoutParams(dp(70), dp(30)));
        panel.addView(heading);
        SeekBar bar = new SeekBar(this);
        bar.setMax(max);
        bar.setProgress(initial);
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                action.apply(progress);
                value.setText(valueLabel.label(progress));
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) { }
            @Override public void onStopTrackingTouch(SeekBar seekBar) { }
        });
        panel.addView(bar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(38)));
    }

    private Button toolbarButton(String label) {
        Button button = new Button(this);
        button.setText(label);
        button.setTextColor(TEXT);
        button.setTextSize(13);
        button.setAllCaps(false);
        button.setPadding(dp(8), 0, dp(8), 0);
        button.setBackground(makeRounded(Color.rgb(49, 53, 68), 9));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(dp(100), dp(40));
        params.setMargins(dp(4), 0, dp(4), 0);
        button.setLayoutParams(params);
        return button;
    }

    private Button panelButton(String label) {
        Button button = toolbarButton(label);
        button.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(46)));
        return button;
    }

    private Button miniButton(String label) {
        Button button = new Button(this);
        button.setText(label);
        button.setTextColor(TEXT);
        button.setTextSize(11);
        button.setAllCaps(false);
        button.setPadding(0, 0, 0, 0);
        button.setBackground(makeRounded(PANEL_2, 8));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(dp(108), dp(34));
        params.setMargins(0, dp(2), 0, dp(2));
        button.setLayoutParams(params);
        return button;
    }

    private TextView text(String value, int sp, int color) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(sp);
        view.setTextColor(color);
        view.setGravity(Gravity.CENTER_VERTICAL);
        return view;
    }

    private View spacer(int dp) {
        View view = new View(this);
        view.setLayoutParams(new LinearLayout.LayoutParams(1, dp(dp)));
        return view;
    }

    private GradientDrawable makeRounded(int color, int radiusDp) {
        GradientDrawable background = new GradientDrawable();
        background.setColor(color);
        background.setCornerRadius(dp(radiusDp));
        return background;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private int contrastColor(int color) {
        double luminance = 0.299 * Color.red(color) + 0.587 * Color.green(color) + 0.114 * Color.blue(color);
        return luminance > 150 ? Color.BLACK : Color.WHITE;
    }

    private void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show();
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
        @Override public void onItemSelected(android.widget.AdapterView<?> parent, View view, int position, long id) {
            action.apply(position);
        }
        @Override public void onNothingSelected(android.widget.AdapterView<?> parent) { }
    }
}
