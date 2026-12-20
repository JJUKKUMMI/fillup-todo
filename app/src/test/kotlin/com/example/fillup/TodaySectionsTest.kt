package com.example.fillup

import com.example.fillup.data.model.Todo
import com.example.fillup.data.model.TodoWithContext
import com.example.fillup.ui.today.SectionKind
import com.example.fillup.ui.today.TodaySections
import com.example.fillup.utils.DateUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class TodaySectionsTest {

    // 2026-11-26 (목) 자정
    private val today = Calendar.getInstance().apply { clear(); set(2026, Calendar.NOVEMBER, 26) }.timeInMillis
    private fun day(offset: Int) = DateUtils.addDays(today, offset)

    private var nextId = 1L
    private fun todo(due: Long? = null, completedAt: Long? = null) = TodoWithContext(
        todo = Todo(
            id = nextId++, chapterId = 1, title = "t", dueDate = due,
            isCompleted = completedAt != null, completedAt = completedAt,
        ),
        chapterTitle = "CH", goalId = 1, goalTitle = "G", goalColor = 0,
    )

    private fun ids(sections: List<com.example.fillup.ui.today.TodaySection>, kind: SectionKind) =
        sections.firstOrNull { it.kind == kind }?.todos?.map { it.todo.id }.orEmpty()

    @Test fun `오늘 화면은 기한 초과, 오늘 마감, 오늘 완료로 나뉜다`() {
        val overdue = todo(due = day(-2))
        val dueToday = todo(due = today)
        val doneToday = todo(due = day(-1), completedAt = today + 3_600_000) // 어제 마감이었지만 오늘 완료
        val future = todo(due = day(3))
        val doneYesterday = todo(completedAt = day(-1) + 3_600_000)

        val sections = TodaySections.build(today, today, listOf(overdue, dueToday, doneToday, future, doneYesterday))

        assertEquals(listOf(SectionKind.OVERDUE, SectionKind.DUE_TODAY, SectionKind.DONE), sections.map { it.kind })
        assertEquals(listOf(overdue.todo.id), ids(sections, SectionKind.OVERDUE))
        assertEquals(listOf(dueToday.todo.id), ids(sections, SectionKind.DUE_TODAY))
        assertEquals(listOf(doneToday.todo.id), ids(sections, SectionKind.DONE))
    }

    @Test fun `완료하면 기한 초과에서 빠지고 완료로 옮겨진다`() {
        val before = todo(due = day(-1))
        val after = before.copy(todo = before.todo.copy(isCompleted = true, completedAt = today + 60_000))
        assertEquals(listOf(before.todo.id), ids(TodaySections.build(today, today, listOf(before)), SectionKind.OVERDUE))
        val sections = TodaySections.build(today, today, listOf(after))
        assertTrue(ids(sections, SectionKind.OVERDUE).isEmpty())
        assertEquals(listOf(after.todo.id), ids(sections, SectionKind.DONE))
    }

    @Test fun `다른 날을 고르면 그날 마감과 그날 완료만 보인다`() {
        val dueThat = todo(due = day(1))
        val overdue = todo(due = day(-2))
        val doneThat = todo(completedAt = day(1) + 1000)
        val sections = TodaySections.build(today, day(1), listOf(dueThat, overdue, doneThat))

        assertEquals(listOf(SectionKind.DUE_ON_DATE, SectionKind.DONE), sections.map { it.kind })
        assertEquals(listOf(dueThat.todo.id), ids(sections, SectionKind.DUE_ON_DATE))
        assertEquals(listOf(doneThat.todo.id), ids(sections, SectionKind.DONE))
    }

    @Test fun `빈 구역은 빠진다`() {
        assertTrue(TodaySections.build(today, today, emptyList()).isEmpty())
    }

    @Test fun `요일 줄은 일요일부터 7일이고 미완료 마감이 있는 날에 점이 찍힌다`() {
        val week = TodaySections.week(DateUtils.startOfWeek(today), today, today, listOf(todo(due = day(1)), todo(due = day(2), completedAt = today)))
        assertEquals(7, week.size)
        assertEquals(day(-4), week.first().date) // 11/22 일요일
        assertTrue(week[4].isToday && week[4].isSelected)
        assertEquals(listOf(false, false, false, false, false, true, false), week.map { it.hasDue })
    }

    @Test fun `다음 주로 넘기면 그 주 일요일을 고르고, 이번 주면 오늘을 고른다`() {
        val thisWeek = DateUtils.startOfWeek(today)
        val nextWeek = DateUtils.addDays(thisWeek, 7)
        assertEquals(today, TodaySections.defaultSelection(thisWeek, today))
        assertEquals(nextWeek, TodaySections.defaultSelection(nextWeek, today))

        val week = TodaySections.week(nextWeek, today, nextWeek, emptyList())
        assertEquals(day(3), week.first().date) // 11/29 일요일
        assertTrue(week.none { it.isToday })
        assertTrue(week.first().isSelected)
    }

    @Test fun `주 기간 표시는 달이 바뀌면 끝 날짜에도 월을 붙인다`() {
        assertEquals("11월 22일 – 28일", TodaySections.weekRangeLabel(day(-4)))
        assertEquals("11월 29일 – 12월 5일", TodaySections.weekRangeLabel(day(3)))
    }
}
