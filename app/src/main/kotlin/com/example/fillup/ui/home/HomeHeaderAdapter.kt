package com.example.fillup.ui.home

import android.content.res.ColorStateList
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.example.fillup.R
import com.example.fillup.databinding.ItemHomeHeaderBinding
import com.example.fillup.utils.DateUtils
import com.example.fillup.utils.dp
import kotlin.math.max
import kotlin.math.roundToInt

/** 홈 리스트 맨 위 한 칸: 날짜, 제목, '이번 주' 카드. ConcatAdapter 로 목록 앞에 붙인다. */
class HomeHeaderAdapter : RecyclerView.Adapter<HomeHeaderAdapter.ViewHolder>() {

    private var weekly = WeeklySummary()

    fun submit(summary: WeeklySummary) {
        if (summary == weekly) return
        weekly = summary
        notifyItemChanged(0)
    }

    override fun getItemCount() = 1

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        ViewHolder(ItemHomeHeaderBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: ViewHolder, position: Int) = holder.bind(weekly)

    class ViewHolder(private val b: ItemHomeHeaderBinding) : RecyclerView.ViewHolder(b.root) {

        private val barMaxHeight = 56.dp
        private val barMinHeight = 4.dp

        init {
            // 7개 막대와 요일 라벨은 한 번만 만든다
            val ctx = b.root.context
            val initials = ctx.getString(R.string.weekday_initials)
            repeat(7) { i ->
                b.weekBars.addView(
                    View(ctx).apply {
                        background = ContextCompat.getDrawable(ctx, R.drawable.bg_week_bar)
                        layoutParams = LinearLayout.LayoutParams(8.dp.toInt(), barMinHeight.toInt()).apply {
                            marginStart = if (i == 0) 0 else 6.dp.toInt()
                        }
                    },
                )
                b.weekLabels.addView(
                    TextView(ctx).apply {
                        text = initials[i].toString()
                        textSize = 9f
                        gravity = Gravity.CENTER
                        setTextColor(ContextCompat.getColor(ctx, R.color.white))
                        alpha = 0.6f
                        layoutParams = LinearLayout.LayoutParams(8.dp.toInt(), ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                            marginStart = if (i == 0) 0 else 6.dp.toInt()
                        }
                    },
                )
            }
        }

        fun bind(w: WeeklySummary) {
            val ctx = b.root.context
            b.date.text = DateUtils.headerDate()
            b.weekCount.text = w.thisWeek.toString()

            val diff = w.thisWeek - w.lastWeek
            b.weekDiff.text = when {
                diff > 0 -> ctx.getString(R.string.weekly_diff_up, diff)
                diff < 0 -> ctx.getString(R.string.weekly_diff_down, diff)
                else -> ctx.getString(R.string.weekly_diff_same)
            }

            val maxCount = max(1, w.perDay.maxOrNull() ?: 0)
            val primary = ContextCompat.getColor(ctx, R.color.primary)
            val muted = ContextCompat.getColor(ctx, R.color.white)
            w.perDay.forEachIndexed { i, count ->
                val bar = b.weekBars.getChildAt(i)
                val h = if (count == 0) barMinHeight else max(barMinHeight * 2, barMaxHeight * count / maxCount)
                bar.layoutParams = bar.layoutParams.apply { height = h.roundToInt() }
                // 오늘·지난 요일은 진하게, 아직 오지 않은 요일은 옅게
                bar.backgroundTintList = ColorStateList.valueOf(if (i <= w.todayIndex) primary else muted)
                bar.alpha = if (i <= w.todayIndex) 1f else 0.15f
                b.weekLabels.getChildAt(i).alpha = if (i == w.todayIndex) 1f else 0.6f
            }
        }
    }
}
