# PROJECT_STATE

> 每次阶段任务完成后更新本文件。事实以仓库当前代码为准，不编造。

## 1. 仓库基本信息
- Go 仓库：https://github.com/saberscn/xiaozhi-desk-companion
  - 分支 / commit：`main` @ `005b9ba87d0d0c86764d869f4cce29c71a7c3b02`（2026-12-30 18:57:51 +0800）
  - 许可证：`LICENSE` 为“咩License 版本 1.2”（仅限个人学习/研究/测试/非营利），必须保留版权与上游署名。
- Android 壳：位于本仓库内 `android/`
  - 原为嵌套独立仓库，2027-01-01 起**并入主仓库单仓库管理**（原 `android/.git` 已备份到 `f:\【工作同步】\Agent\_backup\android-git-20270101`，D-026）
  - 来源：https://github.com/zanjie1999/workdayAlarmClockAndroid
  - 分支 / commit：`master` @ `d6fe48a84a1c0ed42ddba06fc9e1c136473ea666`（2026-12-30 19:10:11 +0800，“显示唱片封面”）
  - 许可证：`android/LICENSE`（需保留）
- Go module：`workdayAlarmClock`，`go.mod` 要求 `go 1.27.4`。
- 上游参考：`zanjie1999/workdayAlarmClock`、`zanjie1999/workdayAlarmClockGo`、`zanjie1999/workdayAlarmClockAndroid`。

## 2. 当前架构（已盘点）
- **Go 服务端（仓库根目录）**：通过 `-tags app` 交叉编译为 `libWorkdayAlarmClock.so`，放入 `android/app/libs/{arm64-v8a,armeabi-v7a,x86}/` 由 Android 壳加载。
- **Android 壳（`android/`，Kotlin + Java）**：应用入口/控制台 `MainActivity`，桌面时钟 `ClockActivity` / `DeskActivity`（大屏时钟），前台服务 `MeService`，设置页 `settings/SettingsActivity` + Preference 子页面（`res/xml/settings_*.xml`），小智相关在 `xiaozhi/`，屏幕定时/控制已有 `ScreenTimer.kt` 与 `camera/AmbientBrightnessController.kt`、`camera/LightSensorScreenController.kt` 等，读设置走 `MeSettings`。
  - 包名 `com.zyyme.workdayalarmclock`，`compileSdk 32`、`minSdk 14`、`targetSdk 32`，版本 `63.3 (204)`。
  - 构建：AGP 7.1.2 + Kotlin 1.6.21 + Gradle 7.2（`gradle/wrapper`），Flavor：`full` / `x86` / `arm7`，另有 `:voicewake` 模块。
- Go 模块职责：

| 目录/文件 | 作用（基于代码事实） |
|---|---|
| `workdayAlarmClock.go` | 主入口 |
| `app/app.go` | 与 Android 壳的通信管道（UDP 广播 + 本地管道，端口 25525 / WOL 端口 9） |
| `alarm/` | 闹钟与工作日规则、唤醒 |
| `command/` | 文本指令解析（含跨平台系统命令） |
| `conf/` | JSON 配置读写，配置文件名 `workdayAlarmClock.json`（`conf.go`、`xiaozhi.go`） |
| `display/` | Linux 帧缓冲 / DRM 显示（电脑投屏到设备用） |
| `xiaozhi/` | 小智 AI 接入：`core/` 为协议/WS/OTA/MCP，音频与语音唤醒仅 Linux 实现，非 Linux 为 stub |
| `nemusic/` `player/` | 网易云/QQ/酷狗/本地/电台播放，ALSA/aplay 输出 |
| `router/` | Gin HTTP 接口 + `static/*.html` Web 设置页面 |
| `update/` `weather/` | 自更新、天气播报 |

配置模型现状：`conf.Cfg` 通过 `workdayAlarmClock.json` 持久化；**尚无** `alwaysOnRanges`、`nightOffRanges`、`silenceTimeoutMinutes`、`soundThresholdDb`、`wakeBrightness`、`clockBrightness`、`enableMicMonitor`、`enableXiaozhiAlwaysOn`、`clockStyle` 等屏幕/唤醒字段。

