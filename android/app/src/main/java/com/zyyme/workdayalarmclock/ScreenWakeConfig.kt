package com.zyyme.workdayalarmclock

import android.content.Context
import com.zyyme.workdayalarmclock.clockface.ClockFaceStyle
import java.util.Locale

/** 一段每天的时间范围，单位：当天 0 点起的分钟数。start == end 视为无效/不启用 */
data class TimeRange(val startMinuteOfDay: Int, val endMinuteOfDay: Int) {

    /** 是否落在该时间段内；支持跨零点（如 23:00-06:00） */
    fun contains(minuteOfDay: Int): Boolean {
        if (startMinuteOfDay == endMinuteOfDay) return false
        return if (startMinuteOfDay < endMinuteOfDay) {
            minuteOfDay >= startMinuteOfDay && minuteOfDay < endMinuteOfDay
        } else {
            minuteOfDay >= startMinuteOfDay || minuteOfDay < endMinuteOfDay
        }
    }

    fun format(): String = String.format(
        Locale.US,
        "%02d:%02d-%02d:%02d",
        startMinuteOfDay / 60,
        startMinuteOfDay % 60,
        endMinuteOfDay / 60,
        endMinuteOfDay % 60
    )
}

/**
 * 屏幕与唤醒规则配置模型（阶段 1）。
 * 只负责本地配置的读取、校验、默认值，不包含状态机逻辑（阶段 2/3 使用）。
 */
data class ScreenWakeConfig(
    /** 每天固定长亮显示时钟的时段 */
    val alwaysOnRanges: List<TimeRange>,
    /** 夜间强制熄屏时段（优先级最高） */
    val nightOffRanges: List<TimeRange>,
    /** 环境监听连续静音超时（分钟），默认 30 */
    val silenceTimeoutMinutes: Int,
    /** 声音阈值（dBFS，越接近 0 越不灵敏；默认 -40） */
    val soundThresholdDb: Int,
    /** 声音唤醒亮屏亮度（0-255） */
    val wakeBrightness: Int,
    /** 长亮时钟亮度（0-255） */
    val clockBrightness: Int,
    /** 非长亮时段监听环境声音，有声音亮屏 */
    val enableMicMonitor: Boolean,
    /** 小智后台常驻（优先于时钟/声音规则） */
    val enableXiaozhiAlwaysOn: Boolean,
    /** 时钟样式（ClockFaceStyle.storageValue） */
    val clockStyle: String
)

/** 屏幕与唤醒配置的读写与解析 */
object ScreenWakeConfigStore {

    const val DEFAULT_SILENCE_TIMEOUT_MINUTES = 30
    const val DEFAULT_SOUND_THRESHOLD_DB = -40
    const val DEFAULT_WAKE_BRIGHTNESS = 200
    const val DEFAULT_CLOCK_BRIGHTNESS = 128
    const val DEFAULT_ENABLE_MIC_MONITOR = false
    const val DEFAULT_ENABLE_XIAOZHI_ALWAYS_ON = true
    const val DEFAULT_CLOCK_STYLE = "classic"

    const val SILENCE_TIMEOUT_MIN = 1
    const val SILENCE_TIMEOUT_MAX = 240
    const val SOUND_THRESHOLD_DB_MIN = -60
    const val SOUND_THRESHOLD_DB_MAX = 0
    const val BRIGHTNESS_MIN = 0
    const val BRIGHTNESS_MAX = 255

    /** 所有由本页面管理的键，用于“恢复默认”时统一清除 */
    val ALL_KEYS = listOf(
        MeSettings.KEY_ALWAYS_ON_RANGES,
        MeSettings.KEY_NIGHT_OFF_RANGES,
        MeSettings.KEY_SILENCE_TIMEOUT_MINUTES,
        MeSettings.KEY_SOUND_THRESHOLD_DB,
        MeSettings.KEY_WAKE_BRIGHTNESS,
        MeSettings.KEY_CLOCK_BRIGHTNESS,
        MeSettings.KEY_ENABLE_MIC_MONITOR,
        MeSettings.KEY_ENABLE_XIAOZHI_ALWAYS_ON,
        MeSettings.KEY_CLOCK_STYLE
    )

