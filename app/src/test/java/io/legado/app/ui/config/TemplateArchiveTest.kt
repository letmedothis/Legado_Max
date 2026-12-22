package io.legado.app.ui.config

import java.io.ByteArrayInputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class TemplateArchiveTest {
    @get:Rule val temporary = TemporaryFolder()

    @Test
    fun recognizesOpaqueContentUrisWithoutConsumingHeader() {
        val bytes = byteArrayOf(0x50, 0x4b, 3, 4, 1)
        val input = bytes.inputStream().buffered()
        assertTrue(input.isTemplateZip("42"))
        assertArrayEquals(bytes, input.readBytes())
        assertFalse("<html>".byteInputStream().buffered().isTemplateZip("42"))
    }

    @Test
    fun acceptsShortReadsAtLimitAndAlwaysCleansUp() = runTest {
        val bytes = ByteArray(100) { it.toByte() }
        val input = object : ByteArrayInputStream(bytes) {
            override fun read(b: ByteArray, off: Int, len: Int) = super.read(b, off, minOf(len, 7))
            override fun available() = 0
        }
        withTemplateArchive(temporary.root, input, 100) { file ->
            assertArrayEquals(bytes, file.readBytes())
        }
        assertTrue(temporary.root.listFiles()!!.isEmpty())
    }

    @Test
    fun rejectsOversizeAndCleansUpOnCancellation() = runTest {
        try {
            withTemplateArchive(temporary.root, ByteArray(101).inputStream(), 100) { error("unexpected") }
            error("missing limit")
        } catch (_: TemplateArchiveTooLarge) {
            assertTrue(temporary.root.listFiles()!!.isEmpty())
        }
        try {
            withTemplateArchive(temporary.root, ByteArray(3).inputStream()) { throw CancellationException() }
            error("missing cancellation")
        } catch (_: CancellationException) {
            assertTrue(temporary.root.listFiles()!!.isEmpty())
        }
    }
}
