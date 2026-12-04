package io.legado.app.ui.book.readRecord

import io.legado.app.MainDispatcherRule
import io.legado.app.domain.gateway.WeeklyReadingGateway
import io.legado.app.domain.model.WeeklyReadingReport
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

@OptIn(ExperimentalCoroutinesApi::class)
class WeeklyReportViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule(StandardTestDispatcher())

    @Test
    fun `week navigation and retry reload the selected week`() = runTest(mainDispatcherRule.dispatcher) {
        val gateway = FakeGateway()
        val viewModel = WeeklyReportViewModel(gateway, ZoneId.of("Asia/Shanghai"))
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect {}
        }
        runCurrent()
        val initial = viewModel.weekStart.value

        viewModel.showPreviousWeek()
        runCurrent()
        assertEquals(initial.minusWeeks(1), gateway.lastWeek)

        viewModel.showNextWeek()
        runCurrent()
        assertEquals(initial, gateway.lastWeek)

        val countBeforeRetry = gateway.observeCount
        viewModel.retry()
        runCurrent()
        assertEquals(countBeforeRetry + 1, gateway.observeCount)
    }

    private class FakeGateway : WeeklyReadingGateway {
        var lastWeek: LocalDate? = null
        var observeCount = 0

        override fun observeWeek(weekStart: LocalDate, zoneId: ZoneId): Flow<WeeklyReadingReport> {
            lastWeek = weekStart
            observeCount++
            return flowOf(
                WeeklyReadingReport(
                    weekStart = weekStart,
                    totalDurationMillis = 0,
                    totalWords = 0,
                    activeDays = 0,
                    bookCount = 0,
                    dailyDurations = emptyMap(),
                    sourceDurations = emptyMap(),
                    timeSlotDurations = emptyMap(),
                    topBooks = emptyList(),
                ),
            )
        }
    }
}
