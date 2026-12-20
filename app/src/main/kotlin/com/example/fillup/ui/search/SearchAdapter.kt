package com.example.fillup.ui.search

import android.content.res.ColorStateList
import android.graphics.Paint
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.example.fillup.R
import com.example.fillup.databinding.ItemSearchHeaderBinding
import com.example.fillup.databinding.ItemSearchResultBinding

class SearchAdapter(
    private val onClick: (SearchItem) -> Unit,
) : ListAdapter<SearchItem, RecyclerView.ViewHolder>(Diff) {

    override fun getItemViewType(position: Int) = when (getItem(position)) {
        is SearchItem.Header -> TYPE_HEADER
        else -> TYPE_RESULT
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        return if (viewType == TYPE_HEADER) {
            HeaderVH(ItemSearchHeaderBinding.inflate(inflater, parent, false))
        } else {
            ResultVH(ItemSearchResultBinding.inflate(inflater, parent, false))
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        when (val item = getItem(position)) {
            is SearchItem.Header -> (holder as HeaderVH).bind(item)
            else -> (holder as ResultVH).bind(item)
        }
    }

    class HeaderVH(private val b: ItemSearchHeaderBinding) : RecyclerView.ViewHolder(b.root) {
        fun bind(item: SearchItem.Header) {
            val ctx = b.root.context
            val name = ctx.getString(
                if (item.kind == SearchItem.Kind.GOALS) R.string.search_section_goals else R.string.search_section_todos,
            )
            b.title.text = ctx.getString(R.string.search_section_format, name, item.count)
        }
    }

    inner class ResultVH(private val b: ItemSearchResultBinding) : RecyclerView.ViewHolder(b.root) {
        fun bind(item: SearchItem) {
            val ctx = b.root.context
            when (item) {
                is SearchItem.GoalResult -> {
                    val goal = item.goal
                    b.dot.backgroundTintList = ColorStateList.valueOf(goal.color)
                    b.title.text = goal.title
                    setStrike(false)
                    b.subtitle.isVisible = !goal.label.isNullOrBlank()
                    b.subtitle.text = goal.label
                    b.tag.isVisible = goal.isArchived
                    b.tag.text = ctx.getString(R.string.search_tag_archived)
                }
                is SearchItem.TodoResult -> {
                    val t = item.item
                    b.dot.backgroundTintList = ColorStateList.valueOf(t.goalColor)
                    b.title.text = t.todo.title
                    setStrike(t.todo.isCompleted)
                    b.subtitle.isVisible = true
                    b.subtitle.text = ctx.getString(R.string.today_context, t.goalTitle, t.chapterTitle)
                    b.tag.isVisible = t.todo.isCompleted
                    b.tag.text = ctx.getString(R.string.search_tag_done)
                }
                is SearchItem.Header -> Unit
            }
            b.card.setOnClickListener { onClick(item) }
        }

        private fun setStrike(on: Boolean) {
            b.title.paintFlags = if (on) b.title.paintFlags or Paint.STRIKE_THRU_TEXT_FLAG
            else b.title.paintFlags and Paint.STRIKE_THRU_TEXT_FLAG.inv()
            b.title.alpha = if (on) 0.6f else 1f
        }
    }

    private object Diff : DiffUtil.ItemCallback<SearchItem>() {
        override fun areItemsTheSame(oldItem: SearchItem, newItem: SearchItem) = oldItem.key == newItem.key
        override fun areContentsTheSame(oldItem: SearchItem, newItem: SearchItem) = oldItem == newItem
    }

    private companion object {
        const val TYPE_HEADER = 1
        const val TYPE_RESULT = 2
    }
}
