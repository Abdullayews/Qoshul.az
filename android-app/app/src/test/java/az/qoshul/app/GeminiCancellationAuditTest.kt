package az.qoshul.app

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * AND-003 qoruyucu source-audit testi (defter, Loop 59-da düzəldildi):
 * `GeminiClient.chat` suspend funksiyasında `CancellationException`
 * yuxarı ötürülməlidir (ləğv = xəta deyil — kotlinx.coroutines əsası:
 * udulan ləğv coroutine-i yarımçıq „xəta“ yoluna salır və safety hooka
 * yalançı siqnal verir).
 *
 * Davranış səviyyəsində sinif HTTP+auth stackindən asılı olduğundan
 * (Supabase client, CIO HttpClient) repo ənənəsi üzrə SOURCE-audit
 * qorunur (TokenAuditTest modeli): düzəliş əksər halda regressiya
 * olaraq yenə silinərsə bu test QIRMIZI olur.
 */
class GeminiCancellationAuditTest {

    private fun repoDir(): File {
        
        // Loop 80 (warning=0): explicit File? — platform-null xətasız
        var dir: File? = File(System.getProperty("user.dir") ?: ".")
                while (dir != null && !File(dir, "settings.gradle.kts").exists())) {
                        dir = dir.parentFile
                }
                return checkNotNull(dir) { "repo kökü tapılmadı" }
        }

    @Test
    fun `gemini client ləvği xəta kimi udulmur`() {
        val f = File(
            repoDir(),
            "app/src/main/java/az/qoshul/app/core/backend/GeminiClient.kt",
        )
        assertTrue("GeminiClient.kt tapılmadı", f.exists())
        val src = f.readText()
        val rethrowIdx = src.indexOf("throw ce")
        val genericIdx = src.indexOf("catch (t: Throwable)")
        assertTrue(
            "AND-003 regressiya: CancellationException rethrow-u yoxdur",
            rethrowIdx > 0,
        )
        assertTrue(
            "AND-003 regressiya: rethrow generic catch-dən ƏVVƏL olmalıdır",
            genericIdx > rethrowIdx,
        )
    }
}
