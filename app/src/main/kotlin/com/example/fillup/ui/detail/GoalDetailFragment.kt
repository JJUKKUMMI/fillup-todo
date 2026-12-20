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
import com.example.fillup.FillUpApp
import com.example.fillup.R
import com.example.fillup.data.model.Chapter
import com.example.fillup.data.model.Todo
import com.example.fillup.databinding.FragmentGoalDetailBinding
import com.example.fillup.ui.common.AppMessenger
import com.example.fillup.ui.common.showConfirmDialog
import com.example.fillup.ui.common.showTextInputDialog
import com.example.fillup.ui.home.GoalAddBottomSheet
import com.example.fillup.ui.todo.TodoDetailBottomSheet
import com.example.fillup.utils.DateUtils
import com.example.fillup.utils.ProgressCell
import com.example.fillup.utils.hideKeyboard
import com.google.android.material.datepicker.MaterialDatePicker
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
    /** 직전 진행률 (-1 = 아직 모름). 100% 로 '바뀌는 순간'만 알리기 위해 */
    private var lastPercent = -1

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
        // 화면 회전 뒤에도 열려 있던 날짜 선택기의 결과를 받도록 다시 연결
        (childFragmentManager.findFragmentByTag(TAG_DUE_PICKER) as? MaterialDatePicker<*>)?.let(::attachDueListener)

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
        childFragmentManager.setFragmentResultListener(
            GoalAddBottomSheet.REQUEST_KEY, viewLifecycleOwner,
        ) { _, _ ->
            Snackbar.make(binding.root, R.string.goal_edited, Snackbar.LENGTH_SHORT).show()
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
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
                promptArchiveIfJustCompleted(state)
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
        val archived = content.goal.isArchived
        PopupMenu(requireContext(), anchor).apply {
            menu.add(0, MENU_EDIT, 0, R.string.goal_edit_title)
            menu.add(0, MENU_ARCHIVE, 1, if (archived) R.string.archive_restore else R.string.archive_action)
            menu.add(0, MENU_DELETE, 2, R.string.action_delete)
            setOnMenuItemClickListener { item ->
                when (item.itemId) {
                    MENU_EDIT -> {
                        if (childFragmentManager.findFragmentByTag(GoalAddBottomSheet.TAG) == null) {
                            GoalAddBottomSheet.edit(content.goal.id).show(childFragmentManager, GoalAddBottomSheet.TAG)
                        }
                    }
                    MENU_ARCHIVE -> if (archived) unarchiveAndClose() else archiveAndClose()
                    MENU_DELETE -> showConfirmDialog(
                        requireContext(),
                        getString(R.string.goal_delete_title),
                        getString(R.string.goal_delete_message, content.goal.title),
                    ) {
                        viewModel.deleteGoal()
                        (activity as? AppMessenger)?.showAppMessage(getString(R.string.goal_deleted))
                    }
                }
                true
            }
        }.show()
    }

    /** 보관하고 상세를 닫는다. 닫힌 뒤 보이는 화면에 '되돌리기' 알림 */
    private fun archiveAndClose() {
        val goal = (viewModel.uiState.value as? GoalDetailUiState.Content)?.goal ?: return
        val app = requireActivity().application as FillUpApp
        viewModel.archiveGoal()
        close()
        (activity as? AppMessenger)?.showAppMessage(
            getString(R.string.archive_done, goal.title), R.string.action_undo,
        ) { app.appScope.launch { app.repository.unarchiveGoal(goal.id) } }
    }

    private fun unarchiveAndClose() {
        val goal = (viewModel.uiState.value as? GoalDetailUiState.Content)?.goal ?: return
        val app = requireActivity().application as FillUpApp
        viewModel.unarchiveGoal()
        close()
        (activity as? AppMessenger)?.showAppMessage(
            getString(R.string.archive_restored, goal.title), R.string.action_undo,
        ) { app.appScope.launch { app.repository.archiveGoal(goal.id) } }
    }

    /** 할 일을 체크해서 100% 가 되는 순간 한 번: 보관함으로 옮길지 묻는다 */
    private fun promptArchiveIfJustCompleted(content: GoalDetailUiState.Content) {
        val percent = (content.items.firstOrNull() as? GoalDetailItem.Summary)?.progress?.percent ?: return
        val before = lastPercent
        lastPercent = percent
        if (before !in 0..99 || percent != 100 || content.goal.isArchived) return
        Snackbar.make(binding.root, R.string.archive_prompt, UNDO_DURATION_MS)
            .setAction(R.string.archive_action) { archiveAndClose() }
            .show()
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
            chapterLabel = getString(R.string.todo_chapter_badge, header.badge, header.chapter.title),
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
            menu.add(0, MENU_LABEL, 1, R.string.chapter_label_title)
            menu.add(0, MENU_DELETE, 2, R.string.action_delete)
            setOnMenuItemClickListener { item ->
                when (item.itemId) {
                    MENU_RENAME -> showTextInputDialog(
                        requireContext(), R.string.chapter_rename_title, R.string.action_save,
                        initial = chapter.title,
                    ) { viewModel.renameChapter(chapter, it) }
                    // 비우고 저장하면 CH01 처럼 순서 표시로 돌아간다
                    MENU_LABEL -> showTextInputDialog(
                        requireContext(), R.string.chapter_label_title, R.string.action_save,
                        initial = chapter.label.orEmpty(),
                        hint = R.string.chapter_label_hint,
                        allowEmpty = true,
                        maxLength = CHAPTER_LABEL_MAX,
                    ) { viewModel.setChapterLabel(chapter, it) }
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

    override fun onPickNewTodoDue() {
        if (childFragmentManager.findFragmentByTag(TAG_DUE_PICKER) != null) return
        val initial = viewModel.newTodoDueDate ?: DateUtils.startOfToday()
        val picker = MaterialDatePicker.Builder.datePicker()
            .setTitleText(R.string.field_due)
            .setSelection(DateUtils.localMidnightToUtc(initial))
            .build()
        attachDueListener(picker)
        picker.show(childFragmentManager, TAG_DUE_PICKER)
    }

    private fun attachDueListener(picker: MaterialDatePicker<*>) {
        picker.addOnPositiveButtonClickListener { selection ->
            (selection as? Long)?.let { viewModel.setNewTodoDue(DateUtils.utcToLocalMidnight(it)) }
        }
    }

    override fun onClearNewTodoDue() = viewModel.setNewTodoDue(null)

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

        private const val MENU_RENAME = 1
        private const val MENU_DELETE = 2
        private const val MENU_ARCHIVE = 3
        private const val MENU_EDIT = 4
        private const val MENU_LABEL = 5
        private const val CHAPTER_LABEL_MAX = 8
        private const val UNDO_DURATION_MS = 5_000
        private const val TAG_DUE_PICKER = "new_todo_due_picker"

        fun newInstance(goalId: Long, focusChapterId: Long?) = GoalDetailFragment().apply {
            arguments = Bundle().apply {
                putLong(ARG_GOAL_ID, goalId)
                putLong(ARG_FOCUS_CHAPTER_ID, focusChapterId ?: NO_ID)
            }
        }
    }
}
