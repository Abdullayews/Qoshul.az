package az.qoshul.app

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * LOOP 85 AUDİT — sahib direktivi:
 * „google login belə işləmir 129da. proqramda olan bütün server xətalarını
 * düzəldib apk olaraq öz sandboxunda yoxlamadan əvvəl dayana bilməzsən.
 * həm server həm də apk eyni filed axtarışını dəstəkləməli və hamsı üçün
 * ayarlar doğru olmalıdır“.
 *
 *  1) AUTH UX: 401 „Unauthorized“ raw dump-ı (skrinşot: URL/Headers
 *     ekranda) İSTİFADƏÇİ DİLİNDƏ tərcümə olunmalı; msg.take(160)
 *     kimi raw fallback YOX.
 *  2) EYNİ SAHƏ AXARIŞI: EventsScreen-in ÜÇ tabında (Yaxınlaşan / Mənim /
 *     Yaratdığım) EYNİ sahə dəsti (title, location, category, city)
 *     axtarılmalı — əvvəl mine/createdByMe yalnız title+location idi.
 *  3) UNİFY SKRİPTİ: infra/selfhost/unify-jwt-secrets.sh YENİ ≥32 simvollu
 *     sirr GENERƏ ETMƏLİDİR (PostgREST-in dəyişməz tələbi — 28 simvollu
 *     kanon sirr rest-i crash-loop-da saxlayırdı); 0055 miqrasiyası
 *     repoda olmalı (canlı DB-də tətbiq olundu — repo həqiqət mənbəyi).
 */
class Loop85AuditTest {

    private fun repoDir(): File {
        var d: File? = File(System.getProperty("user.dir") ?: ".")
        while (d != null && !File(d, "settings.gradle.kts").exists()) {
            d = d.parentFile
        }
        return checkNotNull(d) { "repo kökü tapılmadı" }
    }

    private fun src(rel: String): String = File(repoDir(), rel).readText()

    private val authScreen = "app/src/main/java/az/qoshul/app/features/auth/AuthScreen.kt"
    private val eventsScreen = "app/src/main/java/az/qoshul/app/features/events/EventsScreen.kt"

    @Test
    fun `auth_401_raw_dump_gostermir_terculme_var`() {
        val f = src(authScreen)
        assertFalse(
            "raw exception dump-ı (msg.take(160)) qayıtmış — istifadəçiyə " +
                "„URL:/Headers:“ texniki məlumatı GÖSTƏRİLMƏMƏLİDİR (skrinşot)",
            f.contains("msg.take(160)"),
        )
        assertTrue(
            "401 Unauthorized üçün istifadəçi dilli tərcümə tapılmadı",
            Regex("msg\\.contains\\(\"Unauthorized\"[^)]*\\)").containsMatchIn(f),
        )
        assertTrue(
            "Google axını raw fallback friendlyServerMsg ilə əvəzlənməlidir",
            f.contains("friendlyServerMsg(msg,"),
        )
        assertTrue(
            "helper friendlyServerMsg elan edilməlidir",
            f.contains("fun friendlyServerMsg("),
        )
    }

    @Test
    fun `events_uc_tabda_eyni_saheler_axtarilir`() {
        val f = src(eventsScreen)
        val full = "ok(it.title, it.location, it.category, it.city)"
        val count = Regex(Regex.escape(full)).findAll(f).count()
        assertTrue(
            "ÜÇ tabda eyni 4 sahə dəsti (title, location, category, city) " +
                "axtarılmalı — tapıldı: $count (upcoming + mine + createdByMe)",
            count >= 3,
        )
        assertFalse(
            "mine/createdByMe tabları yalnız title+location axtarır — " +
                "eyni sahə qaydası pozulur",
            Regex("ok\\(it\\.title, it\\.location\\)\\s*\\)").containsMatchIn(f),
        )
    }

    @Test
    fun `unify_jwt_secrets_yeni_32plus_sirr_generasiya_edir`() {
        val f = src("../infra/selfhost/unify-jwt-secrets.sh")
        assertTrue(
            "unify-jwt-secrets.sh YENİ təsadüfi sirr generasiya etməlidir " +
                "(openssl rand) — köhnə 28-simvollu kanon sirri götürmək " +
                "PostgREST-i crash-loop-da saxlayır",
            f.contains("openssl rand -hex 22"),
        )
        assertTrue(
            "≥32 simvol uzunluq yoxlaması olmalıdır",
            f.contains("-lt 32"),
        )
        assertTrue(
            "sağlamlıq yoxlaması (rest healthy gözləmə) olmalıdır",
            f.contains("supabase-rest"),
        )
    }

    @Test
    fun `migration_0055_repoda_ve_ledgerde`() {
        val file = File(repoDir(), "../supabase/migrations/0055_rpc_route_visibility.sql")
        assertTrue("0055 miqrasiyası repoda olmalıdır (canlı DB-də tətbiq edilib)", file.exists())
        val f = file.readText()
        assertTrue(
            "0055 blanket anon qranını + service_role guard-ı ehtiva etməlidir",
            f.contains("grant execute on function") &&
                f.contains("assert_service_role"),
        )
    }
}
