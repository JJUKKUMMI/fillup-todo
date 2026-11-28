package com.example.fillup.data.model

import androidx.room.ColumnInfo
import androidx.room.Embedded

/** 오늘·캘린더처럼 여러 목표의 할 일을 섞어 보여줄 때, 어느 목표·챕터 소속인지 함께 담는다. */
data class TodoWithContext(
    @Embedded val todo: Todo,
    @ColumnInfo(name = "chapter_title") val chapterTitle: String,
    @ColumnInfo(name = "goal_id") val goalId: Long,
    @ColumnInfo(name = "goal_title") val goalTitle: String,
    @ColumnInfo(name = "goal_color") val goalColor: Int,
)
