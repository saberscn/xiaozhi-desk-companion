# HOME_SETUP — 换电脑 / 在家续接指南

> 目的：办公室电脑 ↔ 家里电脑 无缝切换，家里的手机与 X08E 音箱也能自动安装调试 APK。
> 事实以仓库当前代码为准；本文件与 `PROJECT_STATE.md` / `DECISIONS.md` / `TODO.md` / `HANDOFF.md` 一起构成交接源。

## 1. 开工前必做

1. 读完 `docs/agent/` 四件套（PROJECT_STATE / DECISIONS / TODO / HANDOFF）。
2. 事实优先级：用户最新指令 > DECISIONS > PROJECT_STATE > HANDOFF > 聊天记录；冲突先问用户，不要猜。
3. 上一台电脑上没推送的改动 = 丢失。**每轮任务结束必须提交并推送**（见第 6 节）。

## 2. 家里电脑首次准备

仓库：`https://github.com/saberscn/xiaozhi-desk-companion`（私有）

```powershell
git clone https://github.com/saberscn/xiaozhi-desk-companion.git
cd xiaozhi-desk-companion
```

工具链（路径可不同，版本需对齐）：

| 组件 | 版本 | 用途 |
| --- | --- | --- |
| JDK | 11（如 `D:\Development\Java\jdk-11`） | Gradle 7.2 / AGP 7.1.2 必须用 JDK 11 |
| Gradle | 7.2（如 `D:\Development\gradle-7.2`） | 项目 wrapper 指向外网，慢；本地直接用同版本 |
| Android SDK | `platforms;android-32`、`build-tools;32.0.0`、`platform-tools`（含 adb） | 编译与安装 |
| Go | 1.27.x | **仅当需要改 Go 层时**才用；仓库已内置 `libWorkdayAlarmClock.so` |

环境自检（全部为 True 才可构建）：

```powershell
Test-Path "D:\Development\Java\jdk-11"
Test-Path "D:\Development\gradle-7.2\bin\gradle.bat"
Test-Path "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe"
Test-Path "$env:LOCALAPPDATA\Android\Sdk\platforms\android-32"
```

> `local.properties` 不入库。家里只要设置了 `ANDROID_HOME` / `ANDROID_SDK_ROOT` 环境变量即可，也可以在 `android/local.properties` 写 `sdk.dir=...`。

### 2.1 家里电脑实测记录（2027-01-01，D-027）

家里电脑到手时**完全没有任何工具链**（无 git / JDK / Gradle / SDK，`D:\Development` 都不存在），实测可用的装法：

| 组件 | 落地位置 | 来源 |
| --- | --- | --- |
| Git | `D:\Development\Git\cmd\git.exe` | MinGit 2.56.1（npmmirror 的 git-for-windows 二进制；GitHub releases 直连超时） |
| JDK 11 | `D:\Development\Java\jdk-11` | 清华 Adoptium 镜像 Temurin 11.0.33.1 |
| Gradle 7.2 | `D:\Development\gradle-7.2` | 腾讯镜像 `gradle-7.2-bin.zip` |
| Android SDK | `%LOCALAPPDATA%\Android\Sdk` | dl.google.com 离线包：`platform-tools`、`platform-32_r01.zip`（解包后目录叫 `android-12`，要改成 `android-32`）、`build-tools_r32-windows.zip`（带 hash 前缀的 URL）、`build-tools_r30.0.3-windows.zip` |
| Go（可选，改 Go 层才需要） | `D:\Development\go` | 阿里云镜像 `go1.27.5.windows-amd64.zip`（golang.google.cn 下载中途易卡住） |

要点：
- **必须同时装 `build-tools;30.0.3`**，否则 `assembleFullDebug` 会报 `Failed to install build-tools;30.0.3`。
- SDK 目录要手写 `licenses/android-sdk-license`（含 `24333f8a63b6825ea9c5514f83c2829b004d1fee` 等哈希）与 `licenses/android-sdk-preview-license`。
- 用户级环境变量：`JAVA_HOME=D:\Development\Java\jdk-11`、`ANDROID_HOME`/`ANDROID_SDK_ROOT` 指向 SDK；PATH 加 `D:\Development\Git\cmd`、`jdk-11\bin`、SDK `platform-tools`、`gradle-7.2\bin`。
- 不装 Go 也能出包（依赖 `.so` 与模型已入库）。
- **构建和 adb 安装不要放在受限沙箱里跑**：Gradle 会写 SDK 的 `package.xml`/`.knownPackages`，签名会写 `~/.android/debug.keystore`，被拦截就会失败。
- 不装 Go 也能出包（依赖 `.so` 与模型已入库）；**要改 Go 层就必须装 Go**（家里 2027-01-01 已装 1.27.5 到 `D:\Development\go`），重编命令见 PROJECT_STATE 第 5 节。

## 3. 构建（PowerShell）

```powershell
cd android
$env:JAVA_HOME="D:\Development\Java\jdk-11"
$env:ANDROID_HOME="$env:LOCALAPPDATA\Android\Sdk"
$env:ANDROID_SDK_ROOT=$env:ANDROID_HOME
& "D:\Development\gradle-7.2\bin\gradle.bat" assembleFullDebug --no-daemon --console=plain
```

