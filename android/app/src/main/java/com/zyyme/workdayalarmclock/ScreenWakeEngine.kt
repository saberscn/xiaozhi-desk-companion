package com.zyyme.workdayalarmclock

import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import android.view.WindowManager
import com.zyyme.workdayalarmclock.xiaozhi.XiaozhiAssistant
import com.zyyme.workdayalarmclock.xiaozhi.XiaozhiBridge
import java.util.Calendar

/** 屏幕状态机状态，优先级从高到低：NIGHT_OFF > XIAOZHI_ACTIVE > ALWAYS_ON_CLOCK > SOUND_WAKE > SCREEN_OFF */
enum class ScreenWakeState {
    NIGHT_OFF,
    XIAOZHI_ACTIVE,
    ALWAYS_ON_CLOCK,
    SOUND_WAKE,
    SCREEN_OFF
}

/**
 * 屏幕与唤醒规则引擎（阶段 2）。
 * - 每秒评估一次状态机；只在状态变化时执行唤醒/熄屏/亮度动作。
 * - 环境监听阶段的采集由阶段 3 接入：检测到超过阈值的声音时调用 [notifySoundActivity] 刷新静音计时。
 * - 默认配置下（长亮/夜间时段为空、环境监听关闭）不会主动熄屏，保持原有系统/摄像头/环境光行为。
 */
