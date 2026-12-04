package io.legado.app.ui.book.readRecord

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.legado.app.R
import io.legado.app.constant.AppConst
import io.legado.app.data.entities.readRecord.ReadRecord
import io.legado.app.lib.theme.eInkGrayscale

@Composable
internal fun SameNameMergeDialog(
    merge: SameNameMerge,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    val candidates = merge.candidates
    AlertDialog(
        modifier = Modifier.eInkGrayscale(),
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.rr_merge_same_name)) },
        text = {
            when {
                candidates == null -> CircularProgressIndicator()
                candidates.isEmpty() -> Text(stringResource(R.string.rr_no_merge_candidates))
                else -> Column(
                    modifier = Modifier.heightIn(max = 280.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(stringResource(R.string.rr_merge_history_scope, mergeRecordLabel(merge.target)))
                    candidates.forEach { record ->
                        Text(mergeRecordLabel(record))
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm, enabled = !candidates.isNullOrEmpty()) {
                Text(stringResource(R.string.rr_merge), color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        },
    )
}

@Composable
private fun mergeRecordLabel(record: ReadRecord): String {
    val author = record.bookAuthor.ifBlank { stringResource(R.string.rr_unknown_author) }
    val device = if (record.deviceId == AppConst.androidId) {
        stringResource(R.string.rr_merge_this_device)
    } else {
        stringResource(R.string.rr_merge_other_device, record.deviceId.takeLast(6))
    }
    return "${record.bookName} · $author · $device"
}
