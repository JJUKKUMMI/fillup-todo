package com.example.fillup.ui.archive

import android.content.res.ColorStateList
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.example.fillup.R
import com.example.fillup.databinding.ItemArchiveGoalBinding
import com.example.fillup.utils.DateUtils
import com.example.fillup.utils.GoalColors

class ArchiveAdapter(
    private val onClick: (ArchivedGoal) -> Unit,
    private val onMenu: (ArchivedGoal, View) -> Unit,
) : ListAdapter<ArchivedGoal, ArchiveAdapter.ViewHolder>(Diff) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        ViewHolder(ItemArchiveGoalBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: ViewHolder, position: Int) = holder.bind(getItem(position))

    inner class ViewHolder(private val b: ItemArchiveGoalBinding) : RecyclerView.ViewHolder(b.root) {
        fun bind(item: ArchivedGoal) {
            val ctx = b.root.context
            val goal = item.goal
            val progress = item.progress

            b.label.isVisible = !goal.label.isNullOrBlank()
            b.label.text = goal.label
            b.label.setTextColor(goal.color)
            b.label.backgroundTintList = ColorStateList.valueOf(GoalColors.tint(goal.color))
            b.title.text = goal.title
            b.progress.setProgress(progress, goal.color)

            b.meta.text = buildList {
                if (progress.segments.isNotEmpty()) {
                    add(ctx.getString(R.string.goal_meta_done, progress.doneCells, progress.totalCells))
                }
                goal.archivedAt?.let { add(ctx.getString(R.string.archive_meta_date, DateUtils.monthDay(it))) }
            }.joinToString(" · ")
            b.meta.isVisible = b.meta.text.isNotEmpty()

            b.root.setOnClickListener { onClick(item) }
            b.btnMore.setOnClickListener { onMenu(item, it) }
            b.btnMore.contentDescription = ctx.getString(R.string.archive_more_description, goal.title)
        }
    }

    private object Diff : DiffUtil.ItemCallback<ArchivedGoal>() {
        override fun areItemsTheSame(old: ArchivedGoal, new: ArchivedGoal) = old.goal.id == new.goal.id
        override fun areContentsTheSame(old: ArchivedGoal, new: ArchivedGoal) = old == new
    }
}
