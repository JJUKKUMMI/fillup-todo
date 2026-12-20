package com.example.fillup.utils

import androidx.annotation.ColorInt

/**
 * 목표 색상 팔레트 (15색, 무지개 순서로 한 줄에 5개씩 3줄). res/values/colors.xml 의 goal_* 와 같은 값.
 * 목표에는 색 값 자체가 저장되므로 순서를 바꿔도 기존 목표 색은 그대로임.
 * 특정 색이 필요하면 palette[i] 대신 아래 이름 붙은 상수를 쓴다.
 */
object GoalColors {
    @ColorInt val ROSE = 0xFFF43F5E.toInt()
    @ColorInt val ORANGE = 0xFFF97316.toInt()
    @ColorInt val AMBER = 0xFFF59E0B.toInt()
    @ColorInt val YELLOW = 0xFFEAB308.toInt()
    @ColorInt val LIME = 0xFF84CC16.toInt()
    @ColorInt val GREEN = 0xFF22C55E.toInt()
    @ColorInt val EMERALD = 0xFF10B981.toInt()
    @ColorInt val TEAL = 0xFF14B8A6.toInt()
    @ColorInt val CYAN = 0xFF06B6D4.toInt()
    @ColorInt val SKY = 0xFF0EA5E9.toInt()
    @ColorInt val BLUE = 0xFF3B82F6.toInt()
    @ColorInt val INDIGO = 0xFF6366F1.toInt()
    @ColorInt val VIOLET = 0xFF8B5CF6.toInt()
    @ColorInt val FUCHSIA = 0xFFD946EF.toInt()
    @ColorInt val PINK = 0xFFEC4899.toInt()

    /** 기본 색 (그룹 없는 목표 헤더, 색 미선택 시) */
    @ColorInt val DEFAULT = INDIGO

    val palette: List<Int> = listOf(
        ROSE, ORANGE, AMBER, YELLOW, LIME,
        GREEN, EMERALD, TEAL, CYAN, SKY,
        BLUE, INDIGO, VIOLET, FUCHSIA, PINK,
    )

    /** 라벨 칩 / 배지 배경처럼 옅은 톤이 필요할 때 (alpha 만 낮춤) */
    @ColorInt
    fun tint(@ColorInt color: Int, alpha: Int = 0x1F): Int = (color and 0x00FFFFFF) or (alpha shl 24)
}
