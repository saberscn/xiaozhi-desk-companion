# DECISIONS

> 只追加、不删除。推翻旧决策时追加新条目并写明替代哪条及原因。

## D-001 采用“文件系统交接”模式
- 日期：2026-12-31
- 决策：项目跨多轮迭代，用 `docs/agent/` 下四个文件承载状态与决策，不依赖聊天历史记忆。
- 原因：避免上下文压缩导致约束与进度丢失。
- 事实优先级：用户最新指令 > DECISIONS.md > PROJECT_STATE.md > HANDOFF.md > 聊天历史；冲突或缺失的关键设定先问用户，不猜测。

## D-002 工作目录空仓库：从远端 `main` 克隆初始化
- 日期：2026-12-31
- 决策：工作目录原为空且非 git 仓库，经用户确认，从 `https://github.com/saberscn/xiaozhi-desk-companion.git` 克隆 `main`（commit `005b9ba`）后初始化交接文件。
- 原因：避免在无代码依据时编造架构与完成度。

## D-003 方案分层与状态机优先级按用户需求固定
- 日期：2026-12-31
- 决策：屏幕状态机、音频监听、配置界面、权限引导优先做在 Android 壳 Kotlin 层；Go 层尽量少改。状态机优先级 `nightOff > xiaozhiActive > alwaysOnClock > soundWake > screenOff`。
- 原因：用户明确技术实现要求；Android 壳掌握 PowerManager/ForegroundService/UI 权限等能力，Go 侧现有代码不含这些控制面。
- 备注：待 Android 壳源码接入后复核可复用点。

## D-004 待决：Android 壳源码获取方式（未拍板，勿视为已定）
- 日期：2026-12-31
- 现状：本仓库仅含 Go 服务端，无 Android 壳工程；阶段 A（改名/换图标/原生设置界面）依赖 Android 壳。
- 候选：A. 克隆上游 `zanjie1999/workdayAlarmClockAndroid` 作为壳基础并保留署名；B. 新建独立 Android 壳工程；C. 用户提供自定义 Android 壳路径。
- 处理：已列入 HANDOFF 待用户确认，确认后在此追加正式决策。
- 补充（2026-12-31）：用户说明 Android 壳源码在 GitHub 仓库，且由另一个对话负责开发；本对话只负责搭建不依赖 Android Studio 的 APK 构建环境。D-004 仍由开发对话拍板。

## D-005 本机免 Android Studio 的 APK 构建环境（已落地）
- 日期：2026-12-31
- 决策：采用「命令行工具链」：Temurin JDK 21 为默认（`D:\Development\Java\jdk-21`），另装 Temurin JDK 11（`D:\Development\Java\jdk-11`）作旧 Gradle/AGP 回退；Go 1.27.5（`D:\Development\go`）；复用已有 Android SDK（`C:\Users\Administrator\AppData\Local\Android\Sdk`）。
- 系统环境变量（Machine 级）：`JAVA_HOME=D:\Development\Java\jdk-21`、`ANDROID_HOME`/`ANDROID_SDK_ROOT`=SDK 路径，PATH 追加 `jdk-21\bin`、`D:\Development\go\bin`、SDK 的 `platform-tools`、`cmdline-tools\latest\bin`、`emulator`，并移除失效的 `D:\Development\Java\jdk1.8\bin`。
- Go 配置：`go env -w GOPROXY=https://goproxy.cn,direct GOSUMDB=sum.golang.google.cn`（go.dev 直连不可用，golang.google.cn / goproxy.cn 可用）。
- 原因：用户要求本对话只搭建免 Android Studio 的构建环境；上游壳 `zanjie1999/workdayAlarmClockAndroid` 用 Gradle 7.2 + AGP 7.1.2，仅支持 JDK 11，现代壳用 JDK 17/21，双 JDK 覆盖。
- 验证：`go build` 生成 Windows exe、`GOOS=android GOARCH=arm64 -tags app` 与 `GOOS=linux GOARCH=arm -tags app` 生成 `.so` 均成功；用缓存 Gradle 8.13 + AGP 8.7.3 + JDK 21 在临时目录构建最小 Android 工程成功产出 debug APK（BUILD SUCCESSFUL）。

## D-006 Android 壳采用方案 A：克隆上游到 `android/`（解决 D-004 待决）
- 日期：2026-12-31
- 决策：用户本轮确认选择“克隆上游”。已将 `https://github.com/zanjie1999/workdayAlarmClockAndroid` 的 `master`（`d6fe48a8`）克隆到本仓库 `android/`（嵌套 git 仓库，保留其 LICENSE 与上游署名）。
- 原因：符合“尽量复用原项目”与保留上游署名要求；后续阶段 A/B/C/D 均在该壳 Kotlin 层实施。
- 备注：`android/` 在根仓库中当前为未跟踪目录，提交/子模块策略待定。

## D-007 保留 Android 壳原始工具链（AGP 7.1.2 + Gradle 7.2 + JDK 11 + compileSdk 32）
- 日期：2026-12-31
- 决策：不升级 AGP/Kotlin，继续用上游配置；Gradle 7.2 从腾讯镜像下载解压到 `D:\Development\gradle-7.2` 直接调用（不改 wrapper 配置）；SDK 补装 `platforms;android-32` 与 `build-tools;32.0.0`。
- 原因：最小改动，避免 AGP 8 抬高 minSdk/改 namespace 破坏上游对老设备的兼容；镜像下载避免 services.gradle.org 经代理超时。
- 验证：`assembleFullDebug`、`assembleFullRelease` 均 BUILD SUCCESSFUL。

## D-008 允许中文路径构建：`android.overridePathCheck=true`
- 日期：2026-12-31
- 决策：在 `android/gradle.properties` 增加 `android.overridePathCheck=true`。
- 原因：工作目录含中文“【工作同步】”，AGP 7.1.2 默认拒绝；开启后构建正常。
- 备注：`build.sh`/`build.bat` 的 Android 工程路径已改为仓库内 `android`。

## D-009 阶段 A 图标与应用名方案
- 日期：2026-12-31
- 决策：`app_name` 改为“小智桌面助手”；新建 `mipmap-anydpi-v26/ic_launcher(_round).xml` 自适应图标（蓝紫渐变背景 + 白色时钟/声波前景），并重绘 `mipmap-xhdpi` 旧式 webp 图标。
- 原因：满足“Android 8+ Adaptive Icon、替换图标”；保持图标含义与桌面时钟+语音助手定位一致。
- 备注：根目录未跟踪的 `logo.svg`（深色底+青色声波）不是本次生成的，暂未采用；若要统一品牌请确认后替换。
- 构建/验证：`aapt2 dump badging` 确认 label 与 icon；Release APK 已打入 Go 的 `libWorkdayAlarmClock.so`。Release 为未签名包（`app-full-release-unsigned.apk`），签名配置待定。

## D-010 移除开屏推广提示文案
- 日期：2026-12-31
- 决策：删除 `MainActivity`、`ClockActivity`、`DeskActivity` 首次打开时弹出的两条 Toast（“在哔哩哔哩/公众号关注 郑羊羊 查看使用教程”“免费开源，禁止商用，如为购买所得，请举报退款”），以及 `MainActivity` 电池优化提示框中的同款两句；保留“访问：控制台地址”提示、操作引导 tips、`uninstall_tip` 中的许可证/署名声明与 `LICENSE`。
- 原因：用户明确要求去掉启动时显示的这段文字。

## D-011 应用内“工作咩闹钟”统一改为“小智助手”
- 日期：2026-12-31
- 决策：`android/app/src/main` 与 `voicewake` 清单中所有“工作咩闹钟”替换为“小智助手”；清单里 `ClockActivity`/`DeskActivity` 标签改为“小智时钟”“小智大屏时钟”；`player/player.go` 的 `ECHO 工作咩闹钟` 同步改为 `ECHO 小智助手`，`MeService.kt` 对应比较值同步修改（否则空闲回显会被当成消息显示）。
- 备注：桌面显示名仍为“小智桌面助手”（D-009）；`LICENSE`、`uninstall_tip` 与上游仓库地址保留，不删署名。