## 3. 现有能力与缺口（相对本项目目标）
已有可复用：
- 小智 AI 服务端接入（`/ai`、`/aistop`；Android 壳内 `xiaozhi/` 也有完整实现）与 `MeSettings` 持久化设置框架。
- 闹钟/节假日规则、音乐播放、HTTP 控制接口、App 通信管道（`app/app.go`）。
- Android 壳已有：`ScreenTimer.kt`（AlarmManager 每日定时亮屏/熄屏、WakeLock、`DevicePolicyManager.lockNow`）、`camera/AmbientBrightnessController.kt`、`camera/LightSensorScreenController.kt`（环境光/摄像头亮度与熄屏逻辑）、`MeService` 前台服务、小智唤醒入口。

缺口（均未实现）：
- 屏幕与唤醒规则引擎（状态机 `nightOff > xiaozhiActive > alwaysOnClock > soundWake > screenOff`），现有仅两个每日定时点。
- 环境声音监听（AudioRecord 低功耗采样、静音超时、声音阈值）与 `XiaozhiBridge` 麦克风冲突策略。
- 屏幕/唤醒配置字段与设置页（长亮/夜间时段、静音超时、声音阈值、亮度、clockStyle、恢复默认）。
- `DeviceCapability` 跨设备能力抽象与降级、电视遥控器焦点、权限引导整合。
- 生活助手扩展路由/Intent/Webhook/技能桥接接口。
- Release 签名配置（当前 `app-full-release-unsigned.apk` 未签名；debug 包用默认调试签名）。

## 4. 硬性规则 / 安全边界（不可违反）
- 不刷机、不解锁 bootloader、不擦除分区、不绕过签名、不破解系统限制。
- 不自动执行危险 adb 命令，不自动刷机；提交/文档不得包含密钥或私人配置。
- **用户已授权（D-020）：Debug APK 编译成功后自动安装到已连接的手机**（`adb install -r`，不卸载数据）；若锁屏导致 `INSTALL_FAILED_USER_RESTRICTED`，先唤醒屏幕再重试。
- 不删除原许可证、版权声明和上游署名。
- 新功能必须可配置、可关闭，不牺牲原闹钟和小智基本可用性。
- 面向所有 Android 设备，不得把 X08E（红米触屏音箱，Android 9，MT8167，2GB）写死为唯一目标；首要验证设备为 X08E。
- 技术路线：屏幕状态机、音频监听、配置界面、权限引导优先做在 Android 壳 Kotlin 层；Go 层尽量少改。
- 状态机优先级固定：`nightOff > xiaozhiActive > alwaysOnClock > soundWake > screenOff`。
- 环境监听必须与小智唤醒共存，麦克风冲突需有明确策略，不得导致小智不可用或崩溃。
- 不硬编码第三方服务，扩展入口需通用可扩展。

## 5. 构建方式（已验证）
工具链（本机 PATH 未默认包含，需显式指定）：
- Git：`D:\Development\Git\cmd\git.exe`（MinGit 2.56.1，家里电脑 2027-01-01 补装，用户级 PATH 已加）
- Go：`D:\Development\go\bin\go`（go1.27.5 windows/amd64；家里电脑 2027-01-01 补装，用于重编 `.so`）
- JDK：`D:\Development\Java\jdk-11`（Gradle 7.2 / AGP 7.1.2 使用）
- Android SDK：`%LOCALAPPDATA%\Android\Sdk`（已补装 `platforms;android-32`、`build-tools;32.0.0`，**AGP 还要求 `build-tools;30.0.3`**）
- Gradle：`D:\Development\gradle-7.2\bin\gradle`（因项目 wrapper 指向 services.gradle.org 下载慢，本地用腾讯镜像下载的同版本 7.2；未改动 wrapper 配置）
- 注意：Gradle 构建与 adb 安装需在沙箱/受限环境之外执行（会写 SDK `package.xml` 与 `~/.android/debug.keystore`）；多机协作若要保持 `install -r` 覆盖安装，需共用同一 debug keystore（D-027）

