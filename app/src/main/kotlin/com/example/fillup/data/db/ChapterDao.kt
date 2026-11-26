package com.example.fillup.data.db

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import com.example.fillup.data.model.Chapter

@Dao
interface ChapterDao {
    @Query("SELECT COALESCE(MAX(sort_order), -1) + 1 FROM chapters WHERE goal_id = :goalId")
    suspend fun nextSortOrder(goalId: Long): Int

    @Insert
    suspend fun insert(chapter: Chapter): Long

    @Update
    suspend fun update(chapter: Chapter)

    @Query("UPDATE chapters SET is_completed = :completed WHERE id = :chapterId")
    suspend fun setCompleted(chapterId: Long, completed: Boolean)

    @Delete
    suspend fun delete(chapter: Chapter)
}
