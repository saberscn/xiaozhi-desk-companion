# HANDOFF

## 本轮（2027-01-01 第二十五轮）摘要 — 电视“喊小智没反应”排查与修复（D-034）
- 设备：飞利浦智能显示器（Android 9 / armeabi-v7a / 非触摸），ADB `192.168.1.58:5555`。
- 找到 3 层原因：
  1. 该机 `xiaozhi_voicewake=false`，唤醒词监听根本没开（已改为 true）。
  2. **App 内部抢麦（真 bug）**：开机时独立环境采集先占麦，待机唤醒采集接手时海思 AIAO HAL 让新 AudioRecord 永远 `read=0`，日志百万级空读、单核空转。修复：`XiaozhiBridge` 加 3s 开麦占位锁；语音唤醒开启时不再起独立环境采集；`XiaozhiAudioCapture` 对 read=0 加 20ms 退避与计数日志。
  3. **该机麦克风恒静音**：修复后采集正常出帧，但 `logcat -s XZMic` 电平恒为 -120 dBFS（全 0）；停掉 `com.aispeech.tvui` / `com.bestv.voiceAssist`、换 VOICE_COMMUNICATION 音源都一样。结论：无第三方可用内置麦（电视语音走 `RECORDER_MODE=external` 的遥控器/远场通道），需外接 USB 麦或 WO Mic。
- 新增诊断：`logcat -s XZMic` 看待机麦电平；`logView` 连续 10s 静音会提示“可能没有可用麦克风”。
- 现场：电视已装最新 Debug APK；`xiaozhi_voicewake` 已开，其余开关还原。待用户决定接 USB 麦还是手机 WO Mic。
- **2027-01-01 收尾：按用户要求停止电视测试** —— 已 `adb disconnect 192.168.1.58:5555`，临时打开的 `xiaozhi_voicewake` 已还原为 false（保持用户原状态）；电视上仍留有最新 Debug APK，后续需要再连。测试重心回到**华为平板（DBY-W09）与红米 X08E 触屏音箱**：平板已推送最新 APK，但锁屏导致 `pm install` 卡住（需解锁后重装）；X08E 当前未连接。

## 本轮（2027-01-01 第二十四轮）摘要 — 飞利浦电视麦克风硬件核查（有麦，且已被本 App 占用录音）
- 疑问：用户觉得这台飞利浦显示器没有麦克风。
- 核查结论：**有内置麦克风**（Hisilicon HISI-AIAO 声卡，音频策略里有 `AUDIO_DEVICE_IN_BUILTIN_MIC`（address=bottom）与 `AUDIO_DEVICE_IN_BACK_MIC` 两个输入设备；`AudioFlinger` 里 `AudioIn_2E` 正以 16 kHz/单声道 active，记录到 `1 Tracks of which 1 are active`，`Active Client` 的 pid 正是本 App（3033），输入设备从 BACK_MIC 切到 BUILTIN_MIC）。
- 干扰项：`pm list features` 里**没有** `android.hardware.microphone`，厂商未声明该 feature，容易误判为“无麦”；实际 AudioRecord 可用，`RECORD_AUDIO` 已授权。
- 机器上另有电视自带语音服务在跑：`com.aispeech.tvui`（思必驰 AIUI，`RECORDER_MODE=external`）、`com.bestv.voiceAssist`；若后续唤醒词不灵，优先怀疑它们与 App 抢麦。
- 下一步：小智尚未激活，激活后直接对这机器喊唤醒词验证采集链路；若不响应再排查抢麦/增益。

## 本轮（2027-01-01 第二十三轮）摘要 — 飞利浦电视安装 + 遥控器焦点走查修复（D-033）
- 设备：飞利浦智能显示器（TPV V560V2_CPDP1_0_5900，Android 9 / API 28 / 1920×1080 / armeabi-v7a），无线 ADB `192.168.1.58:5555`；非触摸，只用遥控器（MENU 开控制中心，方向键移焦点）。
- 安装：`pm install -r` 成功（versionName 63.3，armeabi-v7a），启动进 `DeskActivity`（该机 1920×1080 横屏，首启被默认判定为大屏桌面），AndroidRuntime 无异常。
- 用户反馈的 bug：控制中心里「切换为大屏桌面」「设置中心」两行遥控器选不中。
- 根因：`ClockActivity.drawerRows`（D-pad 焦点顺序表，`moveDrawerFocus()` 只遍历它）漏了 D-032 新加的两行，XML 的 `focusable` 被自定义焦点逻辑盖掉。
- 修复：`row_cc_desk_mode`、`row_cc_settings` 补进 `drawerRows`（位置与 XML 一致，在 `row_rotation` 与 `row_return` 之间）。
- 实机走查（全部用 `adb shell input keyevent`，未触摸）：
  - 表盘抽屉 22 步 DOWN 依次经过全部行，末尾两行可达；确认键进 `SettingsActivity`、切 `DeskActivity` 均正常。
  - 大屏控制中心 3 行（切换表盘时钟 / 布局与样式 / 设置中心）均可达，「布局与样式」弹窗可用方向键。
- 提示：该机启动默认是大屏桌面；想测表盘时钟用「切换为表盘时钟」，反向在表盘抽屉底部「切换为大屏桌面」。
- 未完成：小智激活后的语音验证；Release 签名；“发 Release 让检查更新可用”；默认壁纸待用户供图；TV 上播放器遮罩/待播放列表的 D-pad 走查尚未逐项做。

