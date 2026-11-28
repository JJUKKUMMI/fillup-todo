package com.example.fillup.utils

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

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

    /** 서머타임이 있어도 정확하도록 하루 = 24시간으로 더하지 않고 달력 기준으로 이동 */
    fun addDays(time: Long, days: Int): Long =
        Calendar.getInstance().apply {
            timeInMillis = time
            add(Calendar.DAY_OF_YEAR, days)
        }.timeInMillis

    /** 그 달 1일 자정 */
    fun startOfMonth(time: Long): Long =
        Calendar.getInstance().apply {
            timeInMillis = startOfToday(time)
            set(Calendar.DAY_OF_MONTH, 1)
        }.timeInMillis

    fun addMonths(monthStart: Long, months: Int): Long =
        Calendar.getInstance().apply {
            timeInMillis = monthStart
            add(Calendar.MONTH, months)
        }.timeInMillis

    fun daysInMonth(monthStart: Long): Int =
        Calendar.getInstance().apply { timeInMillis = monthStart }.getActualMaximum(Calendar.DAY_OF_MONTH)

    /** 일요일=0 .. 토요일=6 (캘린더는 일요일 시작) */
    fun sundayIndex(time: Long): Int =
        Calendar.getInstance().apply { timeInMillis = time }.get(Calendar.DAY_OF_WEEK) - 1

    /** 예: 2026. 12. 14. 월요일 */
    fun fullDate(time: Long): String = SimpleDateFormat("yyyy. M. d. EEEE", Locale.KOREAN).format(Date(time))

    /** 예: 11월 26일 목요일 */
    fun monthDayWeekday(time: Long): String = SimpleDateFormat("M월 d일 EEEE", Locale.KOREAN).format(Date(time))

    /** 예: 2026년 11월 */
    fun yearMonth(time: Long): String = SimpleDateFormat("yyyy년 M월", Locale.KOREAN).format(Date(time))

    /** 두 '자정' 사이의 날짜 수 (b - a) */
    fun daysBetween(a: Long, b: Long): Int = Math.round((b - a) / DAY_MILLIS.toDouble()).toInt()

    fun dayOfMonth(time: Long): Int = Calendar.getInstance().apply { timeInMillis = time }.get(Calendar.DAY_OF_MONTH)

    /** 예: 11월 26일 · 목요일 */
    fun monthDayWeekLong(time: Long): String =
        SimpleDateFormat("M월 d일 · EEEE", Locale.KOREAN).format(Date(time))

    /** 예: 11월 26일 (목) */
    fun monthDayWeek(time: Long): String =
        SimpleDateFormat("M월 d일 (E)", Locale.KOREAN).format(Date(time))

    /**
     * MaterialDatePicker 는 날짜를 'UTC 자정' 으로 주고받는다.
     * 앱은 마감일을 '현지 자정' 으로 저장하므로 연·월·일만 옮겨 담아 변환한다.
     */
    fun localMidnightToUtc(localMidnight: Long): Long {
        val local = Calendar.getInstance().apply { timeInMillis = localMidnight }
        return Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            clear()
            set(local.get(Calendar.YEAR), local.get(Calendar.MONTH), local.get(Calendar.DAY_OF_MONTH))
        }.timeInMillis
    }

    fun utcToLocalMidnight(utcMidnight: Long): Long {
        val utc = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { timeInMillis = utcMidnight }
        return Calendar.getInstance().apply {
            clear()
            set(utc.get(Calendar.YEAR), utc.get(Calendar.MONTH), utc.get(Calendar.DAY_OF_MONTH))
        }.timeInMillis
    }
}
