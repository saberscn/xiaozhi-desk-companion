package com.zyyme.workdayalarmclock.xiaozhi

import android.content.Context
import android.os.SystemClock
import com.zyyme.workdayalarmclock.MeSettings
import com.zyyme.workdayalarmclock.ScreenWakeConfigStore

/**
 * 环境声音检测（阶段 3）。
 * 附在待机唤醒的 16kHz PCM 采集上做低开销 RMS 计算，不额外开 AudioRecord，避免与小智唤醒抢麦克风。
 * 每 1 秒刷新一次开关/阈值配置；超过阈值且距上次通知超过 500ms 时返回 true。
 */
class AmbientSoundDetector(private val context: Context) {

    private var lastConfigCheckMs = 0L
    private var enabled = false
    private var thresholdDb = ScreenWakeConfigStore.DEFAULT_SOUND_THRESHOLD_DB
    private var lastNotifiedAtMs = 0L

    @Volatile
    var lastLevelDb: Double = SILENCE_DB
        private set

    /** 在采集线程调用；返回 true 表示本次采样超过阈值且应通知宿主刷新静音超时 */
    fun shouldNotify(samples: ShortArray, length: Int, nowMs: Long = SystemClock.elapsedRealtime()): Boolean {
        val count = length.coerceAtMost(samples.size)
        if (count <= 0) return false
        val db = rmsDb(samples, count)
        lastLevelDb = db
        if (nowMs - lastConfigCheckMs >= CONFIG_REFRESH_MS) {
            lastConfigCheckMs = nowMs
            enabled = MeSettings.isEnabled(
                context,
                MeSettings.KEY_ENABLE_MIC_MONITOR,
                ScreenWakeConfigStore.DEFAULT_ENABLE_MIC_MONITOR
            )
            thresholdDb = MeSettings.getInt(
                context,
                MeSettings.KEY_SOUND_THRESHOLD_DB,
                ScreenWakeConfigStore.DEFAULT_SOUND_THRESHOLD_DB
            )
        }
        if (!enabled) return false
        if (db < thresholdDb) return false
        if (nowMs - lastNotifiedAtMs < NOTIFY_INTERVAL_MS) return false
        lastNotifiedAtMs = nowMs
        return true
    }

    companion object {
        private const val CONFIG_REFRESH_MS = 1000L
        private const val NOTIFY_INTERVAL_MS = 500L
        const val SILENCE_DB = -120.0

        /** 16-bit PCM 的 RMS 转 dBFS（满幅 0 dBFS，静音 -120 dBFS） */
        fun rmsDb(samples: ShortArray, length: Int): Double {
            if (length <= 0) return SILENCE_DB
            var sum = 0.0
            for (i in 0 until length) {
                val v = samples[i].toDouble()
                sum += v * v
            }
            val rms = kotlin.math.sqrt(sum / length)
            if (rms <= 1e-6) return SILENCE_DB
            return 20.0 * kotlin.math.log10(rms / 32768.0)
        }
    }
}
