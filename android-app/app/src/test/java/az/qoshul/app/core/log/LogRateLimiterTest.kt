package az.qoshul.app.core.log

import org.junit.Assert.assertEquals
import org.junit.Test

/** Loop 68 — sürüşən-pəncərə təkrar limiti. */
class LogRateLimiterTest {

    @Test
    fun `pencere daxilinde ilk N setir kecir sonraki yutulur`() {
        val l = LogRateLimiter(windowMs = 10_000L, maxPerWindow = 3)
        assertEquals(0L, l.admit("k", now = 0))
        assertEquals(0L, l.admit("k", now = 1))
        assertEquals(0L, l.admit("k", now = 2))
        assertEquals(-1L, l.admit("k", now = 3))
        assertEquals(-1L, l.admit("k", now = 4))
    }

    @Test
    fun `pencere bitende yutulanlarin sayi qayidir`() {
        val l = LogRateLimiter(windowMs = 10_000L, maxPerWindow = 2)
        l.admit("k", now = 0)
        l.admit("k", now = 1)
        l.admit("k", now = 2)
        l.admit("k", now = 3)
        assertEquals(2L, l.admit("k", now = 10_000))
        assertEquals(0L, l.admit("k", now = 10_001))
    }

    @Test
    fun `muxtelif imzalar musteqil hesablanir`() {
        val l = LogRateLimiter(windowMs = 10_000L, maxPerWindow = 1)
        assertEquals(0L, l.admit("a", now = 0))
        assertEquals(-1L, l.admit("a", now = 1))
        assertEquals(0L, l.admit("b", now = 1))
    }

    @Test
    fun `imza reqemleri silir ki oxshar mesajlar eyni olsun`() {
        val a = LogRateLimiter.signature(LogCat.NET, "GET /rest/v1/messages?id=eq.12 → 200")
        val b = LogRateLimiter.signature(LogCat.NET, "GET /rest/v1/messages?id=eq.99 → 500")
        assertEquals("NET|GET /rest/v#/messages?id=eq.## → ###", a)
        assertEquals(a, b)
        // fərqli yol = fərqli imza
        assertEquals(
            "NET|GET /rest/v#/events?id=eq.## → ###",
            LogRateLimiter.signature(LogCat.NET, "GET /rest/v1/events?id=eq.99 → 500"),
        )
    }

    @Test
    fun `imza yalniz prefiksi goturur`() {
        val a = LogRateLimiter.signature(LogCat.SDK, "x".repeat(40) + " birinci", prefixLen = 10)
        val b = LogRateLimiter.signature(LogCat.SDK, "x".repeat(40) + " ikinci", prefixLen = 10)
        assertEquals("SDK|xxxxxxxxxx", a)
        assertEquals(a, b)
    }
}
