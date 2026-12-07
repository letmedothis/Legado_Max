package io.legado.app.data.repository

import io.legado.app.data.dao.BookNoteDao
import io.legado.app.data.entities.BookNote
import io.legado.app.domain.gateway.BookNoteGateway
import io.legado.app.domain.model.BookNoteItem
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class BookNoteRepository(
    private val dao: BookNoteDao,
    private val nowProvider: () -> Long = System::currentTimeMillis,
) : BookNoteGateway {

    override fun observeAll(): Flow<List<BookNoteItem>> =
        dao.observeAll().map { notes -> notes.map { it.toDomain() } }

    override fun observeByBook(bookName: String, bookAuthor: String): Flow<List<BookNoteItem>> =
        dao.observeByBook(bookName, bookAuthor).map { notes -> notes.map { it.toDomain() } }

    override fun search(query: String): Flow<List<BookNoteItem>> =
        dao.search(query).map { notes -> notes.map { it.toDomain() } }

    override suspend fun getById(id: Long): BookNoteItem? = dao.getById(id)?.toDomain()

    override suspend fun save(note: BookNoteItem): Long {
        val now = nowProvider()
        val entity = note.toEntity().copy(
            createdAt = note.createdAt.takeIf { it > 0L } ?: now,
            updatedAt = now,
        )
        return if (entity.id == 0L) {
            dao.insert(entity)
        } else {
            dao.update(entity)
            entity.id
        }
    }

    override suspend fun delete(id: Long) {
        dao.getById(id)?.let { dao.delete(it) }
    }

    private fun BookNote.toDomain() = BookNoteItem(
        id = id,
        bookUrl = bookUrl,
        bookName = bookName,
        bookAuthor = bookAuthor,
        chapterIndex = chapterIndex,
        chapterPos = chapterPos,
        chapterName = chapterName,
        selectedText = selectedText,
        content = content,
        tags = tags.split(',', '，').map(String::trim).filter(String::isNotEmpty),
        createdAt = createdAt,
        updatedAt = updatedAt,
    )

    private fun BookNoteItem.toEntity() = BookNote(
        id = id,
        bookUrl = bookUrl,
        bookName = bookName,
        bookAuthor = bookAuthor,
        chapterIndex = chapterIndex,
        chapterPos = chapterPos,
        chapterName = chapterName,
        selectedText = selectedText,
        content = content,
        tags = tags.map(String::trim).filter(String::isNotEmpty).joinToString(","),
        createdAt = createdAt,
        updatedAt = updatedAt,
    )
}
