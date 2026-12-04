package io.legado.app.domain.model

import androidx.compose.runtime.Immutable
import io.legado.app.exception.ContentEmptyException
import io.legado.app.exception.TocEmptyException
import java.io.IOException

enum class SourceHealthStage {
    SEARCH,
    INFO,
    TOC,
    CONTENT,
}

enum class SourceHealthFailure {
    NONE,
    NETWORK,
    AUTH,
    RULE,
    EMPTY,
    UNKNOWN,
}

@Immutable
data class SourceHealthStageStat(
    val successCount: Int = 0,
    val failureCount: Int = 0,
    val totalDurationMillis: Long = 0L,
    val lastAttemptTime: Long = 0L,
    val lastFailure: SourceHealthFailure = SourceHealthFailure.NONE,
) {
    val totalCount: Int get() = successCount + failureCount
    val successRate: Int get() = if (totalCount == 0) 0 else (successCount * 100 / totalCount)
    val averageDurationMillis: Long get() = if (totalCount == 0) 0L else totalDurationMillis / totalCount
}

@Immutable
data class SourceHealthItem(
    val sourceUrl: String,
    val sourceName: String,
    val stages: Map<SourceHealthStage, SourceHealthStageStat>,
    val updatedAt: Long,
) {
    val totalCount: Int get() = stages.values.sumOf { it.totalCount }
    val successCount: Int get() = stages.values.sumOf { it.successCount }
    val failureCount: Int get() = stages.values.sumOf { it.failureCount }
    val successRate: Int get() = if (totalCount == 0) 0 else (successCount * 100 / totalCount)
}

object SourceHealthFailureClassifier {

    fun classify(throwable: Throwable): SourceHealthFailure {
        val message = throwable.message.orEmpty()
        val className = throwable.javaClass.simpleName
        return when {
            throwable is ContentEmptyException || throwable is TocEmptyException -> SourceHealthFailure.EMPTY
            message.contains("401", ignoreCase = true) ||
                message.contains("403", ignoreCase = true) ||
                message.contains("unauthorized", ignoreCase = true) ||
                message.contains("login", ignoreCase = true) ||
                message.contains("登录", ignoreCase = true) -> SourceHealthFailure.AUTH
            throwable is IOException -> SourceHealthFailure.NETWORK
            className.contains("Script", ignoreCase = true) ||
                message.contains("ReferenceError", ignoreCase = true) ||
                message.contains("SyntaxError", ignoreCase = true) ||
                message.contains("规则", ignoreCase = true) -> SourceHealthFailure.RULE
            else -> SourceHealthFailure.UNKNOWN
        }
    }
}
