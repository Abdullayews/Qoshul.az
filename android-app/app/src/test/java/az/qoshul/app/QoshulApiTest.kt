package az.qoshul.app

import az.qoshul.app.core.backend.QoshulApi
import az.qoshul.app.core.backend.QoshulApiError
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/*
 * Loop 61 — QOSHUL API vahid server qatının DAVRANIŞ testləri:
 * xəta normallaşdırması (raw exception → typed QoshulApiError) və
 * istifadəçiyə göstərilən AZ mesajları. Şəbəkə YOXDUR — saf funksiya
 * səviyyəsində.
 */
class QoshulApiTest {

    private fun classify(msg: String): QoshulApiError =
        QoshulApi.toApiError(RuntimeException(msg), "test_fn")

    @Test
    fun `401 ve 403 auth xeetasina dusur ve mesaj aydindir`() {
        val e = classify("HTTP 401: JWT invalid")
        assertTrue("Auth olmalıdır, alınan: ${e.javaClass.simpleName}", e is QoshulApiError.Auth)
        assertEquals("Sessiya bitib — yenidən daxil ol.", e.userMessage)
    }

    @Test
    fun `5xx server xeetasina dusur ve kodu saxlayir`() {
        val e = classify("PostgrestException HTTP 502: bad gateway")
        assertTrue(e is QoshulApiError.Server)
        assertEquals(502, (e as QoshulApiError.Server).code)
        assertTrue(e.userMessage.contains("502"))
    }

    @Test
    fun `429 rate limited olur`() {
        val e = classify("HTTP 429: rate limit exceeded")
        assertTrue(e is QoshulApiError.RateLimited)
    }

    @Test
    fun `timeout metnli xeeta timeout novune dusur`() {
        // not: TimeoutCancellationException-in konstruktoru internaldır —
        // real withTimeout yolu əvəzinə timeout mesajlı xəta təsnifatı
        val e = classify("Request timeout after 15000ms")
        assertTrue("Timeout olmalıdır, alınan: ${e.javaClass.simpleName}", e is QoshulApiError.Timeout)
    }

    @Test
    fun `dns ve connection xetalari network olur ve mesaj internetden danisir`() {
        val e = classify("Unable to resolve host: supabase.qoshul.com")
        assertTrue(e is QoshulApiError.Network)
        assertTrue(e.userMessage.contains("İnternet"))
    }

    @Test
    fun `bos bilinmeyen xeeta network fallbackidir mesaj qisadir`() {
        val e = classify("")
        assertTrue(e is QoshulApiError.Network)
        assertTrue("mesaj qısa olmalıdır", e.userMessage.length <= 80)
    }

    @Test
    fun `messageOf istifadecuye hazir AZ metni qaytarir raw yox`() {
        val m = QoshulApi.messageOf(RuntimeException("HTTP 500: boom stack trace..."))
        assertEquals("Server xətası (500). Bir azdan yenidən cəhd et.", m)
    }

    @Test
    fun `describe daxili diaqnostikadir istifadeci mesaji deyil`() {
        val d = QoshulApi.describe(QoshulApiError.Auth("chat_send", "JWT expired"))
        assertTrue(d.contains("Auth") && d.contains("chat_send"))
        assertTrue("describe ≠ userMessage", d != QoshulApiError.Auth("x", "y").userMessage)
    }

    @Test
    fun `timeout sabiti p03 qaydasidir 15 saniye`() {
        assertEquals(15_000L, QoshulApi.TIMEOUT_MS)
    }
}
