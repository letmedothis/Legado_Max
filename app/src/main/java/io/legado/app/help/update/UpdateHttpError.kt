package io.legado.app.help.update

import io.legado.app.help.http.text
import okhttp3.Response

/**
 * 把检查更新接口的 HTTP 失败响应转换成可操作的提示。
 */
object UpdateHttpError {
    private const val RATE_LIMIT_BODY_MARKER = "API rate limit exceeded"
    private const val SECONDARY_LIMIT_BODY_MARKER = "You have exceeded a secondary rate limit"

    /**
     * 纯逻辑，便于单测。[body] 为失败响应正文，[nowMillis] 用于判断重置时间是否已过。
     * [rateLimited] 由调用方根据 X-RateLimit-Remaining 判定；GitHub 所有响应都带 Reset 头，
     * 不能只凭 Reset 头就把任意 403 当成限流。
     */
    fun format(
        code: Int,
        resetEpochSeconds: Long?,
        body: String,
        nowMillis: Long,
        rateLimited: Boolean = false,
    ): String {
        if (code == 403 && (rateLimited || resetEpochSeconds != null || looksLikeRateLimit(body))) {
            val time = UpdateErrorHint.rateLimitTime(resetEpochSeconds, nowMillis)
            return if (time != null) {
                "请求过于频繁，请于 $time 后重试"
            } else {
                "请求过于频繁，请稍后再试"
            }
        }
        return "获取新版本出错($code)"
    }

    /**
     * 从响应读取限流信息后关闭响应，避免连接泄漏。
     */
    fun message(response: Response): String {
        val reset = response.header("X-RateLimit-Reset")?.toLongOrNull()
        val exhausted = response.header("X-RateLimit-Remaining") == "0"
        val body = runCatching { response.body.text() }.getOrDefault("")
        val result = format(response.code, reset, body, System.currentTimeMillis(), exhausted)
        response.close()
        return result
    }

    private fun looksLikeRateLimit(body: String): Boolean {
        return body.contains(RATE_LIMIT_BODY_MARKER, ignoreCase = true) ||
            body.contains(SECONDARY_LIMIT_BODY_MARKER, ignoreCase = true)
    }
}
