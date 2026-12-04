package io.legado.app.ui.book.source.health

import io.legado.app.MainDispatcherRule
import io.legado.app.domain.gateway.SourceHealthGateway
import io.legado.app.domain.model.SourceHealthFailure
import io.legado.app.domain.model.SourceHealthItem
import io.legado.app.domain.model.SourceHealthStage
import io.legado.app.domain.model.SourceHealthStageStat
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SourceHealthViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule(StandardTestDispatcher())

    @Test
    fun `filters sources and clears statistics after confirmation`() = runTest(mainDispatcherRule.dispatcher) {
        val gateway = FakeGateway(
            MutableStateFlow(
                listOf(
                    health("https://a", "Alpha", 50),
                    health("https://b", "Beta", 90),
                ),
            ),
        )
        val viewModel = SourceHealthViewModel(gateway)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect {}
        }
        runCurrent()

        viewModel.setQuery("Alpha")
        runCurrent()
        assertEquals(listOf("Alpha"), viewModel.uiState.value.items.map { it.sourceName })

        viewModel.requestClear()
        runCurrent()
        assertTrue(viewModel.uiState.value.showClearConfirm)

        viewModel.confirmClear()
        runCurrent()
        assertEquals(true, gateway.cleared)
        assertEquals(SourceHealthEvent.Cleared, viewModel.events.first())
    }

    private fun health(url: String, name: String, successRate: Int) = SourceHealthItem(
        sourceUrl = url,
        sourceName = name,
        updatedAt = 1,
        stages = mapOf(
            SourceHealthStage.SEARCH to SourceHealthStageStat(
                successCount = successRate,
                failureCount = 100 - successRate,
                lastFailure = SourceHealthFailure.NETWORK,
            ),
        ),
    )

    private class FakeGateway(
        private val items: MutableStateFlow<List<SourceHealthItem>>,
    ) : SourceHealthGateway {
        var cleared = false

        override fun observeAll(): Flow<List<SourceHealthItem>> = items
        override suspend fun record(
            sourceUrl: String,
            sourceName: String,
            stage: SourceHealthStage,
            durationMillis: Long,
            failure: SourceHealthFailure,
            attemptTime: Long,
        ) = Unit
        override suspend fun clear() {
            cleared = true
        }
    }
}
