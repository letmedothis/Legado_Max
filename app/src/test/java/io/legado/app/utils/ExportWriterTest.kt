package io.legado.app.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.IOException

class ExportWriterTest {
    @get:Rule val folder = TemporaryFolder()

    @Test fun createMissingDirectoryBeforeWriting() {
        val file = folder.root.resolve("new/book.zip")
        writeExport(file) { it.write(7) }
        assertEquals(7, file.inputStream().use { it.read() })
    }

    @Test fun interruptedWritePreservesOriginalAndRemovesTemporaryFile() {
        val file = folder.newFile("book.txt").apply { writeText("old") }
        val failure = runCatching {
            writeExport(file) {
                it.write(1)
                throw IOException("disk full")
            }
        }
        assertTrue(failure.exceptionOrNull() is IOException)
        assertEquals("old", file.readText())
        assertEquals(listOf(file), folder.root.listFiles()!!.toList())
    }

    @Test fun verifiedWriteReplacesOriginal() {
        val file = folder.newFile("book.txt").apply { writeText("old") }
        writeExport(file) { it.write("new".toByteArray()) }
        assertEquals("new", file.readText())
    }

    @Test fun copyNamePreservesExtension() {
        assertEquals("a.b (1).json", exportCopyName("a.b.json", 1))
        assertEquals("book (2)", exportCopyName("book", 2))
    }
}
