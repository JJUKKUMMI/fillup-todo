package com.example.fillup.data.repository

import androidx.room.withTransaction
import com.example.fillup.data.db.FillUpDatabase
import com.example.fillup.data.model.CalendarEvent
import com.example.fillup.data.model.Chapter
import com.example.fillup.data.model.EventWithGoal
import com.example.fillup.data.model.FocusSession
import com.example.fillup.data.model.Goal
import com.example.fillup.data.model.GoalGroup
import com.example.fillup.data.model.GoalWithChapters
import com.example.fillup.data.model.TimerPreset
import com.example.fillup.data.model.Todo
import com.example.fillup.data.model.TodoWithContext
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
    private val focusDao = db.focusDao()
    private val presetDao = db.timerPresetDao()
    private val eventDao = db.eventDao()

    // ── 조회 ──────────────────────────────────────────────
    fun observeGroups(): Flow<List<GoalGroup>> = groupDao.observeAll()
    fun observeActiveGoals(): Flow<List<GoalWithChapters>> = goalDao.observeActiveWithChapters()
    fun observeGoal(goalId: Long): Flow<GoalWithChapters?> = goalDao.observeWithChapters(goalId)
    fun observeAllGoals(): Flow<List<Goal>> = goalDao.observeAll()
    fun observeArchivedGoals(): Flow<List<GoalWithChapters>> = goalDao.observeArchivedWithChapters()

    // ── 보관함 ────────────────────────────────────────────
    /** 보관하면 홈·오늘·캘린더·집중 목록에서 빠지고, 기록(통계)은 그대로 남는다 */
    suspend fun archiveGoal(goalId: Long) = goalDao.setArchived(goalId, true, System.currentTimeMillis())

    suspend fun unarchiveGoal(goalId: Long) = goalDao.setArchived(goalId, false, null)
    fun observeTodo(todoId: Long): Flow<Todo?> = todoDao.observe(todoId)
    fun observeCompletedTimes(from: Long, to: Long): Flow<List<Long>> =
        todoDao.observeCompletedTimes(from, to)

    // ── 집중 ──────────────────────────────────────────────
    fun observeOpenTodos(): Flow<List<TodoWithContext>> = todoDao.observeOpenWithContext()
    fun observeAllTodos(): Flow<List<TodoWithContext>> = todoDao.observeAllWithContext()
    fun observeTodoWithContext(todoId: Long): Flow<TodoWithContext?> = todoDao.observeWithContext(todoId)
    fun observeFocusSessions(from: Long, to: Long): Flow<List<FocusSession>> = focusDao.observeBetween(from, to)
    fun observeFocusSession(id: Long): Flow<FocusSession?> = focusDao.observe(id)

    /**
     * 세션 저장. 연결된 할 일이 있으면 목표 id 도 함께 기록 (목표별 집중 시간 통계용).
     * 타이머가 도는 동안 연결된 할 일이 삭제됐으면 할 일 연결 없이 시간만 기록한다
     * (없는 할 일 id 를 넣으면 외래 키 오류로 앱이 죽는다).
     */
    suspend fun saveFocusSession(session: FocusSession): Long {
        val goalId = session.todoId?.let { todoDao.goalIdOf(it) }
        val todoId = session.todoId.takeIf { goalId != null }
        return focusDao.insert(session.copy(todoId = todoId, goalId = goalId))
    }

    // ── 캘린더 ────────────────────────────────────────────
    /** 마감일이 [from, to) 인 할 일 */
    fun observeTodosDueBetween(from: Long, to: Long): Flow<List<TodoWithContext>> = todoDao.observeDueBetween(from, to)

    fun observeEvents(from: Long, to: Long): Flow<List<EventWithGoal>> = eventDao.observeBetween(from, to)

    suspend fun addEvent(event: CalendarEvent): Long = eventDao.insert(event.copy(title = event.title.trim()))
    suspend fun updateEvent(event: CalendarEvent) = eventDao.update(event.copy(title = event.title.trim()))
    suspend fun setEventCompleted(eventId: Long, completed: Boolean) = eventDao.setCompleted(eventId, completed)
    suspend fun deleteEvent(event: CalendarEvent) = eventDao.delete(event)

    // ── 내 타이머 ─────────────────────────────────────────
    fun observeTimerPresets(): Flow<List<TimerPreset>> = presetDao.observeAll()

    suspend fun addTimerPreset(name: String, minutes: Int): Long =
        presetDao.insert(TimerPreset(name = name.trim(), minutes = minutes, sortOrder = presetDao.nextSortOrder()))

    suspend fun updateTimerPreset(preset: TimerPreset, name: String, minutes: Int) =
        presetDao.update(preset.copy(name = name.trim(), minutes = minutes))

    suspend fun deleteTimerPreset(preset: TimerPreset) = presetDao.delete(preset)

    /** 오늘 탭: 기간 내 마감/완료 할 일 + 기한 초과 할 일 (목표·챕터 이름 포함) */
    fun observeTodosForRange(from: Long, to: Long): Flow<List<TodoWithContext>> =
        todoDao.observeForRange(from, to)

    suspend fun getGroups(): List<GoalGroup> = groupDao.getAll()

    // ── 그룹 ──────────────────────────────────────────────
    suspend fun addGroup(name: String, color: Int): Long =
        groupDao.insert(GoalGroup(name = name, color = color, sortOrder = groupDao.nextSortOrder()))

    suspend fun setGroupExpanded(groupId: Long, expanded: Boolean) =
        groupDao.setExpanded(groupId, expanded)

    /** withGoals 면 그룹 안의 (보관 안 한) 목표도 함께 지운다. 보관함의 목표는 '그룹 없음'으로 남는다 */
    suspend fun deleteGroup(group: GoalGroup, withGoals: Boolean = false) = db.withTransaction {
        if (withGoals) goalDao.deleteActiveInGroup(group.id)
        groupDao.delete(group)
    }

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

    /**
     * 목표 추가 화면에서 사용. 새 그룹 생성 → 목표 생성 → 첫 챕터 생성을 한 트랜잭션으로 처리한다.
     * 기존 그룹에 추가할 때 그 그룹이 접혀 있으면 펼쳐서 새 카드가 바로 보이게 한다.
     */
    suspend fun createGoal(
        title: String,
        color: Int,
        group: GroupChoice,
        label: String? = null,
        firstChapterTitle: String? = null,
    ): Long = db.withTransaction {
        val groupId = when (group) {
            GroupChoice.None -> null
            is GroupChoice.Existing -> group.groupId.also { groupDao.setExpanded(it, true) }
            is GroupChoice.New -> addGroup(group.name.trim(), color)
        }
        addGoal(
            title = title.trim(),
            color = color,
            groupId = groupId,
            label = label?.trim()?.takeIf { it.isNotEmpty() },
            firstChapterTitle = firstChapterTitle?.trim(),
        )
    }

    /** 팔레트 중 현재 가장 적게 쓰인 색 (동률이면 팔레트 순서상 앞쪽) */
    suspend fun suggestGoalColor(palette: List<Int>): Int {
        val used = goalDao.activeColors().groupingBy { it }.eachCount()
        return palette.minBy { used[it] ?: 0 }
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
    suspend fun addTodo(chapterId: Long, title: String, dueDate: Long? = null): Long =
        todoDao.insert(
            Todo(
                chapterId = chapterId, title = title.trim(), dueDate = dueDate,
                sortOrder = todoDao.nextSortOrder(chapterId),
            ),
        )

    suspend fun updateTodo(todo: Todo) = todoDao.update(todo)

    suspend fun setTodoCompleted(todoId: Long, completed: Boolean) =
        todoDao.setCompleted(todoId, completed, if (completed) System.currentTimeMillis() else null)

    suspend fun deleteTodo(todo: Todo) = todoDao.delete(todo)

    /** 삭제 되돌리기: 같은 id·정렬 순서로 다시 넣어서 원래 칸 위치로 복원한다 */
    suspend fun restoreTodo(todo: Todo) {
        todoDao.insert(todo)
    }


    /**
     * 목표 수정 화면에서 사용: 이름·색·그룹·라벨·마감일을 한 번에 바꾼다.
     * 다른 그룹으로 옮기면 그 그룹의 맨 뒤에 놓고, 새 그룹이면 만들어서 옮긴다.
     */
    suspend fun updateGoalDetails(
        goal: Goal,
        title: String,
        color: Int,
        group: GroupChoice,
        label: String?,
        dueDate: Long?,
    ) = db.withTransaction {
        val groupId = when (group) {
            GroupChoice.None -> null
            is GroupChoice.Existing -> group.groupId.also { groupDao.setExpanded(it, true) }
            is GroupChoice.New -> addGroup(group.name.trim(), color)
        }
        goalDao.update(
            goal.copy(
                title = title.trim(),
                color = color,
                groupId = groupId,
                label = label?.trim()?.takeIf { it.isNotEmpty() },
                dueDate = dueDate,
                sortOrder = if (groupId == goal.groupId) goal.sortOrder else goalDao.nextSortOrder(groupId),
            ),
        )
    }

    /** 그룹 이름·색 바꾸기 */
    suspend fun updateGroup(group: GoalGroup, name: String, color: Int) =
        groupDao.update(group.copy(name = name.trim(), color = color))

    /** 챕터 라벨 (비우면 CH01 처럼 순서로 표시) */
    suspend fun setChapterLabel(chapter: Chapter, label: String) =
        chapterDao.update(chapter.copy(label = label.trim().takeIf { it.isNotEmpty() }))

    suspend fun renameChapter(chapter: Chapter, title: String) =
        chapterDao.update(chapter.copy(title = title.trim()))
}
