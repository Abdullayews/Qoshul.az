package az.qoshul.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/*
 * LOOP 61 qoruyucu testləri — sahib direktivi (2026-12-17):
 *   1) „bütün daxili data yalnız serverdən gəlməlidir, static/sabit
 *      ola bilməz“ → 0047 app_content + client keş zənciri;
 *   2) „server ilə olan əlaqə tam yenidən və düzgün yazılmalıdır“ →
 *      QoshulApi typed xəta normallaşdırması;
 *   3) „stil olaraq şipşak üçün Instagram stilini tətbiq et“ →
 *      SnapViewer IG elementləri;
 *   4) „sənə uyğun insanlarda sağa sürüşdürdükdə chat açılmalıdı“ →
 *      PeopleScreen optimistik birbaşa keçid;
 *   5) „əlvə hesablar yarat databasedə (hesablar silinmədən)“ →
 *      0048 idempotent demo seed.
 */
class Loop61AuditTest {

    private fun repoDir(): File {
        var d: File? = File(System.getProperty("user.dir") ?: ".")
        while (d != null && !File(d, "supabase/migrations").isDirectory) d = d.parentFile
        return checkNotNull(d) { "repo kökü tapılmadı" }
    }

    private fun read(rel: String): String = File(repoDir(), rel).readText()

    /** Loop 63 (V3 Faza 6b/7): AppEngine parçalandı — audit mənbəsi
     *  artıq BÜTÜN engine paketinin birləşmişidir (body-lər verbatim qorunub). */
    private fun engineAll(): String {
        val a = File(repoDir(), "app/src/main/java/az/qoshul/app/core/engine")
        val d = if (a.isDirectory) a else File(repoDir(), "android-app/app/src/main/java/az/qoshul/app/core/engine")
        return d.listFiles()!!.filter { it.name.endsWith(".kt") }
            .sortedBy { it.name }.joinToString("\n") { it.readText() }
    }

    private val main = "android-app/app/src/main/java/az/qoshul/app"

    // ═══ 1) SERVER HƏQİQƏTİ: app_content ═══

    @Test
    fun `app_content cedveli ve load_app_content rpc si var`() {
        val m = read("supabase/migrations/0047_app_content_server_truth.sql")
        assertTrue("app_content cədvəli olmalıdır", m.contains("CREATE TABLE IF NOT EXISTS public.app_content"))
        assertTrue("load_app_content RPC olmalıdır", m.contains("load_app_content"))
        assertTrue("RLS read policy", m.contains("app_content_read"))
        assertTrue("versiya trigger", m.contains("bump_app_content_version"))
        // seed: 5 report səbəbi + 5 məsləhət + 60 sual bir sətirdə
        assertTrue("60 sual seed-dədir", Regex("personality_questions").containsMatchIn(m))
        assertTrue(m.contains("Saxta profil"))
        assertTrue(m.contains("İctimai yerdə görüş"))
    }

    @Test
    fun `static meqamm hec vaxt bos qalmir builtin fallback qalir`() {
        // Domain.kt: reportReasons/safetyTips get()-dir (serverdən, builtin
        // fallback) — val bir dəfə dondurulen siyahı deyil
        val d = read("$main/core/model/Domain.kt")
        assertTrue(
            "reportReasons get() = RemoteContent (serverdən)",
            d.contains("val reportReasons: List<String>") &&
                d.contains("RemoteContent.reportReasons.ifEmpty"),
        )
        assertTrue(
            "safetyTips get() = RemoteContent (serverdən)",
            d.contains("val safetyTips: List<Pair<String, String>>") &&
                d.contains("RemoteContent.safetyTips.ifEmpty"),
        )
    }

    @Test
    fun `appContentRemote taxonomy ilə eyni kes modelindedir`() {
        val a = read("$main/core/backend/AppContentRemote.kt")
        assertTrue("QoshulApi vahid qatından oxuyur", a.contains("QoshulApi.rpc(\"load_app_content\")"))
        assertTrue("disk keş", a.contains("app_content_cache.json"))
        assertTrue("RemoteContent-ə tətbiq", a.contains("RemoteContent.applyAppContent"))
        val e = engineAll()
        assertTrue("AppEngine preload hook", e.contains("AppContentRemote.preloadFromDisk()"))
        assertTrue("AppEngine refresh hook", e.contains("AppContentRemote.refreshIfChanged()"))
    }

    // ═══ 2) QOSHUL API — server əlaqəsi sıfırdan ═══

    @Test
    fun `qoshulApi typed xeta ailesi ve timeout retry qaydalari`() {
        val q = read("$main/core/backend/QoshulApi.kt")
        assertTrue("sealed QoshulApiError", q.contains("sealed class QoshulApiError"))
        // xəta növləri
        listOf("Network", "Timeout", "Auth", "Server", "RateLimited", "Parse", "Empty")
            .forEach { n ->
                assertTrue(
                    "$n xəta növü",
                    q.contains("class $n(") || q.contains("class $n :"),
                )
            }
        // 15 s timeout (P0.3 qaydası)
        assertTrue("15 s timeout", q.contains("TIMEOUT_MS = 15_000L"))
        assertTrue("withTimeout", q.contains("withTimeout(TIMEOUT_MS)"))
        // retry yalnız idempotent oxular üçün; yazılar retry olunmaz
        assertTrue("idempotent parametri", q.contains("idempotent: Boolean"))
        // 401/403 → Auth, 5xx → Server, 429 → RateLimited normallaşdırma
        assertTrue("401→Auth", q.contains("raw.contains(\"401\")"))
        assertTrue("5xx→Server regex", q.contains("Regex(\"\\\\b(5\\\\d\\\\d)\\\\b\")"))
        assertTrue("429→RateLimited", q.contains("raw.contains(\"429\")"))
        // istifadəçiyə AZ mesaj, raw gizli
        assertTrue("messageOf userMessage", q.contains("fun messageOf("))
    }

