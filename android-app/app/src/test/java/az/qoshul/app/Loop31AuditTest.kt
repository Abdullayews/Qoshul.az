package az.qoshul.app

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Loop 31 (sahib direktivi 2026-12-04) — STRUKTUR AUDİTİ:
 * çat V2 (DB + UI), bildiriş oxundu, OTP ayrı ekranları, referal
 * linkləri, universal tarixçə, analitika, reklamlar (Google Ads/Brevo
 * inteqrasiya nöqtələri). Fayl səviyyəli yoxlamalar — sənədlişdirilmiş
 * direktivlərin gələcək refaktorinqlərdə itməməsi üçün.
 */
class Loop31AuditTest {

    private fun repoDir(): File {
        // Loop 80 (warning=0): explicit File? — platform-null xətasız
        var d: File? = File(System.getProperty("user.dir") ?: ".")
        while (d != null && !File(d, "settings.gradle.kts").exists())) {
            d = d.parentFile
        }
        return checkNotNull(d) { "repo kökü tapılmadı" }
    }

    private fun read(rel: String): String = File(repoDir(), rel).readText()

    private val main: String get() = "app/src/main/java/az/qoshul/app"

    /** Loop 63 (V3 Faza 6b/7): AppEngine parçalandı — audit mənbəsi
     *  artıq BÜTÜN engine paketinin birləşmişidir (body-lər verbatim qorunub). */
    private fun engineAll(): String =
        File(repoDir(), "app/src/main/java/az/qoshul/app/core/engine")
            .listFiles()!!.filter { it.name.endsWith(".kt") }
            .sortedBy { it.name }.joinToString("\n") { it.readText() }

    /** Repo kökü (android-app-in atası) — supabase/service/infra buradadır. */
    private val root: java.io.File get() = repoDir().parentFile!!
    private fun readRoot(rel: String): String = java.io.File(root, rel).readText()
    private fun existsRoot(rel: String): Boolean = java.io.File(root, rel).exists()

    private val migration: String
        get() = readRoot("supabase/migrations/0015_chat_v2_history_analytics.sql")

    // ═══ 1. Çat sistemi — sıfırdan (DB) ═══

    @Test
    fun `cat v2 migration normallasdirilmis saxlanma formatindadir`() {
        val sql = migration
        // 3 əsas cədvəl — JSONB blob YOX, relational
        assertTrue(sql.contains("CREATE TABLE public.conversations"))
        assertTrue(sql.contains("CREATE TABLE public.conversation_participants"))
        assertTrue(sql.contains("CREATE TABLE public.chat_messages"))
        // kursor səhifələmə (bigint identity) + oxunmamış (last_read_at)
        assertTrue(sql.contains("GENERATED ALWAYS AS IDENTITY"))
        assertTrue(sql.contains("last_read_at"))
        // keçmiş mesajların köçürülməsi (messages → chat_messages)
        assertTrue(sql.contains("kind = 'PERSONAL'"))
        // RLS
        assertTrue(sql.contains("ENABLE ROW LEVEL SECURITY"))
        // funksiyalar
        assertTrue(sql.contains("chat_send"))
        assertTrue(sql.contains("chat_conversations"))
        assertTrue(sql.contains("chat_history"))
        assertTrue(sql.contains("chat_mark_read"))
        assertTrue(sql.contains("chat_clear_for_me"))
    }

    @Test
    fun `cat v2 client modelleri ve oxuculari hazirdir`() {
        assertTrue(File(repoDir(), "$main/core/model/ChatV2.kt").exists())
        val models = read("$main/core/model/ChatV2.kt")
        assertTrue(models.contains("data class ChatConversation"))
        assertTrue(models.contains("data class ChatMsg"))
        assertTrue(models.contains("enum class MsgState"))
        val reader = read("$main/core/backend/SupabaseReader.kt")
        assertTrue(reader.contains("readConversations"))
        assertTrue(reader.contains("readChatHistory"))
        assertTrue(reader.contains("readPassHistory"))
        assertTrue(reader.contains("readReferralLinks"))
        assertTrue(reader.contains("readActivity"))
    }

    @Test
    fun `cat ui tam yeniden yazilib`() {
        val chats = read("$main/features/chats/ChatsScreen.kt")
        // yeni memar: vahid siyahı + ayrı otaq
        assertTrue(chats.contains("ConversationList"))
        assertTrue(chats.contains("ChatRoom"))
        assertTrue(chats.contains("openConversation"))
        assertTrue(chats.contains("loadOlderMessages")) // kursor səhifələmə
        assertTrue(chats.contains("DaySeparator")) // gün ayırıcıları
        assertTrue(chats.contains("TypingIndicator.rememberTyping")) // real-vaxt
        // köhnə iOS dili tamamilə silinib
        assertTrue(!chats.contains("IosLargeTitle"))
        assertTrue(!chats.contains("IosChatRow"))
        assertTrue(!chats.contains("IosSection"))
    }

    @Test
    fun `cat v2 engine funksiyalari report kanalindan asili deyil`() {
        val engine = engineAll()
        assertTrue(engine.contains("fun sendChatMessage"))
        assertTrue(engine.contains("fun openConversation"))
        assertTrue(engine.contains("fun openDmWith"))
        assertTrue(engine.contains("fun openEventChat"))
        assertTrue(engine.contains("fun openGroupChat"))
        // Loop 38: RPC adları AppEngine-dən ChatBackend-ə köçürüldü (vahid
        // backend obyekti — sıfırdan yazılış direktivi); assert də orada
        val chatBackend = read("$main/core/backend/ChatBackend.kt")
        assertTrue(chatBackend.contains("\"chat_send\""))
        assertTrue(chatBackend.contains("\"chat_mark_read\""))
        assertTrue(chatBackend.contains("\"chat_clear_for_me\""))
        assertTrue(chatBackend.contains("\"chat_open\""))
        assertTrue(chatBackend.contains("\"recontact_person\""))
        // engine çat funksiyaları ChatBackend-dən keçir (bağlantı assert-i)
        assertTrue(engine.contains("ChatBackend.send("))
        assertTrue(engine.contains("ChatBackend.history("))
        assertTrue(engine.contains("ChatBackend.recontact("))
        // köhnə API-lər qorunur (çağırış yerləri qırılmır)
        assertTrue(engine.contains("fun sendEventMessage"))
        assertTrue(engine.contains("fun sendFriendMessage"))
        assertTrue(engine.contains("fun sendGroupMessage"))
    }

    // ═══ 2. Ləğv edilənlər tarixçəsi + yenidən yaz ═══

    @Test
    fun `sene uygun insanlar gecdikleri tarixcesi ve yeniden yaz`() {
        val people = read("$main/features/people/PeopleScreen.kt")
        // Loop 38 direktivi: tarixçə düyməsi SAĞDA (actions slot) — Loop 31-in
        // sol yerləşdirməsi geri alındı
        assertTrue(people.contains("actions = {"))
        assertTrue(!people.contains("leading = {"))
        assertTrue(people.contains("Keçdiklərimin tarixçəsi"))
        assertTrue(people.contains("PassedHistorySheet"))
        assertTrue(people.contains("Yenidən yaz"))
        assertTrue(people.contains("recontactPerson"))
        // server funksiyaları
        val sql = migration
        assertTrue(sql.contains("read_pass_history"))
        assertTrue(sql.contains("recontact_person"))
    }

    // ═══ 3. Bildiriş oxundu — serverdə qalıcı ═══

    @Test
    fun `bildiris oxundu serverde yazilir`() {
        val sql = migration
        assertTrue(sql.contains("mark_notification_read"))
        assertTrue(sql.contains("mark_all_notifications_read"))
        val engine = engineAll()
        assertTrue(engine.contains("\"mark_all_notifications_read\""))
        assertTrue(engine.contains("fun markNotificationRead"))
        val notif = read("$main/features/notifications/NotificationsScreen.kt")
        assertTrue(notif.contains("markNotificationRead")) // toxunuş → oxundu
    }

    // ═══ 4. OTP — ayrı-ayrı ekranlar ═══

    @Test
    fun `otp iki ayrica ekranidir birlikde deyil`() {
        val verify = read("$main/features/auth/EmailVerifyScreen.kt")
        assertTrue(verify.contains("fun EmailVerifyScreen"))
        assertTrue(verify.contains("verifyOtp"))
        assertTrue(verify.contains("OtpBoxes"))
        val reset = read("$main/features/auth/PasswordResetScreen.kt")
        assertTrue(reset.contains("fun PasswordResetScreen"))
        assertTrue(reset.contains("ResetStep")) // 3 mərhələ
        assertTrue(reset.contains("verifyOtpForRecovery"))
        assertTrue(reset.contains("updatePassword"))
        // AuthScreen-də köhnə birgə rejimlər SİLİNİB
        val auth = read("$main/features/auth/AuthScreen.kt")
        assertTrue(!auth.contains("AuthMode.CODE"))
        assertTrue(!auth.contains("AuthMode.FORGOT"))
        assertTrue(auth.contains("onOpenVerify"))
        assertTrue(auth.contains("onOpenReset"))
        // backend: recovery OTP təsdiqi
        val backend = read("$main/core/backend/SupabaseBackend.kt")
        assertTrue(backend.contains("verifyOtpForRecovery"))
        assertTrue(backend.contains("resendEmailVerification"))
    }

    // ═══ 5. Coin — dəvət linkləri ═══

    @Test
    fun `referal link sistemi ve eyni insana ikinci link qorunmasi`() {
        val sql = migration
        assertTrue(sql.contains("CREATE TABLE public.referral_links"))
        assertTrue(sql.contains("CREATE TABLE public.referral_claims"))
        // EYNİ İNSANA İKİNCİ LİNK FAYDASIZ — unikal məhdudiyyət
        assertTrue(sql.contains("referral_claims_invitee_unique UNIQUE (invitee_id)"))
        assertTrue(sql.contains("create_referral_link"))
        assertTrue(sql.contains("claim_referral"))
        assertTrue(sql.contains("confirm_referral"))
        // yalnız TƏSDİQDƏ +100 XP
        assertTrue(sql.contains("'referral-' || v_claim.id::text, 100"))
        // UI: dəvət ekranı + deep link
        assertTrue(File(repoDir(), "$main/features/referrals/ReferralScreen.kt").exists())
        assertTrue(read("$main/features/referrals/ReferralScreen.kt").contains("createReferralLink"))
        val manifest = read("app/src/main/AndroidManifest.xml")
        assertTrue(manifest.contains("qoshul.az"))
        assertTrue(manifest.contains("/r/"))
        val ma = read("$main/MainActivity.kt")
        assertTrue(ma.contains("claimReferralCode"))
    }

    // ═══ 6. Universal tarixçə ═══

    @Test
    fun `butun funksiyalar ucun tarixce sistemi`() {
        val sql = migration
        assertTrue(sql.contains("CREATE TABLE public.activity_log"))
        assertTrue(sql.contains("record_activities"))
        assertTrue(sql.contains("list_activity"))
        val engine = engineAll()
        // mərkəzi qeyd kanalı — report() hook
        assertTrue(engine.contains("logActivityFrom(e)"))
        assertTrue(engine.contains("fun logActivity"))
        // UI ekranı + settings girişi
        assertTrue(File(repoDir(), "$main/features/history/HistoryScreen.kt").exists())
        assertTrue(read("$main/features/settings/SettingsScreen.kt").contains("Tarixçəm"))
    }

    // ═══ 7. Analitika + user izlənməsi ═══

    @Test
    fun `analitika sistemi izlenme ve dashboard`() {
        val sql = migration
        assertTrue(sql.contains("CREATE TABLE public.analytics_events"))
        assertTrue(sql.contains("track_events"))
        assertTrue(sql.contains("analytics_dashboard"))
        assertTrue(File(repoDir(), "$main/core/analytics/Analytics.kt").exists())
        val analytics = read("$main/core/analytics/Analytics.kt")
        assertTrue(analytics.contains("screen_view"))
        assertTrue(analytics.contains("fun track"))
        assertTrue(analytics.contains("fun flush"))
        // ekran baxışları RouteScreen-də
        assertTrue(read("$main/MainActivity.kt").contains("Analytics.screen"))
        // admin dashboard ekranı
        assertTrue(File(repoDir(), "$main/features/admin/AnalyticsScreen.kt").exists())
    }

    // ═══ 8. Reklamlar + Google Ads/Brevo inteqrasiya nöqtələri ═══

    @Test
    fun `reklamlar sistemi ve provayder novbeleri`() {
        assertTrue(File(repoDir(), "$main/core/ads/Ads.kt").exists())
        val ads = read("$main/core/ads/Ads.kt")
        assertTrue(ads.contains("interface AdProvider"))
        assertTrue(ads.contains("HouseAdsProvider"))
        // GOOGLE ADS inteqrasiya nöqtəsi (sonradan aktivləşəcək)
        assertTrue(ads.contains("GoogleAdsProvider"))
        assertTrue(ads.contains("INTEGRASİYA NÖQTƏSİ") || ads.contains("İNTEQRASİYA NÖQTƏSİ"))
        // feed reklam kartı — V0.104: köhnə FeedScreen silindi; reklam
        // qatı (AdProvider) qalır, kart Axın V3-ə gələcək fazada qayıdacaq
        assertTrue(
            "köhnə FeedScreen silindi (AdProvider qalır)",
            !java.io.File("$main/features/feed/FeedScreen.kt").exists(),
        )
        assertTrue(read("$main/features/xp/XpCardScreen.kt").contains("RewardedAdCard"))
        // BREVO mail inteqrasiya nöqtəsi (servis)
        assertTrue(existsRoot("service/src/mail.rs"))
        val mail = readRoot("service/src/mail.rs")
        assertTrue(mail.contains("Brevo"))
        assertTrue(mail.contains("api.brevo.com"))
        val cfg = readRoot("service/src/config.rs")
        assertTrue(cfg.contains("brevo_api_key"))
        val env = readRoot("infra/selfhost/.env.example")
        assertTrue(env.contains("BREVO_API_KEY"))
    }

    // ═══ 9. AI — M4 compose insident dərsi ═══

    @Test
    fun `m4 compose env istinadi duzelisilib`() {
        val compose = readRoot("infra/selfhost/docker-compose.m4.yml")
        // insident: boş env ilə yaradılırdı → jobs 401, AI açar oxunmurd
        assertTrue(compose.contains("--env-file ../../service/.env.m4"))
        assertTrue(compose.contains("İNSİDENT DƏRSİ"))
    }

    // ═══ 10. Naviqasiya ═══

    @Test
    fun `yeni route-lar baglanib`() {
        val nav = read("$main/core/ui/Nav.kt")
        assertTrue(nav.contains("data object History : Route"))
        assertTrue(nav.contains("data object Referrals : Route"))
        assertTrue(nav.contains("data object Analytics : Route"))
        assertTrue(nav.contains("leading:"))
        val ma = read("$main/MainActivity.kt")
        assertTrue(ma.contains("Route.History ->"))
        assertTrue(ma.contains("Route.Referrals ->"))
        assertTrue(ma.contains("Route.Analytics ->"))
    }
}
