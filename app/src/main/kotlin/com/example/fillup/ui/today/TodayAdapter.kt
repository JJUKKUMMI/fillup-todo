package com.example.fillup.ui.today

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
import com.example.fillup.data.model.TodoWithContext
import com.example.fillup.databinding.ItemTodayEmptyBinding
import com.example.fillup.databinding.ItemTodaySectionBinding
import com.example.fillup.databinding.ItemTodayTodoBinding
import com.example.fillup.utils.DateUtils
import com.example.fillup.utils.GoalColors

sealed interface TodayItem {
    val key: String

    data class Section(val kind: SectionKind, val count: Int, val date: Long, val collapsed: Boolean = false) : TodayItem {
        override val key = "section_$kind"
    }

    data class Todo(val item: TodoWithContext, val kind: SectionKind, val today: Long) : TodayItem {
        override val key = "todo_${item.todo.id}"
    }

    data class Empty(val isToday: Boolean) : TodayItem {
        override val key = "empty"
    }

    companion object {
        fun from(state: TodayUiState): List<TodayItem> {
            if (state.sections.isEmpty()) return listOf(Empty(state.selected == state.today))
            return state.sections.flatMap { section ->
                val folded = section.kind in state.collapsed
                listOf(Section(section.kind, section.todos.size, state.selected, folded)) +
                    if (folded) emptyList() else section.todos.map { Todo(it, section.kind, state.today) }
            }
        }
    }
}

class TodayAdapter(
    private val onCheck: (TodoWithContext) -> Unit,
    private val onClick: (TodoWithContext) -> Unit,
    private val onSectionClick: (SectionKind) -> Unit,
) : ListAdapter<TodayItem, RecyclerView.ViewHolder>(Diff) {

    override fun getItemViewType(position: Int) = when (getItem(position)) {
        is TodayItem.Section -> TYPE_SECTION
        is TodayItem.Todo -> TYPE_TODO
        is TodayItem.Empty -> TYPE_EMPTY
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        return when (viewType) {
            TYPE_SECTION -> SectionVH(ItemTodaySectionBinding.inflate(inflater, parent, false))
            TYPE_TODO -> TodoVH(ItemTodayTodoBinding.inflate(inflater, parent, false))
            else -> EmptyVH(ItemTodayEmptyBinding.inflate(inflater, parent, false))
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        when (val item = getItem(position)) {
            is TodayItem.Section -> (holder as SectionVH).bind(item)
            is TodayItem.Todo -> (holder as TodoVH).bind(item)
            is TodayItem.Empty -> (holder as EmptyVH).bind(item)
        }
    }

    private inner class SectionVH(private val b: ItemTodaySectionBinding) : RecyclerView.ViewHolder(b.root) {
        fun bind(item: TodayItem.Section) {
            val ctx = b.root.context
            val (text, colorRes) = when (item.kind) {
                SectionKind.OVERDUE -> ctx.getString(R.string.today_section_overdue) to R.color.danger
                SectionKind.DUE_TODAY -> ctx.getString(R.string.today_section_due_today) to R.color.goal_orange
                SectionKind.DUE_ON_DATE ->
                    ctx.getString(R.string.today_section_due_on, DateUtils.monthDay(item.date)) to R.color.goal_orange
                SectionKind.DONE -> ctx.getString(R.string.today_section_done) to R.color.goal_green
            }
            val color = ContextCompat.getColor(ctx, colorRes)
            b.title.text = text
            b.title.setTextColor(color)
            b.count.text = item.count.toString()
            b.count.setTextColor(color)
            b.count.backgroundTintList = ColorStateList.valueOf(GoalColors.tint(color))

            // 머리를 누르면 접기/펼치기
            b.chevron.rotation = if (item.collapsed) 0f else 180f
            b.root.contentDescription = ctx.getString(
                if (item.collapsed) R.string.today_section_expand else R.string.today_section_collapse, text,
            )
            b.root.setOnClickListener { onSectionClick(item.kind) }
        }
    }

    private inner class TodoVH(private val b: ItemTodayTodoBinding) : RecyclerView.ViewHolder(b.root) {
        fun bind(item: TodayItem.Todo) {
            val ctx = b.root.context
            val twc = item.item
            val todo = twc.todo
            val done = todo.isCompleted

            b.check.setImageResource(if (done) R.drawable.ic_check_circle else R.drawable.ic_circle_outline)
            b.check.imageTintList = ColorStateList.valueOf(
                if (done) ContextCompat.getColor(ctx, R.color.goal_green) else ContextCompat.getColor(ctx, R.color.text_muted),
            )
            b.check.contentDescription = ctx.getString(
                if (done) R.string.todo_mark_undone else R.string.todo_mark_done, todo.title,
            )
            b.check.setOnClickListener { onCheck(twc) }
            b.card.setOnClickListener { onClick(twc) }

            b.title.text = todo.title
            b.title.paintFlags = if (done) b.title.paintFlags or Paint.STRIKE_THRU_TEXT_FLAG
            else b.title.paintFlags and Paint.STRIKE_THRU_TEXT_FLAG.inv()
            b.title.setTextColor(ContextCompat.getColor(ctx, if (done) R.color.text_muted else R.color.text_primary))

            b.goalDot.backgroundTintList = ColorStateList.valueOf(twc.goalColor)
            b.context.text = ctx.getString(R.string.today_context, twc.goalTitle, twc.chapterTitle)

            // 기한 초과: '어제' / 'N일 전' 빨간 배지
            val due = todo.dueDate
            val overdueDays = if (item.kind == SectionKind.OVERDUE && due != null) DateUtils.daysBetween(due, item.today) else 0
            b.badge.isVisible = overdueDays > 0
            if (overdueDays > 0) {
                val red = ContextCompat.getColor(ctx, R.color.danger)
                b.badge.text = if (overdueDays == 1) ctx.getString(R.string.today_yesterday)
                else ctx.getString(R.string.today_days_ago, overdueDays)
                b.badge.setTextColor(red)
                b.badge.backgroundTintList = ColorStateList.valueOf(GoalColors.tint(red))
            }
        }
    }

    private class EmptyVH(private val b: ItemTodayEmptyBinding) : RecyclerView.ViewHolder(b.root) {
        fun bind(item: TodayItem.Empty) {
            b.title.setText(if (item.isToday) R.string.today_empty_today else R.string.today_empty_date)
        }
    }

    private object Diff : DiffUtil.ItemCallback<TodayItem>() {
        override fun areItemsTheSame(oldItem: TodayItem, newItem: TodayItem) = oldItem.key == newItem.key
        override fun areContentsTheSame(oldItem: TodayItem, newItem: TodayItem) = oldItem == newItem
    }

    private companion object {
        const val TYPE_SECTION = 1
        const val TYPE_TODO = 2
        const val TYPE_EMPTY = 3
    }
}
