package io.legado.app.data.repository

import io.legado.app.data.dao.ReadRecordDao
import io.legado.app.data.entities.readRecord.ReadRecordSession
import io.legado.app.domain.gateway.WeeklyReadingGateway
import io.legado.app.domain.model.WeeklyReadingReport
import io.legado.app.domain.model.WeeklyReadingReportBuilder
import io.legado.app.domain.model.WeeklyReadingSession
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import java.time.ZoneId

class WeeklyReadingRepository(
    private val dao: ReadRecordDao,
) : WeeklyReadingGateway {

    override fun observeWeek(weekStart: LocalDate, zoneId: ZoneId): Flow<WeeklyReadingReport> {
        val startTime = weekStart.atStartOfDay(zoneId).toInstant().toEpochMilli()
        val endTime = weekStart.plusDays(7).atStartOfDay(zoneId).toInstant().toEpochMilli()
        return dao.getSessionsBetweenFlow(startTime, endTime).map { sessions ->
            WeeklyReadingReportBuilder.build(sessions.map(ReadRecordSession::toDomain), weekStart, zoneId)
        }
    }

    private fun ReadRecordSession.toDomain() = WeeklyReadingSession(
        bookName = bookName,
        bookAuthor = bookAuthor,
        source = source,
        startTime = startTime,
        endTime = endTime,
        words = words,
    )
}