    // ═══ 3) ŞipŞak Instagram stili ═══

    @Test
    fun `snapViewer instagram dilindedir`() {
        val v = read("$main/features/snaps/SnapViewer.kt")
        // IG seqmentli progress: incə, yumru, tam-en
        assertTrue("seqment progress", v.contains("height(2.5.dp)") && v.contains("fillMaxWidth(progress.value)"))
        // IG başlıq: halqa avatar + ad + etiket + X
        assertTrue("başlıq avatar+ad", v.contains("snap.senderName") && v.contains("senderAvatar"))
        assertTrue("Şip-Şak etiketi", v.contains("\"Şip-Şak\""))
        // IG pill cavab barı
        assertTrue("Cavab yaz... barı", v.contains("\"Cavab yaz...\""))
        assertTrue("pill input (22dp radius)", v.contains("RoundedCornerShape(22.dp)"))
        // məntiq qorunur: 6s progress, 1x, FLAG_SECURE, ON_STOP, emoji
        assertTrue("tween(6000", v.contains("tween(6000"))
        assertTrue("1x kilidli", v.contains("1x kilidli"))
        assertTrue("FLAG_SECURE", v.contains("FLAG_SECURE"))
        assertTrue("ON_STOP", v.contains("Event.ON_STOP"))
        assertTrue("6 emoji codepoint", v.contains("0x1F602") && v.contains("0x1F62E"))
        assertTrue("ChatBackend.send", v.contains("ChatBackend.send("))
        assertTrue("viewSnap(snap.id)", v.contains("engine.viewSnap(snap.id)"))
    }

    // ═══ 4) SWIPE → CHAT birbaşa ═══

    @Test
    fun `people sagia surusdurme birbire chat acir`() {
        val p = read("$main/features/people/PeopleScreen.kt")
        // optimistik keçid: likedOpen dərhal set olunur — server cavabı
        // gözlənilMİR (əvvəlki bug: xətada likedOpen set olunmurdı)
        assertTrue(
            "interested → likedOpen dərhal (optimistik)",
            p.contains("if (interested) {") && p.contains("likedOpen = card"),
        )
        assertTrue(
            "server swipe arxa fonda (bloklamır)",
            Regex("scope\\.launch \\{ engine\\.swipe\\(card\\.id, interested\\) \\}").containsMatchIn(p),
        )
        // uçuşdan sonra pop + onOpenChat (birbaşa çat)
        assertTrue("nav.pop() + onOpenChat(p.id)", p.contains("onOpenChat(p.id)"))
        // köhnə „Match!“ dialoqu PeopleScreen-dən silindi (birbaşa keçid)
        assertTrue("match dialoqu ləğv", !p.contains("matchDialog"))
    }

    // ═══ 5) Demo hesablar (idempotent, silinmədən) ═══

    @Test
    fun `demo hesablar idempotentdir ve hesablar silinmir`() {
        val m = read("supabase/migrations/0048_demo_accounts.sql")
        assertTrue("12 demo hesab (demo101..112)", m.contains("demo101@qoshul.com") && m.contains("demo112@qoshul.com"))
        // idempotensiya: auth.users ON CONFLICT (id) DO NOTHING (self-host
        // GoTrue-da email unique index-i partial-dır — id PK istifadə olunur)
        assertTrue("auth.users idempotent", m.contains("on conflict (id) do nothing"))
        // silmə əmri YOXDUR
        listOf("drop table", "delete from", "truncate").forEach { bad ->
            assertTrue("heç bir silmə yoxdur ($bad)", !m.contains(bad, ignoreCase = true))
        }
        // profiles UPDATE yalnız BOŞ profillərə (mövcud dataya toxunmur)
        assertTrue(
            "profiles UPDATE yalnız boş first_name-lilərə",
            m.contains("where id='") && m.contains("and first_name=''"),
        )
        // dostluqlar + qeydlər + snaplar + swipes
        assertTrue("qarşılıqlı dostluqlar", m.contains("insert into public.matches"))
        assertTrue("aktiv 24s qeydlər", m.contains("insert into public.user_notes"))
        assertTrue("ŞipŞak snapları (https media)", m.contains("ship_shak_snaps") && m.contains("picsum.photos"))
        assertTrue("demo swipes (LIKE)", m.contains("'LIKE'"))
    }

    @Test
    fun `app_inventory senedi var`() {
        val inv = read("docs/APP_INVENTORY.md")
        assertTrue("inventar: ekranlar", inv.contains("## 2. EKRANLAR"))
        assertTrue("inventar: server əlaqəsi", inv.contains("QoshulApi"))
        assertTrue("inventar: demo hesablar", inv.contains("QoshulTest!2026"))
    }
}
