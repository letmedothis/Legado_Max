package io.legado.app.model.aiTts

import androidx.annotation.StringRes
import io.legado.app.R
import splitties.init.appCtx

/**
 * AI 朗读音色，[id] 为官方接口里的音色标识，[label] 仅用于界面展示。
 */
data class AiTtsVoice(val id: String, val label: String)

/**
 * 仅适配 DeepSeek 与小米 MiMo 两家 TTS。
 *
 * 引擎选择沿用 [io.legado.app.lib.dialogs.SelectItem] 的 value 字段，格式为 `ai:<id>`，
 * 与系统 TTS 引擎名、在线朗读规则 id（纯数字）区分开。
 */
enum class AiTtsEngine(
    val id: String,
    @StringRes private val titleRes: Int,
    val endpoint: String,
    val voices: List<AiTtsVoice>,
    val defaultVoiceId: String,
    /** 单次合成的安全字数上限，超过后 provider 直接报错，避免被服务端拒绝。 */
    val maxTextChars: Int
) {

    DeepSeek(
        id = "deepseek",
        titleRes = R.string.ai_tts_engine_deepseek,
        endpoint = "https://api.deepseek.com/v1/tools/tts",
        voices = listOf(
            AiTtsVoice("stella", "海星（stella）"),
            AiTtsVoice("tide", "暗潮（tide）")
        ),
        defaultVoiceId = "stella",
        // 官方限制单请求 10000 计费字符（汉字算 2 个），保守取一半。
        maxTextChars = 4000
    ),

    MiMo(
        id = "mimo",
        titleRes = R.string.ai_tts_engine_mimo,
        endpoint = "https://api.xiaomimimo.com/v1/chat/completions",
        voices = listOf(
            AiTtsVoice("mimo_default", "MiMo 默认（mimo_default）"),
            AiTtsVoice("冰糖", "冰糖（女声）"),
            AiTtsVoice("茉莉", "茉莉（女声）"),
            AiTtsVoice("苏打", "苏打（男声）"),
            AiTtsVoice("白桦", "白桦（男声）"),
            AiTtsVoice("Mia", "Mia（英文女声）"),
            AiTtsVoice("Chloe", "Chloe（英文女声）"),
            AiTtsVoice("Milo", "Milo（英文男声）"),
            AiTtsVoice("Dean", "Dean（英文男声）")
        ),
        defaultVoiceId = "mimo_default",
        maxTextChars = 4000
    );

    val title: String get() = appCtx.getString(titleRes)

    val value: String get() = VALUE_PREFIX + id

    fun voiceLabel(voiceId: String): String {
        return voices.firstOrNull { it.id == voiceId }?.label ?: voiceId
    }

    companion object {

        const val VALUE_PREFIX = "ai:"

        fun byId(id: String?): AiTtsEngine? = entries.firstOrNull { it.id == id }

        fun byValue(value: String?): AiTtsEngine? {
            if (value.isNullOrEmpty() || !value.startsWith(VALUE_PREFIX)) {
                return null
            }
            return byId(value.substring(VALUE_PREFIX.length))
        }
    }
}
