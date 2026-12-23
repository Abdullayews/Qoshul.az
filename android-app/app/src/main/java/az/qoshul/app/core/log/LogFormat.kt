package az.qoshul.app.core.log

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.regex.Pattern

/** Log kateqoriyası — sətir başlığındaki qısa etiket (`[NET]`, `[AUTH]`…). */
enum class LogCat(val tag: String) {
    /** Tətbiq/Activity həyat dövrü (start, resume, pause, bg). */
    LIFE("LIFE"),
    /** Naviqasiya: tab keçidi, push/pop. */
    NAV("NAV"),
    /** İstifadəçi əməliyyatı (düymə, hadisə). */
    USER("USER"),
    /** Giriş/çıxış, sessiya statusu, token yenilənmə. */
    AUTH("AUTH"),
    /** Şəbəkə: hər HTTP sorğu/cavab + connectivity. */
    NET("NET"),
    /** Server funksiyaları (RPC) və sorğu nəticələri. */
    DB("DB"),
    /** Realtime kanallar. */
    RT("RT"),
    /** Sistem: konfiqurasiya, yaddaş, trim, yeniləmə yoxlaması. */
    SYS("SYS"),
    /** Üçüncü tərəf SDK (supabase-kt, MapLibre) öz logları. */
    SDK("SDK"),
    /** Performans ölçmələri. */
    PERF("PERF"),
    /** Xəta / çökmə. */
    ERR("ERR"),
    /** Rust nüvə (JNI) çağırışları. */
    JNI("JNI"),
}

/**
 * Sətir formatı — saf funksiyalar (JVM testlərdə sübutlu).
 *
 * Vaxt: LOKAL vaxt + zona ofseti (`2026-12-21 14:03:05.123 +0400`).
 * Server loqları UTC-dir; ofset sətirdə olanda müqayisə üçün hesab
 * aparmaq lazım gəlmir.
 */
object LogFormat {

    private const val TS_FORMAT = "yyyy-MM-dd HH:mm:ss.SSS Z"
    private val TS: ThreadLocal<SimpleDateFormat> = ThreadLocal.withInitial {
        SimpleDateFormat(TS_FORMAT, Locale.US)
    }

    private val MULTI_SPACE: Pattern = Pattern.compile(" {2,}")

    fun stamp(ms: Long): String = TS.get()!!.format(Date(ms))

    /** `2026-12-21 14:03:05.123 +0400 [NET] mesaj` */
    fun line(ms: Long, cat: LogCat, msg: String): String =
        "${stamp(ms)} [${cat.tag}] $msg"

    /** Uzun mətni kəsir: sona itirilən simvol sayı yazılır. */
    fun clip(s: String?, max: Int): String {
        if (s == null) return ""
        return if (s.length <= max) s else s.take(max) + "…(+" + (s.length - max) + ")"
    }

    /** Yeni sətir/tabları boşluğa çevirir, ardıcıl boşluqları yığır. */
    fun oneLine(s: String?): String {
        if (s.isNullOrEmpty()) return ""
        return MULTI_SPACE.matcher(
            s.replace('\n', ' ').replace('\r', ' ').replace('\t', ' ')
        ).replaceAll(" ").trim()
    }

    /**
     * Xətanın qısa şəkli: sinif, mesaj, səbəb zənciri və üst çərçivələr.
     * Stack trace-in tam variantı yalnız çökmədə yazılır ([throwableFull]).
     */
    fun throwable(t: Throwable, frames: Int = 8, maxChars: Int = 1500): String {
        return runCatching { buildThrowable(t, frames) }.getOrElse { t.javaClass.name }
            .let { clip(it, maxChars) }
    }

    /** Çökmə üçün tam stack trace (səbəb zənciri ilə). */
    fun throwableFull(t: Throwable, maxChars: Int = 8000): String =
        clip(buildThrowable(t, Int.MAX_VALUE), maxChars)

    private fun buildThrowable(t: Throwable, frames: Int): String {
        val sb = StringBuilder(256)
        var cur: Throwable? = t
        var depth = 0
        while (cur != null && depth < 8) {
            if (depth > 0) sb.append("\nCaused by: ")
            sb.append(cur.javaClass.name)
            val m = cur.message
            if (!m.isNullOrBlank()) sb.append(": ").append(LogRedactor.scrub(m))
            val st = cur.stackTrace
            val n = minOf(frames, st.size)
            for (i in 0 until n) {
                sb.append("\n    at ").append(st[i].toString())
            }
            if (frames < st.size) sb.append("\n    … +").append(st.size - frames).append(" çərçivə")
            cur = cur.cause
            depth++
        }
        return sb.toString()
    }
}
