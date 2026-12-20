package com.example.fillup.ui.today

import com.example.fillup.data.model.TodoWithContext
import com.example.fillup.utils.DateUtils

enum class SectionKind { OVERDUE, DUE_TODAY, DUE_ON_DATE, DONE }

data class TodaySection(val kind: SectionKind, val todos: List<TodoWithContext>)

/** 이번 주 요일 줄의 한 칸 */
data class WeekDay(
    val date: Long,
    val isToday: Boolean,
    val isSelected: Boolean,
    /** 이 날 마감인 미완료 할 일이 있는지 (점 표시) */
    val hasDue: Boolean,
)

/**
 * 오늘 탭의 구역 나누기 (UI 와 분리된 순수 함수 → 단위 테스트 가능)
 *
 * 선택한 날이 오늘이면: 오늘 마감 / 기한 초과 / 오늘 완료
 * 다른 날이면:          그날 마감 / 그날 완료
 * 비어 있는 구역은 빼고 돌려준다.
 */
object TodaySections {

    fun build(today: Long, selected: Long, todos: List<TodoWithContext>): List<TodaySection> {
        val selectedEnd = DateUtils.addDays(selected, 1)
        fun dueOnSelected(t: TodoWithContext) = t.todo.dueDate?.let { it in selected until selectedEnd } == true

        val done = todos
            .filter { it.todo.isCompleted && (it.todo.completedAt ?: 0) in selected until selectedEnd }
            .sortedByDescending { it.todo.completedAt }
        val open = todos.filter { !it.todo.isCompleted }

        val sections = if (selected == today) {
            listOf(
                // 오늘 할 일이 먼저, 밀린 일은 그 아래
                TodaySection(SectionKind.DUE_TODAY, open.filter(::dueOnSelected)),
                TodaySection(SectionKind.OVERDUE, open.filter { (it.todo.dueDate ?: Long.MAX_VALUE) < today }),
                TodaySection(SectionKind.DONE, done),
            )
        } else {
            listOf(
                TodaySection(SectionKind.DUE_ON_DATE, open.filter(::dueOnSelected)),
                TodaySection(SectionKind.DONE, done),
            )
        }
        return sections.filter { it.todos.isNotEmpty() }
    }

    /** [weekStart](일요일)부터 토요일까지 7칸 */
    fun week(weekStart: Long, today: Long, selected: Long, todos: List<TodoWithContext>): List<WeekDay> {
        val start = DateUtils.startOfWeek(weekStart)
        return (0 until 7).map { i ->
            val day = DateUtils.addDays(start, i)
            val end = DateUtils.addDays(day, 1)
            WeekDay(
                date = day,
                isToday = day == today,
                isSelected = day == selected,
                hasDue = todos.any { !it.todo.isCompleted && it.todo.dueDate?.let { d -> d in day until end } == true },
            )
        }
    }

    /** 주를 옮겼을 때 선택할 날: 오늘이 든 주면 오늘, 아니면 그 주 일요일 */
    fun defaultSelection(weekStart: Long, today: Long): Long =
        if (DateUtils.startOfWeek(today) == weekStart) today else weekStart

    /** "12월 14일 – 20일", 달이 바뀌면 "11월 30일 – 12월 6일" */
    fun weekRangeLabel(weekStart: Long): String {
        val end = DateUtils.addDays(weekStart, 6)
        val sameMonth = DateUtils.startOfMonth(weekStart) == DateUtils.startOfMonth(end)
        val endText = if (sameMonth) "${DateUtils.dayOfMonth(end)}일" else DateUtils.monthDay(end)
        return "${DateUtils.monthDay(weekStart)} – $endText"
    }
}
