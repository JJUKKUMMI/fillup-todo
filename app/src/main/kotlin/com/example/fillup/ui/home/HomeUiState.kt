package com.example.fillup.ui.home

import androidx.annotation.ColorInt
import com.example.fillup.data.model.Goal
import com.example.fillup.utils.GoalProgress

data class HomeUiState(
    val weekly: WeeklySummary = WeeklySummary(),
    val items: List<HomeItem> = emptyList(),
    val isLoading: Boolean = true,
)

/** 홈 상단 '이번 주' 카드 */
data class WeeklySummary(
    /** 월~일 각 요일의 완료 할 일 수 */
    val perDay: List<Int> = List(7) { 0 },
    val thisWeek: Int = 0,
    val lastWeek: Int = 0,
    /** 오늘 요일 (월=0 .. 일=6) */
    val todayIndex: Int = 0,
)

sealed interface HomeItem {
    val key: String

    data class GroupHeader(
        /** null 이면 '그룹 없음' 섹션 (접기 불가) */
        val groupId: Long?,
        val name: String,
        @param:ColorInt val color: Int,
        val percent: Int,
        val expanded: Boolean,
        /** 홈에 보이는(보관 안 한) 목표 수 */
        val goalCount: Int = 0,
    ) : HomeItem {
        override val key = "group_${groupId ?: "none"}"
    }

    data class GoalCard(
        val goal: Goal,
        val progress: GoalProgress,
    ) : HomeItem {
        override val key = "goal_${goal.id}"
    }

    data object Empty : HomeItem {
        override val key = "empty"
    }
}