构建命令（Git Bash，仓库根目录）：
```bash
# 1) 编译 Go so 到 Android 壳
export PATH="/d/Development/go/bin:$PATH" CGO_ENABLED=0 GOEXPERIMENT=simd
GOOS=linux   GOARCH=arm   go build -tags app -ldflags="-w -s" -o android/app/libs/armeabi-v7a/libWorkdayAlarmClock.so
GOOS=linux   GOARCH=386   go build -tags app -ldflags="-w -s" -o android/app/libs/x86/libWorkdayAlarmClock.so
GOOS=android GOARCH=arm64 go build -tags app -ldflags="-w -s" -o android/app/libs/arm64-v8a/libWorkdayAlarmClock.so

# 2) 编译 Android APK（示例：Full Debug / Full Release）
cd android
export JAVA_HOME=/d/Development/Java/jdk-11
export ANDROID_HOME="$LOCALAPPDATA/Android/Sdk" ANDROID_SDK_ROOT="$ANDROID_HOME"
/d/Development/gradle-7.2/bin/gradle assembleFullDebug --no-daemon
/d/Development/gradle-7.2/bin/gradle assembleFullRelease --no-daemon
```
- 构建产物：`android/app/release/`（`build.gradle` 中 `afterEvaluate` 会把默认输出复制到 `app/release` 并删除原输出）。
- 换电脑/在家续接：见 `docs/agent/HOME_SETUP.md`（环境自检、构建、真机自动安装 D-020、X08E adb 连接）；依赖二进制（`libWorkdayAlarmClock.so`、sherpa/onnx `.so`、唤醒模型 assets）已入库，家里不装 Go 也能出包（D-026）。
- `gradle.properties` 已加 `android.overridePathCheck=true`（工作路径含中文“【工作同步】”）。
- `build.sh` / `build.bat` 中 Android 工程路径已改为仓库内 `android`。

## 6. 阶段进度
- **阶段 A：已完成**（改名 + 换图标 + 可编译；2026-12-31 第二轮补充见下）
  - `android/app/src/main/res/values/strings.xml`：`app_name` → `小智桌面助手`。
  - Adaptive Icon（Android 8+）：新增 `res/mipmap-anydpi-v26/ic_launcher.xml`、`ic_launcher_round.xml`，前景 `drawable-v24/ic_launcher_foreground.xml`（白色时钟+声波），背景 `drawable/ic_launcher_background.xml`（蓝紫渐变）。
  - 旧式图标：重绘 `res/mipmap-xhdpi/ic_launcher.webp`、`ic_launcher_round.webp`。
  - 验证：`aapt2 dump badging` 显示 `application-label:'小智桌面助手'`、icon 为 `res/mipmap-anydpi-v26/ic_launcher.xml`；Release APK 内含 `libWorkdayAlarmClock.so`（arm64-v8a、armeabi-v7a）。
  - 未安装到任何真机/模拟器（按要求不自动安装）。
  - 第二轮补充：
    - 删除启动时推广 Toast 与电池提示中的推广文案（见 DECISIONS D-010）。
    - 应用内“工作咩闹钟”全部改为“小智助手”（含 Go 侧 `ECHO` 标题与 Android 侧比较值，见 D-011）。
    - **语音唤醒 + AI 降噪引擎已内置**：`app/src/main/java/com/k2fsa/sherpa/onnx/`、`.../voicewake/WakeWordEngine.kt`、`app/src/main/assets/{kws/*,gtcrn_simple.onnx}`、`app/libs/{arm64-v8a,armeabi-v7a,x86}/{libsherpa-onnx-*.so,libonnxruntime.so}`；`VoiceWakeBridge` 直接实例化 `WakeWordEngine`，不再需要外部插件 APK；`MeUpdater.isPluginInstalled()` 视为内置（Android 5.0+）；`proguard-rules.pro` 保留 sherpa JNI 类名（D-012）。
    - 构建验证：`assembleFullDebug`（约 50MB）与 `assembleFullRelease`（约 44MB，未签名）成功；APK 内含模型（Stored）、sherpa/onnx so；Release dex 保留 `Lcom/k2fsa/sherpa/onnx/KeywordSpotter;`。未真机实测。
  - 第三轮（用户已装 Debug APK 实测，名称与内置唤醒/降噪正常）：
    - 图标统一改为 `logo.svg` 风格（`#1E2A44` 底 + 五根 `#35D0BA` 声波竖条），覆盖自适应前景/背景、旧式 webp、voicewake 模块图标；Go Web `router/static/favicon.ico` 同步重生成。
    - Web 配置页 `<title>`/主标题改为“小智助手”；清理 Android 剩余“咩”品牌（列表/浏览器标签、副标题、通知、媒体默认艺术家、IP 摄像头标题、日志等），详见 D-013。
    - 明确阶段 B 仅为屏幕与唤醒本地配置模型+设置页，不动小智 AI 连接/激活配置（D-014）。
    - 重建 Debug/Release APK 成功（`application-label:'小智桌面助手'`，icon 指向 `mipmap-anydpi-v26/ic_launcher.xml`）。
