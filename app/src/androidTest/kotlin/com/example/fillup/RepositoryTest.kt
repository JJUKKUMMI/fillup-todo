package com.example.fillup

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.fillup.data.db.FillUpDatabase
import com.example.fillup.data.repository.FillUpRepository
import com.example.fillup.utils.ProgressCalculator
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Room 위에서 진행률이 실제로 재계산되는지 확인 (필수 테스트 조건 1~5). */
@RunWith(AndroidJUnit4::class)
class RepositoryTest {

    private lateinit var db: FillUpDatabase
    private lateinit var repo: FillUpRepository

    @Before fun setUp() {
        db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(), FillUpDatabase::class.java,
        ).build()
        repo = FillUpRepository(db)
    }

    @After fun tearDown() = db.close()

    private suspend fun progressOf(goalId: Long) =
        ProgressCalculator.calculate(repo.observeGoal(goalId).first()!!)

    @Test fun fullScenario() = runBlocking {
        val groupId = repo.addGroup("2026년 2학기", 0)
        val goalId = repo.addGoal("네트워크 보안", 0, groupId, firstChapterTitle = "CH1")
        assertEquals(1, progressOf(goalId).segments.size)

        // 조건 1: 챕터 추가 → 구역 증가
        val ch2 = repo.addChapter(goalId, "CH2")
        assertEquals(2, progressOf(goalId).segments.size)

        // 조건 2: CH2 에만 할 일 4개 → CH2 만 4칸
        val todos = (1..4).map { repo.addTodo(ch2, "할 일 $it") }
        progressOf(goalId).let {
            assertEquals(1, it.segments[0].cells.size)
            assertEquals(4, it.segments[1].cells.size)
        }

        // 조건 3: 세 번째만 완료
        repo.setTodoCompleted(todos[2], true)
        assertEquals(listOf(false, false, true, false), progressOf(goalId).segments[1].cells.map { it.filled })
        assertEquals(12, progressOf(goalId).percent) // (0 + 25) / 2 = 12.5 → 12

        // 조건 4: 완료 취소
        repo.setTodoCompleted(todos[2], false)
        assertEquals(0, progressOf(goalId).doneCells)

        // 조건 5: 할 일 삭제 → 재계산
        repo.setTodoCompleted(todos[0], true)
        val goal = repo.observeGoal(goalId).first()!!
        goal.sortedChapters[1].sortedTodos.drop(1).forEach { repo.deleteTodo(it) }
        assertEquals(50, progressOf(goalId).percent) // CH1 0%, CH2 1/1 = 100%

        // 챕터 삭제 시 할 일도 함께 삭제 (CASCADE)
        repo.deleteChapter(goal.sortedChapters[1].chapter)
        assertEquals(1, progressOf(goalId).segments.size)

        // 그룹 삭제 시 목표는 남고 그룹 없음으로 (SET_NULL)
        repo.deleteGroup(repo.getGroups().single())
        assertNull(repo.observeGoal(goalId).first()!!.goal.groupId)
    }
}
