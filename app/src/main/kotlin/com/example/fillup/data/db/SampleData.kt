package com.example.fillup.data.db

import androidx.room.withTransaction
import com.example.fillup.data.model.CalendarEvent
import com.example.fillup.data.model.Chapter
import com.example.fillup.data.model.EventType
import com.example.fillup.data.model.Goal
import com.example.fillup.data.model.GoalGroup
import com.example.fillup.data.model.Priority
import com.example.fillup.data.model.Todo
import com.example.fillup.utils.GoalColors
import java.util.Calendar

/**
 * 첫 실행 시 넣는 예시 데이터 (2026년 2학기 12월 일정 기준).
 * 진행률 바·캘린더·통계가 어떻게 보이는지 바로 확인하기 위한 용도로, 언제든 삭제해도 된다.
 */
internal object SampleData {

    /** 할 일 하나: 제목, 마감일, 완료 여부 */
    private data class T(
        val title: String,
        val due: Long? = null,
        val done: Boolean = false,
        val priority: Priority = Priority.MEDIUM,
    )

    suspend fun populate(db: FillUpDatabase) = db.withTransaction {
        val semester = db.groupDao().insert(
            GoalGroup(name = "2026년 2학기", color = GoalColors.palette[0], sortOrder = 0),
        )
        val personal = db.groupDao().insert(
            GoalGroup(name = "개인", color = GoalColors.palette[7], sortOrder = 1),
        )

        // ── 모바일 프로그래밍 시험 (12/17) : 12/14~16 사흘 동안 하루 두 챕터씩 ──
        val exam = db.goalDao().insert(
            Goal(
                groupId = semester, title = "모바일 프로그래밍 시험", color = GoalColors.palette[0],
                label = "STUDY", dueDate = dec(17), sortOrder = 0,
            ),
        )
        listOf(
            Triple("그래픽과 이미지", dec(14), 2),
            Triple("액티비티와 인텐트", dec(14), 2),
            Triple("서비스와 브로드캐스트 리시버", dec(15), 2),
            Triple("파일 처리 및 데이터베이스", dec(15), 2),
            Triple("리소스와 어댑터뷰", dec(16), 1), // 복습만 하고 실습은 못 함
            Triple("센서 및 NFC", dec(16), 0), // 시간이 모자라 못 봄
        ).forEachIndexed { i, (title, day, doneCount) ->
            addChapter(
                db, exam, title, i,
                listOf(
                    T("강의자료 복습", day, done = doneCount >= 1),
                    T("예제 코드 실습", day, done = doneCount >= 2),
                ),
            )
        }
        db.eventDao().insert(
            CalendarEvent(
                title = "모바일 프로그래밍 기말고사", date = dec(17), goalId = exam,
                type = EventType.EXAM, isCompleted = true,
            ),
        )

        // ── 소프트웨어 공학 팀프로젝트 (12/4 제출) ─────────────────────
        val project = db.goalDao().insert(
            Goal(
                groupId = semester, title = "소프트웨어 공학 팀프로젝트", color = GoalColors.palette[4],
                label = "PROJECT", dueDate = dec(4), sortOrder = 1,
            ),
        )
        addChapter(
            db, project, "요구사항 분석", 0,
            listOf(T("요구사항 명세서 작성", nov(20), true), T("유스케이스 다이어그램", nov(22), true)),
        )
        addChapter(
            db, project, "설계", 1,
            listOf(T("클래스 다이어그램", nov(26), true), T("시퀀스 다이어그램", nov(27), true)),
        )
        addChapter(
            db, project, "구현·테스트", 2,
            listOf(T("담당 기능 구현", dec(1), true), T("테스트 케이스 작성", dec(2))),
        )
        addChapter(
            db, project, "제출", 3,
            listOf(
                T("최종 보고서 정리", dec(3), true),
                T("발표 자료 만들기", dec(3)),
                T("팀프로젝트 제출", dec(4), true, Priority.HIGH),
            ),
        )

        // ── 대만 견학 준비 (12/8 짐 싸기) : 할 일 없는 챕터도 한 칸으로 보임 ──
        val trip = db.goalDao().insert(
            Goal(
                groupId = personal, title = "대만 견학 준비", color = GoalColors.palette[7],
                label = "TRIP", dueDate = dec(8), sortOrder = 0,
            ),
        )
        addChapter(db, trip, "여권·서류 확인", 0, emptyList(), chapterDone = true)
        addChapter(
            db, trip, "짐 싸기", 1,
            listOf(
                T("옷·세면도구 챙기기", dec(8), true, Priority.HIGH),
                T("충전기·멀티 어댑터", dec(8), true),
                T("환전하기", dec(8)),
            ),
        )
    }

    private suspend fun addChapter(
        db: FillUpDatabase,
        goalId: Long,
        title: String,
        order: Int,
        todos: List<T>,
        chapterDone: Boolean = false,
    ): Long {
        val chapterId = db.chapterDao().insert(
            Chapter(goalId = goalId, title = title, isCompleted = chapterDone, sortOrder = order),
        )
        todos.forEachIndexed { index, t ->
            db.todoDao().insert(
                Todo(
                    chapterId = chapterId,
                    title = t.title,
                    isCompleted = t.done,
                    // 마감일 저녁에 끝낸 것으로 기록 (통계·잔디에 그날로 잡힘)
                    completedAt = if (t.done) (t.due ?: System.currentTimeMillis()) + EVENING else null,
                    dueDate = t.due,
                    priority = t.priority,
                    sortOrder = index,
                ),
            )
        }
        return chapterId
    }

    private const val EVENING = 20L * 60 * 60 * 1000

    private fun nov(day: Int) = date(Calendar.NOVEMBER, day)
    private fun dec(day: Int) = date(Calendar.DECEMBER, day)

    private fun date(month: Int, day: Int): Long =
        Calendar.getInstance().apply { clear(); set(2026, month, day) }.timeInMillis
}
