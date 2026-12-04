package io.legado.app.ui.book.note

import android.os.Bundle
import androidx.compose.runtime.Composable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewModels
import io.legado.app.R
import io.legado.app.base.BaseComposeActivity
import io.legado.app.constant.AppLog
import io.legado.app.data.appDb
import io.legado.app.data.repository.BookNoteRepository
import io.legado.app.ui.book.search.SearchActivity
import io.legado.app.ui.file.HandleFileContract
import io.legado.app.utils.FileDoc
import io.legado.app.utils.createFileIfNotExist
import io.legado.app.utils.openOutputStream
import io.legado.app.utils.showDialogFragment
import io.legado.app.utils.startActivityForBook
import io.legado.app.utils.toastOnUi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class BookNotesActivity : BaseComposeActivity() {

    private val viewModel: BookNotesViewModel by viewModels {
        object : ViewModelProvider.Factory {
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                require(modelClass.isAssignableFrom(BookNotesViewModel::class.java))
                @Suppress("UNCHECKED_CAST")
                return BookNotesViewModel(BookNoteRepository(appDb.bookNoteDao)) as T
            }
        }
    }

    private var pendingMarkdown: String? = null
    private val exportDir = registerForActivityResult(HandleFileContract()) { result ->
        val uri = result.uri ?: return@registerForActivityResult
        val markdown = pendingMarkdown ?: return@registerForActivityResult
        pendingMarkdown = null
        lifecycleScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    val fileName = "book-notes-${SimpleDateFormat("yyMMddHHmmss", Locale.getDefault()).format(Date())}.md"
                    val directory = FileDoc.fromUri(uri, true)
                    directory.createFileIfNotExist(fileName).openOutputStream().getOrThrow().use { output ->
                        output.write(markdown.toByteArray(Charsets.UTF_8))
                    }
                }
                toastOnUi(R.string.note_export_success)
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (throwable: Throwable) {
                AppLog.put("导出批注笔记失败\n${throwable.localizedMessage}", throwable, true)
                toastOnUi(R.string.note_export_failed)
            }
        }
    }

    override fun onActivityCreated(savedInstanceState: Bundle?) = Unit

    @Composable
    override fun ComposeContent() {
        BookNotesScreen(
            viewModel = viewModel,
            onBackClick = { finish() },
            onEvent = ::handleEvent,
        )
    }

    private fun handleEvent(event: BookNotesEvent) {
        when (event) {
            is BookNotesEvent.OpenBook -> openBook(event.note)
            is BookNotesEvent.EditNote -> showDialogFragment(BookNoteEditorDialog.newInstance(event.note))
            is BookNotesEvent.ExportMarkdown -> {
                pendingMarkdown = event.markdown
                exportDir.launch { requestCode = 1 }
            }
            BookNotesEvent.ExportEmpty -> toastOnUi(R.string.note_export_empty)
        }
    }

    private fun openBook(note: io.legado.app.domain.model.BookNoteItem) {
        lifecycleScope.launch {
            val book = withContext(Dispatchers.IO) {
                appDb.bookDao.getBook(note.bookUrl)
                    ?: appDb.bookDao.findByNameAndAuthor(note.bookName, note.bookAuthor).firstOrNull()
                    ?: appDb.bookDao.findByName(note.bookName).firstOrNull()
            }
            if (book == null) {
                SearchActivity.start(this@BookNotesActivity, note.bookName)
            } else {
                startActivityForBook(book) {
                    putExtra("index", note.chapterIndex)
                    putExtra("chapterPos", note.chapterPos)
                }
            }
        }
    }
}
