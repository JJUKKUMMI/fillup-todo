package com.example.fillup.ui.stats

import androidx.annotation.ColorInt
import com.example.fillup.data.model.FocusSession
import com.example.fillup.data.model.Goal
import com.example.fillup.utils.DateUtils
import com.example.fillup.utils.GoalProgress

/** 목표별 집중 시간 한 줄. goalId == null 이면 '목표 없이 집중한 시간' */
data class GoalFocus(
    val goalId: Long?,
    val name: String?,
    @param:ColorInt val color: Int?,
    val ms: Long,
)

/** 목표별 진행률 한 줄 */
data class GoalStat(val goal: Goal, val progress: GoalProgress)

/** 통계 화면 계산 (안드로이드 의존 없는 순수 로직) */
object StatsModel {

    /** weekStart(월요일 0시) 기준 요일 칸 0..6, 범위 밖이면 -1 */
    fun dayIndex(weekStart: Long, time: Long): Int {
        val i = DateUtils.daysBetween(weekStart, DateUtils.startOfToday(time))
        return if (i in 0..6) i else -1
    }

    /** 요일별 완료한 할 일 수 */
    fun completedPerDay(weekStart: Long, completedTimes: List<Long>): List<Int> {
        val counts = IntArray(7)
        completedTimes.forEach { t -> dayIndex(weekStart, t).takeIf { it >= 0 }?.let { counts[it]++ } }
        return counts.toList()
    }

    /** 요일별 집중 시간 (시작한 날 기준) */
    fun focusPerDay(weekStart: Long, sessions: List<FocusSession>): List<Long> {
        val sums = LongArray(7)
        sessions.forEach { s -> dayIndex(weekStart, s.startedAt).takeIf { it >= 0 }?.let { sums[it] += s.durationMs } }
        return sums.toList()
    }

    /**
     * 목표별 집중 시간 (많은 순). 목표가 없거나 지워진 세션은 하나로 묶어 맨 뒤에 둔다.
     */
    fun focusByGoal(sessions: List<FocusSession>, goals: List<Goal>): List<GoalFocus> {
        val byId = goals.associateBy { it.id }
        val (linked, other) = sessions.partition { it.goalId != null && it.goalId in byId }
        val result = linked.groupBy { it.goalId!! }
            .map { (id, list) ->
                val goal = byId.getValue(id)
                GoalFocus(id, goal.title, goal.color, list.sumOf { it.durationMs })
            }
            .sortedWith(compareByDescending<GoalFocus> { it.ms }.thenBy { byId.getValue(it.goalId!!).sortOrder })
        val otherMs = other.sumOf { it.durationMs }
        return if (otherMs > 0) result + GoalFocus(null, null, null, otherMs) else result
    }
}
