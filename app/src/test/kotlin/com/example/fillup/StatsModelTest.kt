package com.example.fillup

import com.example.fillup.data.model.FocusMode
import com.example.fillup.data.model.FocusSession
import com.example.fillup.data.model.Goal
import com.example.fillup.ui.stats.GoalFocus
import com.example.fillup.ui.stats.StatsModel
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Calendar

class StatsModelTest {

    private fun at(d: Int, hour: Int = 12, min: Int = 0) =
        Calendar.getInstance().apply { clear(); set(2026, Calendar.NOVEMBER, d, hour, min) }.timeInMillis

    /** 2026-11-23 (월) */
    private val weekStart = at(23, 0)
    private val minute = 60_000L

    private fun session(start: Long, minutes: Long, goalId: Long? = null) = FocusSession(
        todoId = null, goalId = goalId, mode = FocusMode.TIMER,
        startedAt = start, endedAt = start + minutes * minute, durationMs = minutes * minute,
        plannedMs = null, completed = true,
    )

    private fun goal(id: Long, title: String, color: Int, order: Int = 0) =
        Goal(id = id, groupId = null, title = title, color = color, sortOrder = order)

    @Test fun `요일 칸은 월요일 0부터 일요일 6, 범위 밖은 -1`() {
        assertEquals(0, StatsModel.dayIndex(weekStart, at(23, 0)))
        assertEquals(6, StatsModel.dayIndex(weekStart, at(29, 23, 59)))
        assertEquals(-1, StatsModel.dayIndex(weekStart, at(22, 23, 59)))
        assertEquals(-1, StatsModel.dayIndex(weekStart, at(30, 0)))
    }

    @Test fun `요일별 완료 수`() {
        val times = listOf(at(23), at(23, 22), at(25), at(29), at(30)) // 30일은 다음 주
        assertEquals(listOf(2, 0, 1, 0, 0, 0, 1), StatsModel.completedPerDay(weekStart, times))
    }

    @Test fun `요일별 집중 시간은 시작한 날 기준`() {
        // 화요일 23:30 시작한 60분 세션은 화요일에 넣는다
        val sessions = listOf(session(at(24, 23, 30), 60), session(at(24, 9), 25), session(at(28), 50))
        assertEquals(
            listOf(0L, 85 * minute, 0L, 0L, 0L, 50 * minute, 0L),
            StatsModel.focusPerDay(weekStart, sessions),
        )
    }

    @Test fun `목표별 집중 시간은 많은 순, 목표 없음·지워진 목표는 맨 뒤에 하나로`() {
        val goals = listOf(goal(1, "이론", 10, order = 0), goal(2, "과제", 20, order = 1))
        val sessions = listOf(
            session(at(23), 25, goalId = 1),
            session(at(24), 50, goalId = 2),
            session(at(25), 10, goalId = 1),
            session(at(25), 15, goalId = null),
            session(at(26), 5, goalId = 99), // 보관/삭제되어 목록에 없는 목표
        )
        assertEquals(
            listOf(
                GoalFocus(2, "과제", 20, 50 * minute),
                GoalFocus(1, "이론", 10, 35 * minute),
                GoalFocus(null, null, null, 20 * minute),
            ),
            StatsModel.focusByGoal(sessions, goals),
        )
    }

    @Test fun `집중 시간이 같으면 목표 순서대로, 기록 없으면 빈 목록`() {
        val goals = listOf(goal(1, "A", 1, order = 1), goal(2, "B", 2, order = 0))
        val sessions = listOf(session(at(23), 30, 1), session(at(23), 30, 2))
        assertEquals(listOf(2L, 1L), StatsModel.focusByGoal(sessions, goals).map { it.goalId })
        assertEquals(emptyList<GoalFocus>(), StatsModel.focusByGoal(emptyList(), goals))
    }
}
