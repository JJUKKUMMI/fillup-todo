package com.example.fillup.ui.detail

import android.os.Bundle
import android.view.View
import android.widget.PopupMenu
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.fragment.app.Fragment
import androidx.fragment.app.setFragmentResult
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.LinearSmoothScroller
import androidx.recyclerview.widget.RecyclerView
import com.example.fillup.R
import com.example.fillup.data.model.Chapter
import com.example.fillup.data.model.Todo
import com.example.fillup.databinding.FragmentGoalDetailBinding
import com.example.fillup.ui.common.showConfirmDialog
import com.example.fillup.ui.common.showTextInputDialog
import com.example.fillup.ui.todo.TodoDetailBottomSheet
import com.example.fillup.utils.ProgressCell
import com.example.fillup.utils.hideKeyboard
import com.google.android.material.snackbar.Snackbar
import kotlinx.coroutines.launch

/** 목표 상세: 큰 진행률 바 + 챕터별 할 일. 챕터/할 일 추가·삭제·완료가 모두 여기서 일어난다. */
class GoalDetailFragment : Fragment(R.layout.fragment_goal_detail), GoalDetailAdapter.Callbacks {

    private val viewModel: GoalDetailViewModel by viewModels { GoalDetailViewModel.Factory }

    private var _binding: FragmentGoalDetailBinding? = null
    private val binding get() = _binding!!

