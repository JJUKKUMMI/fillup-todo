package com.example.fillup.data.db

import androidx.room.withTransaction
import com.example.fillup.data.model.CalendarEvent
import com.example.fillup.data.model.Chapter
import com.example.fillup.data.model.EventType
import com.example.fillup.data.model.Goal
import com.example.fillup.data.model.GoalGroup
import com.example.fillup.data.model.Priority
import com.example.fillup.data.model.Todo
import com.example.fillup.utils.DateUtils
import com.example.fillup.utils.GoalColors

/**
 * 첫 실행 시 디자인 시안과 같은 예시 데이터를 넣는다.
 * 진행률 바가 어떻게 보이는지 바로 확인하기 위한 용도로, 언제든 삭제해도 된다.
 */
internal object SampleData {

    suspend fun populate(db: FillUpDatabase) = db.withTransaction {
        val today = DateUtils.startOfToday()
        val day = DateUtils.DAY_MILLIS
        val now = System.currentTimeMillis()

        val semester = db.groupDao().insert(
            GoalGroup(name = "2026년 2학기", color = GoalColors.palette[0], sortOrder = 0),
        )
        val side = db.groupDao().insert(
            GoalGroup(name = "사이드 프로젝트", color = GoalColors.palette[7], sortOrder = 1),
        )

        // ── 네트워크 보안 이론 : 3/7 완료 ───────────────────────────
        val theory = db.goalDao().insert(
            Goal(
                groupId = semester, title = "네트워크 보안 이론", color = GoalColors.palette[0],
                label = "STUDY", sortOrder = 0,
            ),
        )
        addChapter(
            db, theory, "암호화 기초", 0,
            listOf("대칭키 암호 이해" to true, "공개키 암호 이해" to true, "연습문제 풀기" to true),
            completedAt = now,
        )
        val ch2 = addChapter(
            db, theory, "사용자 인증", 1,
            listOf("Kerberos 공부" to true, "인증 프로토콜 정리" to false),
            dues = mapOf("인증 프로토콜 정리" to DateUtils.addDays(today, -1)),
            completedAt = now - day,
        )
        db.todoDao().insert(
            Todo(
                chapterId = ch2, title = "TLS vs Kerberos 비교표", dueDate = today,
                priority = Priority.HIGH, sortOrder = 2,
            ),
        )
        addChapter(
            db, theory, "네트워크 보안", 2, listOf("TLS 공부" to false, "IPsec 공부" to false),
            dues = mapOf("TLS 공부" to today, "IPsec 공부" to DateUtils.addDays(today, -2)),
        )

        // ── 네트워크 보안 과제 : 1/8 완료 ───────────────────────────
        val project = db.goalDao().insert(
            Goal(
                groupId = semester, title = "네트워크 보안 과제", color = GoalColors.palette[4],
                label = "PROJECT", dueDate = today + 17 * day, sortOrder = 1,
            ),
        )
        addChapter(
            db, project, "주제 선정", 0,
            listOf("주제 후보 정리" to true, "교수님 피드백" to false),
            completedAt = now - 2 * day,
        )
        addChapter(
            db, project, "초안", 1, listOf("자료 조사" to false, "보고서 초안 작성" to false, "그림 정리" to false),
            dues = mapOf("보고서 초안 작성" to DateUtils.addDays(today, 3)),
        )
        addChapter(db, project, "발표", 2, listOf("슬라이드" to false, "리허설" to false, "제출" to false))

        // ── 개인 포트폴리오 : 할 일 없는 챕터 포함 예시 ──────────────────
        val portfolio = db.goalDao().insert(
            Goal(groupId = side, title = "개인 포트폴리오", color = GoalColors.palette[7], sortOrder = 0),
        )
        addChapter(db, portfolio, "기획", 0, emptyList(), chapterDone = true)
        addChapter(
            db, portfolio, "디자인", 1,
            listOf("레퍼런스 수집" to true, "와이어프레임" to true, "시안" to false),
            completedAt = now - 3 * day,
        )
        addChapter(db, portfolio, "배포", 2, emptyList(), chapterDone = false)

        // ── 캘린더 일정 (진행률과 무관하게 날짜만 표시) ──────────────────
        db.eventDao().insert(
            CalendarEvent(title = "기말고사", date = DateUtils.addDays(today, 18), goalId = theory, type = EventType.EXAM),
        )
        db.eventDao().insert(
            CalendarEvent(
                title = "과제 제출", date = DateUtils.addDays(today, 17), goalId = project,
                type = EventType.ASSIGNMENT,
            ),
        )
    }

    private suspend fun addChapter(
        db: FillUpDatabase,
        goalId: Long,
        title: String,
        order: Int,
        todos: List<Pair<String, Boolean>>,
        chapterDone: Boolean = false,
        completedAt: Long? = null,
        // 할 일 제목 → 마감일 (오늘 탭 예시용)
        dues: Map<String, Long> = emptyMap(),
    ): Long {
        val chapterId = db.chapterDao().insert(
            Chapter(goalId = goalId, title = title, isCompleted = chapterDone, sortOrder = order),
        )
        todos.forEachIndexed { index, (todoTitle, done) ->
            db.todoDao().insert(
                Todo(
                    chapterId = chapterId,
                    title = todoTitle,
                    isCompleted = done,
                    completedAt = if (done) completedAt ?: System.currentTimeMillis() else null,
                    dueDate = dues[todoTitle],
                    sortOrder = index,
                ),
            )
        }
        return chapterId
    }
}
