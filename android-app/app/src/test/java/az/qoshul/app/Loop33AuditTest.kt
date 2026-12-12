package az.qoshul.app

/*
 * ══════════════════════════════════════════════════════════════════════
 * LOOP 33 AUDİT TESTİ — sahib direktivi 2026-12-04 (UI/UX + funksional
 * islahatlar). Mənbə-audit (GoogleAuthAuditTest patterni): hər iddia
 * REAL fayl məzmununa toxunur — geriyə dönüş regressiyasını tutur.
 * ══════════════════════════════════════════════════════════════════════
 */

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class Loop33AuditTest {

    private fun repoDir(): File {
        var d = File(System.getProperty("user.dir"))
        while (d != null && !File(d, "supabase/migrations").isDirectory) d = d.parentFile
        return d ?: File(".")
    }

    private fun src(rel: String) = File(repoDir(), rel).readText()

    private val main = "android-app/app/src/main/java/az/qoshul/app"

    // ── 1) Backend: 0016 chat_open + realtime, 0017 QR, 0018 hesab silmə ──

    @Test
    fun `chat_open migrationu var ve real uuid qaytarir`() {
        val sql = src("supabase/migrations/0016_chat_open_realtime.sql")
        assertTrue(sql.contains("public.chat_open"))
        assertTrue(sql.contains("conversation_id"))
        assertTrue(sql.contains("supabase_realtime"))
        assertTrue(sql.contains("chat_messages"))
    }

    @Test
    fun `qr migrationu imzali token + skan tesdiqi verir`() {
        val sql = src("supabase/migrations/0017_qr_tokens.sql")
        assertTrue(sql.contains("public.qr_issue"))
        assertTrue(sql.contains("public.qr_verify"))
        assertTrue(sql.contains("hmac"))
        assertTrue(sql.contains("checkin-"))
        assertTrue(sql.contains("used_at"))
    }

    @Test
    fun `hesab silme 14 gunluk gozleme ile isleyir`() {
        val sql = src("supabase/migrations/0018_account_deletion.sql")
        assertTrue(sql.contains("deletion_scheduled_at"))
        assertTrue(sql.contains("public.delete_account"))
        assertTrue(sql.contains("public.cancel_account_deletion"))
        assertTrue(sql.contains("public.purge_scheduled_accounts"))
        assertTrue(sql.contains("14 days"))
    }

    // ── 2) Ana səhifə: axtarış şəhər həbinin yanında; Turlar sırası ──

    @Test
    fun `axtaris ana seythdedir shell headerde yox`() {
        // V0.104: köhnə FeedScreen (CityPill + cityHits) silindi —
        // axtarış V3 Axın daxilində (insanlar + postlar; 0044).
        val axin = src("$main/features/feed3/AxinScreen.kt")
        val shell = src("$main/features/shell/AppShell.kt")
        assertTrue(axin.contains("Məkan, insan və ya şəhər axtar..."))
        assertFalse(shell.contains("SearchBarField("))
        assertFalse("köhnə ev qalıq", java.io.File("$main/features/feed/FeedScreen.kt").exists())
    }

    @Test
    fun `kohne ev bolmeleri Axinda yoxdur turlar musteqil səthdədir`() {
        // V0.104: köhnə evdəki „Sənə uyğun insanlar / Turlar“ bölmələri
        // V3 Axına DAŞINMADI — Axın təmiz IG axınıdır; insanlar tapılma
        // (People) və turlar Turlar səthindədir.
        val axin = src("$main/features/feed3/AxinScreen.kt")
        assertFalse("Axında köhnə ev bölməsi YOX", axin.contains("Sənə uyğun insanlar"))
        assertFalse("Axında Turlar bölməsi YOX (müstəqil səth)", axin.contains("title = \"Turlar\""))
        assertFalse("köhnə ev qalıq", java.io.File("$main/features/feed/FeedScreen.kt").exists())
    }

    @Test
    fun `tourKart literal dollar bugi duzelib`() {
        // V0.104: TourFeedCard köhnə evlə birlikdə silindi; dollar-bug
        // sətri turlar səthində də YOX (regressiya pini qalır)
        val tours = src("$main/features/tours/TourCompanyPanelScreen.kt")
        assertFalse("literal dollar bug-ı qayıtmamalıdır", tours.contains("'\${'\$'}{tour"))
        assertFalse("köhnə ev qalıq", java.io.File("$main/features/feed/FeedScreen.kt").exists())
    }

    // ── 3) Tədbirlər: tam kateqoriya + tarix/məsafə/ödəniş/maraq filtrləri ──

    @Test
    fun `tam kategoriya ve dord filtr isleyir`() {
        val ev = src("$main/features/events/EventsScreen.kt")
        assertTrue(ev.contains("Alt kateqoriya"))
        assertTrue(ev.contains("engine.dataSource.allCategories"))
        assertTrue(ev.contains("dateFilter"))
        assertTrue(ev.contains("distanceFilter"))
        assertTrue(ev.contains("priceFilter"))
        assertTrue(ev.contains("interestOnly"))
        assertTrue(ev.contains("Taxonomy.slugOf(e.category) in myInterests"))
    }

    // ── 4) Profil: header yalnız Ana menyuda; full-bleed cover + blur ──

    @Test
    fun `profil bash barini yalniz ana menyu gosterir`() {
        val shell = src("$main/features/shell/AppShell.kt")
        assertTrue(shell.contains("visible = index == 0 && !navScroll.isInline"))
    }

    @Test
    fun `cover kenardan-kenaradir blur ve gradient kechidi var`() {
        val p = src("$main/features/profile/ProfileScreen.kt")
        // 0.96: blur parametrli (animasiyalı radius) — imza dəyişdi
        assertTrue(p.contains(".androidxSoftBlur(blurRadius)"))
        assertTrue(p.contains("verticalGradient"))
        assertTrue(p.contains("matchParentSize"))
        assertFalse(p.contains(".padding(horizontal = 20.dp)\n                                .height(150.dp)"))
    }

    @Test
    fun `melumatlar bloku mini kart shebekesidir ve daishan metn ellipslenir`() {
        val p = src("$main/features/profile/ProfileScreen.kt")
        assertTrue(p.contains("InfoCardCell"))
        assertTrue(p.contains("maxLines = 2,"))
        assertTrue(p.contains("TextOverflow.Ellipsis"))
    }

    // ── 5) Hesab silmə + QR ──

    @Test
    fun `hesab silme duymesi real deleteAccount ishledir`() {
        val s = src("$main/features/settings/SettingsScreen.kt")
        val e = src("$main/core/engine/AppEngine.kt")
        assertTrue(s.contains("engine.deleteAccount"))
        assertTrue(s.contains("14 gün"))
        assertTrue(e.contains("\"delete_account\""))
        assertTrue(e.contains("cancelAccountDeletionSilently()"))
    }

    @Test
    fun `qr bilet ve skaner ucun hami var`() {
        val ed = src("$main/features/events/EventDetailSheet.kt")
        val engine = src("$main/core/engine/AppEngine.kt")
        val nav = src("$main/core/ui/Nav.kt")
        val mainAct = src("$main/MainActivity.kt")
        val gradle = src("android-app/app/build.gradle.kts")
        val manifest = src("android-app/app/src/main/AndroidManifest.xml")
        assertTrue(ed.contains("qrIssueTicket"))
        assertTrue(ed.contains("Route.QrScanner(\"ticket\""))
        assertTrue(engine.contains("\"qr_issue\""))
        assertTrue(engine.contains("\"qr_verify\""))
        assertTrue(nav.contains("data class QrScanner"))
        assertTrue(mainAct.contains("QrScannerScreen"))
        assertTrue(gradle.contains("zxing-android-embedded"))
        assertTrue(manifest.contains("android.permission.CAMERA"))
        val coupons = src("$main/features/coupons/MyCouponsScreen.kt")
        assertTrue(coupons.contains("qrIssueCoupon"))
    }

    // ── 6) Çat: bir axtarış paneli + chat_open + canlı sinxron ──

    @Test
    fun `chatsde tek axtarish paneli chat_open ve canli sinxron var`() {
        val c = src("$main/features/chats/ChatsScreen.kt")
        val e = src("$main/core/engine/AppEngine.kt")
        assertEquals("Yalnız BİR SearchField komponenti olmalıdır", 1,
            Regex("private fun SearchField").findAll(c).count())
        assertTrue(e.contains("\"chat_open\""))
        assertTrue(e.contains("resolveConversation"))
        assertTrue(e.contains("refreshChatMessages"))
        assertTrue(c.contains("engine.refreshChatMessages"))
    }

    // ── 7) Versiya ──

    @Test
    fun `versiya 0_106_0 110 dur (Loop 39)`() {
        // Loop 37: versiya artırıldı (0.91.0/100 → 0.92.0/101) — iddia da
        // yeni dəyəri yoxlayır (versiya qeyd-əsaslı audit).
        val g = src("android-app/app/build.gradle.kts")
        assertTrue(g.contains("versionCode = 116"))
        assertTrue(g.contains("versionName = \"0.106.0\""))
    }
}