- **阶段 1：已完成（配置模型 + 设置页，尚未接入引擎）**
  - 新增 `ScreenWakeConfig.kt`：`ScreenWakeConfig`、`TimeRange`、`ScreenWakeConfigStore`（解析/校验/格式化/默认值/恢复默认，详见 D-015）。
  - `MeSettings` 新增键：`always_on_ranges`、`night_off_ranges`、`silence_timeout_minutes`、`sound_threshold_db`、`wake_brightness`、`clock_brightness`、`enable_mic_monitor`、`enable_xiaozhi_always_on`；`clock_style` 复用既有键；已加入 BOOLEAN/INT/STRING 类型表（支持 `setRaw/getRaw/removeRaw`）。
  - 设置页：`settings_root.xml` 新增“屏幕与唤醒”入口 → 新增 `ScreenWakeFragment.kt` + `settings_screen_wake.xml` + `values/arrays.xml`（时段校验、静音超时/声音阈值/亮度 SeekBar、时钟样式选择、恢复默认）。
  - 验证：`assembleFullDebug` 编译成功；未真机点验交互与状态机（阶段 2/3 接入）。
  - 2026-12-31 调整：时段改为时间选择器（D-016）。
- **阶段 2：已完成（基本状态机与亮熄屏动作，声音触发待阶段 3 接入）**
  - 新增 `ScreenWakeEngine.kt`：每秒评估状态机 `NIGHT_OFF > XIAOZHI_ACTIVE > ALWAYS_ON_CLOCK > SOUND_WAKE > SCREEN_OFF`；复用 `ScreenWakeConfigStore`、`XiaozhiAssistant.isSessionActive()`、WakeLock、设备管理员锁屏、现有 `MeSettings.createClockIntent`、窗口/系统亮度。
  - `MeService`：持有并启停引擎；提供 `refreshScreenWakeEngine()`（设置变化即时刷新，已在 `ScreenWakeFragment` 调用）和 `notifySoundActivity()`（阶段 3 环境监听触发静音计时刷新）。
  - 静音超时与夜间熄屏已实现锁屏逻辑；SOUND_WAKE 实际声音采集未接入（阶段 3）。
  - 验证：`assembleFullDebug` BUILD SUCCESSFUL；未真机验证亮熄屏/管理员权限表现。
- **阶段 3：已完成（真机验证通过）**
  - 环境监听：复用待机唤醒 PCM（`AmbientSoundDetector`）+ 独立采集兜底（`AmbientSoundMonitor`）；真机确认“静音 1 分钟熄屏，喊话小智亮屏”。
  - 麦克风仲裁：`xiaozhi/XiaozhiBridge.kt`（小智待机/会话、`/aac`、WO Mic 兜底、独立环境采集的优先级与让出/恢复策略，详见 D-021）；`WomicMicServer.isFallbackMicActive()`。
  - 构建并自动安装成功（`lastUpdateTime=2026-12-31 17:12:02`）。
