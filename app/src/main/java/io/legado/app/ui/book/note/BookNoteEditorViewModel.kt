package io.legado.app.ui.book.note

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.legado.app.constant.AppLog
import io.legado.app.domain.gateway.BookNoteGateway
import io.legado.app.domain.model.BookNoteItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch

data class BookNoteEditorUiState(
    val note: BookNoteItem? = null,
    val content: String = "",
    val tags: String = "",
    val isSaving: Boolean = false,
    val errorMessage: String? = null,
)

sealed interface BookNoteEditorEvent {
    data object Saved : BookNoteEditorEvent
    data object Deleted : BookNoteEditorEvent
}

class BookNoteEditorViewModel(
    private val gateway: BookNoteGateway,
) : ViewModel() {

    private val _uiState = MutableStateFlow(BookNoteEditorUiState())
    val uiState: StateFlow<BookNoteEditorUiState> = _uiState.asStateFlow()

    private val _events = Channel<BookNoteEditorEvent>(Channel.UNLIMITED)
    val events = _events.receiveAsFlow()

    fun init(note: BookNoteItem) {
        if (_uiState.value.note != null) return
        _uiState.value = BookNoteEditorUiState(
            note = note,
            content = note.content,
            tags = note.tags.joinToString(", "),
        )
    }

    fun updateContent(content: String) {
        _uiState.value = _uiState.value.copy(content = content, errorMessage = null)
    }

    fun updateTags(tags: String) {
        _uiState.value = _uiState.value.copy(tags = tags, errorMessage = null)
    }

    fun save() {
        val state = _uiState.value
        val note = state.note ?: return
        if (state.isSaving) return
        val tags = state.tags.split(',', '，').map(String::trim).filter(String::isNotEmpty)
        _uiState.value = state.copy(isSaving = true, errorMessage = null)
        viewModelScope.launch {
            try {
                gateway.save(note.copy(content = state.content.trim(), tags = tags))
                _events.send(BookNoteEditorEvent.Saved)
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (throwable: Throwable) {
                AppLog.put("保存批注笔记失败 id=${note.id}\n${throwable.localizedMessage}", throwable)
                _uiState.value = _uiState.value.copy(
                    isSaving = false,
                    errorMessage = throwable.message,
                )
            }
        }
    }

    fun delete() {
        val state = _uiState.value
        val note = state.note ?: return
        if (state.isSaving || note.id == 0L) return
        _uiState.value = state.copy(isSaving = true, errorMessage = null)
        viewModelScope.launch {
            try {
                gateway.delete(note.id)
                _events.send(BookNoteEditorEvent.Deleted)
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (throwable: Throwable) {
                AppLog.put("删除批注笔记失败 id=${note.id}\n${throwable.localizedMessage}", throwable)
                _uiState.value = _uiState.value.copy(
                    isSaving = false,
                    errorMessage = throwable.message,
                )
            }
        }
    }
}
