package com.example.fillup.ui.calendar

import androidx.annotation.ColorInt
import com.example.fillup.data.model.EventType
import com.example.fillup.data.model.EventWithGoal
import com.example.fillup.data.model.TodoWithContext
import com.example.fillup.utils.DateUtils
import com.example.fillup.utils.GoalColors

/** 달력 한 칸 */
data class DayCell(
    val date: Long,
    val dayOfMonth: Int,
    val inMonth: Boolean,
    val isToday: Boolean,
    val isSelected: Boolean,
    /** 0=일 .. 6=토 */
    val weekday: Int,
    /** 그날 남은 할 일·일정의 색 (최대 3개, 중복 없음) */
    val dotColors: List<Int>,
)

/** 선택한 날의 목록 한 줄 */
sealed interface CalendarEntry {
    val done: Boolean

    data class TodoEntry(val item: TodoWithContext) : CalendarEntry {
        override val done get() = item.todo.isCompleted
    }

    data class EventEntry(val item: EventWithGoal) : CalendarEntry {
        override val done get() = item.event.isCompleted
    }
}

data class LegendItem(val name: String, @param:ColorInt val color: Int)

/**
 * 월간 캘린더 계산 (UI 와 분리된 순수 함수 → 단위 테스트 가능)
 * - 일요일 시작, 이번 달이 걸친 주만큼 (5~6줄)
 * - 점: 완료하지 않은 할 일·일정만, 목표 색으로
 */
object CalendarModel {

    /** 목표에 연결되지 않은 일정의 색 (유형별) */
    @ColorInt
    fun eventColor(event: EventWithGoal): Int = event.goalColor ?: when (event.event.type) {
        EventType.EXAM -> GoalColors.palette[3] // rose
        EventType.ASSIGNMENT -> GoalColors.palette[4] // orange
        EventType.OTHER -> GoalColors.palette[8] // blue
    }

    /** 화면에 보이는 첫 칸(이번 달 1일이 속한 주의 일요일) */
    fun gridStart(monthStart: Long): Long = DateUtils.addDays(monthStart, -DateUtils.sundayIndex(monthStart))

    /** 보이는 칸 수 (35 또는 42) */
    fun cellCount(monthStart: Long): Int {
        val used = DateUtils.sundayIndex(monthStart) + DateUtils.daysInMonth(monthStart)
        return ((used + 6) / 7) * 7
    }

    fun cells(
        monthStart: Long,
        today: Long,
        selected: Long,
        todos: List<TodoWithContext>,
        events: List<EventWithGoal>,
    ): List<DayCell> {
        val start = gridStart(monthStart)
        val nextMonth = DateUtils.addMonths(monthStart, 1)
        return (0 until cellCount(monthStart)).map { i ->
            val day = DateUtils.addDays(start, i)
            val end = DateUtils.addDays(day, 1)
            val colors = buildList {
                events.filter { !it.event.isCompleted && it.event.date in day until end }.forEach { add(eventColor(it)) }
                todos.filter { !it.todo.isCompleted && it.todo.dueDate?.let { d -> d in day until end } == true }
                    .forEach { add(it.goalColor) }
            }.distinct().take(MAX_DOTS)
            DayCell(
                date = day,
                dayOfMonth = DateUtils.dayOfMonth(day),
                inMonth = day >= monthStart && day < nextMonth,
                isToday = day == today,
                isSelected = day == selected,
                weekday = i % 7,
                dotColors = colors,
            )
        }
    }

    /** 선택한 날의 목록: 남은 것 먼저, 그 안에서는 일정 → 할 일 */
    fun entriesFor(date: Long, todos: List<TodoWithContext>, events: List<EventWithGoal>): List<CalendarEntry> {
        val end = DateUtils.addDays(date, 1)
        val dayEvents = events.filter { it.event.date in date until end }.map { CalendarEntry.EventEntry(it) }
        val dayTodos = todos.filter { it.todo.dueDate?.let { d -> d in date until end } == true }
            .map { CalendarEntry.TodoEntry(it) }
        return (dayEvents + dayTodos).sortedBy { it.done } // stable: 같은 그룹 안에서는 원래 순서 유지
    }

    /** 이번 달에 등장하는 목표 (범례) */
    fun legend(monthStart: Long, todos: List<TodoWithContext>, events: List<EventWithGoal>): List<LegendItem> {
        val nextMonth = DateUtils.addMonths(monthStart, 1)
        val fromTodos = todos.filter { (it.todo.dueDate ?: 0) in monthStart until nextMonth }
            .map { LegendItem(it.goalTitle, it.goalColor) }
        val fromEvents = events.filter { it.event.date in monthStart until nextMonth && it.goalTitle != null }
            .map { LegendItem(it.goalTitle!!, it.goalColor!!) }
        return (fromTodos + fromEvents).distinctBy { it.name to it.color }
    }

    /** 오늘부터 그 날까지 남은 날 수 (0 = 오늘, 음수 = 지남) */
    fun daysLeft(date: Long, today: Long): Int = DateUtils.daysBetween(today, date)

    private const val MAX_DOTS = 3
}
