package io.legado.app.model.aiTts

import io.legado.app.lib.dialogs.SelectItem
import io.legado.app.utils.GSON
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * AI 朗读引擎解析：引擎选择值既要兼容 SelectItem JSON，也要兼容裸 `ai:` 值，
 * 且不能把系统 TTS 名或在线朗读规则 id 误判成 AI 引擎。
 */
class AiTtsEngineTest {

    @Test
    fun `解析 ai 前缀的引擎值`() {
        assertEquals(AiTtsEngine.DeepSeek, AiTtsEngine.byValue("ai:deepseek"))
        assertEquals(AiTtsEngine.MiMo, AiTtsEngine.byValue("ai:mimo"))
    }

    @Test
    fun `未知或非法引擎值返回 null`() {
        assertNull(AiTtsEngine.byValue(null))
        assertNull(AiTtsEngine.byValue(""))
        assertNull(AiTtsEngine.byValue("deepseek"))
        assertNull(AiTtsEngine.byValue("ai:"))
        assertNull(AiTtsEngine.byValue("ai:unknown"))
    }

    @Test
    fun `从 SelectItem JSON 中选择值解析引擎`() {
        val ttsEngine = GSON.toJson(SelectItem("DeepSeek AI朗读", "ai:deepseek"))
        assertEquals(AiTtsEngine.DeepSeek, AiTtsConfig.engineOf(ttsEngine))
    }

    @Test
    fun `裸引擎值也能解析`() {
        assertEquals(AiTtsEngine.MiMo, AiTtsConfig.engineOf("ai:mimo"))
    }

    @Test
    fun `系统 TTS 与规则 id 不会被误判为 AI 引擎`() {
        assertNull(AiTtsConfig.engineOf(null))
        assertNull(AiTtsConfig.engineOf(""))
        assertNull(AiTtsConfig.engineOf("com.iflytek.speechcloud"))
        assertNull(AiTtsConfig.engineOf("-100"))
        assertNull(AiTtsConfig.engineOf("123456"))
        assertNull(
            AiTtsConfig.engineOf(GSON.toJson(SelectItem("系统默认", "")))
        )
        assertNull(
            AiTtsConfig.engineOf(
                GSON.toJson(SelectItem("讯飞语音", "com.iflytek.speechcloud"))
            )
        )
    }

    @Test
    fun `默认音色在音色列表内`() {
        AiTtsEngine.entries.forEach { engine ->
            assertNotNull(
                "引擎 ${engine.id} 的默认音色不在列表内",
                engine.voices.firstOrNull { it.id == engine.defaultVoiceId }
            )
        }
    }

    @Test
    fun `缓存键包含引擎与音色`() {
        val provider = AiTtsConfig.providerOf(
            AiTtsEngine.DeepSeek,
            key = "test-key",
            voiceId = "tide"
        )
        assertEquals("ai:deepseek:tide", provider.cacheKey)
        assertEquals(AiTtsEngine.DeepSeek, provider.engine)
        assertEquals("tide", provider.voice)
    }

    @Test
    fun `没有密钥时视为未配置`() {
        val unconfigured = AiTtsConfig.providerOf(AiTtsEngine.MiMo, key = "", voiceId = "冰糖")
        assertEquals(false, unconfigured.isConfigured)
        val configured = AiTtsConfig.providerOf(AiTtsEngine.MiMo, key = "k", voiceId = "冰糖")
        assertEquals(true, configured.isConfigured)
    }
}
