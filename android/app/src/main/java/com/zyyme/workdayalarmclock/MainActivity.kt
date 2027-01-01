package com.zyyme.workdayalarmclock

import android.Manifest
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import android.util.Log
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.net.toUri
import com.zyyme.workdayalarmclock.applist.AppListActivity
import com.zyyme.workdayalarmclock.camera.AmbientBrightnessController
import com.zyyme.workdayalarmclock.clockface.ClockFaceStyle
import com.zyyme.workdayalarmclock.settings.SettingsActivity
import com.zyyme.workdayalarmclock.xiaozhi.XiaozhiAssistant
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.system.exitProcess

/**
 * 设备控制台（原启动日志页重构）：
 * - 只展示设备/服务状态与常用维护操作，不再作为开机首页
 * - 诊断日志默认折叠，仅保留最近 50 条；Shell 输入收进“开发者选项”
 */
class MainActivity : AppCompatActivity() {
    companion object {
        var print2LogViewHandler: Handler? = null
        var me: MainActivity? = null
        var startService = true
        private const val LOG_REFRESH_DELAY_MILLIS = 250L
        private const val STATUS_REFRESH_INTERVAL_MILLIS = 1000L
        private const val LOG_TAIL_LINES = 50
    }

    var isActivityVisible = false
    @Volatile var isActivityStarted = false

    private val mainHandler = Handler(Looper.getMainLooper())
    private val logRefreshPending = AtomicBoolean(false)
    private lateinit var tvLog: TextView
    private lateinit var tvStatusDevice: TextView
    private lateinit var tvStatusNetwork: TextView
    private lateinit var tvStatusBattery: TextView
    private lateinit var tvStatusXiaozhi: TextView
    private lateinit var tvStatusClock: TextView
    private lateinit var tvStatusMedia: TextView
    private lateinit var tvStatusVersion: TextView
    private lateinit var btnToggleLogs: TextView
    private lateinit var btnToggleDev: TextView
    private lateinit var devContainer: View
    private lateinit var shellInput: EditText
    private var logsVisible = false
    private var devVisible = false

    private val refreshLogView = Runnable {
        logRefreshPending.set(false)
        if (!isActivityVisible || !::tvLog.isInitialized || !logsVisible) return@Runnable
        val latestLog = synchronized(MeService.logBuilder) {
            MeService.logBuilder.toString()
        }
        val tail = latestLog.lines()
            .filter { it.isNotBlank() }
            .takeLast(LOG_TAIL_LINES)
            .joinToString("\n")
        val text = if (tail.isBlank()) "暂无日志" else tail
        if (tvLog.text.toString() != text) {
            tvLog.text = text
        }
    }

