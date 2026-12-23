package az.qoshul.app.core.backend

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import io.github.jan.supabase.postgrest.postgrest
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject

/*
 * ════════════════════════════════════════════════════════════════════
 * QOSHUL API — LOOP 61 SIFIRDAN VAHİD SERVER ƏLAQƏ QATI (sahib
 * direktivi 2026-12-17: „bu dəfə tam olaraq server ilə olan əlaqə
 * yenidən və düzgün yazılmalıdır“).
 *
 * ƏVVƏLKİ durum: hər backend faylı öz runCatching + öz xəta mətni +
 * heç bir timeout/retry ilə işləyirdi; şəbəkə xətaları raw string
 * kimi UI-a düşürdü, zəif şəbəkədə çağırışlar sonsuz asılıqalırdı.
 *
 * YENİ QAT (bütün server əlaqəsi buradan keçir):
 *  1. TYPED XƏTALAR — [QoshulApiError] sealed ailəsi: xəta NÖVÜ aydın
 *     (şəbəkə / vaxtaşımı / auth / server / rate-limit / parse / boş),
 *     UI hər növ üçün düzgün mesaj göstərir (raw text YOX);
 *  2. TIMEOUT — hər çağırışa 15 s (P0.3 qaydası): sonsuz spinner YOX;
 *  3. RETRY — idempotent oxu RPC-ləri üçün 1 dəfə (yarımçıq TLS
 *     bağlantılarının adi halı); yazı RPC-ləri RETRY OLUNMAZ
 *     (double-send qoruması);
 *  4. NORMALLAŞDIRMA — [messageOf] istifadəçiyə göstəriləcək QISA
 *     Azərbaycan dilində mesaj qaytarır (raw exception gizlidir);
 *  5. XƏTA KANALI — çağırış tərəfi istəyəndə [describe] ilə daxili
 *     diaqnostika alır (log/LOOP üçün; UI-a düşmür);
 *  6. RESULT TİPİ — null YOX: Result.success(data) |
 *     Result.failure(QoshulApiError) — çağırış tərəfi exhaustive when.
 *
 * İstehlakçılar (bu loopda): AppContentRemote (məzmun kataloqu),
 * TaxonomyRemote (taksonomiya). Növbəti looplarda SupabaseReader /
 * ChatBackend də eyni qata keçir (ictimai API-lər dəyişmir).
 * ════════════════════════════════════════════════════════════════════
 */

/** Server əlaqəsi xətası — NÖVÜ aydın, istifadəçiyə hazır mesajlı. */
sealed class QoshulApiError(
    /** İstifadəçiyə göstərilən QISA Azərbaycan dilində mesaj. */
    val userMessage: String,
    /** Daxili diaqnostika (log/audit üçün; UI-a düşmür). */
    val detail: String = "",
) : Exception(userMessage) {
    /** Şəbəkə çatışmazlığı (DNS/bağlantı/uçuq). */
    class Network(detail: String) :
        QoshulApiError("İnternet bağlantısı yoxdur. Yoxla və yenidən cəhd et.", detail)

    /** 15 s limiti (vaxtaşımı). */
    class Timeout(detail: String = "") :
        QoshulApiError("Şəbəkə yavaşdır — vaxtaşımı. Yenidən cəhd et.", detail)

    /** 401/403 — sessiya bitib və ya RLS icazəsi yoxdur. */
    class Auth(val fn: String, detail: String) :
        QoshulApiError("Sessiya bitib — yenidən daxil ol.", "$fn: $detail")

    /** 5xx — server tərəfi. */
    class Server(val code: Int, detail: String) :
        QoshulApiError("Server xətası ($code). Bir azdan yenidən cəhd et.", detail)

    /** 429 — rate limit. */
    class RateLimited :
        QoshulApiError("Çoxlu sorğu — bir az gözlə və yenidən yoxla.")

    /** Server cavabı oxuna bilmədi (müqavilə pozuntusu). */
    class Parse(val fn: String, detail: String) :
        QoshulApiError("Server cavabı oxuna bilmədi.", "$fn: $detail")

    /** RPC müqaviləsi gözlənilməz qaytdı (boş/null). */
    class Empty(val fn: String) :
        QoshulApiError("Serverdən məlumat gəlmədi.", fn)
}

