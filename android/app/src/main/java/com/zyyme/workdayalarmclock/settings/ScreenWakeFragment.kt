package com.zyyme.workdayalarmclock.settings

import android.app.AlertDialog
import android.app.TimePickerDialog
import android.content.DialogInterface
import android.os.Bundle
import androidx.preference.ListPreference
import androidx.preference.Preference
import androidx.preference.SeekBarPreference
import androidx.preference.SwitchPreferenceCompat
import com.zyyme.workdayalarmclock.MeService
import com.zyyme.workdayalarmclock.MeSettings
import com.zyyme.workdayalarmclock.R
import com.zyyme.workdayalarmclock.ScreenWakeConfigStore
import com.zyyme.workdayalarmclock.TimeRange
import com.zyyme.workdayalarmclock.clockface.ClockFaceStyle
import java.util.Calendar
import java.util.Locale

/**
 * “屏幕与唤醒”设置页。
 * 负责本地规则的配置读写：长亮/夜间时段（时间选择器）、静音超时、声音阈值、亮度、时钟样式。
 * 状态机由 ScreenWakeEngine 每秒读取 ScreenWakeConfigStore，本页不接管现有“小智AI”设置。
 */
class ScreenWakeFragment : SettingsBaseFragment() {

    private lateinit var alwaysOnPref: Preference
    private lateinit var nightOffPref: Preference
    private lateinit var silenceTimeoutPref: SeekBarPreference
    private lateinit var soundThresholdPref: SeekBarPreference
    private lateinit var wakeBrightnessPref: SeekBarPreference
    private lateinit var clockBrightnessPref: SeekBarPreference
    private lateinit var micMonitorPref: SwitchPreferenceCompat
    private lateinit var xiaozhiAlwaysOnPref: SwitchPreferenceCompat
    private lateinit var clockStylePref: ListPreference

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        setupDataStore()
        setPreferencesFromResource(R.xml.settings_screen_wake, rootKey)

        micMonitorPref = findPreference(MeSettings.KEY_ENABLE_MIC_MONITOR)!!
        bindTwoState(micMonitorPref) { checked ->
            MeSettings.setEnabled(appContext, MeSettings.KEY_ENABLE_MIC_MONITOR, checked)
            true
        }

        xiaozhiAlwaysOnPref = findPreference(MeSettings.KEY_ENABLE_XIAOZHI_ALWAYS_ON)!!
        bindTwoState(xiaozhiAlwaysOnPref) { checked ->
            MeSettings.setEnabled(appContext, MeSettings.KEY_ENABLE_XIAOZHI_ALWAYS_ON, checked)
            true
        }

        alwaysOnPref = findPreference("always_on_ranges_entry")!!
        alwaysOnPref.setOnPreferenceClickListener {
            showRangePicker(MeSettings.KEY_ALWAYS_ON_RANGES, "长亮显示时钟时段")
            true
        }
        nightOffPref = findPreference("night_off_ranges_entry")!!
        nightOffPref.setOnPreferenceClickListener {
            showRangePicker(MeSettings.KEY_NIGHT_OFF_RANGES, "夜间强制熄屏时段")
            true
        }

        silenceTimeoutPref = findPreference(MeSettings.KEY_SILENCE_TIMEOUT_MINUTES)!!
        soundThresholdPref = findPreference(MeSettings.KEY_SOUND_THRESHOLD_DB)!!
        wakeBrightnessPref = findPreference(MeSettings.KEY_WAKE_BRIGHTNESS)!!
        clockBrightnessPref = findPreference(MeSettings.KEY_CLOCK_BRIGHTNESS)!!

        clockStylePref = findPreference(MeSettings.KEY_CLOCK_STYLE)!!
        clockStylePref.onPreferenceChangeListener = Preference.OnPreferenceChangeListener { _, newValue ->
            val value = newValue as String
            MeSettings.setString(appContext, MeSettings.KEY_CLOCK_STYLE, value)
            clockStylePref.value = value
            updateClockStyleSummary(value)
            false
        }

