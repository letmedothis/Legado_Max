package io.legado.app.domain.model

import androidx.compose.runtime.Immutable
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

@Immutable
data class WeeklyReadingSession(
    val bookName: String,
    val bookAuthor: String,
    val source: String,
    val startTime: Long,
    val endTime: Long,
    val words: Long,
)

@Immutable
data class WeeklyBookReport(
    val bookName: String,
    val bookAuthor: String,
    val source: String,
    val durationMillis: Long,
    val words: Long,
)

enum class WeeklyTimeSlot {
    NIGHT,
    MORNING,
    DAY,
    EVENING,
}

@Immutable
data class WeeklyReadingReport(
    val weekStart: LocalDate,
    val totalDurationMillis: Long,
    val totalWords: Long,
    val activeDays: Int,
    val bookCount: Int,
    val dailyDurations: Map<LocalDate, Long>,
    val sourceDurations: Map<String, Long>,
    val timeSlotDurations: Map<WeeklyTimeSlot, Long>,
    val topBooks: List<WeeklyBookReport>,
)

/** 将阅读时段聚合为自然周报，跨周时段只计算落在本周内的部分。 */
object WeeklyReadingReportBuilder {

    fun build(
        sessions: List<WeeklyReadingSession>,
        weekStart: LocalDate,
        zoneId: ZoneId,
    ): WeeklyReadingReport {
        val weekEnd = weekStart.plusDays(7)
        val rangeStart = weekStart.atStartOfDay(zoneId).toInstant().toEpochMilli()
        val rangeEnd = weekEnd.atStartOfDay(zoneId).toInstant().toEpochMilli()
        val dailyDurations = (0L until 7L).associate { offset ->
            weekStart.plusDays(offset) to 0L
        }.toMutableMap()
        val sourceDurations = mutableMapOf<String, Long>()
        val timeSlotDurations = WeeklyTimeSlot.entries.associateWith { 0L }.toMutableMap()
        val bookDurations = linkedMapOf<BookKey, Long>()
        val bookWords = mutableMapOf<BookKey, Long>()
        var totalWords = 0L

        sessions.forEach { session ->
            val clippedStart = maxOf(session.startTime, rangeStart)
            val clippedEnd = minOf(session.endTime, rangeEnd)
            if (clippedEnd <= clippedStart) return@forEach

            val originalDuration = session.endTime - session.startTime
            val clippedDuration = clippedEnd - clippedStart
            val words = if (originalDuration > 0L) {
                session.words.coerceAtLeast(0L) * clippedDuration / originalDuration
            } else {
                0L
            }
            val key = BookKey(session.bookName, session.bookAuthor, session.source)
            bookDurations[key] = (bookDurations[key] ?: 0L) + clippedDuration
            bookWords[key] = (bookWords[key] ?: 0L) + words
            totalWords += words

            var segmentStart = clippedStart
            while (segmentStart < clippedEnd) {
                val dateTime = Instant.ofEpochMilli(segmentStart).atZone(zoneId)
                val nextHour = dateTime.plusHours(1).toInstant().toEpochMilli()
                val nextDay = dateTime.toLocalDate().plusDays(1)
                    .atStartOfDay(zoneId).toInstant().toEpochMilli()
                val segmentEnd = minOf(clippedEnd, nextHour, nextDay)
                val duration = segmentEnd - segmentStart
                val date = dateTime.toLocalDate()
                dailyDurations[date] = (dailyDurations[date] ?: 0L) + duration
                sourceDurations[session.source] = (sourceDurations[session.source] ?: 0L) + duration
                val slot = timeSlotForHour(dateTime.hour)
                timeSlotDurations[slot] = (timeSlotDurations[slot] ?: 0L) + duration
                segmentStart = segmentEnd
            }
        }

        val topBooks = bookDurations.map { (key, duration) ->
            WeeklyBookReport(
                bookName = key.bookName,
                bookAuthor = key.bookAuthor,
                source = key.source,
                durationMillis = duration,
                words = bookWords[key] ?: 0L,
            )
        }.sortedWith(
            compareByDescending<WeeklyBookReport> { it.durationMillis }
                .thenBy { it.bookName }
                .thenBy { it.bookAuthor }
                .thenBy { it.source }
        ).take(5)

        return WeeklyReadingReport(
            weekStart = weekStart,
            totalDurationMillis = dailyDurations.values.sum(),
            totalWords = totalWords,
            activeDays = dailyDurations.count { it.value > 0L },
            bookCount = bookDurations.size,
            dailyDurations = dailyDurations,
            sourceDurations = sourceDurations,
            timeSlotDurations = timeSlotDurations,
            topBooks = topBooks,
        )
    }

    private fun timeSlotForHour(hour: Int): WeeklyTimeSlot = when (hour) {
        in 5..11 -> WeeklyTimeSlot.MORNING
        in 12..17 -> WeeklyTimeSlot.DAY
        in 18..22 -> WeeklyTimeSlot.EVENING
        else -> WeeklyTimeSlot.NIGHT
    }

    private data class BookKey(
        val bookName: String,
        val bookAuthor: String,
        val source: String,
    )
}