object QoshulApi {

    /** P0.3 (D-182) qaydası: bütün server əməliyyatları 15 s. */
    const val TIMEOUT_MS = 15_000L

    /**
     * RPC çağırışı — timeout + (idempotent üçün) 1 retry + typed xəta.
     *
     * @param name      RPC funksiya adı (məs. „load_app_content“)
     * @param params    body (default: boş obyekt)
     * @param idempotent true = oxu/STABLE RPC: 1 retry təhlükəsizdir;
     *                  false = yazı RPC: retry YOX (double-send qoruması)
     */
    suspend fun rpc(
        name: String,
        params: JsonObject = buildJsonObject { },
        idempotent: Boolean = true,
    ): Result<JsonElement> = withContext(Dispatchers.IO) {
        val attempts = if (idempotent) 2 else 1
        var lastErr: Throwable? = null
        for (attempt in 1..attempts) {
            try {
                return@withContext withTimeout(TIMEOUT_MS) {
                    val c = SupabaseBackend.client
                        ?: return@withTimeout Result.failure<JsonElement>(
                            QoshulApiError.Auth(name, "client yoxdur — giriş tələb olunur"),
                        )
                    // Loop 71 fix: supabase-kt 3.9.0 rpc() PostgrestResult qaytarır —
                    // köhnə `as JsonElement?` cast ClassCastException verirdi (loqda
                    // ~60 rpc xətası). decodeAs<JsonElement>() JSON-u düzgün dekodlayır.
                    val res = c.postgrest.rpc(function = name, parameters = params)
                    val el: JsonElement = res.decodeAs()
                        ?: return@withTimeout Result.failure<JsonElement>(
                            QoshulApiError.Empty(name),
                        )
                    Result.success(el)
                }
            } catch (t: Throwable) {
                lastErr = t
                val api = toApiError(t, name)
                // retry YALNIZ şəbəkə/vaxtaşımı xətalarında (auth/server
                // xətasında təkrar cəhd əbəsdir — dərhal qayıt)
                if (api !is QoshulApiError.Network && api !is QoshulApiError.Timeout) {
                    break
                }
            }
        }
        Result.failure(lastErr?.let { toApiError(it, name) } ?: QoshulApiError.Network(name))
    }

    /** Xətani [QoshulApiError] ailəsinə normallaşdır (istisna → növlər). */
    fun toApiError(t: Throwable, fn: String): QoshulApiError = when (t) {
        is QoshulApiError -> t
        is TimeoutCancellationException -> QoshulApiError.Timeout(fn)
        else -> {
            val raw = t.message ?: ""
            when {
                raw.contains("401") || raw.contains("403") || raw.contains("JWT", true) ->
                    QoshulApiError.Auth(fn, raw.take(160))
                raw.contains("429") || raw.contains("rate limit", true) ->
                    QoshulApiError.RateLimited()
                Regex("\\b(5\\d\\d)\\b").containsMatchIn(raw) ->
                    QoshulApiError.Server(
                        Regex("\\b(5\\d\\d)\\b").find(raw)!!.groupValues[1].toInt(),
                        raw.take(160),
                    )
                raw.contains("timeout", true) || raw.contains("timed out", true) ->
                    QoshulApiError.Timeout(raw.take(120))
                raw.contains("Unable to resolve host", true) ||
                    raw.contains("Connection", true) ||
                    raw.contains("Socket", true) ->
                    QoshulApiError.Network(raw.take(160))
                else -> QoshulApiError.Network(raw.take(160))
            }
        }
    }

    /**
     * Xətadan istifadəçiyə GÖSTƏRİLƏCƏK mesaj (raw gizli qalır).
     * [fallback] — gözlənilməz növlər üçün kontekst mətni.
     */
    fun messageOf(t: Throwable, fallback: String = "Əməliyyat alınmadı."): String =
        toApiError(t, "api").userMessage.ifBlank { fallback }

    /** Qısa diaqnostika sətri (log/LOOP üçün; UI-da göstərilmir). */
    fun describe(t: Throwable): String =
        (t as? QoshulApiError)?.let { "${it.javaClass.simpleName}: ${it.detail.take(80)}" }
            ?: (t.message ?: "?").take(80)
}
