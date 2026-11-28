package com.example.fillup.ui.home

import android.os.Bundle
import android.view.View
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.ConcatAdapter
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.fillup.R
import com.example.fillup.data.model.Goal
import com.example.fillup.databinding.FragmentHomeBinding
import com.example.fillup.ui.common.GoalNavigator
import com.example.fillup.ui.detail.GoalDetailFragment
import com.example.fillup.utils.ProgressCell
import com.google.android.material.snackbar.Snackbar
import kotlinx.coroutines.launch

class HomeFragment : Fragment(R.layout.fragment_home) {

    private val viewModel: HomeViewModel by viewModels { HomeViewModel.Factory }

    private var _binding: FragmentHomeBinding? = null
    private val binding get() = _binding!!

    private var pendingMessage: String? = null

    private val headerAdapter = HomeHeaderAdapter()
    private val listAdapter = HomeAdapter(
        onGroupClick = { viewModel.onGroupHeaderClick(it) },
        onGoalClick = ::openGoalDetail,
        onCellClick = ::onProgressCellClick,
    )

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        _binding = FragmentHomeBinding.bind(view)

        binding.recycler.layoutManager = LinearLayoutManager(requireContext())
        binding.recycler.adapter = ConcatAdapter(headerAdapter, listAdapter)

        binding.fab.setOnClickListener { openAddGoal() }
        binding.btnAdd.setOnClickListener { openAddGoal() }

        childFragmentManager.setFragmentResultListener(
            GoalAddBottomSheet.REQUEST_KEY, viewLifecycleOwner,
        ) { _, result ->
            showMessage(getString(R.string.goal_added, GoalAddBottomSheet.titleFrom(result)))
        }
        parentFragmentManager.setFragmentResultListener(
            GoalDetailFragment.RESULT_GOAL_DELETED, viewLifecycleOwner,
        ) { _, _ ->
            showMessageWhenVisible(getString(R.string.goal_deleted))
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

    override fun onHiddenChanged(hidden: Boolean) {
        super.onHiddenChanged(hidden)
        if (!hidden) pendingMessage?.let {
            pendingMessage = null
            showMessage(it)
        }
    }

    /** 상세 화면이 떠 있어 홈이 숨겨진 동안 온 알림은 홈이 다시 보일 때 띄운다 */
    private fun showMessageWhenVisible(message: String) {
        if (isHidden) pendingMessage = message else showMessage(message)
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
}
