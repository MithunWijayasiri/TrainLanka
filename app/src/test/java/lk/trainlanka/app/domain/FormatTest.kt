package lk.trainlanka.app.domain

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.Locale

class FormatTest {
    @Test
    fun formatTimeRespects12And24HourModes() {
        val morning = LocalDateTime.of(2026, 12, 21, 6, 5)
        val evening = LocalDateTime.of(2026, 12, 21, 18, 55)

        assertEquals("06:05", formatTime(morning, clock24 = true))
        assertEquals("6:05 AM", formatTime(morning, clock24 = false))
        assertEquals("18:55", formatTime(evening, clock24 = true))
        assertEquals("6:55 PM", formatTime(evening, clock24 = false))
    }

    @Test
    fun formatMinutesWrapsOvernightTimesPastMidnight() {
        assertEquals("00:00", formatMinutes(0, clock24 = true))
        assertEquals("12:00 AM", formatMinutes(0, clock24 = false))
        assertEquals("01:30", formatMinutes(1530, clock24 = true))
        assertEquals("1:30 AM", formatMinutes(1530, clock24 = false))
    }

    @Test
    fun formatDurationHandlesMinutesAndHours() {
        assertEquals("45m", formatDuration(45))
        assertEquals("1h 00m", formatDuration(60))
        assertEquals("2h 05m", formatDuration(125))
    }

    @Test
    fun formatDurationUsesAsciiDigitsRegardlessOfDefaultLocale() {
        val prev = Locale.getDefault(Locale.Category.FORMAT)
        Locale.setDefault(Locale.Category.FORMAT, Locale.forLanguageTag("ar-EG"))
        try {
            assertEquals("1h 00m", formatDuration(60))
            assertEquals("2h 05m", formatDuration(125))
        } finally {
            Locale.setDefault(Locale.Category.FORMAT, prev)
        }
    }

    @Test
    fun formatCountdownHandlesNowMinutesAndHours() {
        val now = LocalDateTime.of(2026, 12, 21, 10, 0)

        assertEquals("now", formatCountdown(now, now.minusMinutes(1)))
        assertEquals("now", formatCountdown(now, now))
        assertEquals("in 15 min", formatCountdown(now, now.plusMinutes(15)))
        assertEquals("in 1h 0m", formatCountdown(now, now.plusMinutes(60)))
        assertEquals("in 1h 50m", formatCountdown(now, now.plusMinutes(110)))
    }

    @Test
    fun formatDayAndVersionDateUseExpectedPatterns() {
        assertEquals("Mon 21 Dec", formatDay(LocalDate.of(2026, 12, 21)))
        assertEquals("21 Oct 2026", formatVersionDate("2026-10-21"))
    }

    @Test
    fun formatCheckTimeUsesTodayYesterdayOrDate() {
        val today = LocalDate.of(2026, 12, 21)
        val todayMillis =
            today
                .atTime(6, 12)
                .atZone(COLOMBO)
                .toInstant()
                .toEpochMilli()
        val yesterdayMillis =
            today
                .minusDays(1)
                .atTime(18, 30)
                .atZone(COLOMBO)
                .toInstant()
                .toEpochMilli()
        val olderMillis =
            LocalDate
                .of(2026, 12, 16)
                .atTime(9, 5)
                .atZone(COLOMBO)
                .toInstant()
                .toEpochMilli()

        assertEquals("today 06:12", formatCheckTime(todayMillis, clock24 = true, today = today))
        assertEquals("yesterday 6:30 PM", formatCheckTime(yesterdayMillis, clock24 = false, today = today))
        assertEquals("16 Dec 09:05", formatCheckTime(olderMillis, clock24 = true, today = today))
    }
}
