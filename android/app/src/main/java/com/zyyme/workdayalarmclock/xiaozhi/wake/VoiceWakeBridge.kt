package com.zyyme.workdayalarmclock.xiaozhi.wake

import android.content.Context
import android.os.Build
import com.zyyme.workdayalarmclock.voicewake.WakeWordEngine
import com.zyyme.workdayalarmclock.wake.AudioDenoiseHost
import com.zyyme.workdayalarmclock.wake.WakeWordHost

/**
 * 语音唤醒/上行降噪桥接。
 *
 * 唤醒引擎（sherpa-onnx + KWS 模型 + GTCRN 降噪模型）已内置在主程序内：
 * - 源码在 app/src/main/java/com/zyyme/workdayalarmclock/voicewake/ 与 com/k2fsa/sherpa/onnx/
 * - 模型在 app/src/main/assets/（kws/ 与 gtcrn_simple.onnx）
 * - so 在 app/libs/{arm64-v8a,armeabi-v7a,x86}/（libsherpa-onnx-*.so、libonnxruntime.so）
 * 不再需要通过 DexClassLoader 加载外部语音唤醒插件 APK。
 */
object VoiceWakeBridge {

    @Volatile
    private var engine: WakeWordHost? = null

    @Volatile
    private var lastError: String? = null

    /** 内置引擎要求 Android 5.0+（与原生 so 的构建目标一致） */
    fun isPluginInstalled(@Suppress("UNUSED_PARAMETER") context: Context): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP

    /**
     * 启动监听。失败返回 false，原因可从 [lastError] 取。
     * 已经加载过就直接复用，只更新关键词和阈值。
     */
    fun start(
        context: Context,
        keywords: String,
        threshold: Float,
        onDetected: (String) -> Unit,
        onFailure: (String) -> Unit
    ): Boolean {
        lastError = null
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.LOLLIPOP) {
            lastError = "系统版本过低，不支持语音唤醒"
            return false
        }
        val appContext = context.applicationContext
        val listener = object : WakeWordHost.Listener {
            override fun onWake(keyword: String) {
                onDetected(keyword)
            }

            override fun onError(message: String) {
                onFailure(message)
            }
        }
        val existing = engine
        if (existing != null) {
            // 已经加载过就直接复用；关键词/阈值改过的话调用方会先 release()
            existing.start()
            return true
        }
        return try {
            val created = WakeWordEngine()
            created.init(appContext.assets, keywords, threshold, listener)
            created.start()
            engine = created
            true
        } catch (e: Throwable) {
            lastError = e.message ?: e.javaClass.simpleName
            false
        }
    }

    /** 宿主采集线程每 20ms 调一次，内部只做入队，不会阻塞 */
    fun acceptPcm(samples: ShortArray, length: Int) {
        engine?.acceptPcm(samples, length)
    }

    // ---------------------------------------------------------------- AI 降噪

    /**
     * 降噪实例。**和唤醒那个分开 new**：[release] 会把唤醒实例的原生对象放掉，
     * 共用一份的话关掉语音唤醒就会顺手把降噪会话也带走。
     */
    @Volatile
    private var denoise: AudioDenoiseHost? = null

    /**
     * 加载降噪能力并预热模型。系统版本过低、模型加载失败都返回 false，
     * 原因从 [errorMessage] 取。可以反复调，成功后直接复用。
     *
     * 调用方是控制面线程：建 ONNX session 要几百毫秒，绝不能放在采集或编码线程上。
     */
    fun prepareDenoise(context: Context): Boolean {
        if (denoise != null) return true
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.LOLLIPOP) {
            lastError = "系统版本过低，不支持 AI 降噪"
            return false
        }
        val appContext = context.applicationContext
        return try {
            // 只 new 不 init：这个实例不跑唤醒，只用来降噪
            val host: AudioDenoiseHost = WakeWordEngine()
            if (!host.prepareDenoise(appContext.assets)) {
                lastError = "AI 降噪模型加载失败"
                return false
            }
            denoise = host
            true
        } catch (e: Throwable) {
            lastError = e.message ?: e.javaClass.simpleName
            false
        }
    }

    /**
     * 同步降噪一段 16kHz PCM，[input] 与 [output] 必须等长（引擎内部已经垫好固定延迟）。
     *
     * 只在宿主编码线程上串行调用。降噪器不可用（已释放 / 跑挂了）返回 false，
     * 调用方按原始数据发就行。
     */
    fun denoise(input: ShortArray, output: ShortArray, length: Int): Boolean {
        val host = denoise ?: return false
        return try {
            host.processDenoise(input, output, length)
            true
        } catch (e: Throwable) {
            lastError = e.message ?: e.javaClass.simpleName
            denoise = null
            false
        }
    }

    fun isDenoiseReady(): Boolean = denoise != null

    /** 释放降噪会话。必须先确认没有会话在跑，否则会踩到编码线程正在用的原生对象 */
    fun releaseDenoise() {
        val host = denoise ?: return
        denoise = null
        try {
            host.releaseDenoise()
        } catch (ignored: Throwable) {
        }
    }

    fun stop() {
        try {
            engine?.stop()
        } catch (ignored: Throwable) {
        }
    }

    fun release() {
        try {
            engine?.release()
        } catch (ignored: Throwable) {
        }
        engine = null
    }

    fun errorMessage(): String? = lastError
}
