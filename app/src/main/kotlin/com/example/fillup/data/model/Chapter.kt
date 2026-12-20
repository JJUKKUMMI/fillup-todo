package com.example.fillup.data.model

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/** 목표 안의 챕터. 진행률 바에서 흰 실선으로 구분된다. */
@Entity(
    tableName = "chapters",
    foreignKeys = [
        ForeignKey(
            entity = Goal::class,
            parentColumns = ["id"],
            childColumns = ["goal_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("goal_id")],
)
data class Chapter(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "goal_id") val goalId: Long,
    val title: String,
    /** 진행률 바·챕터 머리에 보이는 짧은 라벨 (예: 9장, 중간). 없으면 CH01 처럼 순서로 표시 (v6 에서 추가) */
    val label: String? = null,
    /** 할 일이 하나도 없는 챕터에서만 진행률(0% / 100%)로 사용된다 */
    @ColumnInfo(name = "is_completed") val isCompleted: Boolean = false,
    @ColumnInfo(name = "sort_order") val sortOrder: Int = 0,
    @ColumnInfo(name = "created_at") val createdAt: Long = System.currentTimeMillis(),
)
