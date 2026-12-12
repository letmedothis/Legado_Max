package io.legado.app.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SourceSiteKeyTest {

    @Test
    fun `domain ignores scheme port path userinfo and www`() {
        val expected = SourceSiteKey.of("https://a.com")
        assertEquals(expected, SourceSiteKey.of("http://a.com:8080/novel"))
        assertEquals(expected, SourceSiteKey.of("https://www.a.com/"))
        assertEquals(expected, SourceSiteKey.of("HTTPS://A.COM.:443"))
        assertEquals(expected, SourceSiteKey.of("https://a.com:/"))
        assertEquals(expected, SourceSiteKey.of("  https://user:pw@a.com/search?q=1#top  "))
    }

    @Test
    fun `different domains are different sites`() {
        assertNotEquals(SourceSiteKey.of("https://a.com"), SourceSiteKey.of("https://b.com"))
        assertNotEquals(SourceSiteKey.of("https://a.com"), SourceSiteKey.of("https://book.a.com"))
    }

    @Test
    fun `ip address compares ip and port with scheme default port`() {
        val expected = SourceSiteKey.of("http://1.2.3.4")
        assertEquals(expected, SourceSiteKey.of("http://1.2.3.4:80/book"))
        assertEquals(expected, SourceSiteKey.of("http://1.2.3.4:80"))
        assertNotEquals(expected, SourceSiteKey.of("https://1.2.3.4"))
        assertNotEquals(expected, SourceSiteKey.of("http://1.2.3.4:8080"))

        assertEquals(
            SourceSiteKey.of("https://[::1]:8443"),
            SourceSiteKey.of("https://[::1]:8443/x"),
        )
        assertEquals(
            SourceSiteKey.of("http://localhost:1122"),
            SourceSiteKey.of("http://localhost:1122/"),
        )
        assertNotEquals(
            SourceSiteKey.of("http://localhost:1122"),
            SourceSiteKey.of("http://localhost:1123"),
        )
    }

    @Test
    fun `invalid ipv4 octets fall back to domain`() {
        assertEquals("domain://999.1.1.1", SourceSiteKey.of("http://999.1.1.1"))
    }

    @Test
    fun `non url address has no site key`() {
        assertNull(SourceSiteKey.of("本地书源"))
        assertNull(SourceSiteKey.of("a.com"))
        assertNull(SourceSiteKey.of("https://"))
        assertNull(SourceSiteKey.of("://a.com"))
        assertNull(SourceSiteKey.of("http://a.com:abc"))
        assertNull(SourceSiteKey.of("http://a.com:99999"))
        assertNull(SourceSiteKey.of(""))
    }
}
