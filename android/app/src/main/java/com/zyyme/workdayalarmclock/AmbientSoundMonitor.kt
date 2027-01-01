package com.zyyme.workdayalarmclock

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Process
import com.zyyme.workdayalarmclock.xiaozhi.AmbientSoundDetector

/**
 * 独立的环境声音采集（阶段 3 兜底）。
 * 仅在「语音唤醒待机监听」没有运行时使用（例如用户关闭了语音唤醒），16kHz/单声道/PCM16 低功耗采样；
 * 待机唤醒、对话会话、/aac 借用或 WO Mic 兜底采集运行时由 ScreenWakeEngine 负责停止，避免抢麦。
 */
class AmbientSoundMonitor(
    private val context: Context,
    private val onSoundAboveThreshold: (Double) -> Unit,
    private val log: (String) -> Unit
) {
    @Volatile
    private var running = false

    private var thread: Thread? = null
    private var record: AudioRecord? = null

    val isRunning: Boolean get() = running

    @SuppressLint("MissingPermission")
    fun start(): Boolean {
        if (running) return true
        return try {
            val minBuffer = AudioRecord.getMinBufferSize(SAMPLE_RATE, CHANNEL_CONFIG, ENCODING)
            if (minBuffer <= 0) {
                log("环境监听：设备不支持 16k 录音（minBuffer=$minBuffer）")
                return false
            }
            val bufferSize = maxOf(minBuffer, FRAME_SAMPLES * 2 * 4)
            val rec = AudioRecord(
                MediaRecorder.AudioSource.MIC,
                SAMPLE_RATE,
                CHANNEL_CONFIG,
                ENCODING,
                bufferSize
            )
            if (rec.state != AudioRecord.STATE_INITIALIZED) {
                rec.release()
                log("环境监听：独立采集初始化失败")
                return false
            }
            rec.startRecording()
            if (rec.recordingState != AudioRecord.RECORDSTATE_RECORDING) {
                rec.release()
                log("环境监听：独立采集无法开始录音")
                return false
            }
            record = rec
            running = true
            val worker = Thread({ loop(rec) }, "ambient-sound-monitor").apply {
                isDaemon = true
                start()
            }
            thread = worker
            log("环境监听：启动独立采集")
            true
        } catch (e: Exception) {
            log("环境监听：启动独立采集失败：${e.message}")
            false
        }
    }

    private fun loop(rec: AudioRecord) {
        try {
            Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND)
        } catch (_: Throwable) {
        }
        val buffer = ShortArray(FRAME_SAMPLES)
        val detector = AmbientSoundDetector(context)
        while (running) {
            val count = try {
                rec.read(buffer, 0, buffer.size)
            } catch (e: Exception) {
                if (running) log("环境监听：采集读取异常：${e.message}")
                break
            }
            if (count <= 0) {
                if (count < 0) break
                continue
            }
            if (detector.shouldNotify(buffer, count)) {
                try {
                    onSoundAboveThreshold(detector.lastLevelDb)
                } catch (_: Throwable) {
                }
            }
        }
        if (running) {
            running = false
            log("环境监听：独立采集线程退出")
        }
    }

    fun stop() {
        if (!running && record == null) return
        running = false
        val rec = record
        record = null
        try {
            if (rec?.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                rec.stop()
            }
        } catch (_: Exception) {
        }
        try {
            rec?.release()
        } catch (_: Exception) {
        }
        thread = null
        log("环境监听：停止独立采集")
    }

    companion object {
        private const val SAMPLE_RATE = 16000
        private const val FRAME_SAMPLES = 320 // 20ms
        private const val CHANNEL_CONFIG = AudioFormat.CHANNEL_IN_MONO
        private const val ENCODING = AudioFormat.ENCODING_PCM_16BIT
    }
}
