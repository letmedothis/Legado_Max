package io.legado.app.data.repository

import io.legado.app.data.dao.BookSourceHealthDao
import io.legado.app.data.entities.BookSourceHealth
import io.legado.app.domain.gateway.SourceHealthGateway
import io.legado.app.domain.model.SourceHealthFailure
import io.legado.app.domain.model.SourceHealthItem
import io.legado.app.domain.model.SourceHealthStage
import io.legado.app.domain.model.SourceHealthStageStat
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class SourceHealthRepository(
    private val dao: BookSourceHealthDao,
) : SourceHealthGateway {

    override fun observeAll(): Flow<List<SourceHealthItem>> =
        dao.observeAll().map { items -> items.map(BookSourceHealth::toDomain) }

    override suspend fun record(
        sourceUrl: String,
        sourceName: String,
        stage: SourceHealthStage,
        durationMillis: Long,
        failure: SourceHealthFailure,
        attemptTime: Long,
    ) {
        dao.record(sourceUrl, sourceName, stage, durationMillis, failure, attemptTime)
    }

    override suspend fun clear() = dao.deleteAll()

    private fun BookSourceHealth.toDomain() = SourceHealthItem(
        sourceUrl = sourceUrl,
        sourceName = sourceName,
        updatedAt = updatedAt,
        stages = mapOf(
            SourceHealthStage.SEARCH to SourceHealthStageStat(
                successCount = searchSuccessCount,
                failureCount = searchFailureCount,
                totalDurationMillis = searchTotalDuration,
                lastAttemptTime = searchLastAttemptTime,
                lastFailure = searchLastFailure.toFailureOrNone(),
            ),
            SourceHealthStage.INFO to SourceHealthStageStat(
                successCount = infoSuccessCount,
                failureCount = infoFailureCount,
                totalDurationMillis = infoTotalDuration,
                lastAttemptTime = infoLastAttemptTime,
                lastFailure = infoLastFailure.toFailureOrNone(),
            ),
            SourceHealthStage.TOC to SourceHealthStageStat(
                successCount = tocSuccessCount,
                failureCount = tocFailureCount,
                totalDurationMillis = tocTotalDuration,
                lastAttemptTime = tocLastAttemptTime,
                lastFailure = tocLastFailure.toFailureOrNone(),
            ),
            SourceHealthStage.CONTENT to SourceHealthStageStat(
                successCount = contentSuccessCount,
                failureCount = contentFailureCount,
                totalDurationMillis = contentTotalDuration,
                lastAttemptTime = contentLastAttemptTime,
                lastFailure = contentLastFailure.toFailureOrNone(),
            ),
        ),
    )

    private fun String?.toFailureOrNone(): SourceHealthFailure =
        this?.let { name -> SourceHealthFailure.entries.firstOrNull { it.name == name } }
            ?: SourceHealthFailure.NONE
}
