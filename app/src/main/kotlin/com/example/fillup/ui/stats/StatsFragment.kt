package com.example.fillup.ui.stats

import android.content.res.ColorStateList
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.fillup.R
import com.example.fillup.databinding.FragmentStatsBinding
import com.example.fillup.databinding.ItemStatsFocusGoalBinding
import com.example.fillup.ui.common.GoalNavigator
import com.example.fillup.utils.DateUtils
import com.example.fillup.utils.TimeFormat
import com.example.fillup.utils.dp
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.abs

/** 통계 탭: 이번 주 요약 · 요일별 차트 · 목표별 집중 시간 · 목표별 진행률 */
class StatsFragment : Fragment(R.layout.fragment_stats) {

    private val viewModel: StatsViewModel by viewModels { StatsViewModel.Factory }

    private var _binding: FragmentStatsBinding? = null
    private val binding get() = _binding!!

    private val goalAdapter = StatsGoalAdapter { stat ->
        (activity as? GoalNavigator)?.openGoalDetail(stat.goal.id)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        _binding = FragmentStatsBinding.bind(view)

        binding.goals.layoutManager = LinearLayoutManager(requireContext())
        binding.goals.adapter = goalAdapter
        binding.chart.setDayLabels(getString(R.string.stats_weekdays))
        binding.activityGrass.setWeekdayLabels(getString(R.string.stats_weekdays))
        binding.activityGrass.onDayClick = { day -> viewModel.selectActivityDay(day.date) }
        buildLegend()

        binding.btnPrev.setOnClickListener { viewModel.moveWeek(-1) }
        binding.btnNext.setOnClickListener { viewModel.moveWeek(1) }
        binding.btnThisWeek.setOnClickListener { viewModel.goThisWeek() }
        binding.modeDone.setOnClickListener { viewModel.setChartMode(ChartMode.DONE) }
        binding.modeFocus.setOnClickListener { viewModel.setChartMode(ChartMode.FOCUS) }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                viewModel.uiState.collect(::render)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshToday()
    }

    override fun onHiddenChanged(hidden: Boolean) {
        super.onHiddenChanged(hidden)
        if (!hidden) viewModel.refreshToday()
    }

    private fun render(state: StatsUiState) {
        val ctx = requireContext()
        val primary = ContextCompat.getColor(ctx, R.color.primary)

        renderActivity(state)

        // 주 선택
        binding.weekRange.text = getString(
            R.string.stats_week_range, DateUtils.monthDay(state.weekStart), DateUtils.monthDay(state.weekEnd),
        )
        binding.btnThisWeek.isVisible = !state.isCurrentWeek
        binding.btnNext.isEnabled = !state.isCurrentWeek
        binding.btnNext.alpha = if (state.isCurrentWeek) 0.3f else 1f

        // 요약
        binding.doneTotal.text = getString(R.string.stats_done_count, state.doneTotal)
        binding.doneDiff.text = diffText(
            (state.doneTotal - state.doneLastWeek).toLong(),
        ) { abs(it).toString() }
        binding.focusTotal.text = TimeFormat.short(state.focusTotal)
        binding.focusDiff.text = diffText((state.focusTotal - state.focusLastWeek) / MINUTE) {
            TimeFormat.korean(abs(it) * MINUTE)
        }

        // 차트
        renderSegment(binding.modeDone, state.chartMode == ChartMode.DONE)
        renderSegment(binding.modeFocus, state.chartMode == ChartMode.FOCUS)
        val todayIndex = if (state.isCurrentWeek) DateUtils.weekdayIndex(state.today) else -1
        val days = getString(R.string.stats_weekdays)
        when (state.chartMode) {
            ChartMode.DONE -> {
                val labels = state.donePerDay.map { it.toString() }
                binding.chart.setData(
                    values = state.donePerDay.map { it.toFloat() },
                    valueLabels = labels,
                    todayIndex = todayIndex,
                    futureFrom = state.futureFrom,
                    color = primary,
                    description = getString(
                        R.string.stats_chart_description_done,
                        days.indices.joinToString { "${days[it]} ${state.donePerDay[it]}개" },
                    ),
                )
            }
            ChartMode.FOCUS -> {
                val teal = ContextCompat.getColor(ctx, R.color.goal_teal)
                binding.chart.setData(
                    values = state.focusPerDay.map { (it / MINUTE).toFloat() },
                    valueLabels = state.focusPerDay.map(::compactMinutes),
                    todayIndex = todayIndex,
                    futureFrom = state.futureFrom,
                    color = teal,
                    description = getString(
                        R.string.stats_chart_description_focus,
                        days.indices.joinToString { "${days[it]} ${TimeFormat.korean(state.focusPerDay[it] / MINUTE * MINUTE)}" },
                    ),
                )
            }
        }

        renderFocusByGoal(state)

        // 목표별 진행률
        goalAdapter.submitList(state.goals)
        binding.goalsEmpty.isVisible = !state.isLoading && state.goals.isEmpty()
    }