class ScreenWakeEngine(
    context: Context,
    private val log: (String) -> Unit
) {
    private val appContext = context.applicationContext
    private val handler = Handler(Looper.getMainLooper())

    @Volatile
    private var running = false

    /** 最近一次检测到超过阈值声音的时刻（由 [notifySoundActivity] 更新） */
    @Volatile
    private var lastSoundAtMs = 0L

    /** 环境监听是否在真实采集（待机唤醒采集运行中），未采集时不做静音超时判断 */
    private var ambientMonitorActive = false

    /** 是否已经由环境声音唤醒过 */
    @Volatile
    private var soundWakeActive = false

    /** 本次静音周期是否已经执行过超时熄屏，避免反复锁屏 */
    private var silenceScreenLocked = false

    /** 上次评估时屏幕是否亮着，用于亮屏后重新开始静音计时 */
    private var wasInteractive = false

    /** 上一次夜间熄屏的锁屏时刻，做冷却避免与用户亮屏打架 */
    private var lastNightLockAtMs = 0L

    private var wakeLock: PowerManager.WakeLock? = null
    private var lastState: ScreenWakeState? = null
    private var lastBrightness = -1
    private var ambientFallback: AmbientSoundMonitor? = null
    private var fallbackRetryAtMs = 0L

    private val xiaozhiMicListener = object : XiaozhiBridge.Listener {
        override fun onXiaozhiMicWillStart() {
            pauseAmbientFallback()
        }
    }

    private val tick = object : Runnable {
        override fun run() {
            if (!running) return
            evaluate()
            handler.postDelayed(this, TICK_INTERVAL_MS)
        }
    }

    fun start() {
        if (running) return
        running = true
        XiaozhiBridge.registerListener(xiaozhiMicListener)
        handler.post(tick)
    }

    fun stop() {
        running = false
        handler.removeCallbacks(tick)
        XiaozhiBridge.registerListener(null)
        pauseAmbientFallback()
        releaseWakeLock()
        lastState = null
    }

    /** 小智即将开麦时同步停止独立环境采集，把麦克风让出来 */
    private fun pauseAmbientFallback() {
        val monitor = ambientFallback ?: return
        ambientFallback = null
        monitor.stop()
    }

    /** 设置变化或外部事件后立即重新评估 */
    fun refreshNow() {
        if (!running) return
        handler.removeCallbacks(tick)
        handler.post(tick)
    }

    /**
     * 阶段 3 环境监听在采集到超过阈值的声音时调用：刷新静音计时，使状态进入/保持 SOUND_WAKE。
     */
    fun notifySoundActivity() {
        lastSoundAtMs = System.currentTimeMillis()
        soundWakeActive = true
        silenceScreenLocked = false
        refreshNow()
    }

    /** 供调试/日志查询当前状态 */
    fun currentState(): ScreenWakeState? = lastState

    private fun evaluate() {
        val nowMs = System.currentTimeMillis()
        val config = ScreenWakeConfigStore.load(appContext)
        val minuteOfDay = currentMinuteOfDay(nowMs)

        val inNightOff = config.nightOffRanges.any { it.contains(minuteOfDay) }
        val inAlwaysOn = config.alwaysOnRanges.any { it.contains(minuteOfDay) }
        val xiaozhiActive = config.enableXiaozhiAlwaysOn && XiaozhiAssistant.isSessionActive()
        val interactive = isScreenInteractive()

        // 待机唤醒采集在跑就复用；没跑且无人占麦时，起独立低功耗采集兜底
        val idleListeningActive = XiaozhiAssistant.isIdleListeningActive()
        updateAmbientFallback(config, idleListeningActive, nowMs)
        val monitorRunning = config.enableMicMonitor &&
            (idleListeningActive || ambientFallback?.isRunning == true)
        if (!monitorRunning) {
            ambientMonitorActive = false
            soundWakeActive = false
            silenceScreenLocked = false
        } else if (!ambientMonitorActive) {
            // 监听刚开始（或从小智会话恢复）：从此刻重新开始静音计时
            ambientMonitorActive = true
            lastSoundAtMs = nowMs
            silenceScreenLocked = false
        }
        // 屏幕从灭变亮：从亮屏这一刻重新开始算静音时长
        if (interactive && !wasInteractive && ambientMonitorActive) {
            lastSoundAtMs = nowMs
            silenceScreenLocked = false
        }
        wasInteractive = interactive

        val silenceElapsed = ambientMonitorActive &&
            nowMs - lastSoundAtMs >= config.silenceTimeoutMinutes * 60_000L
        val soundWake = ambientMonitorActive && soundWakeActive && !silenceElapsed

        val state = when {
            inNightOff -> ScreenWakeState.NIGHT_OFF
            xiaozhiActive -> ScreenWakeState.XIAOZHI_ACTIVE
            inAlwaysOn -> ScreenWakeState.ALWAYS_ON_CLOCK
            soundWake -> ScreenWakeState.SOUND_WAKE
            else -> ScreenWakeState.SCREEN_OFF
        }

        // 监听中持续静音达到超时：结束声音唤醒周期；若最终是普通状态且屏幕亮着则锁屏一次
        if (silenceElapsed) {
            soundWakeActive = false
            if (state == ScreenWakeState.SCREEN_OFF && !silenceScreenLocked) {
                silenceScreenLocked = true
                if (interactive) {
                    lockScreen("静音超时熄屏")
                }
            }
        }

        // 夜间时段：即使上次已经处理过，如果屏幕被重新点亮也强制再次熄屏（2 秒冷却）
        if (state == ScreenWakeState.NIGHT_OFF) {
            if (isScreenInteractive() && nowMs - lastNightLockAtMs >= NIGHT_LOCK_COOLDOWN_MS) {
                lastNightLockAtMs = nowMs
                applyState(state, config, force = lastState == ScreenWakeState.NIGHT_OFF)
            }
        }

        if (state != lastState) {
            applyState(state, config, force = true)
        }
    }

    private fun applyState(state: ScreenWakeState, config: ScreenWakeConfig, force: Boolean) {
        val previous = lastState
        lastState = state
        if (force) {
            log("屏幕状态：${stateLabel(state)}")
        }
        when (state) {
            ScreenWakeState.NIGHT_OFF -> {
                releaseWakeLock()
                if (previous != ScreenWakeState.NIGHT_OFF || force) {
                    if (isScreenInteractive()) lockScreen("夜间熄屏")
                    else lastNightLockAtMs = System.currentTimeMillis()
                }
            }
            ScreenWakeState.XIAOZHI_ACTIVE -> {
                wakeScreenAndKeepOn()
                if (force || lastBrightness != config.wakeBrightness) {
                    applyBrightness(config.wakeBrightness)
                }
            }
            ScreenWakeState.ALWAYS_ON_CLOCK -> {
                wakeScreenAndKeepOn()
                if (previous != ScreenWakeState.ALWAYS_ON_CLOCK) {
                    bringClockToFrontIfNeeded()
                }
                if (force || lastBrightness != config.clockBrightness) {
                    applyBrightness(config.clockBrightness)
                }
            }
            ScreenWakeState.SOUND_WAKE -> {
                wakeScreenAndKeepOn()
                if (force || lastBrightness != config.wakeBrightness) {
                    applyBrightness(config.wakeBrightness)
                }
            }
            ScreenWakeState.SCREEN_OFF -> {
                releaseWakeLock()
            }
        }
    }

    /** 管理独立环境采集：需要监听、未复用待机采集、且麦克风空闲时才启动 */
    private fun updateAmbientFallback(config: ScreenWakeConfig, idleListeningActive: Boolean, nowMs: Long) {
        // 语音唤醒开着时不要再开独立环境采集：
        // 1) 唤醒采集本身已经把同一路 PCM 喂给 AmbientSoundDetector，功能不丢；
        // 2) 开机时环境采集会先抢到麦克风，等唤醒采集接手时有些 HAL（实测海思 AIAO）会
        //    一直 read=0 不供数，唤醒词就彻底失效了。
        val wakeWillCoverMic = MeSettings.isXiaozhiVoiceWake(appContext)
        val wanted = config.enableMicMonitor &&
            !wakeWillCoverMic &&
            !idleListeningActive &&
            XiaozhiBridge.canStartAmbientCapture()
        val current = ambientFallback
        if (wanted) {
            if (current?.isRunning == true) return
            if (nowMs < fallbackRetryAtMs) return
            val monitor = AmbientSoundMonitor(
                appContext,
                { _ -> notifySoundActivity() },
                log
            )
            if (monitor.start()) {
                ambientFallback = monitor
            } else {
                ambientFallback = null
                fallbackRetryAtMs = nowMs + FALLBACK_RETRY_MS
            }
        } else if (current != null) {
            current.stop()
            ambientFallback = null
        }
    }

    private fun stateLabel(state: ScreenWakeState): String = when (state) {
        ScreenWakeState.NIGHT_OFF -> "夜间熄屏"
        ScreenWakeState.XIAOZHI_ACTIVE -> "小智对话中"
        ScreenWakeState.ALWAYS_ON_CLOCK -> "长亮显示时钟"
        ScreenWakeState.SOUND_WAKE -> "声音唤醒亮屏"
        ScreenWakeState.SCREEN_OFF -> "熄屏（普通）"
    }

    private fun currentMinuteOfDay(nowMs: Long): Int {
        val cal = Calendar.getInstance().apply { timeInMillis = nowMs }
        return cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
    }

    private fun isScreenInteractive(): Boolean {
        val pm = appContext.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return false
        @Suppress("DEPRECATION")
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) pm.isInteractive else pm.isScreenOn
    }

    @Suppress("DEPRECATION")
    private fun wakeScreenAndKeepOn() {
        try {
            val pm = appContext.getSystemService(Context.POWER_SERVICE) as PowerManager ?: return
            if (wakeLock == null) {
                wakeLock = pm.newWakeLock(
                    PowerManager.SCREEN_BRIGHT_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP,
                    "workDayAlarmClock:ScreenWakeEngine"
                ).apply {
                    setReferenceCounted(false)
                }
            }
            if (wakeLock?.isHeld != true) {
                wakeLock?.acquire()
                log("规则引擎：保持屏幕常亮")
            }
        } catch (e: Exception) {
            log("规则引擎唤醒屏幕失败：${e.message}")
        }
    }

    private fun releaseWakeLock() {
        try {
            if (wakeLock?.isHeld == true) {
                wakeLock?.release()
            }
        } catch (_: Exception) {
        }
    }

    private fun lockScreen(reason: String) {
        releaseWakeLock()
        try {
            if (ClockActivity.me?.isKeepScreenOn == true) {
                ClockActivity.me?.isKeepScreenOn = false
            }
            if (DeskActivity.me?.isKeepScreenOn == true) {
                DeskActivity.me?.isKeepScreenOn = false
            }
            ClockActivity.me?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            DeskActivity.me?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            val dpm = appContext.getSystemService(Context.DEVICE_POLICY_SERVICE) as? DevicePolicyManager
            val admin = ComponentName(appContext, MeDeviceAdminReceiver::class.java)
            if (dpm != null && dpm.isAdminActive(admin)) {
                dpm.lockNow()
                log("规则引擎：$reason 已锁屏")
            } else {
                log("规则引擎：$reason 失败，未激活设备管理员熄屏权限")
            }
        } catch (e: Exception) {
            log("规则引擎锁屏失败：${e.message}")
        }
    }

    /** 长亮时段进入时，若当前没有时钟界面，把时钟拉到前台 */
    private fun bringClockToFrontIfNeeded() {
        val clockStarted = ClockActivity.me?.isActivityStarted == true ||
            DeskActivity.me?.isActivityStarted == true
        if (clockStarted) return
        try {
            val intent = MeSettings.createClockIntent(appContext).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            appContext.startActivity(intent)
        } catch (e: Exception) {
            log("规则引擎启动时钟失败：${e.message}")
        }
    }

    private fun applyBrightness(value: Int) {
        val brightness = value.coerceIn(0, 255)
        lastBrightness = brightness
        val ratio = brightness / 255f
        listOf(ClockActivity.me?.window, DeskActivity.me?.window, MainActivity.me?.window).forEach { window ->
            val w = window ?: return@forEach
            try {
                val lp = w.attributes
                lp.screenBrightness = ratio
                w.attributes = lp
            } catch (_: Exception) {
            }
        }
        try {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M || Settings.System.canWrite(appContext)) {
                Settings.System.putInt(
                    appContext.contentResolver,
                    Settings.System.SCREEN_BRIGHTNESS_MODE,
                    Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL
                )
                Settings.System.putInt(
                    appContext.contentResolver,
                    Settings.System.SCREEN_BRIGHTNESS,
                    brightness
                )
            }
        } catch (_: Exception) {
        }
    }

    companion object {
        private const val TICK_INTERVAL_MS = 1000L
        private const val NIGHT_LOCK_COOLDOWN_MS = 2000L
        private const val FALLBACK_RETRY_MS = 10_000L
    }
}
