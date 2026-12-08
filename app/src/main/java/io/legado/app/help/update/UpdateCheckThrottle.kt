package io.legado.app.help.update

/**
 * 检查更新的冷却策略，用于避免用户反复点击耗尽 GitHub 匿名接口配额。
 */
object UpdateCheckThrottle {
    const val SUCCESS_COOLDOWN_MS = 30 * 60 * 1000L
    const val FAILURE_COOLDOWN_MS = 5 * 60 * 1000L

    /**
     * [lastAttemptMillis] 为 0 表示从未检查过，此时允许发起。
     * 有失败缓存时用较短冷却，让用户更快重试。
     */
    fun shouldRequest(nowMillis: Long, lastAttemptMillis: Long, hasCachedFailure: Boolean): Boolean {
        if (lastAttemptMillis <= 0) return true
        // 设备时钟回拨时宁可暂缓请求，也不重复消耗匿名接口配额
        if (nowMillis < lastAttemptMillis) return false
        val cooldown = if (hasCachedFailure) FAILURE_COOLDOWN_MS else SUCCESS_COOLDOWN_MS
        return nowMillis - lastAttemptMillis >= cooldown
    }
}