## 本轮（2027-01-01 第二十二轮）摘要 — 两种时钟界面互切打通 + 设备控制台去掉常用操作（D-032）
- 用户反馈：App 打开是大屏桌面；在「布局与样式」「设置中心」都找不到经典/卡片/翻页表盘样式；乱点后掉进早期表盘页又回不到大屏桌面；要求把逻辑捋通，并删掉设备控制台的「常用操作」。
- 根因：`desk_clock` 决定两套并列界面（`true`=DeskActivity 四角桌面、`false`=ClockActivity 表盘时钟，表盘样式只属于后者），而两侧原本没有互切入口；平板首次启动还会被 `applyFirstLaunchModeDefaults()` 自动置 `desk_clock=true`。
- 已完成：
  - 大屏控制中心新增「切换为表盘时钟 · 经典·卡片·翻页 ›」；大屏「布局与样式」菜单首项也加「切换为表盘时钟（经典/卡片/翻页）」→ `DeskActivity.switchToFaceClock()`（`desk_clock=false` + 启动 `ClockActivity` + finish）。
  - 表盘控制中心底部新增「切换为大屏桌面 · 四角布局 ›」→ `ClockActivity.switchToDeskMode()`（`desk_clock=true` + 启动 `DeskActivity` + finish）。
  - 设置文案：`desk_clock`→「大屏桌面模式」并写清两种模式和“无表盘样式”；`clock`→「启动后自动回到时钟」；表盘样式分组→「表盘时钟样式」+「仅表盘时钟下生效」。
  - `activity_main.xml` 删除「常用操作」整块（7 个按钮）及 `MainActivity` 监听、`openClockWithExtra()`、无用 import；状态行改「大屏桌面/表盘时钟」。
- 验证（平板）：两种界面可来回切且 `desk_clock` 同步；大屏「布局与样式」首项存在；`MainActivity` 正常无崩溃、无「常用操作」。
- 注意：大屏桌面按设计不渲染表盘，所以只提供“切到表盘时钟”的出口，不提供样式切换；机型/大屏自动默认仍只作用于首次启动。
- 未完成：小智激活后的语音验证；Release 签名；“发 Release 让检查更新可用”；默认壁纸待用户供图。

## 本轮（2027-01-01 第二十一轮）摘要 — 大屏时钟补设置入口 + 控制中心精简 + 命名修正（D-031）
- 用户反馈四件事：大屏时钟没有进设置的入口（遗漏 bug）；默认壁纸是写死的照片想换；「表盘与日历」名称不符；控制中心顶部快捷操作区太乱。
- 已完成：
  - `activity_desk.xml` 底部加 `desk_cc_handle` 提示条，`DeskActivity` 点按/上滑都能开控制中心，中间触发区也补了上滑手势（与时钟页一致）。
  - 控制中心精简：时钟页删掉「快捷入口」整块（日历/音乐/生活助手/控制台/应用列表），只在最底部留「设置中心」一行；大屏页删掉「日历/音乐/控制台」，保留「布局与样式」「设置中心」；`ClockActivity` 删除对应监听与 `tv_cc_clock_style` 刷新。
  - `表盘与日历` 全仓改名 `闹钟与日历`（布局、Manifest、`MeService`、`XiaozhiMcp`、注释）。
  - 默认壁纸确认是 `android/app/src/main/res/drawable-nodpi/desk.jpg`，加载优先级：`/sdcard/zyymeWallpaper` → `filesDir/desk.jpg|mp4` → `R.drawable.desk`；用户给图后直接替换资源即可。
- 验证（平板）：大屏时钟底部提示可见、点按能开控制中心；两处控制中心都只剩媒体/开关/必要的两项入口；时钟页表盘与手势正常。
- 注意：控制中心媒体卡片偶尔会显示“访问 http://<IP>:8080”，那是 Go 层 `checkUpdate` 的 ECHO，属既有行为，若嫌干扰可改成只在设备控制台显示。
- 未完成：小智激活后的语音验证；Release 签名；“发 Release 让检查更新可用”。

## 本轮（2027-01-01 第二十轮）摘要 — 去上游印记 + 换默认歌单 + Web 后台重组（D-030）
- 用户需求：① 彻底去掉上游推广与写死信息（郑羊羊、“工作咩”、上游教程链接），保留 LICENSE 与一行来源；② 默认歌单改 `12528734646`、闹钟歌单改 `2919023249`；③ 判断「表盘与日历」里的“切换表盘”是否多余；④ Web 后台重组：删无意义表单，音乐来源与歌单设置搬到「我的歌单」，支持只填 ID 加别人的公开歌单。
- 已完成：
  - 去印记：删闹钟页“使用教程”外链与安卓设置里的“查看使用教程”；首页删播放url/播放歌单/播放歌曲/定时停止四个表单及写死 ID；`uninstall_tip` 与 `player.go` 的“咩”文案改中性；两份 README 重写为自有说明（仅留一行来源 + LICENSE）。
  - 默认歌单：`conf` 默认值换成自己的歌单，并加 `NormalizePlayLists()` 一次性迁移（旧值 `2236121100`/`21777546` → 新值），平板实测 `/cfg.json` 已是新 ID；歌单名按平台解析为“班得瑞精选…”“大自然纯音…”。
  - 日历页“切换表盘”：确认为**重复入口 + 返回不刷新的 bug**，按用户意见删掉该入口，并在 `ClockActivity.onResume` 补 `ClockFaceStyle` 同步。
  - Web 重组：`index.html` 只留播放控制与导航；`alarm.html` 移出音乐来源/歌单 ID（只留跳转链接）；`playlist.html` 加音乐来源三选、按 ID/链接/目录添加歌单、设为默认/闹钟、移出列表，列表带 `· 默认`/`· 闹钟` 标记；后端新增 `/addPlaylist`、`/delPlaylist`、`/setPlaylistRole`，`conf` 增加按平台存的自定义歌单字段。
