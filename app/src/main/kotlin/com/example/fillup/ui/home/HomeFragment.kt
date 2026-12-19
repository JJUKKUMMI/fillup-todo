package com.example.fillup.ui.home

import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.PopupMenu
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.ConcatAdapter
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.fillup.R
import com.example.fillup.data.model.Goal
import com.example.fillup.databinding.DialogGroupEditBinding
import com.example.fillup.databinding.FragmentHomeBinding
import com.example.fillup.ui.common.ColorPaletteView
import com.example.fillup.ui.common.GoalNavigator
import com.example.fillup.ui.common.showConfirmDialog
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.example.fillup.utils.ProgressCell
import com.google.android.material.snackbar.Snackbar
import kotlinx.coroutines.launch

class HomeFragment : Fragment(R.layout.fragment_home) {

    private val viewModel: HomeViewModel by viewModels { HomeViewModel.Factory }

    private var _binding: FragmentHomeBinding? = null
    private val binding get() = _binding!!

    private val headerAdapter = HomeHeaderAdapter()
    private val listAdapter = HomeAdapter(
        onGroupClick = { viewModel.onGroupHeaderClick(it) },
        onGroupLongClick = ::showGroupMenu,
        onGoalClick = ::openGoalDetail,
        onCellClick = ::onProgressCellClick,
    )

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        _binding = FragmentHomeBinding.bind(view)

        binding.recycler.layoutManager = LinearLayoutManager(requireContext())
        binding.recycler.adapter = ConcatAdapter(headerAdapter, listAdapter)

        binding.fab.setOnClickListener { openAddGoal() }
        binding.btnAdd.setOnClickListener { openAddGoal() }
        binding.btnArchive.setOnClickListener { (activity as? GoalNavigator)?.openArchive() }

        childFragmentManager.setFragmentResultListener(
            GoalAddBottomSheet.REQUEST_KEY, viewLifecycleOwner,
        ) { _, result ->
            showMessage(getString(R.string.goal_added, GoalAddBottomSheet.titleFrom(result)))
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.uiState.collect { state ->
                    headerAdapter.submit(state.weekly)
                    if (!state.isLoading) listAdapter.submitList(state.items)
                }
            }
        }
    }

    private fun openAddGoal() {
        // 빠르게 두 번 눌러도 시트가 하나만 뜨도록
        if (childFragmentManager.findFragmentByTag(GoalAddBottomSheet.TAG) != null) return
        GoalAddBottomSheet().show(childFragmentManager, GoalAddBottomSheet.TAG)
    }

    private fun openGoalDetail(goal: Goal) {
        (activity as? GoalNavigator)?.openGoalDetail(goal.id)
    }

    /** 바의 칸을 누르면 목표 상세를 열고 그 칸의 챕터로 스크롤 */
    private fun onProgressCellClick(goal: Goal, cell: ProgressCell) {
        (activity as? GoalNavigator)?.openGoalDetail(goal.id, cell.chapterId)
    }

    /** 그룹 머리를 길게 누르면: 수정 / 삭제 */
    private fun showGroupMenu(header: HomeItem.GroupHeader, anchor: View) {
        val groupId = header.groupId ?: return
        PopupMenu(requireContext(), anchor, Gravity.END).apply {
            menu.add(0, MENU_EDIT, 0, R.string.group_edit_title)
            menu.add(0, MENU_DELETE, 1, R.string.group_delete)
            setOnMenuItemClickListener { item ->
                when (item.itemId) {
                    MENU_EDIT -> showGroupEditDialog(header)
                    MENU_DELETE -> showConfirmDialog(
                        requireContext(),
                        getString(R.string.group_delete_title),
                        getString(R.string.group_delete_message, header.name),
                    ) {
                        viewModel.deleteGroup(groupId)
                        showMessage(getString(R.string.group_deleted, header.name))
                    }
                }
                true
            }
        }.show()
    }

    private fun showGroupEditDialog(header: HomeItem.GroupHeader) {
        val groupId = header.groupId ?: return
        val b = DialogGroupEditBinding.inflate(layoutInflater)
        b.inputName.setText(header.name)
        b.inputName.setSelection(header.name.length)
        var color = header.color
        b.palette.setSelectedColor(color)
        b.palette.onColorSelectedListener = ColorPaletteView.OnColorSelectedListener { color = it }
        val dialog = MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.group_edit_title)
            .setView(b.root)
            .setNegativeButton(R.string.action_cancel, null)
            .setPositiveButton(R.string.action_save, null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val name = b.inputName.text?.toString()?.trim().orEmpty()
                if (name.isEmpty()) {
                    b.layoutName.error = getString(R.string.error_empty_group_name)
                    return@setOnClickListener
                }
                viewModel.updateGroup(groupId, name, color)
                dialog.dismiss()
            }
        }
        dialog.show()
    }

    private fun showMessage(message: String) {
        Snackbar.make(binding.root, message, Snackbar.LENGTH_SHORT)
            .setAnchorView(binding.fab)
            .show()
    }

    override fun onDestroyView() {
        binding.recycler.adapter = null
        _binding = null
        super.onDestroyView()
    }

    private companion object {
        const val MENU_EDIT = 1
        const val MENU_DELETE = 2
    }
}
