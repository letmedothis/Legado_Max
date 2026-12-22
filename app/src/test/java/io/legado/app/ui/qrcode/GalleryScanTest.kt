package io.legado.app.ui.qrcode

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GalleryScanTest {
    @Test
    fun invalidImageDoesNotDecode() = runTest {
        assertEquals(GalleryScan.InvalidImage, scanSamples(-1, 100) { error("unexpected decode") })
        assertEquals(GalleryScan.InvalidImage, scanSamples(100, 100) { null })
    }

    @Test
    fun largePhotoRetriesAtHigherResolutionWithinBound() = runTest {
        val samples = mutableListOf<Int>()
        val result = scanSamples(8000, 6000) {
            samples.add(it)
            if (it == 4) GalleryScan.Success("data") else GalleryScan.NoCode
        }
        assertEquals(listOf(8, 4), samples)
        assertEquals(GalleryScan.Success("data"), result)
    }

    @Test
    fun noCodeDoesNotRetryFullResolutionOrReportSuccess() = runTest {
        val result = scanSamples(Int.MAX_VALUE, 200) {
            assertTrue(2048L * it >= Int.MAX_VALUE)
            GalleryScan.NoCode
        }
        assertEquals(GalleryScan.NoCode, result)
    }
}