    fun load(context: Context): ScreenWakeConfig {
        val appContext = context.applicationContext
        return ScreenWakeConfig(
            alwaysOnRanges = parseRanges(
                MeSettings.getString(appContext, MeSettings.KEY_ALWAYS_ON_RANGES, "")
            ) ?: emptyList(),
            nightOffRanges = parseRanges(
                MeSettings.getString(appContext, MeSettings.KEY_NIGHT_OFF_RANGES, "")
            ) ?: emptyList(),
            silenceTimeoutMinutes = MeSettings.getInt(
                appContext,
                MeSettings.KEY_SILENCE_TIMEOUT_MINUTES,
                DEFAULT_SILENCE_TIMEOUT_MINUTES
            ).coerceIn(SILENCE_TIMEOUT_MIN, SILENCE_TIMEOUT_MAX),
            soundThresholdDb = MeSettings.getInt(
                appContext,
                MeSettings.KEY_SOUND_THRESHOLD_DB,
                DEFAULT_SOUND_THRESHOLD_DB
            ).coerceIn(SOUND_THRESHOLD_DB_MIN, SOUND_THRESHOLD_DB_MAX),
            wakeBrightness = MeSettings.getInt(
                appContext,
                MeSettings.KEY_WAKE_BRIGHTNESS,
                DEFAULT_WAKE_BRIGHTNESS
            ).coerceIn(BRIGHTNESS_MIN, BRIGHTNESS_MAX),
            clockBrightness = MeSettings.getInt(
                appContext,
                MeSettings.KEY_CLOCK_BRIGHTNESS,
                DEFAULT_CLOCK_BRIGHTNESS
            ).coerceIn(BRIGHTNESS_MIN, BRIGHTNESS_MAX),
            enableMicMonitor = MeSettings.isEnabled(
                appContext,
                MeSettings.KEY_ENABLE_MIC_MONITOR,
                DEFAULT_ENABLE_MIC_MONITOR
            ),
            enableXiaozhiAlwaysOn = MeSettings.isEnabled(
                appContext,
                MeSettings.KEY_ENABLE_XIAOZHI_ALWAYS_ON,
                DEFAULT_ENABLE_XIAOZHI_ALWAYS_ON
            ),
            clockStyle = ClockFaceStyle.read(appContext).storageValue
        )
    }

    /** 恢复默认：清除本页写入的所有配置键 */
    fun resetDefaults(context: Context) {
        val appContext = context.applicationContext
        ALL_KEYS.forEach { MeSettings.removeRaw(appContext, it) }
    }

    /**
     * 解析时间段文本，例如 "08:00-12:00,14:00-18:00"。
     * 支持 "," "，" ";" "；" 分隔，支持 HH:mm / HHmm / H:mm；空串返回空列表；
     * 任一段格式非法或起止相同返回 null。
     */
    fun parseRanges(raw: String): List<TimeRange>? {
        val text = raw.trim()
        if (text.isEmpty()) return emptyList()
        val result = ArrayList<TimeRange>()
        for (part in text.split(',', '，', ';', '；')) {
            val item = part.trim()
            if (item.isEmpty()) continue
            val bounds = item.split('-', '~', '～')
            if (bounds.size != 2) return null
            val start = parseClock(bounds[0].trim()) ?: return null
            val end = parseClock(bounds[1].trim()) ?: return null
            if (start == end) return null
            result.add(TimeRange(start, end))
        }
        return result
    }

    fun formatRanges(ranges: List<TimeRange>): String = ranges.joinToString(",") { it.format() }

    /** 校验时间段文本：合法返回 null，否则返回给用户看的错误提示 */
    fun validateRanges(raw: String): String? {
        return if (parseRanges(raw) == null) {
            "格式错误：请填写如 08:00-12:00,14:00-18:00，起止时间不能相同，留空表示不启用"
        } else {
            null
        }
    }

    /** 解析 HH:mm / HHmm / H:mm 为当天分钟数 */
    fun parseClock(text: String): Int? {
        val t = text.trim()
        val hour: Int
        val minute: Int
        if (t.contains(':')) {
            val parts = t.split(':')
            if (parts.size != 2) return null
            hour = parts[0].trim().toIntOrNull() ?: return null
            minute = parts[1].trim().toIntOrNull() ?: return null
        } else {
            val digits = t.filter { it.isDigit() }
            if (digits.length != 3 && digits.length != 4) return null
            if (digits.length == 3) {
                hour = digits.substring(0, 1).toIntOrNull() ?: return null
                minute = digits.substring(1, 3).toIntOrNull() ?: return null
            } else {
                hour = digits.substring(0, 2).toIntOrNull() ?: return null
                minute = digits.substring(2, 4).toIntOrNull() ?: return null
            }
        }
        if (hour !in 0..23 || minute !in 0..59) return null
        return hour * 60 + minute
    }
}
