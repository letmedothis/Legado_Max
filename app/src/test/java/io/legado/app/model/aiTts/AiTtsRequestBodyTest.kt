package io.legado.app.model.aiTts

import io.legado.app.utils.jsonPath
import io.legado.app.utils.readBool
import io.legado.app.utils.readString
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 两家的请求体都与官方文档保持一致，改动接口字段时必须同步这里。
 */
class AiTtsRequestBodyTest {

    @Test
    fun `DeepSeek 请求体字段`() {
        val body = DeepSeekTtsProvider.buildBody("你好", "stella")
        val doc = jsonPath.parse(body)
        assertEquals("你好", doc.readString("$.text"))
        assertEquals("stella", doc.readString("$.voice_id"))
        assertEquals("wav", doc.readString("$.format"))
    }

    @Test
    fun `DeepSeek 请求体正确转义特殊字符`() {
        val text = "他说：\"别过来\"\n第二行"
        val body = DeepSeekTtsProvider.buildBody(text, "tide")
        assertEquals(text, jsonPath.parse(body).readString("$.text"))
    }

    @Test
    fun `MiMo 请求体把正文放在 assistant 消息里`() {
        val body = MiMoTtsProvider.buildBody("晚安，今天辛苦了。", "冰糖")
        val doc = jsonPath.parse(body)
        assertEquals(MiMoTtsProvider.MODEL, doc.readString("$.model"))
        assertEquals("assistant", doc.readString("$.messages[0].role"))
        assertEquals("晚安，今天辛苦了。", doc.readString("$.messages[0].content"))
        assertEquals("冰糖", doc.readString("$.audio.voice"))
        assertEquals("wav", doc.readString("$.audio.format"))
        assertEquals(false, doc.readBool("$.stream"))
    }

    @Test
    fun `MiMo 请求体只有一个消息节点`() {
        val body = MiMoTtsProvider.buildBody("测试", "mimo_default")
        val doc = jsonPath.parse(body)
        val messages = doc.read<List<*>>("$.messages")
        assertEquals(1, messages.size)
    }
}