    private lateinit var adapter: GoalDetailAdapter
    private var pendingFocusChapterId: Long? = null
    private var closing = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 바의 칸을 눌러 들어온 경우 최초 1회만 해당 챕터로 스크롤
        if (savedInstanceState == null) {
            pendingFocusChapterId = requireArguments().getLong(ARG_FOCUS_CHAPTER_ID, NO_ID).takeIf { it != NO_ID }
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        _binding = FragmentGoalDetailBinding.bind(view)
        adapter = GoalDetailAdapter(this)

        binding.recycler.layoutManager = LinearLayoutManager(requireContext())
        binding.recycler.adapter = adapter
        binding.recycler.itemAnimator?.changeDuration = 120
        swipeToDelete.attachToRecyclerView(binding.recycler)

        // 하단 탭이 숨겨지므로 내비게이션 바 높이만큼 직접 여백을 준다
        val basePadding = binding.recycler.paddingBottom
        ViewCompat.setOnApplyWindowInsetsListener(binding.recycler) { v, insets ->
            val bottom = insets.getInsets(WindowInsetsCompat.Type.navigationBars() or WindowInsetsCompat.Type.ime()).bottom
            v.updatePadding(bottom = basePadding + bottom)
            insets
        }

        binding.btnBack.setOnClickListener { parentFragmentManager.popBackStack() }
        binding.btnMore.setOnClickListener(::showGoalMenu)

        // 할 일 상세에서 '삭제' → 스와이프 삭제와 같은 흐름(되돌리기 포함)으로 처리
        childFragmentManager.setFragmentResultListener(
            TodoDetailBottomSheet.REQUEST_KEY, viewLifecycleOwner,
        ) { _, result ->
            val todoId = result.getLong(TodoDetailBottomSheet.RESULT_DELETE_TODO_ID)
            adapter.currentList
                .firstNotNullOfOrNull { (it as? GoalDetailItem.TodoRow)?.todo?.takeIf { t -> t.id == todoId } }
                ?.let(::deleteWithUndo)
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.uiState.collect(::render)
            }
        }
    }

    private fun render(state: GoalDetailUiState) {
        when (state) {
            GoalDetailUiState.Loading -> Unit
            GoalDetailUiState.Deleted -> close()
            is GoalDetailUiState.Content -> {
                binding.title.text = state.goal.title
                adapter.submitList(state.items) {
                    val id = pendingFocusChapterId ?: return@submitList
                    pendingFocusChapterId = null
                    // 첫 목록은 아직 배치(layout) 전이라 한 프레임 뒤에, 애니메이션 없이 바로 이동
                    binding.recycler.post {
                        val position = adapter.positionOfChapter(id)
                        if (position >= 0) {
                            (binding.recycler.layoutManager as LinearLayoutManager)
                                .scrollToPositionWithOffset(position, 0)
                        }
                    }
                }
            }
        }
    }

    private fun close() {
        if (closing) return
        closing = true
        if (isAdded) parentFragmentManager.popBackStack()
    }

    private fun scrollTo(position: Int) {
        if (position < 0) return
        val scroller = object : LinearSmoothScroller(requireContext()) {
            override fun getVerticalSnapPreference() = SNAP_TO_START
        }
        scroller.targetPosition = position
        binding.recycler.layoutManager?.startSmoothScroll(scroller)
    }

    // ── 목표 메뉴 ──────────────────────────────────────────

    private fun showGoalMenu(anchor: View) {
        val content = viewModel.uiState.value as? GoalDetailUiState.Content ?: return
        PopupMenu(requireContext(), anchor).apply {
            menu.add(0, MENU_RENAME, 0, R.string.action_rename)
            menu.add(0, MENU_DELETE, 1, R.string.action_delete)
            setOnMenuItemClickListener { item ->
                when (item.itemId) {
                    MENU_RENAME -> showTextInputDialog(
                        requireContext(), R.string.goal_rename_title, R.string.action_save,
                        initial = content.goal.title,
                    ) { viewModel.renameGoal(it) }
                    MENU_DELETE -> showConfirmDialog(
                        requireContext(),
                        getString(R.string.goal_delete_title),
                        getString(R.string.goal_delete_message, content.goal.title),
                    ) {
                        parentFragmentManager.setFragmentResult(RESULT_GOAL_DELETED, Bundle())
                        viewModel.deleteGoal()
                    }
                }
                true
            }
        }.show()
    }

    // ── Adapter callbacks ─────────────────────────────────

    override fun onCellClick(cell: ProgressCell) {
        val items = adapter.currentList
        val position = cell.todoId
            ?.let { id -> items.indexOfFirst { it is GoalDetailItem.TodoRow && it.todo.id == id } }
            ?.takeIf { it >= 0 }
            ?: adapter.positionOfChapter(cell.chapterId)
        scrollTo(position)
    }

    override fun onTodoCheck(todo: Todo) = viewModel.setTodoCompleted(todo, !todo.isCompleted)

    override fun onTodoClick(todo: Todo) {
        if (childFragmentManager.findFragmentByTag(TodoDetailBottomSheet.TAG) != null) return
        val header = adapter.currentList
            .filterIsInstance<GoalDetailItem.ChapterHeader>()
            .firstOrNull { it.chapter.id == todo.chapterId } ?: return
        TodoDetailBottomSheet.newInstance(
            todoId = todo.id,
            chapterLabel = getString(R.string.todo_chapter_badge, header.number, header.chapter.title),
            color = header.color,
        ).show(childFragmentManager, TodoDetailBottomSheet.TAG)
    }

    private fun deleteWithUndo(todo: Todo) {
        viewModel.deleteTodo(todo)
        Snackbar.make(binding.root, R.string.todo_deleted, UNDO_DURATION_MS)
            .setAction(R.string.action_undo) { viewModel.restoreTodo(todo) }
            .show()
    }

    override fun onChapterCheck(chapter: Chapter) = viewModel.setChapterCompleted(chapter, !chapter.isCompleted)

    override fun onChapterMenu(chapter: Chapter, anchor: View) {
        PopupMenu(requireContext(), anchor).apply {
            menu.add(0, MENU_RENAME, 0, R.string.action_rename)
            menu.add(0, MENU_DELETE, 1, R.string.action_delete)
            setOnMenuItemClickListener { item ->
                when (item.itemId) {
                    MENU_RENAME -> showTextInputDialog(
                        requireContext(), R.string.chapter_rename_title, R.string.action_save,
                        initial = chapter.title,
                    ) { viewModel.renameChapter(chapter, it) }
                    MENU_DELETE -> {
                        val todoCount = adapter.currentList.count {
                            it is GoalDetailItem.TodoRow && it.todo.chapterId == chapter.id
                        }
                        showConfirmDialog(
                            requireContext(),
                            getString(R.string.chapter_delete_title),
                            getString(R.string.chapter_delete_message, chapter.title, todoCount),
                        ) { viewModel.deleteChapter(chapter) }
                    }
                }
                true
            }
        }.show()
    }

    override fun onStartAddTodo(chapterId: Long) = viewModel.startAddingTodo(chapterId)

    override fun onSubmitTodo(chapterId: Long, title: String) = viewModel.addTodo(chapterId, title)

    override fun onCloseAddTodo() {
        // 입력 줄이 다시 그려지기 전에 포커스가 빠질 수 있어 여기서 직접 키보드를 내린다
        binding.root.hideKeyboard()
        binding.root.findFocus()?.clearFocus()
        viewModel.stopAddingTodo()
    }

    override fun onAddChapter() {
        showTextInputDialog(
            requireContext(), R.string.chapter_add_title, R.string.action_add,
            hint = R.string.chapter_name_hint,
        ) { viewModel.addChapter(it) }
    }

    // ── 스와이프 삭제 (할 일 줄만) ─────────────────────────

    private val swipeToDelete = ItemTouchHelper(object : ItemTouchHelper.SimpleCallback(
        0, ItemTouchHelper.LEFT or ItemTouchHelper.RIGHT,
    ) {
        override fun getSwipeDirs(rv: RecyclerView, vh: RecyclerView.ViewHolder): Int {
            val position = vh.bindingAdapterPosition
            if (position == RecyclerView.NO_POSITION || adapter.todoAt(position) == null) return 0
            return super.getSwipeDirs(rv, vh)
        }

        override fun onMove(rv: RecyclerView, vh: RecyclerView.ViewHolder, target: RecyclerView.ViewHolder) = false

        override fun onSwiped(vh: RecyclerView.ViewHolder, direction: Int) {
            adapter.todoAt(vh.bindingAdapterPosition)?.let(::deleteWithUndo)
        }
    })

    override fun onDestroyView() {
        binding.recycler.adapter = null
        _binding = null
        super.onDestroyView()
    }

    companion object {
        const val TAG = "GoalDetailFragment"
        const val ARG_GOAL_ID = "goalId"
        private const val ARG_FOCUS_CHAPTER_ID = "focusChapterId"
        private const val NO_ID = -1L

        /** 목표 삭제 후 홈에 알림을 띄우기 위한 결과 키 */
        const val RESULT_GOAL_DELETED = "goal_deleted"

        private const val MENU_RENAME = 1
        private const val MENU_DELETE = 2
        private const val UNDO_DURATION_MS = 5_000

        fun newInstance(goalId: Long, focusChapterId: Long?) = GoalDetailFragment().apply {
            arguments = Bundle().apply {
                putLong(ARG_GOAL_ID, goalId)
                putLong(ARG_FOCUS_CHAPTER_ID, focusChapterId ?: NO_ID)
            }
        }
    }
}
