package com.example.fillup.data.model

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/** 챕터 안의 세부 할 일. 진행률 바에서 점선으로 구분된 한 칸이 된다. */
@Entity(
    tableName = "todos",
    foreignKeys = [
        ForeignKey(
            entity = Chapter::class,
            parentColumns = ["id"],
            childColumns = ["chapter_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("chapter_id"), Index("due_date"), Index("completed_at")],
)
data class Todo(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "chapter_id") val chapterId: Long,
    val title: String,
    val memo: String = "",
    @ColumnInfo(name = "is_completed") val isCompleted: Boolean = false,
    /** 완료 시각. 주간 카드 / 통계 / 잔디(Phase 3)에서 사용 */
    @ColumnInfo(name = "completed_at") val completedAt: Long? = null,
    @ColumnInfo(name = "due_date") val dueDate: Long? = null,
    val priority: Priority = Priority.MEDIUM,
    @ColumnInfo(name = "sort_order") val sortOrder: Int = 0,
    @ColumnInfo(name = "created_at") val createdAt: Long = System.currentTimeMillis(),
)

enum class Priority { HIGH, MEDIUM, LOW }
