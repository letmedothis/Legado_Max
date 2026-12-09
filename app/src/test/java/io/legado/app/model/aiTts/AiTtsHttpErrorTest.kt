package io.legado.app.model.aiTts

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * HTTP 错误要能直接给用户看：优先展示服务端 `error.message`，没有时按状态码给中文提示。
 */
class AiTtsHttpErrorTest {

    @Test
    fun `401 提示密钥无效`() {
        val error = AiTtsHttp.httpError(401, "")
        assertTrue(error.userMessage.contains("密钥"))
    }

    @Test
    fun `429 提示限流`() {
        val error = AiTtsHttp.httpError(
            429,
            """{"error":{"message":"too many requests"}}"""
        )
        assertTrue(error.userMessage.contains("频繁"))
        assertTrue(error.userMessage.contains("too many requests"))
    }

    @Test
    fun `5xx 提示服务繁忙`() {
        val error = AiTtsHttp.httpError(503, "upstream error")
        assertTrue(error.userMessage.contains("繁忙"))
        assertTrue(error.userMessage.contains("upstream error"))
    }

    @Test
    fun `额外字段不影响错误解析`() {
        val error = AiTtsHttp.httpError(
            400,
            """{"error":{"code":"content_filter","message":"Content Exists Risk"}}"""
        )
        assertTrue(error.userMessage.contains("Content Exists Risk"))
    }

    @Test
    fun `空响应体只用状态码文案`() {
        val error = AiTtsHttp.httpError(500, "")
        assertEquals("服务繁忙，请稍后重试", error.userMessage)
    }
}
