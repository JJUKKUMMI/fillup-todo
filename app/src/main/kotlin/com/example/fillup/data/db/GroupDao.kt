package com.example.fillup.data.db

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import com.example.fillup.data.model.GoalGroup
import kotlinx.coroutines.flow.Flow

@Dao
interface GroupDao {
    @Query("SELECT * FROM goal_groups ORDER BY sort_order, id")
    fun observeAll(): Flow<List<GoalGroup>>

    @Query("SELECT * FROM goal_groups ORDER BY sort_order, id")
    suspend fun getAll(): List<GoalGroup>

    @Query("SELECT COALESCE(MAX(sort_order), -1) + 1 FROM goal_groups")
    suspend fun nextSortOrder(): Int

    @Insert
    suspend fun insert(group: GoalGroup): Long

    @Update
    suspend fun update(group: GoalGroup)

    @Query("UPDATE goal_groups SET is_expanded = :expanded WHERE id = :groupId")
    suspend fun setExpanded(groupId: Long, expanded: Boolean)

    @Delete
    suspend fun delete(group: GoalGroup)
}
