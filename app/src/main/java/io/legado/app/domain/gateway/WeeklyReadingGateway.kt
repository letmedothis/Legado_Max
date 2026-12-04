package io.legado.app.domain.gateway

import io.legado.app.domain.model.WeeklyReadingReport
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate
import java.time.ZoneId

interface WeeklyReadingGateway {
    fun observeWeek(weekStart: LocalDate, zoneId: ZoneId): Flow<WeeklyReadingReport>
}
