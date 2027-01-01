package com.zyyme.workdayalarmclock

import android.app.AlertDialog
import android.app.TimePickerDialog
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.zyyme.workdayalarmclock.clockface.ClockFaceStyle
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar
import java.util.Locale

/**
 * 表盘与日历：月历（今日高亮、闹钟标记）、下一闹钟、倒计时状态、快速新建闹钟。
 */
class CalendarActivity : AppCompatActivity() {

    companion object {
        @Volatile
        var me: CalendarActivity? = null
    }

    private data class AlarmItem(val time: String, val types: List<String>)

    private var alarms: List<AlarmItem> = emptyList()
    private var displayYear = 0
    private var displayMonth = 0

    private lateinit var tvMonth: TextView
    private lateinit var tvNextAlarm: TextView
    private lateinit var tvCountdown: TextView
    private lateinit var tvAlarmList: TextView
    private lateinit var calendarWeeks: LinearLayout
    private lateinit var btnSwitchFace: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        me = this
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_calendar)
        val now = Calendar.getInstance()
        displayYear = now.get(Calendar.YEAR)
        displayMonth = now.get(Calendar.MONTH)

        tvMonth = findViewById(R.id.tv_month)
        tvNextAlarm = findViewById(R.id.tv_next_alarm)
        tvCountdown = findViewById(R.id.tv_countdown)
        tvAlarmList = findViewById(R.id.tv_alarm_list)
        calendarWeeks = findViewById(R.id.calendar_weeks)
        btnSwitchFace = findViewById(R.id.btn_switch_face)

        findViewById<View>(R.id.btn_calendar_back).setOnClickListener { finish() }
        findViewById<View>(R.id.btn_prev_month).setOnClickListener {
            displayMonth--
            if (displayMonth < 0) {
                displayMonth = 11
                displayYear--
            }
            renderCalendar()
        }
        findViewById<View>(R.id.btn_next_month).setOnClickListener {
            displayMonth++
            if (displayMonth > 11) {
                displayMonth = 0
                displayYear++
            }
            renderCalendar()
        }
        findViewById<View>(R.id.btn_add_alarm).setOnClickListener { openAddAlarmDialog() }
        findViewById<View>(R.id.btn_open_timer).setOnClickListener {
            startActivity(
                MeSettings.createClockIntent(this).apply {
                    putExtra("clockMode", true)
                    putExtra("openCountdown", true)
                }
            )
        }
        findViewById<View>(R.id.btn_open_clock).setOnClickListener {
            startActivity(
                MeSettings.createClockIntent(this).apply {
                    putExtra("clockMode", true)
                }
            )
        }
        btnSwitchFace.setOnClickListener {
            val styles = ClockFaceStyle.values()
            val next = styles[(ClockFaceStyle.read(this).ordinal + 1) % styles.size]
            ClockFaceStyle.save(this, next)
            updateFaceButton()
            Toast.makeText(this, "时钟样式：${next.label}", Toast.LENGTH_SHORT).show()
        }
        updateFaceButton()
        loadAlarms()
    }

    override fun onResume() {
        super.onResume()
        CountdownStore.ensureLoaded(this)
        updateFaceButton()
        renderCalendar()
        updateCountdown()
        updateNextAlarm()
    }

    override fun onDestroy() {
        if (me === this) me = null
        super.onDestroy()
    }

    private fun updateFaceButton() {
        btnSwitchFace.text = "切换表盘（当前：${ClockFaceStyle.read(this).label}）"
    }

    private fun updateCountdown() {
        val text = when (CountdownStore.state) {
            CountdownStore.STATE_RUNNING -> {
                val remain = CountdownStore.currentMs() / 1000L
                val reminder = CountdownStore.reminderText
                "倒计时：运行中 ${String.format(Locale.US, "%02d:%02d", remain / 60, remain % 60)}" +
                        if (reminder.isNotBlank()) " · $reminder" else ""
            }
            CountdownStore.STATE_FINISHED -> "倒计时：时间到"
            CountdownStore.STATE_PAUSED -> "倒计时：已暂停"
            else -> "倒计时：未开启"
        }
        tvCountdown.text = text
    }

    private fun loadAlarms() {
        val service = MeService.me
        if (service == null) {
            tvNextAlarm.text = "下一闹钟：后台服务未运行"
            tvAlarmList.text = "后台服务未运行"
            return
        }
        Thread {
            val raw = try {
                service.runPlayerCommand("alarmlist")
            } catch (_: Exception) {
                ""
            }
            val parsed = parseAlarms(raw)
            runOnUiThread {
                if (isFinishing) return@runOnUiThread
                alarms = parsed
                renderCalendar()
                renderAlarms()
                updateNextAlarm()
            }
        }.start()
    }

    private fun parseAlarms(raw: String): List<AlarmItem> {
        val start = raw.indexOf('{')
        val end = raw.lastIndexOf('}')
        if (start < 0 || end <= start) return emptyList()
        return try {
            val root = JSONObject(raw.substring(start, end + 1))
            val array: JSONArray = root.optJSONArray("alarms") ?: return emptyList()
            val result = mutableListOf<AlarmItem>()
            for (i in 0 until array.length()) {
                val item = array.optJSONObject(i) ?: continue
                val time = item.optString("time").trim()
                if (time.length != 4) continue
                val typesArray = item.optJSONArray("types")
                val types = mutableListOf<String>()
                if (typesArray != null) {
                    for (j in 0 until typesArray.length()) {
                        types.add(typesArray.optString(j).trim())
                    }
                }
                result.add(AlarmItem(time, types))
            }
            result.sortedBy { it.time }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun renderAlarms() {
        if (alarms.isEmpty()) {
            tvAlarmList.text = "暂无闹钟，点下方“新建闹钟”或直接对小智说“设一个早上7点的闹钟”"
            return
        }
        tvAlarmList.text = alarms.joinToString("\n") { alarm ->
            val hh = alarm.time.substring(0, 2)
            val mm = alarm.time.substring(2, 4)
            val label = if (alarm.types.isEmpty()) "未设置重复" else alarm.types.joinToString("、") { typeLabel(it) }
            "$hh:$mm  $label"
        }
    }

    private fun typeLabel(type: String): String = when (type) {
        "1" -> "法定工作日"
        "2" -> "法定休息日"
        "3" -> "仅一次"
        "4" -> "每天"
        "5" -> "周日"
        "6" -> "周一"
        "7" -> "周二"
        "8" -> "周三"
        "9" -> "周四"
        "10" -> "周五"
        "11" -> "周六"
        else -> if (type.length == 4 && type.all { it.isDigit() }) {
            "${type.substring(0, 2).toIntOrNull() ?: 0}月${type.substring(2, 4).toIntOrNull() ?: 0}日"
        } else {
            type
        }
    }

    private fun dayTypeFor(dayOfWeek: Int): String = when (dayOfWeek) {
        Calendar.SUNDAY -> "5"
        Calendar.MONDAY -> "6"
        Calendar.TUESDAY -> "7"
        Calendar.WEDNESDAY -> "8"
        Calendar.THURSDAY -> "9"
        Calendar.FRIDAY -> "10"
        else -> "11"
    }

    private fun alarmMatchesDay(alarm: AlarmItem, cal: Calendar, includeOnce: Boolean): Boolean {
        val dow = cal.get(Calendar.DAY_OF_WEEK)
        val mmdd = String.format(Locale.US, "%02d%02d", cal.get(Calendar.MONTH) + 1, cal.get(Calendar.DAY_OF_MONTH))
        val weekdayType = dayTypeFor(dow)
        for (type in alarm.types) {
            when {
                type == "4" -> return true
                type == weekdayType -> return true
                type == mmdd -> return true
                type == "1" && dow in Calendar.MONDAY..Calendar.FRIDAY -> return true
                type == "2" && (dow == Calendar.SATURDAY || dow == Calendar.SUNDAY) -> return true
                includeOnce && type == "3" -> return true
            }
        }
        return false
    }

    private fun hasAlarmOn(year: Int, month: Int, day: Int): Boolean {
        if (alarms.isEmpty()) return false
        val cal = Calendar.getInstance()
        cal.set(year, month, day, 0, 0, 0)
        cal.set(Calendar.MILLISECOND, 0)
        return alarms.any { alarmMatchesDay(it, cal, includeOnce = false) }
    }

    private fun renderCalendar() {
        tvMonth.text = "${displayYear}年${displayMonth + 1}月"
        calendarWeeks.removeAllViews()
        val density = resources.displayMetrics.density
        val cal = Calendar.getInstance()
        cal.set(displayYear, displayMonth, 1)
        val firstDayOffset = cal.get(Calendar.DAY_OF_WEEK) - Calendar.SUNDAY
        val daysInMonth = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
        val today = Calendar.getInstance()
        val textPrimary = ContextCompat.getColor(this, R.color.text_primary)
        val textSecondary = ContextCompat.getColor(this, R.color.text_secondary)
        val accent = ContextCompat.getColor(this, R.color.accent_cyan)

        var day = 1
        var rowIndex = 0
        while (day <= daysInMonth) {
            val row = LinearLayout(this).apply {
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    (50 * density).toInt()
                )
                orientation = LinearLayout.HORIZONTAL
            }
            for (col in 0 until 7) {
                val cell = FrameLayout(this).apply {
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f)
                }
                val showDay = !(rowIndex == 0 && col < firstDayOffset) && day <= daysInMonth
                if (showDay) {
                    val isToday = displayYear == today.get(Calendar.YEAR) &&
                            displayMonth == today.get(Calendar.MONTH) &&
                            day == today.get(Calendar.DAY_OF_MONTH)
                    val hasAlarm = hasAlarmOn(displayYear, displayMonth, day)
                    val column = LinearLayout(this).apply {
                        layoutParams = FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                        orientation = LinearLayout.VERTICAL
                        gravity = Gravity.CENTER
                    }
                    val dayText = TextView(this).apply {
                        layoutParams = LinearLayout.LayoutParams((34 * density).toInt(), (34 * density).toInt())
                        gravity = Gravity.CENTER
                        text = day.toString()
                        textSize = 15f
                        setTextColor(if (isToday) accent else textPrimary)
                        if (isToday) setBackgroundResource(R.drawable.bg_calendar_today)
                    }
                    val dot = View(this).apply {
                        layoutParams = LinearLayout.LayoutParams((5 * density).toInt(), (5 * density).toInt()).apply {
                            topMargin = (1 * density).toInt()
                        }
                        setBackgroundResource(R.drawable.bg_calendar_dot)
                        visibility = if (hasAlarm) View.VISIBLE else View.INVISIBLE
                    }
                    column.addView(dayText)
                    column.addView(dot)
                    cell.addView(column)
                    day++
                }
                row.addView(cell)
            }
            calendarWeeks.addView(row)
            rowIndex++
        }
    }

    private fun updateNextAlarm() {
        if (alarms.isEmpty()) {
            tvNextAlarm.text = "下一闹钟：暂无"
            return
        }
        val now = Calendar.getInstance()
        var bestTime = Long.MAX_VALUE
        var bestAlarm: AlarmItem? = null
        var bestDayOffset = -1
        for (offset in 0..7) {
            val dayCal = Calendar.getInstance()
            dayCal.add(Calendar.DAY_OF_YEAR, offset)
            for (alarm in alarms) {
                if (!alarmMatchesDay(alarm, dayCal, includeOnce = offset == 0)) continue
                val hour = alarm.time.substring(0, 2).toIntOrNull() ?: continue
                val minute = alarm.time.substring(2, 4).toIntOrNull() ?: continue
                val trigger = Calendar.getInstance().apply {
                    timeInMillis = dayCal.timeInMillis
                    set(Calendar.HOUR_OF_DAY, hour)
                    set(Calendar.MINUTE, minute)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }
                if (trigger.timeInMillis <= now.timeInMillis) continue
                if (trigger.timeInMillis < bestTime) {
                    bestTime = trigger.timeInMillis
                    bestAlarm = alarm
                    bestDayOffset = offset
                }
            }
            if (bestAlarm != null) break
        }
        if (bestAlarm == null) {
            tvNextAlarm.text = "下一闹钟：暂无即将响铃的闹钟"
            return
        }
        val hh = bestAlarm.time.substring(0, 2)
        val mm = bestAlarm.time.substring(2, 4)
        val dayLabel = when (bestDayOffset) {
            0 -> "今天"
            1 -> "明天"
            2 -> "后天"
            else -> "${bestDayOffset}天后"
        }
        val types = bestAlarm.types.joinToString("、") { typeLabel(it) }
        tvNextAlarm.text = "下一闹钟：$dayLabel $hh:$mm" + if (types.isNotBlank()) " · $types" else ""
    }

    private fun openAddAlarmDialog() {
        val now = Calendar.getInstance()
        TimePickerDialog(
            this,
            { _, hour, minute ->
                val hhmm = String.format(Locale.US, "%02d%02d", hour, minute)
                AlertDialog.Builder(this)
                    .setTitle("新建闹钟 " + String.format(Locale.US, "%02d:%02d", hour, minute))
                    .setItems(arrayOf("每天", "仅一次")) { _, which ->
                        val type = if (which == 0) "4" else "3"
                        addAlarm(hhmm, type)
                    }
                    .show()
            },
            now.get(Calendar.HOUR_OF_DAY),
            now.get(Calendar.MINUTE),
            true
        ).show()
    }

    private fun addAlarm(hhmm: String, type: String) {
        val service = MeService.me
        if (service == null) {
            Toast.makeText(this, "后台服务未运行，无法添加闹钟", Toast.LENGTH_SHORT).show()
            return
        }
        Thread {
            val result = try {
                service.runPlayerCommand("alarmadd $hhmm $type")
            } catch (e: Exception) {
                "添加失败：${e.message}"
            }
            runOnUiThread {
                if (isFinishing) return@runOnUiThread
                val hh = hhmm.substring(0, 2)
                val mm = hhmm.substring(2, 4)
                Toast.makeText(this, "已添加闹钟 $hh:$mm（${typeLabel(type)}）", Toast.LENGTH_SHORT).show()
                loadAlarms()
            }
        }.start()
    }
}
