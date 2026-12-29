# 剪贴岛 v0.1.4 A/B 体验工程

基于 main 的 7808baf，独立打包，没有合入主项目。两个变体使用不同应用 ID，原版数据不会自动迁移。切换体验时请先关闭另一版服务，防止两枚胶囊重叠或相互覆盖剪贴板。

- near / A 随行。胶囊附近展开，空间不足时上移。
- reach / B 单手。面板靠下展开，输入法显示时上移并预留输入框间距。
- 两版通用。拖动收起的胶囊即可移位，松手保存。轻点胶囊打开多选面板，按顺序点选，再点蓝色按钮复制。选中栏可逐张移除，长按蓝色按钮仍可拖放。点预览模式后可打开大图，双击切换缩放。
- 首页可以单独关闭自动复制和隐藏截图缩略图。授予完整照片权限并开启服务后，检测到新截图会覆盖系统剪贴板。只取最近一次写入的图片，不会自动发送。截图提示和自动复制分别开关。临时隐藏时暂停，配置排除名单后需要授予使用情况权限，刚离开排除应用后约 5 秒内也会保守跳过。横屏自动隐藏只控制显示。
- 识别依赖系统媒体库时间、ID 和截图目录，未知厂商路径、滚动截图或极慢保存可能漏检。输入法是否提供多图粘贴由接收端决定。强行停止应用可能使已复制的临时 URI 失效。
- 收藏仍为最近 300 张中的临时收藏。外观与设置可调整位置、大小、面板高度、每行图片和提示时长，也可以恢复默认位置。

## 构建

需 JDK 17、Android SDK 36。设置 ANDROID_HOME 或自行创建本机 local.properties。体验包使用本机已有 Debug 密钥及 R8 优化，不附带任何签名私钥。使用同一密钥和应用 ID 才能覆盖更新。

~~~powershell
.\gradlew.bat :app:assembleNearTrial :app:assembleReachTrial :app:testNearDebugUnitTest :app:testReachDebugUnitTest --no-daemon --max-workers=3
~~~

产物位于 app/build/outputs/apk/near/trial 和 app/build/outputs/apk/reach/trial。Debug 单元测试覆盖两个变体的共享逻辑。不同于普通 Debug 构建，Trial 使用 Release 的优化配置，并继续用 Debug 密钥签名。
