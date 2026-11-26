package com.example.fillup.utils

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** minSdk 24 라 java.time 대신 Calendar 를 사용한다. */
object DateUtils {
    const val DAY_MILLIS = 24L * 60 * 60 * 1000

    fun startOfToday(now: Long = System.currentTimeMillis()): Long =
        Calendar.getInstance().apply {
            timeInMillis = now
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

    /** 이번 주 월요일 00:00 */
    fun startOfWeek(now: Long = System.currentTimeMillis()): Long {
        val cal = Calendar.getInstance().apply { timeInMillis = startOfToday(now) }
        // Calendar.DAY_OF_WEEK: SUNDAY=1 .. SATURDAY=7 → 월요일 기준 0..6
        val offset = (cal.get(Calendar.DAY_OF_WEEK) + 5) % 7
        cal.add(Calendar.DAY_OF_YEAR, -offset)
        return cal.timeInMillis
    }

    /** 월요일=0 .. 일요일=6 */
    fun weekdayIndex(time: Long): Int {
        val cal = Calendar.getInstance().apply { timeInMillis = time }
        return (cal.get(Calendar.DAY_OF_WEEK) + 5) % 7
    }

    /** 예: THU, NOV 26 */
    fun headerDate(now: Long = System.currentTimeMillis()): String =
        SimpleDateFormat("EEE, MMM d", Locale.US).format(Date(now)).uppercase(Locale.US)

    /** 예: 12월 13일 */
    fun monthDay(time: Long): String =
        SimpleDateFormat("M월 d일", Locale.KOREAN).format(Date(time))
}
