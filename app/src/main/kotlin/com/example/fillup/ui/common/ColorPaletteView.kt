package com.example.fillup.ui.common

import android.content.Context
import android.content.res.ColorStateList
import android.util.AttributeSet
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import androidx.annotation.ColorInt
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.isVisible
import com.example.fillup.R
import com.example.fillup.utils.GoalColors
import com.example.fillup.utils.dp

/**
 * 목표 색상 팔레트 (5열 × 2행).
 * 스크린리더가 각 색을 읽을 수 있도록 Canvas 대신 자식 View 로 구성한다.
 */
class ColorPaletteView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : LinearLayout(context, attrs) {

    fun interface OnColorSelectedListener {
        fun onColorSelected(@ColorInt color: Int)
    }

    var onColorSelectedListener: OnColorSelectedListener? = null

    @ColorInt
    var selectedColor: Int? = null
        private set

    private val colors = GoalColors.palette
    private val swatches = mutableListOf<Swatch>()

    private class Swatch(val root: View, val ring: View, val check: View, @param:ColorInt val color: Int)

    init {
        orientation = VERTICAL
        val names = resources.getStringArray(R.array.goal_color_names)
        colors.chunked(COLUMNS).forEachIndexed { rowIndex, rowColors ->
            val row = LinearLayout(context).apply {
                orientation = HORIZONTAL
                layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                    if (rowIndex > 0) topMargin = 8.dp.toInt()
                }
            }
            rowColors.forEachIndexed { i, color ->
                val swatch = createSwatch(color, names.getOrNull(rowIndex * COLUMNS + i).orEmpty())
                swatches += swatch
                row.addView(
                    FrameLayout(context).apply { addView(swatch.root) },
                    LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f),
                )
            }
            addView(row)
        }
    }

    fun setSelectedColor(@ColorInt color: Int) {
        if (selectedColor == color) return
        selectedColor = color
        swatches.forEach { s ->
            val selected = s.color == color
            s.ring.isVisible = selected
            s.check.isVisible = selected
            s.root.isSelected = selected
            ViewCompat.setStateDescription(
                s.root,
                if (selected) context.getString(R.string.state_selected) else null,
            )
        }
    }

    private fun createSwatch(@ColorInt color: Int, name: String): Swatch {
        val tint = ColorStateList.valueOf(color)
        val size = SWATCH_SIZE.dp.toInt()

        val ring = View(context).apply {
            background = ContextCompat.getDrawable(context, R.drawable.bg_swatch_ring)
            backgroundTintList = tint
            isVisible = false
        }
        val fill = View(context).apply {
            background = ContextCompat.getDrawable(context, R.drawable.bg_dot)
            backgroundTintList = tint
        }
        val check = ImageView(context).apply {
            setImageResource(R.drawable.ic_check)
            imageTintList = ColorStateList.valueOf(ContextCompat.getColor(context, R.color.white))
            isVisible = false
        }
        val root = FrameLayout(context).apply {
            layoutParams = FrameLayout.LayoutParams(size, size, Gravity.CENTER_HORIZONTAL)
            contentDescription = name
            isClickable = true
            isFocusable = true
            addView(ring, FrameLayout.LayoutParams(size, size))
            val inner = (size - 12.dp).toInt()
            addView(fill, FrameLayout.LayoutParams(inner, inner, Gravity.CENTER))
            addView(check, FrameLayout.LayoutParams(20.dp.toInt(), 20.dp.toInt(), Gravity.CENTER))
            setOnClickListener {
                setSelectedColor(color)
                onColorSelectedListener?.onColorSelected(color)
            }
        }
        return Swatch(root, ring, check, color)
    }

    private companion object {
        const val COLUMNS = 5
        const val SWATCH_SIZE = 44
    }
}
