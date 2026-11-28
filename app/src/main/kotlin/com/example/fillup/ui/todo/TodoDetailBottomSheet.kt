package com.example.fillup.ui.todo

import android.content.res.ColorStateList
import android.os.Bundle
import android.view.View
import androidx.annotation.ColorInt
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.setFragmentResult
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.example.fillup.R
import com.example.fillup.data.model.Priority
import com.example.fillup.databinding.SheetTodoDetailBinding
import com.example.fillup.utils.DateUtils
import com.example.fillup.utils.GoalColors
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.google.android.material.chip.Chip
import com.google.android.material.datepicker.MaterialDatePicker
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** 할 일 상세 BottomSheet: 완료 토글 · 제목 · 메모 · 마감일 · 우선순위 · 삭제 */
class TodoDetailBottomSheet : BottomSheetDialogFragment(R.layout.sheet_todo_detail) {

    private val viewModel: TodoDetailViewModel by viewModels { TodoDetailViewModel.Factory }

    private var _binding: SheetTodoDetailBinding? = null
    private val binding get() = _binding!!

    @ColorInt private var goalColor: Int = 0
    private var isSaving = false

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        _binding = SheetTodoDetailBinding.bind(view)
        val args = requireArguments()
        goalColor = args.getInt(ARG_COLOR)

        binding.chapterBadge.text = args.getString(ARG_CHAPTER_LABEL)
        binding.chapterBadge.setTextColor(goalColor)
        binding.chapterBadge.backgroundTintList = ColorStateList.valueOf(GoalColors.tint(goalColor))

        setUpPriorityChips()
        binding.rowComplete.setOnClickListener { viewModel.toggleCompleted() }
        binding.due.setOnClickListener { openDatePicker() }
        binding.btnClearDue.setOnClickListener { viewModel.setDueDate(null) }
        binding.inputTitle.doAfterTextChanged { binding.layoutTitle.error = null }
        binding.btnSave.setOnClickListener { save() }
        binding.btnDelete.setOnClickListener {
            setFragmentResult(REQUEST_KEY, Bundle().apply { putLong(RESULT_DELETE_TODO_ID, viewModel.todoId) })
            dismiss()
        }
        // 회전 후 다시 만들어진 날짜 선택기에도 리스너를 붙인다
        (childFragmentManager.findFragmentByTag(TAG_DATE_PICKER) as? MaterialDatePicker<*>)
            ?.let(::attachDateListener)

        viewLifecycleOwner.lifecycleScope.launch {
            // 입력칸 초기값은 처음 한 번만 채운다 (회전 시에는 EditText 가 스스로 복원)
            if (savedInstanceState == null) {
                val todo = viewModel.initial.filterNotNull().first()
                binding.inputTitle.setText(todo.title)
                binding.inputMemo.setText(todo.memo)
            }
        }
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.uiState.collect(::render)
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

    private fun render(state: TodoDetailUiState) {
        // 다른 곳에서 삭제됐으면 닫는다
        if (state.isLoaded && state.todo == null) {
            dismissAllowingStateLoss()
            return
        }
        val todo = state.todo ?: return
        val ctx = requireContext()

        binding.check.setImageResource(if (todo.isCompleted) R.drawable.ic_check_circle else R.drawable.ic_circle_outline)
        binding.check.imageTintList = ColorStateList.valueOf(goalColor)
        binding.completeText.setText(if (todo.isCompleted) R.string.todo_completed else R.string.todo_mark_complete)
        binding.completeText.setTextColor(goalColor)
        binding.rowComplete.backgroundTintList = ColorStateList.valueOf(GoalColors.tint(goalColor, 0x1A))
        binding.rowComplete.contentDescription = getString(
            if (todo.isCompleted) R.string.todo_mark_undone else R.string.todo_mark_done, todo.title,
        )

        val due = state.dueDate
        binding.due.text = due?.let(DateUtils::monthDayWeek) ?: getString(R.string.field_due_none)
        binding.due.setTextColor(ContextCompat.getColor(ctx, if (due != null) R.color.text_primary else R.color.text_muted))
        binding.btnClearDue.isVisible = due != null

        val chipId = when (state.priority) {
            Priority.HIGH -> R.id.chip_high
            Priority.MEDIUM -> R.id.chip_medium
            Priority.LOW -> R.id.chip_low
        }
        if (binding.priorityGroup.checkedChipId != chipId) binding.priorityGroup.check(chipId)
    }

