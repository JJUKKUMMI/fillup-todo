package com.example.fillup.focus

import com.example.fillup.data.model.FocusMode

enum class FocusStatus { IDLE, RUNNING, PAUSED }

/** 뽀모도로의 집중 / 휴식 구간. 휴식은 집중 시간으로 기록하지 않는다. */
enum class FocusPhase { FOCUS, BREAK }

/**
 * 타이머 상태. 화면이 꺼지거나 앱이 종료돼도 이어지도록
 * '남은 초'를 세지 않고 '언제부터 달렸는지'를 저장해 매번 계산한다.
 */
data class FocusState(
    val mode: FocusMode = FocusMode.POMODORO,
    val status: FocusStatus = FocusStatus.IDLE,
    val phase: FocusPhase = FocusPhase.FOCUS,
    /** 뽀모도로 집중 / 휴식 시간 (분) */
    val pomodoroMinutes: Int = DEFAULT_POMODORO_MINUTES,
    val breakMinutes: Int = DEFAULT_BREAK_MINUTES,
    /** 뽀모도로 반복 횟수 (집중 N번). 집중↔휴식이 자동으로 이어지고 마지막 집중 뒤에 끝난다 */
    val rounds: Int = DEFAULT_ROUNDS,
    /** 지금 몇 번째 집중인지 (1부터) */
    val round: Int = 1,
    /** 타이머 모드에서 사용자가 고른 분 */
    val timerMinutes: Int = DEFAULT_TIMER_MINUTES,
    /** 불러온 '내 타이머' 이름 (예: 컴활 실기). 시간을 직접 바꾸면 해제된다 */
    val presetName: String? = null,
    val todoId: Long? = null,
    /** 이번 세션을 처음 시작한 시각 (기록용) */
    val sessionStartedAt: Long? = null,
    /** RUNNING 일 때 마지막으로 (재)시작한 시각 */
    val runningSince: Long? = null,
    /** 일시정지 전까지 쌓인 시간 */
    val accumulatedMs: Long = 0,
    /**
     * 방금 끝난(목표를 채운) 세션 id. 사용자가 '집중 완료' 화면을 닫을 때까지 유지해서
     * 앱이 꺼진 사이에 끝났어도 다시 열면 완료 화면을 보여준다.
     */
    val pendingSessionId: Long? = null,
) {
    val isBreak: Boolean get() = phase == FocusPhase.BREAK

    /** 뽀모도로에서 이번 집중 다음에 (휴식 후) 집중이 더 남았는지 */
    val hasNextRound: Boolean get() = mode == FocusMode.POMODORO && round < rounds

    /** 목표 시간. 스톱워치는 null */
    val plannedMs: Long?
        get() = when {
            isBreak -> breakMinutes * MINUTE
            mode == FocusMode.POMODORO -> pomodoroMinutes * MINUTE
            mode == FocusMode.TIMER -> timerMinutes * MINUTE
            else -> null
        }

    fun elapsedAt(now: Long): Long {
        val running = if (status == FocusStatus.RUNNING && runningSince != null) (now - runningSince).coerceAtLeast(0) else 0
        val total = accumulatedMs + running
        return plannedMs?.let { minOf(total, it) } ?: total
    }

    fun remainingAt(now: Long): Long? = plannedMs?.let { (it - elapsedAt(now)).coerceAtLeast(0) }

    fun isFinishedAt(now: Long): Boolean = status == FocusStatus.RUNNING && remainingAt(now) == 0L

    /** RUNNING 이면 목표 시간을 다 채우는 시각 */
    fun endsAt(): Long? {
        val planned = plannedMs ?: return null
        val since = runningSince ?: return null
        return if (status == FocusStatus.RUNNING) since + (planned - accumulatedMs) else null
    }

    companion object {
        const val MINUTE = 60_000L

        const val DEFAULT_POMODORO_MINUTES = 25
        const val DEFAULT_BREAK_MINUTES = 5
        const val DEFAULT_TIMER_MINUTES = 50
        const val DEFAULT_ROUNDS = 4
        const val MAX_ROUNDS = 12

        const val MIN_MINUTES = 1
        const val MAX_POMODORO_MINUTES = 120
        const val MAX_BREAK_MINUTES = 60
        /** 타이머 최대 5시간 (모의고사·자격증 시험도 충분) */
        const val MAX_TIMER_MINUTES = 300
        const val TIMER_STEP_MINUTES = 5

        /** 이보다 짧은 세션은 기록하지 않는다 (실수로 누른 경우) */
        const val MIN_RECORD_MS = MINUTE
    }
}
