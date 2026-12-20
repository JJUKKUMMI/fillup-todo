package com.example.fillup.data.db

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.example.fillup.data.model.Goal
import com.example.fillup.data.model.GoalWithChapters
import kotlinx.coroutines.flow.Flow

@Dao
interface GoalDao {
    /** 홈 화면: 보관되지 않은 모든 목표와 하위 트리. chapters/todos 가 바뀌어도 다시 emit 된다. */
    @Transaction
    @Query("SELECT * FROM goals WHERE is_archived = 0 ORDER BY sort_order, id")
    fun observeActiveWithChapters(): Flow<List<GoalWithChapters>>

    /** 보관함: 보관한 목표 (최근 보관한 순) */
    @Transaction
    @Query("SELECT * FROM goals WHERE is_archived = 1 ORDER BY archived_at IS NULL, archived_at DESC, id DESC")
    fun observeArchivedWithChapters(): Flow<List<GoalWithChapters>>

    @Query("UPDATE goals SET is_archived = :archived, archived_at = :archivedAt WHERE id = :goalId")
    suspend fun setArchived(goalId: Long, archived: Boolean, archivedAt: Long?)

    /** 목표 상세 화면 */
    @Transaction
    @Query("SELECT * FROM goals WHERE id = :goalId")
    fun observeWithChapters(goalId: Long): Flow<GoalWithChapters?>

    /** 보관된 목표 포함 전체 (통계: 집중 기록의 목표 이름·색) */
    @Query("SELECT * FROM goals ORDER BY sort_order, id")
    fun observeAll(): Flow<List<Goal>>

    /** 새 목표의 기본 색을 고를 때 사용 (보관되지 않은 목표들의 색) */
    @Query("SELECT color FROM goals WHERE is_archived = 0")
    suspend fun activeColors(): List<Int>

    @Query("SELECT COALESCE(MAX(sort_order), -1) + 1 FROM goals WHERE group_id IS :groupId")
    suspend fun nextSortOrder(groupId: Long?): Int

    @Insert
    suspend fun insert(goal: Goal): Long

    @Update
    suspend fun update(goal: Goal)

    @Delete
    suspend fun delete(goal: Goal)

    /** 그룹 안의 목표(보관 안 한 것)를 지운다. 챕터·할 일은 CASCADE 로 같이 지워진다 */
    @Query("DELETE FROM goals WHERE group_id = :groupId AND is_archived = 0")
    suspend fun deleteActiveInGroup(groupId: Long)
}
