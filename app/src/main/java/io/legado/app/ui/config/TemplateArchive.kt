package io.legado.app.ui.config

import java.io.BufferedInputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

internal class TemplateArchiveTooLarge : IOException()

/** A document provider may expose only a numeric ID instead of the filename. */
internal fun BufferedInputStream.isTemplateZip(name: String?): Boolean {
    if (name?.endsWith(".zip", ignoreCase = true) == true) return true
    mark(4)
    val zip = read() == 0x50 && read() == 0x4B && read() == 3 && read() == 4
    reset()
    return zip
}

/** Each import owns its compressed archive until the importer completes or is cancelled. */
internal suspend fun <T> withTemplateArchive(
    directory: File,
    input: InputStream,
    limit: Long = 32L * 1024 * 1024,
    consume: suspend (File) -> T
): T {
    val file = File.createTempFile("share_note_", ".tmp", directory)
    try {
        file.outputStream().use { output ->
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            var size = 0L
            while (true) {
                currentCoroutineContext().ensureActive()
                val count = input.read(buffer)
                if (count < 0) break
                size += count
                if (size > limit) throw TemplateArchiveTooLarge()
                output.write(buffer, 0, count)
            }
        }
        currentCoroutineContext().ensureActive()
        return consume(file)
    } finally {
        file.delete()
    }
}
