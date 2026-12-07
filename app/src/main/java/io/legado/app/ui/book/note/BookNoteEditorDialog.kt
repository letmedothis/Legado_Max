package io.legado.app.ui.book.note

import android.os.Bundle
import android.view.View
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import io.legado.app.R
import io.legado.app.data.appDb
import io.legado.app.data.repository.BookNoteRepository
import io.legado.app.domain.model.BookNoteItem
import io.legado.app.help.IntentData
import io.legado.app.ui.theme.AppDimens
import io.legado.app.ui.theme.composePanelShape
import io.legado.app.ui.widget.components.dialog.AppAdaptiveDialog
import io.legado.app.ui.widget.components.dialog.BaseComposeDialogFragment

class BookNoteEditorDialog : BaseComposeDialogFragment() {

    private val viewModel: BookNoteEditorViewModel by viewModels {
        object : ViewModelProvider.Factory {
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                require(modelClass.isAssignableFrom(BookNoteEditorViewModel::class.java))
                @Suppress("UNCHECKED_CAST")
                return BookNoteEditorViewModel(BookNoteRepository(appDb.bookNoteDao)) as T
            }
        }
    }

    override fun onFragmentCreated(view: View, savedInstanceState: Bundle?) {
        val key = arguments?.getString(ARG_NOTE_KEY)
        val note = IntentData.get<BookNoteItem>(key)
        if (note != null) viewModel.init(note)
    }

    @Composable
    override fun DialogContent() {
        val state by viewModel.uiState.collectAsStateWithLifecycle()
        val lifecycleOwner = LocalLifecycleOwner.current
        LaunchedEffect(viewModel, lifecycleOwner) {
            lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.events.collect { dismiss() }
            }
        }

        AppAdaptiveDialog(
            title = stringResource(
                if ((state.note?.id ?: 0L) == 0L) R.string.note_new_title else R.string.note_edit_title,
            ),
            onDismiss = { if (!state.isSaving) dismiss() },
            description = state.note?.chapterName,
            buttons = {
                if ((state.note?.id ?: 0L) > 0L) {
                    TextButton(
                        enabled = !state.isSaving,
                        onClick = viewModel::delete,
                    ) {
                        Text(stringResource(R.string.delete))
                    }
                }
                TextButton(
                    enabled = !state.isSaving,
                    onClick = { dismiss() },
                ) {
                    Text(stringResource(R.string.cancel))
                }
                TextButton(
                    enabled = !state.isSaving,
                    onClick = viewModel::save,
                ) {
                    Text(stringResource(R.string.note_save))
                }
            },
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = AppDimens.noteEditorMaxHeight)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(AppDimens.cardSpacing),
            ) {
                state.note?.selectedText?.takeIf { it.isNotBlank() }?.let { quote ->
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = composePanelShape(),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                    ) {
                        Text(
                            text = quote,
                            modifier = Modifier.padding(AppDimens.screenPadding),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
                OutlinedTextField(
                    value = state.content,
                    onValueChange = viewModel::updateContent,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.note_content_hint)) },
                    minLines = 4,
                )
                OutlinedTextField(
                    value = state.tags,
                    onValueChange = viewModel::updateTags,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.note_tags_hint)) },
                    singleLine = true,
                )
                state.errorMessage?.let { message ->
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        }
    }

    companion object {
        private const val ARG_NOTE_KEY = "note_key"

        fun newInstance(note: BookNoteItem): BookNoteEditorDialog {
            return BookNoteEditorDialog().apply {
                arguments = Bundle().apply {
                    putString(ARG_NOTE_KEY, IntentData.put(note))
                }
            }
        }
    }
}
