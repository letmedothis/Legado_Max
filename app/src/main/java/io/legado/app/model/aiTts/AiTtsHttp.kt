package io.legado.app.model.aiTts

import io.legado.app.help.http.okHttpClient
import io.legado.app.utils.jsonPath
import io.legado.app.utils.readString
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

/**
 * AI 朗读共用的 HTTP 基础设施。
 *
 * 只在这里派生 client：不污染全局 [okHttpClient] 的超时配置，也不允许每个请求 new 一个 client。
 */
object AiTtsHttp {

    private const val MAX_RESPONSE_BYTES = 20L * 1024 * 1024

    /**
     * 长文本合成可能超过全局 client 的 60s callTimeout，这里单独放宽；
     * connect/write/read 仍显式设置，避免挂死。
     */
    val client: OkHttpClient by lazy {
        okHttpClient.newBuilder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .readTimeout(120, TimeUnit.SECONDS)
            .callTimeout(300, TimeUnit.SECONDS)
            .build()
    }

    fun checkResponseSize(contentLength: Long) {
        if (contentLength > MAX_RESPONSE_BYTES) {
            throw AiTtsException("响应音频过大（${contentLength / 1024 / 1024}MB）")
        }
    }

    /**
     * 把 HTTP 错误映射成可读提示，优先取服务端 `$.error.message`。
     */
    fun httpError(code: Int, body: String): AiTtsException {
        val serverMessage = runCatching { jsonPath.parse(body).readString("$.error.message") }
            .getOrNull()
            ?.takeIf { it.isNotBlank() }
        val reason = when (code) {
            400 -> "请求被拒绝（文本为空或未通过内容审核）"
            401, 403 -> "接口密钥无效或没有权限"
            404 -> "接口地址不存在"
            429 -> "请求过于频繁，请稍后重试"
            in 500..599 -> "服务繁忙，请稍后重试"
            else -> "请求失败（HTTP $code）"
        }
        val detail = serverMessage ?: body.trim().take(300).takeIf { it.isNotEmpty() }
        return AiTtsException(if (detail != null) "$reason：$detail" else reason)
    }
}
