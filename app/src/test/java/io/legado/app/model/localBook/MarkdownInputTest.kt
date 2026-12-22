package io.legado.app.model.localBook

import java.io.ByteArrayInputStream
import org.junit.Assert.assertEquals
import org.junit.Test

class MarkdownInputTest {
    @Test
    fun detectsOnceAndReplaysPartialMultibyteCharacterOnShortReads() {
        val text = "\uFEFF" + "a".repeat(511996) + "汉字\r\n# 第二章"
        val stream = object : ByteArrayInputStream(text.toByteArray()) {
            override fun read(b: ByteArray, off: Int, len: Int) = super.read(b, off, minOf(17, len))
            override fun available() = 0
        }
        val result = readMarkdownSource(stream, null) {
            assertEquals(512000, it.size)
            Charsets.UTF_8
        }
        assertEquals(text.drop(1), result)
    }

    @Test
    fun explicitCharsetBypassesDetection() {
        val text = "标题\n正文"
        val source = text.toByteArray(Charsets.UTF_16LE).inputStream()
        assertEquals(text, readMarkdownSource(source, Charsets.UTF_16LE) { error("unexpected") })
    }
}
