package com.example.fillup.ui.common

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import androidx.annotation.ColorInt
import androidx.core.content.withStyledAttributes
import com.example.fillup.R
import com.example.fillup.utils.GoalProgress
import com.example.fillup.utils.ProgressCell
import com.example.fillup.utils.dp
import com.example.fillup.utils.sp
import kotlin.math.max
import kotlin.math.min

/**
 * FillUp 의 핵심 진행률 바.
 *
 * - 바 전체를 챕터 수만큼 **같은 너비**로 나눈다 (목표 진행률 = 챕터 평균이므로).
 * - 챕터 사이: 흰색 실선 2dp
 * - 챕터 내부: 할 일 수만큼 나누고 흰색 점선 1dp (대시/간격 4dp)
 * - 완료된 할 일의 칸만 목표 색상으로 채운다 (왼쪽부터 채우지 않음).
 * - 오른쪽에 퍼센트 텍스트를 고정 표시한다.
 * - 칸을 탭하면 [onCellClickListener] 로 해당 챕터/할 일을 알려준다.
 */
class FillProgressBar @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
) : View(context, attrs, defStyleAttr) {

    fun interface OnCellClickListener {
        fun onCellClick(cell: ProgressCell)
    }

    var onCellClickListener: OnCellClickListener? = null

    private var progress: GoalProgress = GoalProgress.EMPTY

    @ColorInt private var fillColor: Int = Color.parseColor("#6366F1")
    @ColorInt private var trackColor: Int = Color.parseColor("#E9E7E3")
    @ColorInt private var dividerColor: Int = Color.WHITE
    @ColorInt private var percentColor: Int? = null

    private var barHeight = 32.dp
    private var maxCornerRadius = 16.dp
    private var showPercent = true
    private val percentGap = 10.dp

    private val chapterDividerWidth = 2.dp
    private val todoDividerWidth = 1.dp
    private val dashLength = 4.dp
    private val dashGap = 4.dp

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        textAlign = Paint.Align.RIGHT
        textSize = 14.sp
    }

    private val barRect = RectF()
    private val clipPath = Path()
    private val tmpRect = RectF()

    init {
        context.withStyledAttributes(attrs, R.styleable.FillProgressBar, defStyleAttr) {
            barHeight = getDimension(R.styleable.FillProgressBar_fpb_barHeight, barHeight)
            maxCornerRadius = getDimension(R.styleable.FillProgressBar_fpb_cornerRadius, maxCornerRadius)
            fillColor = getColor(R.styleable.FillProgressBar_fpb_fillColor, fillColor)
            trackColor = getColor(R.styleable.FillProgressBar_fpb_trackColor, trackColor)
            dividerColor = getColor(R.styleable.FillProgressBar_fpb_dividerColor, dividerColor)
            showPercent = getBoolean(R.styleable.FillProgressBar_fpb_showPercent, showPercent)
            textPaint.textSize = getDimension(R.styleable.FillProgressBar_fpb_percentTextSize, textPaint.textSize)
            if (hasValue(R.styleable.FillProgressBar_fpb_percentTextColor)) {
                percentColor = getColor(R.styleable.FillProgressBar_fpb_percentTextColor, 0)
            }
        }
        trackPaint.color = trackColor
        dividerPaint.color = dividerColor
        applyFillColor()
        updateContentDescription()
    }

    // ── public API ──────────────────────────────────────────

    fun setProgress(progress: GoalProgress, @ColorInt color: Int = fillColor) {
        val changed = this.progress != progress || fillColor != color
        this.progress = progress
        fillColor = color
        applyFillColor()
        updateContentDescription()
        if (changed) invalidate()
    }

    fun setShowPercent(show: Boolean) {
        if (showPercent == show) return
        showPercent = show
        requestLayout()
        invalidate()
    }

    // ── measure / layout ───────────────────────────────────

    private fun percentReservedWidth(): Float =
        if (showPercent) textPaint.measureText("100%") + percentGap else 0f

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val textHeight = if (showPercent) textPaint.fontMetrics.run { descent - ascent } else 0f
        val desiredHeight = (max(barHeight, textHeight) + paddingTop + paddingBottom).toInt()
        val desiredWidth = (percentReservedWidth() + 120.dp + paddingLeft + paddingRight).toInt()
        setMeasuredDimension(
            resolveSize(desiredWidth, widthMeasureSpec),
            resolveSize(desiredHeight, heightMeasureSpec),
        )
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        val contentTop = paddingTop.toFloat()
        val contentHeight = h - paddingTop - paddingBottom
        val barH = min(barHeight, contentHeight.toFloat())
        val top = contentTop + (contentHeight - barH) / 2f
        barRect.set(
            paddingLeft.toFloat(),
            top,
            w - paddingRight - percentReservedWidth(),
            top + barH,
        )
        val radius = min(maxCornerRadius, barH / 2f)
        clipPath.reset()
        clipPath.addRoundRect(barRect, radius, radius, Path.Direction.CW)
    }

    // ── draw ───────────────────────────────────────────────

    override fun onDraw(canvas: Canvas) {
        if (barRect.width() <= 0f) return

        canvas.save()
        canvas.clipPath(clipPath)
        canvas.drawRect(barRect, trackPaint)

        val segments = progress.segments
        if (segments.isNotEmpty()) {
            val chapterWidth = barRect.width() / segments.size

            // 1) 완료된 칸 채우기
            segments.forEachIndexed { i, segment ->
                val chapterLeft = barRect.left + i * chapterWidth
                val cellWidth = chapterWidth / segment.cells.size
                segment.cells.forEachIndexed { j, cell ->
                    if (cell.filled) {
                        tmpRect.set(
                            chapterLeft + j * cellWidth, barRect.top,
                            chapterLeft + (j + 1) * cellWidth, barRect.bottom,
                        )
                        canvas.drawRect(tmpRect, fillPaint)
                    }
                }
            }

            // 2) 챕터 내부 할 일 구분: 점선 1dp
            segments.forEachIndexed { i, segment ->
                val chapterLeft = barRect.left + i * chapterWidth
                val cellWidth = chapterWidth / segment.cells.size
                for (j in 1 until segment.cells.size) {
                    drawDashedDivider(canvas, chapterLeft + j * cellWidth)
                }
            }

            // 3) 챕터 구분: 실선 2dp
            for (i in 1 until segments.size) {
                val x = barRect.left + i * chapterWidth
                canvas.drawRect(
                    x - chapterDividerWidth / 2f, barRect.top,
                    x + chapterDividerWidth / 2f, barRect.bottom,
                    dividerPaint,
                )
            }
        }
        canvas.restore()

        if (showPercent) {
            val fm = textPaint.fontMetrics
            val baseline = barRect.centerY() - (fm.ascent + fm.descent) / 2f
            canvas.drawText("${progress.percent}%", (width - paddingRight).toFloat(), baseline, textPaint)
        }
    }

    /**
     * DashPathEffect 는 일부 하드웨어 가속 환경에서 선(line)에 적용되지 않으므로
     * 짧은 사각형을 직접 반복해서 그린다. 바 중앙을 기준으로 대칭 배치.
     */
    private fun drawDashedDivider(canvas: Canvas, x: Float) {
        val half = todoDividerWidth / 2f
        val step = dashLength + dashGap
        val count = ((barRect.height() + dashGap) / step).toInt().coerceAtLeast(1)
        val used = count * step - dashGap
        var y = barRect.top + (barRect.height() - used) / 2f
        repeat(count) {
            canvas.drawRect(x - half, y, x + half, y + dashLength, dividerPaint)
            y += step
        }
    }

    // ── touch ──────────────────────────────────────────────

    @SuppressLint("ClickableViewAccessibility") // performClick() 은 ACTION_UP 에서 호출
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (onCellClickListener == null) return super.onTouchEvent(event)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> return true
            MotionEvent.ACTION_UP -> {
                val cell = findCellAt(event.x, event.y)
                if (cell != null) {
                    performClick()
                    onCellClickListener?.onCellClick(cell)
                    return true
                }
            }
        }
        return super.onTouchEvent(event)
    }

    override fun performClick(): Boolean = super.performClick()

    /** 바 영역 안 (x, y) 에 해당하는 칸. 바깥이면 null */
    fun findCellAt(x: Float, y: Float): ProgressCell? {
        val segments = progress.segments
        if (segments.isEmpty()) return null
        // 세로로는 조금 여유를 두어 작은 바도 쉽게 누를 수 있게 한다
        val slop = 8.dp
        if (x < barRect.left || x >= barRect.right) return null
        if (y < barRect.top - slop || y > barRect.bottom + slop) return null

        val chapterWidth = barRect.width() / segments.size
        val chapterIndex = ((x - barRect.left) / chapterWidth).toInt().coerceIn(0, segments.lastIndex)
        val segment = segments[chapterIndex]
        val cellWidth = chapterWidth / segment.cells.size
        val cellIndex = ((x - barRect.left - chapterIndex * chapterWidth) / cellWidth)
            .toInt().coerceIn(0, segment.cells.lastIndex)
        return segment.cells[cellIndex]
    }

    // ── helpers ────────────────────────────────────────────

    private fun applyFillColor() {
        fillPaint.color = fillColor
        textPaint.color = percentColor ?: fillColor
    }

    private fun updateContentDescription() {
        contentDescription = context.getString(
            R.string.progress_content_description,
            progress.percent, progress.doneCells, progress.totalCells,
        )
    }
}