## D-012 语音唤醒/AI 降噪引擎全部移植进主 APK，不再依赖外部插件 APK
- 日期：2026-12-31
- 背景：原实现把唤醒引擎放在独立 APK `com.zyyme.workdayalarmclock.voicewake`（上游 release tag `voicewake`），主程序用 DexClassLoader 加载；该“插件”并非通用第三方插件，而是本应用专用纯类库 APK，源码就在本仓库 `voicewake/`（sherpa-onnx 封装 + KWS/GTCRN 模型 + 三类 ABI 的 so）。
- 决策：将 `voicewake/src/main/java/com/k2fsa`、`.../voicewake/WakeWordEngine.kt` 复制到 `app/src/main/java`；assets（`kws/*`、`gtcrn_simple.onnx`）复制到 `app/src/main/assets`；so（`libsherpa-onnx-*.so`、`libonnxruntime.so`）复制到 `app/libs/{arm64-v8a,armeabi-v7a,x86}`；`app/build.gradle` 增加 `aaptOptions.noCompress "onnx","txt"` 与 `packagingOptions.jniLibs.useLegacyPackaging = true`；`VoiceWakeBridge.kt` 改为直接 `WakeWordEngine()`，用主包 assets；`MeUpdater.isPluginInstalled()` 改为“内置且 Android 5.0+”，`isPluginOutdated()` 恒 false（不再弹插件下载/更新引导）；`proguard-rules.pro` 增加 `-keep class com.k2fsa.sherpa.onnx.**` 等规则（JNI 符号为 `Java_com_k2fsa_sherpa_onnx_*`，混淆会 UnsatisfiedLinkError）。
- 结果：APK 内置唤醒与降噪能力，无需安装插件；Debug 约 50MB、Release 约 44MB（含三 ABI so 与模型）。`voicewake/` 模块保留仅作参考，不再参与主包运行。
- 验证：`assembleFullDebug`、`assembleFullRelease` 成功；APK 内含模型（Stored 不压缩）、sherpa/onnx so；Release dex 保留 `Lcom/k2fsa/sherpa/onnx/KeywordSpotter;`。未上真机实测唤醒效果。

## D-013 采用 `logo.svg` 作为统一图标，并清理 Web/Android 残留品牌
- 日期：2026-12-31
- 决策：
  - Android 图标改用仓库根目录 `logo.svg` 风格：`#1E2A44` 深色底 + 五根 `#35D0BA` 青色圆头声波竖条（自适应前景/背景、旧式 webp、voicewake 模块图标一并替换）。
  - Go Web 配置页 `router/static/favicon.ico` 由同一 logo 重新生成（16/32/48/64/128/256 多尺寸）；`index.html` 的 `<title>` 与页面主标题改为“小智助手”；`style.css` 注释同步。
  - 清理 Android 侧残留“咩”品牌：`咩应用列表/咩播放列表/咩Web浏览器` 标签、“咩咩”副标题/通知/媒体艺术家默认值、“咩IP摄像头”标题、“启动咩Moonlight失败”日志；Go 启动日志改为“小智助手”。
- 原因：用户已实测 Debug APK，认可名称/唤醒，但要求图标换成 `logo.svg`，并去掉 Web 配置页“工作咩闹钟”标题和羊卡通圆形图标及原作者个人印记。
- 保留：`LICENSE`（咩License 名称）、`uninstall_tip` 中的许可证/署名声明、上游仓库地址（法律与署名要求）。README 未改。

## D-014 澄清“阶段 B”范围：屏幕/唤醒配置模型，与小智 AI 大模型配置无关
- 日期：2026-12-31
- 现状：小智 AI 连接/官方服务器激活已有独立设置页（`settings_xiaozhi.xml` + `XiaozhiFragment`），大模型由小智官方提供，本项目不配置大模型/自定义服务器。
- 决策：原“阶段 B”仅指屏幕与唤醒规则引擎所需的**本地配置模型**（长亮时段 alwaysOnRanges、夜间熄屏时段 nightOffRanges、静音超时 silenceTimeoutMinutes、声音阈值 soundThresholdDb、唤醒亮度 wakeBrightness、时钟亮度 clockBrightness、环境监听开关 enableMicMonitor、小智常驻开关 enableXiaozhiAlwaysOn、时钟样式 clockStyle）及 Android 原生设置页“屏幕与唤醒”（含恢复默认）；完全不动小智 AI 设置页与连接逻辑。
- 阶段重新编排见 TODO.md / PROJECT_STATE.md：1 配置模型+设置页 → 2 状态机与亮熄屏引擎 → 3 环境声音监听与小智/唤醒麦克风共存 → 4 生活助手扩展入口 → 5 跨设备能力/权限降级/测试清单/README。

## D-015 阶段 1：屏幕/唤醒配置模型存储与默认值方案
- 日期：2026-12-31
- 决策：
  - 新增 `ScreenWakeConfig.kt`：`ScreenWakeConfig` 数据模型、`TimeRange`（支持跨零点）、`ScreenWakeConfigStore`（load/parse/validate/format/resetDefaults）。
  - 键写入 `MeSettings`（`me_settings` SharedPreferences）：`always_on_ranges`、`night_off_ranges`、`silence_timeout_minutes`、`sound_threshold_db`、`wake_brightness`、`clock_brightness`、`enable_mic_monitor`、`enable_xiaozhi_always_on`；`clock_style` 复用已有 `KEY_CLOCK_STYLE`（`classic`/`dynamic`）。
  - 时段字符串格式：`HH:mm-HH:mm`，多段用逗号分隔（兼容中文逗号/分号、`HHmm`）；留空不启用；跨零点（如 `23:00-06:00`）允许，起止相同视为非法。
  - 默认值：长亮/夜间时段为空（默认不改现有屏幕行为）、静音超时 30 分钟、声音阈值 -40 dBFS、亮屏亮度 200、时钟亮度 128、环境监听关、小智常驻开、时钟样式 `classic`。
  - 设置页：`settings_root.xml` 时钟设置分类下新增“屏幕与唤醒”入口 → `ScreenWakeFragment` + `settings_screen_wake.xml`；含时段文本校验、SeekBar、时钟样式 ListPreference、“恢复默认”确认弹窗；全程走 `MePreferenceDataStore`/`MeSettings`，不受现有“小智AI”设置影响。
- 验证：`assembleFullDebug` 编译成功；未真机点验 UI 交互。

## D-016 时间段设置改为时间选择器（TimePickerDialog）
- 日期：2026-12-31
- 背景：用户反馈“长亮显示时钟时段/夜间强制熄屏时段”用文本填写不直观、不知道格式。
- 决策：设置页去掉文本框输入，改为点击条目依次弹出 24 小时制时间选择器（开始时间 → 结束时间）；开始时间对话框提供“清除”按钮清空该时段；开始=结束会提示并拒绝保存；跨零点显示“（次日）”。存储格式仍为 `HH:mm-HH:mm`（兼容旧数据与多段解析），`ScreenWakeConfigStore` 解析逻辑保留。
- 影响文件：`settings_screen_wake.xml`、`ScreenWakeFragment.kt`（移除 `EditTextPreference` 逻辑）。

## D-017 阶段 2：屏幕与唤醒规则引擎实现方案
- 日期：2026-12-31
- 决策：
  - 新增 `ScreenWakeEngine.kt`（由 `MeService` 持有，`onCreate` 启动、`onDestroy` 停止），每 1 秒读取 `ScreenWakeConfigStore.load()` 评估状态机：`NIGHT_OFF > XIAOZHI_ACTIVE > ALWAYS_ON_CLOCK > SOUND_WAKE > SCREEN_OFF`。
  - 判定：夜间/长亮时段按 `TimeRange.contains`；小智会话读取 `XiaozhiAssistant.isSessionActive()`（仅在 `enable_xiaozhi_always_on` 开启时生效）；声音唤醒状态根据 `enable_mic_monitor` 与最近一次声音时间 `lastSoundAtMs`（`notifySoundActivity()` 刷新；阶段 3 由 AudioRecord 阈值检测调用）；静音超时默认 30 分钟。
  - 动作：长亮/小智/声音状态使用 `SCREEN_BRIGHT_WAKE_LOCK|ACQUIRE_CAUSES_WAKEUP` 保持常亮并按配置应用亮度（窗口属性 + 有写系统权限时写 `Settings.System`）；夜间状态与静音超时用设备管理员 `lockNow()` 锁屏（无管理员权限只记日志，不弹窗）；长亮状态进入时若时钟界面未在前台则启动时钟 Intent。只做状态切换动作，不每秒重复。
  - 兼容：默认配置（时段为空、环境监听关）下不主动熄屏，保留原系统超时/摄像头亮度/环境光逻辑；`MeService.refreshScreenWakeEngine()` 供设置变化即时刷新，`MeService.notifySoundActivity()` 为阶段 3 预留。
