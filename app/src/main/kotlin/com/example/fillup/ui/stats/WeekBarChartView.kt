package com.example.fillup.ui.stats

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.View
import android.view.animation.DecelerateInterpolator
import androidx.annotation.ColorInt
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import com.example.fillup.R
import com.example.fillup.utils.dp
import com.example.fillup.utils.sp
import kotlin.math.max
import kotlin.math.min

/**
 * 월~일 7개 막대 차트. 막대 위에 값, 아래에 요일을 쓴다.
 * - 오늘 막대는 진하게, 지난 요일은 조금 옅게, 아직 오지 않은 요일은 회색 바닥만
 * - 값이 바뀌면 막대가 자라는 애니메이션
 */
class WeekBarChartView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {

    private var values: List<Float> = List(7) { 0f }
    private var valueLabels: List<String> = List(7) { "" }
    private var dayLabels: String = "월화수목금토일"
    private var todayIndex = -1
    private var futureFrom = 7
    @ColorInt private var barColor = ContextCompat.getColor(context, R.color.primary)

    private val trackColor = ContextCompat.getColor(context, R.color.progress_bg)
    private val subColor = ContextCompat.getColor(context, R.color.text_sub)
    private val mutedColor = ContextCompat.getColor(context, R.color.text_muted)

    private val barPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        textSize = 11.sp
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        textSize = 12.sp
    }
    private val rect = RectF()

    private val valueArea = 20.dp
    private val labelArea = 24.dp
    private val minBar = 4.dp
    private val maxBarWidth = 26.dp
    private val radius = 6.dp

    /** 0..1 막대 높이 애니메이션 */
    private var grow = 1f
    private var animator: ValueAnimator? = null

    fun setData(
        values: List<Float>,
        valueLabels: List<String>,
        todayIndex: Int,
        futureFrom: Int,
        @ColorInt color: Int,
        description: String,
    ) {
        require(values.size == 7 && valueLabels.size == 7)
        val changed = values != this.values || color != barColor
        this.values = values
        this.valueLabels = valueLabels
        this.todayIndex = todayIndex
        this.futureFrom = futureFrom
        barColor = color
        contentDescription = description
        if (changed && isLaidOut) animateGrow() else invalidate()
    }

    fun setDayLabels(labels: String) {
        dayLabels = labels
        invalidate()
    }

    private fun animateGrow() {
        animator?.cancel()
        animator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 350
            interpolator = DecelerateInterpolator()
            addUpdateListener { grow = it.animatedValue as Float; invalidate() }
            start()
        }
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        val h = resolveSize((150.dp).toInt() + paddingTop + paddingBottom, heightMeasureSpec)
        setMeasuredDimension(w, h)
    }

    override fun onDraw(canvas: Canvas) {
        val left = paddingLeft.toFloat()
        val slot = (width - paddingLeft - paddingRight) / 7f
        val barWidth = min(maxBarWidth, slot * 0.5f)
        val barTop = paddingTop + valueArea
        val barBottom = height - paddingBottom - labelArea
        val barSpace = barBottom - barTop
        val maxValue = max(1f, values.maxOrNull() ?: 0f)

        for (i in 0 until 7) {
            val cx = left + slot * i + slot / 2
            val future = i >= futureFrom
            val v = values[i]
            val h = if (v <= 0f || future) minBar else max(minBar * 2, barSpace * (v / maxValue) * grow)
            rect.set(cx - barWidth / 2, barBottom - h, cx + barWidth / 2, barBottom)
            barPaint.color = when {
                future || v <= 0f -> trackColor
                i == todayIndex -> barColor
                else -> ColorUtils.setAlphaComponent(barColor, 0x99)
            }
            canvas.drawRoundRect(rect, radius, radius, barPaint)

            // 값 (0 이거나 미래면 생략)
            if (!future && v > 0f && valueLabels[i].isNotEmpty()) {
                valuePaint.color = if (i == todayIndex) barColor else subColor
                canvas.drawText(valueLabels[i], cx, rect.top - 6.dp, valuePaint)
            }

            // 요일
            labelPaint.color = if (i == todayIndex) barColor else mutedColor
            labelPaint.typeface = if (i == todayIndex) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            val label = dayLabels.getOrNull(i)?.toString().orEmpty()
            canvas.drawText(label, cx, barBottom + labelArea - 6.dp, labelPaint)
        }
    }

    override fun onDetachedFromWindow() {
        animator?.cancel()
        grow = 1f
        super.onDetachedFromWindow()
    }
}
