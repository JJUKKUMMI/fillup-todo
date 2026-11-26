package com.example.fillup.data.db

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import com.example.fillup.data.model.Todo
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

    @Insert
    suspend fun insert(todo: Todo): Long

    @Update
    suspend fun update(todo: Todo)

    @Query("UPDATE todos SET is_completed = :completed, completed_at = :completedAt WHERE id = :todoId")
    suspend fun setCompleted(todoId: Long, completed: Boolean, completedAt: Long?)

    @Delete
    suspend fun delete(todo: Todo)
}