- 验证：三平台接口与实际页面抓取均通过；`/addPlaylist`→`/setPlaylistRole`→`/delPlaylist` 冒烟通过；平板浏览器实际打开「我的歌单」页，来源切换、添加框、角色按钮、歌单列表与详情显示正常；日历页已无“切换表盘”。
- 踩坑记录：鸿蒙平板**锁屏状态下 adb 安装会永久卡住**，必须解锁亮屏；`adb install` 流式安装在该机不稳，改用 `adb push` + `pm install -r`。
- 未完成：小智仍待激活后验证语音；Release 签名；“发 Release 让检查更新真正可用”；`docs/agent` 内部文档保留历史来源描述（对外 README 已清理）。

## 本轮（2027-01-01 第十九轮）摘要 — 更新检查改指自维护仓库 + 华为平板验证（D-029）
- 用户需求：① 时钟页“有新版本v63.4”说明还在查上游作者仓库，要求改指向 `saberscn/xiaozhi-desk-companion`；② 手机换成了华为平板，要求重装并做必要测试，需要激活小智时提醒。
- 根因：提示来自 Go 层 `checkUpdate()` 的 ECHO，仓库地址由 `updateRepo()` 写死上游；Kotlin `MeUpdater.REPO` 同样是上游。
- 已做：
  - Go `updateRepo()` 统一指向 `saberscn/xiaozhi-desk-companion`，并删掉 `checkUpdate()` 开头的上游推广打印。
  - `update/update.go` 新增 `ErrNoRelease`：仓库没有 Release（404）时按“无更新”返回，不再当检查失败反复重试。
  - Kotlin `MeUpdater.REPO` 同步改指向，并优雅处理“取不到 Release”。
  - 家里补装 Go 1.27.5（`D:\Development\go`，阿里云镜像），重新交叉编译 3 个 ABI 的 `libWorkdayAlarmClock.so` 并入库；`.so` 字符串已验证不含上游仓库/推广文案。
  - 重新出包（`assembleFullDebug` 成功）并安装到 **HUAWEI MatePad 11（DBY-W09 / Android 12 / 1600×2560）**。
- 平板验证：全新安装成功；启动直达全屏时钟（暗色）、底部提示不再重叠；MENU 打开控制中心（媒体卡片“未在播放”、4 快捷开关、快捷入口全部正常）；表盘与日历、设置中心、设备控制台均正常；时钟页 ECHO 显示“当前已是最新版本 v63.3”（已不再连上游）。
- 已知小问题：平板“电池：未知”（鸿蒙未返回电量广播）；打开控制台会弹系统“所有文件访问”授权页（本地音乐所需，既有行为）。
- 待用户操作：小智尚未激活 —— 设置中心 → 小智与语音 → 小智AI → 打开“启用小智AI” → 点“激活状态”拿 6 位激活码 → 到 xiaozhi.me 添加设备绑定；激活后再验证语音指令。

## 本轮（2027-01-01 第十八轮）摘要 — 家里电脑环境补齐 + 手机真机验证控制中心（D-027）
- 用户需求：在家里电脑续接任务，先理顺环境与前置条件，再安装到手机并验证控制中心。
- 环境事实：家里的机器是全新环境——**没有 git / JDK / Gradle / Android SDK，`D:\Development` 不存在**；仓库已由 Nextcloud 同步到同一路径。
- 已做（全部实测可用）：
  - Git：MinGit 2.56.1 → `D:\Development\Git`（GitHub releases 直连超时，改走 npmmirror）。
  - JDK 11（Temurin 11.0.33.1）→ `D:\Development\Java\jdk-11`；Gradle 7.2 → `D:\Development\gradle-7.2`。
  - Android SDK → `%LOCALAPPDATA%\Android\Sdk`：platform-tools（adb 37.0.3）、`platforms/android-32`、`build-tools/32.0.0` **与 `30.0.3`**（缺 30.0.3 会构建失败）、手写 licenses。
  - 用户级环境变量 `JAVA_HOME`/`ANDROID_HOME`/`ANDROID_SDK_ROOT` 与 PATH；构建与 adb 命令须在沙箱外跑。
  - 仓库校验：本地 HEAD 与 `origin/main` 均为 `41a031a`，工作区干净（fetch 需重试 1~2 次，GitHub 直连偶发 reset）。
  - 构建 `assembleFullDebug` 成功（产物 49.4MB），按 D-020 自动安装到 MEIZU 21（Android 16）。
  - 签名冲突：本机新 debug keystore 与旧包不一致 → `INSTALL_FAILED_UPDATE_INCOMPATIBLE`；旧包已被系统转为“已卸载保留记录”，`adb uninstall` 清残留后全新安装成功（**旧设置与配置已丢失，小智需重新激活**）。
