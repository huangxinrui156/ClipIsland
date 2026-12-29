# ClipIsland（剪贴岛）

[**下载 v0.1.5 正式版 APK**](https://github.com/huangxinrui156/ClipIsland/releases/download/v0.1.5/ClipIsland-v0.1.5.apk) · [更新说明](https://github.com/huangxinrui156/ClipIsland/releases/tag/v0.1.5)

剪贴岛是一个 Android 悬浮选图工具。保留原来的输入法，轻点胶囊即可选择截图、相册图片或临时收藏，复制后粘贴，或直接拖入支持图片拖放的应用。图片经本地只读 URI 传递，应用不申请联网权限。

## 安装和升级

- 支持 Android 10 及以上。正式版沿用此前正式版的包名和签名，可直接覆盖同签名的安装。无需先卸载。
- A、B 体验版使用独立包名。请先关闭它们的悬浮服务，再打开 **ClipIsland**。体验版的权限和设置不会自动迁移。
- 在首页允许悬浮窗和照片访问，开启灵动岛。完整照片权限用于自动发现新截图。通知和快捷磁贴可用于临时隐藏或恢复。

## 切换面板位置

轻点面板标题栏中的位置按钮即可切换，选择会自动保存。也可以在「外观与设置 → 面板与截图提示 → 面板位置」直接选择。

| 模式 | 展开位置 |
| --- | --- |
| 单手（默认） | 靠近屏幕底部，弹出键盘后上移 |
| 随行 | 跟随胶囊位置，上下空间不足时自动调整 |
| 顶部 | 固定在屏幕上方 |

键盘弹出时，缩略图以两行显示，上下滑动查看更多。面板根据系统报告的键盘高度预留聊天输入框空间，不读取聊天内容。浮动键盘、异常的系统边距或输入框扩展到多行时，可能仍有遮挡。

## 选图与复制

1. 拖动收起的胶囊调整位置，松手后自动保存。轻点展开，默认可多选。
2. 按发送顺序选图，轻点蓝色「复制 N 张」。点已选缩略图可单独移除，长按蓝色按钮可以整组拖放。
3. 切换到预览模式后轻点图片查看大图，双击缩放。收藏页只显示最近 300 张中的收藏。
4. 首页的「自动复制最新截图」默认开启，**会替换系统剪贴板中的内容**。关闭此开关后仍可手动复制。隐藏截图缩略图只影响胶囊的预览，不会关闭自动复制。

隐藏或关闭灵动岛时仍可在后台自动复制新截图；仅在进入排除应用或关闭开关时暂停。设置排除应用后需要使用情况访问权限，刚离开排除应用时可能短暂跳过复制。横屏隐藏只控制面板显示。部分厂商截图目录、延迟写入和仅选中照片授权可能导致识别失败。能否粘贴或接收多张图片取决于目标应用及输入法。

## 项目结构

```text
ClipIsland/
├── app/src/main/java/com/clipisland/app/
│   ├── ClipIslandApp.kt                 # 应用入口与轻量容器
│   ├── provider/ClipIslandMediaProvider.kt  # 零拷贝只读代理 ContentProvider
│   ├── data/
│   │   ├── model/Models.kt              # 数据模型与设置枚举
│   │   ├── media/ScreenshotClassifier.kt    # 截图识别规则（含单元测试）
│   │   ├── media/ScreenshotGate.kt     # 过滤旧图与重复的截图通知
│   │   ├── media/MediaRepository.kt     # MediaStore 查询与 ContentObserver 监听
│   │   ├── media/DragThumbnailCache.kt  # 有界拖动缩略图缓存（最多 24 张）
│   │   ├── settings/SettingsRepository.kt   # DataStore 持久化设置与收藏 ID
│   │   └── diagnostics/DragDiagnosticsStore.kt # 内存级拖放遥测日志
│   ├── core/
│   │   ├── DragHelper.kt                # 全局跨应用拖放、阴影绘制、复制/分享兜底
│   │   ├── HapticHelper.kt              # 触觉反馈封装
│   │   ├── PermissionHelper.kt          # 权限快照与系统设置深链
│   │   └── ForegroundAppMonitor.kt      # 低功耗前台应用监测（仅配置后运行）
│   ├── overlay/
│   │   ├── OverlayLifecycleOwner.kt     # 悬浮窗 Compose 宿主生命周期
│   │   ├── IslandState.kt               # 灵动岛状态枚举
│   │   ├── PanelPosition.kt            # 布局定位与输入框避让
│   │   ├── IslandOverlayController.kt   # WindowManager 悬浮窗控制器与穿透恢复
│   │   ├── DragBridgeActivity.kt        # 透明无动画 Activity 桥接兜底
│   │   ├── ServicePolicy.kt           # 灵动岛显示与后台自动复制解耦策略
│   │   ├── KeepAliveScheduler.kt      # JobScheduler / AlarmManager 巡检与恢复
│   │   ├── KeepAliveJobService.kt     # 15 分钟持久化巡检任务
│   │   ├── ClipIslandService.kt         # 前台静默服务与截图监听
│   │   ├── ClipIslandTileService.kt     # 控制中心快捷磁贴
│   │   └── ui/IslandComposables.kt      # 灵动岛胶囊与展开面板 UI
│   ├── receiver/
│   │   ├── BootCompletedReceiver.kt     # 开机/快启/升级自启恢复
│   │   └── ServiceKeepAliveReceiver.kt  # 划卡清理后保活拉起
│   └── ui/
│       ├── theme/Theme.kt               # 深浅色主题
│       ├── MainActivity.kt              # 主入口
│       ├── MainScreen.kt                # 首页/权限/拖放靶区/设置/诊断实验室
│       └── PreviewActivity.kt           # 全屏缩放预览页
├── app/src/test/                        # JVM 单元测试
└── docs/FEASIBILITY_AND_COLOROS_GUIDE.md # 技术可行性分析与 OPPO Find X9 Pro 设置指南
```

## 构建与验证

使用 JDK 17、Android SDK 36 和项目自带的 Gradle Wrapper。

~~~powershell
.\gradlew.bat testDebugUnitTest assembleDebug
.\gradlew.bat assembleRelease
~~~

默认 Release 使用 R8 优化且不包含签名密钥。此仓库的历史安装包采用原开发机的 Android Debug 证书。仅在原签名环境下使用以下命令生成可覆盖更新的非调试版。

~~~powershell
.\gradlew.bat -PclipIslandLegacySigning=true assembleRelease
~~~

输出目录为 `app/build/outputs/apk/release/`。使用不同证书构建的同包名 APK 无法直接覆盖安装。

可在「兼容与诊断」中检查本地图片读取，切换代理 URI 或透明 Activity 桥接模式。更多配置见 [ColorOS 适配指南](docs/FEASIBILITY_AND_COLOROS_GUIDE.md)。
