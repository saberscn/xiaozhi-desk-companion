package com.zyyme.workdayalarmclock.xiaozhi

import android.os.SystemClock
import com.zyyme.workdayalarmclock.womic.WomicMicServer

/**
 * 小智（待机唤醒 / 对话）与环境声音监听、WO Mic、摄像头 `/aac` 之间的麦克风仲裁。
 *
 * 冲突处理策略（单麦克风设备）：
 * 1. 小智待机唤醒采集在跑时：环境监听直接复用同一路 PCM（AmbientSoundDetector），不再开第二个 AudioRecord。
 * 2. 小智会话中：会话优先，`xiaozhiActive` 保持亮屏，环境监听不参与运算。
 * 3. 小智马上要开麦（待机或会话）前：通过 [notifyXiaozhiMicWillStart] 同步停止环境监听独立采集，把麦克风让出来。
 * 4. 摄像头 `/aac` 借用麦克风或 WO Mic 兜底采集运行时：环境监听独立采集不启动。
 * 5. 以上占用结束后：由 ScreenWakeEngine 在后续 tick 自动恢复环境监听（复用待机采集或重开独立采集）。
 */
object XiaozhiBridge {

    interface Listener {
        fun onXiaozhiMicWillStart()
    }

    @Volatile
    private var listener: Listener? = null

    fun registerListener(listener: Listener?) {
        this.listener = listener
    }

    /** 小智正在使用麦克风（待机唤醒监听或对话会话） */
    fun isXiaozhiUsingMic(): Boolean =
        XiaozhiAssistant.isIdleListeningActive() || XiaozhiAssistant.isSessionActive()

    /** 外部模块占用麦克风（/aac 借用、WO Mic 兜底采集） */
    fun isExternalMicInUse(): Boolean =
        XiaozhiAssistant.isMicLentForAac() || WomicMicServer.isFallbackMicActive()

    /** 环境监听是否可以启动独立 AudioRecord */
    fun canStartAmbientCapture(): Boolean =
        SystemClock.elapsedRealtime() >= micGuardUntilMs &&
                !isXiaozhiUsingMic() && !isExternalMicInUse()

    /**
     * 小智从"准备开麦"到 `isIdleListeningActive` 变 true 之间有一段窗口，
     * 这期间 ScreenWakeEngine 的 tick 可能反过来把环境监听拉起来，第二个 AudioRecord 一开，
     * 小智那一路就永远 read=0（实测飞利浦电视上会直接卡死在空读）。
     * 用一个短时间的占位锁把这段窗口封住。
     */
    @Volatile
    private var micGuardUntilMs = 0L

    /** 小智准备打开 AudioRecord 前调用：同步让环境监听独立采集让出麦克风 */
    fun notifyXiaozhiMicWillStart() {
        micGuardUntilMs = SystemClock.elapsedRealtime() + MIC_START_GUARD_MS
        try {
            listener?.onXiaozhiMicWillStart()
        } catch (_: Throwable) {
        }
    }

    /** 小智开麦结束（成功或失败）后立刻解除占位，不用等自然过期 */
    fun notifyXiaozhiMicStarted() {
        micGuardUntilMs = 0L
    }

    /** 占位窗口：够覆盖 AudioRecord 构造 + startRecording，失败时也会被 [notifyXiaozhiMicStarted] 提前解开 */
    private const val MIC_START_GUARD_MS = 3_000L
}
