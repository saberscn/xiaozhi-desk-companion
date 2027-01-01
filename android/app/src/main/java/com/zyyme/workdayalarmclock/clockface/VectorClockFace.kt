package com.zyyme.workdayalarmclock.clockface

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.os.SystemClock
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.TextView
import androidx.core.graphics.ColorUtils
import androidx.core.view.ViewCompat
import com.zyyme.workdayalarmclock.MeSettings
import com.zyyme.workdayalarmclock.R
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * 矢量表盘集合：翻页时钟、钟表（指针）和 Material 绿荫。
 * 画布绘制逻辑参考 KoCleo/workdayAlarmClockAndroid-MaterialYou 的 FaceClockView，
 * 并按本项目的 ClockFace 接口重写，统一接入歌词/小智字幕/临时消息。
 */
class VectorClockFace(
    context: Context,
    private val mode: Mode
) : FrameLayout(context), ClockFace {

    enum class Mode(val storage: String, val optionPrefix: String) {
        FLIP("flip", "face_flip"),
        ANALOG("analog", "face_analog"),
        MATERIAL("material", "face_material")
    }

    private data class Palette(
        val surface: Int,
        val card: Int,
        val ink: Int,
        val muted: Int,
        val accent: Int
    )

    companion object {
        private const val OPTION_PALETTE = "palette"
        private const val OPTION_DIVIDER = "divider"
        private const val OPTION_NUMBERS = "numbers"
        private const val OPTION_TICKS = "ticks"

        private val PALETTE_NAMES = arrayOf("森林绿", "暖沙色", "浅雾蓝", "深夜灰")
        private val PALETTES = listOf(
            Palette(0xFF22291F.toInt(), 0xFF364131.toInt(), 0xFFEDF3E5.toInt(), 0xFFB9C7AF.toInt(), 0xFFC7DEA9.toInt()),
            Palette(0xFFF2E9D9.toInt(), 0xFFFFF6E8.toInt(), 0xFF3F2F25.toInt(), 0xFF715549.toInt(), 0xFF9B543A.toInt()),
            Palette(0xFFE2ECEF.toInt(), 0xFFF1F8FA.toInt(), 0xFF192F3A.toInt(), 0xFF48626D.toInt(), 0xFF225D78.toInt()),
            Palette(0xFF121416.toInt(), 0xFF23272A.toInt(), 0xFFE4E7EC.toInt(), 0xFFA8B3BF.toInt(), 0xFFB8D0EF.toInt())
        )
        private const val FLIP_DURATION_MS = 360f
    }

    private val canvasView: FaceView
    private val banner: TextView
    private var batteryText = ""

    private var geometry: FaceGeometry? = null
    private var paletteIndex = 0
    private var palette = PALETTES[0]
    private var showDivider = true
    private var showNumbers = true

    private var currentHour = -1
    private var currentMinute = -1
    private var previousHour = -1
    private var previousMinute = -1
    private var currentSecond = 0
    private var previousSecond = -1
    private var flipStartMs = 0L
    private var secondsFlipStartMs = 0L
    private var showSeconds = true
    private var use24Hour = true
    private var metadata = ""
    private var currentContent: String? = null

    init {
        val p = mode.optionPrefix
        paletteIndex = MeSettings.getInt(context, "${p}_palette", 0).coerceIn(0, PALETTES.lastIndex)
        palette = PALETTES[paletteIndex]
        showDivider = MeSettings.isEnabled(context, "${p}_$OPTION_DIVIDER", true)
        showNumbers = MeSettings.isEnabled(context, "${p}_$OPTION_NUMBERS", true)

        canvasView = FaceView(context)
        addView(canvasView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))

        banner = TextView(context).apply {
            setBackgroundResource(R.drawable.bg_player_panel)
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            gravity = Gravity.CENTER
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
            includeFontPadding = false
            isClickable = false
            isFocusable = false
            visibility = View.INVISIBLE
            val density = resources.displayMetrics.density
            setPadding((16 * density).toInt(), (10 * density).toInt(), (16 * density).toInt(), (10 * density).toInt())
        }
        addView(banner, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
            gravity = Gravity.TOP
        })
    }

    override val view: View get() = this

    override fun setGeometry(geometry: FaceGeometry) {
        this.geometry = geometry
        val density = resources.displayMetrics.density
        val horizontal = if (geometry.isRound) geometry.width / 5 else (16 * density).toInt()
        val top = when {
            geometry.isRound -> (geometry.height / 8).coerceAtLeast((10 * density).toInt())
            geometry.isVertical -> (12 * density).toInt()
            else -> (10 * density).toInt()
        }
        val lp = banner.layoutParams as LayoutParams
        if (lp.leftMargin != horizontal || lp.rightMargin != horizontal || lp.topMargin != top) {
            lp.leftMargin = horizontal
            lp.rightMargin = horizontal
            lp.topMargin = top
            banner.layoutParams = lp
        }
        canvasView.invalidate()
    }

    override fun setDarkTheme(dark: Boolean) = Unit

    override fun submitState(state: ClockFaceState) {
        val calendar = Calendar.getInstance()
        calendar.time = state.now
        val nextHour = if (state.is24Hour) {
            calendar.get(Calendar.HOUR_OF_DAY)
        } else {
            calendar.get(Calendar.HOUR).let { if (it == 0) 12 else it }
        }
        val nextMinute = calendar.get(Calendar.MINUTE)
        val nextSecond = calendar.get(Calendar.SECOND)
        val now = SystemClock.uptimeMillis()
        val timeChanged = nextHour != currentHour || nextMinute != currentMinute
        if (nextSecond != currentSecond) {
            previousSecond = currentSecond
            secondsFlipStartMs = if (showSeconds && currentHour >= 0) now else 0L
            currentSecond = nextSecond
        }
        if (timeChanged) {
            val animate = currentHour >= 0
            previousHour = currentHour
            previousMinute = currentMinute
            flipStartMs = if (animate) now else 0L
            currentHour = nextHour
            currentMinute = nextMinute
            metadata = SimpleDateFormat("M月d日 EEEE", Locale.getDefault()).format(state.now)
        }
        use24Hour = state.is24Hour
        showSeconds = state.showSeconds
        batteryText = state.batteryText
        if (!timeChanged && metadata.isEmpty()) {
            metadata = SimpleDateFormat("M月d日 EEEE", Locale.getDefault()).format(state.now)
        }
        val content = state.message?.takeIf { it.isNotEmpty() }
            ?: state.captionText?.takeIf { it.isNotEmpty() }
            ?: state.lyricsText.takeIf { state.lyricsActive && it.isNotEmpty() }
        updateBannerContent(content)
        canvasView.invalidate()
    }

    override fun showMessage(message: String) {
        if (message.isNotEmpty()) updateBannerContent(message)
    }

    override fun setVisible(visible: Boolean) {
        val target = if (visible) View.VISIBLE else View.GONE
        if (visibility != target) visibility = target
        if (visible) canvasView.invalidate()
    }

    override fun onActiveChanged(active: Boolean) {
        if (active) canvasView.invalidate()
    }

    override fun options(): List<ClockFaceOption> {
        val list = ArrayList<ClockFaceOption>()
        list.add(ClockFaceOption(OPTION_PALETTE, "配色", PALETTE_NAMES[paletteIndex]))
        when (mode) {
            Mode.FLIP -> list.add(ClockFaceOption(OPTION_DIVIDER, "显示分隔线", if (showDivider) "开" else "关"))
            Mode.ANALOG -> {
                list.add(ClockFaceOption(OPTION_NUMBERS, "显示数字", if (showNumbers) "开" else "关"))
                list.add(ClockFaceOption(OPTION_DIVIDER, "显示辅助刻度", if (showDivider) "开" else "关"))
            }
            Mode.MATERIAL -> {
                list.add(ClockFaceOption(OPTION_DIVIDER, "显示日期星期", if (showDivider) "开" else "关"))
            }
        }
        return list
    }

    override fun onOptionClick(id: String) {
        val p = mode.optionPrefix
        when (id) {
            OPTION_PALETTE -> {
                paletteIndex = (paletteIndex + 1) % PALETTES.size
                palette = PALETTES[paletteIndex]
                MeSettings.setInt(context, "${p}_palette", paletteIndex)
            }
            OPTION_DIVIDER -> {
                showDivider = !showDivider
                MeSettings.setEnabled(context, "${p}_$OPTION_DIVIDER", showDivider)
            }
            OPTION_NUMBERS -> {
                showNumbers = !showNumbers
                MeSettings.setEnabled(context, "${p}_$OPTION_NUMBERS", showNumbers)
            }
        }
        canvasView.invalidate()
    }

    override fun handleNotificationTouch(event: MotionEvent): Boolean = false

    private fun updateBannerContent(content: String?) {
        if (content == currentContent) return
        currentContent = content
        if (content.isNullOrEmpty()) {
            banner.visibility = View.INVISIBLE
        } else {
            banner.text = content
            banner.visibility = View.VISIBLE
        }
        canvasView.invalidate()
    }

    private fun dp(value: Int): Float = value * resources.displayMetrics.density

    /** 内部画布：按当前 mode 绘制翻页 / 钟表 / Material 绿荫 */
    private inner class FaceView(context: Context) : View(context) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
        private val path = Path()
        private val tile = RectF()
        private val digitBounds = Rect()
        private val numeralFont = Typeface.create("sans-serif-condensed", Typeface.BOLD)
        private val lightFont = Typeface.create("sans-serif-light", Typeface.NORMAL)
        private val captionFont = Typeface.create("sans-serif", Typeface.NORMAL)
        private val calendar = Calendar.getInstance()

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val g = geometry ?: return
            if (g.width <= 0 || g.height <= 0 || currentHour < 0) return
            val w = g.width.toFloat()
            val h = g.height.toFloat()
            val bannerBottom = if (banner.visibility == View.VISIBLE && banner.height > 0) {
                banner.bottom.toFloat() + dp(4)
            } else {
                0f
            }
            when (mode) {
                Mode.FLIP -> drawFlip(canvas, g, w, h, bannerBottom)
                Mode.ANALOG -> drawAnalog(canvas, g, w, h, bannerBottom)
                Mode.MATERIAL -> drawMaterial(canvas, g, w, h, bannerBottom)
            }
        }

        private fun drawFlip(canvas: Canvas, g: FaceGeometry, w: Float, h: Float, bannerBottom: Float) {
            canvas.drawColor(palette.surface)
            val stacked = g.isVertical || h > w * 1.05f
            val shortEdge = min(w, h)
            val gap = max(shortEdge * .04f, dp(4))
            val footer = if (metadata.isNotEmpty()) dp(22) else 0f
            val curved = g.isRound
            val safeTop = if (curved) max(bannerBottom, h * .16f) else bannerBottom
            val safeBottom = if (curved) h - h * .10f else h
            val availableHeight = (safeBottom - safeTop - footer).coerceAtLeast(1f)
            val center = safeTop + availableHeight / 2f
            var side = if (stacked) {
                min(w * .80f, (availableHeight - gap) / 2f)
            } else {
                min((w - gap - shortEdge * .08f) / 2f, availableHeight)
            }
            if (curved) {
                val maxGroupHeight = if (stacked) 2f * side + gap else side
                val safeWidth = roundSafeWidth(center - maxGroupHeight / 2f, center + maxGroupHeight / 2f, dp(8))
                side = min(side, if (stacked) safeWidth else (safeWidth - gap) / 2f)
            }
            if (side <= 1f) return
            val fullHeight = if (stacked) 2f * side + gap else side
            val rowTop = center - fullHeight / 2f
            val firstX = if (stacked) (w - side) / 2f else (w - gap - 2f * side) / 2f
            val minuteX = if (stacked) firstX else firstX + side + gap
            val minuteY = if (stacked) rowTop + side + gap else rowTop
            val now = SystemClock.uptimeMillis()
            val progress = flipProgress(now, flipStartMs)
            val secondsProgress = if (showSeconds) flipProgress(now, secondsFlipStartMs) else 1f
            val hinge = ColorUtils.blendARGB(palette.card, palette.surface, .80f)
            drawTile(canvas, firstX, rowTop, side, currentHour, previousHour, progress, palette.card, hinge)
            drawTile(canvas, minuteX, minuteY, side, currentMinute, previousMinute, progress, palette.card, hinge)
            if (showSeconds) {
                val secondsSide = side * .26f
                val inset = side * .06f
                val card = ColorUtils.blendARGB(palette.card, palette.surface, .42f)
                drawTile(canvas, minuteX + side - secondsSide - inset, minuteY + side - secondsSide - inset,
                    secondsSide, currentSecond, previousSecond, secondsProgress, card, hinge)
            }
            if (progress < 1f || secondsProgress < 1f) ViewCompat.postInvalidateOnAnimation(this)
            if (metadata.isNotEmpty()) {
                val footerY = rowTop + fullHeight + dp(17)
                label(canvas, metadata, w / 2, footerY, min(dp(14), w * .05f), palette.muted, captionFont)
            }
        }

        private fun flipProgress(now: Long, start: Long): Float =
            if (start == 0L) 1f else ((now - start) / FLIP_DURATION_MS).coerceIn(0f, 1f)

        private fun drawTile(canvas: Canvas, x: Float, y: Float, side: Float, value: Int, previous: Int,
            progress: Float, cardColor: Int, hingeColor: Int) {
            tile.set(x, y, x + side, y + side)
            val radius = side * .10f
            paint.color = cardColor
            canvas.drawRoundRect(tile, radius, radius, paint)
            val centerX = tile.centerX()
            val middle = tile.centerY()
            paint.typeface = numeralFont
            paint.textSize = side * .82f
            val valueText = if (value < 0) "" else String.format(Locale.US, "%02d", value)
            paint.getTextBounds("08", 0, 2, digitBounds)
            val baseline = middle - digitBounds.exactCenterY()
            paint.color = palette.ink
            canvas.drawText(valueText, centerX, baseline, paint)
            if (previous >= 0 && previous != value && progress < 1f) {
                val prevText = String.format(Locale.US, "%02d", previous)
                val top = progress < .5f
                val fold = abs(cos(progress * Math.PI)).toFloat()
                val save = canvas.save()
                path.reset()
                path.addRoundRect(tile, radius, radius, Path.Direction.CW)
                canvas.clipPath(path)
                if (top) {
                    val lowerHalf = canvas.save()
                    canvas.clipRect(x, middle, tile.right, tile.bottom)
                    canvas.drawColor(cardColor)
                    canvas.drawText(prevText, centerX, baseline, paint)
                    canvas.restoreToCount(lowerHalf)
                }
                canvas.scale(1f, fold, centerX, middle)
                if (top) canvas.clipRect(x, y, tile.right, middle) else canvas.clipRect(x, middle, tile.right, tile.bottom)
                canvas.drawColor(ColorUtils.blendARGB(cardColor, palette.surface, .24f))
                canvas.drawText(if (top) prevText else valueText, centerX, baseline, paint)
                canvas.restoreToCount(save)
            }
            if (showDivider) {
                paint.color = hingeColor
                val halfThickness = max(1f, side * .014f) / 2f
                canvas.drawRect(tile.left, middle - halfThickness, tile.right, middle + halfThickness, paint)
            }
        }

        private fun drawAnalog(canvas: Canvas, g: FaceGeometry, w: Float, h: Float, bannerBottom: Float) {
            canvas.drawColor(palette.surface)
            val curved = g.isRound
            val centerX = w / 2f
            val centerY = if (curved) w / 2f else bannerBottom + (h - bannerBottom) / 2f
            val usableH = if (curved) w.toFloat() else h - bannerBottom
            val shortEdge = min(if (curved) w else w, usableH)
            val numeralSize = shortEdge * if (curved) .18f else .20f
            val reachX = shortEdge * .37f
            val reachY = shortEdge * .38f
            val markerColor = ColorUtils.blendARGB(palette.surface, palette.muted, .55f)
            val numeralColor = ColorUtils.blendARGB(palette.surface, palette.muted, .92f)

            if (curved) {
                for (mark in 0 until 12) {
                    val cardinal = mark % 3 == 0
                    if (showNumbers && cardinal) continue
                    if (!cardinal && !showDivider) continue
                    val angle = mark * Math.PI / 6
                    val dx = sin(angle).toFloat()
                    val dy = -cos(angle).toFloat()
                    val y = centerY + dy * reachY
                    val safeHalfWidth = (roundHalfWidth(y) - dp(9)).coerceAtLeast(0f)
                    val x = centerX + (dx * reachX).coerceIn(-safeHalfWidth, safeHalfWidth)
                    val length = shortEdge * if (cardinal) .055f else .040f
                    paint.color = if (cardinal) numeralColor else markerColor
                    paint.strokeWidth = max(1f, shortEdge * if (cardinal) .010f else .005f)
                    paint.strokeCap = Paint.Cap.ROUND
                    canvas.drawLine(x - dx * length * .65f, y - dy * length * .65f, x, y, paint)
                }
            } else {
                val inset = shortEdge * .056f
                val halfWidth = min(centerX - inset, reachX * 1.18f)
                val halfHeight = min(centerY - inset, usableH / 2f - inset)
                paint.strokeCap = Paint.Cap.ROUND
                for (mark in 0 until 12) {
                    val cardinal = mark % 3 == 0
                    if (if (cardinal) showNumbers else !showDivider) continue
                    val angle = mark * Math.PI / 6
                    val dx = sin(angle).toFloat()
                    val dy = -cos(angle).toFloat()
                    val scale = max(abs(dx), abs(dy))
                    val offsetX = dx / scale * halfWidth
                    val offsetY = dy / scale * halfHeight
                    val length = shortEdge * if (cardinal) .042f else .030f
                    val innerFactor = 1f - length / kotlin.math.hypot(offsetX, offsetY)
                    paint.color = if (cardinal) numeralColor else markerColor
                    paint.strokeWidth = max(1f, shortEdge * if (cardinal) .008f else .005f)
                    canvas.drawLine(centerX + offsetX, centerY + offsetY,
                        centerX + offsetX * innerFactor, centerY + offsetY * innerFactor, paint)
                }
            }
            if (showNumbers) {
                label(canvas, "12", centerX, centerY - reachY, numeralSize, numeralColor, numeralFont)
                label(canvas, "3", centerX + reachX, centerY, numeralSize, numeralColor, numeralFont)
                label(canvas, "6", centerX, centerY + reachY, numeralSize, numeralColor, numeralFont)
                label(canvas, "9", centerX - reachX, centerY, numeralSize, numeralColor, numeralFont)
            }

            val hourForDial = if (use24Hour) currentHour % 12 else currentHour % 12
            val hourAngle = (hourForDial + currentMinute / 60f) * 30f
            val minuteAngle = (currentMinute + currentSecond / 60f) * 6f
            drawHand(canvas, centerX, centerY, hourAngle, shortEdge * .24f, shortEdge * .031f, palette.ink)
            drawHand(canvas, centerX, centerY, minuteAngle, shortEdge * .32f, shortEdge * .019f, palette.ink)
            if (showSeconds) {
                val saved = canvas.save()
                canvas.rotate(currentSecond * 6f, centerX, centerY)
                paint.color = palette.accent
                paint.strokeWidth = max(1f, shortEdge * .007f)
                paint.strokeCap = Paint.Cap.ROUND
                canvas.drawLine(centerX, centerY + shortEdge * .081f, centerX, centerY - shortEdge * .35f, paint)
                canvas.restoreToCount(saved)
            }
            paint.color = palette.accent
            canvas.drawCircle(centerX, centerY, shortEdge * .024f, paint)
            paint.color = palette.surface
            canvas.drawCircle(centerX, centerY, shortEdge * .010f, paint)
            if (!curved && metadata.isNotEmpty()) {
                label(canvas, metadata, centerX, h - dp(18), min(dp(13), w * .045f), palette.muted, captionFont)
            }
        }

        private fun drawMaterial(canvas: Canvas, g: FaceGeometry, w: Float, h: Float, bannerBottom: Float) {
            canvas.drawColor(palette.surface)
            val curved = g.isRound
            val card = RectF()
            if (curved) {
                val r = w / 2f
                val inset = r * .10f + if (bannerBottom > 0) bannerBottom * .10f else 0f
                card.set(inset, inset, w - inset, w - inset)
            } else {
                val insetX = w * .045f
                val top = max(bannerBottom + dp(8), h * .05f)
                val insetBottom = h * .05f
                card.set(insetX, top, w - insetX, h - insetBottom)
            }
            val radius = min(card.width(), card.height()) * .10f
            paint.color = palette.card
            if (curved) canvas.drawCircle(card.centerX(), card.centerY(), card.width() / 2f, paint)
            else canvas.drawRoundRect(card, radius, radius, paint)

            val isPortrait = !curved && h > w * 1.1f
            val centerX = card.centerX()
            val contentTop = card.top + card.height() * .12f
            val contentBottom = card.bottom - card.height() * .12f

            if (showDivider && metadata.isNotEmpty()) {
                val dateSize = min(card.height() * .075f, card.width() * .055f)
                label(canvas, metadata, centerX, contentTop + dateSize * .6f, dateSize, palette.muted, captionFont)
            }
            val accentY = card.top + card.height() * .24f
            paint.color = palette.accent
            canvas.drawRoundRect(centerX - card.width() * .05f, accentY - dp(2),
                centerX + card.width() * .05f, accentY + dp(2), dp(2), dp(2), paint)

            val hourText = if (use24Hour) String.format(Locale.US, "%02d", currentHour)
                else currentHour.toString()
            val minuteText = String.format(Locale.US, "%02d", currentMinute)
            val timeText = "$hourText:$minuteText"
            var timeSize = if (isPortrait) card.width() * .30f else card.height() * .34f
            paint.typeface = numeralFont
            paint.textSize = timeSize
            val maxTextWidth = card.width() * .82f
            val measured = paint.measureText(timeText)
            if (measured > maxTextWidth) timeSize *= maxTextWidth / measured
            paint.textSize = timeSize
            paint.getTextBounds("08:00", 0, 5, digitBounds)
            val timeBaseline = card.centerY() - digitBounds.exactCenterY() + timeSize * .05f
            paint.color = palette.ink
            canvas.drawText(timeText, centerX, timeBaseline, paint)

            val finalMeasured = paint.measureText(timeText)
            if (showSeconds) {
                val secSize = timeSize * .26f
                paint.textSize = secSize
                paint.color = palette.accent
                val secText = String.format(Locale.US, "%02d", currentSecond)
                val base = timeBaseline + timeSize * .14f
                canvas.drawText(secText, centerX + finalMeasured / 2f + secSize * .55f, base, paint)
            }

            val footerY = contentBottom - dp(4)
            val footerSize = min(card.height() * .06f, card.width() * .048f)
            if (batteryText.isNotBlank()) {
                label(canvas, batteryText, centerX, footerY, footerSize, palette.muted, captionFont)
            }
        }

        private fun drawHand(canvas: Canvas, x: Float, y: Float, angle: Float, length: Float, width: Float, color: Int) {
            val save = canvas.save()
            canvas.rotate(angle, x, y)
            path.reset()
            path.moveTo(x - width * .54f, y + length * .20f)
            path.lineTo(x - width, y - length * .45f)
            path.lineTo(x - width * .42f, y - length)
            path.lineTo(x + width * .42f, y - length)
            path.lineTo(x + width, y - length * .45f)
            path.lineTo(x + width * .54f, y + length * .20f)
            path.close()
            paint.color = color
            canvas.drawPath(path, paint)
            canvas.restoreToCount(save)
        }

        private fun label(canvas: Canvas, text: String, x: Float, y: Float, size: Float, color: Int, font: Typeface) {
            paint.typeface = font
            paint.textSize = size
            paint.color = color
            canvas.drawText(text, x, y - (paint.ascent() + paint.descent()) / 2f, paint)
        }

        private fun roundSafeWidth(top: Float, bottom: Float, padding: Float): Float {
            val r = width / 2f
            val cy = width / 2f
            val far = max(abs(top - cy), abs(bottom - cy)).coerceAtMost(r)
            val half = sqrt(max(0f, r * r - far * far))
            return max(0f, 2f * half - padding)
        }

        private fun roundHalfWidth(y: Float): Float {
            val r = width / 2f
            val cy = width / 2f
            val dy = abs(y - cy).coerceAtMost(r)
            return sqrt(max(0f, r * r - dy * dy))
        }
    }
}