- 产物：`android/app/release/app-full-debug.apk`
- 工程路径含中文（`【工作同步】`）时必须保留 `android/gradle.properties` 里的 `android.overridePathCheck=true`
- 仅改了 Kotlin/Java/资源：不需要 Go，直接出包
- 改了 Go 层（`*.go`）才需要重新交叉编译（见 `PROJECT_STATE.md` 第 5 节），再出包

## 4. 真机自动安装约定（D-020，两台电脑都适用）

构建成功后**自动安装到已连接的设备**，无需再询问：

```powershell
$adb = "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe"
& $adb devices
# 有设备（device 状态）时：
& $adb install -r "android\app\release\app-full-debug.apk"
```

- 无设备（`adb devices` 只有表头）：跳过安装，在回复里说明“未连接设备，未自动安装”。
- 出现 `INSTALL_FAILED_USER_RESTRICTED`（锁屏/未授权）：先 `& $adb shell input keyevent KEYCODE_WAKEUP` 点亮屏幕并解锁，再 `install -r` 重试一次。
- 多台设备同时连接：用 `-s <序列号>` 指定目标。
- 不卸载（`-r` 覆盖安装），避免丢数据；需要清数据时才提示用户确认。

## 5. 家里设备连接

### 5.1 手机（USB）

1. 手机开启「开发者选项 → USB 调试」，USB 连电脑。
2. 手机上点「允许 USB 调试」。
3. `adb devices` 显示 `device` 即可按第 4 节自动安装。

### 5.2 红米 X08E 触屏音箱（Android 9，主要验证目标）

1. 音箱上：设置 → 关于/系统 → 连点版本号开「开发者选项」→ 打开「USB 调试」。
2. 用数据线（很多线只供电）连电脑，`adb devices` 出现设备；首次需在音箱屏幕上允许调试。
3. 若只有网络可用：
   ```powershell
   & $adb tcpip 5555          # 需先 USB 连过一次
   & $adb connect <音箱IP>:5555
   & $adb devices
   ```
4. 安装后如需开机自启/当桌面：设置 → 权限与系统 → 「作为桌面」（`HomeLauncherAlias`）；无屏设备请开「无屏设备模式」。
5. 已装小智桌面助手时优先用「设备控制台 → 检查更新」或直接 `adb install -r`，不要卸载（会丢小智激活与设置）。

> 注意：X08E 是 Android 9 触屏音箱，无电池或电量字段缺失属正常；摄像头/麦克风权限按系统弹窗授予。

## 6. 提交与推送（每轮结束）

```powershell
cd xiaozhi-desk-companion
git add -A
git commit -m "简短说明本次改动"
git push origin main
```

- 仓库为**单仓库**：`android/` 已并入主仓库（原嵌套 `.git` 已移除），一次 push 即包含 Go 与 Android 改动。
- 不要提交：`android/app/build`、`android/.gradle`、`android/app/release`、`*.apk`、`local.properties`、`replay_pid*.log`（已在 `.gitignore`）
- **要提交**：`android/app/libs/*/libWorkdayAlarmClock.so`、`android/app/src/main/assets`（唤醒模型）、`android/app/libs/*/libsherpa-onnx-*.so`、`libonnxruntime.so`——家里不装 Go 也能出包
- 不提交任何 token / 私人配置；不要把 GitHub 凭据写进 remote URL

## 7. 每轮交接（两台电脑都要做）

1. 改完代码：构建通过 → 按第 4 节安装（有设备时）→ 更新 `DECISIONS.md`（新增 D-编号）、`TODO.md`（勾选/新增）、`HANDOFF.md`（本轮摘要，放最前）、必要时 `PROJECT_STATE.md`。
2. 回复用户时给出「交接摘要」并注明「📁 已同步更新项目交接文件」。
3. 推送后再离开电脑；下一台电脑开工先 `git pull`。

## 8. 常见问题

| 现象 | 处理 |
| --- | --- |
| `SDK location not found` | 设置 `ANDROID_HOME`/`ANDROID_SDK_ROOT`，或写 `android/local.properties` 的 `sdk.dir` |
| Gradle 卡在下载 wrapper | 用本地 Gradle 7.2 直接跑，不要用 `gradlew` |
| 中文路径构建报错 | 确认 `android.overridePathCheck=true` 仍在 |
| `adb` 找不到设备 | 换数据线/换 USB 口；音箱侧确认已允许调试；`adb kill-server` 后重试 |
| 装完系统桌面抢回前台 | 设置里开启「作为桌面」，或在系统设置里把默认桌面设为小智桌面助手 |
| 音乐/摄像头功能异常 | 设置 → 权限与系统，逐项授予存储、辅助功能、设备管理员、修改系统设置 |
| `INSTALL_FAILED_UPDATE_INCOMPATIBLE: signatures do not match` | 换电脑后新生成的 debug keystore 与手机上旧包签名不一致。要么把原机器的 `~/.android/debug.keystore` 拷过来，要么 `adb uninstall com.zyyme.workdayalarmclock` 后重装（**会丢设置与小智激活**）。检查残留：`adb shell "pm list packages -u \| grep zyyme"` |
| `Failed to install build-tools;30.0.3` | 再装一份 `build-tools/30.0.3`（AGP 会用到），见第 2.1 节 |
| `git fetch` 报 `Connection was reset` | GitHub 直连偶发失败，重试 1~2 次即可；`git rev-parse HEAD` 与 `git rev-parse origin/main` 对比可确认是否同步 |
