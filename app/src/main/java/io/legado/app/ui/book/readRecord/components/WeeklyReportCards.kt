package io.legado.app.ui.book.readRecord.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import io.legado.app.R
import io.legado.app.domain.model.WeeklyBookReport
import io.legado.app.domain.model.WeeklyReadingReport
import io.legado.app.ui.theme.AppDimens
import io.legado.app.ui.theme.composeActionShape
import io.legado.app.ui.theme.composePanelShape
import io.legado.app.utils.formatReadDuration

@Composable
fun WeeklySummaryCard(report: WeeklyReadingReport) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = composePanelShape(),
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(
            modifier = Modifier.padding(AppDimens.screenPadding),
            verticalArrangement = Arrangement.spacedBy(AppDimens.cardSpacing),
        ) {
            Text(
                text = formatReadDuration(LocalContext.current, report.totalDurationMillis),
                style = MaterialTheme.typography.headlineMedium,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(AppDimens.screenPadding),
            ) {
                SummaryMetric(
                    label = stringResource(R.string.rr_active_days),
                    value = stringResource(R.string.weekly_report_days_value, report.activeDays),
                    modifier = Modifier.weight(1f),
                )
                SummaryMetric(
                    label = stringResource(R.string.rr_books_read),
                    value = stringResource(R.string.weekly_report_books_value, report.bookCount),
                    modifier = Modifier.weight(1f),
                )
                SummaryMetric(
                    label = stringResource(R.string.rr_read_words),
                    value = stringResource(R.string.weekly_report_words_value, report.totalWords),
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
fun WeeklyDistributionCard(
    title: String,
    rows: List<Pair<String, Long>>,
) {
    val visibleRows = rows.filter { it.second > 0L }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = composePanelShape(),
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(
            modifier = Modifier.padding(AppDimens.screenPadding),
            verticalArrangement = Arrangement.spacedBy(AppDimens.cardSpacing),
        ) {
            Text(text = title, style = MaterialTheme.typography.titleMedium)
            if (visibleRows.isEmpty()) {
                Text(
                    text = stringResource(R.string.weekly_report_no_data),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                val maxDuration = visibleRows.maxOf { it.second }
                visibleRows.forEach { (label, duration) ->
                    DistributionRow(
                        label = label,
                        durationMillis = duration,
                        fraction = duration.toFloat() / maxDuration.toFloat(),
                    )
                }
            }
        }
    }
}

@Composable
fun WeeklyTopBooksCard(book: WeeklyBookReport) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = composePanelShape(),
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(
            modifier = Modifier.padding(AppDimens.screenPadding),
            verticalArrangement = Arrangement.spacedBy(AppDimens.manageCardTitleSpacing),
        ) {
            Text(text = book.bookName, style = MaterialTheme.typography.titleMedium)
            Text(
                text = book.bookAuthor,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = formatReadDuration(LocalContext.current, book.durationMillis),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@Composable
private fun SummaryMetric(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        Text(text = value, style = MaterialTheme.typography.titleMedium)
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun DistributionRow(
    label: String,
    durationMillis: Long,
    fraction: Float,
) {
    Column(verticalArrangement = Arrangement.spacedBy(AppDimens.manageRowSpacing)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(text = label, style = MaterialTheme.typography.bodyMedium)
            Text(
                text = formatReadDuration(LocalContext.current, durationMillis),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(AppDimens.weeklyBarHeight)
                .background(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = composeActionShape(),
                ),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction.coerceIn(0f, 1f))
                    .height(AppDimens.weeklyBarHeight)
                    .background(
                        color = MaterialTheme.colorScheme.primary,
                        shape = composeActionShape(),
                    ),
            )
        }
    }
}
