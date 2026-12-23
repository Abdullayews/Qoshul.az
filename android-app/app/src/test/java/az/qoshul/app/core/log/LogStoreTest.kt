package az.qoshul.app.core.log

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * Loop 68 — fayl yazıcısı: əlavə, rotasiya, köhnə faylların kəsilməsi,
 * yaddaş halqası, eksport quyruğu (köhnə → yeni), təkrar-limiti.
 */
class LogStoreTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private fun content(dir: File, name: String): String = File(dir, name).readText(Charsets.UTF_8)

    private fun lines(dir: File, name: String): List<String> =
        content(dir, name).trim().split('\n').filter { it.isNotEmpty() }

    @Test
    fun `elave edilen setir fayla duser`() {
        val dir = tmp.newFolder("logs")
        val s = LogStore(dir)
        s.start()
        s.add(LogCat.NAV, "push Ayarlar", ts = 1_000L)
        s.addDirect(LogCat.LIFE, "başlanğıc", ts = 1_001L)
        s.close()
        val out = lines(dir, "app.log")
        assertEquals(out.joinToString("\n"), 2, out.size)
        assertTrue(out[0].endsWith(" [NAV] push Ayarlar"))
        assertTrue(out[1].endsWith(" [LIFE] başlanğıc"))
    }

    @Test
    fun `setir fayla dusermezden evvel maskalanir`() {
        val dir = tmp.newFolder("logs")
        val s = LogStore(dir)
        s.start()
        s.add(LogCat.NET, """istək: {"password":"sir123"}""", ts = 1_000L)
        s.close()
        val text = content(dir, "app.log")
        assertTrue(text, text.contains(""""password":***"""))
        assertFalse(text, text.contains("sir123"))
    }

    @Test
    fun `fayl dolanda rotasiya olunur`() {
        val dir = tmp.newFolder("logs")
        // hər sətir ~245 bayt; limit 300 → 2-ci yazıda rotasiya
        val s = LogStore(dir, maxFileBytes = 300L)
        s.start()
        val long = "x".repeat(200)
        s.addDirect(LogCat.SYS, "birinci $long", ts = 1_000L)
        s.addDirect(LogCat.SYS, "ikinci $long", ts = 1_001L)
        s.close()
        val all = listOf("app.log", "app.1.log").joinToString("\n") { content(dir, it) }
        assertTrue(all, all.contains("birinci"))
        assertTrue(all, all.contains("ikinci"))
        assertTrue("app.1.log yaranmalıdır", File(dir, "app.1.log").isFile)
        assertTrue(
            "cari fayl limitdən kiçik olmalıdır (${File(dir, "app.log").length()})",
            File(dir, "app.log").length() <= 300L,
        )
    }

    @Test
    fun `setir sayi artiqca yalniz maksimum fayl sayi qalir`() {
        val dir = tmp.newFolder("logs")
        val s = LogStore(dir, maxFileBytes = 300L, maxFiles = 2)
        s.start()
        val long = "y".repeat(200)
        for (i in 0 until 8) s.addDirect(LogCat.SYS, "setir-$i $long", ts = 1_000L + i)
        s.close()
        assertTrue(File(dir, "app.1.log").isFile)
        assertFalse("app.2.log olmamalıdır (maxFiles=2)", File(dir, "app.2.log").exists())
        assertEquals(listOf("app.1.log", "app.log"), dir.listFiles()!!.map { it.name }.sorted())
        // ən son sətir həmişə saxlanılır (cari və ya birinci rotasiya faylında)
        assertTrue(
            listOf("app.log", "app.1.log").joinToString("\n") { content(dir, it) }.contains("setir-7"),
        )
    }

    @Test
    fun `son n setir kohneden yeniye siralanir`() {
        val dir = tmp.newFolder("logs")
        val s = LogStore(dir)
        s.start()
        for (i in 1..5) s.add(LogCat.NAV, "push $i", ts = 1_000L + i)
        assertEquals(
            listOf("push 3", "push 4", "push 5"),
            s.recent(3).map { it.substringAfter("[NAV] ") },
        )
        s.close()
    }

    @Test
    fun `snapshotTail kohneden yeniye birlesdirir`() {
        val dir = tmp.newFolder("logs")
        File(dir, "app.2.log").writeText("ən köhnə\n")
        File(dir, "app.1.log").writeText("orta\n")
        File(dir, "app.log").writeText("cari\n")
        val s = LogStore(dir)
        assertEquals("ən köhnə\norta\ncari\n", s.snapshotTail(10_000))
    }

    @Test
    fun `snapshotTail sonuncu fayldan baslayir ve yarim setri atir`() {
        val dir = tmp.newFolder("logs")
        File(dir, "app.1.log").writeText("orta sətir\n")
        File(dir, "app.log").writeText("cari\n")
        val s = LogStore(dir)
        // cari (5 bayt) + geriyə qalan 2 bayt yarım sətirdir → atılır
        assertEquals("cari\n", s.snapshotTail(7))
        // bütün sətirə yer varsa hər ikisi gəlir
        assertEquals("orta sətir\ncari\n", s.snapshotTail(1_000))
    }

    @Test
    fun `tekrar setirler limitden sonra yutulur ve say gosterilir`() {
        val dir = tmp.newFolder("logs")
        val limiter = LogRateLimiter(windowMs = 60_000L, maxPerWindow = 3)
        val s = LogStore(dir, limiter = limiter)
        repeat(5) { s.add(LogCat.SDK, "eyni", ts = 1_000L, rateKey = "k") }
        assertEquals(3, s.recent(10).size)
        // pəncərə keçib → yeni sətir keçir, udulanların sayı sətrdə
        s.add(LogCat.SDK, "eyni", ts = 1_000L + 60_000L, rateKey = "k")
        val last = s.recent(1).single()
        assertTrue("son sətir: $last", last.endsWith("eyni [+2 oxşar]"))
    }

    @Test
    fun `limitsiz elave crash setri hec bir limitden kecmir`() {
        val s = LogStore(tmp.newFolder("logs"))
        repeat(50) { s.addDirect(LogCat.ERR, "çökmə $it", ts = 1_000L) }
        assertEquals(50, s.recent(100).size)
    }

    @Test
    fun `yaddas halqasi olcusunden boyuk ola bilmez`() {
        val s = LogStore(tmp.newFolder("logs"), ringSize = 10)
        repeat(25) { s.add(LogCat.NAV, "nav $it", ts = 1_000L) }
        assertEquals(10, s.recent(100).size)
        assertTrue(s.recent(1).single().endsWith("[NAV] nav 24"))
    }

    @Test
    fun `flushSync novbedeki butun setirleri derhal fayla yazir`() {
        val dir = tmp.newFolder("logs")
        val s = LogStore(dir)
        s.start()
        repeat(200) { s.addDirect(LogCat.NET, "sorğu $it", ts = 1_000L) }
        s.flushSync()
        assertEquals(200, lines(dir, "app.log").size)
        s.close()
    }

    @Test
    fun `baglanmis saxlatici setir itirmir yaddasda saxlayir`() {
        val s = LogStore(tmp.newFolder("logs"))
        s.add(LogCat.NAV, "push Ayarlar", ts = 1_000L)
        assertEquals(1, s.recent(5).size)
        assertFalse(s.isStarted)
    }

    @Test
    fun `close bos setir yazmir ve yazici thread cixir`() {
        // Reqressiya: close() işarəsi (Poison) növbənin ortasında düşəndə
        // boş `[SYS]` sətri yazılırdı və yazıcı thread işləməyə davam edirdi.
        fun aliveWriters(): Int =
            Thread.getAllStackTraces().keys.count { it.name == "qoshul-log" && it.isAlive }
        val baseline = aliveWriters()
        val dir = tmp.newFolder("logs")
        val s = LogStore(dir)
        s.start()
        repeat(50) { s.addDirect(LogCat.NAV, "nav $it", ts = 1_000L + it) }
        s.close()
        val out = lines(dir, "app.log")
        assertEquals(out.joinToString("\n"), 50, out.size)
        assertFalse(
            "boş mesajlı sətir olmamalıdır",
            out.any { it.endsWith("] ") },
        )
        val deadline = System.currentTimeMillis() + 3_000
        while (aliveWriters() > baseline && System.currentTimeMillis() < deadline) {
            Thread.sleep(20)
        }
        assertEquals("yazıcı thread close()-dan sonra çıxmalıdır", baseline, aliveWriters())
    }
}
