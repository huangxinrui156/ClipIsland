# ClipIsland（剪贴岛）

<p>
  <a href="https://github.com/huangxinrui156/ClipIsland/releases/latest/download/ClipIsland-v0.1.1-debug.apk">
    <img src="https://img.shields.io/badge/下载最新%20APK-v0.1.1%20(55MB)-2563EB?style=for-the-badge&logo=android&logoColor=white" alt="下载最新 APK" />
  </a>
  &nbsp;
  <a href="https://github.com/huangxinrui156/ClipIsland/releases/latest">
    <img src="https://img.shields.io/badge/Releases-查看更新说明-18181B?style=for-the-badge&logo=github&logoColor=white" alt="查看 Releases" />
  </a>
</p>

> 📱 **快捷安装**：手机打开本页后点击上方 **「下载最新 APK」** 按钮即可直连下载（备用：[直接下载链接](https://github.com/huangxinrui156/ClipIsland/releases/latest/download/ClipIsland-v0.1.1-debug.apk) ｜ [Releases 页面](https://github.com/huangxinrui156/ClipIsland/releases/latest)）。

ClipIsland 是一款面向日常高频使用的 **纯本地、零拷贝、无需 Root、不修改输入法** 的 Android 灵动岛图片快速输入与拖放工具，优先针对 **OPPO Find X9 Pro（ColorOS 17）** 与 **ChatGPT Android 客户端** 场景设计。

你可以在继续使用 **微信输入法** 的同时，通过屏幕顶部与前置摄像头自然融合的灵动岛胶囊，快速展开并拖放最近截图、相册图片或收藏表情包。

## 核心特性

- **100% 本地离线**：Manifest 刻意未声明 `android.permission.INTERNET` 权限，所有图片与偏好仅在本地处理。
- **零拷贝只读代理 Provider**：通过 `ClipIslandMediaProvider`（`content://com.clipisland.app.media/image/{mediaId}`）将系统 MediaStore 图片按需代理给拖放目标，**不重复复制原图到私有缓存**，并配合 `DRAG_FLAG_GLOBAL | DRAG_FLAG_GLOBAL_URI_READ` 进行临时只读授权。
- **截图自动感知与灵动提示**：监听 `MediaStore` 变化（350ms 防抖），自动识别 ColorOS `Pictures/Screenshots`、`DCIM/Screenshots` 及中文截屏/长截屏目录，顶部胶囊以弹性动画弹出微缩预览。
- **四大分类管理**：
  - `最近`：按时间倒序浏览最近图片（最多 300 张，轻量低内存）。
  - `截图`：自动过滤普通截图与长截图。
  - `相册`：按系统文件夹分组浏览其他图片。
  - `收藏`：仅记录 MediaStore ID，零拷贝固定常用图片/表情包。
- **拖放与快捷操作**：
  - 按住单图拖出，面板瞬间收起并附加 `FLAG_NOT_TOUCHABLE` 穿透，不遮挡 ChatGPT 输入框。
  - 多选模式支持批量拖放、一键复制、系统分享与批量收藏。
  - 点击图片支持全屏缩放预览（双指缩放、收藏、复制、分享）。
  - 若目标应用未接收拖放，顶部胶囊会提示 `未接收 · 点此复制` 作为兜底。
- **Apple Dynamic Island 视觉与个性化**：
  - 自动读取 `DisplayCutout` 挖孔坐标并支持水平/垂直偏移、宽度、高度、透明度实时微调。
  - 支持跟随系统 / 深色 / 浅色模式。
  - 可开关弹性动画、触觉反馈、新截图提示、横屏/全屏自动隐藏、开机自启动。
  - 支持配置「指定应用自动隐藏」（需可选的“使用情况访问权限”）。
  - 支持下拉控制中心磁贴（Tile）与通知栏按钮一键临时隐藏/恢复。
- **ColorOS 17 兼容与诊断实验室**：
  - 支持在「代理 Provider」与「直传 MediaStore URI」之间一键切换。
  - 支持在「无焦点悬浮窗（推荐，不影响微信输入法）」「展开时获焦悬浮窗」「透明 Activity 桥接」三种发起模式之间切换。
  - 内置「本机拖放验证靶区」与实时拖放遥测日志（可复制诊断结果）。

## 项目结构

```text
ClipIsland/
├── app/src/main/java/com/clipisland/app/
│   ├── ClipIslandApp.kt                 # 应用入口与轻量容器
│   ├── provider/ClipIslandMediaProvider.kt  # 零拷贝只读代理 ContentProvider
│   ├── data/
│   │   ├── model/Models.kt              # 数据模型与设置枚举
│   │   ├── media/ScreenshotClassifier.kt    # 截图识别规则（含单元测试）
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
│   │   ├── IslandOverlayController.kt   # WindowManager 悬浮窗控制器与穿透恢复
│   │   ├── DragBridgeActivity.kt        # 透明无动画 Activity 桥接兜底
│   │   ├── ClipIslandService.kt         # 前台静默服务与截图监听
│   │   ├── ClipIslandTileService.kt     # 控制中心快捷磁贴
│   │   └── ui/IslandComposables.kt      # 灵动岛胶囊与展开面板 UI
│   ├── receiver/BootCompletedReceiver.kt    # 开机自启广播接收
│   └── ui/
│       ├── theme/Theme.kt               # 深浅色主题
│       ├── MainActivity.kt              # 主入口
│       ├── MainScreen.kt                # 首页/权限/拖放靶区/设置/诊断实验室
│       └── PreviewActivity.kt           # 全屏缩放预览页
├── app/src/test/                        # JVM 单元测试
└── docs/FEASIBILITY_AND_COLOROS_GUIDE.md # 技术可行性分析与 OPPO Find X9 Pro 设置指南
```

## 构建与安装

开发环境要求：JDK 17、Android SDK（API 36）。项目 `settings.gradle.kts` 已内置阿里云 Maven 镜像以加速国内依赖拉取。

```powershell
# 运行单元测试并编译 Debug APK
.\gradlew.bat testDebugUnitTest assembleDebug

# APK 输出位置
# app\build\outputs\apk\debug\app-debug.apk
# dist\ClipIsland-v0.1.0-debug.apk
```

安装至已开启 USB 调试的手机：

```powershell
adb install -r dist\ClipIsland-v0.1.0-debug.apk
```

## 已知限制与待实机验证项

1. **第三方应用跨应用拖放兼容性**：当前开发环境中未连接真机，尚未在 OPPO Find X9 Pro（ColorOS 17）实机验证 `TYPE_APPLICATION_OVERLAY` 拖入 ChatGPT Android 客户端的结果。请安装后优先通过「本机拖放验证靶区」和 ChatGPT 输入框测试，并结合「兼容与诊断」页中的遥测日志确认是否需要切换为「透明 Activity 桥接」。
2. **多图批量拖放接收端差异**：ClipIsland 会正确打包多张图片 URI 进 `ClipData` 并授予读取权限，但并非所有第三方应用（包括特定版本 ChatGPT）都支持在单次 `ACTION_DROP` 中解析多张图片。
3. **Android 14+ 部分照片授权限制**：如果在系统弹窗中选择了“仅允许部分照片”，新截图不会自动出现在剪贴岛，请在系统设置中改为“始终全部允许”。
4. **相册视图当前统计范围**：为降低内存与查询耗时，当前 `最近` / `相册` 聚合来自最近 300 张图片；如需浏览更早历史图片，后续可补充按相册分页加载。
5. **当前构建为 Debug 签名包**：自用可直接安装测试；长期安装迭代建议配置固定 Release keystore 签名，避免覆盖安装冲突。

详细技术限制说明与 OPPO Find X9 Pro 权限配置步骤请查看 [FEASIBILITY_AND_COLOROS_GUIDE.md](docs/FEASIBILITY_AND_COLOROS_GUIDE.md)。
