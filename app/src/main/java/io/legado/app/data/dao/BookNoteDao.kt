package io.legado.app.data.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import io.legado.app.data.entities.BookNote
import kotlinx.coroutines.flow.Flow

@Dao
interface BookNoteDao {

    @get:Query("SELECT * FROM book_notes ORDER BY updatedAt DESC")
    val all: List<BookNote>

    @get:Query("SELECT COUNT(*) FROM book_notes")
    val count: Int

    @Query("SELECT * FROM book_notes ORDER BY updatedAt DESC")
    fun observeAll(): Flow<List<BookNote>>

    @Query(
        "SELECT * FROM book_notes WHERE bookName = :bookName AND bookAuthor = :bookAuthor " +
            "ORDER BY chapterIndex, chapterPos, updatedAt DESC"
    )
    fun observeByBook(bookName: String, bookAuthor: String): Flow<List<BookNote>>

    @Query(
        "SELECT * FROM book_notes WHERE bookName LIKE '%' || :query || '%' " +
            "OR bookAuthor LIKE '%' || :query || '%' OR chapterName LIKE '%' || :query || '%' " +
            "OR selectedText LIKE '%' || :query || '%' OR content LIKE '%' || :query || '%' " +
            "OR tags LIKE '%' || :query || '%' ORDER BY updatedAt DESC"
    )
    fun search(query: String): Flow<List<BookNote>>

    @Query("SELECT * FROM book_notes WHERE id = :id")
    suspend fun getById(id: Long): BookNote?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(note: BookNote): Long

    @Update
    suspend fun update(note: BookNote)

    @Delete
    suspend fun delete(note: BookNote)

    @Query("DELETE FROM book_notes")
    suspend fun deleteAll()
}
