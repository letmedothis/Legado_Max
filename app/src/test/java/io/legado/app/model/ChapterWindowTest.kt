package io.legado.app.model

import org.junit.Assert.*
import org.junit.Test

class ChapterWindowTest {
    @Test fun contiguousAndSparseRequestsRespectInvalidation() {
        var queries = 0
        val window = ChapterWindow<Int>({ _, index -> queries++; index }, { _, start, end ->
            queries++
            (start..end).filterNot { it == 35 }.associateBy { it }
        })
        val queue = (0 until 1000).toMutableSet()
        for (index in 0 until 1000) {
            val chapter = window.take("A", index, queue)
            if (index == 35) assertNull(chapter) else assertEquals(index, chapter)
            queue.remove(index)
        }
        assertTrue(queries <= 33)
        val sparse = setOf(2, 30)
        window.take("A", 2, sparse)
        val before = queries
        window.take("A", 30, sparse)
        assertEquals(before + 1, queries)
        val range = setOf(1, 2, 3, 4)
        window.take("A", 1, range)
        window.clear()
        window.take("A", 2, range)
        window.take("B", 3, range)
        assertEquals(before + 4, queries)
    }
}
