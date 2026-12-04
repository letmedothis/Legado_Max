package io.legado.app.ui.book.source.health

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.legado.app.constant.AppLog
import io.legado.app.domain.gateway.SourceHealthGateway
import io.legado.app.domain.model.SourceHealthItem
import kotlinx.coroutines.CancellationException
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
import kotlinx.coroutines.launch

data class SourceHealthUiState(
    val isLoading: Boolean = true,
    val query: String = "",
    val items: List<SourceHealthItem> = emptyList(),
    val showClearConfirm: Boolean = false,
    val errorMessage: String? = null,
)

sealed interface SourceHealthEvent {
    data class OpenSource(val sourceUrl: String) : SourceHealthEvent
    data object Cleared : SourceHealthEvent
    data class ShowError(val message: String) : SourceHealthEvent
}

@OptIn(ExperimentalCoroutinesApi::class)
class SourceHealthViewModel(
    private val gateway: SourceHealthGateway,
) : ViewModel() {

    private val query = MutableStateFlow("")
    private val showClearConfirm = MutableStateFlow(false)
    private val retryTrigger = MutableStateFlow(0)
    private val _events = Channel<SourceHealthEvent>(Channel.UNLIMITED)
    val events = _events.receiveAsFlow()

    val uiState: StateFlow<SourceHealthUiState> = combine(query, showClearConfirm, retryTrigger) { currentQuery, confirm, _ ->
        currentQuery to confirm
    }.flatMapLatest { (currentQuery, confirm) ->
        gateway.observeAll().map { items ->
            val filtered = items.filter { item ->
                currentQuery.isBlank() ||
                    item.sourceName.contains(currentQuery, ignoreCase = true) ||
                    item.sourceUrl.contains(currentQuery, ignoreCase = true)
            }.sortedWith(
                compareBy<SourceHealthItem> { it.successRate }
                    .thenByDescending { it.updatedAt }
                    .thenBy { it.sourceName }
            )
            SourceHealthUiState(
                isLoading = false,
                query = currentQuery,
                items = filtered,
                showClearConfirm = confirm,
            )
        }
    }
        .catch { throwable ->
            AppLog.put("加载书源健康统计失败\n${throwable.localizedMessage}", throwable)
            emit(SourceHealthUiState(isLoading = false, errorMessage = throwable.message))
        }
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5_000),
            SourceHealthUiState(),
        )

    fun setQuery(value: String) {
        query.value = value
    }

    fun retry() {
        retryTrigger.value = retryTrigger.value + 1
    }

    fun openSource(item: SourceHealthItem) {
        _events.trySend(SourceHealthEvent.OpenSource(item.sourceUrl))
    }

    fun requestClear() {
        showClearConfirm.value = true
    }

    fun dismissClear() {
        showClearConfirm.value = false
    }

    fun confirmClear() {
        showClearConfirm.value = false
        viewModelScope.launch {
            try {
                gateway.clear()
                _events.send(SourceHealthEvent.Cleared)
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (throwable: Throwable) {
                AppLog.put("清空书源健康统计失败\n${throwable.localizedMessage}", throwable)
                _events.send(SourceHealthEvent.ShowError(throwable.message.orEmpty()))
            }
        }
    }
}
