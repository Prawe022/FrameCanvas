# FrameCanvas / 帧绘动画 0.2.0

原创 Android 平板逐帧动画应用，使用 Java 和原生 Android API 实现，无运行时第三方依赖。

## 构建

需要 JDK 17 和 Android SDK 35。在工程根目录配置 `local.properties` 中的 `sdk.dir`，然后执行：

```text
gradlew assembleDebug
gradlew assembleRelease
```

源码包含多图层逐帧画布、笔压绘制、洋葱皮、可变帧时长时间轴、GIF/视频参考帧导入、分层工程文件、GIF 编码和原生 H.264/MP4 导出。

`release` 当前沿用开发签名配置，发布前请在 `app/build.gradle` 中换成自己的正式签名。
