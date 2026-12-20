package com.example.fillup

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.fillup.data.db.FillUpDatabase
import com.example.fillup.data.model.CalendarEvent
import com.example.fillup.data.model.EventType
import com.example.fillup.data.repository.FillUpRepository
import com.example.fillup.data.repository.GroupChoice
import com.example.fillup.utils.ProgressCalculator
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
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

    @Test fun createGoal_withNewGroup_createsBothAtomically() = runBlocking {
        val goalId = repo.createGoal(
            title = "  포트폴리오  ", color = 7, group = GroupChoice.New("사이드"),
            label = " ", firstChapterTitle = "기획",
        )
        val goal = repo.observeGoal(goalId).first()!!
        val group = repo.getGroups().single()
        assertEquals("포트폴리오", goal.goal.title)
        assertNull(goal.goal.label) // 공백 라벨은 저장하지 않음
        assertEquals(group.id, goal.goal.groupId)
        assertEquals("사이드", group.name)
        assertEquals(7, group.color) // 새 그룹은 목표 색을 따름
        assertEquals(listOf("기획"), goal.sortedChapters.map { it.chapter.title })
    }

    @Test fun createGoal_inCollapsedGroup_expandsIt() = runBlocking {
        val groupId = repo.addGroup("학기", 0)
        repo.setGroupExpanded(groupId, false)
        repo.createGoal("목표", 0, GroupChoice.Existing(groupId), firstChapterTitle = "")
        val group = repo.getGroups().single()
        assertEquals(true, group.isExpanded)
        // 빈 챕터 이름이면 챕터를 만들지 않음
        assertEquals(0, repo.observeActiveGoals().first().single().chapters.size)
    }

    @Test fun deleteGroup_keepsGoalsAsUngrouped() = runBlocking {
        val groupId = repo.addGroup("학기", 0)
        repo.createGoal("시험", 0, GroupChoice.Existing(groupId), firstChapterTitle = "1장")
        repo.deleteGroup(repo.getGroups().single())
        assertEquals(0, repo.getGroups().size)
        assertNull(repo.observeActiveGoals().first().single().goal.groupId)
    }

    @Test fun deleteGroup_withGoals_deletesActiveGoalsOnly() = runBlocking {
        val groupId = repo.addGroup("학기", 0)
        val otherGroupId = repo.addGroup("개인", 1)
        val active = repo.createGoal("시험", 0, GroupChoice.Existing(groupId), firstChapterTitle = "1장")
        val archived = repo.createGoal("지난 과제", 0, GroupChoice.Existing(groupId), firstChapterTitle = "")
        repo.archiveGoal(archived)
        repo.createGoal("여행", 1, GroupChoice.Existing(otherGroupId), firstChapterTitle = "")
        val chapterId = repo.observeGoal(active).first()!!.sortedChapters.single().chapter.id
        repo.addTodo(chapterId, "요약 정리")

        repo.deleteGroup(repo.getGroups().first { it.id == groupId }, withGoals = true)

        // 그 그룹의 목표와 안의 할 일은 지워지고, 다른 그룹의 목표는 남는다
        assertNull(repo.observeGoal(active).first())
        assertEquals(0, repo.observeAllTodos().first().size)
        assertEquals(listOf("여행"), repo.observeActiveGoals().first().map { it.goal.title })
        // 보관함의 목표는 지우지 않고 '그룹 없음' 으로 남긴다
        val kept = repo.observeArchivedGoals().first().single().goal
        assertEquals("지난 과제", kept.title)
        assertNull(kept.groupId)
        assertEquals(listOf("개인"), repo.getGroups().map { it.name })
    }

    @Test fun suggestGoalColor_picksLeastUsed() = runBlocking {
        val palette = listOf(1, 2, 3)
        assertEquals(1, repo.suggestGoalColor(palette))
        repo.createGoal("a", 1, GroupChoice.None)
        repo.createGoal("b", 2, GroupChoice.None)
        assertEquals(3, repo.suggestGoalColor(palette))
    }

    @Test fun restoreTodo_putsItBackInSameCell() = runBlocking {
        val goalId = repo.createGoal("목표", 0, GroupChoice.None, firstChapterTitle = "CH1")
        val chapterId = repo.observeGoal(goalId).first()!!.chapters.single().chapter.id
        (1..3).forEach { repo.addTodo(chapterId, "t$it") }
        val middle = repo.observeGoal(goalId).first()!!.sortedChapters[0].sortedTodos[1]
        repo.setTodoCompleted(middle.id, true)
        val completed = repo.observeGoal(goalId).first()!!.sortedChapters[0].sortedTodos[1]

        repo.deleteTodo(completed)
        assertEquals(2, progressOf(goalId).totalCells)

        repo.restoreTodo(completed)
        // 같은 id·순서·완료 상태로 복원 → 가운데 칸만 다시 채워짐
        assertEquals(listOf(false, true, false), progressOf(goalId).segments[0].cells.map { it.filled })
        assertEquals(completed.id, progressOf(goalId).segments[0].cells[1].todoId)
    }

    @Test fun observeTodosForRange_returnsOverdueDueAndCompletedWithContext() = runBlocking {
        val day = 24L * 60 * 60 * 1000
        val from = 100 * day
        val to = from + 7 * day
        val goalId = repo.createGoal("목표", 7, GroupChoice.None, firstChapterTitle = "CH1")
        val chapterId = repo.observeGoal(goalId).first()!!.chapters.single().chapter.id
        suspend fun add(title: String, due: Long?) =
            repo.addTodo(chapterId, title).also { id ->
                val t = repo.observeTodo(id).first()!!
                repo.updateTodo(t.copy(dueDate = due))
            }

        val overdue = add("기한 초과", from - 3 * day)
        val inWeek = add("이번 주 마감", from + 2 * day)
        add("다음 주 마감", to + day)
        add("마감 없음", null)
        // 마감일 없이 완료: 완료 시각이 실제 '지금'이라 과거 기간(from~to) 밖 → 제외되어야 함
        add("기간 밖 완료", null).also { repo.setTodoCompleted(it, true) }

        val result = repo.observeTodosForRange(from, to).first()
        // 다음 주 마감 / 마감 없음 / 기간 밖 완료는 빠지고, 마감일 순으로 정렬
        assertEquals(listOf(overdue, inWeek), result.map { it.todo.id })
        assertEquals("목표", result.first().goalTitle)
        assertEquals("CH1", result.first().chapterTitle)
        assertEquals(7, result.first().goalColor)
    }

    @Test fun calendar_dueTodosAndEvents_withGoalInfo() = runBlocking {
        val day = 24L * 60 * 60 * 1000
        val from = 200 * day
        val to = from + 35 * day
        val goalId = repo.createGoal("이론", 5, GroupChoice.None, firstChapterTitle = "CH1")
        val chapterId = repo.observeGoal(goalId).first()!!.chapters.single().chapter.id
        val inRange = repo.addTodo(chapterId, "범위 안").also {
            repo.updateTodo(repo.observeTodo(it).first()!!.copy(dueDate = from + 3 * day))
        }
        repo.addTodo(chapterId, "범위 밖").also {
            repo.updateTodo(repo.observeTodo(it).first()!!.copy(dueDate = to + day))
        }
        repo.setTodoCompleted(inRange, true) // 완료해도 캘린더에는 남는다

        repo.addEvent(CalendarEvent(title = "  기말고사 ", date = from + 10 * day, goalId = goalId, type = EventType.EXAM))
        repo.addEvent(CalendarEvent(title = "기타 일정", date = from + 11 * day))

        val todos = repo.observeTodosDueBetween(from, to).first()
        assertEquals(listOf("범위 안"), todos.map { it.todo.title })

        val events = repo.observeEvents(from, to).first()
        assertEquals(listOf("기말고사", "기타 일정"), events.map { it.event.title }) // 앞뒤 공백 제거
        assertEquals("이론", events[0].goalTitle)
        assertEquals(5, events[0].goalColor)
        assertNull(events[1].goalTitle)

        // 목표를 지워도 일정은 남고 연결만 풀린다 (SET_NULL)
        repo.deleteGoal(repo.observeGoal(goalId).first()!!.goal)
        val after = repo.observeEvents(from, to).first()
        assertEquals(2, after.size)
        assertNull(after[0].event.goalId)
    }

    @Test fun archive_hidesGoalFromActiveListsButKeepsRecords() = runBlocking {
        val goalId = repo.createGoal("시험", 3, GroupChoice.None, firstChapterTitle = "CH1")
        val chapterId = repo.observeGoal(goalId).first()!!.chapters.single().chapter.id
        val todoId = repo.addTodo(chapterId, "복습")
        repo.setTodoCompleted(todoId, true)

        repo.archiveGoal(goalId)
        assertEquals(emptyList<Long>(), repo.observeActiveGoals().first().map { it.goal.id })
        assertEquals(emptyList<Long>(), repo.observeOpenTodos().first().map { it.todo.id })
        val archived = repo.observeArchivedGoals().first().single()
        assertEquals(goalId, archived.goal.id)
        assertNotNull(archived.goal.archivedAt)
        // 완료 기록은 남아 통계에 계속 잡힌다
        assertEquals(1, repo.observeCompletedTimes(0, Long.MAX_VALUE).first().size)

        repo.unarchiveGoal(goalId)
        assertEquals(listOf(goalId), repo.observeActiveGoals().first().map { it.goal.id })
        assertEquals(emptyList<Long>(), repo.observeArchivedGoals().first().map { it.goal.id })
        assertNull(repo.observeGoal(goalId).first()!!.goal.archivedAt)
    }

    @Test fun updateGoalDetails_changesFieldsAndMovesGroup() = runBlocking {
        val a = repo.addGroup("A", 1)
        repo.addGoal("기존", 1, a)
        val goalId = repo.createGoal("목표", 3, GroupChoice.None, label = "STUDY")
        val goal = repo.observeGoal(goalId).first()!!.goal

        repo.updateGoalDetails(goal, "  새 이름 ", 5, GroupChoice.Existing(a), label = "시험", dueDate = 1234L)
        repo.observeGoal(goalId).first()!!.goal.let {
            assertEquals("새 이름", it.title)
            assertEquals(5, it.color)
            assertEquals(a, it.groupId)
            assertEquals("시험", it.label)
            assertEquals(1234L, it.dueDate)
            assertEquals(1, it.sortOrder) // 옮긴 그룹의 맨 뒤
        }

        // 새 그룹을 만들어 옮기고, 라벨은 비우면 없음
        repo.updateGoalDetails(repo.observeGoal(goalId).first()!!.goal, "새 이름", 5, GroupChoice.New("B"), label = " ", dueDate = null)
        val moved = repo.observeGoal(goalId).first()!!.goal
        assertEquals("B", repo.getGroups().single { it.id == moved.groupId }.name)
        assertNull(moved.label)
        assertNull(moved.dueDate)
    }

    @Test fun groupAndChapterLabelEdits() = runBlocking {
        val groupId = repo.addGroup("학기", 1)
        repo.updateGroup(repo.getGroups().single(), " 2학기 ", 7)
        repo.getGroups().single().let {
            assertEquals("2학기", it.name)
            assertEquals(7, it.color)
            assertEquals(groupId, it.id)
        }

        val goalId = repo.createGoal("목표", 0, GroupChoice.None, firstChapterTitle = "CH")
        val chapter = repo.observeGoal(goalId).first()!!.chapters.single().chapter
        repo.setChapterLabel(chapter, " 9장 ")
        assertEquals("9장", repo.observeGoal(goalId).first()!!.chapters.single().chapter.label)
        repo.setChapterLabel(chapter, "") // 비우면 CH01 표시로
        assertNull(repo.observeGoal(goalId).first()!!.chapters.single().chapter.label)
    }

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
