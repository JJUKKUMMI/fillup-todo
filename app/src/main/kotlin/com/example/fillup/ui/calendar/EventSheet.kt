package com.example.fillup.ui.calendar

import android.content.res.ColorStateList
import android.os.Bundle
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.ArrayAdapter
import android.widget.Filter
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.example.fillup.FillUpApp
import com.example.fillup.R
import com.example.fillup.data.model.CalendarEvent
import com.example.fillup.data.model.EventType
import com.example.fillup.databinding.SheetEventBinding
import com.example.fillup.ui.common.showConfirmDialog
import com.example.fillup.utils.DateUtils
import com.example.fillup.utils.hideKeyboard
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.google.android.material.datepicker.MaterialDatePicker
import kotlinx.coroutines.launch

/** 일정 추가·수정 (시안 10: 이름 · 날짜 · 연결할 목표 · 유형 · D-Day 표시) */
class EventSheet : BottomSheetDialogFragment(R.layout.sheet_event) {

    private var _binding: SheetEventBinding? = null
    private val binding get() = _binding!!

    private val app get() = requireActivity().application as FillUpApp

    /** 수정 중인 일정 (새 일정이면 null) */
    private var editing: CalendarEvent? = null
    private var date: Long = 0
    private var goalId: Long? = null
    private var goals: List<Pair<Long, String>> = emptyList()
    private var goalColors: Map<Long, Int> = emptyMap()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val args = requireArguments()
        editing = args.getEvent()
        date = savedInstanceState?.getLong(STATE_DATE) ?: editing?.date ?: args.getLong(ARG_DATE)
        goalId = if (savedInstanceState != null) {
            savedInstanceState.getLong(STATE_GOAL, NONE).takeIf { it != NONE }
        } else {
            editing?.goalId
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putLong(STATE_DATE, date)
        outState.putLong(STATE_GOAL, goalId ?: NONE)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        _binding = SheetEventBinding.bind(view)
        val event = editing
        binding.sheetTitle.setText(if (event == null) R.string.event_new_title else R.string.event_edit_title)
        binding.btnDelete.isVisible = event != null

        if (savedInstanceState == null) {
            binding.inputTitle.setText(event?.title)
            binding.typeGroup.check(
                when (event?.type ?: EventType.EXAM) {
                    EventType.EXAM -> R.id.chip_exam
                    EventType.ASSIGNMENT -> R.id.chip_assignment
                    EventType.OTHER -> R.id.chip_other
                },
            )
            binding.switchDday.isChecked = event?.showDday ?: true
        }

        renderDate()
        binding.date.setOnClickListener { openDatePicker() }
        (childFragmentManager.findFragmentByTag(TAG_DATE) as? MaterialDatePicker<*>)?.let(::attachDateListener)

        binding.inputTitle.doAfterTextChanged { binding.layoutTitle.error = null }
        // 이름 입력 후 '완료'를 누르면 키보드를 내려 아래 항목(날짜·목표·유형)이 보이게
        binding.inputTitle.setOnEditorActionListener { _, actionId, _ ->
            if (actionId != EditorInfo.IME_ACTION_DONE) return@setOnEditorActionListener false
            binding.inputTitle.hideKeyboard()
            binding.inputTitle.clearFocus()
            true
        }
        binding.inputGoal.setOnItemClickListener { _, _, position, _ ->
            goalId = if (position == 0) null else goals[position - 1].first
            renderGoal()
        }
        binding.btnSave.setOnClickListener { save() }
        binding.btnCancel.setOnClickListener { dismiss() }
        binding.btnDelete.setOnClickListener { confirmDelete() }

        // 연결할 목표 목록
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                app.repository.observeActiveGoals().collect { list ->
                    goals = list.map { it.goal.id to it.goal.title }
                    goalColors = list.associate { it.goal.id to it.goal.color }
                    if (goalId != null && goalId !in goalColors) goalId = null // 지워진 목표
                    val names = listOf(getString(R.string.event_goal_none)) + goals.map { it.second }
                    binding.inputGoal.setAdapter(NoFilterAdapter(names))
                    renderGoal()
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        (dialog as? BottomSheetDialog)?.behavior?.apply {
            state = BottomSheetBehavior.STATE_EXPANDED
            skipCollapsed = true
        }
    }

    private fun renderDate() {
        binding.date.text = DateUtils.fullDate(date)
    }

    private fun renderGoal() {
        val name = goals.firstOrNull { it.first == goalId }?.second ?: getString(R.string.event_goal_none)
        binding.inputGoal.setText(name, false)
        val color = goalId?.let { goalColors[it] } ?: ContextCompat.getColor(requireContext(), R.color.text_muted)
        binding.layoutGoal.setStartIconTintList(ColorStateList.valueOf(color))
    }

    private fun openDatePicker() {
        if (childFragmentManager.findFragmentByTag(TAG_DATE) != null) return
        val picker = MaterialDatePicker.Builder.datePicker()
            .setTitleText(R.string.event_field_date)
            .setSelection(DateUtils.localMidnightToUtc(date))
            .build()
        attachDateListener(picker)
        picker.show(childFragmentManager, TAG_DATE)
    }

    private fun attachDateListener(picker: MaterialDatePicker<*>) {
        picker.addOnPositiveButtonClickListener { selection ->
            (selection as? Long)?.let {
                date = DateUtils.utcToLocalMidnight(it)
                renderDate()
            }
        }
    }

    private fun selectedType(): EventType = when (binding.typeGroup.checkedChipId) {
        R.id.chip_assignment -> EventType.ASSIGNMENT
        R.id.chip_other -> EventType.OTHER
        else -> EventType.EXAM
    }

    private fun save() {
        val title = binding.inputTitle.text?.toString()?.trim().orEmpty()
        if (title.isEmpty()) {
            binding.layoutTitle.error = getString(R.string.event_error_name)
            binding.inputTitle.requestFocus()
            return
        }
        val base = editing ?: CalendarEvent(title = title, date = date)
        val event = base.copy(
            title = title,
            date = date,
            goalId = goalId,
            type = selectedType(),
            showDday = binding.switchDday.isChecked,
        )
        // 시트가 닫혀도 저장이 끝나도록 앱 범위에서 실행
        val repository = app.repository
        app.appScope.launch {
            if (editing == null) repository.addEvent(event) else repository.updateEvent(event)
        }
        dismiss()
    }

    private fun confirmDelete() {
        val event = editing ?: return
        showConfirmDialog(requireContext(), getString(R.string.event_delete_title), event.title) {
            val repository = app.repository
            app.appScope.launch { repository.deleteEvent(event) }
            dismiss()
        }
    }

    /** 드롭다운이 입력값으로 목록을 거르지 않도록 (항상 전체 목록) */
    private inner class NoFilterAdapter(private val items: List<String>) :
        ArrayAdapter<String>(requireContext(), R.layout.item_dropdown_text, items) {
        override fun getFilter(): Filter = object : Filter() {
            override fun performFiltering(constraint: CharSequence?) = FilterResults().apply {
                values = items
                count = items.size
            }
            override fun publishResults(constraint: CharSequence?, results: FilterResults?) = notifyDataSetChanged()
        }
    }

    override fun onDestroyView() {
        _binding = null
        super.onDestroyView()
    }

    companion object {
        const val TAG = "EventSheet"
        private const val NONE = -1L
        private const val ARG_DATE = "date"
        private const val ARG_ID = "id"
        private const val ARG_TITLE = "title"
        private const val ARG_GOAL = "goal"
        private const val ARG_TYPE = "type"
        private const val ARG_DDAY = "dday"
        private const val ARG_DONE = "done"
        private const val ARG_CREATED = "created"
        private const val STATE_DATE = "state_date"
        private const val STATE_GOAL = "state_goal"
        private const val TAG_DATE = "event_date_picker"

        fun newEvent(date: Long) = EventSheet().apply {
            arguments = Bundle().apply { putLong(ARG_DATE, date) }
        }

        fun edit(event: CalendarEvent) = EventSheet().apply {
            arguments = Bundle().apply {
                putLong(ARG_ID, event.id)
                putLong(ARG_DATE, event.date)
                putString(ARG_TITLE, event.title)
                putLong(ARG_GOAL, event.goalId ?: NONE)
                putString(ARG_TYPE, event.type.name)
                putBoolean(ARG_DDAY, event.showDday)
                putBoolean(ARG_DONE, event.isCompleted)
                putLong(ARG_CREATED, event.createdAt)
            }
        }

        private fun Bundle.getEvent(): CalendarEvent? {
            if (!containsKey(ARG_ID)) return null
            return CalendarEvent(
                id = getLong(ARG_ID),
                title = getString(ARG_TITLE).orEmpty(),
                date = getLong(ARG_DATE),
                goalId = getLong(ARG_GOAL, NONE).takeIf { it != NONE },
                type = runCatching { EventType.valueOf(getString(ARG_TYPE).orEmpty()) }.getOrDefault(EventType.OTHER),
                showDday = getBoolean(ARG_DDAY, true),
                isCompleted = getBoolean(ARG_DONE, false),
                createdAt = getLong(ARG_CREATED),
            )
        }
    }
}
