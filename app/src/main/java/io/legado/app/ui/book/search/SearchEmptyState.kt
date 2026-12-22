package io.legado.app.ui.book.search

import io.legado.app.model.webBook.SourceSearchRecord
import io.legado.app.model.webBook.SourceSearchRecord.Status

internal enum class SearchEmptyState {
    NO_SOURCES, ALL_FAILED, PARTIAL_FAILURE, PRECISE, GROUP, NO_MATCH
}

/** 先检查书源响应，再决定是否建议用户放宽过滤条件。 */
internal fun searchEmptyState(
    records: List<SourceSearchRecord>,
    precise: Boolean,
    grouped: Boolean,
): SearchEmptyState = when {
    records.isEmpty() -> SearchEmptyState.NO_SOURCES
    records.all { it.status == Status.FAILED } -> SearchEmptyState.ALL_FAILED
    records.any { it.status == Status.FAILED } -> SearchEmptyState.PARTIAL_FAILURE
    precise -> SearchEmptyState.PRECISE
    grouped -> SearchEmptyState.GROUP
    else -> SearchEmptyState.NO_MATCH
}
