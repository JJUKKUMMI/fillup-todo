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

    // TODO(Phase 1-2): 목표 상세 화면 연결
    private fun openGoalDetail(goal: Goal) =
        showMessage(getString(R.string.next_step_goal_detail, goal.title))

    // TODO(Phase 1-2/1-3): 할 일 칸 → 할 일 상세, 할 일 없는 챕터 칸 → 목표 상세의 해당 챕터
    @Suppress("UNUSED_PARAMETER")
    private fun onProgressCellClick(goal: Goal, cell: ProgressCell) = openGoalDetail(goal)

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