- 真机验证结果：启动直达全屏时钟、MENU/上滑/点击底部提示打开控制中心、媒体卡片、4 个快捷开关（常亮与暗/亮切换均持久化）、四个快捷入口跳转、设备控制台（状态/后台服务/诊断日志/开发者选项）、设置中心分组、表盘与日历（含新建闹钟每天/仅一次）、暗色默认且可切亮色，全部通过。
- 顺手修复（已重新构建并覆盖安装验证）：
  1. 时钟页底部提示与日期重叠 → `clock_face_container` 底部约束到提示之上。
  2. 提示文字亮色主题下不可见 → 颜色随主题。
  3. 控制中心媒体卡片把“有新版本v63.4”当歌名 → 未播放时显示“未在播放”。
  4. 新建闹钟对话框标题 `1221` → `12:21`。
- 遗留：语音指令（打开设置/控制中心/日历、切表盘、退出、播放新闻电台）未验证，需先重新激活小智；X08E 与 TV 遥控器走查未做。
- **重要发现（D-028）**：根 `.gitignore` 的 `workdayAlarmClock` 规则把 `android/app/src/main/java/com/zyyme/workdayalarmclock/` 整包忽略了（Windows 忽略大小写），**107 个 .kt + 1 个 .java 从未入库**，D-026 的“单仓库化”其实不完整；本轮已改为根锚定 `/workdayAlarmClock` 并把该包与测试源码补进仓库。下次在别的机器 clone 前请先确认这一点已推送。

## 本轮（2027-01-01 第十七轮）摘要 — 双机协作同步（D-026）
- 用户需求：从办公室电脑回到家继续任务；家里也要能自动安装调试 APK，并调试新到的 X08E 音箱。
- 诊断现状：外层仓库 origin 是上游 `saberscn/xiaozhi-desk-companion`，`android/` 是嵌套独立仓库（origin 为 zanjie1999 上游），README 仍是上游原文；sherpa/onnx `.so`、唤醒模型 assets、`libWorkdayAlarmClock.so` 均未入库，家里 clone 后无法直接出包。
- 已做（用户确认：私有仓库 + 合并单仓 + 二进制直接提交 + 写 HOME_SETUP）：
  - 移除 `android/.git`（备份 `f:\【工作同步】\Agent\_backup\android-git-20270101`），Android 源码并入主仓库。
  - `android/.gitignore` 调整：解禁 `libWorkdayAlarmClock.so`（入库），忽略 `voicewake/src/main/jniLibs`（与 app/libs 重复）、`replay_pid*.log`、`*.apk`。
  - README 改写为「小智桌面助手（个人定制分支）」+ 定制清单 + 交接入口 + HOME_SETUP + 上游署名；上游说明保留。
  - 新增 `docs/agent/HOME_SETUP.md`：环境自检、PowerShell 构建、真机自动安装规则（D-020）、手机/X08E adb 步骤、提交推送规范、FAQ。
- 待办：本机推送后，家里 `git clone` + 按 HOME_SETUP 配工具链即可续接；家里仍需安装 JDK 11 / Gradle 7.2 / Android SDK 32 / adb。

## 本轮（2027-01-01 第十六轮）摘要 — 五阶段 UI/交互重构落地 + 语音扩展（D-025）
- 用户确认：五阶段全部实施，并补充两条长期原则：① 默认暗色、暗色为主（防 X08E 长时间亮屏老化发黄）；② 语音优先（App 内设置/页面与系统级操控尽量用语音+MCP，少触摸）。
- 已完成：
  1. 启动路由：新增 `LauncherActivity`（MAIN/LAUNCHER），默认直达全屏时钟（手机/大屏一致），`StartupAppHelper`/`MeUpdater` 同步；`MainActivity` 改为“设备控制台”（无 LAUNCHER 入口）。
  2. 时钟页：去启动 Toast 群，底部极简提示“上滑打开控制中心”（可点）。
  3. 底部控制中心：`view_control_center.xml`（暗色圆角底部面板：媒体卡片/4 快捷开关/快捷入口/显示与表盘/壁纸/返回），支持上滑、点击、遥控器 MENU；`DeskActivity` 也有底部控制中心（长按/MENU，`view_desk_control_center.xml`）。
  4. 设备控制台：`activity_main.xml` + `MainActivity.kt` 重写为暗色状态仪表盘/操作/折叠诊断日志（最近 50 条）/折叠开发者选项；保留旧静态/回调接口。
  5. 设置 6 组重组：时钟与显示 / 小智与语音 / 声音与内容 / 设备与连接（Web后台、电脑音箱/显示器、WoMic、IP摄像头、自动亮度、通知转发、待办URL）/ 权限与系统 / 关于更新与诊断；`SettingsFragment` 接线新入口。
  6. 新增 `CalendarActivity` + `activity_calendar.xml`：月历（今日高亮/闹钟圆点）、下一闹钟、倒计时状态、闹钟列表、新建闹钟（每天/仅一次）、切换表盘、计时器入口。
  7. 暗色主题：`values` 与 `values-night` 主题统一改为 MaterialComponents 暗色；新增暗色配色/卡片/开关/按钮 drawable。
  8. 语音优先：MCP 新增 `self.ui.page`（打开页面）、`self.setting`（读写白名单设置）、`self.app.stop`（退出自身/root 关闭其他应用）；播放器说明补新闻/电台；`XiaozhiHost`/`XiaozhiAssistant`/`MeService` 已接线。
