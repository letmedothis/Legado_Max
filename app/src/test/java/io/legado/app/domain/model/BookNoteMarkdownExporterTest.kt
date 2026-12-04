package io.legado.app.domain.model

import org.junit.Assert.assertEquals
import org.junit.Test

class BookNoteMarkdownExporterTest {

    @Test
    fun `exports notes grouped by book with quote note and tags`() {
        val notes = listOf(
            BookNoteItem(
                id = 1,
                bookUrl = "https://example.com/book/1",
                bookName = "Book A",
                bookAuthor = "Author A",
                chapterIndex = 2,
                chapterPos = 10,
                chapterName = "Chapter 2",
                selectedText = "first line\nsecond line",
                content = "My note",
                tags = listOf("idea", "quote"),
                createdAt = 1,
                updatedAt = 2,
            ),
        )

        val markdown = BookNoteMarkdownExporter.export(notes)

        assertEquals(
            """
            # Book Notes

            ## Book A

            Author: Author A

            ### Chapter 2

            > first line
            > second line

            My note

            Tags: idea, quote

            ---
            """.trimIndent() + "\n",
            markdown,
        )
    }

    @Test
    fun `blank note content is omitted and blank tags are ignored`() {
        val note = BookNoteItem(
            id = 1,
            bookUrl = "url",
            bookName = "Book",
            bookAuthor = "",
            chapterIndex = 0,
            chapterPos = 0,
            chapterName = "Chapter",
            selectedText = "quote",
            content = " ",
            tags = listOf("", "  "),
            createdAt = 1,
            updatedAt = 2,
        )

        val markdown = BookNoteMarkdownExporter.export(listOf(note))

        assertEquals(false, markdown.contains("Tags:"))
        assertEquals(false, markdown.contains("Author:"))
    }
}
