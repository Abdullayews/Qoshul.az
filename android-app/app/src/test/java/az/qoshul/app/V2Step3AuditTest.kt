package az.qoshul.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * V2 ADDIM 3 qoruyucu source-audit testi — mənbə:
 * docs/QOSHUL_V2_MASTER_SPEC.md (Addım 3/8 — Onboarding & Seed).
 *
 *   1) Onboarding: Şəhər → Məqsəd Nişanı → ≥3 Maraq ardıcıllığı
 *      (IntentBadgeStep) + finishOnboarding → icma çatı + bələdçi;
 *   2) Cold-start fallback: <3 tədbir → İlk Planı Sən Yarat +
 *      Azərbaycan üzrə Populyar Tədbirlər + Keçmiş Uğurlu Görüşlər;
 *   3) 0036 seed: 12 məkan + 8 tur + 10 tədbir + 15 post + bələdçi botu
 *      + guide_bot_ensure RPC.
 */
class V2Step3AuditTest {

    private fun repoDir(): File {
        var d = File(System.getProperty("user.dir"))
        while (d != null && !File(d, "supabase/migrations").isDirectory) {
            d = d.parentFile
        }
        return checkNotNull(d) { "repo kökü tapılmadı" }
    }

    private fun read(rel: String): String = File(repoDir(), rel).readText()

    private val main: String get() = "android-app/app/src/main/java/az/qoshul/app"

    // ═══ 1. Onboarding axını ═══

    @Test
    fun `V2 onboarding şəhərdən məqsədə sonra maraqlara gedir`() {
        val onb = read("$main/features/onboarding/OnboardingScreen.kt")
        val order = listOf(
            "2 -> AboutStep", "3 -> IntentBadgeStep", "4 -> InterestsStep",
        )
        order.forEach {
            assertTrue("onboarding sırası: $it olmalıdır", onb.contains(it))
        }
        assertTrue(
            "IntentBadgeStep kompozu Məqsəd Nişanı seçir",
            onb.contains("private fun IntentBadgeStep") &&
                onb.contains("engine.setIntentBadge(picked)"),
        )
    }

    @Test
    fun `V2 onboarding sonu icma çatına qoşur və bələdçi salamlayır`() {
        val engine = read("$main/core/engine/AppEngine.kt")
        assertTrue(
            "finishOnboarding city chat qoşulması çağırmalıdır",
            engine.contains("communityChatJoin(cityV)"),
        )
        assertTrue(
            "finishOnboarding bələdçi dialoqu başlatmalıdır",
            engine.contains("SyncEvent.GuideBotIntent"),
        )
        val map = read("$main/core/backend/MapEvent.kt")
        assertTrue(
            "GuideBotIntent → guide_bot_ensure RPC",
            map.contains("\"guide_bot_ensure\""),
        )
    }

    // ═══ 2. Cold-start fallback ═══

    @Test
    fun `V2 cold-start fallback 3 bölməsi EventsScreen-dədir`() {
        val ev = read("$main/features/events/EventsScreen.kt")
        assertTrue(
            "İlk Planı Sən Yarat! CTA kartı olmalıdır",
            ev.contains("İlk Planı Sən Yarat!"),
        )
        assertTrue(
            "Azərbaycan üzrə Populyar Tədbirlər bölməsi olmalıdır",
            ev.contains("Azərbaycan üzrə Populyar Tədbirlər"),
        )
        assertTrue(
            "Keçmiş Uğurlu Görüşlər arxivi olmalıdır",
            ev.contains("Keçmiş Uğurlu Görüşlər"),
        )
        assertTrue(
            "fallback yalnız az nəticə + filtr aktiv OLMAYANDA göstərilir",
            ev.contains("list.size < 3") && ev.contains("q.isEmpty()"),
        )
        // 0.96: Tədbirlər MÜSTƏQİL ekrandır — onCreate hooku shell-dən
        // EventsScreen-ə birbaşa gedir; FeedScreen öz parametrini saxlayır
        assertTrue(
            "onCreate hooku shell→EventsScreen birbaşa (müstəqil ekran)",
            read("$main/features/shell/AppShell.kt").contains("onCreate = onOpenCreate") &&
                read("$main/features/events/EventsScreen.kt").contains("onCreate"),
        )
        assertTrue(
            "FeedScreen onCreate parametri qalır (CTA üçün)",
            read("$main/features/feed/FeedScreen.kt").contains("onCreate: (() -> Unit)? = null"),
        )
    }

    // ═══ 3. 0036 seed ═══

    @Test
    fun `V2 seed 12 məkan 8 tur 10 tədbir 15 post və bələdçi daşıyır`() {
        val sql = read("supabase/migrations/0036_v2_seed.sql")
        // distinct: id-lər linked_event/venue qeydlərində TƏKRARLANIR —
        // say fərqli id-lər üzərindən aparılır (12 məkan + linklər).
        fun distinctCount(re: Regex) = re.findAll(sql).map { it.value }.distinct().count()
        assertEquals("12 partnyor məkan", 12, distinctCount(Regex("'seed-venue-\\d+'")))
        assertEquals("8 tur", 8, distinctCount(Regex("'seed-tur-\\d+'")))
        assertEquals("10 icma tədbiri", 10, distinctCount(Regex("'seed-evt-\\d+'")))
        assertEquals("15 icma paylaşımı", 15, distinctCount(Regex("'seed-pst-\\d+'")))
        assertTrue("bələdçi bot profili", sql.contains("qoshul.beledci"))
        assertTrue("guide_bot_ensure RPC", sql.contains("public.guide_bot_ensure"))
        assertTrue(
            "seed profilləri parolsuzdur (giriş mümkün deyil)",
            sql.contains("'qoshul.beledci@qoshul.az', ''"),
        )
        assertTrue(
            "şəhər icma çatı RPC-dən əvvəl yaranmış (0035)",
            read("supabase/migrations/0035_v2_ecosystem.sql").contains("public.community_chat_join"),
        )
    }
}
