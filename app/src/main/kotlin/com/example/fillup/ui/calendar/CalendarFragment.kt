package com.example.fillup.ui.calendar

import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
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
import com.example.fillup.data.model.Todo
import com.example.fillup.databinding.FragmentCalendarBinding
import com.example.fillup.databinding.ItemCalendarDayBinding
import com.example.fillup.ui.common.tabSnackbar
import com.example.fillup.ui.todo.TodoDetailBottomSheet
import com.example.fillup.utils.DateUtils
import com.example.fillup.utils.dp
import com.google.android.material.datepicker.MaterialDatePicker
import kotlinx.coroutines.launch

/** 캘린더 탭 (시안 09): 월간 달력 + 선택한 날의 할 일·일정 */
class CalendarFragment : Fragment(R.layout.fragment_calendar) {

    private val viewModel: CalendarViewModel by viewModels { CalendarViewModel.Factory }

    private var _binding: FragmentCalendarBinding? = null
    private val binding get() = _binding!!

    /** 6줄 × 7칸을 한 번만 만들고 재사용 */
    private val rows = mutableListOf<LinearLayout>()
    private val cellViews = mutableListOf<ItemCalendarDayBinding>()

    private val adapter = CalendarEntryAdapter(
        onCheck = { entry ->
            when (entry) {
                is CalendarEntry.TodoEntry -> viewModel.toggleTodo(entry.item.todo)
                is CalendarEntry.EventEntry -> viewModel.toggleEvent(entry.item.event)
            }
        },
        onClick = ::openEntry,
    )

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        _binding = FragmentCalendarBinding.bind(view)
        buildWeekdayHeader()
        buildGrid()

        binding.entries.layoutManager = LinearLayoutManager(requireContext())
        binding.entries.adapter = adapter
        binding.entries.itemAnimator?.changeDuration = 120

        binding.btnPrev.setOnClickListener { viewModel.moveMonth(-1) }
        binding.btnNext.setOnClickListener { viewModel.moveMonth(1) }
        binding.btnToday.setOnClickListener { viewModel.goToday() }
        // 연·월 제목을 누르면 날짜를 골라 바로 이동
        binding.month.setOnClickListener { openDatePicker() }
        (childFragmentManager.findFragmentByTag(TAG_DATE_PICKER) as? MaterialDatePicker<*>)?.let(::attachDateListener)
        binding.btnAddEvent.setOnClickListener {
            if (childFragmentManager.findFragmentByTag(EventSheet.TAG) != null) return@setOnClickListener
            EventSheet.newEvent(viewModel.uiState.value.selected).show(childFragmentManager, EventSheet.TAG)
        }

