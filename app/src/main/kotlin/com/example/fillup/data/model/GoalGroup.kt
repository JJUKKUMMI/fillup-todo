package com.example.fillup.data.model

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * 최상위 묶음 (예: "2026년 2학기", "사이드 프로젝트").
 * `group` 은 SQL 예약어라 테이블명을 goal_groups 로 둔다.
 */
@Entity(tableName = "goal_groups")
data class GoalGroup(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    /** 헤더 왼쪽 점 색상 (ARGB) */
    val color: Int,
    @ColumnInfo(name = "sort_order") val sortOrder: Int = 0,
    /** 홈 화면 접힘/펼침 상태 — 재시작 후에도 유지 */
    @ColumnInfo(name = "is_expanded") val isExpanded: Boolean = true,
    @ColumnInfo(name = "created_at") val createdAt: Long = System.currentTimeMillis(),
)
