package io.legado.app.web

import fi.iki.elonen.NanoHTTPD
import fi.iki.elonen.NanoHTTPD.Response.Status
import java.io.File
import java.security.MessageDigest

/** Validates the transport boundary before dispatching requests to the app's Web controllers. */
internal class WebRequestPolicy(
    private val port: Int,
    private val pagePort: Int = port,
    private val localAddresses: () -> Set<String>,
) {
    fun allowsHost(headers: Map<String, String>): Boolean {
        val host = headers["host"] ?: return false
        val address = host.removeSuffix(":$port")
        if (host != authority(address, port)) return false
        return address == "localhost" || address == "127.0.0.1" || address in localAddresses()
    }

    fun allowsBrowserRequest(headers: Map<String, String>): Boolean {
        if (!allowsHost(headers)) return false
        val fetchSite = headers["sec-fetch-site"]
        if (fetchSite == "cross-site" || fetchSite == "same-site" && pagePort == port) return false
        val origin = headers["origin"] ?: return true
        return origin == pageOrigin(headers.getValue("host"))
    }

    /** Requires evidence of same-origin access even when plaintext LAN requests omit Fetch Metadata. */
    fun allowsMutation(headers: Map<String, String>, allowJsonBody: Boolean = false): Boolean {
        if (!allowsBrowserRequest(headers)) return false
        return headers["origin"] != null || headers["sec-fetch-site"] == "same-origin" ||
            headers["referer"]?.startsWith("${pageOrigin(headers.getValue("host"))}/") == true ||
            "x-legado-client" in headers || "authorization" in headers || "token" in headers ||
            allowJsonBody && headers["content-type"]?.substringBefore(';')?.trim()
                .equals("application/json", ignoreCase = true)
    }

    private fun pageOrigin(host: String): String =
        "http://${authority(host.removeSuffix(":$port"), pagePort)}"

    private fun authority(address: String, port: Int): String =
        if (port == 80) address else "$address:$port"

    companion object {
        fun isAuthorized(
            expected: String,
            headers: Map<String, String>,
            queryToken: String?,
        ): Boolean {
            val authorization = headers["authorization"]
            val token = if (authorization != null) {
                if (!authorization.startsWith("Bearer ", ignoreCase = true)) return false
                authorization.substring(7)
            } else {
                headers["token"] ?: queryToken
            }
            return !token.isNullOrBlank() && expected.isNotBlank() &&
                MessageDigest.isEqual(token.toByteArray(), expected.toByteArray())
        }

        fun postBodyError(headers: Map<String, String>, limit: Long): Status? {
            if ("transfer-encoding" in headers) return Status.BAD_REQUEST
            val length = headers["content-length"] ?: return Status.LENGTH_REQUIRED
            if (length.isEmpty() || length.any { it !in '0'..'9' }) return Status.BAD_REQUEST
            val size = length.toLongOrNull() ?: return Status.PAYLOAD_TOO_LARGE
            return if (size > limit) Status.PAYLOAD_TOO_LARGE else null
        }

        fun isUploadName(name: String): Boolean =
            name.isNotBlank() && name != "." && name != ".." &&
                name.none { it == '/' || it == '\\' || it == ':' || it.isISOControl() }

        fun resolveDirectChild(root: File, name: String): File? {
            if (!isUploadName(name)) return null
            val child = File(root.canonicalFile, name)
            return child.takeIf { it.canonicalFile == it }
        }
    }
}

internal fun webError(status: Status, message: String): NanoHTTPD.Response =
    NanoHTTPD.newFixedLengthResponse(
        status,
        "application/json",
        """{"isSuccess":false,"errorMsg":"$message"}""",
    ).apply {
        closeConnection(true)
        addHeader("Cache-Control", "no-store")
        if (status == Status.UNAUTHORIZED) {
            addHeader("WWW-Authenticate", "Bearer realm=\"legado\"")
        }
    }
