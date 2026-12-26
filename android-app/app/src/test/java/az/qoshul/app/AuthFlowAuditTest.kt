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
        // Loop 80 (warning=0): explicit File? — platform-null xətasız
        var d: File? = File(System.getProperty("user.dir") ?: ".")
        while (d != null && !File(d, "settings.gradle.kts").exists()) {
            d = d.parentFile
        }
        return checkNotNull(d) { "repo kökü tapılmadı" }
    }

    private fun src(rel: String): String = File(repoDir(), rel).readText()

    private val main = "app/src/main/java/az/qoshul/app/MainActivity.kt"
    private val am = "app/src/main/java/az/qoshul/app/core/auth/AuthManager.kt"
    private val engine = "app/src/main/java/az/qoshul/app/core/engine/Core.kt"

    /** Loop 63: AppEngine parçalandı — audit mənbəsi bütün engine paketidir. */
    // Loop 80 (warning=0): listFiles() File? — ?. + elvis ilə təhlükəsiz.
    private fun engineAll(): String =
        File(repoDir(), engine).parentFile
            ?.listFiles()?.filter { it.name.endsWith(".kt") }
            ?.sortedBy { it.name }?.joinToString("\n") { it.readText() }
            ?: ""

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
        val e = engineAll()
        assertTrue(
            "applyServerData profil gələndə AuthManager.onProfileLoaded çağırmalıdır (server onboarded qərarı)",
            engineAll().contains("AuthManager.onProfileLoaded(it.onboarded)"),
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
        // Təməl zənciri + 0007: PGRST202 kökü TAM aradan qaldırılıb.
        // Funksiya TƏK jsonb parametr qəbul edir (PostgREST „single unnamed
        // json parameter“) — istənilən açar alt dəsti işləyir; DEFAULT
        // arqument yoxdur, adlı-imza axtarışı ümumiyyətlə yoxdur.
        // D-200: 0007 tarixi mənbədir (fn_ adı ilə); yeni ad save_profile
        // 0009 RENAME-dən gəlir — hər ikisi aşağıda yoxlanılır.
        val m = src("../supabase/migrations/0007_jsonb_rpc_and_username.sql")
        assertTrue(
            "save_profile tək jsonb parametrli olmalıdır (0007, tarixi fn_ adı)",
            m.contains("CREATE OR REPLACE FUNCTION public.fn_save_profile(jsonb) RETURNS boolean"),
        )
        assertTrue(
            "köhnə 21-parametrli imza DROP edilməlidir",
            Regex("DROP FUNCTION IF EXISTS public\\.fn_save_profile\\(p_first_name").containsMatchIn(m),
        )
        assertFalse(
            "api sxemində funksiya qalmayıb",
            Regex("function\\s+api\\.", RegexOption.IGNORE_CASE).containsMatchIn(m),
        )
        val m9 = src("../supabase/migrations/0009_rename_rpc_and_columns.sql")
        assertTrue(
            "D-200: fn_save_profile(jsonb) → save_profile",
            m9.contains("ALTER FUNCTION public.fn_save_profile(jsonb) RENAME TO save_profile;"),
        )
    }
}
