package io.legado.app.domain.model

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class WeeklyReadingReportTest {

    private val zoneId = ZoneId.of("Asia/Shanghai")
    private val monday = LocalDate.of(2026, 12, 7)

    @Test
    fun `clips sessions to week and splits duration across days and time slots`() {
        val weekStart = monday.atStartOfDay(zoneId).toInstant().toEpochMilli()
        val sessions = listOf(
            WeeklyReadingSession(
                bookName = "Book A",
                bookAuthor = "Author A",
                source = "TEXT",
                startTime = weekStart - 30 * MINUTE,
                endTime = weekStart + 90 * MINUTE,
                words = 120,
            ),
        )

        val report = WeeklyReadingReportBuilder.build(sessions, monday, zoneId)

        assertEquals(90 * MINUTE, report.totalDurationMillis)
        assertEquals(90L, report.totalWords)
        assertEquals(1, report.activeDays)
        assertEquals(90 * MINUTE, report.dailyDurations[monday])
        assertEquals(90 * MINUTE, report.timeSlotDurations[WeeklyTimeSlot.NIGHT])
    }

    @Test
    fun `splits a session crossing midnight into two local dates`() {
        val start = monday.atTime(23, 30).atZone(zoneId).toInstant().toEpochMilli()
        val sessions = listOf(
            WeeklyReadingSession(
                bookName = "Book B",
                bookAuthor = "Author B",
                source = "AUDIO",
                startTime = start,
                endTime = start + 60 * MINUTE,
                words = 0,
            ),
        )

        val report = WeeklyReadingReportBuilder.build(sessions, monday, zoneId)

        assertEquals(30 * MINUTE, report.dailyDurations[monday])
        assertEquals(30 * MINUTE, report.dailyDurations[monday.plusDays(1)])
        assertEquals(2, report.activeDays)
        assertEquals(60 * MINUTE, report.sourceDurations["AUDIO"])
    }

    @Test
    fun `aggregates books and ignores invalid or out of range sessions`() {
        val start = monday.atTime(19, 0).atZone(zoneId).toInstant().toEpochMilli()
        val sessions = listOf(
            WeeklyReadingSession("Book A", "Author A", "TEXT", start, start + 60 * MINUTE, 100),
            WeeklyReadingSession("Book A", "Author A", "TEXT", start + 60 * MINUTE, start + 90 * MINUTE, 50),
            WeeklyReadingSession("Book B", "Author B", "TEXT", start, start + 30 * MINUTE, 0),
            WeeklyReadingSession("Invalid", "", "TEXT", start, start, 10),
            WeeklyReadingSession("Outside", "", "TEXT", start - 14 * DAY, start - 13 * DAY, 10),
        )

        val report = WeeklyReadingReportBuilder.build(sessions, monday, zoneId)

        assertEquals(2, report.bookCount)
        assertEquals(150L, report.totalWords)
        assertEquals(90 * MINUTE, report.topBooks.first().durationMillis)
        assertEquals("Book A", report.topBooks.first().bookName)
        assertEquals(120 * MINUTE, report.totalDurationMillis)
    }

    private companion object {
        const val MINUTE = 60_000L
        const val DAY = 24 * 60 * MINUTE
    }
}
