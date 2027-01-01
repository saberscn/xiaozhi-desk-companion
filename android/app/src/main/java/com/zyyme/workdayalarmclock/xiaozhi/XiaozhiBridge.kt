package com.zyyme.workdayalarmclock.xiaozhi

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
        !isXiaozhiUsingMic() && !isExternalMicInUse()

    /** 小智准备打开 AudioRecord 前调用：同步让环境监听独立采集让出麦克风 */
    fun notifyXiaozhiMicWillStart() {
        try {
            listener?.onXiaozhiMicWillStart()
        } catch (_: Throwable) {
        }
    }
}
