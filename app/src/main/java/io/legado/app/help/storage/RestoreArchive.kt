package io.legado.app.help.storage

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.CRC32
import java.util.zip.ZipFile

/** Extracts a verified archive into the restore operation's private staging directory. */
internal object RestoreArchive {
    const val MAX_SOURCE_BYTES = 16L * 1024 * 1024 * 1024
    private const val MAX_EXPANDED_BYTES = 32L * 1024 * 1024 * 1024
    private const val MAX_STRUCTURED_ENTRY_BYTES = 32L * 1024 * 1024
    private const val MAX_ENTRIES = 250_000

    suspend fun extract(
        archive: File,
        directory: File,
        maxBytes: Long = MAX_EXPANDED_BYTES,
        maxEntries: Int = MAX_ENTRIES,
    ) {
        val context = currentCoroutineContext()
        val root = directory.canonicalFile
        ZipFile(archive).use { zip ->
            if (zip.size() !in 1..maxEntries) throw IOException("备份的文件数量超出限制")
            val seen = HashSet<String>()
            var remaining = maxBytes
            for (entry in zip.entries()) {
                context.ensureActive()
                val name = entry.name.removeSuffix("/")
                if (name.split('/').any { it.isEmpty() || it == "." || it == ".." } ||
                    name.any { it == '\\' || it == ':' || it.isISOControl() } ||
                    !seen.add(name)
                ) {
                    throw IOException("备份含无效或重复路径")
                }
                val target = File(root, name)
                if (target.canonicalFile != target) throw IOException("备份路径超出暂存目录")
                if (entry.isDirectory) {
                    createDirectory(target)
                    continue
                }
                if (entry.size < 0 || entry.size > remaining) throw IOException("备份解压大小超出限制")
                if ('/' !in name && (target.extension == "json" || target.extension == "xml") &&
                    entry.size > MAX_STRUCTURED_ENTRY_BYTES
                ) {
                    throw IOException("备份数据条目的大小超出限制")
                }
                createDirectory(checkNotNull(target.parentFile))
                val crc = CRC32()
                val size = zip.getInputStream(entry).use { input ->
                    target.outputStream().buffered().use { output ->
                        copyWithin(input, output, entry.size, crc)
                    }
                }
                if (size != entry.size || crc.value != entry.crc) {
                    throw IOException("备份条目的内容校验失败")
                }
                remaining -= size
            }
        }
    }

    suspend fun copyWithin(
        input: InputStream,
        output: OutputStream,
        limit: Long,
        crc: CRC32? = null,
    ): Long {
        val context = currentCoroutineContext()
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        var size = 0L
        while (true) {
            context.ensureActive()
            val count = input.read(buffer)
            if (count < 0) return size
            size += count
            if (size > limit) throw IOException("备份文件大小超出限制")
            crc?.update(buffer, 0, count)
            output.write(buffer, 0, count)
        }
    }

    private fun createDirectory(directory: File) {
        if (!directory.isDirectory && !directory.mkdirs()) throw IOException("无法创建恢复暂存目录")
    }
}
