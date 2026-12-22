package io.legado.app

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Xml
import androidx.test.platform.app.InstrumentationRegistry
import io.legado.app.constant.PreferKey
import io.legado.app.help.storage.writeBackupPreferences
import io.legado.app.ui.qrcode.GalleryScan
import io.legado.app.ui.qrcode.scanSamples
import io.legado.app.utils.AudioDetails
import io.legado.app.utils.writeExport
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.xmlpull.v1.XmlPullParser
import java.io.File
import java.io.IOException

/** Only synthetic data in the test application's private temporary directory. */
class ReaderRegressionTest {
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Test fun settingsArchiveRetainsTypesAndNeverWritesCredentialsOnFailure() {
        val dir = File(context.cacheDir, "regression").apply { mkdirs() }
        val file = File(dir, "config.xml")
        val values = mapOf(PreferKey.webDavPassword to "secret", "text" to "A&B\n章节", "count" to 7)
        try {
            writeBackupPreferences(file, values) { "protected" }
            assertFalse(file.readText().contains("secret"))
            val restored = mutableMapOf<String, String>()
            file.inputStream().use { input ->
                val parser = Xml.newPullParser()
                parser.setInput(input, "utf-8")
                while (parser.next() != XmlPullParser.END_DOCUMENT) {
                    if (parser.eventType != XmlPullParser.START_TAG) continue
                    val key = parser.getAttributeValue(null, "name") ?: continue
                    restored[key] = parser.getAttributeValue(null, "value") ?: parser.nextText()
                }
            }
            assertEquals("protected", restored[PreferKey.webDavPassword])
            assertEquals("A&B\n章节", restored["text"])
            assertEquals("7", restored["count"])
            val original = file.readText()
            assertTrue(runCatching { writeBackupPreferences(file, values) { error("secret") } }.isFailure)
            assertEquals(original, file.readText())
            assertTrue(runCatching { writeExport(file) { it.write(1); throw IOException() } }.isFailure)
            assertEquals(original, file.readText())
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test fun audioAndAccessibilityLabels() {
        val hidden = AudioDetails.forDisplay(true, "book", "chapter", "author")
        assertEquals("Playing", hidden.title("Playing"))
        assertNull(hidden.chapter)
        assertNull(hidden.author)
        assertNotEquals(context.getString(R.string.stop), context.getString(R.string.ux_next_page))
    }

    @Test fun largeGalleryImageUsesBoundedSamples() = runBlocking {
        val photo = File.createTempFile("sample", ".jpg", context.cacheDir)
        try {
            val bitmap = Bitmap.createBitmap(4000, 3000, Bitmap.Config.RGB_565)
            try {
                photo.outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it)) }
            } finally {
                bitmap.recycle()
            }
            var peakBitmapBytes = 0
            val result = scanSamples(4000, 3000) { sample ->
                val options = BitmapFactory.Options().apply { inSampleSize = sample }
                val decoded = checkNotNull(BitmapFactory.decodeFile(photo.path, options))
                peakBitmapBytes = maxOf(peakBitmapBytes, decoded.allocationByteCount)
                decoded.recycle()
                GalleryScan.NoCode
            }
            assertEquals(GalleryScan.NoCode, result)
            assertTrue(peakBitmapBytes in 1..(48_000_000 * 6 / 10))
        } finally {
            photo.delete()
        }
    }
}
