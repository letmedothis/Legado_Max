package io.legado.app.data.entities

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "book_source_health",
    indices = [Index(value = ["sourceName"])],
)
data class BookSourceHealth(
    @PrimaryKey
    val sourceUrl: String = "",
    val sourceName: String = "",
    val searchSuccessCount: Int = 0,
    val searchFailureCount: Int = 0,
    val searchTotalDuration: Long = 0L,
    val searchLastAttemptTime: Long = 0L,
    val searchLastFailure: String? = null,
    val infoSuccessCount: Int = 0,
    val infoFailureCount: Int = 0,
    val infoTotalDuration: Long = 0L,
    val infoLastAttemptTime: Long = 0L,
    val infoLastFailure: String? = null,
    val tocSuccessCount: Int = 0,
    val tocFailureCount: Int = 0,
    val tocTotalDuration: Long = 0L,
    val tocLastAttemptTime: Long = 0L,
    val tocLastFailure: String? = null,
    val contentSuccessCount: Int = 0,
    val contentFailureCount: Int = 0,
    val contentTotalDuration: Long = 0L,
    val contentLastAttemptTime: Long = 0L,
    val contentLastFailure: String? = null,
    val updatedAt: Long = 0L,
)
