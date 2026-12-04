package io.legado.app.ui.book.note

import io.legado.app.MainDispatcherRule
import io.legado.app.domain.gateway.BookNoteGateway
import io.legado.app.domain.model.BookNoteItem
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class BookNotesViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule(StandardTestDispatcher())

    @Test
    fun `query filters notes and export emits markdown event`() = runTest(mainDispatcherRule.dispatcher) {
        val note = note()
        val gateway = FakeGateway(MutableStateFlow(listOf(note)))
        val viewModel = BookNotesViewModel(gateway)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect {}
        }
        runCurrent()

        viewModel.setQuery("quote")
        runCurrent()
        assertEquals("quote", gateway.lastQuery)
        assertEquals(listOf(note), viewModel.uiState.value.notes)

        viewModel.exportNotes()
        val event = viewModel.events.first() as BookNotesEvent.ExportMarkdown
        assertEquals(true, event.markdown.contains("quote"))
    }

    private fun note() = BookNoteItem(
        id = 1,
        bookUrl = "url",
        bookName = "Book",
        bookAuthor = "Author",
        chapterIndex = 0,
        chapterPos = 0,
        chapterName = "Chapter",
        selectedText = "quote",
        content = "note",
        tags = listOf("tag"),
        createdAt = 1,
        updatedAt = 2,
    )

    private class FakeGateway(
        private val notes: MutableStateFlow<List<BookNoteItem>>,
    ) : BookNoteGateway {
        var lastQuery: String? = null

        override fun observeAll(): Flow<List<BookNoteItem>> = notes
        override fun observeByBook(bookName: String, bookAuthor: String): Flow<List<BookNoteItem>> = notes
        override fun search(query: String): Flow<List<BookNoteItem>> {
            lastQuery = query
            return notes
        }
        override suspend fun getById(id: Long): BookNoteItem? = notes.value.firstOrNull { it.id == id }
        override suspend fun save(note: BookNoteItem): Long = note.id
        override suspend fun delete(id: Long) = Unit
    }
}
