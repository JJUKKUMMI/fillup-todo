package com.example.fillup.data.model

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

enum class FocusMode { POMODORO, TIMER, STOPWATCH }

/**
 * 끝난 집중 세션 1회. 오늘의 집중 / 통계(Phase 3)에서 사용한다.
 * 할 일·목표가 지워져도 집중 기록은 남기도록 SET_NULL.
 */
@Entity(
    tableName = "focus_sessions",
    foreignKeys = [
        ForeignKey(entity = Todo::class, parentColumns = ["id"], childColumns = ["todo_id"], onDelete = ForeignKey.SET_NULL),
        ForeignKey(entity = Goal::class, parentColumns = ["id"], childColumns = ["goal_id"], onDelete = ForeignKey.SET_NULL),
    ],
    indices = [Index("todo_id"), Index("goal_id"), Index("started_at")],
)
data class FocusSession(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "todo_id") val todoId: Long?,
    @ColumnInfo(name = "goal_id") val goalId: Long?,
    val mode: FocusMode,
    /** '내 타이머' 이름 (예: 컴활 실기). v3 에서 추가 */
    val label: String? = null,
    @ColumnInfo(name = "started_at") val startedAt: Long,
    @ColumnInfo(name = "ended_at") val endedAt: Long,
    /** 실제로 집중한 시간 (일시정지 제외) */
    @ColumnInfo(name = "duration_ms") val durationMs: Long,
    /** 목표 시간. 스톱워치는 null */
    @ColumnInfo(name = "planned_ms") val plannedMs: Long?,
    /** 목표 시간을 다 채웠는지 (스톱워치는 '정지'로 끝내면 완료) */
    val completed: Boolean,
)
