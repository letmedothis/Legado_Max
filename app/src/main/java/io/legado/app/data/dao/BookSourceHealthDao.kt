package io.legado.app.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import io.legado.app.data.entities.BookSourceHealth
import io.legado.app.domain.model.SourceHealthFailure
import io.legado.app.domain.model.SourceHealthStage
import kotlinx.coroutines.flow.Flow

@Dao
interface BookSourceHealthDao {

    @get:Query("SELECT * FROM book_source_health ORDER BY updatedAt DESC")
    val all: List<BookSourceHealth>

    @Query("SELECT * FROM book_source_health ORDER BY updatedAt DESC")
    fun observeAll(): Flow<List<BookSourceHealth>>

    @Query("SELECT * FROM book_source_health WHERE sourceUrl = :sourceUrl")
    suspend fun get(sourceUrl: String): BookSourceHealth?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(health: BookSourceHealth)

    @Query("DELETE FROM book_source_health")
    suspend fun deleteAll()

    @Transaction
    suspend fun record(
        sourceUrl: String,
        sourceName: String,
        stage: SourceHealthStage,
        durationMillis: Long,
        failure: SourceHealthFailure,
        attemptTime: Long,
    ) {
        val current = get(sourceUrl) ?: BookSourceHealth(sourceUrl = sourceUrl, sourceName = sourceName)
        val updated = when (stage) {
            SourceHealthStage.SEARCH -> current.copy(
                searchSuccessCount = current.searchSuccessCount + if (failure == SourceHealthFailure.NONE) 1 else 0,
                searchFailureCount = current.searchFailureCount + if (failure == SourceHealthFailure.NONE) 0 else 1,
                searchTotalDuration = current.searchTotalDuration + durationMillis.coerceAtLeast(0L),
                searchLastAttemptTime = attemptTime,
                searchLastFailure = failure.name.takeUnless { failure == SourceHealthFailure.NONE },
            )
            SourceHealthStage.INFO -> current.copy(
                infoSuccessCount = current.infoSuccessCount + if (failure == SourceHealthFailure.NONE) 1 else 0,
                infoFailureCount = current.infoFailureCount + if (failure == SourceHealthFailure.NONE) 0 else 1,
                infoTotalDuration = current.infoTotalDuration + durationMillis.coerceAtLeast(0L),
                infoLastAttemptTime = attemptTime,
                infoLastFailure = failure.name.takeUnless { failure == SourceHealthFailure.NONE },
            )
            SourceHealthStage.TOC -> current.copy(
                tocSuccessCount = current.tocSuccessCount + if (failure == SourceHealthFailure.NONE) 1 else 0,
                tocFailureCount = current.tocFailureCount + if (failure == SourceHealthFailure.NONE) 0 else 1,
                tocTotalDuration = current.tocTotalDuration + durationMillis.coerceAtLeast(0L),
                tocLastAttemptTime = attemptTime,
                tocLastFailure = failure.name.takeUnless { failure == SourceHealthFailure.NONE },
            )
            SourceHealthStage.CONTENT -> current.copy(
                contentSuccessCount = current.contentSuccessCount + if (failure == SourceHealthFailure.NONE) 1 else 0,
                contentFailureCount = current.contentFailureCount + if (failure == SourceHealthFailure.NONE) 0 else 1,
                contentTotalDuration = current.contentTotalDuration + durationMillis.coerceAtLeast(0L),
                contentLastAttemptTime = attemptTime,
                contentLastFailure = failure.name.takeUnless { failure == SourceHealthFailure.NONE },
            )
        }.copy(
            sourceName = sourceName.ifBlank { current.sourceName },
            updatedAt = attemptTime,
        )
        insert(updated)
    }
}
