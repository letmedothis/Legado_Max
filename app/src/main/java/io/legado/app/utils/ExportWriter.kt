package io.legado.app.utils

import android.content.Context
import androidx.documentfile.provider.DocumentFile
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.zip.CRC32
import java.util.zip.CheckedOutputStream

internal fun exportCopyName(name: String, index: Int): String {
    val dot = name.lastIndexOf('.').takeIf { it > 0 } ?: name.length
    return name.take(dot) + " ($index)" + name.drop(dot)
}

private fun verifiedWrite(
    openOutput: () -> OutputStream,
    openInput: () -> InputStream,
    write: (OutputStream) -> Unit,
) {
    val checksum = CRC32()
    CheckedOutputStream(openOutput(), checksum).buffered().use(write)
    val actual = CRC32()
    openInput().use { input ->
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            actual.update(buffer, 0, count)
        }
    }
    check(checksum.value == actual.value)
}

/** 先验证同目录临时文件。无法原子替换时改用独立副本，不覆盖原文件。 */
internal fun writeExport(target: File, write: (OutputStream) -> Unit): File {
    val dir = requireNotNull(target.parentFile)
    check(dir.isDirectory || dir.mkdirs())
    val temp = File.createTempFile("export-", ".tmp", dir)
    try {
        verifiedWrite({ temp.outputStream() }, { temp.inputStream() }, write)
        return try {
            Files.move(
                temp.toPath(), target.toPath(),
                StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING
            ).toFile()
        } catch (_: AtomicMoveNotSupportedException) {
            var copy = target
            var index = 1
            while (copy.exists()) copy = File(dir, exportCopyName(target.name, index++))
            Files.move(temp.toPath(), copy.toPath()).toFile()
        }
    } finally {
        temp.delete()
    }
}

/** SAF 无通用原子替换能力。始终新建文档，失败只清理本次新建的文件。 */
internal fun writeExport(
    context: Context,
    dir: DocumentFile,
    name: String,
    write: (OutputStream) -> Unit,
): DocumentFile {
    val files = dir.listFiles()
    val names = files.mapNotNull { it.name }.toSet()
    var copy = name
    var index = 1
    while (copy in names) copy = exportCopyName(name, index++)
    val mime = if (copy.endsWith(".zip", ignoreCase = true)) "application/zip" else "application/octet-stream"
    val document = checkNotNull(dir.createFile(mime, copy))
    check(files.none { it.uri == document.uri })
    try {
        verifiedWrite(
            { checkNotNull(context.contentResolver.openOutputStream(document.uri)) },
            { checkNotNull(context.contentResolver.openInputStream(document.uri)) },
            write,
        )
        return document
    } catch (e: Exception) {
        if (!document.delete()) e.addSuppressed(java.io.IOException("Failed to remove partial export"))
        throw e
    }
}
