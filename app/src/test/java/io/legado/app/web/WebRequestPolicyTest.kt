package io.legado.app.web

import fi.iki.elonen.NanoHTTPD.Response.Status
import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeNoException
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class WebRequestPolicyTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private val policy = WebRequestPolicy(1122) { setOf("192.168.1.8") }

    @Test
    fun hostAndOriginMustMatchTheAdvertisedAddress() {
        val headers = mapOf(
            "host" to "192.168.1.8:1122",
            "origin" to "http://192.168.1.8:1122",
        )
        assertTrue(policy.allowsBrowserRequest(headers))
        assertFalse(policy.allowsBrowserRequest(headers + ("origin" to "https://example.org")))
        assertFalse(policy.allowsBrowserRequest(headers + ("host" to "example.org:1122")))
        assertFalse(policy.allowsBrowserRequest(mapOf("host" to "192.168.1.8:1122", "sec-fetch-site" to "cross-site")))
    }

    @Test
    fun webSocketAcceptsOriginFromTheCompanionHttpPort() {
        val socketPolicy = WebRequestPolicy(1123, 1122) { setOf("192.168.1.8") }
        val headers = mapOf("host" to "192.168.1.8:1123", "origin" to "http://192.168.1.8:1122")
        assertTrue(socketPolicy.allowsBrowserRequest(headers))
        assertFalse(socketPolicy.allowsBrowserRequest(headers + ("origin" to "http://192.168.1.8:1124")))
    }

    @Test
    fun plaintextLanMutationsRequireProofEvenWithoutFetchMetadata() {
        val headers = mapOf("host" to "192.168.1.8:1122")
        assertFalse(policy.allowsMutation(headers))
        assertTrue(policy.allowsMutation(headers + ("referer" to "http://192.168.1.8:1122/vue/")))
        assertFalse(policy.allowsMutation(headers + ("referer" to "http://192.168.1.8:11220/")))
        assertTrue(policy.allowsMutation(headers + ("x-legado-client" to "cli")))
        assertFalse(policy.allowsMutation(headers + ("content-type" to "application/json")))
        assertTrue(policy.allowsMutation(
            headers + ("content-type" to "application/json"),
            allowJsonBody = true,
        ))
    }

    @Test
    fun bearerTakesPrecedenceAndRotatedTokenRejectsPreviousCredentials() {
        val bearer = mapOf("authorization" to "Bearer current")
        assertTrue(WebRequestPolicy.isAuthorized("current", bearer, "legacy"))
        assertFalse(WebRequestPolicy.isAuthorized("current", mapOf("authorization" to "Basic current"), "current"))
        assertFalse(WebRequestPolicy.isAuthorized("current", emptyMap(), null))
        assertFalse(WebRequestPolicy.isAuthorized("current", emptyMap(), "legacy"))
        assertTrue(WebRequestPolicy.isAuthorized("current", emptyMap(), "current"))
        assertFalse(WebRequestPolicy.isAuthorized("rotated", bearer, null))
    }

    @Test
    fun postBodyRequiresUnambiguousBoundedLength() {
        assertNull(WebRequestPolicy.postBodyError(mapOf("content-length" to "100"), 100L))
        assertEquals(Status.PAYLOAD_TOO_LARGE, WebRequestPolicy.postBodyError(mapOf("content-length" to "101"), 100L))
        assertEquals(Status.LENGTH_REQUIRED, WebRequestPolicy.postBodyError(emptyMap(), 100L))
        assertEquals(Status.BAD_REQUEST, WebRequestPolicy.postBodyError(mapOf("content-length" to "-1"), 100L))
        assertEquals(Status.BAD_REQUEST, WebRequestPolicy.postBodyError(
            mapOf("content-length" to "1", "transfer-encoding" to "chunked"),
            100L,
        ))
    }

    @Test
    fun localUploadAcceptsOneFileName() {
        assertTrue(WebRequestPolicy.isUploadName("一本书.epub"))
        assertFalse(WebRequestPolicy.isUploadName("../book.epub"))
        assertFalse(WebRequestPolicy.isUploadName("/book.epub"))
        assertFalse(WebRequestPolicy.isUploadName("folder\\book.epub"))
        assertFalse(WebRequestPolicy.isUploadName(".."))
    }

    @Test
    fun browserPairingIsInvalidAfterRotationOrServiceRestart() {
        val pairing = WebPairing()
        val cookie = pairing.credential("original")
        assertTrue(pairing.accepts("original", cookie))
        assertFalse(pairing.accepts("rotated", cookie))
        assertFalse(WebPairing().accepts("original", cookie))
        assertFalse(pairing.accepts("original", null))
    }

    @Test
    fun rejectsAFileThatResolvesOutsideTheUploadRoot() {
        val root = temporaryFolder.newFolder()
        val outside = temporaryFolder.newFile()
        val link = File(root, "book.epub")
        try {
            Files.createSymbolicLink(link.toPath(), outside.toPath())
        } catch (e: Exception) {
            assumeNoException(e)
        }
        assertNull(WebRequestPolicy.resolveDirectChild(root, link.name))
        assertEquals(File(root.canonicalFile, "new.epub"), WebRequestPolicy.resolveDirectChild(root, "new.epub"))
    }
}
