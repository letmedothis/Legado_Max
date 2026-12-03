package io.legado.app.web

import fi.iki.elonen.NanoHTTPD.IHTTPSession
import fi.iki.elonen.NanoHTTPD.Method
import fi.iki.elonen.NanoHTTPD.Response.Status
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WebServerBoundaryTest {
    private val addresses = { setOf("192.168.1.8") }
    private val pairing = WebPairing()

    @Test
    fun crossOriginPostIsRejectedBeforeTheBodyIsRead() {
        val server = HttpServer("127.0.0.1", 1122, pairing, addresses)
        val session = session(Method.POST, "/addLocalBook", mapOf(
            "host" to "192.168.1.8:1122",
            "origin" to "https://example.org",
        ))

        server.serve(session).use { response ->
            assertEquals(Status.FORBIDDEN, response.status)
            assertNull(response.getHeader("Access-Control-Allow-Origin"))
        }
        verify(exactly = 0) { session.parseBody(any()) }
        verify(exactly = 0) { session.inputStream }
    }

    @Test
    fun corsPreflightDoesNotAuthorizeTheRequest() {
        val server = HttpServer("127.0.0.1", 1122, pairing, addresses)
        val session = session(Method.OPTIONS, "/saveBook", mapOf("host" to "192.168.1.8:1122"))
        server.serve(session).use { response ->
            assertEquals(Status.FORBIDDEN, response.status)
            assertNull(response.getHeader("Access-Control-Allow-Origin"))
        }
    }

    @Test
    fun rejectedWebSocketHandshakeReturnsAnHttpStatus() {
        val server = WebSocketServer("127.0.0.1", 1123, pairing, addresses)
        val session = session(Method.GET, "/searchBook", mapOf(
            "host" to "192.168.1.8:1123",
            "origin" to "https://example.org",
            "connection" to "Upgrade",
            "upgrade" to "websocket",
        ))
        server.serve(session).use { response -> assertEquals(Status.FORBIDDEN, response.status) }
        verify(exactly = 0) { session.inputStream }
    }

    private fun session(method: Method, uri: String, headers: Map<String, String>): IHTTPSession {
        val session = mockk<IHTTPSession>()
        every { session.method } returns method
        every { session.uri } returns uri
        every { session.headers } returns headers
        return session
    }
}
