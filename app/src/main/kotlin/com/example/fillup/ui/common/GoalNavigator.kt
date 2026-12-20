package com.example.fillup.ui.common

/** 탭 화면에서 목표 상세로 이동할 때 사용. MainActivity 가 구현한다. */
interface GoalNavigator {
    /**
     * @param focusChapterId 진행률 바의 칸을 눌러 들어온 경우 해당 챕터로 스크롤
     */
    fun openGoalDetail(goalId: Long, focusChapterId: Long? = null)

    /** 완료 목표 보관함 */
    fun openArchive()

    /** 목표·할 일 검색 */
    fun openSearch()
}
