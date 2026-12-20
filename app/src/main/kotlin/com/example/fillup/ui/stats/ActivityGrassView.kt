package com.example.fillup.ui.stats

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import androidx.annotation.ColorInt
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import com.example.fillup.R
import com.example.fillup.utils.dp
import com.example.fillup.utils.sp
import java.util.Calendar
import kotlin.math.max
import kotlin.math.min

/**
 * 활동 잔디. 한 열 = 한 주(월~일), 한 칸 = 하루.
 * 화면 너비에 들어가는 만큼 최근 주만 그리고, 위에 월, 왼쪽에 요일(월·수·금)을 쓴다.
 * 칸을 누르면 [onDayClick] 으로 그날을 알려준다.
 */
class ActivityGrassView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {

    var onDayClick: ((DayActivity) -> Unit)? = null

    private var days: List<DayActivity> = emptyList()
    private var selectedDate: Long? = null
    @ColorInt private var color = ContextCompat.getColor(context, R.color.primary)

    private val emptyColor = ContextCompat.getColor(context, R.color.progress_bg)
    private val labelColor = ContextCompat.getColor(context, R.color.text_muted)
    private val selectColor = ContextCompat.getColor(context, R.color.text_primary)

    private val cell = 14.dp
    private val gap = 3.dp
    private val radius = 3.dp
    private val labelWidth = 20.dp
    private val monthArea = 18.dp
    /** 선택 테두리가 맨 아래 줄에서 잘리지 않도록 남기는 여백 */
    private val outlineSpace = 3.dp

    private val cellPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val selectPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.5f.dp
        color = selectColor
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 10.sp
        color = labelColor
    }
    private val rect = RectF()
    private val cal = Calendar.getInstance()
    private var weekdayLabels = "일월화수목금토"

    /** 전체 주 수 / 화면에 보이는 첫 주 */
    private val totalWeeks get() = (days.size + 6) / 7
    private var firstWeek = 0

    fun setData(days: List<DayActivity>, selectedDate: Long?, @ColorInt color: Int, description: String) {
        this.days = days
        this.selectedDate = selectedDate
        this.color = color
        contentDescription = description
        updateFirstWeek()
        invalidate()
    }

    fun setWeekdayLabels(labels: String) {
        weekdayLabels = labels
        invalidate()
    }

    private fun visibleWeeks(): Int {
        val usable = width - paddingLeft - paddingRight - labelWidth
        return max(0, ((usable + gap) / (cell + gap)).toInt())
    }

    private fun updateFirstWeek() {
        firstWeek = max(0, totalWeeks - visibleWeeks())
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val h = paddingTop + paddingBottom + monthArea + 7 * cell + 6 * gap + outlineSpace
        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), resolveSize(h.toInt(), heightMeasureSpec))
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        updateFirstWeek()
    }

    private fun cellLeft(week: Int) = paddingLeft + labelWidth + (week - firstWeek) * (cell + gap)
    private fun cellTop(row: Int) = paddingTop + monthArea + row * (cell + gap)

    override fun onDraw(canvas: Canvas) {
        if (days.isEmpty()) return

        // 요일 (월·수·금 = 일요일 시작 기준 1·3·5번째 줄)
        textPaint.textAlign = Paint.Align.LEFT
        for (row in listOf(1, 3, 5)) {
            val label = weekdayLabels.getOrNull(row)?.toString() ?: continue
            canvas.drawText(label, paddingLeft.toFloat(), cellTop(row) + cell - 3.dp, textPaint)
        }

        var lastMonth = -1
        var lastLabelRight = Float.NEGATIVE_INFINITY
        for (week in firstWeek until totalWeeks) {
            val x = cellLeft(week)

            // 그 주에 새 달이 시작되면 위에 'N월'
            val monday = days[week * 7].date
            cal.timeInMillis = monday
            val month = cal.get(Calendar.MONTH)
            if (month != lastMonth) {
                val label = "${month + 1}월"
                if (x >= lastLabelRight) {
                    canvas.drawText(label, x, paddingTop + monthArea - 6.dp, textPaint)
                    lastLabelRight = x + textPaint.measureText(label) + 6.dp
                }
                lastMonth = month
            }

            for (row in 0 until 7) {
                val day = days.getOrNull(week * 7 + row) ?: break // 오늘 이후는 그리지 않음
                val y = cellTop(row)
                rect.set(x, y, x + cell, y + cell)
                cellPaint.color = colorFor(ActivityModel.level(day))
                canvas.drawRoundRect(rect, radius, radius, cellPaint)
                if (day.date == selectedDate) {
                    rect.inset(-1.dp, -1.dp)
                    canvas.drawRoundRect(rect, radius + 1.dp, radius + 1.dp, selectPaint)
                }
            }
        }
    }

    /** 0 = 회색, 1~4 = 점점 진하게 */
    @ColorInt fun colorFor(level: Int): Int = when (level) {
        0 -> emptyColor
        else -> ColorUtils.setAlphaComponent(color, ALPHAS[min(level, ALPHAS.size) - 1])
    }

    @SuppressLint("ClickableViewAccessibility") // performClick() 은 ACTION_UP 에서 호출
    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> return dayAt(event.x, event.y) != null
            MotionEvent.ACTION_UP -> {
                val day = dayAt(event.x, event.y) ?: return false
                performClick()
                onDayClick?.invoke(day)
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    override fun performClick(): Boolean = super.performClick()

    private fun dayAt(x: Float, y: Float): DayActivity? {
        val left = paddingLeft + labelWidth
        val top = paddingTop + monthArea
        if (x < left || y < top) return null
        val week = firstWeek + ((x - left) / (cell + gap)).toInt()
        val row = ((y - top) / (cell + gap)).toInt()
        if (week >= totalWeeks || row !in 0..6) return null
        return days.getOrNull(week * 7 + row)
    }

    private companion object {
        val ALPHAS = intArrayOf(0x4D, 0x80, 0xB3, 0xFF)
    }
}
