package io.legado.app.utils

import io.legado.app.model.debug.DebugCategory
import io.legado.app.model.debug.DebugEvent
import io.legado.app.model.debug.DebugLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.IOException
import java.util.concurrent.TimeUnit

class PrivacyPolicyTest {
    @get:Rule val temp = TemporaryFolder()

    @Test
    fun requestLogsNeverIncludeCredentialsOrExceptionMessages() {
        val url = "https://user:secret@example.org/private?token=secret#secret"
        assertEquals("connect example.org IOException", SafeDiagnostics.failure("connect", url, IOException("Cookie: secret")))
        assertEquals("ajax ? IOException", SafeDiagnostics.failure("ajax", "secret", IOException("secret")))
        assertEquals("HEAD example.org 302 Content-Length=12", SafeDiagnostics.head(url, 302, "12"))
        assertEquals("HEAD example.org 403", SafeDiagnostics.head(url, 403, "12\nSet-Cookie: secret"))
    }

    @Test
    fun exportFiltersNestedDiagnosticsWithoutModifyingTheLocalEvent() {
        val event = DebugEvent(
            level = DebugLevel.ERROR,
            category = DebugCategory.NETWORK,
            message = "private secret",
            url = "https://user:secret@example.org/private?token=secret",
            detail = "Cookie: secret",
            requestHeaders = mapOf("Authorization" to "secret"),
            throwable = IOException("secret"),
            tags = mapOf("session" to "secret"),
        )
        val filtered = SafeDiagnostics.forExport(event)
        assertFalse(filtered.toString().contains("secret"))
        assertEquals("example.org", filtered.url)
        assertTrue(event.toString().contains("secret"))
        val legacy = DebugEvent(level = DebugLevel.ERROR, category = DebugCategory.APP, message = "Cookie: secret")
        assertFalse(SafeDiagnostics.forExport(legacy).message.contains("secret"))
    }

    @Test
    fun newCrashNeverSerializesMessageOrDeviceData() {
        val report = SafeDiagnostics.report(IOException("secret", IllegalStateException("secret")), 34, 120)
        assertTrue(report.contains("java.io.IOException"))
        assertTrue(report.contains("java.lang.IllegalStateException"))
        assertTrue(report.contains("SDK_INT=34"))
        assertFalse(report.contains("secret"))
        assertEquals(report, SafeDiagnostics.preview(report))
    }

    @Test
    fun legacyCrashReportKeepsFramesButDropsPrivateText() {
        val report = SafeDiagnostics.preview(
            "MODEL=secret\nSDK_INT=34\njava.io.IOException: secret\n\tat a.b.c(File.kt:12)\n" +
                "Caused by: java.lang.IllegalStateException: secret\nCookie: secret"
        )
        assertTrue(report.contains("java.io.IOException"))
        assertTrue(report.contains("a.b.c(File.kt:12)"))
        assertTrue(report.contains("java.lang.IllegalStateException"))
        assertFalse(report.contains("secret"))
    }

    @Test
    fun expiredAndOldestReportsAreRemovedWithinBudget() {
        val now = System.currentTimeMillis()
        val expired = temp.newFile("crash-expired.log").apply { setLastModified(now - TimeUnit.DAYS.toMillis(8)) }
        val old = temp.newFile("crash-old.log").apply { writeText("ABC"); setLastModified(now - 5000) }
        val latest = temp.newFile("crash-latest.log").apply { writeText("DEF") }
        SafeDiagnostics.prune(temp.root, now, 4)
        assertFalse(expired.exists())
        assertFalse(old.exists())
        assertTrue(latest.exists())
    }

    @Test
    fun cookieValuesAreHiddenUntilRequested() {
        assertEquals("session=••••", cookieDisplay("session=abc=123", false))
        assertEquals("••••", cookieDisplay("invalid", false))
        assertEquals("", cookieDisplay("", false))
        assertEquals("session=abc=123", cookieDisplay("session=abc=123", true))
    }

    @Test
    fun privateAudioKeepsPlaybackStatusAndDropsDetails() {
        val hidden = AudioDetails.forDisplay(true, "book", "chapter", "author")
        assertEquals("Paused", hidden.title("Paused"))
        assertEquals(null, hidden.chapter)
        assertEquals(null, hidden.author)
        assertEquals("Paused: book", AudioDetails.forDisplay(false, "book", "chapter", "author").title("Paused"))
    }
}