    private val statusRefreshRunnable = object : Runnable {
        override fun run() {
            if (!isActivityVisible) return
            updateStatus()
            mainHandler.postDelayed(this, STATUS_REFRESH_INTERVAL_MILLIS)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        me = this
        UnsafeHttps.install()
        MeSettings.ensureFlagsLoaded(this)

        // am start -n com.zyyme.workdayalarmclock/.MainActivity -d http://...
        val amUrl = intent?.dataString
        if (amUrl != null) {
            startService = false
            if (MeService.me == null) {
                startService(Intent(this, MeService::class.java))
            } else {
                print2LogView("服务已经在运行了")
            }
            print2LogView("收到外部播放链接 将不启动服务 放完自动退出\n$amUrl")
            Thread {
                while (MeService.me == null) {
                    print2LogView("等待服务启动...")
                    Thread.sleep(1000)
                }
                MeService.me!!.playUrl(amUrl, true)
            }.start()
        } else if (MeService.me == null) {
            startService(Intent(this, MeService::class.java))
        }

        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        bindViews()
        updateStatus()

        // 存储空间权限 Android 11（本地音乐播放需要）
        if (Build.VERSION.SDK_INT >= 30 && !Environment.isExternalStorageManager()) {
            Toast.makeText(this, "请允许权限\n用于本地音乐播放", Toast.LENGTH_LONG).show()
            try {
                startActivity(
                    Intent(
                        Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                        "package:$packageName".toUri()
                    )
                )
            } catch (_: Exception) {
            }
        } else if (Build.VERSION.SDK_INT < 30 &&
            ActivityCompat.checkSelfPermission(this, Manifest.permission.WRITE_EXTERNAL_STORAGE) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            ActivityCompat.requestPermissions(
                this,
                arrayOf(Manifest.permission.WRITE_EXTERNAL_STORAGE),
                101
            )
        }

        // 电池优化白名单：不关的话 Doze 会挂起后台网络、推迟闹钟
        if (savedInstanceState == null) {
            requestIgnoreBatteryOptimizationsIfNeeded()
        }

        // 有 su 时申请一次 root 授权（用于自动静默更新）
        if (MeSettings.zyymetip && MeUpdater.hasSuBinary()) {
            Thread {
                if (!MeUpdater.requestRootPermission()) {
                    runOnUiThread {
                        if (!isFinishing) {
                            Toast.makeText(
                                applicationContext,
                                "授予ROOT权限可以自动安装更新",
                                Toast.LENGTH_LONG
                            ).show()
                        }
                    }
                }
            }.start()
        }

        print2LogViewHandler = Handler(Looper.getMainLooper()) { msg ->
            print2LogView(msg.obj as String)
            true
        }
    }

    private fun bindViews() {
        tvStatusDevice = findViewById(R.id.tv_status_device)
        tvStatusNetwork = findViewById(R.id.tv_status_network)
        tvStatusBattery = findViewById(R.id.tv_status_battery)
        tvStatusXiaozhi = findViewById(R.id.tv_status_xiaozhi)
        tvStatusClock = findViewById(R.id.tv_status_clock)
        tvStatusMedia = findViewById(R.id.tv_status_media)
        tvStatusVersion = findViewById(R.id.tv_status_version)
        tvLog = findViewById(R.id.tv_log)
        btnToggleLogs = findViewById(R.id.btn_toggle_logs)
        btnToggleDev = findViewById(R.id.btn_toggle_dev)
        devContainer = findViewById(R.id.dev_container)
        shellInput = findViewById(R.id.shellInput)

        findViewById<View>(R.id.btn_refresh_status).setOnClickListener {
            updateStatus()
            if (logsVisible) {
                logRefreshPending.set(false)
                refreshLogView.run()
            }
        }
        findViewById<View>(R.id.btn_open_clock).setOnClickListener {
            openClockWithExtra(null)
        }
        findViewById<View>(R.id.btn_open_control_center).setOnClickListener {
            openClockWithExtra("openControlCenter" to true)
        }
        findViewById<View>(R.id.btn_open_calendar).setOnClickListener {
            startActivity(Intent(this, CalendarActivity::class.java))
        }
        findViewById<View>(R.id.btn_open_web).setOnClickListener {
            startActivity(Intent(this, WebActivity::class.java))
        }
        findViewById<View>(R.id.btn_open_settings).setOnClickListener {
            startActivity(Intent(this, SettingsActivity::class.java))
        }
        findViewById<View>(R.id.btn_open_applist).setOnClickListener {
            startActivity(Intent(this, AppListActivity::class.java))
        }
        findViewById<View>(R.id.btn_open_playlist).setOnClickListener {
            startActivity(Intent(this, PlayListActivity::class.java))
        }
        findViewById<View>(R.id.btn_restart_service).setOnClickListener {
            val service = MeService.me
            if (service == null) {
                Toast.makeText(this, "后台服务未在运行", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(this, "正在重启后台服务…", Toast.LENGTH_SHORT).show()
                service.restartApp()
            }
        }
        findViewById<View>(R.id.btn_stop_service).setOnClickListener {
            val service = MeService.me
            if (service == null) {
                Toast.makeText(this, "后台服务未在运行", Toast.LENGTH_SHORT).show()
            } else {
                service.cancelNextWakeOnDestroy = true
                service.cancelNextWakeAlarm()
                service.stopSelf()
                Toast.makeText(this, "后台服务已停止，麦克风已释放", Toast.LENGTH_SHORT).show()
            }
        }
        findViewById<View>(R.id.btn_check_update).setOnClickListener {
            MeUpdater.checkAndUpdate(this)
        }
        findViewById<View>(R.id.btn_exit).setOnClickListener {
            exitApp()
        }

        btnToggleLogs.setOnClickListener {
            logsVisible = !logsVisible
            tvLog.visibility = if (logsVisible) View.VISIBLE else View.GONE
            btnToggleLogs.text = if (logsVisible) "诊断日志（最近 50 条）  ▴" else "诊断日志（最近 50 条）  ▾"
            if (logsVisible) {
                logRefreshPending.set(false)
                refreshLogView.run()
            }
        }
        btnToggleDev.setOnClickListener {
            devVisible = !devVisible
            devContainer.visibility = if (devVisible) View.VISIBLE else View.GONE
            btnToggleDev.text = if (devVisible) "开发者选项  ▴" else "开发者选项  ▾"
        }

        shellInput.setOnEditorActionListener { _, actionId, keyEvent ->
            if (actionId == EditorInfo.IME_ACTION_DONE || actionId == EditorInfo.IME_ACTION_SEND ||
                actionId == EditorInfo.IME_NULL ||
                (keyEvent != null && keyEvent.action == KeyEvent.ACTION_DOWN &&
                        (keyEvent.keyCode == KeyEvent.KEYCODE_ENTER || keyEvent.keyCode == KeyEvent.KEYCODE_DPAD_CENTER))
            ) {
                shellOnEnter()
                true
            } else {
                Log.d("shellInputEditText", "actionId: $actionId keyEvent: $keyEvent")
                false
            }
        }
    }

    private fun openClockWithExtra(extra: Pair<String, Boolean>?) {
        val intent = MeSettings.createClockIntent(this).apply {
            putExtra("clockMode", true)
            if (extra != null) putExtra(extra.first, extra.second)
        }
        startActivity(intent)
    }

    fun shellOnEnter() {
        if (!::shellInput.isInitialized) return
        val cmd = shellInput.text.toString()
        shellInput.setText("")
        print2LogView("> $cmd")
        MeService.me?.send2Shell(cmd)
    }

    override fun onResume() {
        super.onResume()
        MeService.me?.restoreForeground()
        MeService.me?.requestNextWakeRefresh()
        AmbientBrightnessController.applyLatestTo(window)
        isActivityVisible = true
        updateStatus()
        mainHandler.removeCallbacks(statusRefreshRunnable)
        mainHandler.postDelayed(statusRefreshRunnable, STATUS_REFRESH_INTERVAL_MILLIS)
        show2LogView()
        MeUpdater.resumePendingInstall(this)
    }

    override fun onStart() {
        super.onStart()
        isActivityStarted = true
    }

    override fun onPause() {
        super.onPause()
        isActivityVisible = false
        mainHandler.removeCallbacks(statusRefreshRunnable)
        mainHandler.removeCallbacks(refreshLogView)
        logRefreshPending.set(false)
    }

    override fun onStop() {
        isActivityStarted = false
        super.onStop()
    }

    override fun onDestroy() {
        mainHandler.removeCallbacks(statusRefreshRunnable)
        mainHandler.removeCallbacks(refreshLogView)
        me = null
        super.onDestroy()
    }

    private fun updateStatus() {
        if (!::tvStatusDevice.isInitialized) return
        val svc = MeService.me
        tvStatusDevice.text = "设备：${Build.MANUFACTURER} ${Build.MODEL} · Android ${Build.VERSION.RELEASE}"
        val ip = svc?.getIp().orEmpty()
        tvStatusNetwork.text = if (ip.isBlank()) {
            "网络：未连接 · 无 IP"
        } else {
            "网络：IP $ip · 后台 ${MeService.consoleHostUrl()}"
        }
        val battery = svc?.batInfo?.takeIf { it.isNotBlank() } ?: "未知"
        tvStatusBattery.text = "电池：$battery"
        val xiaozhiOn = MeSettings.xiaozhiEnabled
        val sessionActive = XiaozhiAssistant.isSessionActive()
        tvStatusXiaozhi.text = when {
            !xiaozhiOn -> "小智 AI：未开启"
            sessionActive -> "小智 AI：已开启 · 对话中"
            MeSettings.isXiaozhiVoiceWake(this) -> "小智 AI：已开启 · 语音唤醒待机"
            else -> "小智 AI：已开启 · 待命中"
        }
        val style = ClockFaceStyle.read(this).label
        val clockMode = if (MeSettings.isEnabled(this, MeSettings.KEY_DESK_CLOCK)) "大屏时钟" else "小屏时钟"
        val dark = !MeSettings.isEnabled(this, MeSettings.KEY_WHITE)
        val screenOn = if (MeSettings.isEnabled(this, MeSettings.KEY_DESK_KEEP_SCREEN_ON)) "常亮" else "跟随系统"
        tvStatusClock.text = "时钟：$clockMode · 表盘 $style · ${if (dark) "暗色" else "亮色"} · 屏幕$screenOn"
        val playing = svc?.shouldShowPauseIcon() == true
        val echo = svc?.lastEcho?.takeIf { it.isNotBlank() }
        tvStatusMedia.text = when {
            echo == null -> "播放：未在播放"
            playing -> "播放：$echo"
            else -> "媒体：$echo"
        }
        tvStatusVersion.text = "版本：${appVersionName()} (${appVersionCode()})"
    }

    private fun appVersionName(): String = try {
        packageManager.getPackageInfo(packageName, 0).versionName ?: "-"
    } catch (_: Exception) {
        "-"
    }

    @Suppress("DEPRECATION")
    private fun appVersionCode(): Long = try {
        val info = packageManager.getPackageInfo(packageName, 0)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) info.longVersionCode
        else info.versionCode.toLong()
    } catch (_: Exception) {
        -1L
    }

    /**
     * 电池优化白名单：Doze 下系统会挂起后台网络、推迟闹钟，闹钟类应用要主动申请豁免。
     */
    private fun requestIgnoreBatteryOptimizationsIfNeeded() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return
        val powerManager = getSystemService(POWER_SERVICE) as? PowerManager ?: return
        if (powerManager.isIgnoringBatteryOptimizations(packageName)) return
        if (isFinishing) return
        AlertDialog.Builder(this)
            .setTitle("允许后台运行")
            .setMessage("系统在息屏后会限制网络并推迟闹钟唤醒，将本应用加入电池优化白名单，闹钟和局域网访问才稳定。")
            .setPositiveButton("去设置") { _, _ ->
                try {
                    startActivity(
                        Intent(
                            Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                            "package:$packageName".toUri()
                        )
                    )
                } catch (_: Exception) {
                    try {
                        startActivity(
                            Intent(
                                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                "package:$packageName".toUri()
                            )
                        )
                    } catch (_: Exception) {
                        Toast.makeText(this, "打开电池优化设置失败", Toast.LENGTH_LONG).show()
                    }
                }
            }
            .setNegativeButton("暂不", null)
            .show()
    }

    private fun exitApp() {
        Toast.makeText(this, "${getString(R.string.app_name)} 服务已停止", Toast.LENGTH_SHORT).show()
        MeService.me?.let {
            it.cancelNextWakeOnDestroy = true
            it.cancelNextWakeAlarm()
            it.stopSelf()
        }
        finish()
        exitProcess(0)
    }

    /** 兼容旧调用：日志写入 MeService 的日志缓存，控制台按需刷新 */
    fun print2LogView(s: String) {
        MeService.me?.print2LogView(s)
    }

    fun show2LogView() {
        if (isActivityVisible && !logsVisible) {
            updateStatus()
            return
        }
        if (isActivityVisible && logRefreshPending.compareAndSet(false, true)) {
            mainHandler.postDelayed(refreshLogView, LOG_REFRESH_DELAY_MILLIS)
        }
    }

    /** 控制台不再显示媒体按钮，保留方法供服务回调 */
    fun updatePlaybackButton(showPause: Boolean) = Unit
}
