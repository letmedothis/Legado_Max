package io.legado.app.ui.book.readRecord

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.legado.app.constant.AppLog
import io.legado.app.domain.gateway.WeeklyReadingGateway
import io.legado.app.domain.model.WeeklyReadingReport
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId

data class WeeklyReportUiState(
    val isLoading: Boolean = true,
    val report: WeeklyReadingReport? = null,
    val errorMessage: String? = null,
)

@OptIn(ExperimentalCoroutinesApi::class)
class WeeklyReportViewModel(
    private val gateway: WeeklyReadingGateway,
    private val zoneId: ZoneId = ZoneId.systemDefault(),
) : ViewModel() {

    private val currentWeek = MutableStateFlow(currentWeekStart())
    private val retryTrigger = MutableStateFlow(0)
    val weekStart: StateFlow<LocalDate> = currentWeek.asStateFlow()

    val uiState: StateFlow<WeeklyReportUiState> = combine(currentWeek, retryTrigger) { weekStart, _ -> weekStart }
        .flatMapLatest { weekStart -> gateway.observeWeek(weekStart, zoneId) }
        .map { WeeklyReportUiState(isLoading = false, report = it) }
        .catch { throwable ->
            AppLog.put("加载阅读周报失败\n${throwable.localizedMessage}", throwable)
            emit(WeeklyReportUiState(isLoading = false, errorMessage = throwable.message))
        }
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5_000),
            WeeklyReportUiState(),
        )

    fun showPreviousWeek() {
        currentWeek.value = currentWeek.value.minusWeeks(1)
    }

    fun showNextWeek() {
        currentWeek.value = currentWeek.value.plusWeeks(1)
    }

    fun showCurrentWeek() {
        currentWeek.value = currentWeekStart()
    }

    fun retry() {
        retryTrigger.value = retryTrigger.value + 1
    }

    private fun currentWeekStart(): LocalDate =
        LocalDate.now(zoneId).with(DayOfWeek.MONDAY)
}
