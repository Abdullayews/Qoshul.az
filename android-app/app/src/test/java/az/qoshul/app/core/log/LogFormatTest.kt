package az.qoshul.app.core.log

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Loop 68 — sətir formatı: vaxt + kateqoriya + mesaj. */
class LogFormatTest {

    @Test
    fun `setir vaxt kateqoriya ve mesajdan ibaretdir`() {
        // 2026-12-21 10:00:00 UTC = 1797847200000 ms (Python ilə hesablanıb).
        // Test JVM-in saat zonasından asılı olmasın deyə UTC qurulur.
        val prev = java.util.TimeZone.getDefault()
        java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone("UTC"))
        try {
            val ms = 1_797_847_200_000L
            val line = LogFormat.line(ms, LogCat.NET, "GET /rest/v1/events → 200")
            assertEquals("2026-12-21 10:00:00.000 +0000 [NET] GET /rest/v1/events → 200", line)
        } finally {
            java.util.TimeZone.setDefault(prev)
        }
    }

    @Test
    fun `uzun metn kesilir ve itmis say yazilir`() {
        assertEquals("abc", LogFormat.clip("abc", 5))
        assertEquals("abc…(+3)", LogFormat.clip("abcdef", 3))
        assertEquals("", LogFormat.clip(null, 5))
    }

    @Test
    fun `yeni setir ve tablar bosluga cevrilir`() {
        assertEquals("a b c", LogFormat.oneLine("a\n\tb   c"))
        assertEquals("", LogFormat.oneLine(null))
        assertEquals("x", LogFormat.oneLine("  x  "))
    }

    @Test
    fun `xeta sinif mesaj ve cerceve ile qisa sekilde yazilir`() {
        val t = IllegalStateException("bağlantı alınmadı")
        val s = LogFormat.throwable(t, frames = 3)
        assertTrue(s, s.startsWith("java.lang.IllegalStateException: bağlantı alınmadı\n    at "))
        // 3 çərçivədən çoxu varsa qalan sayı göstərilir
        assertTrue(s, s.contains("… +") || s.count { it == '\n' } <= 3)
    }

    @Test
    fun `sebeb zenciri Caused by ile gosterilir`() {
        val root = java.io.IOException("disk dolu")
        val t = RuntimeException("keş yazıla bilmədi", root)
        val s = LogFormat.throwable(t, frames = 1)
        assertTrue(s, s.contains("java.lang.RuntimeException: keş yazıla bilmədi"))
        assertTrue(s, s.contains("\nCaused by: java.io.IOException: disk dolu"))
    }

    @Test
    fun `xeta mesajindaki sirr maskalanir`() {
        val t = RuntimeException("""password = "sir123" xəta""")
        val s = LogFormat.throwable(t, frames = 1)
        assertTrue("şifrə maskalanmalıdır: $s", !s.contains("sir123"))
        assertTrue(s, s.contains("password = ***"))
    }

    @Test
    fun `tam stack trace cerceve sayini kesmir`() {
        val t = IllegalStateException("x")
        val full = LogFormat.throwableFull(t)
        assertTrue(full, full.contains("java.lang.IllegalStateException: x"))
        assertTrue(full.length <= 8000)
    }

    @Test
    fun `her kateqoriyanin qisa etiketi var`() {
        assertEquals(
            setOf("LIFE", "NAV", "USER", "AUTH", "NET", "DB", "RT", "SYS", "SDK", "PERF", "ERR", "JNI"),
            LogCat.values().map { it.tag }.toSet(),
        )
    }
}