- 阶段 3 补充（2026-12-31）：新增“划掉最近任务时停止后台服务”（`exit_on_task_removed`，默认开，`MeService.onTaskRemoved`）与设置页“立即停止后台服务”入口，解决退出后麦克风仍被占用（D-023）。
- 表盘（2027-01-01）：新增翻页、钟表（指针）、Material 绿荫三种表盘，与经典、灵动数字共 5 种可切换（D-024）；均支持歌词/小智字幕。
- 阶段 4（生活助手扩展入口）：未开始（已完成方案设计，待用户确认；控制中心已留“生活助手”占位入口）。
- 阶段 5（跨设备适配、权限降级、README、测试清单）：部分完成（控制中心/控制台/日历支持 D-pad 焦点与菜单键，X08E 实机待验证）。
- **UI/交互重构（2027-01-01，D-025）**：五阶段落地——LauncherActivity 直达全屏时钟；MainActivity 改暗色“设备控制台”（折叠诊断日志/开发者选项）；ClockActivity 底部提示 + 底部控制中心（媒体卡片/快捷开关/快捷入口/表盘设置）；DeskActivity 底部控制中心（长按/MENU）；设置 6 类重组（高级功能收进“设备与连接”）；新增 CalendarActivity“表盘与日历”（月历/闹钟/倒计时/新建闹钟）；默认暗色主题；MCP 新增 `self.ui.page` / `self.setting` / `self.app.stop` 并补强播放器新闻/电台说明。
  - **手机真机验证（2027-01-01，MEIZU 21 / Android 16，D-027）**：启动直达时钟、MENU/上滑/点击提示开控制中心、媒体卡片、4 个快捷开关与持久化、快捷入口跳转、设备控制台（状态/后台服务/诊断日志/开发者选项）、设置分组、表盘与日历、暗/亮主题切换均通过；同时修复底部提示与日期重叠、提示色不随主题、媒体卡片误显示更新提示、新建闹钟标题缺冒号。
  - **未验证**：小智语音指令（重装后未激活）、X08E 与 TV 遥控器走查。
- **去上游印记 + 默认歌单 + Web 重组（2027-01-01，D-030）**：删除全部上游推广/教程外链与写死歌单 ID，两份 README 重写；默认歌单改为 `12528734646`（默认）与 `2919023249`（闹钟）并带旧配置迁移；Web 首页去掉四个手动播放入口，音乐来源与歌单设置统一收进「我的歌单」，支持按 ID/链接/目录添加公开歌单并设为默认/闹钟；删除日历页多余的“切换表盘”，`ClockActivity.onResume` 增加表盘同步。
- **两种时钟界面互切（2027-01-01，D-032）**：`desk_clock` 是大屏桌面（DeskActivity，四角布局、无表盘）与表盘时钟（ClockActivity，五种表盘）的开关。大屏控制中心与布局菜单新增「切换为表盘时钟」，表盘控制中心新增「切换为大屏桌面」，两处点击即改写开关并重启对应 Activity；设置页把该项改名「大屏桌面模式」并说明“无表盘样式”，表盘样式项标注“仅表盘时钟生效”。设备控制台删除「常用操作」区块。
- **遥控器焦点修复（2027-01-01，D-033）**：飞利浦 Android 9 智能显示器（非触摸、仅遥控器）实装后，表盘抽屉底部「切换为大屏桌面 / 设置中心」无法选中——`ClockActivity.drawerRows` 焦点顺序表漏了这两行，已补齐；实机用 `input keyevent` 走查全表可达，确认键可进设置、可切大屏桌面。
- **电视端语音排查（2027-01-01，D-034）**：飞利浦 Android 9 显示器上 `xiaozhi_voicewake` 原本是关的；开启后又暴露 App 内部抢麦（环境采集 `AmbientSoundMonitor` 与待机唤醒采集交接时 HAL 让新 AudioRecord 永远 `read=0`，CPU 空转），已用开麦占位锁 + 语音唤醒开启时禁用独立环境采集 + 空读退避修复；诊断日志 `XZMic` 显示该机麦克风电平恒为 -120 dBFS，判定无第三方可用内置麦，需外接 USB 麦克风或 WO Mic。
- **长期用户原则（D-025）**：① 默认暗色系、暗色为主，避免 X08E 长时间亮屏老化发黄；② 语音优先，App 内设置/页面与系统级操控尽量通过小智对话 + MCP 完成，减少触摸依赖。

## 7. 备注 / 待确认
- 仓库根目录出现未跟踪文件 `logo.svg`（14:12 生成，深色底+青色声波，非本次任务所建，来源未知）。当前图标未采用它；如需以它为准替换图标，请确认。
- `android/` 是嵌套 git 仓库，外层仓库显示为未跟踪目录；提交策略待确认（submodule / 直接纳入 / 保持独立）。