- 构建：`assembleFullDebug` BUILD SUCCESSFUL（`android/app/release/app-full-debug.apk`）；adb devices 为空，**未自动安装/真机验证**。
- 待办：重连手机安装后按 TODO.md 新增“UI/交互重构（D-025）”清单走查。

## 上次握手（2027-01-01 第十四轮）摘要 — 移植多表盘（翻页/钟表/Material 绿荫）
- 按用户确认完成表盘移植（D-024）：
  - `ClockFaceStyle` 扩展为：经典、翻页、钟表、Material 绿荫、灵动数字；`arrays.xml` 同步。
  - 新增 `clockface/VectorClockFace.kt`：翻页时钟（上下折页动画 + 秒牌 + 日期星期）、钟表（指针 + 刻度 + 数字）、Material 绿荫（配色卡片 + 大字时间）；统一顶部浮条显示小智字幕/歌词/临时消息，支持配色/分隔线/数字等专属选项。
  - `ClockActivity` 支持 5 种表盘循环切换；时钟抽屉“时钟样式”与设置页下拉均可切换。
  - README 增加对 `KoCleo/workdayAlarmClockAndroid-MaterialYou` 的署名致谢。
- 构建：`assembleFullDebug` BUILD SUCCESSFUL（`android/app/release/app-full-debug.apk`）。
- **手机 USB 未连接（adb devices 为空），未能自动安装/真机验证**；重连后可安装验证翻页/钟表/Material 绿荫及小智字幕显示。

## 上一次（2027-01-01 第十三轮）摘要 — 排查翻页时钟/多表盘去向（未改代码）
- 用户反馈找不到原作者代码里的上下翻页时钟和多种表盘。
- 排查结论：不是被删。当前 Android 壳来自上游 `zanjie1999/workdayAlarmClockAndroid` master（tag 63.3/commit d6fe48a），上游本身只有两种表盘：`ClassicClockFace`（经典）、`DynamicClockFace`（灵动数字）；release 63.0 说明灵动数字是从 `KoCleo/workdayAlarmClockAndroid-MaterialYou` 移植。
- 多种表盘 + 上下翻页在第三方分支 **`KoCleo/workdayAlarmClockAndroid-MaterialYou`**：`ClockStyle` 含 DYNAMIC 灵动数字 / FOREST Material 绿荫 / DESK 大屏四宫格 / FLIP 翻页 / ANALOG 钟表；核心文件 `FaceClockActivity.kt`、`FaceClockView.kt`、`FaceOptions.kt`、`ClockStyle.kt`、`ClockStyleSettingsActivity.kt`、`ClockTicker.kt`、`ClockLyricView.kt`、`ClockPlayerOverlay.kt`、`GlassBackdrop.kt`、`SongCover` 等；其最新提交已修复“灵动数字、翻页、钟表等表盘不显示小智回复文字/歌词关闭后不显示对话字幕”的问题。
- 待用户确认移植方案：推荐把 MaterialYou 表盘（至少 FLIP 翻页、ANALOG 钟表、FOREST 绿荫）移植进当前 `clockface/` 架构并接入现有小智字幕/歌词/播放控制；许可证为同类“咩License”，个人使用但需保留上游署名（作者 KoCleo 及原项目），不商用。

## 上一次（2026-12-31 第十二轮）摘要 — 修复退出后麦克风占用
- 用户反馈：打开 App 后退出/清后台，麦克风仍被系统占用，只能重启。
- 排查结论：`MeService` 前台常驻服务 + 语音唤醒待机采集持续开麦是原因；服务未实现 `onTaskRemoved`，划掉最近任务不会停服务；主动“退出”菜单路径本身会正确释放。
- 实现（D-023）：
  - 新增设置 `exit_on_task_removed`（默认开）：`MeService.onTaskRemoved()` 在非播放/非闹钟/非小智会话时 `cancelNextWakeOnDestroy=true` + `stopSelf()`，触发完整释放链路（WomicMicServer、XiaozhiAssistant.shutdown、cameraHttpServer、ScreenWakeEngine 独立采集、System.exit）。
  - 设置 → 小智助手 新增“立即停止后台服务”手动入口。
- 构建：`assembleFullDebug` BUILD SUCCESSFUL。
- **手机 USB 已断开（adb devices 为空），未能自动安装**；请重连后我再安装，或手动安装 `android/app/release/app-full-debug.apk`。
- 说明：按 Home 键任务仍在时服务继续常驻（语音唤醒需要），彻底停止请划掉最近任务或用“立即停止后台服务”。

## 上一次（2026-12-31 第十一轮）摘要 — 阶段 4 方案讨论（未动手）
- 用户提出阶段 4 设想：语音备忘录/记事与查询、新闻/电台流媒体预设、汽水音乐播放；要求先给产品与架构设计，暂不改代码。
- 已确认技术事实：唤醒词为本地 sherpa KWS；唤醒后音频送小智官方服务器做 ASR/LLM/TTS；设备侧已支持 MCP（tools/list、tools/call），已有 self.player.command / self.countdown.remind / self.app.* 等工具，可新增本地备忘录/电台工具，无需自建大模型服务器。
- 建议方案（待用户确认）：生活助手技能注册表 + 本地 MemoStore（SQLite）与 StationStore；MCP 工具 self.memo.add/search/list/update/delete、self.radio.list/play/stop；设置下新增“生活助手/备忘录/电台管理”页面；汽水音乐不做非公开 API 抓取，优先评估媒体会话/辅助功能控制已打开的汽水音乐或通用歌单源（本地/直链/自建服务），后续单独立项。
- 尚未写代码、尚未更新 DECISIONS（等用户拍板方案）。

