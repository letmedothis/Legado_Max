package io.legado.app.ui.file

import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class UploadCompletionTest {
    @Test fun historyFailureDoesNotDiscardConfirmedUrl() = runTest {
        var warning: String? = null
        val result = completeUpload("https://example.com/book", { warning = it }) {
            throw IOException("storage full")
        }
        assertEquals("https://example.com/book", result)
        assertEquals("IOException", warning)
    }

    @Test fun cancellationIsNotReportedAsUploadFailure() = runTest {
        val failure = runCatching {
            completeUpload("https://example.com/book", { error("unexpected warning") }) {
                throw CancellationException()
            }
        }
        assertTrue(failure.exceptionOrNull() is CancellationException)
    }
}
