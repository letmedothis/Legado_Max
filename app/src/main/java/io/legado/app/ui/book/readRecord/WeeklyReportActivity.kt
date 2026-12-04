package io.legado.app.ui.book.readRecord

import android.os.Bundle
import androidx.compose.runtime.Composable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModels
import io.legado.app.base.BaseComposeActivity
import io.legado.app.data.appDb
import io.legado.app.data.repository.WeeklyReadingRepository

class WeeklyReportActivity : BaseComposeActivity() {

    private val viewModel: WeeklyReportViewModel by viewModels {
        object : ViewModelProvider.Factory {
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                require(modelClass.isAssignableFrom(WeeklyReportViewModel::class.java))
                @Suppress("UNCHECKED_CAST")
                return WeeklyReportViewModel(
                    WeeklyReadingRepository(appDb.readRecordDao),
                ) as T
            }
        }
    }

    override fun onActivityCreated(savedInstanceState: Bundle?) = Unit

    @Composable
    override fun ComposeContent() {
        WeeklyReportScreen(
            viewModel = viewModel,
            onBackClick = { finish() },
        )
    }
}
