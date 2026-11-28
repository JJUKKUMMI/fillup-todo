package com.example.fillup.utils

import com.example.fillup.data.model.GoalWithChapters
import kotlin.math.floor

/** 진행률 바의 한 칸. 할 일 1개 = 1칸, 할 일 없는 챕터 = 챕터 전체가 1칸. */
data class ProgressCell(
    val chapterId: Long,
    /** null 이면 "할 일 없는 챕터" 자체를 나타내는 칸 */
    val todoId: Long?,
    val filled: Boolean,
)

/** 챕터 하나가 차지하는 구역. 바에서 모든 챕터는 같은 너비를 가진다 (챕터 평균 규칙). */
data class ChapterSegment(
    val chapterId: Long,
    val cells: List<ProgressCell>,
) {
    val fraction: Float
        get() = if (cells.isEmpty()) 0f else cells.count { it.filled }.toFloat() / cells.size
}

data class GoalProgress(
    val segments: List<ChapterSegment>,
    /** 0f..1f — 챕터별 진행률의 평균 */
    val fraction: Float,
) {
    /** 반올림하면 99.6% 가 100% 로 보이므로 내림 처리 */
    val percent: Int get() = floor(fraction * 100f + 1e-4f).toInt().coerceIn(0, 100)
    val doneCells: Int get() = segments.sumOf { s -> s.cells.count { it.filled } }
    val totalCells: Int get() = segments.sumOf { it.cells.size }

    companion object {
        val EMPTY = GoalProgress(emptyList(), 0f)
    }
}

/**
 * 진행률 계산 규칙
 * - 목표 진행률 = 챕터별 진행률의 평균
 * - 챕터 안의 할 일은 동일 비중
 * - 할 일이 없는 챕터는 챕터 완료 여부로 0% / 100%
 * - 칸의 채움 여부는 각 할 일의 완료 상태 그대로 (왼쪽부터 채우지 않음)
 */
object ProgressCalculator {

    fun calculate(goal: GoalWithChapters): GoalProgress {
        val segments = goal.sortedChapters.map { cwt ->
            val todos = cwt.sortedTodos
            val cells = if (todos.isEmpty()) {
                listOf(ProgressCell(cwt.chapter.id, null, cwt.chapter.isCompleted))
            } else {
                todos.map { ProgressCell(cwt.chapter.id, it.id, it.isCompleted) }
            }
            ChapterSegment(cwt.chapter.id, cells)
        }
        if (segments.isEmpty()) return GoalProgress.EMPTY
        return GoalProgress(segments, segments.map { it.fraction }.average().toFloat())
    }

    /** 그룹 진행률 = 그룹 안 목표 진행률의 평균 */
    fun average(progresses: List<GoalProgress>): Float =
        if (progresses.isEmpty()) 0f else progresses.map { it.fraction }.average().toFloat()
}