## 上一次（2026-12-31 第十轮）摘要 — 说话打断阈值可调
- 用户反馈小智播报时被打断，日志 `rms=2 阈值=300 峰值=737`，找不到设置项。
- 排查：打断阈值是上游硬编码 300 RMS，与本次屏幕/环境监听设置无关；手机播报回声残留峰值 737 超过 300 导致误触发（用户已开说话打断+麦克风降噪）。
- 实现（D-022）：新增 `xiaozhi_interrupt_threshold` 设置（100~3000，默认 300），`XiaozhiConfig`/`XiaozhiAssistant` 热更新使用；`settings_xiaozhi.xml` 麦克风分类新增“说话打断阈值（RMS）”滑条；日志显示实际阈值。
- 构建/安装：`assembleFullDebug` 成功，自动安装成功（`lastUpdateTime=2026-12-31 17:26:50`）。
- 建议用户：阈值先调到 800~1200 试（高于回声峰值 737），或临时关闭“说话打断”确认播报正常。

## 上一次（2026-12-31 第九轮）摘要 — 阶段 3 收尾完成
- 真机确认：用户反馈“1 分钟熄屏，喊话小智屏幕亮起来”已生效。
- 补完阶段 3 剩余项并自动安装：
  - 新增 `AmbientSoundMonitor.kt`：待机唤醒未运行时的独立低功耗 AudioRecord 环境采集兜底（16k/单声道/20ms 帧，RMS dBFS，超阈值通知引擎；失败 10 秒重试）。
  - 新增 `xiaozhi/XiaozhiBridge.kt`：统一麦克风仲裁（小智待机/会话、`/aac` 借用、WO Mic 兜底、独立环境采集的让出/恢复策略）。
  - `XiaozhiAssistant.startIdleListening()/startCapture()` 开麦前调用 `XiaozhiBridge.notifyXiaozhiMicWillStart()`；`ScreenWakeEngine` 注册 listener 即时停独立采集；`WomicMicServer.isFallbackMicActive()` 提供占用查询。
  - `ScreenWakeEngine` 按配置与占用情况自动启动/停止独立采集。
  - `assembleFullDebug` 成功；按 D-020 自动安装到 MEIZU_21 成功（`lastUpdateTime=2026-12-31 17:12:02`）。
- 阶段 3 视为完成；待补充验证“关闭语音唤醒时的独立采集兜底”、阈值灵敏度与功耗。

## 上一次（2026-12-31 第八轮）摘要 — 自动安装到手机
- 用户授权：以后 Debug APK 编译成功后自动安装到已连接手机（D-020）。
- 执行：安装最新 Debug APK（含 D-018 静音计时修复 + D-019 环境声音检测）；首次 `INSTALL_FAILED_USER_RESTRICTED`（锁屏状态），`adb shell input keyevent KEYCODE_WAKEUP` 点亮屏幕后重试 `Success`，`lastUpdateTime=2026-12-31 17:05:38`。
- 设备当前版本：versionCode 204 / versionName 63.3；仅剩主程序 `com.zyyme.workdayalarmclock`。

## 上一次（2026-12-31 第七轮）摘要 — 环境声音检测接入（阶段 3 部分）
- 用户反馈设置 1 分钟静音超时、阈值 -10 仍无法按时息屏，并询问能否用关闭麦克风的方式模拟无声。确认：上一版只有状态机没有真实音频检测；已实现基于待机唤醒采集的环境声音检测并打通静音超时。
- 变更：
  - 新增 `xiaozhi/AmbientSoundDetector.kt`（16k PCM 的 RMS→dBFS，1 秒刷新配置、500ms 限流）。
  - `XiaozhiAssistant` 待机采集 `onPcm` 中并行送检测器；新增 `idleListeningActive` / `isIdleListeningActive()`。
  - `XiaozhiHost` 增加 `onAmbientSound(levelDb)` 默认方法；`MeService` 实现并调用 `notifySoundActivity()`。
  - `ScreenWakeEngine`：只有 `enable_mic_monitor && 待机监听运行` 才计时；监听启动/亮屏时重置静音计时；超过阈值声音刷新计时并保持 `SOUND_WAKE`；静音达到超时后若最终为 `SCREEN_OFF` 且屏幕亮着则锁屏一次。
  - Debug APK 重新编译成功（`android/app/release/app-full-debug.apk`），**未自动安装**。
- 已知限制：环境监听目前依赖“语音唤醒待机监听”在运行；关闭语音唤醒则无采集、静音超时不会触发（后续加独立采集兜底）。
- 模拟无声方法：Android 12+ 麦克风隐私开关，或 `adb shell cmd appops set com.zyyme.workdayalarmclock RECORD_AUDIO ignore`（测试后 `allow` 恢复）。