- 影响文件：新增 `ScreenWakeEngine.kt`；`MeService.kt` 增加引擎字段/启停/`refreshScreenWakeEngine()`/`notifySoundActivity()`；`ScreenWakeFragment.kt` 时段选择后调用刷新。
- 验证：`assembleFullDebug` BUILD SUCCESSFUL；未真机验证（需要设备管理员权限才能夜间/超时熄屏）。

## D-018 修复静音超时误锁屏：只有被声音唤醒过才启动静音计时
- 日期：2026-12-31
- 设备排查（魅族 21，Android 16，USB 调试）：`silence_timeout_minutes=1`、`enable_mic_monitor=true`、`always_on_ranges=19:35-23:30`、设备管理员已激活；应用 16:33 启动。
- 问题原因：旧逻辑 `soundWake = enableMicMonitor && (now - lastSoundAtMs < timeout)` 且 `lastSoundAtMs` 在引擎启动时初始化，导致**每次服务启动都会被当成“刚被声音唤醒”**——强制常亮 1 分钟/配置时长后突然 `lockNow()` 锁屏一次，且只锁一次；此时阶段 3 音频检测尚未接入，与真实声音完全无关，所以表现为“息屏不对劲”。
- 修复：新增 `soundWakeActive` 标记，仅 `notifySoundActivity()`（真正检测到超过阈值的声音，阶段 3 接入）后才进入 SOUND_WAKE 并按 `silenceTimeoutMinutes` 计时；静音到期后结束声音唤醒周期，若最终状态为 SCREEN_OFF 才执行一次锁屏。关闭环境监听会清除该标记。引擎日志同时写入 logcat（tag `workdayAlarmClock`）便于真机排查。
- 影响文件：`ScreenWakeEngine.kt`、`MeService.kt`（日志回调）。
- 验证：`assembleFullDebug` BUILD SUCCESSFUL；未安装到真机（遵守不自动安装规则）。
- 设备侧额外发现：手机上还装有 `com.ko.workdayalarmclock`（另一旧版本，运行着自己的 MeService 并持有 wake lock）和旧插件 `com.zyyme.workdayalarmclock.voicewake`；建议卸载/停用这两个以免干扰屏幕与唤醒测试。

## D-019 阶段 3（部分）：复用待机唤醒采集做环境声音检测，打通静音超时熄屏
- 日期：2026-12-31
- 背景：用户设置 1 分钟静音超时并调高阈值测试，发现无法按时熄屏，询问如何用 adb/隐私开关模拟无声。根因：此前只有阶段 2 状态机，没有真实音频采集触发；仅靠假计时会在无监听时误锁屏。
- 决策：
  - 新增 `xiaozhi/AmbientSoundDetector.kt`：在待机唤醒的 16kHz PCM `onPcm` 回调（采集线程）上做 RMS → dBFS 计算，每 1 秒刷新开关/阈值，超过 `sound_threshold_db` 且 500ms 限流后通知宿主；不额外开 AudioRecord，避免与小智/唤醒抢麦。
  - `XiaozhiHost` 增加默认方法 `onAmbientSound(levelDb)`；`MeService` 实现为在 `enable_mic_monitor` 开启时调用 `notifySoundActivity()`。
  - `XiaozhiAssistant` 增加 `idleListeningActive`（待机监听真正启动后置 true、停止置 false）和 `isIdleListeningActive()`；环境监听只在待机采集运行时有效。
  - `ScreenWakeEngine` 完善静音超时：仅 `enable_mic_monitor && isIdleListeningActive()` 时计时；监听刚启动或屏幕由灭变亮时从该时刻重置计时；超过阈值声音刷新 `lastSoundAtMs` 并进入/保持 `SOUND_WAKE`；持续静音达到 `silence_timeout_minutes` 后结束声音唤醒，若最终为 `SCREEN_OFF` 且屏幕亮着则锁屏一次（`silenceScreenLocked` 防重复，声音或亮屏后重置）。
- 验证：`assembleFullDebug` BUILD SUCCESSFUL；未安装真机。
- 已知限制：当前环境监听复用“语音唤醒待机监听”的采集；若用户关闭小智语音唤醒/待机监听，则无采集、静音超时不会生效（后续需加独立 AudioRecord 兜底）。
- 真机测试方法（模拟无声）：Android 12+ 通知栏“麦克风访问”开关，或 `adb shell cmd appops set com.zyyme.workdayalarmclock RECORD_AUDIO ignore`（恢复用 `allow`）。

## D-020 用户授权：编译成功后自动安装到已连接手机
- 日期：2026-12-31
- 决策：用户明确指示“以后重新编译成功的话，自动安装到手机，这次也是，自动安装吧”。后续每次 Debug APK 构建成功后，若 `adb devices` 有在线设备，自动执行 `adb -s <序列号> install -r android/app/release/app-full-debug.apk`（不覆盖用户其它应用、不卸载数据）。若系统因锁屏拒绝安装（`INSTALL_FAILED_USER_RESTRICTED`），先 `adb shell input keyevent KEYCODE_WAKEUP` 再重试。
- 覆盖旧规则：此前“不自动安装真机”的限制仅保留“不刷机/不执行危险 adb 命令/不自动卸载无关应用”等安全边界。
- 本轮执行：首次因手机锁屏返回 `INSTALL_FAILED_USER_RESTRICTED`；点亮屏幕后重试 `Success`，`lastUpdateTime=2026-12-31 17:05:38`，确认新 Debug 包已安装（包含 D-018 静音计时修复与 D-019 环境声音检测）。

## D-021 阶段 3 完成：独立环境采集兜底 + XiaozhiBridge 麦克风仲裁
- 日期：2026-12-31
- 真机反馈：用户确认 D-019 版本生效——“1 分钟熄屏，喊话小智屏幕亮起来”。
- 决策/实现：
  - 新增 `AmbientSoundMonitor.kt`：16kHz/单声道/PCM16 独立低功耗 AudioRecord 兜底；仅在 `enable_mic_monitor` 开启、待机唤醒采集未运行且麦克风空闲时启动；读取失败自动退出并 10 秒重试；检测到超过阈值的声音时调 `ScreenWakeEngine.notifySoundActivity()`。
  - 新增 `xiaozhi/XiaozhiBridge.kt`：统一麦克风仲裁接口——`isXiaozhiUsingMic()`、`isExternalMicInUse()`（`/aac` 借用、WO Mic 兜底采集）、`canStartAmbientCapture()`、`registerListener()`、`notifyXiaozhiMicWillStart()`。
  - 冲突策略：待机唤醒采集运行时复用同一路 PCM（不再开第二个 AudioRecord）；小智开麦前同步调 `XiaozhiBridge.notifyXiaozhiMicWillStart()`，由 `ScreenWakeEngine` 的 listener 立即停掉独立采集；会话期间 `xiaozhiActive` 保持亮屏；`/aac`、WO Mic 兜底采集占麦时独立采集不启动；占用结束后由引擎 tick 自动恢复。
  - `WomicMicServer` 增加 `isFallbackMicActive()` 状态查询；`XiaozhiAssistant.startIdleListening()`/`startCapture()` 开麦前调用桥接。
- 构建与安装：`assembleFullDebug` BUILD SUCCESSFUL；按 D-020 自动安装到 MEIZU_21，`Success`，`lastUpdateTime=2026-12-31 17:12:02`。
- 说明：`XiaozhiBridge` 为接口/仲裁层，实际采集仍复用现成 `XiaozhiAudioCapture`/`WakeWordEngine`，未重写底层采集。

