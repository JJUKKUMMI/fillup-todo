package com.example.fillup.ui.common

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import androidx.annotation.ColorInt
import androidx.core.content.ContextCompat
import com.example.fillup.R
import com.example.fillup.utils.dp

/**
 * 집중 타이머의 '칸 채우기' 바. 같은 너비의 둥근 칸 N개를 그리고
 * 진행률만큼 왼쪽부터 채운다 (마지막 칸은 부분적으로 채움).
 */
class TickBarView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ContextCompat.getColor(context, R.color.primary) }
    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ContextCompat.getColor(context, R.color.progress_bg) }
    private val rect = RectF()
    private val gap = 3.dp
    private val radius = 3.dp

    private var cells = 25
    private var fraction = 0f

    fun setProgress(cellCount: Int, progress: Float, @ColorInt color: Int = fillPaint.color) {
        val newCells = cellCount.coerceAtLeast(1)
        val newFraction = progress.coerceIn(0f, 1f)
        if (newCells == cells && newFraction == fraction && color == fillPaint.color) return
        cells = newCells
        fraction = newFraction
        fillPaint.color = color
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val left = paddingLeft.toFloat()
        val top = paddingTop.toFloat()
        val bottom = (height - paddingBottom).toFloat()
        val totalWidth = width - paddingLeft - paddingRight
        val cellWidth = (totalWidth - gap * (cells - 1)) / cells
        if (cellWidth <= 0f) return

        val filledCells = fraction * cells
        for (i in 0 until cells) {
            val x = left + i * (cellWidth + gap)
            rect.set(x, top, x + cellWidth, bottom)
            canvas.drawRoundRect(rect, radius, radius, trackPaint)
            val fill = (filledCells - i).coerceIn(0f, 1f)
            if (fill > 0f) {
                rect.set(x, top, x + cellWidth * fill, bottom)
                canvas.drawRoundRect(rect, radius, radius, fillPaint)
            }
        }
    }
}
