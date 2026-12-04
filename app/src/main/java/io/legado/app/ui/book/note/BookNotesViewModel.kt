package io.legado.app.ui.book.note

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.legado.app.constant.AppLog
import io.legado.app.domain.gateway.BookNoteGateway
import io.legado.app.domain.model.BookNoteItem
import io.legado.app.domain.model.BookNoteMarkdownExporter
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn

data class BookNotesUiState(
    val isLoading: Boolean = true,
    val query: String = "",
    val notes: List<BookNoteItem> = emptyList(),
    val errorMessage: String? = null,
)

sealed interface BookNotesEvent {
    data class OpenBook(val note: BookNoteItem) : BookNotesEvent
    data class EditNote(val note: BookNoteItem) : BookNotesEvent
    data class ExportMarkdown(val markdown: String) : BookNotesEvent
    data object ExportEmpty : BookNotesEvent
}

@OptIn(ExperimentalCoroutinesApi::class)
class BookNotesViewModel(
    private val gateway: BookNoteGateway,
) : ViewModel() {

    private val query = MutableStateFlow("")
    private val retryTrigger = MutableStateFlow(0)
    private val _events = Channel<BookNotesEvent>(Channel.UNLIMITED)
    val events = _events.receiveAsFlow()

    val uiState: StateFlow<BookNotesUiState> = combine(query, retryTrigger) { currentQuery, _ -> currentQuery }
        .flatMapLatest { currentQuery ->
            val notesFlow = if (currentQuery.isBlank()) gateway.observeAll() else gateway.search(currentQuery)
            notesFlow.map { notes ->
                BookNotesUiState(isLoading = false, query = currentQuery, notes = notes)
            }
        }
        .catch { throwable ->
            AppLog.put("加载批注笔记失败\n${throwable.localizedMessage}", throwable)
            emit(BookNotesUiState(isLoading = false, errorMessage = throwable.message))
        }
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5_000),
            BookNotesUiState(),
        )

    fun setQuery(value: String) {
        query.value = value
    }

    fun retry() {
        retryTrigger.value = retryTrigger.value + 1
    }

    fun openNote(note: BookNoteItem) {
        _events.trySend(BookNotesEvent.OpenBook(note))
    }

    fun editNote(note: BookNoteItem) {
        _events.trySend(BookNotesEvent.EditNote(note))
    }

    fun exportNotes() {
        val notes = uiState.value.notes
        if (notes.isEmpty()) {
            _events.trySend(BookNotesEvent.ExportEmpty)
        } else {
            _events.trySend(BookNotesEvent.ExportMarkdown(BookNoteMarkdownExporter.export(notes)))
        }
    }
}
