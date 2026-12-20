package com.example.fillup

import com.example.fillup.data.model.Goal
import com.example.fillup.data.model.Todo
import com.example.fillup.data.model.TodoWithContext
import com.example.fillup.ui.search.SearchItem
import com.example.fillup.ui.search.SearchModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchModelTest {

    private val mobile = Goal(id = 1, groupId = null, title = "모바일 프로그래밍 시험", color = 0, label = "STUDY")
    private val trip = Goal(id = 2, groupId = null, title = "대만 견학 준비", color = 0, label = "TRIP", isArchived = true)
    private val goals = listOf(trip, mobile)

    private fun todo(id: Long, title: String, done: Boolean = false, memo: String = "") = TodoWithContext(
        todo = Todo(id = id, chapterId = 10, title = title, memo = memo, isCompleted = done),
        chapterTitle = "센서 및 NFC", goalId = 1, goalTitle = mobile.title, goalColor = 0,
    )

    private val todos = listOf(
        todo(1, "강의자료 복습", done = true),
        todo(2, "예제 코드 실습"),
        todo(3, "환전하기", memo = "강의 끝나고"),
    )

    @Test
    fun blankQuery_returnsNothing() {
        assertTrue(SearchModel.search("  ", goals, todos).isEmpty())
    }

    @Test
    fun matchesGoalTitleAndLabel_ignoringCase() {
        val byLabel = SearchModel.search("trip", goals, todos)
        assertEquals(listOf("h_GOALS", "g_2"), byLabel.map { it.key })

        val byTitle = SearchModel.search("모바일", goals, todos)
        assertEquals(SearchItem.Header(SearchItem.Kind.GOALS, 1), byTitle.first())
    }

    @Test
    fun todos_matchTitleOrMemo_openFirst() {
        val result = SearchModel.search("강의", goals, todos)
        // 메모에 '강의' 가 든 미완료 할 일이 완료한 할 일보다 먼저
        assertEquals(listOf("h_TODOS", "t_3", "t_1"), result.map { it.key })
    }

    @Test
    fun activeGoalsBeforeArchived() {
        val result = SearchModel.search("", goals, todos) + SearchModel.search(" ", goals, todos)
        assertTrue(result.isEmpty())
        val both = SearchModel.search("준비", goals + mobile.copy(id = 3, title = "시험 준비"), todos)
        assertEquals(listOf("h_GOALS", "g_3", "g_2"), both.map { it.key })
    }
}
