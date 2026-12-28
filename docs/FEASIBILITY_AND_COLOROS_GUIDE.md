# ClipIsland 技术可行性分析与 ColorOS 17 适配指南

## 一、核心可行性分析：第三方悬浮窗能否复刻 OPPO 中转站拖放体验？

### 1. 系统自带中转站 vs 第三方应用的本质差异

| 维度 | OPPO 系统自带中转站 | 第三方应用（ClipIsland） |
| --- | --- | --- |
| 窗口权限等级 | 系统特权窗口（SystemUI / 侧边栏服务） | 普通应用申请 `TYPE_APPLICATION_OVERLAY` |
| 发起全局拖放 | 系统直接接入 `DragDropController` 通道 | 依赖 `View.startDragAndDrop` + `DRAG_FLAG_GLOBAL` |
| 跨进程 URI 授权 | 系统可直接代理/提权访问原图 | 必须携带 `DRAG_FLAG_GLOBAL_URI_READ` 且源应用本身持有读取权 |
| 接收端兼容性 | 同样受目标应用 `OnDragListener` / `onReceiveContent` 决定 | 若目标应用接受系统拖放，则理论上可接受第三方 `content://` 图片 |

### 2. 三项关键技术风险与 ClipIsland 的工程应对

1. **风险 A：部分定制 ROM 拦截或丢弃非 Activity 悬浮窗的全局拖放事件**
   - 原因：部分安卓厂商 ROM 对 `TYPE_APPLICATION_OVERLAY` 发起的 `DRAG_FLAG_GLOBAL` 有焦点校验或输入通道限制。
   - 应对：ClipIsland 在「兼容与诊断」页内置三种可切换的窗口模式：
     - `无焦点悬浮窗（推荐）`：默认不抢焦点，完全不影响微信输入法输入状态。
     - `展开时获焦悬浮窗`：展开期间临时移除 `FLAG_NOT_FOCUSABLE`，满足部分系统的焦点校验。
     - `透明 Activity 桥接`：点击胶囊后拉起无动画透明 `DragBridgeActivity`，由标准 Activity 窗口发起全局拖放，拖动瞬间窗口缩为 1×1 并置 `FLAG_NOT_TOUCHABLE`。

2. **风险 B：直接传递 `content://media/...` 时目标应用抛出权限异常**
   - 原因：Android Scoped Storage 对 MediaStore URI 的跨进程临时授权更严格，部分 ROM 不会稳定传播读取权限。
   - 应对：ClipIsland 实现零拷贝只读代理 `ClipIslandMediaProvider`（`content://com.clipisland.app.media/image/{mediaId}`），不复制原图文件，仅转发 `openFileDescriptor("r")` 与元数据（文件名、大小、MIME 类型），并在拖放时附加 `DRAG_FLAG_GLOBAL_URI_READ`。同时也保留「直传 MediaStore URI」开关供对比测试。

3. **风险 C：展开面板遮挡目标输入框导致松手落回自己窗口**
   - 原因：悬浮窗如果停留在展开状态，拖放落点会命中悬浮窗自身而不是下方的 ChatGPT。
   - 应对：`startDragAndDrop` 返回 `true` 的瞬间，控制器立刻把悬浮窗收缩回顶部小指示条并添加 `FLAG_NOT_TOUCHABLE` 让触摸与拖放完全穿透；在 `ACTION_DRAG_ENDED` 时恢复（同时内置 18 秒看门狗，防止极少数 ROM 漏发结束事件导致悬浮窗卡死）。

### 3. 对 ChatGPT Android 客户端的诚实说明

- 你已实测 OPPO 系统自带中转站可以拖入 ChatGPT 输入框，这说明 **ChatGPT 客户端本身实现了图片拖放接收（`ACTION_DROP` / `OnReceiveContentListener`）**。
- 因此本项目的核心变量在于：**ColorOS 17 是否允许第三方 `TYPE_APPLICATION_OVERLAY`（或透明 Activity 桥接）发起携带 `DRAG_FLAG_GLOBAL_URI_READ` 的跨应用图片拖放**。
- 由于当前开发环境中未连接你的手机，该项必须在 OPPO Find X9 Pro 真机上通过本应用内置的「本机拖放验证靶区」和「诊断与兼容」遥测日志实测确认。若极个别场景目标应用仍拒绝接收，点击顶部胶囊 `未接收 · 点此复制` 会立即写入剪贴板（保留零拷贝代理 URI）。

---

## 二、OPPO Find X9 Pro（ColorOS 17）安装与必开设置清单

> 不同版本 ColorOS 的菜单文案可能略有差异，请以手机实际显示名称为准。

1. **安装 APK**
   - 将 `dist\ClipIsland-v0.1.0-debug.apk` 传到手机安装（或通过 `adb install -r` 安装）。
2. **悬浮窗权限（必需）**
   - 打开 ClipIsland → 首页权限清单 → 点击「显示在其他应用上层」→ 找到 **ClipIsland** 并允许。
3. **照片访问权限（必需，务必选“始终全部允许”）**
   - 授权时请**不要**选择“仅允许部分照片”，否则截图后无法自动出现在灵动岛。
   - 如误选，请点击应用内「去更改」→ 权限 → 照片和视频 → **始终全部允许**。
4. **通知权限（建议）**
   - 允许静默前台服务通知。当你在全屏看剧时上滑隐藏了灵动岛，可随时下拉通知栏或用控制中心「剪贴岛」磁贴一键恢复。
5. **后台保活设置（ColorOS 强烈建议）**
   - 应用信息 → 耗电管理 / 电池 → 允许后台运行 / **不优化电池**。
   - 如开启了「开机后自动运行」，请在手机管家/应用管理中打开 ClipIsland 的 **自启动** 权限。
   - 建议在多任务卡片中下拉锁定 ClipIsland（按需，可防止一键清理杀掉悬浮服务）。
6. **使用情况访问权限（可选）**
   - 仅当你需要“进入指定游戏或视频 App 自动隐藏灵动岛”时开启。
7. **挖孔位置微调**
   - 开启灵动岛后，进入「外观与设置」微调水平/垂直偏移、胶囊宽高与透明度，使其与 Find X9 Pro 前置摄像头开孔自然贴合。

---

## 三、真机验证建议顺序

1. **第一步（验证代理 URI 与拖放管道）**：在 ClipIsland 首页开启灵动岛 → 点击顶部胶囊展开 → 按住图片拖入下方的「本机拖放验证靶区」→ 观察是否显示缩略图与“验证成功”。
2. **第二步（验证 ChatGPT 默认模式）**：保持「无焦点悬浮窗 + 零拷贝代理 Provider」→ 截一张图观察顶部胶囊微缩提示 → 打开 ChatGPT → 展开灵动岛并拖入输入框。
3. **第三步（若第二步失败，按顺序切换排查）**：
   - 将 **URI 传递模式** 改为「直传 MediaStore URI」再试一次；
   - 若 `start=false` 或始终未接收，将 **悬浮窗拖放发起模式** 改为「展开时获焦悬浮窗」；
   - 仍不行则改为「透明 Activity 桥接」。
4. **第四步（反馈诊断结果）**：切回「兼容与诊断」页点击「复制」日志，把 `start / drop / uriMode / winMode / note` 结果发回来，即可针对性优化。