    private fun setUpPriorityChips() {
        val ctx = requireContext()
        val muted = ContextCompat.getColor(ctx, R.color.text_sub)
        val surface2 = ContextCompat.getColor(ctx, R.color.surface2)
        val checked = intArrayOf(android.R.attr.state_checked)
        listOf(
            binding.chipHigh to R.color.danger,
            binding.chipMedium to R.color.primary,
            binding.chipLow to R.color.goal_teal,
        ).forEach { (chip: Chip, colorRes) ->
            val color = ContextCompat.getColor(ctx, colorRes)
            chip.chipBackgroundColor = ColorStateList(arrayOf(checked, intArrayOf()), intArrayOf(GoalColors.tint(color), surface2))
            chip.setTextColor(ColorStateList(arrayOf(checked, intArrayOf()), intArrayOf(color, muted)))
        }
        binding.priorityGroup.setOnCheckedStateChangeListener { _, ids ->
            val priority = when (ids.firstOrNull()) {
                R.id.chip_high -> Priority.HIGH
                R.id.chip_low -> Priority.LOW
                else -> Priority.MEDIUM
            }
            viewModel.setPriority(priority)
        }
    }

    private fun openDatePicker() {
        if (childFragmentManager.findFragmentByTag(TAG_DATE_PICKER) != null) return
        val initial = viewModel.uiState.value.dueDate ?: DateUtils.startOfToday()
        val picker = MaterialDatePicker.Builder.datePicker()
            .setTitleText(R.string.field_due)
            .setSelection(DateUtils.localMidnightToUtc(initial))
            .build()
        attachDateListener(picker)
        picker.show(childFragmentManager, TAG_DATE_PICKER)
    }

    private fun attachDateListener(picker: MaterialDatePicker<*>) {
        picker.addOnPositiveButtonClickListener { selection ->
            (selection as? Long)?.let { viewModel.setDueDate(DateUtils.utcToLocalMidnight(it)) }
        }
    }

    private fun save() {
        if (isSaving) return
        isSaving = true
        binding.btnSave.isEnabled = false
        viewLifecycleOwner.lifecycleScope.launch {
            val ok = viewModel.save(
                title = binding.inputTitle.text?.toString().orEmpty(),
                memo = binding.inputMemo.text?.toString().orEmpty(),
            )
            if (ok) {
                dismiss()
            } else {
                binding.layoutTitle.error = getString(R.string.error_empty_todo_title)
                binding.inputTitle.requestFocus()
                isSaving = false
                binding.btnSave.isEnabled = true
            }
        }
    }

    override fun onDestroyView() {
        _binding = null
        super.onDestroyView()
    }

    companion object {
        const val TAG = "TodoDetailBottomSheet"
        const val ARG_TODO_ID = "todoId"
        private const val ARG_CHAPTER_LABEL = "chapterLabel"
        private const val ARG_COLOR = "color"
        private const val TAG_DATE_PICKER = "due_date_picker"

        /** 삭제 요청 결과: 실제 삭제와 '되돌리기'는 목표 상세 화면이 처리한다 */
        const val REQUEST_KEY = "todo_detail"
        const val RESULT_DELETE_TODO_ID = "deleteTodoId"

        fun newInstance(todoId: Long, chapterLabel: String, @ColorInt color: Int) = TodoDetailBottomSheet().apply {
            arguments = Bundle().apply {
                putLong(ARG_TODO_ID, todoId)
                putString(ARG_CHAPTER_LABEL, chapterLabel)
                putInt(ARG_COLOR, color)
            }
        }
    }
}
