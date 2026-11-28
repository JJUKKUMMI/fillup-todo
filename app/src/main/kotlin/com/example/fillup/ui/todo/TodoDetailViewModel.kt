package com.example.fillup.ui.todo

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.fillup.FillUpApp
import com.example.fillup.data.model.Priority
import com.example.fillup.data.model.Todo
import com.example.fillup.data.repository.FillUpRepository
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class TodoDetailUiState(
    /** DB 의 현재 할 일. null 이면 삭제됨 */
    val todo: Todo? = null,
    val isLoaded: Boolean = false,
    /** 편집 중인 마감일 / 우선순위 (저장 전) */
    val dueDate: Long? = null,
    val priority: Priority = Priority.MEDIUM,
)

/**
 * 할 일 상세.
 * - 완료 토글은 목록 체크와 같은 동작이라 즉시 저장한다.
 * - 제목·메모·마감일·우선순위는 '저장'을 눌러야 반영된다.
 */
class TodoDetailViewModel(
    private val repository: FillUpRepository,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {

    val todoId: Long = checkNotNull(savedStateHandle[TodoDetailBottomSheet.ARG_TODO_ID])

    /** 시트를 처음 열었을 때의 값 (입력칸 초기값용, 1회) */
    private val _initial = MutableStateFlow<Todo?>(null)
    val initial: StateFlow<Todo?> = _initial.asStateFlow()

    private val dueDate = MutableStateFlow<Long?>(null)
    private val priority = MutableStateFlow(Priority.MEDIUM)
    private val loaded = MutableStateFlow(false)

    val uiState: StateFlow<TodoDetailUiState> = combine(
        repository.observeTodo(todoId), dueDate, priority, loaded,
    ) { todo, due, prio, isLoaded ->
        TodoDetailUiState(todo, isLoaded, due, prio)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TodoDetailUiState())

    init {
        viewModelScope.launch {
            val todo = repository.observeTodo(todoId).first()
            if (todo != null) {
                dueDate.value = todo.dueDate
                priority.value = todo.priority
                _initial.value = todo
            }
            loaded.value = true
        }
    }

    fun toggleCompleted() {
        val todo = uiState.value.todo ?: return
        viewModelScope.launch { repository.setTodoCompleted(todo.id, !todo.isCompleted) }
    }

    fun setDueDate(value: Long?) {
        dueDate.value = value
    }

    fun setPriority(value: Priority) {
        priority.value = value
    }

    /** @return false 면 제목이 비어 저장하지 않음 */
    suspend fun save(title: String, memo: String): Boolean {
        if (title.isBlank()) return false
        withContext(NonCancellable) {
            // 완료 상태는 즉시 저장되므로 DB 의 최신 값을 기준으로 덮어쓴다
            val current = repository.observeTodo(todoId).first() ?: return@withContext
            repository.updateTodo(
                current.copy(
                    title = title.trim(),
                    memo = memo.trim(),
                    dueDate = dueDate.value,
                    priority = priority.value,
                ),
            )
        }
        return true
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as FillUpApp
                TodoDetailViewModel(app.repository, createSavedStateHandle())
            }
        }
    }
}
