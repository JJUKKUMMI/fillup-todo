package com.example.fillup.ui.search

import com.example.fillup.data.model.Goal
import com.example.fillup.data.model.TodoWithContext

/** 검색 결과 한 줄 */
sealed interface SearchItem {
    val key: String

    data class Header(val kind: Kind, val count: Int) : SearchItem {
        override val key get() = "h_$kind"
    }

    data class GoalResult(val goal: Goal) : SearchItem {
        override val key get() = "g_${goal.id}"
    }

    data class TodoResult(val item: TodoWithContext) : SearchItem {
        override val key get() = "t_${item.todo.id}"
    }

    enum class Kind { GOALS, TODOS }
}

object SearchModel {

    const val MAX_TODOS = 50

    /**
     * 목표(이름·라벨)와 할 일(제목·메모)을 대소문자 구분 없이 찾는다.
     * 진행 중인 목표가 보관한 목표보다, 미완료 할 일이 완료한 할 일보다 먼저 온다.
     */
    fun search(query: String, goals: List<Goal>, todos: List<TodoWithContext>): List<SearchItem> {
        val q = query.trim()
        if (q.isEmpty()) return emptyList()

        val goalHits = goals
            .filter { it.title.contains(q, ignoreCase = true) || it.label?.contains(q, ignoreCase = true) == true }
            .sortedBy { it.isArchived }
        val todoHits = todos
            .filter { it.todo.title.contains(q, ignoreCase = true) || it.todo.memo.contains(q, ignoreCase = true) }
            .sortedBy { it.todo.isCompleted }
            .take(MAX_TODOS)

        return buildList {
            if (goalHits.isNotEmpty()) {
                add(SearchItem.Header(SearchItem.Kind.GOALS, goalHits.size))
                goalHits.forEach { add(SearchItem.GoalResult(it)) }
            }
            if (todoHits.isNotEmpty()) {
                add(SearchItem.Header(SearchItem.Kind.TODOS, todoHits.size))
                todoHits.forEach { add(SearchItem.TodoResult(it)) }
            }
        }
    }
}
