package com.example.fillup.ui.today

import android.content.res.ColorStateList
import android.graphics.Color
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.fillup.R
import com.example.fillup.data.model.Todo
import com.example.fillup.data.model.TodoWithContext
import com.example.fillup.databinding.FragmentTodayBinding
import com.example.fillup.databinding.ItemWeekDayBinding
import com.example.fillup.ui.common.tabSnackbar
import com.example.fillup.ui.todo.TodoDetailBottomSheet
import com.example.fillup.utils.DateUtils
import kotlinx.coroutines.launch

/** 오늘 탭: 이번 주 요일 줄 + 기한 초과 / 오늘 마감 / 완료 */
class TodayFragment : Fragment(R.layout.fragment_today) {

    private val viewModel: TodayViewModel by viewModels { TodayViewModel.Factory }

    private var _binding: FragmentTodayBinding? = null
    private val binding get() = _binding!!

    private val dayViews = mutableListOf<ItemWeekDayBinding>()
    private var lastRenderedDate: Long? = null
    private val adapter = TodayAdapter(
        onCheck = { viewModel.toggleCompleted(it.todo) },
        onClick = ::openTodoDetail,
        onSectionClick = { viewModel.toggleSection(it) },
    )

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        _binding = FragmentTodayBinding.bind(view)
        binding.recycler.layoutManager = LinearLayoutManager(requireContext())
        binding.recycler.adapter = adapter
        binding.recycler.itemAnimator?.changeDuration = 120

        val initials = getString(R.string.weekday_initials)
        dayViews.clear()
        repeat(7) { i ->
            val day = ItemWeekDayBinding.inflate(LayoutInflater.from(requireContext()), binding.week, false)
            day.weekday.text = initials[i].toString()
            binding.week.addView(day.root)
            dayViews += day
        }

        binding.btnPrevWeek.setOnClickListener { viewModel.moveWeek(-1) }
        binding.btnNextWeek.setOnClickListener { viewModel.moveWeek(1) }
        binding.btnToday.setOnClickListener { viewModel.goToday() }

        childFragmentManager.setFragmentResultListener(
            TodoDetailBottomSheet.REQUEST_KEY, viewLifecycleOwner,
        ) { _, result ->
            val todoId = result.getLong(TodoDetailBottomSheet.RESULT_DELETE_TODO_ID)
            adapter.currentList
                .firstNotNullOfOrNull { (it as? TodayItem.Todo)?.item?.todo?.takeIf { t -> t.id == todoId } }
                ?.let(::deleteWithUndo)
        }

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

    private fun render(state: TodayUiState) {
        binding.subtitle.text = DateUtils.monthDayWeekLong(state.selected)
        renderWeek(state)
        if (state.isLoading) return
        // 날짜를 바꾸면 이전 날짜 목록의 위치에 맞춰 스크롤되지 않도록 맨 위로
        val dateChanged = state.selected != lastRenderedDate
        lastRenderedDate = state.selected
        adapter.submitList(TodayItem.from(state)) {
            if (dateChanged) binding.recycler.scrollToPosition(0)
        }
    }

    private fun renderWeek(state: TodayUiState) {
        val ctx = requireContext()
        binding.weekRange.text = TodaySections.weekRangeLabel(state.weekStart)
        binding.btnToday.isVisible = !state.isCurrentWeek || state.selected != state.today
        val primary = ContextCompat.getColor(ctx, R.color.primary)
        val textPrimary = ContextCompat.getColor(ctx, R.color.text_primary)
        val white = ContextCompat.getColor(ctx, R.color.white)
        state.week.forEachIndexed { i, day ->
            val v = dayViews.getOrNull(i) ?: return@forEachIndexed
            v.day.text = DateUtils.dayOfMonth(day.date).toString()
            v.day.backgroundTintList = ColorStateList.valueOf(if (day.isSelected) primary else Color.TRANSPARENT)
            v.day.setTextColor(
                when {
                    day.isSelected -> white
                    day.isToday -> primary
                    else -> textPrimary
                },
            )
            v.dot.visibility = if (day.hasDue) View.VISIBLE else View.INVISIBLE
            val label = DateUtils.monthDayWeekLong(day.date)
            v.root.contentDescription = if (day.isToday) getString(R.string.weekday_today_description, label) else label
            v.root.isSelected = day.isSelected
            v.root.setOnClickListener { viewModel.selectDate(day.date) }
        }
    }

    private fun openTodoDetail(item: TodoWithContext) {
        if (childFragmentManager.findFragmentByTag(TodoDetailBottomSheet.TAG) != null) return
        TodoDetailBottomSheet.newInstance(
            todoId = item.todo.id,
            chapterLabel = getString(R.string.today_context, item.goalTitle, item.chapterTitle),
            color = item.goalColor,
        ).show(childFragmentManager, TodoDetailBottomSheet.TAG)
    }

    private fun deleteWithUndo(todo: Todo) {
        viewModel.deleteTodo(todo)
        tabSnackbar(getString(R.string.todo_deleted), UNDO_DURATION_MS)
            .setAction(R.string.action_undo) { viewModel.restoreTodo(todo) }
            .show()
    }

    override fun onDestroyView() {
        binding.recycler.adapter = null
        dayViews.clear()
        _binding = null
        super.onDestroyView()
    }

    private companion object {
        const val UNDO_DURATION_MS = 5_000
    }
}
