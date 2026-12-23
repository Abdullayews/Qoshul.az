package az.qoshul.app.core.backend

import io.github.jan.supabase.auth.auth
import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.engine.cio.CIO
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.isSuccess
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

import az.qoshul.app.core.log.appNetLog

/**
 * D-187 (sahib direktivi: „sistemdə Gemini API məntiqi əlavə et … keyi
 * databasedə saxla“): „Qoşa“ köməkçisinin GEMINI yolu.
 *
 * Arxitektura: açar KLİENTƏ HEÇ VAXT DÜŞMÜR. Gemini API açarı
 * `public.ai_api_keys` cədvəlində saxlanılır (0016) və yalnız M4
 * mikroservisi oxuyur (postgres superuser konteksti; RLS klient
 * rollarına bağlı). Klient → M4 `POST /m4/ai/chat` (Bearer = Supabase
 * access token — M4 JWT-ni doğrulayır) → M4 → Gemini API → cavab.
 *
 * M4 cavab formatı: {"reply": "cavab mətni"}
 * Xəta / endpoint yoxdur → boş string (çağıran fallback RPC-yə düşür).
 */
object GeminiClient {

    /** M4 çağırışı üçün vaxtaşımı — Gemini şəbəkəsi + M4 ara qatı. */
    private const val TIMEOUT_MS = 30_000L

    /**
     * Loop 17 (kod yoxlaması — cihaz yükü): HttpClient BİR dəfə yığılıb
     * bütün çağırışlarda PAYLAŞILIR. Əvvəl hər chat() yeni CIO klienti
     * qurub bağlayırdı — bağlantı hovuzu (keep-alive) itirdiyindən hər
     * sual = yeni TLS əl sıxması. Singleton lifetime = app lifetime.
     */
    private val http: HttpClient by lazy {
        HttpClient(CIO) {
            install(HttpTimeout) {
                requestTimeoutMillis = TIMEOUT_MS
            }
            // Loop 68: /ai/chat sorğu-cavab diaqnostika loqunda (mətn maskalı)
            appNetLog("gemini")
        }
    }

    /**
     * Gemini söhbəti — bir dənə sorğu (stateless; „Qoşa“ konteksti
     * server tərəfdə qurulmur, hər sual müstəqildir).
     *
     * @return cavab mətni; xətada/boşda “” (çağıran fallback RPC-yə düşür)
     */
    suspend fun chat(query: String): String {
        val token = SupabaseBackend.client?.auth?.currentAccessTokenOrNull()
            ?: return ""
        return try {
            val resp = http.post(BackendConfig.m4Url + "/ai/chat") {
                header("Authorization", "Bearer $token")
                header("apikey", BackendConfig.supabaseAnonKey)
                header("Content-Type", "application/json")
                setBody(
                    Json.encodeToString(
                        kotlinx.serialization.serializer(),
                        buildJsonObject {
                            put("query", query)
                        },
                    ),
                )
            }
            if (resp.status.isSuccess()) {
                val el = Json.parseToJsonElement(resp.bodyAsText()).jsonObject
                val reply = (el["reply"] as? JsonPrimitive)?.content ?: ""
                // Loop 68: cavabın uzunluğu strukturdur, məzmun deyil
                az.qoshul.app.core.log.AppLog.user(
                    "Qoşa sualı",
                    "m4 /ai/chat → HTTP ${resp.status.value} · cavab ${reply.length} simvol",
                )
                reply
            } else {
                if (BackendConfig.isConfigured) {
                    az.qoshul.app.core.safety.Safety.onCaught?.invoke(
                        "gemini-chat",
                        IllegalStateException("M4 /ai/chat HTTP ${resp.status.value}"),
                    )
                }
                ""
            }
        } catch (ce: kotlinx.coroutines.CancellationException) {
            // AND-003: ləğv = xəta DEYİL. CancellationException udulsa çağıran
            // coroutine askarıq „xəta“ yoluna düşər (yalancı safety siqnalı +
            // ləğv yayılmaz) — olduğu kimi yuxarı ötürülməlidir.
            throw ce
        } catch (t: Throwable) {
            if (BackendConfig.isConfigured) {
                az.qoshul.app.core.safety.Safety.onCaught?.invoke("gemini-chat", t)
            }
            ""
        }
    }
}