## 上一次（2026-12-31 第六轮）摘要 — 真机排查并修复静音超时误锁屏
- 通过 adb 检查用户手机（MEIZU_21，Android 16）：确认应用已装、MeService 前台运行、设备管理员已激活；配置 `enable_mic_monitor=true`、`silence_timeout_minutes=1`、`always_on_ranges=19:35-23:30`、`sound_threshold_db=-10`。
- 结论：当前“静音超时”确实不对。旧逻辑把引擎启动时刻当作“刚被声音唤醒”，于是服务启动后无条件常亮到超时再强制锁屏一次，与真实声音无关；且阶段 3 音频采集未接入，无法被声音重新触发。
- 修复（D-018）：
  - `ScreenWakeEngine` 新增 `soundWakeActive`；只有调用 `MeService.notifySoundActivity()` 后才进入 SOUND_WAKE 并计算静音超时；静音到期结束周期，若最终状态为 SCREEN_OFF 执行一次锁屏；关闭环境监听清除标记。
  - 引擎日志同时写 logcat（tag `workdayAlarmClock`）。
  - 重新构建 Debug：`android/app/release/app-full-debug.apk`，BUILD SUCCESSFUL；**遵守规则未自动安装到手机**，请手动重装验证。
- 设备侧干扰项：手机上还有 `com.ko.workdayalarmclock`（旧版本，label“工作咩”，versionCode 209，自己的 MeService 在跑并持有 wake lock）与旧插件 `com.zyyme.workdayalarmclock.voicewake`（现引擎已内置，不再需要）。两者均已应用户要求通过 adb 卸载：`pm list packages` 复查仅剩主程序 `com.zyyme.workdayalarmclock`（label“小智桌面助手”）。
- 说明：修复后，在阶段 3 环境声音采集接入前，静音超时不会自动触发（因为没有真实声音事件）；这是预期，需完成阶段 3 才会“有声音亮屏→静音超时熄屏”。

## 上一次（2026-12-31 第五轮）摘要 — 时段选择器 + 阶段 2
1. 按反馈把“长亮显示时钟时段/夜间强制熄屏时段”从文本填写改为时间选择器：点击条目 → 选择开始时间 → 选择结束时间（24 小时制），开始时间对话框带“清除”，跨零点显示“（次日）”；存储格式仍为 `HH:mm-HH:mm`（D-016）。
2. 阶段 2 实现 `ScreenWakeEngine.kt` 并接入 `MeService`：
   - 每秒评估状态机：`NIGHT_OFF > XIAOZHI_ACTIVE > ALWAYS_ON_CLOCK > SOUND_WAKE > SCREEN_OFF`。
   - 夜间/长亮按 `ScreenWakeConfigStore` 时段；小智会话由 `XiaozhiAssistant.isSessionActive()` 判定（受 `enable_xiaozhi_always_on` 开关控制）；声音状态依据 `enable_mic_monitor` 与 `lastSoundAtMs`，由 `MeService.notifySoundActivity()` 刷新（阶段 3 接入音频检测）。
   - 动作：亮屏/常亮用 `SCREEN_BRIGHT_WAKE_LOCK|ACQUIRE_CAUSES_WAKEUP`；亮度写窗口属性并在有权限时写系统亮度；夜间熄屏与静音超时用设备管理员 `lockNow()`；长亮进入时若无时钟前台则启动时钟。
   - 默认配置下不主动熄屏，保留原有系统超时/环境光/摄像头亮度行为。
   - `ScreenWakeFragment` 时段/恢复默认后调用 `MeService.refreshScreenWakeEngine()`。
- 验证：`assembleFullDebug` BUILD SUCCESSFUL（约 2 分钟）；**未真机验证**。
- 注意：夜间熄屏/静音超时依赖已激活的设备管理员；未激活时只写日志不锁屏。SOUND_WAKE 的实际声音采集还没接入（阶段 3）。

## 上一次（2026-12-31 第四轮）摘要 — 阶段 1 完成
- 用户确认图标/Web 页无误，开始阶段 1。
- 交付：
  - 新增 `ScreenWakeConfig.kt`：`ScreenWakeConfig`、`TimeRange`（支持跨零点）、`ScreenWakeConfigStore`（load/parseRanges/validateRanges/formatRanges/resetDefaults/parseClock；默认值：长亮/夜间为空、静音超时 30 分钟、声音阈值 -40 dBFS、亮屏亮度 200、时钟亮度 128、环境监听关、小智常驻开、时钟样式 classic）。
  - `MeSettings` 新增键并维护 BOOLEAN/INT/STRING 类型表（`setRaw/getRaw/removeRaw` 可用）：`always_on_ranges`、`night_off_ranges`、`silence_timeout_minutes`、`sound_threshold_db`、`wake_brightness`、`clock_brightness`、`enable_mic_monitor`、`enable_xiaozhi_always_on`；`clock_style` 复用已有键。
  - 设置页：`settings_root.xml` 时钟设置分类新增“屏幕与唤醒” → `ScreenWakeFragment` + `settings_screen_wake.xml` + `values/arrays.xml`；包含时段文本校验与格式化、静音超时/声音阈值/亮度 SeekBar、时钟样式 ListPreference、“恢复默认”确认弹窗。
- 验证：`assembleFullDebug` BUILD SUCCESSFUL；**未真机点验设置页读写与恢复默认**，请安装新 Debug APK 在“设置 → 时钟设置 → 屏幕与唤醒”验证。
- 说明：本阶段只做配置与设置页，规则尚未生效（状态机/亮熄屏在阶段 2，环境监听与麦克风共存于阶段 3）。

