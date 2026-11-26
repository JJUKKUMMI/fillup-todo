package com.example.fillup

import com.example.fillup.data.model.Chapter
import com.example.fillup.data.model.ChapterWithTodos
import com.example.fillup.data.model.Goal
import com.example.fillup.data.model.GoalWithChapters
import com.example.fillup.data.model.Todo
import com.example.fillup.utils.ProgressCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ProgressCalculatorTest {

    private val goal = Goal(id = 1, groupId = null, title = "목표", color = 0)

    private fun chapter(id: Long, order: Int, vararg done: Boolean, chapterDone: Boolean = false) =
        ChapterWithTodos(
            Chapter(id = id, goalId = 1, title = "CH$id", sortOrder = order, isCompleted = chapterDone),
            done.mapIndexed { i, d ->
                Todo(id = id * 100 + i, chapterId = id, title = "t$i", isCompleted = d, sortOrder = i)
            },
        )

    private fun goalOf(vararg chapters: ChapterWithTodos) = GoalWithChapters(goal, chapters.toList())

    @Test fun `챕터가 없으면 0퍼센트이고 칸이 없다`() {
        val p = ProgressCalculator.calculate(goalOf())
        assertEquals(0, p.percent)
        assertEquals(0, p.segments.size)
    }

    @Test fun `챕터 수만큼 구역이 생긴다 - 실선 구분 (조건 1)`() {
        val p = ProgressCalculator.calculate(goalOf(chapter(1, 0), chapter(2, 1), chapter(3, 2)))
        assertEquals(3, p.segments.size)
    }

    @Test fun `할 일을 추가한 챕터만 칸이 나뉜다 - 점선 구분 (조건 2)`() {
        val p = ProgressCalculator.calculate(goalOf(chapter(1, 0, false, false, false), chapter(2, 1)))
        assertEquals(3, p.segments[0].cells.size)
        assertEquals(1, p.segments[1].cells.size)
        assertNull(p.segments[1].cells[0].todoId)
    }

    @Test fun `세 번째 할 일만 완료하면 세 번째 칸만 채워진다 (조건 3)`() {
        val p = ProgressCalculator.calculate(goalOf(chapter(1, 0, false, false, true, false)))
        assertEquals(listOf(false, false, true, false), p.segments[0].cells.map { it.filled })
        assertEquals(25, p.percent)
    }

    @Test fun `완료를 취소하면 그 칸이 비워진다 (조건 4)`() {
        val p = ProgressCalculator.calculate(goalOf(chapter(1, 0, false, false, false, false)))
        assertEquals(listOf(false, false, false, false), p.segments[0].cells.map { it.filled })
        assertEquals(0, p.percent)
    }

    @Test fun `목표 진행률은 챕터 진행률의 평균이다 (조건 5)`() {
        // CH1 3/3=100%, CH2 1/2=50%, CH3 0/2=0% → 50%
        val p = ProgressCalculator.calculate(
            goalOf(
                chapter(1, 0, true, true, true),
                chapter(2, 1, true, false),
                chapter(3, 2, false, false),
            ),
        )
        assertEquals(50, p.percent)
        assertEquals(4, p.doneCells)
        assertEquals(7, p.totalCells)
    }

    @Test fun `챕터를 추가하면 평균이 다시 계산된다 (조건 5)`() {
        val before = ProgressCalculator.calculate(goalOf(chapter(1, 0, true, true)))
        val after = ProgressCalculator.calculate(goalOf(chapter(1, 0, true, true), chapter(2, 1, false)))
        assertEquals(100, before.percent)
        assertEquals(50, after.percent)
    }

    @Test fun `할 일 없는 챕터는 챕터 완료 여부로 0 또는 100`() {
        val p = ProgressCalculator.calculate(
            goalOf(chapter(1, 0, chapterDone = true), chapter(2, 1, chapterDone = false)),
        )
        assertEquals(50, p.percent)
        assertEquals(true, p.segments[0].cells.single().filled)
    }

    @Test fun `할 일이 있으면 챕터 완료 플래그는 무시된다`() {
        val p = ProgressCalculator.calculate(goalOf(chapter(1, 0, false, false, chapterDone = true)))
        assertEquals(0, p.percent)
    }

    @Test fun `순서는 sortOrder 기준이다`() {
        val p = ProgressCalculator.calculate(goalOf(chapter(2, 1, true), chapter(1, 0, false)))
        assertEquals(listOf(1L, 2L), p.segments.map { it.chapterId })
    }

    @Test fun `퍼센트는 내림 처리한다`() {
        // 2/3 = 66.66..%
        val p = ProgressCalculator.calculate(goalOf(chapter(1, 0, true, true, false)))
        assertEquals(66, p.percent)
    }
}
