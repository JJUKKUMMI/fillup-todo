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
import kotlinx.coroutines.ExperimentalCoroutinesApi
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
    val week: List<WeekDay> = emptyList(),
    val sections: List<TodaySection> = emptyList(),
    val isLoading: Boolean = true,
)

@OptIn(ExperimentalCoroutinesApi::class)
class TodayViewModel(private val repository: FillUpRepository) : ViewModel() {

    private val today = MutableStateFlow(DateUtils.startOfToday())
    /** null = 오늘 */
    private val selectedDate = MutableStateFlow<Long?>(null)

    val uiState: StateFlow<TodayUiState> = today
        .flatMapLatest { day ->
            val weekStart = DateUtils.startOfWeek(day)
            repository.observeTodosForRange(weekStart, DateUtils.addDays(weekStart, 7)).map { day to it }
        }
        .combine(selectedDate) { (day, todos), selected ->
            val sel = selected ?: day
            TodayUiState(
                today = day,
                selected = sel,
                week = TodaySections.week(day, sel, todos),
                sections = TodaySections.build(day, sel, todos),
                isLoading = false,
            )
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TodayUiState())

    /** 자정이 지난 뒤 앱으로 돌아왔을 때 '오늘'을 갱신 */
    fun refreshToday() {
        val now = DateUtils.startOfToday()
        if (now != today.value) {
            today.value = now
            selectedDate.value = null
        }
    }

    fun selectDate(date: Long) {
        selectedDate.value = if (date == today.value) null else date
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
