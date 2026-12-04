package io.legado.app.ui.book.readRecord

import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import io.legado.app.R
import io.legado.app.data.entities.readRecord.ReadRecordSessionDisplay
import io.legado.app.lib.theme.eInkGrayscale

@Composable
internal fun TimelineTrimDialog(
    target: ReadRecordSessionDisplay,
    onDismiss: () -> Unit,
    onConfirm: (Long) -> Unit,
) {
    val session = target.session
    val maxMinutes = (session.endTime - session.startTime - 1L) / 60_000L
    var input by rememberSaveable(session.id) { mutableStateOf("") }
    val minutes = input.toLongOrNull()
    val valid = minutes != null && minutes in 1L..maxMinutes
    AlertDialog(
        modifier = Modifier.eInkGrayscale(),
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.rr_trim_session)) },
        text = {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                label = { Text(stringResource(R.string.rr_trim_session_minutes, 1L, maxMinutes)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                isError = input.isNotEmpty() && !valid,
            )
        },
        confirmButton = {
            TextButton(enabled = valid, onClick = { minutes?.let(onConfirm) }) {
                Text(stringResource(R.string.ok))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        },
    )
}
