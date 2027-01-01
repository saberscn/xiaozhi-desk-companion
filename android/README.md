# 小智桌面助手 · 安卓端

这是「小智桌面助手」的 Android 壳，负责全屏时钟、底部控制中心、设置中心、表盘与日历，以及把小智语音和 Web 后台接进来。

服务端逻辑在仓库根目录的 Go 代码里，以 `android/app/libs/*/libWorkdayAlarmClock.so` 的形式内置，不需要另外安装服务。

## 构建

```powershell
$env:JAVA_HOME="D:\Development\Java\jdk-11"
$env:ANDROID_HOME="$env:LOCALAPPDATA\Android\Sdk"
$env:ANDROID_SDK_ROOT=$env:ANDROID_HOME
cd android
& "D:\Development\gradle-7.2\bin\gradle.bat" assembleFullDebug --no-daemon --console=plain
```

产物：`android/app/release/app-full-debug.apk`。

## 装好之后

1. 启动直达全屏时钟；时钟页**上滑**、**点击底部提示**或按 **MENU 键**打开控制中心。
2. 控制中心里可切换表盘、夜间主题、屏幕常亮，也能进「表盘与日历」「设置中心」「设备控制台」。
3. 「设置中心」里授予需要的权限：存储（本地音乐）、辅助功能（语音操作界面）、电池优化白名单（防杀后台）。
4. 想让设备开机就是时钟，把它设为桌面（启动器）。
5. Web 后台：设备与电脑同一局域网，浏览器打开 `http://设备IP:8080`。

## 小智语音

1. 设置中心 → 小智与语音 → 小智AI → 打开「启用小智AI」。
2. 点「激活状态」拿到 6 位激活码，到 xiaozhi.me 添加设备并绑定。
3. 激活后可直接说：「打开设置」「打开控制中心」「打开日历」「把表盘换成翻页」「屏幕常亮」「播放新闻」等。

## 常见问题

- **被系统杀后台**：把应用加入电池优化白名单，并在系统设置里允许自启动。
- **辅助功能提示“受限制的设置”**：在系统设置的「应用」里找到本应用，右上角菜单选「允许受限制的设置」。
- **音乐放不出来**：先在「我的歌单」里选好音乐来源并登录（或直接用歌单 ID），再确认存储权限已授予。
- **换电脑后装不上**：调试签名不一致，需要共用同一个 `debug.keystore`，或卸载旧版后重装（会丢设置）。
