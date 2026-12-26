package az.qoshul.app.core.log

/*
 * ════════════════════════════════════════════════════════════════════
 * Loop 68 (sahib direktivi 2026-12-21: „proqram istifadə olunarkən olan
 * hərşeyin loglarını saxla“) — LOG MASKALAYICI.
 *
 * Loqlar istifadəçinin Download qovluğunda adi mətn faylıdır və sahibə
 * mesajla göndərilir. Deməli iki şey eyni anda doğrudur:
 *   1) diaqnostika üçün maksimum məlumat (URL, status, cavab, xəta);
 *   2) heç bir sirr (şifrə, OTP, JWT, API açarı) və başqa istifadəçilərin
 *      şəxsi mətni (söhbət mesajı) ora düşmür.
 *
 * Prinsip: STRUKTUR YAZILIR, MƏZMUN YOX. Hər sətir fayla düşməzdən əvvəl
 * buradan keçir (vahid nöqtə — çağıran tərəf nə yazarsa yazsın).
 *
 * Saf Kotlin (Android asılılığı YOX) — JVM unit testləri ilə sübutlu.
 * ════════════════════════════════════════════════════════════════════
 */

import java.util.regex.Matcher
import java.util.regex.Pattern

object LogRedactor {

    const val MASK = "***"

    /**
     * Həssas açar = dəyər cütlüyü. Açar adları JSON/form/query üçün eyni
     * sətirtdə tapılır: "password":"x", password=x, 'otp': 'x'.
     *
     * `(?<![A-Za-z0-9_])` — söz başı: `spinner=` / `typing=` kimi adların
     * içindəki `pin`/`otp` yanlış maskalanmasın. `(?:[a-z0-9]+_)?` —
     * `user_password`, `map_pin` kimi prefiksli adlar da əhatə olunur.
     * `status_code`, `error_code` QEYD: `code` açar siyahısında YOXDUR
     * (çox ümumi — diaqnostikanın özünü itirərdi).
     */
    private val KEY_VALUE: Pattern = Pattern.compile(
        "((?<![A-Za-z0-9_])[\"']?(?i:(?:[a-z0-9]+_)?(?:password|passwd|passcode|pwd|" +
            "otp|pin|token|apikey|api_key|secret|authorization)[a-z0-9_]*)" +
            "[\"']?\\s*[:=]\\s*)(?:\"(?:[^\"\\\\]|\\\\.)*\"|'[^']*'|[^\\s,;&}\\]\"']+)"
    )

    /** Şifrərlə mətn: `Bearer eyJ…` / `Basic …`. */
    private val BEARER: Pattern = Pattern.compile("(?i)\\b(Bearer|Basic)\\s+[A-Za-z0-9\\-._~+/]+=*")

    /** JWT — hər hansı yerdə (açarsız qalıb belə tapılır). */
    private val JWT: Pattern =
        Pattern.compile("\\beyJ[A-Za-z0-9_-]{4,}\\.[A-Za-z0-9_-]{4,}\\.[A-Za-z0-9_-]*")

    /** Kitabxana/portal açar formatları. */
    private val SB_KEY: Pattern = Pattern.compile("\\bsb_(?:publishable|secret)_[A-Za-z0-9_-]{8,}")
    private val GOOGLE_KEY: Pattern = Pattern.compile("\\bAIza[0-9A-Za-z_-]{35}\\b")
    private val SK_KEY: Pattern = Pattern.compile("\\bsk-[A-Za-z0-9_-]{16,}")
    private val GH_TOKEN: Pattern = Pattern.compile("\\bgh[pousr]_[A-Za-z0-9]{20,}")

    /** E-poçt — qismən maska: ilk simvol + domen saxlanılır (`j***@gmail.com`). */
    private val EMAIL: Pattern = Pattern.compile(
        "(?<![A-Za-z0-9._%+-])([A-Za-z0-9])[A-Za-z0-9._%+-]*(@[A-Za-z0-9.-]+\\.[A-Za-z]{2,})"
    )

    /**
     * Sərbəst mətn sahələri (söhbət mətni, AI sualı, bio): dəyər `[text N]`
     * olur — N = simvol sayı. Məzmun yox, amma „boş deyildi / 42 simvol“
     * diaqnostikası qalır. `message`/`error`/`hint` saxlanılır — bunlar
     * serverin diaqnostik mesajıdır.
     */
    private val FREE_TEXT: Pattern = Pattern.compile(
        "((?<![A-Za-z0-9_])[\"']?(?i:(?:[a-z0-9]+_)?(?:text|content|caption|bio|about|query|" +
            "prompt|answer|last_message|message_text)[a-z0-9_]*)[\"']?\\s*[:=]\\s*)" +
            "(\"(?:[^\"\\\\]|\\\\.)*\"|'[^']*')"
    )

    /** Tam maskalanacaq URL query açarları (`?token=…&x=1` — KEY_VALUE artıq əhatə edir). */

    /** Tam sətri maskalayır. Heç vaxt exception atmır. */
    fun scrub(input: String): String {
        if (input.isEmpty()) return input
        var s = input
        runCatching {
            // 1) sərbəst mətn → uzunluq işarəsi (dəyərin içində sirr ola bilər,
            //    ona görə əvvəl sərbəst mətni qısaltırıq)
            s = replaceText(s)
            // 2) şifrərlə mətn — AÇAR-DƏYƏRDƏN ƏVVƏL: yoxsa `Authorization: Basic xyz`
            //    sətrində açar-dəyər qayası `Basic`-i dəyər sayır, əsl sirr (xyz)
            //    açıq qalırdı
            s = BEARER.matcher(s).replaceAll("$1 $MASK")
            // 3) sirr açarları
            s = KEY_VALUE.matcher(s).replaceAll("$1$MASK")
            // 4) token formatları
            s = JWT.matcher(s).replaceAll("[jwt]")
            s = SB_KEY.matcher(s).replaceAll("[sb-key]")
            s = GOOGLE_KEY.matcher(s).replaceAll("[google-key]")
            s = SK_KEY.matcher(s).replaceAll("[sk-key]")
            s = GH_TOKEN.matcher(s).replaceAll("[gh-token]")
            // 5) e-poçt
            s = EMAIL.matcher(s).replaceAll("$1***$2")
        }.onFailure {
            // Maskalama zamanı hər hansı xəta: təhlükəsiz tərəf — dəyəri tam gizlət.
            return MASK
        }
        return s
    }

    /** Sərbəst mətn dəyərlərini `[text N]` edir. */
    private fun replaceText(s: String): String {
        val m = FREE_TEXT.matcher(s)
        // StringBuffer: Matcher.appendReplacement(StringBuilder, …) yalnız
        // API 34-dən var — Android 13 və aşağısında NoSuchMethodError verərdi
        val sb = StringBuffer(s.length)
        while (m.find()) {
            val raw = m.group(2) ?: continue
            val inner = raw.substring(1, raw.length - 1)
            m.appendReplacement(
                sb,
                Matcher.quoteReplacement((m.group(1) ?: "") + "[text " + inner.length + "]"),
            )
        }
        m.appendTail(sb)
        return sb.toString()
    }
}
