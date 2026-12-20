package com.example.fillup.ui.calendar

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.fillup.FillUpApp
import com.example.fillup.data.model.CalendarEvent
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
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class CalendarUiState(
    val monthStart: Long = DateUtils.startOfMonth(System.currentTimeMillis()),
    val today: Long = DateUtils.startOfToday(),
    val selected: Long = today,
    val cells: List<DayCell> = emptyList(),
    val legend: List<LegendItem> = emptyList(),
    val entries: List<CalendarEntry> = emptyList(),
    val isLoading: Boolean = true,
)

@OptIn(ExperimentalCoroutinesApi::class)
class CalendarViewModel(private val repository: FillUpRepository) : ViewModel() {

    private val today = MutableStateFlow(DateUtils.startOfToday())
    private val month = MutableStateFlow(DateUtils.startOfMonth(today.value))
    private val selected = MutableStateFlow(today.value)

    /** 보이는 칸 전체 범위의 할 일·일정 (앞뒤 달의 날짜 칸까지) */
    private val monthData = month.flatMapLatest { start ->
        val from = CalendarModel.gridStart(start)
        val to = DateUtils.addDays(from, CalendarModel.cellCount(start))
        combine(repository.observeTodosDueBetween(from, to), repository.observeEvents(from, to)) { todos, events ->
            Triple(start, todos, events)
        }
    }

    val uiState: StateFlow<CalendarUiState> = combine(monthData, today, selected) { (start, todos, events), day, sel ->
        CalendarUiState(
            monthStart = start,
            today = day,
            selected = sel,
            cells = CalendarModel.cells(start, day, sel, todos, events),
            legend = CalendarModel.legend(start, todos, events),
            entries = CalendarModel.entriesFor(sel, todos, events),
            isLoading = false,
        )
    }.flowOn(Dispatchers.Default) // 목록·통계 계산은 메인 스레드 밖에서
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CalendarUiState())

    fun refreshToday() {
        val now = DateUtils.startOfToday()
        if (now != today.value) today.value = now
    }

    fun moveMonth(delta: Int) {
        month.value = DateUtils.addMonths(month.value, delta)
        // 달을 넘기면 그 달 1일(이번 달이면 오늘)을 선택
        selected.value = if (month.value == DateUtils.startOfMonth(today.value)) today.value else month.value
    }

    fun select(date: Long) {
        selected.value = date
        // 앞뒤 달의 칸을 누르면 그 달로 이동
        val m = DateUtils.startOfMonth(date)
        if (m != month.value) month.value = m
    }

    fun goToday() {
        month.value = DateUtils.startOfMonth(today.value)
        selected.value = today.value
    }

    fun toggleTodo(todo: Todo) {
        viewModelScope.launch { repository.setTodoCompleted(todo.id, !todo.isCompleted) }
    }

    fun deleteTodo(todo: Todo) {
        viewModelScope.launch { repository.deleteTodo(todo) }
    }

    fun restoreTodo(todo: Todo) {
        viewModelScope.launch { repository.restoreTodo(todo) }
    }

    fun toggleEvent(event: CalendarEvent) {
        viewModelScope.launch { repository.setEventCompleted(event.id, !event.isCompleted) }
    }

    companion object {
        val Factory = viewModelFactory {
            initializer { CalendarViewModel((this[APPLICATION_KEY] as FillUpApp).repository) }
        }
    }
}
