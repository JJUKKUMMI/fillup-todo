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
 * 선택한 날이 오늘이면: 기한 초과 / 오늘 마감 / 오늘 완료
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
                TodaySection(SectionKind.OVERDUE, open.filter { (it.todo.dueDate ?: Long.MAX_VALUE) < today }),
                TodaySection(SectionKind.DUE_TODAY, open.filter(::dueOnSelected)),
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

    /** 오늘이 속한 주의 월~일 */
    fun week(today: Long, selected: Long, todos: List<TodoWithContext>): List<WeekDay> {
        val start = DateUtils.startOfWeek(today)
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
}
