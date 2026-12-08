# 逐帧画布（FrameCanvas）

原创 Android 平板逐帧动画绘画 MVP，使用 Java 和 Android 原生 View 实现，无第三方运行时依赖。

## 构建

1. 使用 Android Studio 打开本目录。
2. 安装 Android SDK Platform 35 和 Build Tools 34.0.0 或更新版本。
3. 使用 JDK 17，并运行 `gradlew.bat assembleDebug` 或 `gradlew.bat assembleRelease`。

最低 Android 版本为 Android 8.0（API 26），默认横屏。

## 主要源码

- `MainActivity.java`：平板界面、时间轴、GIF 导入导出与播放。
- `FrameCanvasView.java`：画布、触控笔压力、笔刷渲染和洋葱皮。
- `AnimationFrame.java`：帧数据和撤销/重做历史。
- `GifEncoder.java`：无依赖 GIF89a 编码器。
