package com.example.fillup.ui.stats

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.fillup.FillUpApp
import com.example.fillup.data.repository.FillUpRepository
import com.example.fillup.utils.DateUtils
import com.example.fillup.utils.ProgressCalculator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn

enum class ChartMode { DONE, FOCUS }

data class StatsUiState(
    val today: Long = DateUtils.startOfToday(),
    val weekStart: Long = DateUtils.startOfWeek(),
    val chartMode: ChartMode = ChartMode.DONE,
    val donePerDay: List<Int> = List(7) { 0 },
    val doneLastWeek: Int = 0,
    val focusPerDay: List<Long> = List(7) { 0L },
    val focusLastWeek: Long = 0,
    val focusByGoal: List<GoalFocus> = emptyList(),
    val goals: List<GoalStat> = emptyList(),
    val activity: ActivitySummary = ActivitySummary(),
    /** 잔디에서 누른 날 (null = 오늘) */
    val activitySelected: Long? = null,
    val isLoading: Boolean = true,
) {
    val isCurrentWeek: Boolean get() = weekStart == DateUtils.startOfWeek(today)
    val weekEnd: Long get() = DateUtils.addDays(weekStart, 6)
    val doneTotal: Int get() = donePerDay.sum()
    val focusTotal: Long get() = focusPerDay.sum()

    /** 이번 주를 보고 있으면 오늘 이후 요일은 '아직 안 온 날' */
    val futureFrom: Int get() = if (isCurrentWeek) DateUtils.weekdayIndex(today) + 1 else 7
}

@OptIn(ExperimentalCoroutinesApi::class)
class StatsViewModel(private val repository: FillUpRepository) : ViewModel() {

    private val today = MutableStateFlow(DateUtils.startOfToday())
    private val weekStart = MutableStateFlow(DateUtils.startOfWeek())
    private val chartMode = MutableStateFlow(ChartMode.DONE)

    /** 보고 있는 주 + 지난주 기록 */
    private val weekData = weekStart.flatMapLatest { start ->
        val prev = DateUtils.addDays(start, -7)
        val end = DateUtils.addDays(start, 7)
        combine(
            repository.observeCompletedTimes(prev, end),
            repository.observeFocusSessions(prev, end),
            repository.observeAllGoals(),
        ) { times, sessions, allGoals ->
            val (lastTimes, thisTimes) = times.partition { it < start }
            val (lastSessions, thisSessions) = sessions.partition { it.startedAt < start }
            WeekData(
                weekStart = start,
                donePerDay = StatsModel.completedPerDay(start, thisTimes),
                doneLastWeek = lastTimes.size,
                focusPerDay = StatsModel.focusPerDay(start, thisSessions),
                focusLastWeek = lastSessions.sumOf { it.durationMs },
                focusByGoal = StatsModel.focusByGoal(thisSessions, allGoals),
            )
        }
    }

    /** 잔디: 최근 26주 기록 (보고 있는 주와 무관) */
    private val activity = today.flatMapLatest { day ->
        val start = ActivityModel.rangeStart(day)
        val end = DateUtils.addDays(day, 1)
        combine(
            repository.observeCompletedTimes(start, end),
            repository.observeFocusSessions(start, end),
        ) { times, sessions -> ActivityModel.summarize(start, day, times, sessions) }
    }

    private val selectedDay = MutableStateFlow<Long?>(null)

    private val baseState = combine(
        weekData,
        repository.observeActiveGoals(),
        chartMode,
        today,
    ) { week, goals, mode, day ->
        StatsUiState(
            today = day,
            weekStart = week.weekStart,
            chartMode = mode,
            donePerDay = week.donePerDay,
            doneLastWeek = week.doneLastWeek,
            focusPerDay = week.focusPerDay,
            focusLastWeek = week.focusLastWeek,
            focusByGoal = week.focusByGoal,
            goals = goals.map { GoalStat(it.goal, ProgressCalculator.calculate(it)) },
            isLoading = false,
        )
    }

    val uiState: StateFlow<StatsUiState> = combine(baseState, activity, selectedDay) { base, act, selected ->
        base.copy(activity = act, activitySelected = selected)
    }.flowOn(Dispatchers.Default) // 목록·통계 계산은 메인 스레드 밖에서
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), StatsUiState())

    /** 잔디 칸 선택 (같은 날을 다시 누르면 해제 → 오늘) */
    fun selectActivityDay(date: Long) {
        selectedDay.value = if (selectedDay.value == date || date == today.value) null else date
    }

    fun moveWeek(delta: Int) {
        val next = DateUtils.addDays(weekStart.value, 7 * delta)
        // 다음 주(미래)로는 가지 않는다
        if (next > DateUtils.startOfWeek(today.value)) return
        weekStart.value = next
    }

    fun goThisWeek() {
        weekStart.value = DateUtils.startOfWeek(today.value)
    }

    fun setChartMode(mode: ChartMode) {
        chartMode.value = mode
    }

    /** 자정이 지난 뒤 돌아왔을 때: 이번 주를 보고 있었다면 새 이번 주로 */
    fun refreshToday() {
        val now = DateUtils.startOfToday()
        if (now == today.value) return
        val wasCurrent = weekStart.value == DateUtils.startOfWeek(today.value)
        today.value = now
        if (wasCurrent) weekStart.value = DateUtils.startOfWeek(now)
    }

    private data class WeekData(
        val weekStart: Long,
        val donePerDay: List<Int>,
        val doneLastWeek: Int,
        val focusPerDay: List<Long>,
        val focusLastWeek: Long,
        val focusByGoal: List<GoalFocus>,
    )

    companion object {
        val Factory = viewModelFactory {
            initializer { StatsViewModel((this[APPLICATION_KEY] as FillUpApp).repository) }
        }
    }
}
