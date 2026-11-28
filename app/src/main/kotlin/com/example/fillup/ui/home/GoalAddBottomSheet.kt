package com.example.fillup.ui.home

import android.content.res.ColorStateList
import android.os.Bundle
import android.view.View
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import androidx.core.content.ContextCompat
import com.example.fillup.ui.common.ColorPaletteView
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.setFragmentResult
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.example.fillup.R
import com.example.fillup.databinding.SheetGoalAddBinding
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import kotlinx.coroutines.launch

/** 목표 추가 BottomSheet: 이름 · 색상 · 그룹 · 라벨 · 첫 챕터 */
class GoalAddBottomSheet : BottomSheetDialogFragment(R.layout.sheet_goal_add) {

    private val viewModel: GoalAddViewModel by viewModels { GoalAddViewModel.Factory }

    private var _binding: SheetGoalAddBinding? = null
    private val binding get() = _binding!!

    private lateinit var groupAdapter: GroupOptionAdapter
    private var isSaving = false

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        _binding = SheetGoalAddBinding.bind(view)
        groupAdapter = GroupOptionAdapter(requireContext())

        binding.inputGroup.setAdapter(groupAdapter)
        // 입력이 없는 드롭다운이라 포커스를 받으면 이전 필드의 키보드를 내린다
        binding.inputGroup.setOnFocusChangeListener { v, hasFocus ->
            if (hasFocus) ViewCompat.getWindowInsetsController(v)?.hide(WindowInsetsCompat.Type.ime())
        }
        binding.inputGroup.setOnItemClickListener { _, _, position, _ ->
            viewModel.selectGroup(groupAdapter.getItem(position))
        }
        binding.palette.onColorSelectedListener =
            ColorPaletteView.OnColorSelectedListener { viewModel.selectColor(it) }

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

        if (savedInstanceState == null) {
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
                    setFragmentResult(REQUEST_KEY, Bundle().apply { putString(RESULT_TITLE, title.trim()) })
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
        private const val RESULT_TITLE = "title"

        fun titleFrom(result: Bundle): String = result.getString(RESULT_TITLE).orEmpty()
    }
}
