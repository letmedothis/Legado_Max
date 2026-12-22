package io.legado.app.data.repository

import io.legado.app.data.entities.Book
import io.legado.app.help.book.UnmatchedPlaceholder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class ShelfImportTest {
    @Test fun lookupDeduplicatesNamesAndKeepsAuthorsAndPlaceholdersDistinct() {
        val names = (1..1000).map { "book$it" }
        val placeholder = UnmatchedPlaceholder.createBook("book1", "other", "intro", 8L)
        val real = Book(name = "book1", author = "writer", bookUrl = "https://example.org/1")
        val obsolete = UnmatchedPlaceholder.createBook("book1", "writer", null, 8L)
        var queries = 0
        val result = loadImportBooks(names + names + "") { batch ->
            queries++
            assertTrue(batch.size <= 500)
            if ("book1" in batch) listOf(real, obsolete, placeholder) else emptyList()
        }
        assertEquals(2, queries)
        assertEquals(2, result.size)
        assertSame(real, result["book1" to "writer"])
        assertSame(placeholder, result["book1" to "other"])
    }
}
