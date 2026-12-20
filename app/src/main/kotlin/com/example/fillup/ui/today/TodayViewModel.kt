package com.example.fillup.ui.today

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.fillup.FillUpApp
import com.example.fillup.data.model.Todo
import com.example.fillup.data.repository.FillUpRepository
import com.example.fillup.utils.DateUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class TodayUiState(
    val today: Long = DateUtils.startOfToday(),
    val selected: Long = today,
    /** 요일 줄에 보이는 주의 일요일 */
    val weekStart: Long = DateUtils.startOfWeek(today),
    val week: List<WeekDay> = emptyList(),
    val sections: List<TodaySection> = emptyList(),
    /** 접어 둔 구역 (머리만 보이고 할 일은 숨김) */
    val collapsed: Set<SectionKind> = emptySet(),
    val isLoading: Boolean = true,
) {
    val isCurrentWeek: Boolean get() = weekStart == DateUtils.startOfWeek(today)
}

/** 요일 줄에 보일 주와 그 주에서 고른 날. selected 가 null 이면 오늘 */
private data class WeekSelection(val weekStart: Long?, val selected: Long?)

@OptIn(ExperimentalCoroutinesApi::class)
class TodayViewModel(private val repository: FillUpRepository) : ViewModel() {

    private val today = MutableStateFlow(DateUtils.startOfToday())
    /** weekStart 가 null 이면 오늘이 든 주 */
    private val selection = MutableStateFlow(WeekSelection(null, null))
    private val collapsed = MutableStateFlow<Set<SectionKind>>(emptySet())

    val uiState: StateFlow<TodayUiState> = combine(today, selection) { day, sel -> day to sel }
        .flatMapLatest { (day, sel) ->
            val weekStart = sel.weekStart ?: DateUtils.startOfWeek(day)
            // 고른 날이 오늘이면 그 전 주에 마감인 '기한 초과'도 필요하므로 오늘이 든 주 끝까지 함께 불러온다
            val to = maxOf(DateUtils.addDays(weekStart, 7), DateUtils.addDays(DateUtils.startOfWeek(day), 7))
            repository.observeTodosForRange(weekStart, to).map { todos -> Triple(day, weekStart, sel) to todos }
        }
        .combine(collapsed) { (key, todos), folded ->
            val (day, weekStart, sel) = key
            val selected = sel.selected ?: day
            TodayUiState(
                today = day,
                selected = selected,
                weekStart = weekStart,
                week = TodaySections.week(weekStart, day, selected, todos),
                sections = TodaySections.build(day, selected, todos),
                collapsed = folded,
                isLoading = false,
            )
        }
        .flowOn(Dispatchers.Default) // 목록·통계 계산은 메인 스레드 밖에서
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TodayUiState())

    /** 자정이 지난 뒤 앱으로 돌아왔을 때 '오늘'을 갱신 */
    fun refreshToday() {
        val now = DateUtils.startOfToday()
        if (now != today.value) {
            today.value = now
            selection.value = WeekSelection(null, null)
        }
    }

    fun selectDate(date: Long) {
        selection.value = selection.value.copy(selected = if (date == today.value) null else date)
    }

    /** 이전 주(-1) / 다음 주(+1). 오늘이 든 주로 돌아오면 오늘을, 아니면 그 주 일요일을 고른다 */
    fun moveWeek(delta: Int) {
        val current = selection.value.weekStart ?: DateUtils.startOfWeek(today.value)
        val target = DateUtils.addDays(current, 7 * delta)
        showWeek(target)
    }

    fun goToday() {
        selection.value = WeekSelection(null, null)
    }

    private fun showWeek(weekStart: Long) {
        val day = today.value
        if (weekStart == DateUtils.startOfWeek(day)) {
            goToday()
            return
        }
        val picked = TodaySections.defaultSelection(weekStart, day)
        selection.value = WeekSelection(weekStart, picked)
    }

    fun toggleSection(kind: SectionKind) {
        collapsed.value = if (kind in collapsed.value) collapsed.value - kind else collapsed.value + kind
    }

    fun toggleCompleted(todo: Todo) {
        viewModelScope.launch { repository.setTodoCompleted(todo.id, !todo.isCompleted) }
    }

    fun deleteTodo(todo: Todo) {
        viewModelScope.launch { repository.deleteTodo(todo) }
    }

    fun restoreTodo(todo: Todo) {
        viewModelScope.launch { repository.restoreTodo(todo) }
    }

    companion object {
        val Factory = viewModelFactory {
            initializer { TodayViewModel((this[APPLICATION_KEY] as FillUpApp).repository) }
        }
    }
}
