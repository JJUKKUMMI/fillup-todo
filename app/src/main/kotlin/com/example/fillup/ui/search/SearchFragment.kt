package com.example.fillup.ui.search

import android.os.Bundle
import android.view.View
import android.view.inputmethod.EditorInfo
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.core.view.updatePadding
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.fillup.R
import com.example.fillup.databinding.FragmentSearchBinding
import com.example.fillup.ui.common.GoalNavigator
import com.example.fillup.utils.hideKeyboard
import com.example.fillup.utils.showKeyboard
import kotlinx.coroutines.launch

/** 목표·할 일 이름으로 찾기. 결과를 누르면 그 목표 상세(할 일이면 해당 챕터)로 이동 */
class SearchFragment : Fragment(R.layout.fragment_search) {

    private val viewModel: SearchViewModel by viewModels { SearchViewModel.Factory }

    private var _binding: FragmentSearchBinding? = null
    private val binding get() = _binding!!

    private val adapter = SearchAdapter(onClick = ::openResult)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        _binding = FragmentSearchBinding.bind(view)
        binding.recycler.layoutManager = LinearLayoutManager(requireContext())
        binding.recycler.adapter = adapter
        binding.recycler.itemAnimator = null // 글자마다 목록이 바뀌므로 깜빡임 없이

        val basePadding = binding.recycler.paddingBottom
        ViewCompat.setOnApplyWindowInsetsListener(binding.recycler) { v, insets ->
            val bottom = maxOf(
                insets.getInsets(WindowInsetsCompat.Type.navigationBars()).bottom,
                insets.getInsets(WindowInsetsCompat.Type.ime()).bottom,
            )
            v.updatePadding(bottom = basePadding + bottom)
            insets
        }
        // 결과를 스크롤하면 키보드 내리기
        binding.recycler.addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrollStateChanged(rv: RecyclerView, newState: Int) {
                if (newState == RecyclerView.SCROLL_STATE_DRAGGING) binding.input.hideKeyboard()
            }
        })

        binding.btnBack.setOnClickListener {
            binding.input.hideKeyboard()
            parentFragmentManager.popBackStack()
        }
        binding.btnClear.setOnClickListener { binding.input.text = null }

        if (savedInstanceState == null) binding.input.showKeyboard()
        binding.input.doAfterTextChanged { viewModel.setQuery(it?.toString().orEmpty()) }
        binding.input.setOnEditorActionListener { v, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEARCH) v.hideKeyboard()
            actionId == EditorInfo.IME_ACTION_SEARCH
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                viewModel.uiState.collect(::render)
            }
        }
    }

    private fun render(state: SearchUiState) {
        adapter.submitList(state.results)
        binding.btnClear.isVisible = state.query.isNotEmpty()
        val blank = state.query.isBlank()
        binding.empty.isVisible = !state.isLoading && state.results.isEmpty()
        binding.emptyText.text = if (blank) getString(R.string.search_empty_hint)
        else getString(R.string.search_no_result, state.query.trim())
    }

    private fun openResult(item: SearchItem) {
        binding.input.hideKeyboard()
        val nav = activity as? GoalNavigator ?: return
        when (item) {
            is SearchItem.GoalResult -> nav.openGoalDetail(item.goal.id)
            is SearchItem.TodoResult -> nav.openGoalDetail(item.item.goalId, item.item.todo.chapterId)
            is SearchItem.Header -> Unit
        }
    }

    override fun onDestroyView() {
        binding.recycler.adapter = null
        _binding = null
        super.onDestroyView()
    }

    companion object {
        const val TAG = "search"
    }
}
