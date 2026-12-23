package az.qoshul.app.core.log

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Loop 68 — maskalayıcının təhlükəsizlik sərhədləri. Hər test real loq
 * sətrinə bənzər giriş ilə yazılıb: loqa nə düşür, düşməməlidir?
 */
class LogRedactorTest {

    @Test
    fun `parol acari OTP ve pin deyerleri tam maskalanir`() {
        assertEquals("""{"password":***}""", LogRedactor.scrub("""{"password":"sir123"}"""))
        assertEquals("""{"otp": ***}""", LogRedactor.scrub("""{"otp": "123456"}"""))
        assertEquals("pin=***", LogRedactor.scrub("pin=4321"))
        assertEquals("'api_key': ***", LogRedactor.scrub("'api_key': 'abc-def-ghi'"))
        assertEquals("user_password=***", LogRedactor.scrub("user_password=xyz"))
        assertEquals("access_token=***", LogRedactor.scrub("access_token=eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiIxIn0.c2lnbg"))
    }

    @Test
    fun `Bearer ve Basic sirri acar-deyer qayasindan evvel maskalanir`() {
        // Keçid: əvvəl açar-dəyər qayası `Basic`-i dəyər sayıb əsl sirri
        // açıq qoyurdu — indi şifrərli mətn ƏVVƏL maskalanır.
        val basic = LogRedactor.scrub("Authorization: Basic dXNlcjpwYXNz")
        assertEquals("Authorization: *** ***", basic)
        assertFalse(basic.contains("dXNlcjpwYXNz"))

        val bearer = LogRedactor.scrub(
            "Authorization: Bearer eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiIxIn0.c2lnbmF0dXJl",
        )
        assertEquals("Authorization: *** ***", bearer)
        assertFalse(bearer.contains("eyJ"))

        // JWT formalı olmayan token də tam qapalıdır
        val plain = LogRedactor.scrub("Authorization: Bearer plain-secret-token")
        assertEquals("Authorization: *** ***", plain)
        assertFalse(plain.contains("plain-secret-token"))
    }

    @Test
    fun `acarsiz qalmis JWT ve token deyeri tapilir`() {
        assertEquals("token=***", LogRedactor.scrub("token=eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiIxIn0.c2lnbmF0dXJl"))
        assertEquals("JWT [jwt] vaxtı bitib", LogRedactor.scrub("JWT eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiIxIn0.c2lnbg vaxtı bitib"))
    }

    @Test
    fun `URL query icindeki acar maskalanir diger parametrler qalir`() {
        assertEquals(
            "GET /rest/v1/messages?apikey=***&select=id&limit=5",
            LogRedactor.scrub(
                "GET /rest/v1/messages?apikey=eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiIxIn0.c2lnbg&select=id&limit=5",
            ),
        )
    }

    @Test
    fun `epoekt qismen maskalanir ilk simvol ve domen qalir`() {
        assertEquals("email=u***@gmail.com", LogRedactor.scrub("email=user@gmail.com"))
        assertFalse(LogRedactor.scrub("login: elvin.qoshulov@example.com").contains("elvin.qoshulov"))
    }

    @Test
    fun `serbest metn uzunluq isaresi olur mezmun yox`() {
        val out = LogRedactor.scrub("""{"text":"salam necəsən"}""")
        assertEquals("""{"text":[text 13]}""", out)
        assertFalse(out.contains("salam"))
        assertEquals("""{"query":[text 5]}""", LogRedactor.scrub("""{"query":"salam"}"""))
        assertEquals("last_message=[text 0]", LogRedactor.scrub("last_message=\"\""))
    }

    @Test
    fun `status kodu ve icine dugum adlari toxunmur`() {
        assertEquals("status_code=400 retry_count=2", LogRedactor.scrub("status_code=400 retry_count=2"))
        // `spinner` içindəki `pin` yanlış maskalanmır (söz başı şərti)
        assertEquals("spinner=true", LogRedactor.scrub("spinner=true"))
    }

    @Test
    fun `serverin diaqnostik mesaji saxlanilir`() {
        val msg = """{"message":"JWT expired","code":"PGRST301","hint":"tok"}"""
        val out = LogRedactor.scrub(msg)
        assertTrue(out.contains("JWT expired"))
        assertTrue(out.contains("PGRST301"))
    }

    @Test
    fun `kitabxana acar formatlari taninir`() {
        assertEquals("[sb-key]", LogRedactor.scrub("sb_publishable_abcdefghijklmnopqrstuvwxyz"))
        assertEquals("[google-key]", LogRedactor.scrub("AIza" + "a".repeat(35)))
        assertEquals("[sk-key]", LogRedactor.scrub("sk-" + "b".repeat(20)))
        assertEquals("[gh-token]", LogRedactor.scrub("ghp_" + "c".repeat(24)))
    }

    @Test
    fun `bos ve adsiz setirler qeyri-mutleq deyisir`() {
        assertEquals("", LogRedactor.scrub(""))
        assertEquals("GET /rest/v1/events → 200 (53 ms)", LogRedactor.scrub("GET /rest/v1/events → 200 (53 ms)"))
    }
}
