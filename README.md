# 小智桌面助手

个人自用的**桌面时钟 / 语音助手终端**：一套 Go 服务端 + 一个 Android 壳，摆在家里常亮当表用，尽量用语音而不是触摸操作。

主要跑在手机、平板、小智音箱（如红米 X08E）和电视/电视盒子上。

## 现在能做什么

- **全屏时钟**：启动直达时钟页，暗色优先（深蓝近黑 + 青色强调），支持经典 / 灵动数字 / 翻页 / 矢量多种表盘
- **底部控制中心**：上滑、点击底部提示或按 MENU 键打开；含媒体卡片、四个快捷开关（小智对话 / 屏幕常亮 / 夜间主题 / 计时器）与快捷入口
- **表盘与日历**：月历（今日高亮）、闹钟列表、每日/仅一次两种新建方式、倒计时、切换表盘
- **小智语音**：语音唤醒 + 语音控制应用内页面与设置，也能操作部分系统动作
- **音乐**：支持网易云音乐 / QQ 音乐 / 酷狗音乐三个来源，歌单播放、上一首/下一首、闹钟歌单与默认歌单
- **Web 后台**：局域网浏览器打开 `http://设备IP:8080` 管理闹钟、歌单、均衡器、小智等
- **附加能力**：WebDAV 网盘、IP 摄像头、通知转发、局域网群控

## 构建

工具链与完整步骤见 [`docs/agent/HOME_SETUP.md`](docs/agent/HOME_SETUP.md)，最小命令：

```powershell
$env:JAVA_HOME="D:\Development\Java\jdk-11"
$env:ANDROID_HOME="$env:LOCALAPPDATA\Android\Sdk"
$env:ANDROID_SDK_ROOT=$env:ANDROID_HOME
& "D:\Development\gradle-7.2\bin\gradle.bat" assembleFullDebug --no-daemon --console=plain
```

产物：`android/app/release/app-full-debug.apk`。

只改 Kotlin / 资源时直接出包即可；**改 Go 层需要重新交叉编译 `android/app/libs/*/libWorkdayAlarmClock.so`**（命令见 `docs/agent/PROJECT_STATE.md`）。

## 目录

| 目录 | 说明 |
| --- | --- |
| `workdayAlarmClock.go` | 服务入口、配置加载、更新检查 |
| `router/` | HTTP 路由、Web 后台静态页 |
| `player/` | 播放器与队列 |
| `music/` | 三个音乐平台的取数与播放地址解析 |
| `conf/` | 配置结构与默认值 |
| `command/` | 语音/文本指令解析 |
| `android/` | Android 壳（时钟、控制中心、设置、小智） |
| `docs/agent/` | 项目交接文档（状态、决策、待办、上手指南） |

## 许可

本项目基于 `workdayAlarmClock` 二次开发，遵循其原许可证，仅供个人学习、研究与自用，禁止商业用途。原始许可证见 [LICENSE](LICENSE)。
