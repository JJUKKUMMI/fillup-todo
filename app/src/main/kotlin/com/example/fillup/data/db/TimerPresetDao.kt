package com.example.fillup.data.db

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import com.example.fillup.data.model.TimerPreset
import kotlinx.coroutines.flow.Flow

@Dao
interface TimerPresetDao {
    @Query("SELECT * FROM timer_presets ORDER BY sort_order, id")
    fun observeAll(): Flow<List<TimerPreset>>

    @Query("SELECT COALESCE(MAX(sort_order), -1) + 1 FROM timer_presets")
    suspend fun nextSortOrder(): Int

    @Insert
    suspend fun insert(preset: TimerPreset): Long

    @Update
    suspend fun update(preset: TimerPreset)

    @Delete
    suspend fun delete(preset: TimerPreset)
}
