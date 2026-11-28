package com.example.fillup

import com.example.fillup.data.model.FocusMode
import com.example.fillup.focus.FocusState
import com.example.fillup.focus.FocusState.Companion.MINUTE
import com.example.fillup.focus.FocusStatus
import com.example.fillup.utils.TimeFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FocusStateTest {

    private val t0 = 1_000_000L

    private fun running(mode: FocusMode = FocusMode.POMODORO, since: Long = t0, acc: Long = 0, minutes: Int = 50) =
        FocusState(mode = mode, status = FocusStatus.RUNNING, timerMinutes = minutes, sessionStartedAt = t0, runningSince = since, accumulatedMs = acc)

    @Test fun `뽀모도로는 25분, 타이머는 고른 분, 스톱워치는 목표 없음`() {
        assertEquals(25 * MINUTE, FocusState(mode = FocusMode.POMODORO).plannedMs)
        assertEquals(40 * MINUTE, FocusState(mode = FocusMode.TIMER, timerMinutes = 40).plannedMs)
        assertNull(FocusState(mode = FocusMode.STOPWATCH).plannedMs)
    }

    @Test fun `달리는 동안 경과 시간은 시각 차이로 계산된다`() {
        val s = running()
        assertEquals(6 * MINUTE, s.elapsedAt(t0 + 6 * MINUTE))
        assertEquals(19 * MINUTE, s.remainingAt(t0 + 6 * MINUTE))
    }

    @Test fun `일시정지 동안은 시간이 흐르지 않는다`() {
        val paused = FocusState(status = FocusStatus.PAUSED, accumulatedMs = 3 * MINUTE)
        assertEquals(3 * MINUTE, paused.elapsedAt(t0 + 100 * MINUTE))
        // 다시 시작하면 쌓인 시간 + 새로 달린 시간
        val resumed = running(since = t0, acc = 3 * MINUTE)
        assertEquals(5 * MINUTE, resumed.elapsedAt(t0 + 2 * MINUTE))
    }

    @Test fun `목표 시간을 넘으면 끝난 것으로 보고 경과는 목표에서 멈춘다`() {
        val s = running()
        assertFalse(s.isFinishedAt(t0 + 25 * MINUTE - 1))
        assertTrue(s.isFinishedAt(t0 + 25 * MINUTE))
        assertEquals(25 * MINUTE, s.elapsedAt(t0 + 40 * MINUTE))
        assertEquals(0L, s.remainingAt(t0 + 40 * MINUTE))
    }

    @Test fun `끝나는 시각은 쌓인 시간을 빼고 계산된다`() {
        assertEquals(t0 + 25 * MINUTE, running().endsAt())
        assertEquals(t0 + 15 * MINUTE, running(acc = 10 * MINUTE).endsAt())
        assertNull(running(mode = FocusMode.STOPWATCH).endsAt())
        assertNull(FocusState(status = FocusStatus.PAUSED).endsAt())
    }

    @Test fun `스톱워치는 끝나지 않는다`() {
        val s = running(mode = FocusMode.STOPWATCH)
        assertFalse(s.isFinishedAt(t0 + 300 * MINUTE))
        assertEquals(300 * MINUTE, s.elapsedAt(t0 + 300 * MINUTE))
    }

    @Test fun `시간 표시 형식`() {
        assertEquals("18:42", TimeFormat.clock((18 * 60 + 42) * 1000L))
        assertEquals("1:02:03", TimeFormat.clock((3600 + 2 * 60 + 3) * 1000L))
        assertEquals("00:01", TimeFormat.clock(400, roundUp = true)) // 0.4초 남음 → 0:01
        assertEquals("6분 18초", TimeFormat.korean((6 * 60 + 18) * 1000L))
        assertEquals("25분", TimeFormat.korean(25 * MINUTE))
        assertEquals("1시간 24분", TimeFormat.korean(84 * MINUTE))
        assertEquals("1h 24m", TimeFormat.short(84 * MINUTE))
        assertEquals("0m", TimeFormat.short(30_000))
    }
}