## D-022 暴露“说话打断阈值（RMS）”设置并支持热更新
- 日期：2026-12-31
- 用户反馈：让小智播新闻时被打断；日志“说话打断[判定中] rms=2 阈值=300 峰值=737”，但设置里找不到说话打断阈值调节。
- 排查结论：说话打断判定为上游硬编码 `INTERRUPT_MIN_RMS = 300.0`（12 帧窗口内 ≥9 帧超阈即打断），与本轮屏幕/环境监听设置无关（`sound_threshold_db` 是环境监听的 dBFS 阈值，不发散到打断逻辑）。用户手机（MEIZU_21，已开麦克风降噪+说话打断）播报时 AEC 回声残留峰值 737 > 300，可能触发误打断。
- 决策：
  - 新增 `KEY_XIAOZHI_INTERRUPT_THRESHOLD = "xiaozhi_interrupt_threshold"`（INT_KEYS），默认 300，范围 100~3000；`XiaozhiConfig.talkInterruptThresholdRms` 从 `MeSettings.getXiaozhiInterruptThreshold` 读取；`XiaozhiAssistant.detectTalkInterrupt` 使用 `talkInterruptThresholdRms` 替代硬编码常量，日志同步显示实际阈值；`reloadConfig()` 热更新。
  - 设置页 `settings_xiaozhi.xml` 麦克风分类新增 SeekBar“说话打断阈值（RMS）”；`XiaozhiFragment` 变更后调用 `applyXiaozhiConfigChanged()`。
- 验证/安装：`assembleFullDebug` 成功，按 D-020 自动安装到 MEIZU_21（`lastUpdateTime=2026-12-31 17:26:50`）。

## D-023 修复“退出后麦克风仍被占用”：划掉任务即停止服务 + 手动停止入口
- 日期：2026-12-31
- 现象：用户打开 App 后退出/清后台，系统仍显示麦克风占用，只能重启手机。
- 排查（代码事实）：
  - `MeService` 是常驻前台服务，退出界面不会停止服务；语音唤醒待机监听（`XiaozhiAudioCapture` 的 AudioRecord）与环境监听会持续开麦，这是小智随时可唤醒的设计前提。
  - 服务未实现 `onTaskRemoved`，从最近任务划掉不会停止服务；“清理内存”通常不会杀前台服务，故麦克风仍被占用。
  - 主动退出路径（`MainActivity.exitApp()`、菜单“退出”、`KEYCODE_CALL`、指令 `EXIT`）会 `stopSelf()` → `onDestroy()` 依次 `WomicMicServer.stop()` / `XiaozhiAssistant.shutdown()` / `cameraHttpServer.stop()` / `ScreenWakeEngine.stop()`，并由 `System.exit(0)` 释放录音，本身是有效的。
- 决策：
  - 新增设置 `KEY_EXIT_ON_TASK_REMOVED = "exit_on_task_removed"`（默认 true）：从最近任务划掉时停止后台服务并释放麦克风；播放音乐、闹钟/倒计时响铃、小智对话中不退出，避免误中断。
  - `MeService` 实现 `onTaskRemoved()`：满足条件时 `cancelNextWakeOnDestroy = true` 并 `stopSelf()`（同时取消 NEXTWAKE 闹钟，防止又被拉起）。
  - 设置 → 小智助手 新增“立即停止后台服务”入口（`stop_service_entry`），随时手动停止服务、释放麦克风。
- 影响文件：`MeSettings.kt`、`MeService.kt`、`settings_root.xml`、`SettingsFragment.kt`。
- 验证：`assembleFullDebug` BUILD SUCCESSFUL；**手机 USB 已断开，未能自动安装/真机验证**，待重连后安装复测。
- 说明：若用户只是按 Home 键（任务仍在），服务会继续常驻开麦；这是小智语音唤醒的预期行为，需要彻底停止时用“立即停止后台服务”或从最近任务划掉。

## D-024 移植 MaterialYou 多表盘：新增翻页 / 钟表 / Material 绿荫
- 日期：2027-01-01
- 背景：用户确认按“一次移植全部表盘、优先上下翻页并兼容小屏竖屏与 X08E 横屏”执行。
- 调查：当前上游 master（63.3/d6fe48a）仅有经典 + 灵动数字；翻页、钟表、Material 绿荫位于 `KoCleo/workdayAlarmClockAndroid-MaterialYou`（`ClockStyle` 5 种，其最新提交已修复翻页/钟表不显示小智字幕的问题）。
- 决策/实现：
  - `ClockFaceStyle` 增加 `FLIP("flip","翻页")`、`ANALOG("analog","钟表")`、`MATERIAL("material","Material 绿荫")`，顺序：经典 → 翻页 → 钟表 → Material 绿荫 → 灵动数字；设置页 `arrays.xml` 同步。
  - 新增 `clockface/VectorClockFace.kt`（`Mode.FLIP/ANALOG/MATERIAL`）：基于 `FaceClockView` 的矢量绘制思路按本项目 `ClockFace` 接口重写；翻页含 360ms 上下折页动画、秒牌、日期星期；钟表含 12/3/6/9 数字、刻度、时针分针秒针；Material 绿荫为卡片式大字时间 + 配色。共用顶部浮条显示临时消息 / 小智字幕 / 歌词，接入现有 `ClockFaceState` 与 `onOptionClick` 选项（配色 4 套、翻页分隔线、钟表数字/刻度、Material 日期星期）。
  - `ClockActivity`：`createClockFace` 支持 5 种表盘，`toggleClockStyle` 改为按枚举循环切换；`ScreenWakeFragment` 下拉自动生效。
  - 保留上游署名：README 末尾新增“表盘来源与致谢”，注明参考 KoCleo MaterialYou 改编。
- 构建：`assembleFullDebug` BUILD SUCCESSFUL；**手机未连接（adb devices 为空），尚未自动安装/真机验证**。

## D-025 UI/交互重构五阶段落地 + 暗色优先 / 语音优先原则
- 日期：2027-01-01
- 用户确认：五个阶段全部实施；并确立两条长期倾向性原则：
  1. **暗色优先**：默认使用暗色系（深蓝近黑背景 + 青色强调），即使屏幕常亮也以暗色为主，避免 X08E 等长时间亮屏老化发黄。
  2. **语音优先**：主要面向音箱/显示器/电视（少触摸），App 内设置/页面操控及系统级动作（打开/退出/关闭应用、播放音乐/新闻/电台等）尽可能通过小智语音对话 + MCP 完成。
