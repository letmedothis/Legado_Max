package io.legado.app.model

import io.legado.app.data.entities.readRecord.ReadRecordSession
import io.legado.app.data.entities.readRecord.ReadRecordSource
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReadSessionIdleTest {
    @Test
    fun longGapEndsTextSessionButNotPlaybackSession() {
        val session = ReadRecordSession(startTime = 0L, endTime = 120_000L)
        val nextMorning = 43_200_000L

        assertTrue(session.hasTextReadingGap(nextMorning))
        assertFalse(session.hasTextReadingGap(660_000L))
        assertTrue(session.hasTextReadingGap(720_000L))
        assertFalse(session.copy(source = ReadRecordSource.AUDIO.name).hasTextReadingGap(nextMorning))
    }
}
