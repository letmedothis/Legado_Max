package io.legado.app.ui.book.readRecord

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.legado.app.R
import io.legado.app.ui.book.readRecord.components.WeeklyDistributionCard
import io.legado.app.ui.book.readRecord.components.WeeklySummaryCard
import io.legado.app.ui.book.readRecord.components.WeeklyTopBooksCard
import io.legado.app.ui.theme.AppDimens
import io.legado.app.ui.widget.components.AppPageTopBar
import io.legado.app.ui.widget.components.AppScaffold
import io.legado.app.ui.widget.components.navigationBarBottomInset
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WeeklyReportScreen(
    viewModel: WeeklyReportViewModel,
    onBackClick: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val weekStart by viewModel.weekStart.collectAsStateWithLifecycle()
    val locale = LocalLocale.current.platformLocale
    val dateFormatter = DateTimeFormatter.ofPattern("MM/dd", locale)

    AppScaffold(
        topBar = {
            AppPageTopBar(
                title = stringResource(R.string.weekly_report_title),
                subtitle = stringResource(
                    R.string.weekly_report_week_range,
                    weekStart.format(dateFormatter),
                    weekStart.plusDays(6).format(dateFormatter),
                ),
                onBackClick = onBackClick,
                actions = {
                    IconButton(onClick = viewModel::showPreviousWeek) {
                        Icon(
                            Icons.Filled.ChevronLeft,
                            contentDescription = stringResource(R.string.weekly_report_previous_week),
                        )
                    }
                    IconButton(onClick = viewModel::showCurrentWeek) {
                        Icon(
                            Icons.Default.Refresh,
                            contentDescription = stringResource(R.string.weekly_report_current_week),
                        )
                    }
                    IconButton(onClick = viewModel::showNextWeek) {
                        Icon(
                            Icons.Filled.ChevronRight,
                            contentDescription = stringResource(R.string.weekly_report_next_week),
                        )
                    }
                },
            )
        },
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues),
            contentAlignment = Alignment.Center,
        ) {
            val report = state.report
            when {
                state.isLoading -> CircularProgressIndicator()
                state.errorMessage != null -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = state.errorMessage.orEmpty(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                    TextButton(onClick = viewModel::retry) {
                        Text(stringResource(R.string.retry))
                    }
                }
                report == null || report.totalDurationMillis == 0L -> Text(
                    text = stringResource(R.string.weekly_report_empty),
                    style = MaterialTheme.typography.bodyMedium,
                )
                else -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            start = AppDimens.screenPadding,
                            end = AppDimens.screenPadding,
                            top = AppDimens.cardSpacing,
                            bottom = AppDimens.screenPadding + navigationBarBottomInset,
                        ),
                        verticalArrangement = Arrangement.spacedBy(AppDimens.cardSpacing),
                    ) {
                        item(key = "summary") {
                            WeeklySummaryCard(report = report)
                        }
                        item(key = "daily") {
                            WeeklyDistributionCard(
                                title = stringResource(R.string.weekly_report_daily_distribution),
                                rows = report.dailyDurations.entries.map { (date, duration) ->
                                    date.dayOfWeek.getDisplayName(
                                        java.time.format.TextStyle.SHORT,
                                        locale,
                                    ) to duration
                                },
                            )
                        }
                        item(key = "sources") {
                            WeeklyDistributionCard(
                                title = stringResource(R.string.weekly_report_source_distribution),
                                rows = listOf("TEXT", "MANGA", "AUDIO", "VIDEO").mapNotNull { source ->
                                    val duration = report.sourceDurations[source] ?: return@mapNotNull null
                                    stringResource(sourceLabelRes(source)) to duration
                                },
                            )
                        }
                        item(key = "timeSlots") {
                            WeeklyDistributionCard(
                                title = stringResource(R.string.weekly_report_time_slot_distribution),
                                rows = report.timeSlotDurations.entries.map { (slot, duration) ->
                                    stringResource(slotLabelRes(slot)) to duration
                                },
                            )
                        }
                        items(report.topBooks, key = { "${it.bookName}|${it.bookAuthor}|${it.source}" }) { book ->
                            WeeklyTopBooksCard(book = book)
                        }
                    }
                }
            }
        }
    }
}

private fun sourceLabelRes(source: String): Int = when (source) {
    "MANGA" -> R.string.weekly_report_source_manga
    "AUDIO" -> R.string.weekly_report_source_audio
    "VIDEO" -> R.string.weekly_report_source_video
    else -> R.string.weekly_report_source_text
}

private fun slotLabelRes(slot: io.legado.app.domain.model.WeeklyTimeSlot): Int = when (slot) {
    io.legado.app.domain.model.WeeklyTimeSlot.NIGHT -> R.string.weekly_report_slot_night
    io.legado.app.domain.model.WeeklyTimeSlot.MORNING -> R.string.weekly_report_slot_morning
    io.legado.app.domain.model.WeeklyTimeSlot.DAY -> R.string.weekly_report_slot_day
    io.legado.app.domain.model.WeeklyTimeSlot.EVENING -> R.string.weekly_report_slot_evening
}
