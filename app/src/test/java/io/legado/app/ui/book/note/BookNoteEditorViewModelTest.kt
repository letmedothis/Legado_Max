package io.legado.app.ui.book.note

import io.legado.app.MainDispatcherRule
import io.legado.app.domain.gateway.BookNoteGateway
import io.legado.app.domain.model.BookNoteItem
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class BookNoteEditorViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule(StandardTestDispatcher())

    @Test
    fun `save sends event with normalized content and tags`() = runTest(mainDispatcherRule.dispatcher) {
        val gateway = FakeGateway()
        val viewModel = BookNoteEditorViewModel(gateway)
        viewModel.init(note())
        viewModel.updateContent("  updated  ")
        viewModel.updateTags("one, two，three")

        viewModel.save()
        runCurrent()

        assertEquals("updated", gateway.saved?.content)
        assertEquals(listOf("one", "two", "three"), gateway.saved?.tags)
        assertEquals(BookNoteEditorEvent.Saved, viewModel.events.first())
    }

    private fun note() = BookNoteItem(
        bookUrl = "url",
        bookName = "Book",
        bookAuthor = "Author",
        chapterIndex = 1,
        chapterPos = 10,
        chapterName = "Chapter",
        selectedText = "quote",
        content = "",
        tags = emptyList(),
        createdAt = 1,
        updatedAt = 1,
    )

    private class FakeGateway : BookNoteGateway {
        var saved: BookNoteItem? = null

        override fun observeAll(): Flow<List<BookNoteItem>> = flowOf(emptyList())
        override fun observeByBook(bookName: String, bookAuthor: String): Flow<List<BookNoteItem>> = flowOf(emptyList())
        override fun search(query: String): Flow<List<BookNoteItem>> = flowOf(emptyList())
        override suspend fun getById(id: Long): BookNoteItem? = null
        override suspend fun save(note: BookNoteItem): Long {
            saved = note
            return 1
        }
        override suspend fun delete(id: Long) = Unit
    }
}
