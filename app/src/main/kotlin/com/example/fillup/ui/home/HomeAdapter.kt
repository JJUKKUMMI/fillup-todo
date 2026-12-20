package com.example.fillup.ui.home

import android.content.res.ColorStateList
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.example.fillup.R
import com.example.fillup.data.model.Goal
import com.example.fillup.databinding.ItemGoalCardBinding
import com.example.fillup.ui.common.FillProgressBar
import com.example.fillup.databinding.ItemGroupHeaderBinding
import com.example.fillup.databinding.ItemHomeEmptyBinding
import com.example.fillup.utils.DateUtils
import com.example.fillup.utils.GoalColors
import com.example.fillup.utils.ProgressCell

class HomeAdapter(
    private val onGroupClick: (HomeItem.GroupHeader) -> Unit,
    private val onGroupMenuClick: (HomeItem.GroupHeader, android.view.View) -> Unit,
    private val onGoalClick: (Goal) -> Unit,
    private val onGoalMoreClick: (Goal, android.view.View) -> Unit,
    private val onCellClick: (Goal, ProgressCell) -> Unit,
) : ListAdapter<HomeItem, RecyclerView.ViewHolder>(Diff) {

    override fun getItemViewType(position: Int): Int = when (getItem(position)) {
        is HomeItem.GroupHeader -> TYPE_GROUP
        is HomeItem.GoalCard -> TYPE_GOAL
        HomeItem.Empty -> TYPE_EMPTY
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        return when (viewType) {
            TYPE_GROUP -> GroupViewHolder(ItemGroupHeaderBinding.inflate(inflater, parent, false))
            TYPE_GOAL -> GoalViewHolder(ItemGoalCardBinding.inflate(inflater, parent, false))
            else -> object : RecyclerView.ViewHolder(
                ItemHomeEmptyBinding.inflate(inflater, parent, false).root,
            ) {}
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        when (val item = getItem(position)) {
            is HomeItem.GroupHeader -> (holder as GroupViewHolder).bind(item)
            is HomeItem.GoalCard -> (holder as GoalViewHolder).bind(item)
            HomeItem.Empty -> Unit
        }
    }

    inner class GroupViewHolder(private val b: ItemGroupHeaderBinding) : RecyclerView.ViewHolder(b.root) {
        fun bind(item: HomeItem.GroupHeader) {
            val ctx = b.root.context
            b.name.text = item.name.ifEmpty { ctx.getString(R.string.ungrouped) }
            b.dot.backgroundTintList = ColorStateList.valueOf(item.color)
            b.percent.text = ctx.getString(R.string.percent_format, item.percent)
            b.percent.setTextColor(item.color)

            val collapsible = item.groupId != null
            b.chevron.isVisible = collapsible
            b.chevron.rotation = if (item.expanded) 180f else 0f
            b.row.isClickable = collapsible
            b.row.contentDescription = if (collapsible) ctx.getString(R.string.toggle_group) else null
            b.row.setOnClickListener(if (collapsible) ({ onGroupClick(item) }) else null)
            // ⋮ 버튼(또는 길게 누르기)으로 그룹 수정·삭제 ('그룹 없음' 은 제외)
            b.btnMore.isVisible = collapsible
            b.btnMore.contentDescription = ctx.getString(R.string.group_more_description, item.name)
            b.btnMore.setOnClickListener { v -> onGroupMenuClick(item, v) }
            b.row.setOnLongClickListener(if (collapsible) ({ v -> onGroupMenuClick(item, v); true }) else null)
        }
    }

    inner class GoalViewHolder(private val b: ItemGoalCardBinding) : RecyclerView.ViewHolder(b.root) {
        fun bind(item: HomeItem.GoalCard) {
            val ctx = b.root.context
            val goal = item.goal
            val progress = item.progress

            b.accent.setBackgroundColor(goal.color)
            b.title.text = goal.title

            b.label.isVisible = !goal.label.isNullOrBlank()
            b.label.text = goal.label
            b.label.setTextColor(goal.color)
            b.label.backgroundTintList = ColorStateList.valueOf(GoalColors.tint(goal.color))

            b.progress.setProgress(progress, goal.color)
            b.progress.onCellClickListener = FillProgressBar.OnCellClickListener {
                onCellClick(goal, it)
            }

            b.meta.text = if (progress.segments.isEmpty()) {
                ctx.getString(R.string.goal_no_chapters)
            } else {
                buildList {
                    add(ctx.getString(R.string.goal_meta_done, progress.doneCells, progress.totalCells))
                    goal.dueDate?.let { add(ctx.getString(R.string.goal_meta_due, DateUtils.monthDay(it))) }
                }.joinToString(" · ")
            }

            b.card.setOnClickListener { onGoalClick(goal) }
            b.btnMore.setOnClickListener { onGoalMoreClick(goal, it) }
        }
    }

    private object Diff : DiffUtil.ItemCallback<HomeItem>() {
        override fun areItemsTheSame(oldItem: HomeItem, newItem: HomeItem) = oldItem.key == newItem.key
        override fun areContentsTheSame(oldItem: HomeItem, newItem: HomeItem) = oldItem == newItem
    }

    private companion object {
        const val TYPE_GROUP = 1
        const val TYPE_GOAL = 2
        const val TYPE_EMPTY = 3
    }
}