- 实现：
  - **阶段1 启动路由**：新增 `LauncherActivity`（MAIN/LAUNCHER，NoDisplay），默认直达全屏时钟（按 `desk_clock` 选 ClockActivity/DeskActivity），仅无屏设备或外部播放链接进 MainActivity；`StartupAppHelper.launchInitialDestination` 同步；`MeUpdater` 更新后入口改为 LauncherActivity；`MainActivity` 不再有 LAUNCHER，改为“设备控制台”；时钟/大屏返回改为 `moveTaskToBack`，不再跳调试页。
  - **阶段2 时钟页**：移除启动时的推广/教程 Toast 群；底部新增极简提示 `clock_cc_handle`（“上滑打开控制中心”，可点），不再常驻工具栏。
  - **阶段3 底部控制中心**：`view_control_center.xml` 取代旧抽屉内容（暗色圆角底部面板）：媒体卡片（歌名/上一首/播放暂停/下一首/进度时间）、快捷开关（小智对话/屏幕常亮/夜间主题/计时器）、快捷入口（表盘与日历、音乐与播放列表、生活助手占位、设置中心、设备控制台、应用列表）、显示与表盘（原有时钟样式/表盘选项/歌词/封面/24h/常亮/吧唧/壁纸/旋转/返回）。`ClockActivity` 容器高度按实际内容测量，支持滚动与方向键焦点；遥控器 `KEYCODE_MENU` 可开合。`DeskActivity` 新增底部控制中心（`view_desk_control_center.xml`，长按空白或 MENU 键打开；布局与样式旧菜单保留为入口），支持 `openControlCenter` / `openCountdown` Intent 扩展。
  - **阶段4 设备控制台**：`activity_main.xml` 重写为暗色状态仪表盘（设备/网络IP/电量/小智/时钟/媒体/版本）+ 常用操作 + 后台服务（重启/停止/检查更新）+ 折叠“诊断日志（最近 50 条）” + 折叠“开发者选项”（shell 输入）。保留 `MainActivity.me`、`startService`、`print2LogViewHandler`、`print2LogView`、`show2LogView`、`updatePlaybackButton` 等外部回调兼容。
  - **阶段5 设置重组**：`settings_root.xml` 重排为 6 组：时钟与显示 / 小智与语音 / 声音与内容 / 设备与连接（Web后台、电脑音箱/显示器、WoMic、IP摄像头、摄像头密码、自动亮度、通知转发、待办URL）/ 权限与系统 / 关于、更新与诊断；新增 `web_console_entry`、`playlist_entry`、`check_update_entry`、`console_entry`、亮色时钟主题 `white` 开关；`SettingsFragment` 绑定新入口；设置工具栏改深色。
  - **阶段6 表盘与日历**：新增 `CalendarActivity` + `activity_calendar.xml`：月历（今日高亮、有闹钟日期圆点）、下一闹钟（按类型/时间计算）、倒计时状态、闹钟列表（`alarmlist` 解析）、快速新建闹钟（每天/仅一次 -> `alarmadd`）、打开计时器/全屏时钟、切换表盘。
  - **暗色主题**：`values/themes.xml` 与 `values-night/themes.xml` 均改为 `Theme.MaterialComponents.NoActionBar` 暗色主题，新增 `bg_page/bg_sheet/bg_card/bg_card_alt/accent_cyan/text_primary/text_secondary` 等配色与控件 drawable。
  - **语音优先（MCP）**：`XiaozhiMcp` 新增工具 `self.ui.page`（打开 clock/control_center/calendar/settings/console/playlist/apps/web）、`self.setting`（语音读写白名单设置项，如 clock_style/t24/white/desk_keep_screen_on/xiaozhi 等）、`self.app.stop`（退出自身；其他应用在 root 下 force-stop），并在播放器工具说明补充“新闻/电台优先 search 或 play 直链”；`XiaozhiHost`、`XiaozhiAssistant`、`MeService` 完整接线；`MeService.openUiPage/getAppSetting/setAppSetting/closeApp/forceStopWithRoot` 实现。
- 验证：`assembleFullDebug` BUILD SUCCESSFUL（`android/app/release/app-full-debug.apk`）；**adb devices 为空，未安装真机验证**。
- 待真机验证要点：启动直达时钟（手机/大屏）、上滑与 MENU 键控制中心、媒体卡片与快捷开关、日历页闹钟读写、设置 6 组入口、控制台折叠日志、语音打开页面/改设置/退出。

## D-026 双机协作：单仓库化 + 依赖入库 + README/续接文档改写
- 日期：2027-01-01
- 背景：用户需要在办公室电脑与家里电脑之间续接任务，并要求家里也能自动安装调试 APK、调试新到的 X08E 音箱。此前 Android 壳是嵌套独立仓库、README 仍是上游原文、构建依赖的 .so 与语音模型未入库，家里 clone 后无法直接出包。
- 决策：
  - **单仓库化**：移除 `android/.git`（备份到 `f:\【工作同步】\Agent\_backup\android-git-20270101`），Android 源码并入主仓库统一提交/推送；上游历史仍保留在 GitHub 各自仓库。
  - **依赖二进制入库**（用户选择“直接提交”）：`android/app/libs/*/libWorkdayAlarmClock.so`（Go 服务，3 架构约 36MB）、`libsherpa-onnx-*.so`、`libonnxruntime.so`、`android/app/src/main/assets`（唤醒/降噪模型 5.3MB）。目的：家里不装 Go 也能 `assembleFullDebug` 出包。
  - **不入库**：`android/voicewake/src/main/jniLibs/`（与 app/libs 重复约 90MB）、`app/build`、`.gradle`、`app/release`、`*.apk`、`local.properties`、`replay_pid*.log`；已在 `android/.gitignore` 中落地。
  - **README 改写**：标题改为「小智桌面助手（个人定制分支）」，新增本分支定制清单、交接文档入口、HOME_SETUP 链接与上游署名/许可证说明；上游功能说明保留在下方。
  - **新增 `docs/agent/HOME_SETUP.md`**：环境自检、PowerShell 构建命令、真机自动安装规则（D-020）、手机与 X08E 的 adb 连接步骤、提交推送规范、常见问题。
- 影响文件：`README.md`、`android/.gitignore`、`docs/agent/HOME_SETUP.md`、`docs/agent/{PROJECT_STATE,TODO,HANDOFF}.md`。
- 说明：本机无 `gh` CLI，D-020 自动安装依赖 Android SDK 的 `adb`；家里需安装同版本工具链（JDK 11 / Gradle 7.2 / SDK 32）。

## D-027 家里电脑工具链落地 + 手机真机验证控制中心（含 4 处 UI 修复）
- 日期：2027-01-01
- 背景：家里电脑为全新环境（无 git / JDK / Gradle / Android SDK，`D:\Development` 不存在），仓库已由 Nextcloud 同步到同一路径，需先补环境才能构建与安装。
- 环境落地（本机实测可用）：
  - Git：MinGit `2.56.1` 解压到 `D:\Development\Git`（npmmirror 下载；GitHub releases 直连超时），设 `core.longpaths=true`、`core.quotepath=false`，用户级 PATH 追加 `D:\Development\Git\cmd`。
  - JDK 11：Temurin `11.0.33.1` 解压为 `D:\Development\Java\jdk-11`（清华 Adoptium 镜像）。
  - Gradle 7.2：腾讯镜像 zip 解压为 `D:\Development\gradle-7.2`。
  - Android SDK：`%LOCALAPPDATA%\Android\Sdk`，手动解包离线包 `platform-tools`（adb 37.0.3）、`platforms/android-32`（zip 内目录名是 `android-12`，需改名）、`build-tools/32.0.0`；**额外需要 `build-tools/30.0.3`**（缺失时 `assembleFullDebug` 报 `Failed to install build-tools;30.0.3`）；手写 `licenses/android-sdk-license`、`android-sdk-preview-license` 许可文件。
  - 用户级环境变量：`JAVA_HOME`、`ANDROID_HOME`、`ANDROID_SDK_ROOT`；PATH 追加 `jdk-11\bin`、SDK 的 `platform-tools`、`gradle-7.2\bin`。
  - 构建/安装命令须在**沙箱外**执行：Gradle 会写 SDK 的 `package.xml`/`.knownPackages` 与 `~/.android/debug.keystore`，受限环境里会被拦住。
- 签名冲突处理：换电脑后新建的 debug keystore 与手机上旧包签名不一致，`adb install -r` 报 `INSTALL_FAILED_UPDATE_INCOMPATIBLE`；本次旧包被系统转成“已卸载但保留记录”（数据目录已不存在），执行 `adb uninstall com.zyyme.workdayalarmclock` 清残留后全新安装成功。**教训：多机协作要保持覆盖安装，需共用同一 debug keystore 或固定签名，否则会丢数据。**
- 真机验证（MEIZU 21 / Android 16 / 2340×1080 横屏）通过项：
  - 启动直达全屏时钟（`LauncherActivity → ClockActivity`）；`MainActivity` 不再是 LAUNCHER。
  - 控制中心：MENU 键开合、时钟页上滑手势打开、底部提示可点；媒体卡片（歌名/上一首/播放暂停/下一首/进度时间）；4 个快捷开关（小智对话显示“未开启”；屏幕常亮→“已常亮”且持久化；夜间主题暗/亮可逆且持久化；计时器打开倒计时浮层）；快捷入口（表盘与日历、音乐与播放列表、设置中心、设备控制台）跳转正常。
  - 设备控制台：设备 / 网络 IP 与后台地址 / 电量 / 小智状态 / 时钟状态（表盘·暗色·常亮）/ 媒体 / 版本；后台服务（重启、立即停止、检查更新）；诊断日志展开有内容；开发者选项可折叠。
  - 设置中心：分组与入口显示正常（含“设备控制台”“立即停止后台服务”“检查更新”“打开安卓设置”），暗色主题。
  - 表盘与日历：月历今日高亮（1 日周五）、下一闹钟/倒计时状态、闹钟列表空态、新建闹钟（时间选择器 + 每天/仅一次）、打开计时器、切换表盘、打开全屏时钟。
  - 暗色为默认；切亮色后可切回（`white=false` 已持久化）。
