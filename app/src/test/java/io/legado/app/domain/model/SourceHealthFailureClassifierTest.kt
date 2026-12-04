package io.legado.app.domain.model

import io.legado.app.exception.ContentEmptyException
import io.legado.app.exception.TocEmptyException
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.IOException

class SourceHealthFailureClassifierTest {

    @Test
    fun `classifies empty network auth and rule failures`() {
        assertEquals(SourceHealthFailure.EMPTY, SourceHealthFailureClassifier.classify(ContentEmptyException("empty")))
        assertEquals(SourceHealthFailure.EMPTY, SourceHealthFailureClassifier.classify(TocEmptyException("empty")))
        assertEquals(SourceHealthFailure.NETWORK, SourceHealthFailureClassifier.classify(IOException("timeout")))
        assertEquals(SourceHealthFailure.AUTH, SourceHealthFailureClassifier.classify(IllegalStateException("HTTP 401 unauthorized")))
        assertEquals(SourceHealthFailure.RULE, SourceHealthFailureClassifier.classify(IllegalStateException("ReferenceError: x is undefined")))
        assertEquals(SourceHealthFailure.UNKNOWN, SourceHealthFailureClassifier.classify(IllegalStateException("boom")))
    }
}
