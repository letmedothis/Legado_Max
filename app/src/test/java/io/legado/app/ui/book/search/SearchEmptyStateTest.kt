package io.legado.app.ui.book.search

import io.legado.app.model.webBook.SourceSearchRecord
import io.legado.app.model.webBook.SourceSearchRecord.Status
import org.junit.Assert.assertEquals
import org.junit.Test

class SearchEmptyStateTest {
    private fun result(vararg states: Status, precise: Boolean = false, grouped: Boolean = false) =
        searchEmptyState(states.mapIndexed { id, status ->
            SourceSearchRecord("source", id.toString(), 0L, status = status)
        }, precise, grouped)

    @Test fun sourceFailuresTakePrecedenceOverRelaxingFilters() {
        assertEquals(SearchEmptyState.NO_SOURCES, result())
        assertEquals(SearchEmptyState.ALL_FAILED, result(Status.FAILED, precise = true))
        assertEquals(SearchEmptyState.PARTIAL_FAILURE, result(Status.EMPTY, Status.FAILED))
    }

    @Test fun successfulEmptyResponsesOfferRelevantAlternatives() {
        assertEquals(SearchEmptyState.PRECISE, result(Status.EMPTY, precise = true, grouped = true))
        assertEquals(SearchEmptyState.GROUP, result(Status.EMPTY, grouped = true))
        assertEquals(SearchEmptyState.NO_MATCH, result(Status.EMPTY))
    }
}
