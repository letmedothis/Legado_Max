package io.legado.app.web

import fi.iki.elonen.NanoWSD.WebSocketException
import fi.iki.elonen.NanoWSD.WebSocketFrame.CloseCode
import java.io.EOFException
import java.io.InputStream

/**
 * Checks announced frame lengths before NanoWSD allocates a payload. A fixed buffer replays
 * each header unchanged so NanoWSD still handles protocol validation and unmasking.
 */
internal class BoundedWebSocketInput(
    private val source: InputStream,
    private val messageLimit: Int = 32 * 1024,
    private val onLimitExceeded: (WebSocketException) -> Unit = {},
) : InputStream() {
    private val header = ByteArray(14)
    private var headerSize = 0
    private var headerOffset = 0
    private var remainingPayload = 0
    private var messageSize = 0
    private var fragmentCount = 0

    override fun read(): Int {
        if (!prepareRead()) return -1
        if (headerOffset < headerSize) return header[headerOffset++].toInt() and 0xff
        val value = source.read()
        if (value != -1) remainingPayload--
        return value
    }

    override fun read(bytes: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        if (!prepareRead()) return -1
        if (headerOffset < headerSize) {
            val count = minOf(length, headerSize - headerOffset)
            header.copyInto(bytes, offset, headerOffset, headerOffset + count)
            headerOffset += count
            return count
        }
        val count = source.read(bytes, offset, minOf(length, remainingPayload))
        if (count > 0) remainingPayload -= count
        return count
    }

    override fun close() = source.close()

    private fun prepareRead(): Boolean {
        if (headerOffset < headerSize || remainingPayload > 0) return true
        val first = source.read()
        if (first == -1) return false
        headerOffset = 0
        headerSize = 1
        header[0] = first.toByte()
        val second = readHeaderByte()
        val lengthCode = second and 0x7f
        val lengthBytes = when (lengthCode) {
            126 -> 2
            127 -> 8
            else -> 0
        }
        var length = if (lengthBytes == 0) lengthCode.toLong() else 0L
        repeat(lengthBytes) {
            length = (length shl 8) or readHeaderByte().toLong()
            if (length > messageLimit || length < 0) rejectSize()
        }
        if (length > messageLimit) rejectSize()

        val controlFrame = first and 0x08 != 0
        val finalFrame = first and 0x80 != 0
        if (!controlFrame) {
            messageSize += length.toInt()
            fragmentCount++
            if (messageSize > messageLimit || fragmentCount > 128) rejectSize()
            if (finalFrame) {
                messageSize = 0
                fragmentCount = 0
            }
        }
        if (second and 0x80 != 0) repeat(4) { readHeaderByte() }
        remainingPayload = length.toInt()
        return true
    }

    private fun readHeaderByte(): Int {
        val byte = source.read()
        if (byte == -1) throw EOFException("Incomplete WebSocket header")
        header[headerSize++] = byte.toByte()
        return byte
    }

    private fun rejectSize(): Nothing {
        val error = WebSocketException(CloseCode.MessageTooBig, "WebSocket message is too large")
        onLimitExceeded(error)
        throw error
    }
}
