package io.legado.app.model.aiTts

import io.legado.app.help.http.newCallResponse
import io.legado.app.utils.GSON
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody

/**
 * DeepSeek 语音合成：`POST https://api.deepseek.com/v1/tools/tts`，直接返回 `audio/wav`。
 *
 * 官方不支持调节语速，也不支持中断后续传，因此只做一次性合成。
 */
class DeepSeekTtsProvider(
    override val apiKey: String,
    override val voice: String
) : AiTtsProvider {

    override val engine: AiTtsEngine = AiTtsEngine.DeepSeek

    override suspend fun synthesize(text: String): ByteArray {
        if (apiKey.isBlank()) {
            throw AiTtsException("未配置接口密钥")
        }
        checkText(text)
        val body = buildBody(text, voice)
        val response = AiTtsHttp.client.newCallResponse {
            url(engine.endpoint)
            header("Authorization", "Bearer $apiKey")
            header("Accept", "audio/wav")
            post(body.toRequestBody(JSON_MEDIA_TYPE))
        }
        response.use { resp ->
            if (!resp.isSuccessful) {
                throw AiTtsHttp.httpError(resp.code, resp.body.string())
            }
            val contentType = resp.header("Content-Type").orEmpty()
            if (!contentType.startsWith("audio/")) {
                // 出错时服务端也可能 200 + JSON 错误体，这里统一按错误处理。
                val detail = resp.body.string().trim().take(300)
                throw AiTtsException(
                    if (detail.isEmpty()) "响应不是音频" else "响应不是音频：$detail"
                )
            }
            AiTtsHttp.checkResponseSize(resp.body.contentLength())
            currentCoroutineContext().ensureActive()
            return resp.body.bytes()
        }
    }

    private fun checkText(text: String) {
        if (text.isBlank()) {
            throw AiTtsException("朗读文本为空")
        }
        if (text.length > engine.maxTextChars) {
            throw AiTtsException(
                "段落过长（${text.length} 字），超过 DeepSeek 单次合成上限 ${engine.maxTextChars} 字"
            )
        }
    }

    companion object {

        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

        fun buildBody(text: String, voice: String): String {
            return GSON.toJson(
                mapOf(
                    "text" to text,
                    "voice_id" to voice,
                    "format" to "wav"
                )
            )
        }
    }
}
