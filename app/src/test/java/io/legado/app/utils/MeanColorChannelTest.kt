package io.legado.app.utils

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * [meanColorChannel] 的溢出保护：Color.rgb 不截断，通道值 256 会回绕成近黑色。
 * 回归场景：纯白/近白背景图的平均色被算成深色，状态栏图标与背景色判定一起翻车。
 */
class MeanColorChannelTest {

    @Test
    fun `纯白通道保持在 255`() {
        assertEquals(255, meanColorChannel(255))
    }

    @Test
    fun `近白通道加偏置后截到 255 而不是溢出`() {
        // 253 + 3 = 256，旧实现会回绕进相邻通道，结果接近 0
        assertEquals(255, meanColorChannel(253))
    }

    @Test
    fun `普通浅色仍加原有偏置`() {
        assertEquals(243, meanColorChannel(240))
    }

    @Test
    fun `纯黑加偏置后不为 0`() {
        // 0 表示"背景平均色未知"，纯黑不能落进哨兵值
        assertEquals(3, meanColorChannel(0))
    }
}
