package io.legado.app.web

import fi.iki.elonen.NanoHTTPD.IHTTPSession
import okio.ByteString.Companion.toByteString
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/** Produces browser credentials scoped to one service run and the current pairing token. */
internal class WebPairing {
    private val key = ByteArray(32).apply(SecureRandom()::nextBytes)

    fun credential(token: String): String {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(key, "HmacSHA256"))
        return mac.doFinal(token.toByteArray()).toByteString().hex()
    }

    fun accepts(token: String, cookie: String?): Boolean =
        !cookie.isNullOrEmpty() && token.isNotBlank() &&
            MessageDigest.isEqual(credential(token).toByteArray(), cookie.toByteArray())

    fun isAuthorized(session: IHTTPSession, token: String): Boolean {
        val headers = session.headers
        val parameters = session.parameters
        if ("authorization" in headers || "token" in headers || "token" in parameters) {
            return WebRequestPolicy.isAuthorized(token, headers, parameters["token"]?.singleOrNull())
        }
        return accepts(token, session.cookies.read(COOKIE))
    }

    companion object {
        const val COOKIE = "legadoPair"
    }
}