        findPreference<Preference>("screen_wake_reset")?.setOnPreferenceClickListener {
            confirmResetDefaults()
            true
        }
    }

    override fun onResume() {
        super.onResume()
        (activity as? SettingsActivity)?.setSettingsTitle("屏幕与唤醒")
        refreshUi()
    }

    private fun refreshUi() {
        micMonitorPref.isChecked = MeSettings.isEnabled(
            appContext,
            MeSettings.KEY_ENABLE_MIC_MONITOR,
            ScreenWakeConfigStore.DEFAULT_ENABLE_MIC_MONITOR
        )
        xiaozhiAlwaysOnPref.isChecked = MeSettings.isEnabled(
            appContext,
            MeSettings.KEY_ENABLE_XIAOZHI_ALWAYS_ON,
            ScreenWakeConfigStore.DEFAULT_ENABLE_XIAOZHI_ALWAYS_ON
        )

        alwaysOnPref.summary = summarizeRanges(MeSettings.getString(appContext, MeSettings.KEY_ALWAYS_ON_RANGES, ""))
        nightOffPref.summary = summarizeRanges(MeSettings.getString(appContext, MeSettings.KEY_NIGHT_OFF_RANGES, ""))

        silenceTimeoutPref.value = MeSettings.getInt(
            appContext,
            MeSettings.KEY_SILENCE_TIMEOUT_MINUTES,
            ScreenWakeConfigStore.DEFAULT_SILENCE_TIMEOUT_MINUTES
        )
        soundThresholdPref.value = MeSettings.getInt(
            appContext,
            MeSettings.KEY_SOUND_THRESHOLD_DB,
            ScreenWakeConfigStore.DEFAULT_SOUND_THRESHOLD_DB
        )
        wakeBrightnessPref.value = MeSettings.getInt(
            appContext,
            MeSettings.KEY_WAKE_BRIGHTNESS,
            ScreenWakeConfigStore.DEFAULT_WAKE_BRIGHTNESS
        )
        clockBrightnessPref.value = MeSettings.getInt(
            appContext,
            MeSettings.KEY_CLOCK_BRIGHTNESS,
            ScreenWakeConfigStore.DEFAULT_CLOCK_BRIGHTNESS
        )

        val style = ClockFaceStyle.read(appContext).storageValue
        clockStylePref.value = style
        updateClockStyleSummary(style)
    }

    /** 点击时段项：先选开始时间，再选结束时间；开始时间对话框可“清除”整个时段 */
    private fun showRangePicker(key: String, title: String) {
        val ranges = ScreenWakeConfigStore.parseRanges(MeSettings.getString(appContext, key, "")).orEmpty()
        val first = ranges.firstOrNull()
        val now = Calendar.getInstance()
        val startHour = first?.startMinuteOfDay?.div(60) ?: now.get(Calendar.HOUR_OF_DAY)
        val startMinute = first?.startMinuteOfDay?.rem(60) ?: now.get(Calendar.MINUTE)
        val startPicker = TimePickerDialog(
            requireContext(),
            { _, hour, minute ->
                pickEndTime(key, title, hour * 60 + minute, first?.endMinuteOfDay)
            },
            startHour,
            startMinute,
            true
        )
        startPicker.setTitle("$title：选择开始时间")
        startPicker.setButton(DialogInterface.BUTTON_NEUTRAL, "清除") { _, _ ->
            MeSettings.setString(appContext, key, "")
            refreshRangeSummary(key)
            MeService.me?.refreshScreenWakeEngine()
        }
        startPicker.show()
    }

    private fun pickEndTime(key: String, title: String, startMinuteOfDay: Int, existingEnd: Int?) {
        val defaultEnd = existingEnd ?: ((startMinuteOfDay + 60) % 1440).let {
            if (it == startMinuteOfDay) (startMinuteOfDay + 30) % 1440 else it
        }
        val endPicker = TimePickerDialog(
            requireContext(),
            { _, hour, minute ->
                val end = hour * 60 + minute
                if (end == startMinuteOfDay) {
                    toast("开始和结束时间不能相同")
                } else {
                    val formatted = ScreenWakeConfigStore.formatRanges(
                        listOf(TimeRange(startMinuteOfDay, end))
                    )
                    MeSettings.setString(appContext, key, formatted)
                    refreshRangeSummary(key)
                    MeService.me?.refreshScreenWakeEngine()
                }
            },
            defaultEnd / 60,
            defaultEnd % 60,
            true
        )
        endPicker.setTitle("$title：选择结束时间")
        endPicker.show()
    }

    private fun refreshRangeSummary(key: String) {
        val summary = summarizeRanges(MeSettings.getString(appContext, key, ""))
        if (key == MeSettings.KEY_ALWAYS_ON_RANGES) alwaysOnPref.summary = summary
        else if (key == MeSettings.KEY_NIGHT_OFF_RANGES) nightOffPref.summary = summary
    }

    private fun summarizeRanges(raw: String): String {
        val ranges = ScreenWakeConfigStore.parseRanges(raw).orEmpty()
        if (ranges.isEmpty()) return "未设置（不启用）"
        return ranges.joinToString("、") { range ->
            val suffix = if (range.endMinuteOfDay <= range.startMinuteOfDay) "（次日）" else ""
            "${formatClock(range.startMinuteOfDay)} - ${formatClock(range.endMinuteOfDay)}$suffix"
        }
    }

    private fun formatClock(minuteOfDay: Int): String =
        String.format(Locale.US, "%02d:%02d", minuteOfDay / 60, minuteOfDay % 60)

    private fun updateClockStyleSummary(value: String) {
        val index = clockStylePref.findIndexOfValue(value)
        clockStylePref.summary = if (index >= 0) clockStylePref.entries[index] else value
    }

    private fun confirmResetDefaults() {
        AlertDialog.Builder(requireContext())
            .setTitle("恢复默认")
            .setMessage("将清空长亮/夜间时段、静音超时、声音阈值、亮度与时钟样式，恢复为默认值。")
            .setPositiveButton("恢复默认") { _, _ ->
                ScreenWakeConfigStore.resetDefaults(appContext)
                refreshUi()
                MeService.me?.refreshScreenWakeEngine()
                toast("已恢复默认")
            }
            .setNegativeButton("取消", null)
            .show()
    }
}
