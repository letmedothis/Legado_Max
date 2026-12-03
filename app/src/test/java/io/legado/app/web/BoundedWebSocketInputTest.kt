package io.legado.app.web

import fi.iki.elonen.NanoWSD.WebSocketException
import fi.iki.elonen.NanoWSD.WebSocketFrame.CloseCode
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class BoundedWebSocketInputTest {
    @Test
    fun forwardsSmallMessagesAndControlFramesBetweenFragments() {
        val bytes = byteArrayOf(0x01, 1, 10, 0x89.toByte(), 0, 0x80.toByte(), 1, 20)
        val input = BoundedWebSocketInput(bytes.inputStream(), messageLimit = 2)
        assertArrayEquals(bytes, input.readBytes())
    }

    @Test
    fun rejectsFragmentedMessagesOverTheBudgetBeforeReadingTheNextPayload() {
        val source = byteArrayOf(0x01, 1, 10, 0x80.toByte(), 2, 20, 21).inputStream()
        val input = BoundedWebSocketInput(source, messageLimit = 2)
        val failure = assertThrows(WebSocketException::class.java) { input.readBytes() }
        assertEquals(CloseCode.MessageTooBig, failure.code)
        assertEquals(2, source.available())
    }
}
