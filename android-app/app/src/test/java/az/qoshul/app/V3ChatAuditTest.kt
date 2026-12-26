package az.qoshul.app

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * V0.100 (V3 Faza 2 — ÇAT) qoruyucu source-audit testləri:
 *
 *  1) SERVER 0043: chat_history(p_before, p_limit) keyset bərpası —
 *     canlı sürüşmə bug-ı (app p_before+p_limit göndərir, server
 *     yalnız 1-arqumentli tanıyırdı → PGRST202 → KÖHNƏ MESAJLAR
 *     HEÇ VAXT YÜKLƏNMİRDİ — səssiz uğursuzluq sinfi);
 *  2) OFFLINE-FIRST çat keşi: uğurlu fetch → keş yazılır;
 *     restartda/server xətasında → keşdən hidratasiya;
 *     sign-out → keş silinir (privacy);
 *  3) PARSE VƏHDƏTİ: keş bərpası EYNİ parseConversations()
 *     parserindən keçir (parse yeri birdir → bug yeri birdir).
 */
class V3ChatAuditTest {

    private fun repoDir(): File {
        // Loop 80 (warning=0): explicit File? — platform-null xətasız
        var d: File? = File(System.getProperty("user.dir") ?: ".")
        while (d != null && !File(d, "supabase/migrations").isDirectory) {
            d = d.parentFile
        }
        return checkNotNull(d) { "repo kökü tapılmadı" }
    }

    private fun read(rel: String): String = File(repoDir(), rel).readText()
    private val main: String get() = "android-app/app/src/main/java/az/qoshul/app"

    /** Loop 63 (V3 Faza 6b/7): AppEngine parçalandı — audit mənbəsi
     *  artıq BÜTÜN engine paketinin birləşmişidir (body-lər verbatim qorunub). */
    private fun engineAll(): String {
        val a = File(repoDir(), "app/src/main/java/az/qoshul/app/core/engine")
        val d = if (a.isDirectory) a else File(repoDir(), "android-app/app/src/main/java/az/qoshul/app/core/engine")
        return d.listFiles()!!.filter { it.name.endsWith(".kt") }
            .sortedBy { it.name }.joinToString("\n") { it.readText() }
    }

    @Test
    fun `V0043 chat_history 3-arqumentli keyset müqaviləsi bərpa olunub`() {
        val sql = read("supabase/migrations/0043_chat_history_keyset_restore.sql")
        assertTrue(
            "app-in gözlədiyi imza: (uuid, bigint, integer)",
            sql.contains("p_conversation_id uuid,") && sql.contains("p_before bigint") &&
                sql.contains("p_limit integer"),
        )
        assertTrue("keyset: m.id < p_before", sql.contains("m.id < p_before"))
        assertTrue("DESC sıra (yeni əvvəl)", sql.contains("order by m.id desc"))
        assertTrue(
            "limit qıfılı (1..100 — flood qorunması)",
            sql.contains("least(greatest(coalesce(p_limit, 50), 1), 100)"),
        )
        // privasiya: iştirakçı yoxdursa FORBIDDEN
        assertTrue("FORBIDDEN — iştirakçı deyilsəm görmərəm", sql.contains("FORBIDDEN"))
        // köhnə 1-arqumentli overload silinir (qeyri-müəyyənlik YOX)
        assertTrue("sürüşmüş 1-arq overload DROP", sql.contains("DROP FUNCTION IF EXISTS public.chat_history(uuid)"))
    }

    @Test
    fun `V0043 watermark cleared_before hörmət olunur`() {
        val sql = read("supabase/migrations/0043_chat_history_keyset_restore.sql")
        assertTrue(
            "„mənim üçün təmizlənmiş“ mesajlar gizlidir",
            sql.contains("m.id > v_cleared"),
        )
    }

    // ═══ 2. OFFLINE-FIRST ÇAT KEŞİ ═══

    @Test
    fun `ChatBackend uğurlu fetchi keşə yazır və eyni parser ilə bərpa edir`() {
        val t = read("$main/core/backend/ChatBackend.kt")
        assertTrue(
            "uğurlu fetch → ChatOfflineCache.save (raw JSON)",
            t.contains("ChatOfflineCache.save(arr)") && t.contains("list.isNotEmpty()"),
        )
        // PARSE VƏHDƏTİ: keş bərpası EYNİ parserdən keçir
        assertTrue(
            "cachedConversations eyni parseConversations() işlədir",
            t.contains("cachedConversations(): List<ChatConversation>? =") &&
                t.contains("parseConversations(it)"),
        )
    }

    @Test
    fun `AppEngine server boş və ya qeyri-uğurlu halda keşdən hidratasiya edir`() {
        val t = engineAll()
        assertTrue(
            "boş siyahı və boş lokal → cachedConversations() hidratasiyası",
            t.contains("else if (conversationsV.isEmpty())") &&
                t.contains("ChatBackend.cachedConversations()"),
        )
    }

    @Test
    fun `signOut çat keşini təmizləyir (privacy)`() {
        val t = engineAll()
        assertTrue(
            "sign-out → keş silinir (növbəti hesab keş görmür)",
            t.contains("ChatOfflineCache.clear()"),
        )
    }

    @Test
    fun `ChatOfflineCache atomik yazma ve init qorumasi`() {
        val t = read("$main/core/v3/ChatOfflineCache.kt")
        assertTrue("atomik yazma (tmp + rename)", t.contains("renameTo(f)"))
        assertTrue("init olmadan (test/preview) no-op", t.contains("?: return"))
        assertTrue("IO dispatcher", t.contains("Dispatchers.IO"))
    }

    @Test
    fun `Application hər iki V3 keşi işə salır`() {
        val t = read("$main/QoshulApplication.kt")
        assertTrue("V3Graph.init", t.contains("V3Graph.init(this)"))
        assertTrue("ChatOfflineCache.init", t.contains("ChatOfflineCache.init(this)"))
    }
}
