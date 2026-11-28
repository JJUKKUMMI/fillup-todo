package com.example.fillup.data.repository

/** 목표를 만들 때 고르는 그룹 */
sealed interface GroupChoice {
    /** 그룹 없이 만들기 */
    data object None : GroupChoice

    data class Existing(val groupId: Long) : GroupChoice

    /** 목표와 함께 새 그룹도 만들기 */
    data class New(val name: String) : GroupChoice
}
