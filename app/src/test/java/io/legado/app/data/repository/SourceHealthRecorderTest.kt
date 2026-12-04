package io.legado.app.data.repository

import io.legado.app.domain.gateway.SourceHealthGateway
import io.legado.app.domain.model.SourceHealthFailure
import io.legado.app.domain.model.SourceHealthItem
import io.legado.app.domain.model.SourceHealthStage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.fail
import org.junit.Test
import java.io.IOException

class SourceHealthRecorderTest {

    @Test
    fun `records successful stage with elapsed duration`() = runTest {
        val gateway = FakeGateway()
        var now = 100L
        val recorder = SourceHealthRecorder(gateway) { now }

        val result = recorder.record("url", "Source", SourceHealthStage.SEARCH) {
            now = 175L
            "ok"
        }

        assertEquals("ok", result)
        assertEquals(SourceHealthFailure.NONE, gateway.failure)
        assertEquals(75L, gateway.duration)
        assertEquals(SourceHealthStage.SEARCH, gateway.stage)
    }

    @Test
    fun `records classified failure and rethrows original error`() = runTest {
        val gateway = FakeGateway()
        val recorder = SourceHealthRecorder(gateway) { 10L }

        var error: IOException? = null
        try {
            recorder.record("url", "Source", SourceHealthStage.CONTENT) {
                throw IOException("timeout")
            }
            fail("Expected IOException")
        } catch (caught: IOException) {
            error = caught
        }

        assertEquals("timeout", error?.message)
        assertEquals(SourceHealthFailure.NETWORK, gateway.failure)
    }

    @Test
    fun `flow records completion and classified failure`() = runTest {
        val gateway = FakeGateway()
        val recorder = SourceHealthRecorder(gateway)

        val values = recorder.recordFlow("url", "Source", SourceHealthStage.TOC) {
            flowOf(1, 2)
        }.toList()
        assertEquals(listOf(1, 2), values)
        assertEquals(SourceHealthFailure.NONE, gateway.failure)

        try {
            recorder.recordFlow("url", "Source", SourceHealthStage.TOC) {
                flow<Int> { throw IOException("timeout") }
            }.toList()
            fail("Expected IOException")
        } catch (_: IOException) {
            // Expected; the recorder must still persist the classified failure.
        }
        assertEquals(SourceHealthFailure.NETWORK, gateway.failure)
    }

    @Test
    fun `flow early termination after emission counts as success`() = runTest {
        val gateway = FakeGateway()
        val recorder = SourceHealthRecorder(gateway)

        val value = recorder.recordFlow("url", "Source", SourceHealthStage.TOC) {
            flowOf(1, 2)
        }.first()

        assertEquals(1, value)
        assertEquals(SourceHealthFailure.NONE, gateway.failure)
    }

    @Test
    fun `cancellation is not recorded as failure`() = runTest {
        val gateway = FakeGateway()
        val recorder = SourceHealthRecorder(gateway)

        var cancelled = false
        try {
            recorder.record("url", "Source", SourceHealthStage.TOC) {
                throw CancellationException("cancelled")
            }
            fail("Expected CancellationException")
        } catch (_: CancellationException) {
            cancelled = true
        }

        assertEquals(true, cancelled)
        assertNull(gateway.stage)
    }

    private class FakeGateway : SourceHealthGateway {
        var stage: SourceHealthStage? = null
        var failure: SourceHealthFailure? = null
        var duration: Long? = null

        override fun observeAll(): Flow<List<SourceHealthItem>> = flowOf(emptyList())

        override suspend fun record(
            sourceUrl: String,
            sourceName: String,
            stage: SourceHealthStage,
            durationMillis: Long,
            failure: SourceHealthFailure,
            attemptTime: Long,
        ) {
            this.stage = stage
            this.failure = failure
            this.duration = durationMillis
        }

        override suspend fun clear() = Unit
    }
}
