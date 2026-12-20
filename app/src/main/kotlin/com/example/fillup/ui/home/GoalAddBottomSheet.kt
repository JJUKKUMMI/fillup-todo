package com.example.fillup.ui.home

import android.content.res.ColorStateList
import android.os.Bundle
import android.view.View
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.setFragmentResult
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.example.fillup.R
import com.example.fillup.databinding.SheetGoalAddBinding
import com.example.fillup.ui.common.ColorPaletteView
import com.example.fillup.utils.DateUtils
import com.example.fillup.utils.hideKeyboard
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.google.android.material.datepicker.MaterialDatePicker
import kotlinx.coroutines.launch

/**
 * 목표 추가 BottomSheet: 이름 · 색상 · 그룹 · 라벨 · 마감일 · 첫 챕터.
 * [edit] 로 열면 같은 화면에서 기존 목표를 수정한다 (첫 챕터 칸은 숨김).
 */
class GoalAddBottomSheet : BottomSheetDialogFragment(R.layout.sheet_goal_add) {

    private val viewModel: GoalAddViewModel by viewModels { GoalAddViewModel.Factory }

    private var _binding: SheetGoalAddBinding? = null
    private val binding get() = _binding!!

    private lateinit var groupAdapter: GroupOptionAdapter
    private var isSaving = false
    /** 수정 모드에서 이름·라벨 칸을 지금 값으로 한 번만 채웠는지 */
    private var filled = false

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        _binding = SheetGoalAddBinding.bind(view)
        groupAdapter = GroupOptionAdapter(requireContext())
        filled = savedInstanceState != null // 화면 회전 후에는 입력 중인 값을 유지

        val editing = viewModel.isEditing
        binding.sheetTitle.setText(if (editing) R.string.goal_edit_title else R.string.goal_add_title)
        binding.sheetSubtitle.setText(if (editing) R.string.goal_edit_subtitle else R.string.goal_add_subtitle)
        binding.btnAdd.setText(if (editing) R.string.action_save else R.string.action_add)
        binding.chapterSection.isVisible = !editing

        binding.inputGroup.setAdapter(groupAdapter)
        // 입력이 없는 드롭다운이라 포커스를 받으면 이전 필드의 키보드를 내린다
        binding.inputGroup.setOnFocusChangeListener { v, hasFocus ->
            if (hasFocus) v.hideKeyboard()
        }
        binding.inputGroup.setOnItemClickListener { _, _, position, _ ->
            viewModel.selectGroup(groupAdapter.getItem(position))
        }
        binding.palette.onColorSelectedListener =
            ColorPaletteView.OnColorSelectedListener { viewModel.selectColor(it) }

        binding.due.setOnClickListener { openDatePicker() }
        binding.btnClearDue.setOnClickListener { viewModel.setDueDate(null) }
        (childFragmentManager.findFragmentByTag(TAG_DATE_PICKER) as? MaterialDatePicker<*>)?.let(::attachDateListener)

