package com.example.fillup.ui.stats

import android.content.res.ColorStateList
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.example.fillup.R
import com.example.fillup.databinding.ItemStatsGoalBinding

/** 목표별 진행률 목록 (누르면 목표 상세) */
class StatsGoalAdapter(
    private val onClick: (GoalStat) -> Unit,
) : ListAdapter<GoalStat, StatsGoalAdapter.ViewHolder>(Diff) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        ViewHolder(ItemStatsGoalBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: ViewHolder, position: Int) = holder.bind(getItem(position))

    inner class ViewHolder(private val b: ItemStatsGoalBinding) : RecyclerView.ViewHolder(b.root) {
        fun bind(item: GoalStat) {
            val goal = item.goal
            val progress = item.progress
            b.title.text = goal.title
            b.dot.backgroundTintList = ColorStateList.valueOf(goal.color)
            b.meta.text = b.root.context.getString(R.string.stats_goal_meta, progress.doneCells, progress.totalCells)
            b.progress.setProgress(progress, goal.color)
            b.root.setOnClickListener { onClick(item) }
        }
    }

    private object Diff : DiffUtil.ItemCallback<GoalStat>() {
        override fun areItemsTheSame(old: GoalStat, new: GoalStat) = old.goal.id == new.goal.id
        override fun areContentsTheSame(old: GoalStat, new: GoalStat) = old == new
    }
}
