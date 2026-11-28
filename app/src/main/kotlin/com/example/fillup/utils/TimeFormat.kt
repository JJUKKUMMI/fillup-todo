package com.example.fillup.utils

import java.util.Locale

object TimeFormat {
    /** 18:42 / 1:02:03 (올림 처리: 남은 시간이 0.4초여도 0:01 로 보이도록) */
    fun clock(ms: Long, roundUp: Boolean = false): String {
        val totalSec = if (roundUp) (ms + 999) / 1000 else ms / 1000
        val h = totalSec / 3600
        val m = (totalSec % 3600) / 60
        val s = totalSec % 60
        return if (h > 0) String.format(Locale.US, "%d:%02d:%02d", h, m, s)
        else String.format(Locale.US, "%02d:%02d", m, s)
    }

    /** 6분 18초 / 1시간 2분 */
    fun korean(ms: Long): String {
        val totalSec = ms / 1000
        val h = totalSec / 3600
        val m = (totalSec % 3600) / 60
        val s = totalSec % 60
        return when {
            h > 0 -> if (m > 0) "${h}시간 ${m}분" else "${h}시간"
            m > 0 -> if (s > 0) "${m}분 ${s}초" else "${m}분"
            else -> "${s}초"
        }
    }

    /** 1h 24m / 25m (통계 카드용) */
    fun short(ms: Long): String {
        val totalMin = ms / 60_000
        val h = totalMin / 60
        val m = totalMin % 60
        return when {
            h > 0 && m > 0 -> "${h}h ${m}m"
            h > 0 -> "${h}h"
            else -> "${m}m"
        }
    }
}
