package com.example.fillup

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.fillup.data.db.FillUpDatabase
import com.example.fillup.data.model.FocusMode
import com.example.fillup.data.repository.FillUpRepository
import com.example.fillup.data.repository.GroupChoice
import com.example.fillup.focus.FocusEvent
import com.example.fillup.focus.FocusPhase
import com.example.fillup.focus.FocusState.Companion.MINUTE
import com.example.fillup.focus.FocusStatus
import com.example.fillup.focus.FocusTimer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** 가짜 시계로 시간을 앞당겨 집중 세션 기록을 확인한다. */
@RunWith(AndroidJUnit4::class)
class FocusTimerTest {

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private lateinit var db: FillUpDatabase
    private lateinit var repo: FillUpRepository
    private lateinit var scope: CoroutineScope
    private var now = 1_800_000_000_000L
    private lateinit var timer: FocusTimer

    @Before fun setUp() {
        context.getSharedPreferences("focus_timer", Context.MODE_PRIVATE).edit().clear().commit()
        db = Room.inMemoryDatabaseBuilder(context, FillUpDatabase::class.java).build()
        repo = FillUpRepository(db)
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        timer = FocusTimer(context, repo, scope) { now }
    }

    @After fun tearDown() {
        timer.reset() // 걸려 있는 알람 해제
        scope.cancel()
        db.close()
        context.getSharedPreferences("focus_timer", Context.MODE_PRIVATE).edit().clear().commit()
    }

    private suspend fun sessions() = repo.observeFocusSessions(0, Long.MAX_VALUE).first()

    @Test fun pomodoro_finish_recordsCompletedSessionWithGoal() = runBlocking {
        timer.setPomodoro(25, 5, rounds = 1) // 한 번만 → 끝나면 대기 + 완료 화면
        val goalId = repo.createGoal("목표", 0, GroupChoice.None, firstChapterTitle = "CH")
        val chapterId = repo.observeGoal(goalId).first()!!.chapters.single().chapter.id
        val todoId = repo.addTodo(chapterId, "할 일")

        timer.selectTodo(todoId)
        timer.start()
        now += 25 * MINUTE
        timer.checkFinished()

        val session = sessions().single()
        assertTrue(session.completed)
        assertEquals(25 * MINUTE, session.durationMs)
        assertEquals(todoId, session.todoId)
        assertEquals(goalId, session.goalId) // 할 일에서 목표를 찾아 기록
        assertEquals(FocusStatus.IDLE, timer.state.value.status)
    }

    @Test fun notFinishedYet_recordsNothing() = runBlocking {
        timer.start()
        now += 24 * MINUTE
        timer.checkFinished()
        assertTrue(sessions().isEmpty())
        assertEquals(FocusStatus.RUNNING, timer.state.value.status)
    }

    @Test fun stopUnderOneMinute_recordsNothing() = runBlocking {
        timer.start()
        now += 30_000
        timer.stop().join()
        assertTrue(sessions().isEmpty())
        assertEquals(FocusStatus.IDLE, timer.state.value.status)
    }

    @Test fun pauseIsExcluded_andEarlyStopIsNotCompleted() = runBlocking {
        timer.start()
        now += 2 * MINUTE
        timer.pause()
        now += 10 * MINUTE // 일시정지 중
        timer.start()
        now += 1 * MINUTE
        timer.stop().join()

        val session = sessions().single()
        assertEquals(3 * MINUTE, session.durationMs)
        assertEquals(false, session.completed)
    }

    @Test fun stopwatchStop_isCompleted() = runBlocking {
        timer.selectMode(FocusMode.STOPWATCH)
        timer.start()
        now += 42 * MINUTE
        timer.stop().join()
        val session = sessions().single()
        assertEquals(42 * MINUTE, session.durationMs)
        assertTrue(session.completed)
    }

    @Test fun customPomodoro_usesChosenFocusMinutes() = runBlocking {
        timer.setPomodoro(focusMinutes = 50, breakMinutes = 10)
        timer.start()
        now += 25 * MINUTE
        timer.checkFinished()
        assertTrue(sessions().isEmpty()) // 25분으론 아직 안 끝남
        now += 25 * MINUTE
        timer.checkFinished()
        assertEquals(50 * MINUTE, sessions().single().durationMs)
    }

    @Test fun break_isNotRecorded_andEmitsBreakFinished() = runBlocking {
        timer.setPomodoro(focusMinutes = 25, breakMinutes = 5)
        val events = mutableListOf<FocusEvent>()
        val collector = scope.launch { timer.events.collect { events += it } }
        delay(100)

        timer.startBreak()
        assertTrue(timer.state.value.isBreak)
        now += 5 * MINUTE
        timer.checkFinished()
        delay(100)

        assertTrue(sessions().isEmpty())
        assertEquals(FocusPhase.FOCUS, timer.state.value.phase) // 휴식 후 다시 집중 단계
        assertEquals(FocusEvent.BreakFinished(), events.single()) // 직접 시작한 휴식은 끝나면 대기
        collector.cancel()
    }

    @Test fun stoppingBreak_recordsNothing() = runBlocking {
        timer.startBreak()
        now += 3 * MINUTE
        timer.stop().join()
        assertTrue(sessions().isEmpty())
    }

    @Test fun preset_setsTimerAndIsRecordedAsLabel() = runBlocking {
        val id = repo.addTimerPreset("컴활 실기", 45)
        val preset = repo.observeTimerPresets().first().single { it.id == id }
        timer.loadPreset(preset)
        assertEquals(FocusMode.TIMER, timer.state.value.mode)
        assertEquals(45, timer.state.value.timerMinutes)

        timer.start()
        now += 45 * MINUTE
        timer.checkFinished()
        assertEquals("컴활 실기", sessions().single().label)
    }