## 上一次（2026-12-31 第三轮）摘要
用户已安装上一轮 Debug APK 到手机实测：应用名称正确、内置语音唤醒与 AI 降噪正常（与原分支一致）。本轮按反馈修改两处，并重新梳理后续阶段：
1. **图标改为 `logo.svg`**：
   - Android 自适应图标背景 `drawable/ic_launcher_background.xml` → `#1E2A44`；前景 `drawable-v24/ic_launcher_foreground.xml` → 五根 `#35D0BA` 圆头声波竖条（按 logo.svg 比例换算到 108 视口）。
   - 旧式 `mipmap-xhdpi/ic_launcher.webp`、`ic_launcher_round.webp` 与 `voicewake` 模块图标按 logo 重绘。
2. **Web 配置页与残留品牌清理**：
   - `router/static/favicon.ico` 用 logo 重新生成（16~256 多尺寸）；`router/static/index.html` 的 `<title>` 与主标题改为“小智助手”；`style.css` 注释同步。
   - Android 残留“咩”品牌：`咩应用列表/咩播放列表/咩Web浏览器`、`咩咩` 副标题/通知/媒体默认艺术家、`咩IP摄像头` 标题、`启动咩Moonlight失败` 日志；Go 启动日志改为“小智助手”。
   - 保留 `LICENSE`、`uninstall_tip` 内许可证/署名声明与上游仓库地址。
3. **澄清阶段 B**：阶段 B 不是配置小智 AI 大模型/服务器（小智官方服务器与激活沿用现有“小智AI”设置页，不动）；而是“屏幕与唤醒”的本地配置模型 + 原生设置页。已按此重新编排后续阶段（见 TODO.md）。

## 本次改动文件
- Go 仓库：`router/static/index.html`、`router/static/style.css`、`router/static/favicon.ico`、`workdayAlarmClock.go`；`docs/agent/` 四份交接文件。
- Android 壳（`android/`）：`app/src/main/res/drawable/ic_launcher_background.xml`、`drawable-v24/ic_launcher_foreground.xml`、`mipmap-xhdpi/*.webp`；`app/src/main/res/layout/activity_main.xml`、`app/src/main/AndroidManifest.xml`；`CameraHttpServer.kt`、`MainActivity.kt`、`MeMediaPlaybackManager.kt`、`MeService.kt`；`voicewake/src/main/res/mipmap-xhdpi/*.webp`。
- 构建产物（未入库）：`android/app/release/app-full-debug.apk`（约 50MB）、`app-full-release-unsigned.apk`（约 44MB，未签名）。

## 验证结果
- Go so 重新交叉编译（linux/arm、linux/386、android/arm64），旧字符串残留 0；Debug/Release APK 均 BUILD SUCCESSFUL。
- `aapt2 dump badging`：`application-label:'小智桌面助手'`，icon 为 `res/mipmap-anydpi-v26/ic_launcher.xml`。
- 未在真机验证本轮新图标与 Web favicon（请重新安装 Debug APK 确认）。

## 重新整理后的下一步任务
1. **阶段 1（原 B）配置模型 + 设置页**：`MeSettings` 增加屏幕/唤醒字段（长亮时段、夜间熄屏时段、静音超时默认 30 分钟、声音阈值、唤醒/时钟亮度、环境监听开关、小智常驻开关、时钟样式）+ 默认值；设置新增“屏幕与唤醒”页与“恢复默认”；遥控器可操作；不改小智AI页。
2. **阶段 2（原 C）状态机与亮熄屏引擎**：`nightOff > xiaozhiActive > alwaysOnClock > soundWake > screenOff`，接入 `MeService`、`ClockActivity`/`DeskActivity`，复用 `ScreenTimer`/亮度控制。
3. **阶段 3（原 D）环境声音监听与麦克风共存**：AudioRecord 低功耗采样，阈值亮屏、静音超时关屏；与内置唤醒引擎、小智对话采集统一协调，实现 `XiaozhiBridge` 冲突策略。
4. **阶段 4（原目标 4）生活助手扩展入口**：命令路由/Intent/Webhook/技能桥接（记账、记事、汽水音乐收藏、听新闻、打开音箱 App 等），README 说明。
5. **阶段 5（原 E）跨设备适配与收尾**：`DeviceCapability`、权限与降级引导、电视遥控器焦点、无麦克风/无触摸降级、X08E/手机/平板/电视验证清单、README 更新。

## 遗留 / 待用户确认
1. 请重新安装 Debug APK 确认新图标与 Web 配置页效果。
2. Release 签名方案；`android/` 嵌套仓库提交/子模块策略。
3. `uninstall_tip` 与 `LICENSE` 保留许可证/署名；如需调整 `uninstall_tip` 文案请确认。
4. 旧插件下载代码（`MeUpdater.installPlugin` 等）已不再触发，可在后续清理。

## 下一步建议
1. 安装最新 Debug APK（`android/app/release/app-full-debug.apk`）验证：
   - “设置 → 时钟设置 → 屏幕与唤醒”时段时间选择器、清除、跨零点、恢复默认；
   - 长亮时段/夜间时段亮熄屏、小智对话期间保持亮屏、静音超时熄屏（需设备管理员权限）。
2. 确认后进入**阶段 3（环境声音监听与麦克风共存）**：先梳理 `MeService` 中小智采集/唤醒音频链路与现有 AudioRecord 使用，设计统一采集或让出策略，再实现低功耗环境采样、阈值检测并调用 `MeService.notifySoundActivity()`，并补齐 `XiaozhiBridge` 冲突策略。
