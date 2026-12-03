package io.legado.app.model.analyzeRule

import io.legado.app.model.analyzeRule.AnalyzeRule.Mode
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * [AnalyzeRule.splitSourceRule] 的纯解析语义。
 *
 * 这是搜索/发现/详情/目录/正文所有规则进入执行前的第一道切分，
 * 切错会直接导致"规则明明写对了却取不到内容"。
 */
class AnalyzeRuleSplitSourceRuleTest {

    private val analyzeRule = AnalyzeRule()

    @Test
    fun `empty rule yields no segments`() {
        assertEquals(emptyList<Any>(), analyzeRule.splitSourceRule(null))
        assertEquals(emptyList<Any>(), analyzeRule.splitSourceRule(""))
    }

    @Test
    fun `plain selector is one default segment`() {
        val rules = analyzeRule.splitSourceRule(".book-name")
        assertEquals(1, rules.size)
        assertEquals(Mode.Default, rules[0].mode)
        assertEquals(".book-name", rules[0].rule)
    }

    @Test
    fun `xpath prefix switches mode`() {
        val rules = analyzeRule.splitSourceRule("@XPath://h1/text()")
        assertEquals(1, rules.size)
        assertEquals(Mode.XPath, rules[0].mode)
        assertEquals("//h1/text()", rules[0].rule)
    }

    @Test
    fun `at-at prefix is stripped to default mode`() {
        val rules = analyzeRule.splitSourceRule("@@.title")
        assertEquals(1, rules.size)
        assertEquals(Mode.Default, rules[0].mode)
        assertEquals(".title", rules[0].rule)
    }

    @Test
    fun `segments are split around js blocks`() {
        val rules = analyzeRule.splitSourceRule(".title@js:return 'x'")
        assertEquals(2, rules.size)
        assertEquals(Mode.Default, rules[0].mode)
        assertEquals(Mode.Js, rules[1].mode)
    }
}
