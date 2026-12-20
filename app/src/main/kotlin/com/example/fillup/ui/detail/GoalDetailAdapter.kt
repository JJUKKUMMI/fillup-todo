package com.example.fillup.ui.detail

import android.content.res.ColorStateList
import android.graphics.Paint
import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.example.fillup.R
import com.example.fillup.data.model.Chapter
import com.example.fillup.data.model.Todo
import com.example.fillup.databinding.ItemAddChapterBinding
import com.example.fillup.databinding.ItemAddTodoBinding
import com.example.fillup.databinding.ItemChapterEmptyBinding
import com.example.fillup.databinding.ItemChapterHeaderBinding
import com.example.fillup.databinding.ItemDetailSummaryBinding
import com.example.fillup.databinding.ItemTodoRowBinding
import com.example.fillup.ui.common.FillProgressBar
import com.example.fillup.utils.DateUtils
import com.example.fillup.utils.GoalColors
import com.example.fillup.utils.ProgressCell
import com.example.fillup.utils.hideKeyboard
import com.example.fillup.utils.showKeyboard
import kotlin.math.roundToInt

class GoalDetailAdapter(private val callbacks: Callbacks) :
    ListAdapter<GoalDetailItem, RecyclerView.ViewHolder>(Diff) {

    interface Callbacks {
        fun onCellClick(cell: ProgressCell)
        fun onTodoCheck(todo: Todo)
        fun onTodoClick(todo: Todo)
        fun onChapterCheck(chapter: Chapter)
        fun onChapterMenu(chapter: Chapter, anchor: android.view.View)
        fun onStartAddTodo(chapterId: Long)
        fun onSubmitTodo(chapterId: Long, title: String)
        fun onCloseAddTodo()
        fun onPickNewTodoDue()
        fun onClearNewTodoDue()
        fun onAddChapter()
    }

    override fun getItemViewType(position: Int) = when (getItem(position)) {
        is GoalDetailItem.Summary -> TYPE_SUMMARY
        is GoalDetailItem.ChapterHeader -> TYPE_CHAPTER
        is GoalDetailItem.TodoRow -> TYPE_TODO
        is GoalDetailItem.EmptyChapter -> TYPE_EMPTY
        is GoalDetailItem.AddTodo -> TYPE_ADD_TODO
        is GoalDetailItem.AddChapter -> TYPE_ADD_CHAPTER
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        return when (viewType) {
            TYPE_SUMMARY -> SummaryVH(ItemDetailSummaryBinding.inflate(inflater, parent, false))
            TYPE_CHAPTER -> ChapterVH(ItemChapterHeaderBinding.inflate(inflater, parent, false))
            TYPE_TODO -> TodoVH(ItemTodoRowBinding.inflate(inflater, parent, false))
            TYPE_EMPTY -> EmptyVH(ItemChapterEmptyBinding.inflate(inflater, parent, false))
            TYPE_ADD_TODO -> AddTodoVH(ItemAddTodoBinding.inflate(inflater, parent, false))
            else -> AddChapterVH(ItemAddChapterBinding.inflate(inflater, parent, false))
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        when (val item = getItem(position)) {
            is GoalDetailItem.Summary -> (holder as SummaryVH).bind(item)
            is GoalDetailItem.ChapterHeader -> (holder as ChapterVH).bind(item)
            is GoalDetailItem.TodoRow -> (holder as TodoVH).bind(item)
            is GoalDetailItem.EmptyChapter -> (holder as EmptyVH).bind(item)
            is GoalDetailItem.AddTodo -> (holder as AddTodoVH).bind(item)
            is GoalDetailItem.AddChapter -> (holder as AddChapterVH).bind(item)
        }
    }

    /** 스와이프 삭제 가능 여부 (할 일 줄만) */
    fun todoAt(position: Int): Todo? = (getItem(position) as? GoalDetailItem.TodoRow)?.todo

    /** 챕터 카드 첫 줄의 위치 (홈 바에서 칸을 눌러 들어왔을 때 스크롤용) */
    fun positionOfChapter(chapterId: Long): Int =
        currentList.indexOfFirst { it is GoalDetailItem.ChapterHeader && it.chapter.id == chapterId }

    // ── ViewHolders ───────────────────────────────────────

    private inner class SummaryVH(private val b: ItemDetailSummaryBinding) : RecyclerView.ViewHolder(b.root) {
        fun bind(item: GoalDetailItem.Summary) {
            val ctx = b.root.context
            val color = item.goal.color
            b.percent.text = ctx.getString(R.string.percent_format, item.progress.percent)
            b.percent.setTextColor(color)
            b.progress.setProgress(item.progress, color)
            b.progress.onCellClickListener = FillProgressBar.OnCellClickListener { callbacks.onCellClick(it) }

            // 바 아래 챕터 이름 (각 구역과 같은 너비)
            b.chapterLabels.removeAllViews()
            item.chapterTitles.forEachIndexed { i, title ->
                b.chapterLabels.addView(
                    TextView(ctx).apply {
                        text = item.chapterBadges.getOrNull(i).orEmpty()
                        contentDescription = title
                        textSize = 10f
                        setTextColor(ContextCompat.getColor(ctx, R.color.text_muted))
                        setPadding(4, 0, 4, 0)
                        maxLines = 1
                    },
                    LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f),
                )
            }

            b.chipDone.text = ctx.getString(
                R.string.goal_meta_done, item.progress.doneCells, item.progress.totalCells,
            )
            val due = item.goal.dueDate
            b.chipDue.isVisible = due != null
            if (due != null) {
                val days = ((due - DateUtils.startOfToday()) / DateUtils.DAY_MILLIS).toInt()
                val (text, tone) = when {
                    // 다 채운 목표는 마감이 지났어도 경고 대신 날짜만
                    item.progress.percent >= 100 -> ctx.getString(R.string.goal_meta_due, DateUtils.monthDay(due)) to R.color.text_sub
                    days < 0 -> ctx.getString(R.string.detail_due_over) to R.color.danger
                    days == 0 -> ctx.getString(R.string.detail_due_today) to R.color.danger
                    days <= 7 -> ctx.getString(R.string.detail_due_dday, days) to R.color.goal_orange
                    else -> ctx.getString(R.string.goal_meta_due, DateUtils.monthDay(due)) to R.color.text_sub
                }
                val toneColor = ContextCompat.getColor(ctx, tone)
                b.chipDue.text = text
                b.chipDue.setTextColor(toneColor)
                b.chipDue.backgroundTintList = ColorStateList.valueOf(GoalColors.tint(toneColor))
            }
        }
    }

    private inner class ChapterVH(private val b: ItemChapterHeaderBinding) : RecyclerView.ViewHolder(b.root) {
        fun bind(item: GoalDetailItem.ChapterHeader) {
            val ctx = b.root.context
            val color = item.color
            b.badge.text = item.badge
            b.badge.setTextColor(color)
            b.badge.backgroundTintList = ColorStateList.valueOf(GoalColors.tint(color))
            b.title.text = item.chapter.title

            val percent = (item.fraction * 100).toInt()
            if (item.fraction >= 1f) {
                val green = ContextCompat.getColor(ctx, R.color.goal_green)
                b.status.text = ctx.getString(R.string.detail_chapter_done)
                b.status.setTextColor(green)
                b.status.backgroundTintList = ColorStateList.valueOf(GoalColors.tint(green))
            } else {
                b.status.text = ctx.getString(R.string.percent_format, percent)
                b.status.setTextColor(color)
                b.status.backgroundTintList = ColorStateList.valueOf(android.graphics.Color.TRANSPARENT)
            }
            b.line.setIndicatorColor(color)
            b.line.setProgressCompat((item.fraction * 1000).roundToInt(), true)
            b.btnMenu.setOnClickListener { callbacks.onChapterMenu(item.chapter, it) }
        }
    }

    private inner class TodoVH(private val b: ItemTodoRowBinding) : RecyclerView.ViewHolder(b.root) {
        fun bind(item: GoalDetailItem.TodoRow) {
            val ctx = b.root.context
            val todo = item.todo
            bindCheck(b.check, todo.isCompleted, item.color)
            b.check.contentDescription = ctx.getString(
                if (todo.isCompleted) R.string.todo_mark_undone else R.string.todo_mark_done, todo.title,
            )
            b.check.setOnClickListener { callbacks.onTodoCheck(todo) }

            b.title.text = todo.title
            b.title.paintFlags = if (todo.isCompleted) {
                b.title.paintFlags or Paint.STRIKE_THRU_TEXT_FLAG
            } else {
                b.title.paintFlags and Paint.STRIKE_THRU_TEXT_FLAG.inv()
            }
            b.title.setTextColor(
                ContextCompat.getColor(ctx, if (todo.isCompleted) R.color.text_muted else R.color.text_primary),
            )
            b.title.setOnClickListener { callbacks.onTodoClick(todo) }

            val due = todo.dueDate
            b.due.isVisible = due != null && !todo.isCompleted
            if (due != null) {
                val days = ((due - DateUtils.startOfToday()) / DateUtils.DAY_MILLIS).toInt()
                val tone = ContextCompat.getColor(ctx, if (days <= 0) R.color.danger else R.color.goal_orange)
                b.due.text = if (days == 0) ctx.getString(R.string.todo_due_today) else DateUtils.monthDay(due)
                b.due.setTextColor(tone)
                b.due.backgroundTintList = ColorStateList.valueOf(GoalColors.tint(tone))
            }
        }
    }

    private inner class EmptyVH(private val b: ItemChapterEmptyBinding) : RecyclerView.ViewHolder(b.root) {
        fun bind(item: GoalDetailItem.EmptyChapter) {
            val done = item.chapter.isCompleted
            bindCheck(b.check, done, item.color)
            b.check.contentDescription = b.root.context.getString(
                if (done) R.string.chapter_mark_undone else R.string.chapter_mark_done,
            )
            b.check.setOnClickListener { callbacks.onChapterCheck(item.chapter) }
        }
    }

    private inner class AddTodoVH(private val b: ItemAddTodoBinding) : RecyclerView.ViewHolder(b.root) {
        private var chapterId = 0L

        init {
            b.btnAdd.setOnClickListener { callbacks.onStartAddTodo(chapterId) }
            b.btnClose.setOnClickListener { callbacks.onCloseAddTodo() }
            b.btnDue.setOnClickListener { callbacks.onPickNewTodoDue() }
            b.dueChip.setOnClickListener { callbacks.onClearNewTodoDue() }
            // 빈 값일 때는 아무것도 하지 않는다 (입력 줄 닫기는 X 버튼으로만).
            // 입력 줄은 그대로 두고 다음 할 일을 이어서 입력한다.
            b.input.setOnEditorActionListener { _, actionId, event ->
                // 하드웨어 Enter(PC 키보드 등)는 IME_NULL + 키 이벤트로 누를 때·뗄 때 두 번 온다.
                // 처리하지 않으면 TextView 가 '다음 칸'으로 포커스를 옮기려다 RecyclerView 안에서 앱이 죽는다.
                val isEnterKey = event?.keyCode == KeyEvent.KEYCODE_ENTER
                if (actionId != EditorInfo.IME_ACTION_DONE && !isEnterKey) return@setOnEditorActionListener false
                if (isEnterKey && event?.action != KeyEvent.ACTION_DOWN) return@setOnEditorActionListener true
                val text = b.input.text?.toString().orEmpty()
                if (text.isNotBlank()) {
                    callbacks.onSubmitTodo(chapterId, text)
                    b.input.text = null
                }
                true
            }
        }

        fun bind(item: GoalDetailItem.AddTodo) {
            val wasEditing = b.editor.isVisible && chapterId == item.chapterId
            chapterId = item.chapterId
            b.btnAdd.isVisible = !item.editing
            b.editor.isVisible = item.editing
            bindDue(item.due)
            if (item.editing && !wasEditing) {
                b.input.text = null
                b.input.showKeyboard()
            } else if (!item.editing && b.input.hasFocus()) {
                b.input.hideKeyboard()
                b.input.clearFocus()
            }
        }

        private fun bindDue(due: Long?) {
            val ctx = b.root.context
            b.dueChip.isVisible = due != null
            b.btnDue.imageTintList = ColorStateList.valueOf(
                ContextCompat.getColor(ctx, if (due != null) R.color.primary else R.color.text_muted),
            )
            if (due != null) {
                val date = DateUtils.monthDayWeek(due)
                b.dueChip.text = ctx.getString(R.string.detail_add_todo_due_chip, date)
                b.dueChip.contentDescription = ctx.getString(R.string.detail_add_todo_due_clear, date)
            }
        }
    }

    private inner class AddChapterVH(private val b: ItemAddChapterBinding) : RecyclerView.ViewHolder(b.root) {
        init {
            b.btnAddChapter.setOnClickListener { callbacks.onAddChapter() }
        }

        fun bind(item: GoalDetailItem.AddChapter) {
            b.hint.isVisible = item.showHint
        }
    }

    private fun bindCheck(view: android.widget.ImageView, checked: Boolean, color: Int) {
        val ctx = view.context
        view.setImageResource(if (checked) R.drawable.ic_check_circle else R.drawable.ic_circle_outline)
        view.imageTintList = ColorStateList.valueOf(
            if (checked) color else ContextCompat.getColor(ctx, R.color.text_muted),
        )
    }

    private object Diff : DiffUtil.ItemCallback<GoalDetailItem>() {
        override fun areItemsTheSame(oldItem: GoalDetailItem, newItem: GoalDetailItem) = oldItem.key == newItem.key
        override fun areContentsTheSame(oldItem: GoalDetailItem, newItem: GoalDetailItem) = oldItem == newItem

        // 입력 줄은 마감일만 바뀌어도 같은 ViewHolder 를 다시 쓰게 해서 입력 중인 글자·포커스를 지킨다
        override fun getChangePayload(oldItem: GoalDetailItem, newItem: GoalDetailItem): Any? =
            if (oldItem is GoalDetailItem.AddTodo && newItem is GoalDetailItem.AddTodo) Unit else null
    }

    private companion object {
        const val TYPE_SUMMARY = 1
        const val TYPE_CHAPTER = 2
        const val TYPE_TODO = 3
        const val TYPE_EMPTY = 4
        const val TYPE_ADD_TODO = 5
        const val TYPE_ADD_CHAPTER = 6
    }
}
