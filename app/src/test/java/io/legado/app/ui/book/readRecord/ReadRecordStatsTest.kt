package io.legado.app.ui.book.readRecord

import io.legado.app.data.entities.readRecord.ReadRecord
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class ReadRecordStatsTest {

    @Test
    fun durationSplitsAtExactlyTwentyFourHours() {
        assertEquals(ReadingDurationParts(0, 23, 59, 59), splitReadingDuration(86_399_999L))
        assertEquals(ReadingDurationParts(1, 0, 0, 0), splitReadingDuration(86_400_000L))
        assertEquals(ReadingDurationParts(1, 1, 1, 1), splitReadingDuration(90_061_000L))
    }

    @Test
    fun sortDirectionKeepsTheSameTieOrder() {
        val newest = ReadRecord(bookName = "Newest", readTime = 1L, lastRead = 3L)
        val longest = ReadRecord(bookName = "Longest", readTime = 5L, lastRead = 2L)
        val oldest = ReadRecord(bookName = "Oldest", readTime = 1L, lastRead = 1L)
        val records = listOf(newest, longest, oldest)

        assertEquals(listOf(newest, oldest, longest), sortReadingRecords(records, true, ReadRecord::readTime))
        assertEquals(listOf(longest, newest, oldest), sortReadingRecords(records, false, ReadRecord::readTime))
        assertEquals(listOf(oldest, longest, newest), sortReadingRecords(records, true, ReadRecord::lastRead))
    }

    @Test
    fun yearCalendarIncludesEmptyMonthsAndIgnoresOtherYears() {
        val leapDay = LocalDate.of(2024, 2, 29)
        val earlierFebruary = leapDay.minusDays(1)
        val nextYear = LocalDate.of(2025, 2, 1)
        val counts = mapOf(leapDay to 2, earlierFebruary to 1, nextYear to 10)
        val times = mapOf(leapDay to 900L, earlierFebruary to 600L, nextYear to 5000L)

        val months = buildReadingCalendarYear(2024, counts, times)

        assertEquals(12, months.size)
        assertEquals(ReadingCalendarMonth(3, 1500L, 2), months[1])
        assertEquals(ReadingCalendarMonth(0, 0L, 0), months[11])
    }

    @Test
    fun `hours are grouped into four reading slots`() {
        assertEquals(ReadTimeSlot.NIGHT, readTimeSlotForHour(0))
        assertEquals(ReadTimeSlot.MORNING, readTimeSlotForHour(5))
        assertEquals(ReadTimeSlot.DAY, readTimeSlotForHour(12))
        assertEquals(ReadTimeSlot.EVENING, readTimeSlotForHour(18))
        assertEquals(ReadTimeSlot.NIGHT, readTimeSlotForHour(23))
    }

    @Test
    fun `reading speed is words per minute`() {
        assertEquals(120L, calculateReadingSpeed(600, 5 * 60_000L))
        assertEquals(0L, calculateReadingSpeed(600, 0L))
        assertEquals(0L, calculateReadingSpeed(0, 60_000L))
    }

    @Test
    fun `completion percent is bounded and uses one based chapter position`() {
        assertEquals(1, completionPercent(0, 100))
        assertEquals(50, completionPercent(49, 100))
        assertEquals(100, completionPercent(99, 100))
        assertEquals(100, completionPercent(120, 100))
        assertEquals(0, completionPercent(0, 0))
    }
}