- 本轮修复的真机 UI 问题：
  1. 时钟页底部提示“上滑打开控制中心”与日期行重叠 → `activity_clock.xml` 把 `clock_face_container` 底部约束改为 `layout_constraintBottom_toTopOf="@+id/clock_cc_handle"`。
  2. 提示文字固定 `#66FFFFFF`，亮色主题下不可见 → `applyClockThemeColors()` 按主题写 `#66FFFFFF`/`#66000000`。
  3. 控制中心媒体卡片把 `lastEcho`（如“有新版本v63.4”）当歌名 → 仅 `getPlaybackDuration() > 0` 时显示歌名，否则“未在播放”。
  4. 日历“新建闹钟”对话框标题显示 `1221` → 改为 `新建闹钟 12:21`。
- 未验证：语音指令（`self.ui.page` / `self.setting` / `self.app.stop`、播放新闻/电台）——重装后小智未激活，需用户重新激活再测。
- 影响文件：`android/app/src/main/java/com/zyyme/workdayalarmclock/{ClockActivity,CalendarActivity}.kt`、`android/app/src/main/res/layout/activity_clock.xml`，以及 `docs/agent/` 四份交接文件 + `HOME_SETUP.md`。

## D-028 修复根 `.gitignore` 误伤：Android 主源码包此前从未入库
- 日期：2027-01-01
- 问题：根目录 `.gitignore` 第 2 行 `workdayAlarmClock`（本意是忽略 Go 编译产物）在 Windows（`core.ignorecase=true`）下也匹配了包目录 `android/app/src/main/java/com/zyyme/workdayalarmclock/`，导致该包下 **107 个 `.kt` + 1 个 `.java`** 全部既不跟踪也不入库；`android/app/src/androidTest/`、`android/app/src/test/` 同样未入库。
- 影响：**D-026 的“单仓库化”实际不完整**——纯 `git clone` 出来的仓库缺少整个 App 核心源码（ClockActivity/MeService/设置页/小智模块等），换一台没同步过本目录的电脑 clone 后必然编译失败。此前两轮能正常构建，是因为代码是通过 Nextcloud 同步过来的，不是 git。
- 决策：把该规则改为根锚定 `/workdayAlarmClock`（只忽略仓库根目录的 Go 可执行文件），保留 `workdayAlarmClock.exe`；随后把 `com/zyyme/**` 与测试源码补入版本库。
- 提醒：以后新增忽略规则注意大小写与路径锚定；`.gitignore` 里与源码目录同名的条目会静默吞掉整个包。
- 影响文件：`.gitignore`。

## D-029 更新检查改指向自维护仓库 + 平板（HUAWEI MatePad 11）验证
- 日期：2027-01-01
- 用户反馈：时钟页仍显示“有新版本v63.4”，说明还在查上游作者的仓库；要求改指向自己的 `saberscn/xiaozhi-desk-companion`。
- 事实：该提示来自 Go 层 `workdayAlarmClock.go` 的 `checkUpdate()` → `app.SendLocal("ECHO 有新版本v" + p.Latest)`；仓库地址由 `updateRepo()` 硬编码上游（App 走 `zanjie1999/workdayAlarmClockAndroid`，非 App 走 `…Go`）。Kotlin 侧 `MeUpdater.REPO` 也是上游仓库。
- 决策/实现：
  - Go `updateRepo()` 统一返回 `saberscn/xiaozhi-desk-companion`；同时删掉 `checkUpdate()` 开头的上游推广 println（与 D-010 一致）。
  - `update/update.go`：新增 `ErrNoRelease`，GitHub 返回 404（仓库还没有任何 Release）视为“没有新版本”，`Check()` 返回只有 `Current` 的 Plan，不再当成检查失败每 4 分钟重试刷日志。
  - Kotlin `MeUpdater.REPO` 改为 `saberscn/xiaozhi-desk-companion`；`resolveReleaseInfo()` 捕获取不到 Release 的情况，写一条“没有可用的新版本信息（仓库可能还没有发布 Release）”，不弹错误。
  - 因 `.so` 是预编译入库的，改 Go 必须重编：家里装了 Go 1.27.5（`D:\Development\go`，阿里云镜像），按 PROJECT_STATE 的 3 个 `GOOS/GOARCH` 交叉编译回 `android/app/libs/*/libWorkdayAlarmClock.so`（`CGO_ENABLED=0 GOEXPERIMENT=simd`，`go env -w GOPROXY=https://goproxy.cn,direct`）。
  - 验证：新 `.so` 字符串里已无 `zanjie1999/workdayAlarmClockAndroid`、无“郑羊羊”，含 `saberscn/xiaozhi-desk-companion`；平板上首次启动时钟页 ECHO 显示“当前已是最新版本 v63.3”。
- 设备验证（HUAWEI MatePad 11 / DBY-W09 / Android 12 / 1600×2560）：
  - 全新安装成功（该机此前没装过），启动直达全屏时钟、暗色；底部提示不再与日期重叠。
  - MENU 键打开控制中心：媒体卡片“未在播放”、4 个快捷开关、快捷入口（表盘与日历/音乐与播放列表/生活助手/设置中心/设备控制台）全部正常。
  - 表盘与日历：月历今日高亮、下一闹钟/倒计时、闹钟列表空态正常。
  - 设置中心与设备控制台正常；控制台显示 `HUAWEI DBY-W09 · Android 12`、后台地址、`小智 AI：未开启`、`版本 63.3 (204)`；日志里出现 `Cannot bind netlink socket: Permission denied`（鸿蒙限制，不影响功能）。
  - 已知小问题：平板 `电池：未知`（EMUI/鸿蒙未返回电量广播），不影响其它功能。
  - 打开设备控制台时系统弹出“所有文件访问”授权页（应用请求 MANAGE_EXTERNAL_STORAGE，用于本地音乐），属既有行为。
- 未完成：小智未激活（需设备端拿 6 位激活码到 xiaozhi.me 绑定），语音相关项待激活后验证。
- 影响文件：`workdayAlarmClock.go`、`update/update.go`、`android/app/src/main/java/com/zyyme/workdayalarmclock/MeUpdater.kt`、`android/app/libs/*/libWorkdayAlarmClock.so`。

## D-030 去上游印记 + 默认歌单换成自己的 + Web 后台重组
- 日期：2027-01-01
- 用户需求：① 彻底去掉上游推广与写死信息（郑羊羊、“工作咩”、指向上游的教程链接等），但保留 LICENSE 与一行来源说明；② 默认歌单与闹钟歌单换成自己的网易云歌单；③ 确认「表盘与日历」里的“切换表盘”是否多余；④ Web 后台重组：删掉无意义的播放 url/歌单/歌曲/定时停止，把音乐来源与歌单设置从闹钟页搬到「我的歌单」，并支持只填歌单 ID 添加别人的公开歌单。
- 决策与实现：
  1. 去印记：删 `alarm.html` 的“使用教程”外链、`settings_root.xml` 的 `tutorial_entry`（含 `SettingsFragment` 的处理）；`index.html` 删 4 个表单与相关 JS（含写死的上游歌单 `21777546`/歌曲 `2604307454`）；`strings.xml` 的 `uninstall_tip` 改为中性文案；`player.go` 的“咩咩”日志文案改为中性；根 `README.md` 与 `android/README.md` 重写为自有说明，仅保留一行“基于 workdayAlarmClock 二次开发”的来源声明与 `LICENSE` 文件。
  2. 默认歌单：`conf/conf.go` 默认值改为 `NePlayListId=2919023249`（大自然纯音，100 首）、`DefPlayListId=12528734646`（班得瑞精选，80 首）；新增 `NormalizePlayLists()` 做一次性迁移（检测到旧值 `2236121100`/`21777546` 或空值就替换并写回），解决“老 cfg.json 不跟随新默认值”的问题。
  3. 日历页“切换表盘”：结论是**重复入口 + 不同步 bug**（与控制中心写同一个 `ClockFaceStyle`，但 `ClockActivity` 只在 `onCreate` 读取）。按用户选择删掉日历页入口，并在 `ClockActivity.onResume` 里对比 `ClockFaceStyle.read()`，不一致就重装表盘，防止其它路径改动后不同步。
  4. Web 重组：
     - `index.html` 只保留播放控制、当前播放、导航；四个表单（播放url/播放歌单/播放歌曲/定时停止）全部删除。
     - `alarm.html` 移出「音乐来源」「闹钟歌单id」「默认歌单id」，改为一句链接指到「我的歌单」；`/updateCfg` 只更新非空字段，删字段不影响已存配置。
     - `playlist.html` 新增：顶部音乐来源三选（走 `/setMusicApi`，切换后整体重载）、按 ID/分享链接/本地目录添加歌单（`parsePlaylistId` 支持 `id=` 参数与纯数字）、详情页「设为默认歌单」「设为闹钟歌单」「移出列表」，列表项显示 `· 默认` / `· 闹钟` 标记。
     - 新增后端接口：`POST /addPlaylist`、`POST /delPlaylist`、`POST /setPlaylistRole(role=def|ne)`；`conf` 增加 `PlayLists map[string][]string`（按平台存自定义歌单）与 `ListPlayLists/AddPlayList/RemovePlayList`。
