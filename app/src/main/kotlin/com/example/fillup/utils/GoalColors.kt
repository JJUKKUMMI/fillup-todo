package com.example.fillup.utils

import androidx.annotation.ColorInt

/**
 * 목표 색상 팔레트 (15색, 한 줄에 5개씩 3줄). res/values/colors.xml 의 goal_* 와 같은 값.
 * 목표에는 색 값 자체가 저장되므로, 새 색은 기존 순서를 바꾸지 않고 뒤에만 덧붙인다.
 */
object GoalColors {
    @ColorInt
    val palette: List<Int> = listOf(
        0xFF6366F1, // indigo
        0xFF8B5CF6, // violet
        0xFFEC4899, // pink
        0xFFF43F5E, // rose
        0xFFF97316, // orange
        0xFFEAB308, // yellow
        0xFF22C55E, // green
        0xFF14B8A6, // teal
        0xFF3B82F6, // blue
        0xFF06B6D4, // cyan
        0xFF84CC16, // lime
        0xFFD946EF, // fuchsia
        0xFFA16207, // brown
        0xFF64748B, // slate
        0xFF1E40AF, // navy
    ).map { it.toInt() }

    /** 라벨 칩 / 배지 배경처럼 옅은 톤이 필요할 때 (alpha 만 낮춤) */
    @ColorInt
    fun tint(@ColorInt color: Int, alpha: Int = 0x1F): Int = (color and 0x00FFFFFF) or (alpha shl 24)
}
