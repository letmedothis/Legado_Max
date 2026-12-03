package io.legado.app.web

import fi.iki.elonen.NanoHTTPD

/** Caps active sockets before NanoHTTPD starts a worker thread for the connection. */
internal class BoundedWebConnections(private val limit: Int) : NanoHTTPD.DefaultAsyncRunner() {
    @Synchronized
    override fun exec(clientHandler: NanoHTTPD.ClientHandler) {
        if (running.size < limit) {
            super.exec(clientHandler)
        } else {
            clientHandler.close()
        }
    }
}
