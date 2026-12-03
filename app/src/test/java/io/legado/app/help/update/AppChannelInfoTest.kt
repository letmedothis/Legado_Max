package io.legado.app.help.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 渠道文案的语义：每个 flavor 都要有可辨识的名称，测试渠道要提示风险。
 */
class AppChannelInfoTest {

    @Test
    fun `every variant has a distinct non-empty label`() {
        val labels = AppVariant.entries.map { AppChannelInfo.channelLabelOf(it) }
        assertEquals(AppVariant.entries.size, labels.toSet().size)
        assertTrue(labels.all { it.isNotBlank() })
    }

    @Test
    fun `official variant is not beta`() {
        assertFalse(AppVariant.OFFICIAL.isBeta())
    }

    @Test
    fun `all three beta variants are beta`() {
        assertTrue(AppVariant.BETA_RELEASE.isBeta())
        assertTrue(AppVariant.BETA_LEGACY.isBeta())
        assertTrue(AppVariant.BETA_COEXIST.isBeta())
    }
}
