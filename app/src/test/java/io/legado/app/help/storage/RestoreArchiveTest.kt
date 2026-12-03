package io.legado.app.help.storage

import java.io.File
import java.io.IOException
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class RestoreArchiveTest {
    @get:Rule
    val files = TemporaryFolder()

    @Test
    fun stagesLegacyAndNestedFiles() = runTest {
        val archive = archive("bookshelf.json" to "[]", "cache/book/chapter.txt" to "content")
        val destination = files.newFolder()
        RestoreArchive.extract(archive, destination)
        assertEquals("[]", File(destination, "bookshelf.json").readText())
        assertEquals("content", File(destination, "cache/book/chapter.txt").readText())
    }

    @Test
    fun rejectsArchivePathsOutsideTheStagingDirectory() = runTest {
        val destination = files.newFolder()
        val result = runCatching {
            RestoreArchive.extract(archive("../outside.txt" to "sample"), destination)
        }
        assertTrue(result.exceptionOrNull() is IOException)
        assertFalse(File(destination.parentFile, "outside.txt").exists())
    }

    @Test
    fun enforcesTotalExpandedBytesAndEntryCount() = runTest {
        val archive = archive("bookshelf.json" to "[]", "bookmark.json" to "[]")
        val byteLimit = runCatching {
            RestoreArchive.extract(archive, files.newFolder(), maxBytes = 3)
        }
        val entryLimit = runCatching {
            RestoreArchive.extract(archive, files.newFolder(), maxEntries = 1)
        }
        assertTrue(byteLimit.exceptionOrNull() is IOException)
        assertTrue(entryLimit.exceptionOrNull() is IOException)
    }

    private fun archive(vararg entries: Pair<String, String>): File =
        files.newFile().also { file ->
            ZipOutputStream(file.outputStream()).use { zip ->
                entries.forEach { (path, content) ->
                    zip.putNextEntry(ZipEntry(path))
                    zip.write(content.toByteArray())
                    zip.closeEntry()
                }
            }
        }
}
