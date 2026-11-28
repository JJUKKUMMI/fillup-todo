package com.example.fillup.ui.calendar

import android.content.res.ColorStateList
import android.graphics.Paint
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.example.fillup.R
import com.example.fillup.data.model.EventType
import com.example.fillup.data.model.Priority
import com.example.fillup.databinding.ItemTodayTodoBinding
import com.example.fillup.utils.GoalColors

/** 선택한 날의 할 일·일정 목록 (오늘 탭의 카드 레이아웃을 그대로 사용) */
class CalendarEntryAdapter(
    private val onCheck: (CalendarEntry) -> Unit,
    private val onClick: (CalendarEntry) -> Unit,
) : ListAdapter<CalendarEntry, CalendarEntryAdapter.VH>(Diff) {

    /** 'D-N', '오늘' 표시 기준일 */
    var today: Long = 0

    inner class VH(val b: ItemTodayTodoBinding) : RecyclerView.ViewHolder(b.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        VH(ItemTodayTodoBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: VH, position: Int) {
        val b = holder.b
        val ctx = b.root.context
        val entry = getItem(position)
        val done = entry.done

        val (title, color, context, priorityHigh) = when (entry) {
            is CalendarEntry.TodoEntry -> Quad(
                entry.item.todo.title,
                entry.item.goalColor,
                ctx.getString(R.string.today_context, entry.item.goalTitle, entry.item.chapterTitle),
                entry.item.todo.priority == Priority.HIGH,
            )
            is CalendarEntry.EventEntry -> {
                val typeName = ctx.getString(
                    when (entry.item.event.type) {
                        EventType.EXAM -> R.string.event_type_exam
                        EventType.ASSIGNMENT -> R.string.event_type_assignment
                        EventType.OTHER -> R.string.event_type_other
                    },
                )
                Quad(
                    entry.item.event.title,
                    CalendarModel.eventColor(entry.item),
                    entry.item.goalTitle?.let { ctx.getString(R.string.calendar_event_context, typeName, it) } ?: typeName,
                    false,
                )
            }
        }

        b.check.setImageResource(if (done) R.drawable.ic_check_circle else R.drawable.ic_circle_outline)
        b.check.imageTintList = ColorStateList.valueOf(
            if (done) ContextCompat.getColor(ctx, R.color.goal_green) else ContextCompat.getColor(ctx, R.color.text_muted),
        )
        b.check.contentDescription = ctx.getString(
            when {
                entry is CalendarEntry.EventEntry && done -> R.string.event_mark_undone
                entry is CalendarEntry.EventEntry -> R.string.event_mark_done
                done -> R.string.todo_mark_undone
                else -> R.string.todo_mark_done
            },
            title,
        )
        b.check.setOnClickListener { onCheck(entry) }
        b.card.setOnClickListener { onClick(entry) }

        b.title.text = title
        b.title.paintFlags = if (done) b.title.paintFlags or Paint.STRIKE_THRU_TEXT_FLAG
        else b.title.paintFlags and Paint.STRIKE_THRU_TEXT_FLAG.inv()
        b.title.setTextColor(ContextCompat.getColor(ctx, if (done) R.color.text_muted else R.color.text_primary))
        b.priorityDot.isVisible = priorityHigh && !done
        b.goalDot.backgroundTintList = ColorStateList.valueOf(color)
        b.context.text = context

        // 오른쪽 배지: 오늘 / D-N (일정에서 D-Day 표시를 켠 경우) / 기한 지남
        val date = when (entry) {
            is CalendarEntry.TodoEntry -> entry.item.todo.dueDate
            is CalendarEntry.EventEntry -> entry.item.event.date
        }
        val daysLeft = date?.let { CalendarModel.daysLeft(it, today) }
        val showDday = entry is CalendarEntry.EventEntry && entry.item.event.showDday
        val (badgeText, badgeColor) = when {
            done || daysLeft == null -> null to 0
            daysLeft == 0 -> ctx.getString(R.string.calendar_today) to ContextCompat.getColor(ctx, R.color.goal_orange)
            daysLeft < 0 -> ctx.getString(R.string.calendar_overdue) to ContextCompat.getColor(ctx, R.color.danger)
            showDday -> ctx.getString(R.string.calendar_dday, daysLeft) to ContextCompat.getColor(ctx, R.color.danger)
            else -> null to 0
        }
        b.badge.isVisible = badgeText != null
        if (badgeText != null) {
            b.badge.text = badgeText
            b.badge.setTextColor(badgeColor)
            b.badge.backgroundTintList = ColorStateList.valueOf(GoalColors.tint(badgeColor))
        }
    }

    private data class Quad(val title: String, val color: Int, val context: String, val high: Boolean)

    private object Diff : DiffUtil.ItemCallback<CalendarEntry>() {
        override fun areItemsTheSame(o: CalendarEntry, n: CalendarEntry) = when {
            o is CalendarEntry.TodoEntry && n is CalendarEntry.TodoEntry -> o.item.todo.id == n.item.todo.id
            o is CalendarEntry.EventEntry && n is CalendarEntry.EventEntry -> o.item.event.id == n.item.event.id
            else -> false
        }
        override fun areContentsTheSame(o: CalendarEntry, n: CalendarEntry) = o == n
    }
}
