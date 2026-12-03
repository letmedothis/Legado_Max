package io.legado.app.web

import fi.iki.elonen.NanoWSD
import io.legado.app.help.config.AppConfig
import io.legado.app.service.WebService
import io.legado.app.web.socket.BookSearchWebSocket
import io.legado.app.web.socket.BookSourceDebugWebSocket
import io.legado.app.web.socket.RssSourceDebugWebSocket
import java.io.IOException

internal class WebSocketServer(
    bindAddress: String,
    port: Int,
    private val pairing: WebPairing,
    localAddresses: () -> Set<String>,
) : NanoWSD(bindAddress, port) {
    private val requestPolicy = WebRequestPolicy(port, port - 1, localAddresses)

    init {
        setAsyncRunner(BoundedWebConnections(8))
    }

    override fun serve(session: IHTTPSession): Response {
        if (!isWebsocketRequested(session) || session.method != Method.GET || session.uri !in routes) {
            return webError(Response.Status.NOT_FOUND, "WebSocket route is not available")
        }
        if (!requestPolicy.allowsBrowserRequest(session.headers)) {
            return webError(Response.Status.FORBIDDEN, "Host or origin is not allowed")
        }
        if (AppConfig.webServiceAuthEnabled &&
            !pairing.isAuthorized(session, AppConfig.webServiceToken)
        ) {
            return webError(Response.Status.UNAUTHORIZED, "Unauthorized: invalid or missing token")
        }
        WebService.serve()
        return super.serve(session)
    }

    override fun openWebSocket(handshake: IHTTPSession): WebSocket {
        lateinit var socket: WebSocket
        val input = BoundedWebSocketInput(handshake.inputStream) { limitError ->
            try {
                socket.close(limitError.code, limitError.reason, false)
            } catch (sendError: IOException) {
                limitError.addSuppressed(sendError)
            }
        }
        val bounded = object : IHTTPSession by handshake {
            override fun getInputStream() = input
        }
        socket = routes.getValue(handshake.uri)(bounded)
        return socket
    }

    private companion object {
        val routes: Map<String, (IHTTPSession) -> WebSocket> = mapOf(
            "/bookSourceDebug" to ::BookSourceDebugWebSocket,
            "/rssSourceDebug" to ::RssSourceDebugWebSocket,
            "/searchBook" to ::BookSearchWebSocket,
        )
    }
}
