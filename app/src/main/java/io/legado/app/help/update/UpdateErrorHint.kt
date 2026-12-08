package io.legado.app.help.update

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * 把 GitHub 限流重置时间转换成用户可理解的本地时间。
 */
object UpdateErrorHint {
    private val resetTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

    /**
     * [resetEpochSeconds] 为 GitHub `X-RateLimit-Reset` 的 Unix 秒。
     * 缺失或已经过去时返回 null，调用方应改用不带具体时间的提示。
     */
    fun rateLimitTime(resetEpochSeconds: Long?, nowMillis: Long): String? {
        val resetSeconds = resetEpochSeconds ?: return null
        val resetMillis = resetSeconds * 1000
        if (resetMillis <= nowMillis) return null
        return Instant.ofEpochMilli(resetMillis)
            .atZone(ZoneId.systemDefault())
            .format(resetTimeFormatter)
    }
}
