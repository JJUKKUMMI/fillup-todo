package com.example.fillup.ui.archive

import android.os.Bundle
import android.view.View
import android.widget.PopupMenu
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.core.view.updatePadding
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.fillup.R
import com.example.fillup.databinding.FragmentArchiveBinding
import com.example.fillup.ui.common.GoalNavigator
import com.example.fillup.ui.common.showConfirmDialog
import com.google.android.material.snackbar.Snackbar
import kotlinx.coroutines.launch

/** 완료 목표 보관함: 보관한 목표 목록. 홈으로 되돌리거나 완전히 삭제할 수 있다. */
class ArchiveFragment : Fragment(R.layout.fragment_archive) {

    private val viewModel: ArchiveViewModel by viewModels { ArchiveViewModel.Factory }

    private var _binding: FragmentArchiveBinding? = null
    private val binding get() = _binding!!

    private val adapter = ArchiveAdapter(
        onClick = { (activity as? GoalNavigator)?.openGoalDetail(it.goal.id) },
        onMenu = ::showMenu,
    )

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        _binding = FragmentArchiveBinding.bind(view)
        binding.recycler.layoutManager = LinearLayoutManager(requireContext())
        binding.recycler.adapter = adapter

        // 하단 탭이 숨겨지므로 내비게이션 바 높이만큼 직접 여백을 준다
        val basePadding = binding.recycler.paddingBottom
        ViewCompat.setOnApplyWindowInsetsListener(binding.recycler) { v, insets ->
            v.updatePadding(bottom = basePadding + insets.getInsets(WindowInsetsCompat.Type.navigationBars()).bottom)
            insets
        }

        binding.btnBack.setOnClickListener { parentFragmentManager.popBackStack() }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                viewModel.uiState.collect { state ->
                    adapter.submitList(state.goals)
                    binding.count.text = getString(R.string.archive_count, state.goals.size)
                    binding.count.isVisible = state.goals.isNotEmpty()
                    binding.empty.isVisible = !state.isLoading && state.goals.isEmpty()
                }
            }
        }
    }

    private fun showMenu(item: ArchivedGoal, anchor: View) {
        val goal = item.goal
        PopupMenu(requireContext(), anchor).apply {
            menu.add(0, MENU_RESTORE, 0, R.string.archive_restore)
            menu.add(0, MENU_DELETE, 1, R.string.action_delete)
            setOnMenuItemClickListener { menuItem ->
                when (menuItem.itemId) {
                    MENU_RESTORE -> {
                        viewModel.unarchive(goal)
                        Snackbar.make(binding.root, getString(R.string.archive_restored, goal.title), UNDO_DURATION_MS)
                            .setAction(R.string.action_undo) { viewModel.archive(goal) }
                            .show()
                    }
                    MENU_DELETE -> showConfirmDialog(
                        requireContext(),
                        getString(R.string.goal_delete_title),
                        getString(R.string.goal_delete_message, goal.title),
                    ) {
                        viewModel.delete(goal)
                        Snackbar.make(binding.root, R.string.goal_deleted, Snackbar.LENGTH_SHORT).show()
                    }
                }
                true
            }
        }.show()
    }

    override fun onDestroyView() {
        binding.recycler.adapter = null
        _binding = null
        super.onDestroyView()
    }

    companion object {
        const val TAG = "ArchiveFragment"
        private const val MENU_RESTORE = 1
        private const val MENU_DELETE = 2
        private const val UNDO_DURATION_MS = 5_000
    }
}