    @Test fun changingMinutesManually_clearsPresetName() = runBlocking {
        val id = repo.addTimerPreset("모의고사 국어", 80)
        timer.loadPreset(repo.observeTimerPresets().first().single { it.id == id })
        timer.setTimerMinutes(30)
        assertEquals(null, timer.state.value.presetName)
        // 범위 밖 값은 1분~5시간으로 맞춘다
        timer.setTimerMinutes(999)
        assertEquals(300, timer.state.value.timerMinutes)
    }

    @Test fun finishing_leavesResultUntilDismissed() = runBlocking {
        timer.setPomodoro(25, 5, rounds = 1)
        timer.start()
        now += 25 * MINUTE
        timer.checkFinished()
        val sessionId = sessions().single().id
        assertEquals(sessionId, timer.state.value.pendingSessionId)

        // 앱이 꺼졌다 켜져도 완료 화면이 남아 있어야 함
        val restored = FocusTimer(context, repo, scope) { now }
        assertEquals(sessionId, restored.state.value.pendingSessionId)

        restored.dismissResult()
        assertEquals(null, restored.state.value.pendingSessionId)
    }

    @Test fun startingAgainOrBreak_clearsResult() = runBlocking {
        timer.setPomodoro(25, 5, rounds = 1)
        timer.start()
        now += 25 * MINUTE
        timer.checkFinished()
        timer.startBreak()
        assertEquals(null, timer.state.value.pendingSessionId)
        assertTrue(timer.state.value.isBreak)
    }

    @Test fun earlyStop_showsNoResult_butStopwatchDoes() = runBlocking {
        timer.start()
        now += 5 * MINUTE
        timer.stop().join()
        assertEquals(null, timer.state.value.pendingSessionId) // 중간에 멈춘 뽀모도로

        timer.selectMode(FocusMode.STOPWATCH)
        timer.start()
        now += 5 * MINUTE
        timer.stop().join()
        assertEquals(sessions().last().id, timer.state.value.pendingSessionId)
    }

    @Test fun pomodoro_autoCyclesFocusAndBreak_thenFinishes() = runBlocking {
        timer.setPomodoro(25, 5, rounds = 2)
        timer.start()

        now += 25 * MINUTE
        timer.checkFinished()
        timer.state.value.let {
            assertEquals(1, sessions().size)
            assertEquals(FocusPhase.BREAK, it.phase) // 휴식 자동 시작
            assertEquals(FocusStatus.RUNNING, it.status)
            assertEquals(1, it.round)
            assertEquals(null, it.pendingSessionId) // 중간 회차는 완료 화면 없음
        }

        now += 5 * MINUTE
        timer.checkFinished()
        timer.state.value.let {
            assertEquals(FocusPhase.FOCUS, it.phase) // 다음 집중 자동 시작
            assertEquals(FocusStatus.RUNNING, it.status)
            assertEquals(2, it.round)
        }

        now += 25 * MINUTE
        timer.checkFinished()
        val all = sessions()
        assertEquals(2, all.size)
        assertEquals(FocusStatus.IDLE, timer.state.value.status) // 마지막 회차 뒤에는 끝
        assertEquals(all.last().id, timer.state.value.pendingSessionId)
    }

    @Test fun pomodoro_catchesUpWhenAppWasClosed() = runBlocking {
        timer.setPomodoro(25, 5, rounds = 3)
        val start = now
        timer.start()
        now += 3 * 25 * MINUTE + 2 * 5 * MINUTE + 10 * MINUTE // 앱이 꺼진 사이 다 끝남
        timer.checkFinished()

        val all = sessions()
        assertEquals(3, all.size)
        // 각 집중은 실제로 진행됐을 시각으로 기록
        assertEquals(listOf(start, start + 30 * MINUTE, start + 60 * MINUTE), all.map { it.startedAt })
        assertEquals(FocusStatus.IDLE, timer.state.value.status)
    }

    @Test fun skipBreak_startsNextFocusNow_stopEndsCycle() = runBlocking {
        timer.setPomodoro(25, 5, rounds = 3)
        timer.start()
        now += 25 * MINUTE
        timer.checkFinished()
        now += 2 * MINUTE

        timer.skipBreak()
        timer.state.value.let {
            assertEquals(FocusPhase.FOCUS, it.phase)
            assertEquals(2, it.round)
            assertEquals(0L, it.elapsedAt(now)) // 지금부터 25분
        }

        now += 10 * MINUTE
        timer.stop().join()
        assertEquals(FocusStatus.IDLE, timer.state.value.status)
        assertEquals(1, timer.state.value.round) // 다음 시작은 다시 1회차부터
        assertEquals(2, sessions().size) // 1회차 25분 + 중간에 멈춘 10분
    }

    @Test fun stateSurvivesRecreation() = runBlocking {
        timer.selectMode(FocusMode.TIMER)
        timer.changeTimerMinutes(+10) // 50 → 60
        timer.start()
        now += 5 * MINUTE

        // 앱이 종료됐다가 다시 만들어진 상황
        val restored = FocusTimer(context, repo, scope) { now }
        val s = restored.state.value
        assertEquals(FocusStatus.RUNNING, s.status)
        assertEquals(60, s.timerMinutes)
        assertEquals(5 * MINUTE, s.elapsedAt(now))
    }
}
