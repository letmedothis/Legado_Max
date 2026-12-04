package io.legado.app.ui.book.readRecord.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.legado.app.R
import io.legado.app.ui.book.readRecord.ReadingCalendarMonth
import io.legado.app.utils.formatReadDuration
import java.time.Month
import java.time.format.TextStyle

@Composable
internal fun ReadingYearCalendarGrid(
    months: List<ReadingCalendarMonth>,
    mode: HeatmapMode,
    onMonthSelected: (Int) -> Unit,
) {
    val context = LocalContext.current
    val locale = LocalLocale.current.platformLocale
    val values = months.map {
        if (mode == HeatmapMode.COUNT) {
            it.count
        } else if (it.duration > 0L) {
            ((it.duration - 1L) / 60_000L + 1L).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
        } else {
            0
        }
    }
    val maxValue = (values.maxOrNull() ?: 0).coerceAtLeast(1)
    val times = stringResource(R.string.rr_heatmap_times)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        months.indices.chunked(3).forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                row.forEach { index ->
                    val month = months[index]
                    val value = values[index]
                    val textColor = heatmapTextColor(value, maxValue, isCurrentMonth = true, isSelected = false)
                    Surface(
                        onClick = { onMonthSelected(index + 1) },
                        modifier = Modifier.weight(1f).heightIn(min = 64.dp),
                        color = heatmapCellColor(value, maxValue, isCurrentMonth = true, isSelected = false),
                        shape = RoundedCornerShape(8.dp),
                    ) {
                        Column(
                            modifier = Modifier.padding(8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Text(
                                text = Month.of(index + 1).getDisplayName(TextStyle.SHORT, locale),
                                style = MaterialTheme.typography.labelLarge,
                                color = textColor,
                            )
                            Text(
                                text = if (mode == HeatmapMode.COUNT) "${month.count}$times" else {
                                    formatReadDuration(context, month.duration)
                                },
                                textAlign = TextAlign.Center,
                                style = MaterialTheme.typography.bodySmall,
                                color = textColor,
                            )
                        }
                    }
                }
            }
        }
    }
}
