package io.legado.app.domain.gateway

import io.legado.app.domain.model.BookNoteItem
import kotlinx.coroutines.flow.Flow

interface BookNoteGateway {
    fun observeAll(): Flow<List<BookNoteItem>>
    fun observeByBook(bookName: String, bookAuthor: String): Flow<List<BookNoteItem>>
    fun search(query: String): Flow<List<BookNoteItem>>
    suspend fun getById(id: Long): BookNoteItem?
    suspend fun save(note: BookNoteItem): Long
    suspend fun delete(id: Long)
}
