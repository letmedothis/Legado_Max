package io.legado.app.model.aiTts

import io.legado.app.constant.PreferKey
import io.legado.app.lib.dialogs.SelectItem
import io.legado.app.utils.GSON
import io.legado.app.utils.StringUtils
import io.legado.app.utils.fromJsonObject
import io.legado.app.utils.getPrefString
import io.legado.app.utils.putPrefString
import splitties.init.appCtx

/**
 * AI 朗读配置：引擎解析与偏好读写。
 *
 * 密钥沿用项目既有做法直接存 [io.legado.app.utils.defaultSharedPreferences]，
 * 与 WebDAV 密码同级，不额外加密、不写数据库。
 */
object AiTtsConfig {

    /**
     * 从朗读引擎选择值里解析 AI 引擎；系统 TTS（JSON SelectItem）与规则 id（纯数字）返回 null。
     */
    fun engineOf(ttsEngine: String?): AiTtsEngine? {
        if (ttsEngine.isNullOrBlank()) {
            return null
        }
        if (StringUtils.isNumeric(ttsEngine)) {
            return null
        }
        val value = GSON.fromJsonObject<SelectItem<String>>(ttsEngine).getOrNull()?.value
            ?: ttsEngine.takeIf { it.startsWith(AiTtsEngine.VALUE_PREFIX) }
        return AiTtsEngine.byValue(value)
    }

    fun apiKey(engine: AiTtsEngine): String {
        return appCtx.getPrefString(PreferKey.aiTtsApiKeyPrefix + engine.id).orEmpty()
    }

    fun voice(engine: AiTtsEngine): String {
        val saved = appCtx.getPrefString(PreferKey.aiTtsVoicePrefix + engine.id)
        return saved?.takeIf { voiceId -> engine.voices.any { it.id == voiceId } }
            ?: engine.defaultVoiceId
    }

    fun save(engine: AiTtsEngine, apiKey: String?, voice: String?) {
        appCtx.putPrefString(PreferKey.aiTtsApiKeyPrefix + engine.id, apiKey?.trim().orEmpty())
        val voiceId = voice?.takeIf { id -> engine.voices.any { it.id == id } }
            ?: engine.defaultVoiceId
        appCtx.putPrefString(PreferKey.aiTtsVoicePrefix + engine.id, voiceId)
    }

    fun providerOf(
        engine: AiTtsEngine,
        key: String = apiKey(engine),
        voiceId: String = voice(engine)
    ): AiTtsProvider {
        return when (engine) {
            AiTtsEngine.DeepSeek -> DeepSeekTtsProvider(key, voiceId)
            AiTtsEngine.MiMo -> MiMoTtsProvider(key, voiceId)
        }
    }
}