        // 할 일 상세에서 '삭제' → 되돌리기 가능하게
        childFragmentManager.setFragmentResultListener(
            TodoDetailBottomSheet.REQUEST_KEY, viewLifecycleOwner,
        ) { _, result ->
            val todoId = result.getLong(TodoDetailBottomSheet.RESULT_DELETE_TODO_ID)
            adapter.currentList
                .firstNotNullOfOrNull { (it as? CalendarEntry.TodoEntry)?.item?.todo?.takeIf { t -> t.id == todoId } }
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

    private fun openDatePicker() {
        if (childFragmentManager.findFragmentByTag(TAG_DATE_PICKER) != null) return
        val picker = MaterialDatePicker.Builder.datePicker()
            .setTitleText(R.string.calendar_jump)
            .setSelection(DateUtils.localMidnightToUtc(viewModel.uiState.value.selected))
            .build()
        attachDateListener(picker)
        picker.show(childFragmentManager, TAG_DATE_PICKER)
    }

    private fun attachDateListener(picker: MaterialDatePicker<*>) {
        picker.addOnPositiveButtonClickListener { selection ->
            (selection as? Long)?.let { viewModel.select(DateUtils.utcToLocalMidnight(it)) }
        }
    }

    private fun buildWeekdayHeader() {
        val ctx = requireContext()
        val names = getString(R.string.calendar_weekdays)
        names.forEachIndexed { i, ch ->
            binding.weekdays.addView(
                TextView(ctx).apply {
                    text = ch.toString()
                    gravity = Gravity.CENTER
                    textSize = 12f
                    setTextColor(weekdayColor(i, muted = true))
                    importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                },
                LinearLayout.LayoutParams(0, 28.dp.toInt(), 1f),
            )
        }
    }

    private fun buildGrid() {
        rows.clear()
        cellViews.clear()
        repeat(MAX_ROWS) {
            val row = LinearLayout(requireContext()).apply { orientation = LinearLayout.HORIZONTAL }
            repeat(7) {
                val cell = ItemCalendarDayBinding.inflate(LayoutInflater.from(requireContext()), row, false)
                row.addView(cell.root)
                cellViews += cell
            }
            binding.grid.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            rows += row
        }
    }

    private fun render(state: CalendarUiState) {
        val ctx = requireContext()
        binding.month.text = DateUtils.yearMonth(state.monthStart)
        binding.btnToday.isVisible = state.selected != state.today ||
            state.monthStart != DateUtils.startOfMonth(state.today)
        binding.selectedDate.text = DateUtils.monthDayWeekday(state.selected)

        // 날짜 칸
        val usedRows = state.cells.size / 7
        rows.forEachIndexed { i, row -> row.isVisible = i < usedRows }
        val primary = ContextCompat.getColor(ctx, R.color.primary)
        state.cells.forEachIndexed { i, cell ->
            val v = cellViews.getOrNull(i) ?: return@forEachIndexed
            v.day.text = cell.dayOfMonth.toString()
            v.day.backgroundTintList = ColorStateList.valueOf(if (cell.isSelected) primary else Color.TRANSPARENT)
            v.day.setTextColor(
                when {
                    cell.isSelected -> ContextCompat.getColor(ctx, R.color.white)
                    cell.isToday -> primary
                    else -> weekdayColor(cell.weekday, muted = !cell.inMonth)
                },
            )
            v.day.setTypeface(null, if (cell.isToday || cell.isSelected) Typeface.BOLD else Typeface.NORMAL)
            v.root.alpha = if (cell.inMonth) 1f else 0.35f

            v.dots.removeAllViews()
            cell.dotColors.forEach { color ->
                v.dots.addView(
                    View(ctx).apply {
                        background = ContextCompat.getDrawable(ctx, R.drawable.bg_dot)
                        backgroundTintList = ColorStateList.valueOf(color)
                    },
                    LinearLayout.LayoutParams(5.dp.toInt(), 5.dp.toInt()).apply { marginStart = 1.dp.toInt(); marginEnd = 1.dp.toInt() },
                )
            }
            val label = DateUtils.monthDayWeekday(cell.date)
            v.root.contentDescription = if (cell.dotColors.isEmpty()) label
            else getString(R.string.calendar_day_description, label, cell.dotColors.size)
            v.root.isSelected = cell.isSelected
            v.root.setOnClickListener { viewModel.select(cell.date) }
        }

        // 범례
        binding.legend.removeAllViews()
        state.legend.forEach { item ->
            binding.legend.addView(
                TextView(ctx).apply {
                    text = item.name
                    textSize = 11f
                    setTextColor(item.color)
                    // 이름이 길면 한 줄 안에서 말줄임
                    maxLines = 1
                    ellipsize = android.text.TextUtils.TruncateAt.END
                    maxWidth = 150.dp.toInt()
                    compoundDrawablePadding = 4.dp.toInt()
                    // WithIntrinsicBounds 는 크기 없는 도형(bg_dot)을 0 크기로 만들어 버리므로 직접 지정한 bounds 사용
                    setCompoundDrawablesRelative(
                        ContextCompat.getDrawable(ctx, R.drawable.bg_dot)?.mutate()?.apply {
                            setTint(item.color)
                            setBounds(0, 0, 6.dp.toInt(), 6.dp.toInt())
                        },
                        null, null, null,
                    )
                },
                ViewGroup.MarginLayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT),
            )
        }

        // 선택한 날의 목록
        adapter.today = state.today
        adapter.submitList(state.entries)
        binding.empty.isVisible = !state.isLoading && state.entries.isEmpty()
    }

    /** 일요일은 빨강, 토요일은 파랑 (흐리게 = 지난/다음 달) */
    private fun weekdayColor(weekday: Int, muted: Boolean): Int {
        val res = when (weekday) {
            0 -> R.color.goal_rose
            6 -> R.color.goal_blue
            else -> if (muted) R.color.text_muted else R.color.text_primary
        }
        return ContextCompat.getColor(requireContext(), res)
    }

    private fun openEntry(entry: CalendarEntry) {
        when (entry) {
            is CalendarEntry.TodoEntry -> {
                if (childFragmentManager.findFragmentByTag(TodoDetailBottomSheet.TAG) != null) return
                val item = entry.item
                TodoDetailBottomSheet.newInstance(
                    todoId = item.todo.id,
                    chapterLabel = getString(R.string.today_context, item.goalTitle, item.chapterTitle),
                    color = item.goalColor,
                ).show(childFragmentManager, TodoDetailBottomSheet.TAG)
            }
            is CalendarEntry.EventEntry -> {
                if (childFragmentManager.findFragmentByTag(EventSheet.TAG) != null) return
                EventSheet.edit(entry.item.event).show(childFragmentManager, EventSheet.TAG)
            }
        }
    }

    private fun deleteWithUndo(todo: Todo) {
        viewModel.deleteTodo(todo)
        tabSnackbar(getString(R.string.todo_deleted), UNDO_DURATION_MS)
            .setAction(R.string.action_undo) { viewModel.restoreTodo(todo) }
            .show()
    }

    override fun onDestroyView() {
        binding.entries.adapter = null
        rows.clear()
        cellViews.clear()
        _binding = null
        super.onDestroyView()
    }

    private companion object {
        const val MAX_ROWS = 6
        const val UNDO_DURATION_MS = 5_000
        const val TAG_DATE_PICKER = "calendar_jump_picker"
    }
}
