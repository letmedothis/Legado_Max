package io.legado.app.utils

import io.legado.app.model.debug.DebugCategory
import io.legado.app.model.debug.DebugEvent
import java.io.File
import java.net.URI
import java.util.concurrent.TimeUnit

/** Only structural network and stack information is eligible for diagnostics. */
internal object SafeDiagnostics {
    private fun host(url: String): String = runCatching {
        URI(url).host ?: "?"
    }.getOrDefault("?")

    fun failure(operation: String, url: String, error: Throwable): String =
        "$operation ${host(url)} ${error.javaClass.simpleName}"

    fun head(url: String, status: Int, length: String?): String {
        val bytes = length?.toLongOrNull()?.takeIf { it >= 0 }
        return "HEAD ${host(url)} $status" + (bytes?.let { " Content-Length=$it" } ?: "")
    }

    private val networkData = Regex(
        """(?i)https?://|(?:authorization|cookie|password|token|api[_-]?key)["']?\s*[:=]|bearer\s+"""
    )

    /** 调试界面保留原事件，复制或导出网络记录时只提供排错所需的结构化字段。 */
    fun forExport(event: DebugEvent): DebugEvent {
        val network = event.category == DebugCategory.NETWORK || event.url != null ||
            event.requestHeaders != null || event.cookies != null
        fun clean(value: String): String = if (networkData.containsMatchIn(value)) "[redacted]" else value
        return event.copy(
            message = if (network) "HTTP" else clean(event.message),
            url = event.url?.let(::host),
            sourceUrl = event.sourceUrl?.let(::host),
            sourceName = if (network) null else event.sourceName?.let(::clean),
            method = event.method?.takeIf { it in httpMethods },
            detail = when {
                event.throwable != null -> preview(stack(event.throwable))
                network -> null
                else -> event.detail?.let(::clean)
            },
            throwable = null,
            requestHeaders = null,
            cookies = null,
            userAgent = null,
            traceId = null,
            requestId = null,
            dialogName = null,
            tags = if (network) emptyMap() else event.tags.mapValues { clean(it.value) },
        )
    }

    private val httpMethods = setOf("GET", "POST", "PUT", "DELETE", "PATCH", "HEAD", "OPTIONS")

    const val MAX_CHARS = 32_000
    private val maxAge = TimeUnit.DAYS.toMillis(7)
    private val errorClass = Regex("""(?:Caused by: |Suppressed: )?[\w.$]+(?:Exception|Error|Throwable)(?=:|$)""")
    private val frame = Regex("""at [\w.$<>-]+\((?:[\w.$-]+(?::\d+)?|Native Method|Unknown Source)\)""")
    private val version = Regex("""(?:SDK_INT|versionCode)=\d+""")

    /** 只收集异常类型和调用栈，避免构建包含请求、文件路径和用户内容的异常消息。 */
    fun report(error: Throwable, sdk: Int, versionCode: Long): String =
        preview("SDK_INT=$sdk\nversionCode=$versionCode\n${stack(error)}")

    private fun stack(error: Throwable): String = buildString {
        generateSequence(error) { it.cause }.take(16).forEachIndexed { index, cause ->
            if (index > 0) append("Caused by: ")
            appendLine(cause.javaClass.name)
            for (entry in cause.stackTrace) {
                if (length >= MAX_CHARS) break
                appendLine("    at $entry")
            }
        }
    }

    // Older logs may include arbitrary exception messages, paths and device data.
    fun preview(report: String): String = report.lineSequence().mapNotNull { raw ->
        val line = raw.trim()
        when {
            version.matches(line) -> line
            frame.matches(line) -> "    $line"
            else -> errorClass.matchAt(line, 0)?.value
        }
    }.joinToString("\n").take(MAX_CHARS)

    fun prune(dir: File, now: Long, budget: Long = 2L * 1024 * 1024) {
        var used = 0L
        dir.listFiles()?.filter { it.isFile && it.name.startsWith("crash-") && it.extension == "log" }
            ?.sortedByDescending { it.lastModified() }?.forEach {
                if (it.lastModified() <= now - maxAge || it.length() > budget - used) {
                    check(it.delete() || !it.exists()) { "Failed to remove old crash log" }
                } else {
                    used += it.length()
                }
            }
    }
}
