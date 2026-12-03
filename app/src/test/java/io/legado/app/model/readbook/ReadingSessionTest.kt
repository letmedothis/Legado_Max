package io.legado.app.model.readbook

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * [wordsDelta] 的语义：同章增量、跨章重置、位置回退按 0 计。
 *
 * 这是从 ReadBook god object 抽出的可独立验证的纯逻辑；
 * 状态机改动必须有测试（docs/project-rules/testing.md §2）。
 */
class ReadingSessionTest {

    @Test
    fun `same chapter counts forward movement only`() {
        assertEquals(12L, wordsDelta(3, 120, 3, 108))
    }

    @Test
    fun `rewind within chapter is clamped to zero`() {
        assertEquals(0L, wordsDelta(3, 90, 3, 108))
    }

    @Test
    fun `chapter switch counts only current chapter progress`() {
        assertEquals(5L, wordsDelta(4, 5, 3, 1080))
    }

    @Test
    fun `negative initial position is clamped to zero`() {
        assertEquals(0L, wordsDelta(0, -7, -1, 0))
    }
}
