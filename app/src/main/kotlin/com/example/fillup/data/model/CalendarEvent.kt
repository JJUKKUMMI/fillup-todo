package com.example.fillup.data.model

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

enum class EventType { EXAM, ASSIGNMENT, OTHER }

/**
 * 캘린더 일정 (예: 기말고사, 과제 제출). 할 일과 달리 진행률 바의 칸이 되지 않고 날짜만 표시한다.
 * 목표에 연결하면 목표 색으로 표시되고, 목표를 지워도 일정은 남는다.
 */
@Entity(
    tableName = "calendar_events",
    foreignKeys = [
        ForeignKey(entity = Goal::class, parentColumns = ["id"], childColumns = ["goal_id"], onDelete = ForeignKey.SET_NULL),
    ],
    indices = [Index("goal_id"), Index("date")],
)
data class CalendarEvent(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    /** 현지 자정 (epoch millis) */
    val date: Long,
    @ColumnInfo(name = "goal_id") val goalId: Long? = null,
    val type: EventType = EventType.OTHER,
    /** 남은 날짜를 'D-18' 처럼 보여줄지 */
    @ColumnInfo(name = "show_dday") val showDday: Boolean = true,
    @ColumnInfo(name = "is_completed") val isCompleted: Boolean = false,
    @ColumnInfo(name = "created_at") val createdAt: Long = System.currentTimeMillis(),
)

/** 일정 + 연결된 목표의 이름·색 (목표가 없으면 null) */
data class EventWithGoal(
    @Embedded val event: CalendarEvent,
    @ColumnInfo(name = "goal_title") val goalTitle: String?,
    @ColumnInfo(name = "goal_color") val goalColor: Int?,
)