- 验证（HUAWEI MatePad 11 / Android 12）：
  - 配置迁移生效：`/cfg.json` 返回 `nePlayListId=2919023249`、`defPlayListId=12528734646`。
  - 各页面抓取校验：首页无「播放url/定时停止」；闹钟页无「使用教程」、无音乐来源下拉；我的歌单页含来源切换、添加框与角色按钮。
  - 接口冒烟：`/addPlaylist` → `{"added":true}` 且 cfg 的 `playLists.netease` 出现该 id；`/setPlaylistRole(role=def)` 正常；`/delPlaylist` → `{"removed":true}` 且列表清空。
  - 歌单名解析：`12528734646` → “班得瑞精选…”(80 首)、`2919023249` → “大自然纯音…”(100 首)，页面显示正常；日历页已无“切换表盘”，控制中心与表盘切换正常。
- 踩坑：鸿蒙平板**锁屏时 `adb install` / `pm install` 会一直卡住**，需先解锁亮屏；`adb install` 流式安装在该机不稳定，改用 `adb push` + `adb shell pm install -r`（44MB/s，稳定）。
- 未做/保留：`github.com/zanjie1999/httpme` 仍是 Go 依赖（HTTP 客户端库），属于代码依赖不是 UI 印记；`docs/agent/` 内部交接文档保留历史上游描述以便追溯；Release 签名与“发 Release 让更新可用”仍在 TODO。
- 影响文件：`conf/conf.go`、`router/router.go`、`router/static/{index,alarm,playlist}.html`、`player/player.go`、`README.md`、`android/README.md`、`android/app/src/main/res/{values/strings.xml,xml/settings_root.xml,layout/activity_calendar.xml}`、`android/app/src/main/java/com/zyyme/workdayalarmclock/{CalendarActivity,ClockActivity,settings/SettingsFragment}.kt`、三份 `libWorkdayAlarmClock.so`。

## D-031 大屏时钟补设置入口 + 控制中心去掉快捷操作区 + 命名修正
- 日期：2027-01-01
- 用户反馈：① 大屏时钟（`DeskActivity`）没有任何可见入口进设置，只能靠双击/长按，算遗漏 bug；② 全屏时钟默认壁纸是卡通/照片，问是否写死、能否更换；③ 控制中心「表盘与日历」里其实只有闹钟和日历，名字不符；④ 控制中心顶部堆了一排历史快捷操作，层级混乱，先去掉。
- 决策与实现：
  1. `activity_desk.xml` 底部新增 `desk_cc_handle`（“上滑打开控制中心”，`#66FFFFFF`、12sp），`DeskActivity` 里点按打开控制中心、上滑（`onFling` dy<-40）也打开；同时给中间触发区 `menuGestureDetector` 补了上滑打开控制中心，手势与时钟页一致。
  2. 控制中心精简：
     - 时钟页 `view_control_center.xml` 删掉「快捷入口」整块（闹钟与日历 / 音乐与播放列表 / 生活助手 / 设备控制台 / 应用列表），只在最底部保留一个「设置中心」行（副标题“闹钟 · 语音 · 设备 ›”），鼠标/遥控器仍能进设置。
     - 大屏时钟 `view_desk_control_center.xml` 删掉「闹钟与日历 / 音乐与播放列表 / 设备控制台」，保留「布局与样式」「设置中心」。
     - `ClockActivity` 同步删除对应 `findViewById`/点击监听与 `tv_cc_clock_style` 刷新（label 已随行删除），去掉不再使用的 `AppListActivity` 导入。
  3. 命名：`表盘与日历` → `闹钟与日历`（`activity_calendar.xml`、`activity_main.xml`、`view_desk_control_center.xml`、`AndroidManifest` 的 activity label、`MeService` 的入口 label、`XiaozhiMcp` 的 page 说明、`CalendarActivity` 注释）。
  4. 默认壁纸：确认**是写死的资源** `android/app/src/main/res/drawable-nodpi/desk.jpg`（527KB），加载顺序为：`/sdcard/zyymeWallpaper` 轮换图 → `filesDir/desk.mp4|desk.jpg` 手动设置 → `R.drawable.desk` 兜底。用户提供新图后直接替换该文件即可，无需改代码。
- 验证（平板）：大屏时钟底部出现提示条，点按能打开控制中心；控制中心只剩媒体卡片 + 四个开关 + 「布局与样式」「设置中心」；时钟页控制中心不再有快捷入口，底部有「设置中心」；时钟页/大屏页表盘与手势正常。
- 影响文件：`android/app/src/main/res/layout/{activity_desk,view_control_center,view_desk_control_center,activity_calendar,activity_main}.xml`、`AndroidManifest.xml`、`MeService.kt`、`xiaozhi/XiaozhiMcp.kt`、`ClockActivity.kt`、`DeskActivity.kt`、`CalendarActivity.kt`。

## D-032 两种时钟界面互切打通 + 设备控制台去掉「常用操作」
- 日期：2027-01-01
- 用户反馈：App 启动后进的是「大屏桌面」（时间在左下、播放控制在右下、大片壁纸）；上滑控制中心只有媒体条 + 4 个开关 +「布局与样式」「设置中心」。在两种菜单里都找不到「经典/卡片/翻页」表盘样式切换；乱点后掉进早期表盘页，却又回不到大屏桌面。怀疑与设置里「时钟模式 / 自动回到时钟 / 使用大屏时钟」有关。另外要求删掉设备控制台的「常用操作」。
- 根因（捋清后的实际逻辑）：
  1. 产品里是**两套并列的时钟界面**，由 `MeSettings.KEY_DESK_CLOCK`（`desk_clock`）二选一：
     - `true` → `DeskActivity`「大屏桌面」：四角内容（可配时间/播放/待办/置顶应用）+ 壁纸，**没有表盘概念**，所以找不到样式切换；
     - `false` → `ClockActivity`「表盘时钟」：经典/翻页/钟表/绿荫/灵动五种表盘，样式由 `clock_style` 决定。
     `MeSettings.createClockIntent()` 与 `LauncherActivity` 都按这个键选 Activity。
  2. `MeService.applyFirstLaunchModeDefaults()` 在无 `workdayAlarmClock.json` 时，对 `clockModeModel`/`deskModeModel`/`isLargeLandscapeScreen()`（平板命中）自动把 `desk_clock` 置 `true`，所以平板首次启动就是大屏桌面。
  3. 两侧原先**没有任何互切入口**：大屏侧只有「布局与样式 / 设置中心」，表盘样式只存在于表盘侧控制中心与设置页深层的「屏幕与唤醒」，用户无法自我解释，观感就是“逻辑混乱、回不去”。
