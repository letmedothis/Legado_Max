package io.legado.app.ui.main

import java.io.ByteArrayInputStream
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertTrue
import org.junit.Test

class StartupTextTest {
    @Test
    fun opensOffCallerThreadAndClosesWhenRead() = runTest {
        val caller = Thread.currentThread()
        var closed = false
        val text = readStartupText {
            assertNotSame(caller, Thread.currentThread())
            object : ByteArrayInputStream("用户协议".toByteArray()) {
                override fun close() {
                    closed = true
                    super.close()
                }
            }
        }
        assertEquals("用户协议", text)
        assertTrue(closed)
    }
}
