package io.legado.app.domain.model

import org.junit.Assert.assertEquals
import org.junit.Test

class SourceVersionRuleTest {

    private val earlier = 1_000L
    private val later = 2_000L

    @Test
    fun `compares update time from the incoming side`() {
        assertEquals(SourceVersionRelation.NEWER, SourceVersionRule.relation(later, earlier))
        assertEquals(SourceVersionRelation.OLDER, SourceVersionRule.relation(earlier, later))
        assertEquals(SourceVersionRelation.SAME, SourceVersionRule.relation(later, later))
    }

    @Test
    fun `missing update time is unknown instead of a guess`() {
        assertEquals(SourceVersionRelation.UNKNOWN, SourceVersionRule.relation(0, later))
        assertEquals(SourceVersionRelation.UNKNOWN, SourceVersionRule.relation(later, 0))
        assertEquals(SourceVersionRelation.UNKNOWN, SourceVersionRule.relation(0, 0))
        assertEquals(SourceVersionRelation.UNKNOWN, SourceVersionRule.relation(-1, later))
    }
}
