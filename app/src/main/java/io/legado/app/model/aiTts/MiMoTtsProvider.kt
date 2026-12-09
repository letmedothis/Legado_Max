package io.legado.app.model.aiTts

import io.legado.app.help.http.newCallResponse
import io.legado.app.utils.GSON
import io.legado.app.utils.jsonPath
import io.legado.app.utils.readString
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody

/**
 * 小米 MiMo 语音合成：OpenAI 兼容的 `POST /v1/chat/completions`。
 *
 * 待合成文本必须放在 `role=assistant` 的消息里，响应是 JSON，
 * 音频在 `choices[0].message.audio.data`（base64 的 wav）。
 */
class MiMoTtsProvider(
    override val apiKey: String,
    override val voice: String
) : AiTtsProvider {

    override val engine: AiTtsEngine = AiTtsEngine.MiMo

    override suspend fun synthesize(text: String): ByteArray {
        if (apiKey.isBlank()) {
            throw AiTtsException("未配置接口密钥")
        }
        checkText(text)
        val body = buildBody(text, voice)
        val response = AiTtsHttp.client.newCallResponse {
            url(engine.endpoint)
            header("Authorization", "Bearer $apiKey")
            header("Accept", "application/json")
            post(body.toRequestBody(JSON_MEDIA_TYPE))
        }
        response.use { resp ->
            if (!resp.isSuccessful) {
                throw AiTtsHttp.httpError(resp.code, resp.body.string())
            }
            AiTtsHttp.checkResponseSize(resp.body.contentLength())
            currentCoroutineContext().ensureActive()
            return parseAudio(resp.body.string())
        }
    }

    private fun checkText(text: String) {
        if (text.isBlank()) {
            throw AiTtsException("朗读文本为空")
        }
        if (text.length > engine.maxTextChars) {
            throw AiTtsException(
                "段落过长（${text.length} 字），超过 MiMo 单次合成上限 ${engine.maxTextChars} 字"
            )
        }
    }

    companion object {

        const val MODEL = "mimo-v2.5-tts"

        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

        fun buildBody(text: String, voice: String): String {
            val messages = listOf(
                mapOf(
                    "role" to "assistant",
                    "content" to text
                )
            )
            return GSON.toJson(
                mapOf(
                    "model" to MODEL,
                    "messages" to messages,
                    "audio" to mapOf(
                        "format" to "wav",
                        "voice" to voice
                    ),
                    "stream" to false
                )
            )
        }

        /**
         * 从 MiMo 的 JSON 响应里取出 base64 音频并解码。
         */
        fun parseAudio(json: String): ByteArray {
            val document = runCatching { jsonPath.parse(json) }.getOrElse {
                throw AiTtsException("响应不是合法的 JSON")
            }
            document.readString("$.error.message")?.takeIf { it.isNotBlank() }?.let {
                throw AiTtsException("MiMo 返回错误：$it")
            }
            val data = document.readString("$.choices[0].message.audio.data")
                ?: throw AiTtsException("响应中没有音频数据")
            val base64 = data.substringAfter("base64,", data)
                .filterNot { it.isWhitespace() }
            if (base64.isEmpty()) {
                throw AiTtsException("音频数据为空")
            }
            return AiTtsBase64.decodeOrNull(base64) ?: throw AiTtsException("音频数据解码失败")
        }
    }
}
