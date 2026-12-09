package io.legado.app.model.aiTts

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * MiMo 的非流式响应是 JSON + base64 音频，解析失败必须转成可读的 [AiTtsException]，
 * 不能把半截数据交给播放器。
 */
class MiMoTtsResponseTest {

    private fun response(data: String): String {
        return """{"choices":[{"message":{"audio":{"data":"$data"}}}]}"""
    }

    @Test
    fun `解析 base64 音频`() {
        val bytes = MiMoTtsProvider.parseAudio(response("AQIDBA=="))
        assertArrayEquals(byteArrayOf(1, 2, 3, 4), bytes)
    }

    @Test
    fun `兼容 data url 前缀与换行空白`() {
        val bytes = MiMoTtsProvider.parseAudio(
            response("data:audio/wav;base64," + "AQID\nBA==")
        )
        assertArrayEquals(byteArrayOf(1, 2, 3, 4), bytes)
    }

    @Test
    fun `缺少音频字段时报错`() {
        val error = assertThrows(AiTtsException::class.java) {
            MiMoTtsProvider.parseAudio("""{"choices":[{"message":{}}]}""")
        }
        assertTrue(error.userMessage.contains("音频"))
    }

    @Test
    fun `服务端错误信息优先展示`() {
        val error = assertThrows(AiTtsException::class.java) {
            MiMoTtsProvider.parseAudio("""{"error":{"message":"invalid api key"}}""")
        }
        assertTrue(error.userMessage.contains("invalid api key"))
    }

    @Test
    fun `非法 base64 报错`() {
        assertThrows(AiTtsException::class.java) {
            MiMoTtsProvider.parseAudio(response("!!!!"))
        }
    }

    @Test
    fun `非 JSON 响应报错`() {
        assertThrows(AiTtsException::class.java) {
            MiMoTtsProvider.parseAudio("<html>bad gateway</html>")
        }
    }
}
