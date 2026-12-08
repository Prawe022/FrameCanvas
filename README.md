# FrameCanvas / 帧绘动画 0.3.0

原创 Android 平板逐帧动画应用，使用 Java 和原生 Android API 实现，无运行时第三方依赖。

## 构建

需要 JDK 17 和 Android SDK 35。在根目录的 `local.properties` 中设置 `sdk.dir`，然后执行：

```text
gradlew assembleDebug
gradlew assembleRelease
```

0.3.0 包含统一画布变换、连续笔尖盖章引擎、HSV 色轮、吸管、MyPaint `.myb` 常用参数导入、PNG 笔尖、多图层动画时间轴、工程文件、GIF 和 MP4 导出。

`release` 当前使用开发签名，正式发布前请更换自己的发布证书。
