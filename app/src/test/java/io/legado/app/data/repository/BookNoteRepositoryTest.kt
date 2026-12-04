package io.legado.app.data.repository

import io.legado.app.data.dao.BookNoteDao
import io.legado.app.data.entities.BookNote
import io.legado.app.domain.model.BookNoteItem
import io.mockk.Runs
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.just
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class BookNoteRepositoryTest {

    @Test
    fun `save inserts normalized tags and timestamps`() = runTest {
        val dao = mockk<BookNoteDao>()
        val repository = BookNoteRepository(dao) { 1_000L }
        coEvery { dao.insert(any()) } returns 7L

        val id = repository.save(note(tags = listOf(" idea ", "", "quote")))

        assertEquals(7L, id)
        coVerify {
            dao.insert(
                match {
                    it.tags == "idea,quote" && it.createdAt == 1_000L && it.updatedAt == 1_000L
                },
            )
        }
    }

    @Test
    fun `save updates existing note and preserves creation time`() = runTest {
        val dao = mockk<BookNoteDao>()
        val repository = BookNoteRepository(dao) { 2_000L }
        coEvery { dao.update(any()) } just Runs

        val id = repository.save(
            note(tags = listOf("quote")).copy(
                id = 3L,
                createdAt = 500L,
                content = "updated",
            ),
        )

        assertEquals(3L, id)
        coVerify {
            dao.update(
                match {
                    it.id == 3L && it.createdAt == 500L && it.updatedAt == 2_000L && it.content == "updated"
                },
            )
        }
    }

    private fun note(tags: List<String>) = BookNoteItem(
        bookUrl = "https://example.com/book",
        bookName = "Book",
        bookAuthor = "Author",
        chapterIndex = 1,
        chapterPos = 20,
        chapterName = "Chapter",
        selectedText = "quote",
        content = "note",
        tags = tags,
        createdAt = 0,
        updatedAt = 0,
    )
}