        binding.inputName.doAfterTextChanged { binding.layoutName.error = null }
        binding.inputNewGroup.doAfterTextChanged { binding.layoutNewGroup.error = null }
        binding.inputChapter.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                submit()
                true
            } else {
                false
            }
        }
        binding.btnCancel.setOnClickListener { dismiss() }
        binding.btnAdd.setOnClickListener { submit() }

        if (savedInstanceState == null && !editing) {
            binding.inputName.requestFocus()
            @Suppress("DEPRECATION") // ADJUST_RESIZE: API 30 미만 기기용
            dialog?.window?.setSoftInputMode(
                WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE or
                    WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE,
            )
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.uiState.collect(::render)
            }
        }
    }

    override fun onStart() {
        super.onStart()
        // 키보드가 올라와도 내용이 가려지지 않도록 처음부터 완전히 펼친다
        (dialog as? BottomSheetDialog)?.behavior?.apply {
            state = BottomSheetBehavior.STATE_EXPANDED
            skipCollapsed = true
        }
    }

    private fun render(state: GoalAddUiState) {
        groupAdapter.submit(state.options)
        state.color?.let { binding.palette.setSelectedColor(it) }

        // 수정: 불러온 이름·라벨을 처음 한 번만 채운다
        val goal = state.editing
        if (goal != null && !filled) {
            filled = true
            binding.inputName.setText(goal.title)
            binding.inputLabel.setText(goal.label)
        }

        val due = state.dueDate
        binding.due.text = due?.let(DateUtils::monthDayWeek) ?: getString(R.string.field_due_none)
        binding.due.setTextColor(
            ContextCompat.getColor(requireContext(), if (due != null) R.color.text_primary else R.color.text_muted),
        )
        binding.btnClearDue.isVisible = due != null

        val selected = state.selectedOption ?: return
        val label = groupAdapter.labelOf(selected)
        if (binding.inputGroup.text.toString() != label) binding.inputGroup.setText(label, false)

        // 새 그룹은 목표와 같은 색으로 만들어지므로 점도 목표 색으로 미리 보여준다
        val dotColor = groupAdapter.dotColorOf(selected)
            ?: state.color
            ?: ContextCompat.getColor(requireContext(), R.color.primary)
        binding.layoutGroup.setStartIconTintList(ColorStateList.valueOf(dotColor))

        val creatingGroup = selected == GroupOption.CreateNew
        if (creatingGroup && !binding.layoutNewGroup.isVisible) binding.inputNewGroup.requestFocus()
        binding.layoutNewGroup.isVisible = creatingGroup
    }

    private fun openDatePicker() {
        if (childFragmentManager.findFragmentByTag(TAG_DATE_PICKER) != null) return
        binding.root.hideKeyboard()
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

    private fun submit() {
        if (isSaving) return
        isSaving = true
        binding.btnAdd.isEnabled = false

        val title = binding.inputName.text?.toString().orEmpty()
        viewLifecycleOwner.lifecycleScope.launch {
            val error = viewModel.save(
                title = title,
                newGroupName = binding.inputNewGroup.text?.toString().orEmpty(),
                label = binding.inputLabel.text?.toString().orEmpty(),
                firstChapter = binding.inputChapter.text?.toString().orEmpty(),
            )
            when (error) {
                null -> {
                    setFragmentResult(
                        REQUEST_KEY,
                        Bundle().apply {
                            putString(RESULT_TITLE, title.trim())
                            putBoolean(RESULT_EDITED, viewModel.isEditing)
                        },
                    )
                    dismiss()
                    return@launch
                }
                GoalAddViewModel.SaveError.EMPTY_TITLE -> {
                    binding.layoutName.error = getString(R.string.error_empty_title)
                    binding.inputName.requestFocus()
                }
                GoalAddViewModel.SaveError.EMPTY_GROUP_NAME -> {
                    binding.layoutNewGroup.error = getString(R.string.error_empty_group_name)
                    binding.inputNewGroup.requestFocus()
                }
            }
            isSaving = false
            binding.btnAdd.isEnabled = true
        }
    }

    override fun onDestroyView() {
        _binding = null
        super.onDestroyView()
    }

    companion object {
        const val TAG = "GoalAddBottomSheet"
        const val REQUEST_KEY = "goal_add"
        const val ARG_GOAL_ID = "goalId"
        private const val RESULT_TITLE = "title"
        private const val RESULT_EDITED = "edited"
        private const val TAG_DATE_PICKER = "goal_due_picker"

        fun titleFrom(result: Bundle): String = result.getString(RESULT_TITLE).orEmpty()
        fun isEdited(result: Bundle): Boolean = result.getBoolean(RESULT_EDITED)

        /** 기존 목표 수정 */
        fun edit(goalId: Long) = GoalAddBottomSheet().apply {
            arguments = Bundle().apply { putLong(ARG_GOAL_ID, goalId) }
        }
    }
}
