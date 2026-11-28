package com.example.fillup.ui.detail

import androidx.annotation.ColorInt
import com.example.fillup.data.model.Chapter
import com.example.fillup.data.model.Goal
import com.example.fillup.data.model.Todo
import com.example.fillup.utils.GoalProgress

/**
 * 목표 상세 목록의 한 줄.
 * 챕터 카드 하나를 [ChapterHeader] → [TodoRow]… (또는 [EmptyChapter]) → [AddTodo] 로 펼쳐 둔다.
 * 이렇게 해야 할 일을 추가할 때 입력 줄([AddTodo])이 다시 그려지지 않아 키보드 포커스가 유지된다.
 */
sealed interface GoalDetailItem {
    val key: String

    data class Summary(
        val goal: Goal,
        val progress: GoalProgress,
        val chapterTitles: List<String>,
    ) : GoalDetailItem {
        override val key = "summary"
    }

    data class ChapterHeader(
        val chapter: Chapter,
        /** 1부터 시작 (CH01, CH02 …) */
        val number: Int,
        val fraction: Float,
        @param:ColorInt val color: Int,
    ) : GoalDetailItem {
        override val key = "chapter_${chapter.id}"
    }

    data class TodoRow(
        val todo: Todo,
        @param:ColorInt val color: Int,
    ) : GoalDetailItem {
        override val key = "todo_${todo.id}"
    }

    /** 할 일이 없는 챕터: 챕터 자체를 완료 표시할 수 있는 줄 */
    data class EmptyChapter(
        val chapter: Chapter,
        @param:ColorInt val color: Int,
    ) : GoalDetailItem {
        override val key = "empty_${chapter.id}"
    }

    data class AddTodo(
        val chapterId: Long,
        val editing: Boolean,
    ) : GoalDetailItem {
        override val key = "add_${chapterId}"
    }

    data class AddChapter(val showHint: Boolean) : GoalDetailItem {
        override val key = "add_chapter"
    }
}
