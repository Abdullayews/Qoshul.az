package az.qoshul.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * D-188 qoruyucu source-audit testi — giriş sistemi sıfırdan quruldu:
 *
 *   1) „Giriş yoxlanılır…“ / „Profil yüklənir…“ loading ekranları TAM SİLİNDİ
 *      (sahib direktivi 2026-11-28)
 *   2) Qərar mərkəzi AuthManager — SignedOut/SignedIn(onboarded?)
 *   3) Google → AuthManager.signInWithGoogle (vahid axın)
 *   4) Mövcud istifadəçi onboarding görmür: onboarded keşi + serverdən
 *      onProfileLoaded(onboarded=true) → ANA MENYU birbaşa
 *   5) PGRST203 kökü: 0017 overload DROP (save_profile və s.) —
 *      regression yoxdursa bu test yaşıl qalır
 */
class AuthFlowAuditTest {

    private fun repoDir(): File {
        var d = File(System.getProperty("user.dir"))
        while (d != null && !File(d, "settings.gradle.kts").exists()) {
            d = d.parentFile
        }
        return checkNotNull(d) { "repo kökü tapılmadı" }
    }

    private fun src(rel: String): String = File(repoDir(), rel).readText()

    private val main = "app/src/main/java/az/qoshul/app/MainActivity.kt"
    private val am = "app/src/main/java/az/qoshul/app/core/auth/AuthManager.kt"
    private val engine = "app/src/main/java/az/qoshul/app/core/engine/AppEngine.kt"

    @Test
    fun `loading_ekranlari_tam_silinib()`() {
        val f = src(main)
        assertFalse(
            "„Giriş yoxlanılır…“ loader-i qayıdıb (D-188 qadağa) — AuthManager disk sessiyasını gözləmədən oxuyur",
            f.contains("Giriş yoxlanılır"),
        )
        assertFalse(
            "„Profil yüklənir…“ loader-i qayıdıb (D-188 qadağa) — profil arxa planda gəlir, ana menyu gözləməz",
            f.contains("Profil yüklənir"),
        )
        assertFalse(
            "SessionRestoreLoader komponenti qayıdıb (D-188 qadağa)",
            f.contains("SessionRestoreLoader"),
        )
        assertFalse(
            "ProfileLoadingScreen komponenti qayıdıb (D-188 qadağa)",
            f.contains("ProfileLoadingScreen"),
        )
    }

    @Test
    fun `qerar_merkezi_authmanager_dir()`() {
        val m = src(main)
        assertTrue(
            "MainActivity AuthManager.state oxumalıdır (D-188 vahid qərar)",
            m.contains("AuthManager.state"),
        )
        assertTrue(
            "MainActivity AuthManager.start çağırmalıdır (app açılışı)",
            m.contains("AuthManager.start()"),
        )
        // SignedIn(onboarded=true) → MainShell (ana menyu BİRBAŞA)
        assertTrue(
            "SignedIn(onboarded=true) → MainShell (ana menyu) olmalıdır",
            m.contains("true -> MainShell"),
        )
        val a = src(am)
        assertTrue(
            "AuthManager Phase.SignedIn(onboarded: Boolean?) modeli olmalıdır (null = profil gözləmə, loader YOX)",
            a.contains("data class SignedIn(val onboarded: Boolean?)"),
        )
        assertTrue(
            "AuthManager onboarding keşi (restart ani ana menyu) olmalıdır",
            a.contains("Settings()") && a.contains("cachedOnboarded"),
        )
    }

    @Test
    fun `mevcud_istifadeci_onboarding_gormur()`() {
        val e = src(engine)
        assertTrue(
            "applyServerData profil gələndə AuthManager.onProfileLoaded çağırmalıdır (server onboarded qərarı)",
            e.contains("AuthManager.onProfileLoaded(it.onboarded)"),
        )
        // finishOnboarding gövdəsində onProfileLoaded(true) var:
        val fo = e.indexOf("fun finishOnboarding")
        assertTrue(
            "finishOnboarding → AuthManager.onProfileLoaded(true) (ana menyu ANİ + keş)",
            fo >= 0 && e.indexOf("AuthManager.onProfileLoaded(true)", fo) >= 0,
        )
        assertTrue(
            "signOut → AuthManager.resetToSignedOut (çıxışda ana menyu bağlanır)",
            e.contains("AuthManager.resetToSignedOut()"),
        )
    }

    @Test
    fun `pgrst_koku_tezden_yaradilib_tek_jsonb_parametr`() {
        // V0.107 sıfırdan zənciri: PGRST202 kökü TAM aradan qaldırılıb.
        // save_profile TƏK ADSIZ jsonb parametr qəbul edir (PostgREST
        // „single unnamed json parameter“) — istənilən açar alt dəsti
        // işləyir; adlı-imza axtarışı ümumiyyətlə yoxdur.
        val m = src("../supabase/migrations/0104_functions_profiles.sql")
        assertTrue(
            "save_profile tək adsız jsonb parametrli olmalıdır (v0.107)",
            m.contains("create or replace function public.save_profile(jsonb) returns boolean"),
        )
        assertTrue(
            "body TAM jsonb parametrə düşür (\$1 alias)",
            m.contains("p_payload jsonb := \$1;"),
        )
        assertFalse(
            "api sxemində funksiya qalmayıb",
            Regex("function\\s+api\\.", RegexOption.IGNORE_CASE).containsMatchIn(m),
        )
        assertTrue(
            "save_profile üçün adlı overload YOXDUR",
            !Regex("function\\s+public\\.save_profile\\s*\\(p_").containsMatchIn(m),
        )
    }


}
