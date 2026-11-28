package com.example.fillup.focus

import android.content.Context
import androidx.core.content.edit
import com.example.fillup.data.model.FocusMode
import com.example.fillup.data.model.FocusSession
import com.example.fillup.data.model.TimerPreset
import com.example.fillup.data.repository.FillUpRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** 타이머가 끝났을 때 화면에 알리는 이벤트 (다음 단계의 '집중 완료' 화면에서 사용) */
sealed interface FocusEvent {
    data class FocusFinished(val session: FocusSession) : FocusEvent
    data class BreakFinished(val minutes: Int) : FocusEvent
}

/**
 * 앱 전체에서 하나만 있는 집중 타이머.
 * - 상태는 SharedPreferences 에 저장 → 앱이 종료돼도 복원
 * - 목표 시간이 있으면 끝나는 시각에 맞춰 (앱 안) 타이머 + (앱 밖) 알람을 건다
 */
class FocusTimer(
    context: Context,
    private val repository: FillUpRepository,
    private val scope: CoroutineScope,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val alarms = FocusAlarmScheduler(appContext)
    private val mutex = Mutex()

    private val _state = MutableStateFlow(load())
    val state: StateFlow<FocusState> = _state.asStateFlow()

    private val _events = MutableSharedFlow<FocusEvent>(extraBufferCapacity = 1)
    val events: SharedFlow<FocusEvent> = _events.asSharedFlow()

    private var finishJob: Job? = null

    /** 집중 화면이 보이는 중인지 (FocusFragment 가 갱신). 보이는 중이면 알림 대신 화면에서 알린다 */
    @Volatile var isScreenVisible: Boolean = false

    init {
        // 앱이 꺼져 있는 동안 끝났으면 기록하고, 아직이면 끝나는 시각에 다시 맞춘다
        scope.launch { checkFinished() }
        scheduleFinish(_state.value)
    }

    // ── 설정 (대기 중일 때만) ───────────────────────────────

    fun selectMode(mode: FocusMode) = updateIfIdle { it.copy(mode = mode) }

    fun setPomodoro(focusMinutes: Int, breakMinutes: Int) = updateIfIdle {
        it.copy(
            pomodoroMinutes = focusMinutes.coerceIn(FocusState.MIN_MINUTES, FocusState.MAX_POMODORO_MINUTES),
            breakMinutes = breakMinutes.coerceIn(FocusState.MIN_MINUTES, FocusState.MAX_BREAK_MINUTES),
        )
    }

    /** 타이머 시간을 직접 지정 (불러온 '내 타이머' 이름은 해제) */
    fun setTimerMinutes(minutes: Int) = updateIfIdle {
        it.copy(timerMinutes = minutes.coerceIn(FocusState.MIN_MINUTES, FocusState.MAX_TIMER_MINUTES), presetName = null)
    }

    fun changeTimerMinutes(delta: Int) = setTimerMinutes(_state.value.timerMinutes + delta)

    /** '내 타이머' 불러오기 */
    fun loadPreset(preset: TimerPreset) = updateIfIdle {
        it.copy(
            mode = FocusMode.TIMER,
            timerMinutes = preset.minutes.coerceIn(FocusState.MIN_MINUTES, FocusState.MAX_TIMER_MINUTES),
            presetName = preset.name,
        )
    }

    /** 연결할 할 일은 진행 중에도 바꿀 수 있다 (저장 시점의 값으로 기록) */
    fun selectTodo(todoId: Long?) = update { it.copy(todoId = todoId) }

    // ── 조작 ───────────────────────────────────────────────

    fun start() = update { s ->
        val now = clock()
        when (s.status) {
            // 새로 시작하면 이전 '완료 화면'은 닫는다
            FocusStatus.IDLE -> s.copy(
                status = FocusStatus.RUNNING, sessionStartedAt = now, runningSince = now, accumulatedMs = 0,
                pendingSessionId = null,
            )
            FocusStatus.PAUSED -> s.copy(status = FocusStatus.RUNNING, runningSince = now)
            FocusStatus.RUNNING -> s
        }
    }

    /** 뽀모도로 휴식 시작 (대기 중일 때) */
    fun startBreak() = update { s ->
        if (s.status != FocusStatus.IDLE) return@update s
        val now = clock()
        s.copy(
            phase = FocusPhase.BREAK, status = FocusStatus.RUNNING, sessionStartedAt = now, runningSince = now,
            accumulatedMs = 0, pendingSessionId = null,
        )
    }

    /** '집중 완료' 화면 닫기 */
    fun dismissResult() = update { it.copy(pendingSessionId = null) }

    fun pause() = update { s ->
        if (s.status != FocusStatus.RUNNING) return@update s
        s.copy(status = FocusStatus.PAUSED, accumulatedMs = s.elapsedAt(clock()), runningSince = null)
    }

    /** 기록하지 않고 처음으로 */
    fun reset() = update { it.idle() }

    /** 지금까지를 기록하고 끝낸다. 1분 미만이거나 휴식이면 기록하지 않음 (반환된 Job 은 테스트에서 완료 대기용) */
    fun stop(): Job =
        scope.launch {
            mutex.withLock {
                val s = _state.value
                if (s.status == FocusStatus.IDLE) return@withLock
                val now = clock()
                val elapsed = s.elapsedAt(now)
                var pending: Long? = null
                if (!s.isBreak && elapsed >= FocusState.MIN_RECORD_MS) {
                    val stopwatch = s.mode == FocusMode.STOPWATCH
                    val session = record(s, endedAt = now, durationMs = elapsed, completed = stopwatch)
                    // 스톱워치는 '정지'가 곧 완료 → 완료 화면. 중간에 멈춘 뽀모도로·타이머는 화면에서 메시지만
                    if (stopwatch) pending = session.id
                }
                apply(s.idle().copy(pendingSessionId = pending))
            }
        }

    /** 목표 시간을 다 채웠으면 기록하고 대기 상태로 (앱 안 타이머·알람·앱 시작 시 호출) */
    suspend fun checkFinished() = mutex.withLock {
        val s = _state.value
        if (!s.isFinishedAt(clock())) return@withLock
        val planned = s.plannedMs ?: return@withLock

        if (s.isBreak) {
            apply(s.idle())
            _events.tryEmit(FocusEvent.BreakFinished(s.breakMinutes))
            if (!isScreenVisible) FocusNotifications.showBreakFinished(appContext)
            return@withLock
        }

        val session = record(s, endedAt = s.endsAt() ?: clock(), durationMs = planned, completed = true)
        apply(s.idle().copy(pendingSessionId = session.id))
        _events.tryEmit(FocusEvent.FocusFinished(session))
        if (!isScreenVisible) {
            FocusNotifications.showFinished(appContext, planned / FocusState.MINUTE, s.mode == FocusMode.POMODORO, s.breakMinutes)
        }
    }

    /** 정확한 알람 권한이 바뀌었을 수 있을 때 (설정에서 돌아온 직후 등) 알람을 다시 건다 */
    fun refreshAlarm() = scheduleFinish(_state.value)

    // ── 내부 ───────────────────────────────────────────────

    private suspend fun record(s: FocusState, endedAt: Long, durationMs: Long, completed: Boolean): FocusSession {
        val session = FocusSession(
            todoId = s.todoId,
            goalId = null, // repository 가 할 일에서 찾아 채움
            mode = s.mode,
            label = s.presetName.takeIf { s.mode == FocusMode.TIMER },
            startedAt = s.sessionStartedAt ?: (endedAt - durationMs),
            endedAt = endedAt,
            durationMs = durationMs,
            plannedMs = s.plannedMs,
            completed = completed,
        )
        val id = repository.saveFocusSession(session)
        return session.copy(id = id)
    }

    private fun FocusState.idle() = copy(
        status = FocusStatus.IDLE, phase = FocusPhase.FOCUS,
        sessionStartedAt = null, runningSince = null, accumulatedMs = 0,
    )

    private inline fun updateIfIdle(crossinline block: (FocusState) -> FocusState) =
        update { if (it.status == FocusStatus.IDLE) block(it) else it }

    private inline fun update(block: (FocusState) -> FocusState) {
        val next = block(_state.value)
        if (next != _state.value) apply(next)
    }

    private fun apply(next: FocusState) {
        _state.value = next
        save(next)
        scheduleFinish(next)
    }

    private fun scheduleFinish(s: FocusState) {
        finishJob?.cancel()
        val endsAt = s.endsAt()
        if (endsAt == null) {
            alarms.cancel()
            return
        }
        alarms.schedule(endsAt)
        finishJob = scope.launch {
            delay((endsAt - clock()).coerceAtLeast(0))
            checkFinished()
        }
    }

    private fun load(): FocusState = FocusState(
        mode = enumOrDefault(prefs.getString(K_MODE, null), FocusMode.POMODORO),
        status = enumOrDefault(prefs.getString(K_STATUS, null), FocusStatus.IDLE),
        phase = enumOrDefault(prefs.getString(K_PHASE, null), FocusPhase.FOCUS),
        pomodoroMinutes = prefs.getInt(K_POMODORO_MINUTES, FocusState.DEFAULT_POMODORO_MINUTES),
        breakMinutes = prefs.getInt(K_BREAK_MINUTES, FocusState.DEFAULT_BREAK_MINUTES),
        timerMinutes = prefs.getInt(K_TIMER_MINUTES, FocusState.DEFAULT_TIMER_MINUTES),
        presetName = prefs.getString(K_PRESET_NAME, null),
        todoId = prefs.getLong(K_TODO, NONE).takeIf { it != NONE },
        sessionStartedAt = prefs.getLong(K_STARTED, NONE).takeIf { it != NONE },
        runningSince = prefs.getLong(K_RUNNING_SINCE, NONE).takeIf { it != NONE },
        accumulatedMs = prefs.getLong(K_ACCUMULATED, 0),
        pendingSessionId = prefs.getLong(K_PENDING, NONE).takeIf { it != NONE },
    )

    private fun save(s: FocusState) = prefs.edit {
        putString(K_MODE, s.mode.name)
        putString(K_STATUS, s.status.name)
        putString(K_PHASE, s.phase.name)
        putInt(K_POMODORO_MINUTES, s.pomodoroMinutes)
        putInt(K_BREAK_MINUTES, s.breakMinutes)
        putInt(K_TIMER_MINUTES, s.timerMinutes)
        putString(K_PRESET_NAME, s.presetName)
        putLong(K_TODO, s.todoId ?: NONE)
        putLong(K_STARTED, s.sessionStartedAt ?: NONE)
        putLong(K_RUNNING_SINCE, s.runningSince ?: NONE)
        putLong(K_ACCUMULATED, s.accumulatedMs)
        putLong(K_PENDING, s.pendingSessionId ?: NONE)
    }

    private inline fun <reified E : Enum<E>> enumOrDefault(name: String?, default: E): E =
        runCatching { enumValueOf<E>(name ?: "") }.getOrDefault(default)

    private companion object {
        const val PREFS = "focus_timer"
        const val NONE = -1L
        const val K_MODE = "mode"
        const val K_STATUS = "status"
        const val K_PHASE = "phase"
        const val K_POMODORO_MINUTES = "pomodoro_minutes"
        const val K_BREAK_MINUTES = "break_minutes"
        const val K_TIMER_MINUTES = "timer_minutes"
        const val K_PRESET_NAME = "preset_name"
        const val K_TODO = "todo_id"
        const val K_STARTED = "session_started_at"
        const val K_RUNNING_SINCE = "running_since"
        const val K_ACCUMULATED = "accumulated_ms"
        const val K_PENDING = "pending_session_id"
    }
}
