package com.example.fillup.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import com.example.fillup.data.model.FocusSession
import kotlinx.coroutines.flow.Flow

@Dao
interface FocusDao {
    @Insert
    suspend fun insert(session: FocusSession): Long

    /** [from, to) 에 시작한 세션 */
    @Query("SELECT * FROM focus_sessions WHERE started_at >= :from AND started_at < :to ORDER BY started_at")
    fun observeBetween(from: Long, to: Long): Flow<List<FocusSession>>
}
