package io.legado.app.ui.widget.dialog

import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class HelpSearchTest {
    @Test
    fun submissionSupersedesRunningSearchAndClearCancelsDebounce() = runTest {
        val published = mutableListOf<String>()
        val search = HelpSearch(this) {
            if (it == "old") delay(1000)
            published.add(it)
        }
        search.submit("old")
        delay(1)
        search.submit("latest")
        delay(1)
        search.submit("pending", 300)
        search.submit("")
        delay(1100)
        assertEquals(listOf("latest"), published)
    }
}
