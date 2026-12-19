package com.example.fillup.ui.focus

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.fillup.FillUpApp
import com.example.fillup.data.model.FocusMode
import com.example.fillup.data.model.FocusSession
import com.example.fillup.data.model.TimerPreset
import com.example.fillup.data.model.TodoWithContext
import com.example.fillup.data.repository.FillUpRepository
import com.example.fillup.focus.FocusEvent
import com.example.fillup.focus.FocusState
import com.example.fillup.focus.FocusStatus
import com.example.fillup.focus.FocusTimer
import com.example.fillup.utils.DateUtils
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** 끝난 세션과 그 세션에 연결됐던 할 일 ('집중 완료' 화면에 표시) */
data class FocusResult(
    val session: FocusSession,
    val todo: TodoWithContext?,
)

data class FocusUiState(
    val timer: FocusState = FocusState(),
    val now: Long = System.currentTimeMillis(),
    val todo: TodoWithContext? = null,
    val presets: List<TimerPreset> = emptyList(),
    /** 방금 끝난 세션 (있으면 '집중 완료' 화면) */
    val result: FocusResult? = null,
    /** 오늘 끝난 세션들의 합 */
    val todayRecordedMs: Long = 0,
    val todayCompleted: Int = 0,
) {
    val elapsedMs: Long get() = timer.elapsedAt(now)
    val remainingMs: Long? get() = timer.remainingAt(now)

    /** 진행 중인 집중까지 더한 오늘의 누적 집중 시간 (휴식은 제외) */
    val todayTotalMs: Long
        get() = todayRecordedMs + if (timer.status == FocusStatus.IDLE || timer.isBreak) 0 else elapsedMs

    /** '집중 세션 01' 의 번호 */
    val sessionNumber: Int get() = todayCompleted + 1
}

@OptIn(ExperimentalCoroutinesApi::class)
class FocusViewModel(
    private val repository: FillUpRepository,
    private val timer: FocusTimer,
) : ViewModel() {

    private val today = MutableStateFlow(DateUtils.startOfToday())

    /** 화면이 보일 때만 0.25초마다 시각을 흘려보낸다 (WhileSubscribed) */
    private val ticker: Flow<Long> = flow {
        while (true) {
            emit(System.currentTimeMillis())
            delay(TICK_MS)
        }
    }

    private val linkedTodo: Flow<TodoWithContext?> = timer.state
        .map { it.todoId }
        .distinctUntilChanged()
        .flatMapLatest { id -> if (id == null) flowOf(null) else repository.observeTodoWithContext(id) }

    private val todaySessions = today.flatMapLatest { day ->
        repository.observeFocusSessions(day, DateUtils.addDays(day, 1))
    }

    /** 완료 화면용: 끝난 세션 + 그 세션에 연결됐던 할 일 */
    private val result: Flow<FocusResult?> = timer.state
        .map { it.pendingSessionId }
        .distinctUntilChanged()
        .flatMapLatest { id -> if (id == null) flowOf(null) else repository.observeFocusSession(id) }
        .flatMapLatest { session ->
            when {
                session == null -> flowOf(null)
                session.todoId == null -> flowOf(FocusResult(session, null))
                else -> repository.observeTodoWithContext(session.todoId).map { FocusResult(session, it) }
            }
        }

    private val extras = combine(linkedTodo, repository.observeTimerPresets(), result) { todo, presets, result ->
        Triple(todo, presets, result)
    }

    val uiState: StateFlow<FocusUiState> = combine(
        timer.state, ticker, extras, todaySessions,
    ) { state, now, (todo, presets, result), sessions ->
        FocusUiState(
            timer = state,
            now = now,
            todo = todo,
            presets = presets,
            result = result,
            todayRecordedMs = sessions.sumOf { it.durationMs },
            todayCompleted = sessions.count { it.completed },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), FocusUiState())

    val events: SharedFlow<FocusEvent> = timer.events

    fun refreshToday() {
        today.value = DateUtils.startOfToday()
    }

    fun setScreenVisible(visible: Boolean) {
        if (visible) timer.refreshAlarm()
        timer.isScreenVisible = visible
    }

    // ── 설정 ──
    fun selectMode(mode: FocusMode) = timer.selectMode(mode)
    fun setPomodoro(focusMinutes: Int, breakMinutes: Int, rounds: Int) = timer.setPomodoro(focusMinutes, breakMinutes, rounds)
    fun setTimerMinutes(minutes: Int) = timer.setTimerMinutes(minutes)
    fun changeTimerMinutes(delta: Int) = timer.changeTimerMinutes(delta)
    fun selectTodo(todoId: Long?) = timer.selectTodo(todoId)

    // ── 조작 ──
    fun togglePlay() {
        if (timer.state.value.status == FocusStatus.RUNNING) timer.pause() else timer.start()
    }

    fun startBreak() = timer.startBreak()

    fun skipBreak() = timer.skipBreak()
    fun reset() = timer.reset()
    fun stop() = timer.stop()

    // ── 집중 완료 화면 ──
    /** '할 일도 완료하기': 연결된 할 일을 완료하고(진행률 바에 칸이 채워짐) 화면을 닫는다 */
    fun completeTodoAndDismiss() {
        val todoId = uiState.value.result?.session?.todoId
        if (todoId != null) {
            viewModelScope.launch { repository.setTodoCompleted(todoId, true) }
            // 끝낸 할 일은 다음 집중에 연결해 둘 필요가 없다
            if (timer.state.value.todoId == todoId) timer.selectTodo(null)
        }
        timer.dismissResult()
    }

    fun dismissResult() = timer.dismissResult()

    // ── 내 타이머 ──
    fun loadPreset(preset: TimerPreset) = timer.loadPreset(preset)

    /** 새 타이머를 저장하고 바로 불러온다 */
    fun savePreset(name: String, minutes: Int) {
        viewModelScope.launch {
            val id = repository.addTimerPreset(name, minutes)
            timer.loadPreset(TimerPreset(id = id, name = name.trim(), minutes = minutes))
        }
    }

    fun updatePreset(preset: TimerPreset, name: String, minutes: Int) {
        viewModelScope.launch { repository.updateTimerPreset(preset, name, minutes) }
        // 지금 불러와 있는 타이머를 고쳤다면 화면 값도 갱신
        val s = timer.state.value
        if (s.mode == FocusMode.TIMER && s.presetName == preset.name) {
            timer.loadPreset(preset.copy(name = name.trim(), minutes = minutes))
        }
    }

    fun deletePreset(preset: TimerPreset) {
        viewModelScope.launch { repository.deleteTimerPreset(preset) }
    }

    companion object {
        private const val TICK_MS = 250L

        val Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as FillUpApp
                FocusViewModel(app.repository, app.focusTimer)
            }
        }
    }
}
