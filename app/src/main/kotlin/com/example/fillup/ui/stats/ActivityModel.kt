package com.example.fillup.ui.stats

import com.example.fillup.data.model.FocusSession
import com.example.fillup.utils.DateUtils

/** 잔디 한 칸 = 하루의 활동 */
data class DayActivity(
    val date: Long,
    val done: Int = 0,
    val focusMs: Long = 0,
) {
    /** 할 일 1개 = 1점, 집중 25분 = 1점 */
    val score: Int get() = done + (focusMs / ActivityModel.POMODORO_MS).toInt()

    /** 할 일을 하나라도 끝냈거나 1분 이상 집중한 날 */
    val isActive: Boolean get() = done > 0 || focusMs >= ActivityModel.MIN_FOCUS_MS
}

/** 잔디 요약 */
data class ActivitySummary(
    /** 첫 칸(월요일) ~ 오늘, 하루씩 */
    val days: List<DayActivity> = emptyList(),
    val currentStreak: Int = 0,
    val longestStreak: Int = 0,
) {
    val activeDays: Int get() = days.count { it.isActive }
}

/** 활동 잔디 계산 (안드로이드 의존 없는 순수 로직) */
object ActivityModel {
    /** 보여줄 기간: 이번 주 포함 최근 26주 (화면 너비에 맞춰 뒤쪽 몇 주만 그린다) */
    const val WEEKS = 26
    const val POMODORO_MS = 25 * 60_000L
    const val MIN_FOCUS_MS = 60_000L
    const val MAX_LEVEL = 4

    /** 잔디 첫 칸: 26주 전 월요일 */
    fun rangeStart(today: Long): Long = DateUtils.addDays(DateUtils.startOfWeek(today), -7 * (WEEKS - 1))

    /** start ~ today 하루씩 완료 수·집중 시간을 모은다 (집중은 시작한 날 기준) */
    fun days(start: Long, today: Long, completedTimes: List<Long>, sessions: List<FocusSession>): List<DayActivity> {
        val count = DateUtils.daysBetween(start, today) + 1
        if (count <= 0) return emptyList()
        val done = IntArray(count)
        val focus = LongArray(count)
        fun index(time: Long) = DateUtils.daysBetween(start, DateUtils.startOfToday(time)).takeIf { it in 0 until count }
        completedTimes.forEach { t -> index(t)?.let { done[it]++ } }
        sessions.forEach { s -> index(s.startedAt)?.let { focus[it] += s.durationMs } }
        return List(count) { i -> DayActivity(DateUtils.addDays(start, i), done[i], focus[i]) }
    }

    /** 색 진하기 0..4 (0 = 기록 없음) */
    fun level(day: DayActivity): Int = when {
        !day.isActive -> 0
        day.score <= 1 -> 1
        day.score <= 3 -> 2
        day.score <= 5 -> 3
        else -> MAX_LEVEL
    }

    /** 오늘까지 이어진 연속 활동일. 오늘 아직 기록이 없으면 어제까지로 센다. */
    fun currentStreak(days: List<DayActivity>): Int {
        var i = days.lastIndex
        if (i >= 0 && !days[i].isActive) i--
        var streak = 0
        while (i >= 0 && days[i].isActive) {
            streak++
            i--
        }
        return streak
    }

    fun longestStreak(days: List<DayActivity>): Int {
        var best = 0
        var run = 0
        days.forEach { d ->
            run = if (d.isActive) run + 1 else 0
            if (run > best) best = run
        }
        return best
    }

    fun summarize(start: Long, today: Long, completedTimes: List<Long>, sessions: List<FocusSession>): ActivitySummary {
        val days = days(start, today, completedTimes, sessions)
        return ActivitySummary(days, currentStreak(days), longestStreak(days))
    }
}
