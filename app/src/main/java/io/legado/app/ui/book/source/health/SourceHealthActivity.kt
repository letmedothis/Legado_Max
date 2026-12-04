package io.legado.app.ui.book.source.health

import android.os.Bundle
import androidx.compose.runtime.Composable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModels
import io.legado.app.R
import io.legado.app.base.BaseComposeActivity
import io.legado.app.data.appDb
import io.legado.app.data.repository.SourceHealthRepository
import io.legado.app.ui.book.source.manage.BookSourceActivity
import io.legado.app.utils.startActivity
import io.legado.app.utils.toastOnUi

class SourceHealthActivity : BaseComposeActivity() {

    private val viewModel: SourceHealthViewModel by viewModels {
        object : ViewModelProvider.Factory {
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                require(modelClass.isAssignableFrom(SourceHealthViewModel::class.java))
                @Suppress("UNCHECKED_CAST")
                return SourceHealthViewModel(SourceHealthRepository(appDb.bookSourceHealthDao)) as T
            }
        }
    }

    override fun onActivityCreated(savedInstanceState: Bundle?) = Unit

    @Composable
    override fun ComposeContent() {
        SourceHealthScreen(
            viewModel = viewModel,
            onBackClick = { finish() },
            onEvent = ::handleEvent,
        )
    }

    private fun handleEvent(event: SourceHealthEvent) {
        when (event) {
            is SourceHealthEvent.OpenSource -> startActivity<BookSourceActivity> {
                putExtra("locateSourceUrl", event.sourceUrl)
            }
            SourceHealthEvent.Cleared -> toastOnUi(R.string.source_health_cleared)
            is SourceHealthEvent.ShowError -> toastOnUi(event.message)
        }
    }
}
