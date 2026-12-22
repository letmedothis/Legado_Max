package io.legado.app.model.localBook

import java.io.InputStream
import java.nio.charset.Charset

private const val DETECTION_BYTES = 512_000

/** Replay the sample through the same reader so a split multibyte character stays intact. */
internal fun readMarkdownSource(
    input: InputStream,
    charset: Charset?,
    detect: (ByteArray) -> Charset
): String {
    val stream = input.buffered()
    val encoding = charset ?: run {
        stream.mark(DETECTION_BYTES)
        val sample = ByteArray(DETECTION_BYTES)
        var length = 0
        while (length < sample.size) {
            val count = stream.read(sample, length, sample.size - length)
            if (count < 0) break
            length += count
        }
        stream.reset()
        detect(if (length == sample.size) sample else sample.copyOf(length))
    }
    // Skip the BOM before building the document so the prefix never forces another full copy.
    return stream.bufferedReader(encoding).use { reader ->
        reader.mark(1)
        if (reader.read() != '\uFEFF'.code) reader.reset()
        reader.readText()
    }
}