- 决策与实现：
  1. 大屏桌面控制中心新增一行「切换为表盘时钟 · 经典·卡片·翻页 ›」（`view_desk_control_center.xml` 的 `desk_cc_row_clock_face`）；大屏「布局与样式」菜单第一项也加了「切换为表盘时钟（经典/卡片/翻页）」。两者都调用 `DeskActivity.switchToFaceClock()`：`desk_clock=false` → 启动 `ClockActivity` → `finish()`。
  2. 表盘时钟控制中心底部新增一行「切换为大屏桌面 · 四角布局 ›」（`view_control_center.xml` 的 `row_cc_desk_mode`），调用 `ClockActivity.switchToDeskMode()`：`desk_clock=true` → 启动 `DeskActivity` → `finish()`。
  3. 设置页文案改清楚（`settings_root.xml`）：`desk_clock` 改名「大屏桌面模式」，summary 明确「开=四角布局桌面、没有表盘样式；关=全屏表盘时钟，可选经典/卡片/翻页；也可在控制中心一键切换」；`clock` 改名「启动后自动回到时钟」，summary 说明它只管“开机/服务启动 10 秒后切回当前时钟界面”。`settings_screen_wake.xml` 的表盘样式分组改名「表盘时钟样式」并加 summary「仅在表盘时钟下显示：需先关闭大屏桌面模式」。
  4. 设备控制台 `activity_main.xml` 删除「常用操作」整块（打开全屏时钟 / 打开控制中心 / 闹钟与日历 / Web 后台 / 设置中心 / 应用列表 / 播放列表）及 `MainActivity` 对应监听与 `openClockWithExtra()`、无用 import；保留状态、后台服务、诊断、开发者选项。`tv_status_clock` 文案由「大屏时钟/小屏时钟」改为「大屏桌面/表盘时钟」。
- 验证（平板 DBY-W09 实装，`lastUpdateTime=2027-01-01 16:51:58`）：大屏控制中心出现「切换为表盘时钟」；点击后 `mResumedActivity=ClockActivity`、`desk_clock=false`；表盘抽屉底部出现「切换为大屏桌面」，点击后回到 `DeskActivity`、`desk_clock=true`；大屏「布局与样式」首项为「切换为表盘时钟（经典/卡片/翻页）」；`MainActivity` 正常启动无崩溃，页面已无「常用操作」。
- 未做/说明：大屏桌面按设计不渲染表盘，因此只给“切到表盘时钟”的出口，不提供样式切换；`applyFirstLaunchModeDefaults()` 的机型/大屏自动默认保留（只影响首次启动，之后可用新入口自由切换）。
- 影响文件：`android/app/src/main/res/layout/{view_desk_control_center,view_control_center,activity_main}.xml`、`android/app/src/main/res/xml/{settings_root,settings_screen_wake}.xml`、`DeskActivity.kt`、`ClockActivity.kt`、`MainActivity.kt`。

## D-033 遥控器焦点走查：表盘抽屉底部两行无法选中（修复）+ 飞利浦电视实机验证
- 日期：2027-01-01
- 设备：飞利浦智能显示器（TPV V560V2_CPDP1_0_5900，Android 9 / API 28 / 1920×1080 / armeabi-v7a），无线 ADB `192.168.1.58:5555`；**非触摸屏，只能用遥控器**，MENU 键开控制中心，方向键移焦点。
- 问题：控制中心里「切换为大屏桌面」「设置中心」两行无法选中，进不去二级动作/设置页，其余行正常。
- 根因：`ClockActivity.drawerRows` 是抽屉的 D-pad 焦点顺序表（`moveDrawerFocus()` 只在这张表里前后移动），D-032 新增的 `row_cc_desk_mode`、`row_cc_settings` 没加进这张表，所以焦点永远走不到它们（XML 里 `focusable=true` 也没用，因为上下键被自定义焦点逻辑接管）。
- 修复：`drawerRows` 在 `row_rotation` 与 `row_return` 之间补上 `row_cc_desk_mode`、`row_cc_settings`，与 XML 顺序一致。
- 验证（实机 + `adb shell input keyevent`，未用触摸）：
  - 表盘抽屉连按 DPAD_DOWN：`cc_toggle_xiaozhi → cc_toggle_keep → cc_toggle_night → cc_toggle_timer → btn_cc_prev → btn_cc_play → btn_cc_next → row_clock_style → (3 个表盘专属行) → row_lyrics → row_cover → row_24h → row_keep_screen → row_badge → row_wallpaper → row_reset_wallpaper → row_rotation → row_cc_desk_mode → row_cc_settings → row_return`，末尾停住不循环。
  - 在 `row_cc_settings` 按确认键：进入 `SettingsActivity`，方向键可继续移动焦点；BACK 返回抽屉。
  - 在 `row_cc_desk_mode` 按确认键：切到 `DeskActivity`，`desk_clock=true`。
  - 大屏控制中心连按 DOWN：`desk_cc_row_clock_face → desk_cc_row_layout → desk_cc_row_settings` 均可达；「布局与样式」弹窗可打开且选项可用方向键；大屏控制中心 BACK 先收面板。
- 说明：大屏控制中心里四个开关是**横向**排列，左右键切换、下键直接到下面的行，属正常 D-pad 行为；媒体按钮需从开关行向上。
- 影响文件：`ClockActivity.kt`。

## D-034 电视端“喊小智没反应”排查：唤醒开关是关的 + App 内部抢麦 + 该机麦克风恒静音
- 日期：2027-01-01
- 设备：飞利浦智能显示器（TPV V560V2_CPDP1_0_5900，Android 9，1920×1080，armeabi-v7a，非触摸）
- 现象：小智已激活，大声喊唤醒词偶尔有反应，之后基本不响应；用户怀疑“抢麦”。
- 排查过程与结论（全部用 ADB，无触摸/截图）：
  1. **唤醒词监听根本没开**：`me_settings.xml` 里 `xiaozhi_voicewake=false`。改为 true 后日志出现 `语音唤醒：开始待机监听`。
  2. **App 内部抢麦（真 bug）**：开机时 `ScreenWakeEngine` 先起独立环境采集（`AmbientSoundMonitor`），随后待机唤醒采集接手时，该机海思 AIAO HAL 会让新 AudioRecord **永远 read=0**。实测日志出现百万级 `麦克风没数据（read=0）`，1 秒内空转上万次，唤醒彻底失效。
     - 修复 A：`XiaozhiBridge` 增加 3 秒“开麦占位锁”（`notifyXiaozhiMicWillStart` 置位、`notifyXiaozhiMicStarted` 解除），封住“环境采集被 tick 重新拉起”的窗口。
     - 修复 B：`ScreenWakeEngine.updateAmbientFallback` 在**语音唤醒开启时不再启动独立环境采集**（唤醒采集本身已把同一路 PCM 复喂 `AmbientSoundDetector`，功能不丢），从根上避免开机阶段两次开麦交接。
     - 修复 C：`XiaozhiAudioCapture` 对 `read=0` 加 20ms 退避、空读计数与线程退出日志（原来静默 continue 会 100% 占满一个核）。
  3. **该机麦克风数据恒为数字静音**：修复抢麦后唤醒采集正常出帧（无 read=0），但新增日志 `XZMic` 显示电平恒为 **-120.0 dBFS**（全 0 样本）；停掉电视自带语音服务（`com.aispeech.tvui`、`com.bestv.voiceAssist`）后依旧；换 `VOICE_COMMUNICATION` + `MODE_IN_COMMUNICATION` 音源也一样。音频策略里虽有 `AUDIO_DEVICE_IN_BUILTIN_MIC(address=bottom)` 与 `BACK_MIC`，但 HAL 不供数；电视自身语音链路是 `RECORDER_MODE=external`（远场/语音遥控器通道），第三方 App 取不到。
  - 结论：这台显示器没有可供第三方 App 使用的内置麦克风，唤醒词必须外接麦克风（USB 麦克风/USB 声卡，设备具备 `android.hardware.usb.host`；或用 WO Mic 让手机当麦）。
- 新增诊断能力（保留）：`logcat -s XZMic` 每秒一条待机麦电平；`logView` 在持续 10 秒静音时打一条“该设备可能没有可用麦克风”；采集线程空读退避。
- 影响文件：`xiaozhi/XiaozhiBridge.kt`、`ScreenWakeEngine.kt`、`xiaozhi/XiaozhiAudioCapture.kt`、`xiaozhi/XiaozhiAssistant.kt`。
- 现场设置变动：该电视 `xiaozhi_voicewake` 由 false 改为 true（其余开关已还原）。
- 复测（修复后用户对着电视大声喊）：`logcat -s XZMic` 电平仍恒为 **-120.0 dBFS**（连续 40+ 秒），确认这台显示器没有可供第三方 App 使用的内置麦克风。
