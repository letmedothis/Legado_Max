package io.legado.app.model

import io.legado.app.data.entities.readRecord.ReadRecordSource
import io.legado.app.data.entities.readRecord.ReadRecordSession
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackReadSessionTrackerTest {

    @Test
    fun timedStopLeavesNoTimeBetweenBackgroundAudioAndTextReadingOfTheSameBook() {
        val saved = mutableListOf<ReadRecordSession>()
        val recorder = ReadSessionBuffer { saved.add(it) }
        val tracker = PlaybackReadSessionTracker(
            source = ReadRecordSource.AUDIO.name,
            isEnabled = { true },
            sessionProvider = { PlaybackReadSession("device", "book", "author", "chapter") },
            sink = object : PlaybackReadSessionSink {
                override fun start(session: PlaybackReadSession, now: Long) {
                    recorder.onReadStart(session.deviceId, session.bookName, session.bookAuthor,
                        session.chapterTitle, session.source, now)
                }

                override fun tick(session: PlaybackReadSession, now: Long) {
                    recorder.onReadTick(session.deviceId, session.bookName, session.bookAuthor,
                        session.chapterTitle, session.source, now = now)
                }

                override fun flush() = recorder.flush()
            },
        )
        val start = 12 * 3_600_000L
        val timedStop = start + 30 * 60_000L
        val later = 18 * 3_600_000L
        val end = later + 30 * 60_000L

        tracker.start(start)
        tracker.flush(timedStop)
        tracker.flush(later)
        recorder.onReadStart("device", "book", "author", "chapter", now = later)
        for (minute in 5..30 step 5) {
            recorder.onReadTick("device", "book", "author", "chapter", now = later + minute * 60_000L)
        }
        recorder.flush()

        val audio = saved.filter { it.source == ReadRecordSource.AUDIO.name }
        val text = saved.filter { it.source == ReadRecordSource.TEXT.name }
        assertEquals(start, audio.minOf { it.startTime })
        assertEquals(timedStop, audio.maxOf { it.endTime })
        assertEquals(later, text.minOf { it.startTime })
        assertEquals(end, text.maxOf { it.endTime })
        assertEquals(60 * 60_000L, saved.sumOf { it.endTime - it.startTime })
    }

    @Test
    fun startTickAndFlushUseAudioSourceAndCloseTheSession() {
        val sink = FakePlaybackReadSessionSink()
        val tracker = PlaybackReadSessionTracker(
            source = ReadRecordSource.AUDIO.name,
            isEnabled = { true },
            sessionProvider = {
                PlaybackReadSession(
                    deviceId = "device",
                    bookName = "book",
                    bookAuthor = "author",
                    chapterTitle = "chapter",
                )
            },
            sink = sink,
        )

        tracker.start(now = 1_000L)
        tracker.tick(now = 2_000L)
        tracker.flush(now = 3_000L)

        assertEquals(listOf(1_000L), sink.starts.map { it.second })
        assertEquals(listOf(2_000L, 3_000L), sink.ticks.map { it.second })
        assertEquals(ReadRecordSource.AUDIO.name, sink.starts.single().first.source)
        assertEquals(1, sink.flushCount)
    }

    @Test
    fun disabledRecordingDoesNotEmitEvents() {
        val sink = FakePlaybackReadSessionSink()
        val tracker = PlaybackReadSessionTracker(
            source = ReadRecordSource.AUDIO.name,
            isEnabled = { false },
            sessionProvider = {
                PlaybackReadSession("device", "book", "author", "chapter")
            },
            sink = sink,
        )

        tracker.start(now = 1_000L)
        tracker.tick(now = 2_000L)
        tracker.flush(now = 3_000L)

        assertTrue(sink.starts.isEmpty())
        assertTrue(sink.ticks.isEmpty())
        assertEquals(0, sink.flushCount)
    }

    @Test
    fun disablingRecordingAfterStartClosesTheActiveSession() {
        val sink = FakePlaybackReadSessionSink()
        var enabled = true
        val tracker = PlaybackReadSessionTracker(
            source = ReadRecordSource.AUDIO.name,
            isEnabled = { enabled },
            sessionProvider = {
                PlaybackReadSession("device", "book", "author", "chapter")
            },
            sink = sink,
        )

        tracker.start(now = 1_000L)
        enabled = false
        tracker.flush(now = 2_000L)

        assertTrue(sink.ticks.isEmpty())
        assertEquals(1, sink.flushCount)
    }

    @Test
    fun missingBookDoesNotFlushAnotherPlaybackSession() {
        val sink = FakePlaybackReadSessionSink()
        val tracker = PlaybackReadSessionTracker(
            source = ReadRecordSource.AUDIO.name,
            isEnabled = { true },
            sessionProvider = { null },
            sink = sink,
        )

        tracker.flush(now = 3_000L)

        assertTrue(sink.ticks.isEmpty())
        assertEquals(0, sink.flushCount)
    }

    private class FakePlaybackReadSessionSink : PlaybackReadSessionSink {
        val starts = mutableListOf<Pair<PlaybackReadSession, Long>>()
        val ticks = mutableListOf<Pair<PlaybackReadSession, Long>>()
        var flushCount = 0

        override fun start(session: PlaybackReadSession, now: Long) {
            starts += session to now
        }

        override fun tick(session: PlaybackReadSession, now: Long) {
            ticks += session to now
        }

        override fun flush() {
            flushCount++
        }
    }
}
