package com.example.fillup.data.db

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import com.example.fillup.data.model.CalendarEvent
import com.example.fillup.data.model.EventWithGoal
import kotlinx.coroutines.flow.Flow

@Dao
interface EventDao {
    /** [from, to) 날짜의 일정 (목표 이름·색 포함) */
    @Query(
        """
        SELECT e.*, g.title AS goal_title, g.color AS goal_color
        FROM calendar_events e
        LEFT JOIN goals g ON e.goal_id = g.id
        WHERE e.date >= :from AND e.date < :to
        ORDER BY e.date, e.is_completed, e.id
        """,
    )
    fun observeBetween(from: Long, to: Long): Flow<List<EventWithGoal>>

    @Insert
    suspend fun insert(event: CalendarEvent): Long

    @Update
    suspend fun update(event: CalendarEvent)

    @Query("UPDATE calendar_events SET is_completed = :completed WHERE id = :id")
    suspend fun setCompleted(id: Long, completed: Boolean)

    @Delete
    suspend fun delete(event: CalendarEvent)
}
