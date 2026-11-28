package az.qoshul.app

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
 *   5) PGRST203 kökü: 0017 overload DROP (fn_save_profile və s.) —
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
            Regex("phase\.onboarded\).*\n*.*true -> MainShell", RegexOption.DOT_MATCHES_ALL)
                .containsMatchIn(m) || m.contains("true -> MainShell"),
        )
        val a = src(am)
        assertTrue(
            "AuthManager Phase.SignedIn(onboarded: Boolean?) modeli olmalıdır (null = profil gözləmə, loader YOX)",
            a.contains("data class SignedIn(val onboarded: Boolean?)"),
        )
        assertTrue(
            "AuthManager onboarding keşi (restart ani ana menyu) olmalıdır",
            a.contains("qoshul_auth") && a.contains("cachedOnboarded"),
        )
    }

    @Test
    fun `mevcud_istifadeci_onboarding_gormur()`() {
        val e = src(engine)
        assertTrue(
            "applyServerData profil gələndə AuthManager.onProfileLoaded çağırmalıdır (server onboarded qərarı)",
            e.contains("AuthManager.onProfileLoaded(it.onboarded)"),
        )
        assertTrue(
            "finishOnboarding → AuthManager.onProfileLoaded(true) (ana menyu ANİ + keş)",
            Regex("finishOnboarding[\\s\\S]*?AuthManager\.onProfileLoaded\\(true\\)")
                .containsMatchIn(e),
        )
        assertTrue(
            "signOut → AuthManager.resetToSignedOut (çıxışda ana menyu bağlanır)",
            e.contains("AuthManager.resetToSignedOut()"),
        )
    }

    @Test
    fun `pgrst203_koku_0017_overload_drop_edilib()`() {
        val m = src("../supabase/migrations/0017_drop_overloaded_functions.sql")
        assertTrue(
            "0017 fn_save_profile köhnə overload-unu DROP etməlidir (PGRST203 kökü)",
            m.contains("drop function if exists public.fn_save_profile"),
        )
        assertTrue(
            "0017 PostgREST keşini reload etməlidir (reload schema)",
            m.contains("notify pgrst, 'reload schema'"),
        )
        assertTrue(
            "0017 overload qoruyucu assert olmalıdır (regression qarşısı)",
            m.contains("hələ də overload var"),
        )
    }
}
