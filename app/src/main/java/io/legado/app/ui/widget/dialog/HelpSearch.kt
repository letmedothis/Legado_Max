package io.legado.app.ui.widget.dialog

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Debouncing and scanning share one job, including searches submitted from the keyboard. */
internal class HelpSearch(
    private val scope: CoroutineScope,
    private val search: suspend (String) -> Unit
) {
    private var job: Job? = null

    fun submit(query: String, debounceMillis: Long = 0) {
        job?.cancel()
        if (query.isEmpty()) return
        job = scope.launch {
            delay(debounceMillis)
            search(query)
        }
    }
}
