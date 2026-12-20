package com.example.fillup

import com.example.fillup.data.model.FocusMode
import com.example.fillup.data.model.FocusSession
import com.example.fillup.ui.stats.ActivityModel
import com.example.fillup.ui.stats.DayActivity
import com.example.fillup.utils.DateUtils
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Calendar

class ActivityModelTest {

    private fun at(month: Int, d: Int, hour: Int = 0) =
        Calendar.getInstance().apply { clear(); set(2026, month, d, hour, 0) }.timeInMillis

    private val today = at(Calendar.DECEMBER, 19) // 토요일
    private val minute = 60_000L

    private fun session(start: Long, minutes: Long) = FocusSession(
        todoId = null, goalId = null, mode = FocusMode.TIMER, startedAt = start,
        endedAt = start + minutes * minute, durationMs = minutes * minute, plannedMs = null, completed = true,
    )

    private fun active(n: Int) = DayActivity(0, done = n)
    private val empty = DayActivity(0)

    @Test fun `첫 칸은 26주 전 일요일, 마지막 칸은 오늘`() {
        val start = ActivityModel.rangeStart(today)
        assertEquals(0, DateUtils.weekdayIndex(start))
        assertEquals(at(Calendar.JUNE, 21), start) // 12/13(일) 에서 25주 전
        val days = ActivityModel.days(start, today, emptyList(), emptyList())
        assertEquals(26 * 7, days.size) // 토요일까지 꽉 찬 26주
        assertEquals(today, days.last().date)
    }

    @Test fun `완료 수와 집중 시간을 그날 칸에 모은다, 범위 밖은 버림`() {
        val start = at(Calendar.DECEMBER, 14)
        val days = ActivityModel.days(
            start, today,
            completedTimes = listOf(at(Calendar.DECEMBER, 14, 20), at(Calendar.DECEMBER, 14, 21), at(Calendar.DECEMBER, 16, 9), at(Calendar.DECEMBER, 13, 23)),
            sessions = listOf(session(at(Calendar.DECEMBER, 16, 23), 50), session(at(Calendar.DECEMBER, 20, 1), 30)),
        )
        assertEquals(listOf(2, 0, 1, 0, 0, 0), days.map { it.done })
        assertEquals(50 * minute, days[2].focusMs)
        assertEquals(3, days[2].score) // 할 일 1 + 집중 50분(2점)
    }

    @Test fun `진하기 단계`() {
        assertEquals(0, ActivityModel.level(empty))
        assertEquals(0, ActivityModel.level(DayActivity(0, focusMs = 30_000))) // 1분 미만 집중은 기록 아님
        assertEquals(1, ActivityModel.level(DayActivity(0, focusMs = 10 * minute))) // 점수 0 이어도 활동했으면 1
        assertEquals(1, ActivityModel.level(active(1)))
        assertEquals(2, ActivityModel.level(active(3)))
        assertEquals(3, ActivityModel.level(active(5)))
        assertEquals(4, ActivityModel.level(active(6)))
    }

    @Test fun `연속 기록은 오늘 기록이 없으면 어제까지 센다`() {
        assertEquals(2, ActivityModel.currentStreak(listOf(active(1), empty, active(1), active(2))))
        assertEquals(2, ActivityModel.currentStreak(listOf(empty, active(1), active(1), empty)))
        assertEquals(0, ActivityModel.currentStreak(listOf(active(1), empty, empty)))
        assertEquals(0, ActivityModel.currentStreak(emptyList()))
    }

    @Test fun `가장 긴 연속 기록`() {
        val days = listOf(active(1), active(1), active(1), empty, active(1), active(1), empty)
        assertEquals(3, ActivityModel.longestStreak(days))
        assertEquals(0, ActivityModel.longestStreak(listOf(empty, empty)))
    }
}
