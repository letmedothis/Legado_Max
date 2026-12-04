package io.legado.app.domain.model

import androidx.compose.runtime.Immutable

@Immutable
data class BookNoteItem(
    val id: Long = 0,
    val bookUrl: String,
    val bookName: String,
    val bookAuthor: String,
    val chapterIndex: Int,
    val chapterPos: Int,
    val chapterName: String,
    val selectedText: String,
    val content: String,
    val tags: List<String>,
    val createdAt: Long,
    val updatedAt: Long,
)

object BookNoteMarkdownExporter {

    fun export(notes: List<BookNoteItem>): String {
        val sorted = notes.sortedWith(
            compareBy<BookNoteItem> { it.bookName }
                .thenBy { it.bookAuthor }
                .thenBy { it.chapterIndex }
                .thenBy { it.chapterPos }
                .thenByDescending { it.updatedAt }
        )
        return buildString {
            appendLine("# Book Notes")
            appendLine()
            sorted.forEachIndexed { index, note ->
                appendLine("## ${note.bookName}")
                appendLine()
                if (note.bookAuthor.isNotBlank()) {
                    appendLine("Author: ${note.bookAuthor}")
                    appendLine()
                }
                if (note.chapterName.isNotBlank()) {
                    appendLine("### ${note.chapterName}")
                    appendLine()
                }
                note.selectedText.lineSequence().forEach { line ->
                    append("> ").appendLine(line)
                }
                appendLine()
                if (note.content.isNotBlank()) {
                    appendLine(note.content.trim())
                    appendLine()
                }
                val tags = note.tags.map(String::trim).filter(String::isNotEmpty)
                if (tags.isNotEmpty()) {
                    appendLine("Tags: ${tags.joinToString(", ")}")
                    appendLine()
                }
                appendLine("---")
                if (index != sorted.lastIndex) appendLine()
            }
        }.trimEnd() + "\n"
    }
}
