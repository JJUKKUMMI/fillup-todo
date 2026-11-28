package com.example.fillup

import com.example.fillup.data.model.CalendarEvent
import com.example.fillup.data.model.EventType
import com.example.fillup.data.model.EventWithGoal
import com.example.fillup.data.model.Todo
import com.example.fillup.data.model.TodoWithContext
import com.example.fillup.ui.calendar.CalendarEntry
import com.example.fillup.ui.calendar.CalendarModel
import com.example.fillup.utils.DateUtils
import com.example.fillup.utils.GoalColors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class CalendarModelTest {

    private fun day(year: Int, month: Int, d: Int) =
        Calendar.getInstance().apply { clear(); set(year, month, d) }.timeInMillis

    private val nov = day(2026, Calendar.NOVEMBER, 1) // 일요일 시작하는 달
    private val today = day(2026, Calendar.NOVEMBER, 26)

    private var id = 1L
    private fun todo(due: Long, color: Int, done: Boolean = false, goal: String = "G") = TodoWithContext(
        Todo(id = id++, chapterId = 1, title = "t", dueDate = due, isCompleted = done),
        chapterTitle = "CH", goalId = 1, goalTitle = goal, goalColor = color,
    )

    private fun event(date: Long, goalColor: Int? = null, type: EventType = EventType.EXAM, done: Boolean = false) =
        EventWithGoal(
            CalendarEvent(id = id++, title = "e", date = date, type = type, isCompleted = done),
            goalTitle = goalColor?.let { "목표" }, goalColor = goalColor,
        )

    @Test fun `2026년 11월은 일요일 1일부터 5줄 35칸`() {
        assertEquals(0, DateUtils.sundayIndex(nov))
        assertEquals(35, CalendarModel.cellCount(nov))
        val cells = CalendarModel.cells(nov, today, today, emptyList(), emptyList())
        assertEquals(1, cells.first().dayOfMonth)
        assertTrue(cells.first().inMonth)
        // 마지막 줄: 29, 30 다음은 12월 1~5일 (이번 달 아님)
        assertEquals(listOf(29, 30, 1, 2, 3, 4, 5), cells.takeLast(7).map { it.dayOfMonth })
        assertEquals(listOf(true, true, false, false, false, false, false), cells.takeLast(7).map { it.inMonth })
    }

    @Test fun `2026년 12월은 화요일 시작이라 앞에 11월 29·30일이 보인다`() {
        val dec = day(2026, Calendar.DECEMBER, 1)
        val cells = CalendarModel.cells(dec, today, dec, emptyList(), emptyList())
        assertEquals(listOf(29, 30, 1), cells.take(3).map { it.dayOfMonth })
        assertEquals(listOf(false, false, true), cells.take(3).map { it.inMonth })
        assertEquals(35, cells.size)
    }

    @Test fun `오늘과 선택한 날 표시`() {
        val sel = day(2026, Calendar.NOVEMBER, 14)
        val cells = CalendarModel.cells(nov, today, sel, emptyList(), emptyList())
        assertTrue(cells.single { it.dayOfMonth == 26 && it.inMonth }.isToday)
        assertTrue(cells.single { it.dayOfMonth == 14 }.isSelected)
        assertEquals(0, cells.first().weekday)
        assertEquals(6, cells[6].weekday)
    }

    @Test fun `점은 남은 할 일·일정의 색, 중복 없이 최대 3개`() {
        val d = day(2026, Calendar.NOVEMBER, 10)
        val todos = listOf(
            todo(d, 1), todo(d, 1), todo(d, 2), todo(d, 3), todo(d, 4),
            todo(d, 9, done = true), // 완료한 할 일은 점 없음
        )
        val cell = CalendarModel.cells(nov, today, today, todos, emptyList()).single { it.dayOfMonth == 10 }
        assertEquals(listOf(1, 2, 3), cell.dotColors)
    }

    @Test fun `목표 없는 일정은 유형 색, 완료한 일정은 점 없음`() {
        val d = day(2026, Calendar.NOVEMBER, 20)
        val events = listOf(event(d, type = EventType.EXAM), event(d, goalColor = 7), event(d, done = true, goalColor = 8))
        val cell = CalendarModel.cells(nov, today, today, emptyList(), events).single { it.dayOfMonth == 20 }
        assertEquals(listOf(GoalColors.palette[3], 7), cell.dotColors)
    }

    @Test fun `선택한 날 목록은 남은 것 먼저, 일정이 할 일보다 앞`() {
        val d = day(2026, Calendar.NOVEMBER, 26)
        val doneTodo = todo(d, 1, done = true)
        val openTodo = todo(d, 1)
        val ev = event(d)
        val other = todo(day(2026, Calendar.NOVEMBER, 27), 1)
        val entries = CalendarModel.entriesFor(d, listOf(doneTodo, openTodo, other), listOf(ev))
        assertEquals(3, entries.size)
        assertTrue(entries[0] is CalendarEntry.EventEntry)
        assertEquals(openTodo.todo.id, (entries[1] as CalendarEntry.TodoEntry).item.todo.id)
        assertTrue(entries[2].done)
    }

    @Test fun `범례는 이번 달에 있는 목표만, 중복 없이`() {
        val legend = CalendarModel.legend(
            nov,
            listOf(
                todo(day(2026, Calendar.NOVEMBER, 3), 1, goal = "이론"),
                todo(day(2026, Calendar.NOVEMBER, 9), 1, goal = "이론"),
                todo(day(2026, Calendar.DECEMBER, 1), 2, goal = "과제"), // 다음 달
            ),
            listOf(event(day(2026, Calendar.NOVEMBER, 20), type = EventType.OTHER)), // 목표 없는 일정
        )
        assertEquals(listOf("이론"), legend.map { it.name })
    }

    @Test fun `남은 날 수`() {
        assertEquals(18, CalendarModel.daysLeft(day(2026, Calendar.DECEMBER, 14), today))
        assertEquals(0, CalendarModel.daysLeft(today, today))
        assertFalse(CalendarModel.daysLeft(day(2026, Calendar.NOVEMBER, 25), today) >= 0)
    }
}
