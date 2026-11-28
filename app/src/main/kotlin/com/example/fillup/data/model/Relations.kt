package com.example.fillup.data.model

import androidx.room.Embedded
import androidx.room.Relation

/** 챕터 + 소속 할 일 */
data class ChapterWithTodos(
    @Embedded val chapter: Chapter,
    @Relation(parentColumn = "id", entityColumn = "chapter_id")
    val todos: List<Todo>,
) {
    /** Room @Relation 은 순서를 보장하지 않으므로 화면/계산에는 항상 이 값을 쓴다. */
    val sortedTodos: List<Todo>
        get() = todos.sortedWith(compareBy({ it.sortOrder }, { it.id }))
}

/** 목표 + 챕터 + 할 일 전체 트리. 진행률 바 한 개를 그리는 데 필요한 모든 데이터. */
data class GoalWithChapters(
    @Embedded val goal: Goal,
    @Relation(entity = Chapter::class, parentColumn = "id", entityColumn = "goal_id")
    val chapters: List<ChapterWithTodos>,
) {
    val sortedChapters: List<ChapterWithTodos>
        get() = chapters.sortedWith(compareBy({ it.chapter.sortOrder }, { it.chapter.id }))
}
