package com.example.fillup.data.model

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/** 목표. 고유 색상을 가지며 하나의 진행률 바로 표현된다. */
@Entity(
    tableName = "goals",
    foreignKeys = [
        ForeignKey(
            entity = GoalGroup::class,
            parentColumns = ["id"],
            childColumns = ["group_id"],
            // 그룹을 지워도 목표는 남기고 "그룹 없음"으로 이동
            onDelete = ForeignKey.SET_NULL,
        ),
    ],
    indices = [Index("group_id")],
)
data class Goal(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "group_id") val groupId: Long?,
    val title: String,
    /** 진행률 바 채움 색상 (ARGB) */
    val color: Int,
    /** 카드 상단 라벨 (예: STUDY, PROJECT). 없으면 표시 안 함 */
    val label: String? = null,
    /** 마감일 (epoch millis). 없으면 null */
    @ColumnInfo(name = "due_date") val dueDate: Long? = null,
    @ColumnInfo(name = "sort_order") val sortOrder: Int = 0,
    /** 완료 목표 보관함(Phase 3)으로 이동했는지 */
    @ColumnInfo(name = "is_archived") val isArchived: Boolean = false,
    /** 보관한 시각. 보관 해제하면 null (v5 에서 추가) */
    @ColumnInfo(name = "archived_at") val archivedAt: Long? = null,
    @ColumnInfo(name = "created_at") val createdAt: Long = System.currentTimeMillis(),
)
