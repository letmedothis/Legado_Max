package io.legado.app.domain.gateway

import io.legado.app.domain.model.SourceHealthItem
import kotlinx.coroutines.flow.Flow

interface SourceHealthGateway {
    fun observeAll(): Flow<List<SourceHealthItem>>
    suspend fun record(
        sourceUrl: String,
        sourceName: String,
        stage: io.legado.app.domain.model.SourceHealthStage,
        durationMillis: Long,
        failure: io.legado.app.domain.model.SourceHealthFailure,
        attemptTime: Long,
    )
    suspend fun clear()
}
