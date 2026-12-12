package io.legado.app.model.aiTts

/**
 * AI 朗读不可恢复的错误（密钥无效、限流、响应异常等）。
 *
 * 播放服务遇到它应当立即暂停并提示用户，而不是像网络抖动那样静音降级重试。
 */
class AiTtsException(val userMessage: String, cause: Throwable? = null) :
    Exception(userMessage, cause)

interface AiTtsProvider {

    val engine: AiTtsEngine

    val voice: String

    val apiKey: String

    /** 参与朗读音频缓存文件名，换音色即换缓存。 */
    val cacheKey: String get() = "ai:${engine.id}:$voice"

    val isConfigured: Boolean get() = apiKey.isNotBlank()

    /**
     * 合成一段文本，返回 wav 字节。
     */
    suspend fun synthesize(text: String): ByteArray
}
