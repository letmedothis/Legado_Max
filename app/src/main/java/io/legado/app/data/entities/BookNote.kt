package io.legado.app.data.entities

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "book_notes",
    indices = [
        Index(value = ["bookName", "bookAuthor"]),
        Index(value = ["bookUrl"]),
    ],
)
data class BookNote(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val bookUrl: String = "",
    val bookName: String = "",
    val bookAuthor: String = "",
    val chapterIndex: Int = 0,
    val chapterPos: Int = 0,
    val chapterName: String = "",
    val selectedText: String = "",
    val content: String = "",
    val tags: String = "",
    val createdAt: Long = 0,
    val updatedAt: Long = 0,
)
