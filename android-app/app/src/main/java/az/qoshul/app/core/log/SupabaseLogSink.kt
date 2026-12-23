package az.qoshul.app.core.log

import io.github.jan.supabase.logging.LogLevel
import io.github.jan.supabase.logging.SupabaseLoggingProcessor

/**
 * Loop 68 — supabase-kt SDK-nin daxili loqlarını AppLog-a yöəldir.
 *
 * SDK (auth-kt, postgrest-kt, realtime-kt) öz hadisələrini — sessiyanın
 * yüklənməsi, token yenilənməsi, kanala qoşulma, xəta — bu processorə
 * göndərir. Deməli diaqnostikada „token yenilənmədi“ hadisəsini
 * təxmini yox, kitabxananın öz qeydi ilə sübut edirik.
 *
 * SDK özü sessiya/token-ləri `StringMasking` ilə maskalayır; buradan
 * keçən hər sətir əlavə olaraq LogRedactor-dan da keçir.
 */
object SupabaseLogSink : SupabaseLoggingProcessor {

    override fun isEnabled(level: LogLevel): Boolean = true

    override fun processLog(level: LogLevel, tag: String, throwable: Throwable?, message: String) {
        val t = throwable?.let { " — ${LogFormat.throwable(it, 3)}" } ?: ""
        AppLog.sdk("supabase:${level.name.take(1)} $tag · $message$t")
    }
}
