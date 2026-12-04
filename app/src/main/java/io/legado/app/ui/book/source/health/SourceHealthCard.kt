package io.legado.app.ui.book.source.health

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import io.legado.app.R
import io.legado.app.domain.model.SourceHealthFailure
import io.legado.app.domain.model.SourceHealthItem
import io.legado.app.domain.model.SourceHealthStage
import io.legado.app.domain.model.SourceHealthStageStat
import io.legado.app.ui.theme.AppDimens
import io.legado.app.ui.theme.composePanelShape
import io.legado.app.utils.formatReadDuration
import java.text.DateFormat
import java.util.Date

@Composable
fun SourceHealthCard(
    item: SourceHealthItem,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = composePanelShape(),
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(
            modifier = Modifier.padding(AppDimens.screenPadding),
            verticalArrangement = Arrangement.spacedBy(AppDimens.manageRowSpacing),
        ) {
            Text(
                text = item.sourceName,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = item.sourceUrl,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = stringResource(R.string.source_health_success_rate, item.successRate),
                    style = MaterialTheme.typography.titleMedium,
                    color = if (item.successRate >= 80) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.error
                    },
                )
                Text(
                    text = stringResource(R.string.source_health_total_requests, item.totalCount),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            SourceHealthStage.values().forEach { stage ->
                StageRow(stage = stage, stat = item.stages[stage] ?: SourceHealthStageStat())
            }
        }
    }
}

@Composable
private fun StageRow(
    stage: SourceHealthStage,
    stat: SourceHealthStageStat,
) {
    val context = LocalContext.current
    Column(verticalArrangement = Arrangement.spacedBy(AppDimens.manageCardTitleSpacing)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(text = stringResource(stageLabelRes(stage)), style = MaterialTheme.typography.bodyMedium)
            Text(
                text = stringResource(R.string.source_health_stage_rate, stat.successRate, stat.totalCount),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(
            text = stringResource(
                R.string.source_health_stage_detail,
                formatReadDuration(context, stat.averageDurationMillis),
                stringResource(failureLabelRes(stat.lastFailure)),
                if (stat.lastAttemptTime > 0L) {
                    DateFormat.getDateTimeInstance().format(Date(stat.lastAttemptTime))
                } else {
                    stringResource(R.string.source_health_never)
                },
            ),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private fun stageLabelRes(stage: SourceHealthStage): Int = when (stage) {
    SourceHealthStage.SEARCH -> R.string.source_health_stage_search
    SourceHealthStage.INFO -> R.string.source_health_stage_info
    SourceHealthStage.TOC -> R.string.source_health_stage_toc
    SourceHealthStage.CONTENT -> R.string.source_health_stage_content
}

private fun failureLabelRes(failure: SourceHealthFailure): Int = when (failure) {
    SourceHealthFailure.NONE -> R.string.source_health_failure_none
    SourceHealthFailure.NETWORK -> R.string.source_health_failure_network
    SourceHealthFailure.AUTH -> R.string.source_health_failure_auth
    SourceHealthFailure.RULE -> R.string.source_health_failure_rule
    SourceHealthFailure.EMPTY -> R.string.source_health_failure_empty
    SourceHealthFailure.UNKNOWN -> R.string.source_health_failure_unknown
}
