package com.example.fillup

import com.example.fillup.utils.DateUtils
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

/** 날짜 선택기(UTC) ↔ 앱 저장값(현지 자정) 변환에서 날짜가 하루 밀리지 않는지 확인 */
class DateUtilsTest {

    private val original = TimeZone.getDefault()

    @After fun restore() = TimeZone.setDefault(original)

    private fun localMidnight(year: Int, month: Int, day: Int): Long =
        Calendar.getInstance().apply {
            clear()
            set(year, month, day)
        }.timeInMillis

    private fun assertRoundTrip(zone: String) {
        TimeZone.setDefault(TimeZone.getTimeZone(zone))
        val local = localMidnight(2026, Calendar.NOVEMBER, 30)

        val utc = DateUtils.localMidnightToUtc(local)
        val utcCal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { timeInMillis = utc }
        assertEquals(30, utcCal.get(Calendar.DAY_OF_MONTH))
        assertEquals(0, utcCal.get(Calendar.HOUR_OF_DAY))

        assertEquals(local, DateUtils.utcToLocalMidnight(utc))
    }

    @Test fun roundTrip_seoul() = assertRoundTrip("Asia/Seoul")        // UTC+9
    @Test fun roundTrip_losAngeles() = assertRoundTrip("America/Los_Angeles") // UTC-8
    @Test fun roundTrip_utc() = assertRoundTrip("UTC")
}
