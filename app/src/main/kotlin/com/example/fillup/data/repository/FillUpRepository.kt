package com.example.fillup.data.repository

import androidx.room.withTransaction
import com.example.fillup.data.db.FillUpDatabase
import com.example.fillup.data.model.Chapter
import com.example.fillup.data.model.Goal
import com.example.fillup.data.model.GoalGroup
import com.example.fillup.data.model.GoalWithChapters
import com.example.fillup.data.model.Todo
import kotlinx.coroutines.flow.Flow

/**
 * 화면(ViewModel)이 사용하는 단일 진입점.
 * 진행률은 저장하지 않고 항상 Goal → Chapter → Todo 트리에서 계산하므로
 * 챕터/할 일을 추가·삭제·토글하면 Flow 가 다시 emit 되면서 자동으로 재계산된다.
 */
class FillUpRepository(private val db: FillUpDatabase) {

    private val groupDao = db.groupDao()
    private val goalDao = db.goalDao()
    private val chapterDao = db.chapterDao()
    private val todoDao = db.todoDao()

    // ── 조회 ──────────────────────────────────────────────
    fun observeGroups(): Flow<List<GoalGroup>> = groupDao.observeAll()
    fun observeActiveGoals(): Flow<List<GoalWithChapters>> = goalDao.observeActiveWithChapters()
    fun observeGoal(goalId: Long): Flow<GoalWithChapters?> = goalDao.observeWithChapters(goalId)
    fun observeTodo(todoId: Long): Flow<Todo?> = todoDao.observe(todoId)
    fun observeCompletedTimes(from: Long, to: Long): Flow<List<Long>> =
        todoDao.observeCompletedTimes(from, to)

    suspend fun getGroups(): List<GoalGroup> = groupDao.getAll()

    // ── 그룹 ──────────────────────────────────────────────
    suspend fun addGroup(name: String, color: Int): Long =
        groupDao.insert(GoalGroup(name = name, color = color, sortOrder = groupDao.nextSortOrder()))

    suspend fun setGroupExpanded(groupId: Long, expanded: Boolean) =
        groupDao.setExpanded(groupId, expanded)

    suspend fun deleteGroup(group: GoalGroup) = groupDao.delete(group)

    // ── 목표 ──────────────────────────────────────────────
    /** 목표 생성 + (선택) 첫 챕터를 한 트랜잭션으로 추가 */
    suspend fun addGoal(
        title: String,
        color: Int,
        groupId: Long?,
        label: String? = null,
        firstChapterTitle: String? = null,
    ): Long = db.withTransaction {
        val goalId = goalDao.insert(
            Goal(
                groupId = groupId, title = title, color = color, label = label,
                sortOrder = goalDao.nextSortOrder(groupId),
            ),
        )
        if (!firstChapterTitle.isNullOrBlank()) addChapter(goalId, firstChapterTitle)
        goalId
    }

    suspend fun updateGoal(goal: Goal) = goalDao.update(goal)
    suspend fun deleteGoal(goal: Goal) = goalDao.delete(goal)

    // ── 챕터 ──────────────────────────────────────────────
    suspend fun addChapter(goalId: Long, title: String): Long =
        chapterDao.insert(
            Chapter(goalId = goalId, title = title.trim(), sortOrder = chapterDao.nextSortOrder(goalId)),
        )

    suspend fun updateChapter(chapter: Chapter) = chapterDao.update(chapter)
    suspend fun setChapterCompleted(chapterId: Long, completed: Boolean) =
        chapterDao.setCompleted(chapterId, completed)

    suspend fun deleteChapter(chapter: Chapter) = chapterDao.delete(chapter)

    // ── 할 일 ─────────────────────────────────────────────
    suspend fun addTodo(chapterId: Long, title: String): Long =
        todoDao.insert(
            Todo(chapterId = chapterId, title = title.trim(), sortOrder = todoDao.nextSortOrder(chapterId)),
        )

    suspend fun updateTodo(todo: Todo) = todoDao.update(todo)

    suspend fun setTodoCompleted(todoId: Long, completed: Boolean) =
        todoDao.setCompleted(todoId, completed, if (completed) System.currentTimeMillis() else null)

    suspend fun deleteTodo(todo: Todo) = todoDao.delete(todo)
}
