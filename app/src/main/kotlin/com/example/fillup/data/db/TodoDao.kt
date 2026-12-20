package com.example.fillup.data.db

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import com.example.fillup.data.model.Todo
import com.example.fillup.data.model.TodoWithContext
import kotlinx.coroutines.flow.Flow

@Dao
interface TodoDao {
    @Query("SELECT * FROM todos WHERE id = :todoId")
    fun observe(todoId: Long): Flow<Todo?>

    @Query("SELECT COALESCE(MAX(sort_order), -1) + 1 FROM todos WHERE chapter_id = :chapterId")
    suspend fun nextSortOrder(chapterId: Long): Int

    /** [from, to) 구간에 완료된 할 일의 완료 시각 목록 (주간 카드 / 통계용) */
    @Query(
        "SELECT completed_at FROM todos " +
            "WHERE is_completed = 1 AND completed_at >= :from AND completed_at < :to",
    )
    fun observeCompletedTimes(from: Long, to: Long): Flow<List<Long>>

    /**
     * [from, to) 기간을 보여주기 위한 할 일 (보관되지 않은 목표만):
     * - 마감일이 to 이전인 미완료 할 일 (기한 초과 포함)
     * - 마감일이 to 이전이고 기간 안에 완료한 할 일
     * - 기간 안에 완료한 할 일 (마감일 없어도)
     */
    @Query(
        """
        SELECT t.*, c.title AS chapter_title, g.id AS goal_id, g.title AS goal_title, g.color AS goal_color
        FROM todos t
        JOIN chapters c ON t.chapter_id = c.id
        JOIN goals g ON c.goal_id = g.id
        WHERE g.is_archived = 0 AND (
            (t.due_date IS NOT NULL AND t.due_date < :to AND (t.is_completed = 0 OR t.completed_at >= :from))
            OR (t.is_completed = 1 AND t.completed_at >= :from AND t.completed_at < :to)
        )
        ORDER BY t.due_date IS NULL, t.due_date, g.sort_order, c.sort_order, t.sort_order, t.id
        """,
    )
    fun observeForRange(from: Long, to: Long): Flow<List<TodoWithContext>>

    /** 집중 타이머에 연결할 수 있는 미완료 할 일 (마감 빠른 순 → 목표·챕터 순) */
    @Query(
        """
        SELECT t.*, c.title AS chapter_title, g.id AS goal_id, g.title AS goal_title, g.color AS goal_color
        FROM todos t
        JOIN chapters c ON t.chapter_id = c.id
        JOIN goals g ON c.goal_id = g.id
        WHERE g.is_archived = 0 AND t.is_completed = 0
        ORDER BY t.due_date IS NULL, t.due_date, g.sort_order, g.id, c.sort_order, t.sort_order, t.id
        """,
    )
    fun observeOpenWithContext(): Flow<List<TodoWithContext>>

    /** 검색: 보관 목표까지 포함한 모든 할 일 (목표·챕터 순) */
    @Query(
        """
        SELECT t.*, c.title AS chapter_title, g.id AS goal_id, g.title AS goal_title, g.color AS goal_color
        FROM todos t
        JOIN chapters c ON t.chapter_id = c.id
        JOIN goals g ON c.goal_id = g.id
        ORDER BY g.is_archived, g.sort_order, g.id, c.sort_order, t.sort_order, t.id
        """,
    )
    fun observeAllWithContext(): Flow<List<TodoWithContext>>

    @Query(
        """
        SELECT t.*, c.title AS chapter_title, g.id AS goal_id, g.title AS goal_title, g.color AS goal_color
        FROM todos t
        JOIN chapters c ON t.chapter_id = c.id
        JOIN goals g ON c.goal_id = g.id
        WHERE t.id = :todoId
        """,
    )
    fun observeWithContext(todoId: Long): Flow<TodoWithContext?>

    /** 캘린더: 마감일이 [from, to) 인 할 일 (완료 여부와 무관) */
    @Query(
        """
        SELECT t.*, c.title AS chapter_title, g.id AS goal_id, g.title AS goal_title, g.color AS goal_color
        FROM todos t
        JOIN chapters c ON t.chapter_id = c.id
        JOIN goals g ON c.goal_id = g.id
        WHERE g.is_archived = 0 AND t.due_date >= :from AND t.due_date < :to
        ORDER BY t.due_date, t.is_completed, g.sort_order, c.sort_order, t.sort_order, t.id
        """,
    )
    fun observeDueBetween(from: Long, to: Long): Flow<List<TodoWithContext>>

    @Query("SELECT c.goal_id FROM todos t JOIN chapters c ON t.chapter_id = c.id WHERE t.id = :todoId")
    suspend fun goalIdOf(todoId: Long): Long?

    @Insert
    suspend fun insert(todo: Todo): Long

    @Update
    suspend fun update(todo: Todo)

    @Query("UPDATE todos SET is_completed = :completed, completed_at = :completedAt WHERE id = :todoId")
    suspend fun setCompleted(todoId: Long, completed: Boolean, completedAt: Long?)

    @Delete
    suspend fun delete(todo: Todo)
}
