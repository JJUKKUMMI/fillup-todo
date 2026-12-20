package com.example.fillup.ui.detail

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.fillup.FillUpApp
import com.example.fillup.data.model.Chapter
import com.example.fillup.data.model.Goal
import com.example.fillup.data.model.GoalWithChapters
import com.example.fillup.data.model.Todo
import com.example.fillup.data.repository.FillUpRepository
import com.example.fillup.utils.ProgressCalculator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface GoalDetailUiState {
    data object Loading : GoalDetailUiState

    /** 목표가 삭제됨 → 화면을 닫는다 */
    data object Deleted : GoalDetailUiState

    data class Content(val goal: Goal, val items: List<GoalDetailItem>) : GoalDetailUiState
}

class GoalDetailViewModel(
    private val repository: FillUpRepository,
    private val appScope: CoroutineScope,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {

    val goalId: Long = checkNotNull(savedStateHandle[GoalDetailFragment.ARG_GOAL_ID])

    /** 할 일 입력 줄이 열려 있는 챕터 (한 번에 하나) */
    private val editingChapterId = MutableStateFlow<Long?>(null)

    /** 입력 줄에서 고른 마감일. 입력 줄을 닫거나 다른 챕터로 옮기면 지운다 */
    private val newTodoDue = MutableStateFlow<Long?>(null)

    val uiState: StateFlow<GoalDetailUiState> = combine(
        repository.observeGoal(goalId), editingChapterId, newTodoDue,
    ) { goal, editing, due ->
        if (goal == null) GoalDetailUiState.Deleted else GoalDetailUiState.Content(goal.goal, buildItems(goal, editing, due))
    }.flowOn(Dispatchers.Default) // 목록·통계 계산은 메인 스레드 밖에서
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), GoalDetailUiState.Loading)

    private fun buildItems(data: GoalWithChapters, editing: Long?, due: Long?): List<GoalDetailItem> {
        val color = data.goal.color
        val progress = ProgressCalculator.calculate(data)
        val chapters = data.sortedChapters
        val items = mutableListOf<GoalDetailItem>()
        items += GoalDetailItem.Summary(
            data.goal, progress,
            chapterTitles = chapters.map { it.chapter.title },
            chapterBadges = chapters.mapIndexed { i, c -> GoalDetailItem.chapterBadge(c.chapter, i + 1) },
        )

        chapters.forEachIndexed { index, cwt ->
            items += GoalDetailItem.ChapterHeader(
                chapter = cwt.chapter,
                number = index + 1,
                fraction = progress.segments[index].fraction,
                color = color,
            )
            val todos = cwt.sortedTodos
            if (todos.isEmpty()) {
                items += GoalDetailItem.EmptyChapter(cwt.chapter, color)
            } else {
                todos.forEach { items += GoalDetailItem.TodoRow(it, color) }
            }
            val isEditing = editing == cwt.chapter.id
            items += GoalDetailItem.AddTodo(cwt.chapter.id, isEditing, due.takeIf { isEditing })
        }
        items += GoalDetailItem.AddChapter(showHint = chapters.isEmpty())
        return items
    }

    // ── 할 일 ─────────────────────────────────────────────
    fun startAddingTodo(chapterId: Long) {
        if (editingChapterId.value != chapterId) newTodoDue.value = null
        editingChapterId.value = chapterId
    }

    fun stopAddingTodo() {
        editingChapterId.value = null
        newTodoDue.value = null
    }

    val newTodoDueDate: Long? get() = newTodoDue.value

    fun setNewTodoDue(date: Long?) {
        newTodoDue.value = date
    }

    fun addTodo(chapterId: Long, title: String) {
        if (title.isBlank()) return
        val due = newTodoDue.value
        viewModelScope.launch { repository.addTodo(chapterId, title, due) }
    }

    fun setTodoCompleted(todo: Todo, completed: Boolean) {
        viewModelScope.launch { repository.setTodoCompleted(todo.id, completed) }
    }

    fun deleteTodo(todo: Todo) {
        viewModelScope.launch { repository.deleteTodo(todo) }
    }

    fun restoreTodo(todo: Todo) {
        viewModelScope.launch { repository.restoreTodo(todo) }
    }

    // ── 챕터 ──────────────────────────────────────────────
    fun addChapter(title: String) {
        if (title.isBlank()) return
        viewModelScope.launch { repository.addChapter(goalId, title) }
    }

    fun setChapterCompleted(chapter: Chapter, completed: Boolean) {
        viewModelScope.launch { repository.setChapterCompleted(chapter.id, completed) }
    }

    fun renameChapter(chapter: Chapter, title: String) {
        if (title.isBlank()) return
        viewModelScope.launch { repository.renameChapter(chapter, title) }
    }

    fun setChapterLabel(chapter: Chapter, label: String) {
        viewModelScope.launch { repository.setChapterLabel(chapter, label) }
    }

    fun deleteChapter(chapter: Chapter) {
        if (editingChapterId.value == chapter.id) editingChapterId.value = null
        viewModelScope.launch { repository.deleteChapter(chapter) }
    }

    // ── 목표 ──────────────────────────────────────────────

    // 상세 화면이 곧 닫히므로 viewModelScope 가 아니라 앱 범위에서 저장
    fun archiveGoal() {
        appScope.launch { repository.archiveGoal(goalId) }
    }

    fun unarchiveGoal() {
        appScope.launch { repository.unarchiveGoal(goalId) }
    }

    fun deleteGoal() {
        val goal = (uiState.value as? GoalDetailUiState.Content)?.goal ?: return
        viewModelScope.launch { repository.deleteGoal(goal) }
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as FillUpApp
                GoalDetailViewModel(app.repository, app.appScope, createSavedStateHandle())
            }
        }
    }
}