    private fun renderActivity(state: StatsUiState) {
        val act = state.activity
        val selected = state.activitySelected ?: state.today
        binding.activityGrass.setData(
            days = act.days,
            selectedDate = selected,
            color = ContextCompat.getColor(requireContext(), R.color.primary),
            description = getString(R.string.activity_description, act.activeDays, act.currentStreak),
        )
        binding.activityStreak.text = if (act.currentStreak > 0) {
            getString(R.string.activity_streak, act.currentStreak)
        } else {
            getString(R.string.activity_streak_none)
        }
        binding.activitySummary.text = getString(R.string.activity_summary, act.activeDays, act.longestStreak)

        // 선택한 날 (기본: 오늘)
        val day = act.days.lastOrNull { it.date == selected }
        val date = DateUtils.monthDayWeek(selected)
        binding.activityDay.text = if (day == null || !day.isActive) {
            getString(R.string.activity_day_empty, date)
        } else {
            buildList {
                add(date)
                if (day.done > 0) add(getString(R.string.activity_day_done, day.done))
                if (day.focusMs >= ActivityModel.MIN_FOCUS_MS) add(getString(R.string.activity_day_focus, TimeFormat.short(day.focusMs)))
            }.joinToString(" · ")
        }
    }

    /** 범례 칸 5개 (회색 → 진한 색) */
    private fun buildLegend() {
        val ctx = requireContext()
        repeat(ActivityModel.MAX_LEVEL + 1) { level ->
            binding.activityLegend.addView(
                View(ctx).apply {
                    background = ContextCompat.getDrawable(ctx, R.drawable.bg_grass_cell)
                    backgroundTintList = ColorStateList.valueOf(binding.activityGrass.colorFor(level))
                },
                LinearLayout.LayoutParams(10.dp.toInt(), 10.dp.toInt()).apply { marginStart = 2.dp.toInt() },
            )
        }
    }

    private fun renderFocusByGoal(state: StatsUiState) {
        val ctx = requireContext()
        val container = binding.focusGoals
        val items = state.focusByGoal
        val maxMs = items.maxOfOrNull { it.ms } ?: 0L
        val muted = ContextCompat.getColor(ctx, R.color.text_muted)

        // 줄 수만 맞추고 재사용
        while (container.childCount > items.size) container.removeViewAt(container.childCount - 1)
        while (container.childCount < items.size) {
            ItemStatsFocusGoalBinding.inflate(LayoutInflater.from(ctx), container, true)
        }
        items.forEachIndexed { i, item ->
            val row = ItemStatsFocusGoalBinding.bind(container.getChildAt(i))
            val color = item.color ?: muted
            val name = item.name ?: getString(R.string.stats_focus_no_goal)
            row.name.text = name
            row.time.text = TimeFormat.short(item.ms)
            row.dot.backgroundTintList = ColorStateList.valueOf(color)
            row.bar.setIndicatorColor(color)
            row.bar.setProgressCompat(if (maxMs == 0L) 0 else (item.ms * 1000 / maxMs).toInt(), true)
            row.root.contentDescription = "$name, ${TimeFormat.korean(item.ms / MINUTE * MINUTE)}"
        }
        binding.focusEmpty.isVisible = !state.isLoading && items.isEmpty()
    }

    private fun renderSegment(view: TextView, selected: Boolean) {
        val ctx = requireContext()
        view.isSelected = selected
        view.background = if (selected) ContextCompat.getDrawable(ctx, R.drawable.bg_segment_selected) else null
        view.setTextColor(ContextCompat.getColor(ctx, if (selected) R.color.text_primary else R.color.text_muted))
    }

    private fun diffText(diff: Long, format: (Long) -> String): String = when {
        diff > 0 -> getString(R.string.stats_diff_up, format(diff))
        diff < 0 -> getString(R.string.stats_diff_down, format(diff))
        else -> getString(R.string.stats_diff_same)
    }

    /** 막대 위 라벨: 25m / 1.5h */
    private fun compactMinutes(ms: Long): String {
        val minutes = ms / MINUTE
        return when {
            minutes <= 0 -> ""
            minutes < 60 -> "${minutes}m"
            else -> String.format(Locale.US, "%.1fh", minutes / 60f).replace(".0h", "h")
        }
    }

    override fun onDestroyView() {
        binding.goals.adapter = null
        _binding = null
        super.onDestroyView()
    }

    private companion object {
        const val MINUTE = 60_000L
    }
}
