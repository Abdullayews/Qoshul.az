package az.qoshul.app.core.backend

import android.content.Context
import az.qoshul.app.core.data.RemoteContent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/*
 * ════════════════════════════════════════════════════════════════════
 * APP MƏZMUN UZAQ MƏNBƏYİ (0047) — Loop 61 (sahib direktivi: „bütün
 * daxili data yalnız serverdən gəlməlidir, static/sabit ola bilməz“).
 *
 * APK-da qalan son static məzmun (report səbəbləri, təhlükəsizlik
 * məsləhətləri, 60 suallıq şəxsiyyət testi) 0047 app_content cədvəlinə
 * köçürüldü — bu obyekt `load_app_content` RPC-dən oxuyur.
 *
 * KEŞ REJİMİ (0046 TaxonomyRemote modeli): diskdə son payload +
 * versiya; server versiyası DƏYİŞMƏYİBDİRSƏ payload yenidən çəkilmir.
 * Offline: keşdəki SON SERVER payload-u qalır — APK builtin deyil,
 * məhz serverdən gələn son nüsxə.
 *
 * ƏLAQƏ: [QoshulApi] vahid qatı (timeout + retry + typed xəta) —
 * bu, Loop 61 „server əlaqəsi tam yenidən yazılmalıdır“ direktivinin
 * ilk istehlakçısıdır.
 * ════════════════════════════════════════════════════════════════════
 */
object AppContentRemote {

    private const val FILE_NAME = "app_content_cache.json"
    private const val KEY_VERSION = "version"

    /** Keşdəki məzmunu diskdən oxu (app start, 0 RTT). */
    suspend fun preloadFromDisk() {
        val _r1 = runCatching {
            val raw = withContext(Dispatchers.IO) { readCache() } ?: return
            applyPayload(raw)
        }
    }

    /**
     * Versiya yoxlaması: server payload-u (versiya daxil) gəlir; keşdəki
     * versiya ilə EYNİDİRSƏ heç nə etmə — fərqlidirsə (və ya keş yoxdur —
     * ilk start) diskə yaz + tətbiq et (0046 qaydası: „yalnız yenilik
     * gələndə data yenilənsin“).
     */
    suspend fun refreshIfChanged() {
        val _r2 = runCatching {
            val result = QoshulApi.rpc("load_app_content")
            val el = result.getOrNull() as? JsonObject ?: return
            val serverVersion = el[KEY_VERSION]?.jsonPrimitive?.contentOrNull ?: return
            val cachedRaw = withContext(Dispatchers.IO) { readCache() }
            val cachedVersion = cachedRaw?.let { raw ->
                runCatching {
                    (Json.parseToJsonElement(raw) as? JsonObject)
                        ?.get(KEY_VERSION) as? JsonPrimitive
                }.getOrNull()?.content
            }
            if (cachedVersion != null && serverVersion == cachedVersion) return
            withContext(Dispatchers.IO) { writeCache(el.toString()) }
            applyPayload(el.toString())
        }
    }

    /** Payload → RemoteContent (xəta UI-a daşınmır — məzmun kritik deyil). */
    private fun applyPayload(raw: String) {
        val _r3 = runCatching {
            val root = Json.parseToJsonElement(raw).jsonObject
            // report səbəbləri: ["Saxta profil", ...]
            val reasons = (root["report_reasons"] as? JsonArray)
                ?.mapNotNull { it.jsonPrimitive.contentOrNull.takeIf { s -> !s.isNullOrBlank() } }
                .orEmpty()
            // təhlükəsizlik məsləhətləri: [{"title": "...", "text": "..."}]
            val tips = (root["safety_tips"] as? JsonArray)?.mapNotNull { el ->
                runCatching {
                    val o = el.jsonObject
                    val t = o["title"]?.jsonPrimitive?.content ?: return@mapNotNull null
                    val x = o["text"]?.jsonPrimitive?.content ?: return@mapNotNull null
                    t to x
                }.getOrNull()
            }.orEmpty()
            // şəxsiyyət sualları: [{"q","trait","reversed"}]
            val questions = (root["personality_questions"] as? JsonArray)
                ?.mapNotNull { el ->
                    runCatching {
                        val o = el.jsonObject
                        val q = o["q"]?.jsonPrimitive?.content ?: return@mapNotNull null
                        val trait = o["trait"]?.jsonPrimitive?.content ?: return@mapNotNull null
                        val rev = o["reversed"]?.jsonPrimitive?.content == "true"
                        q to (trait to rev)
                    }.getOrNull()
                }.orEmpty()
            RemoteContent.applyAppContent(
                reportReasons = reasons,
                safetyTips = tips,
                personalityQuestions = questions,
            )
        }
    }

    private fun ctx(): Context? =
        runCatching { az.qoshul.app.QoshulApplication.instance }.getOrNull()

    private fun readCache(): String? {
        val c = ctx() ?: return null
        return runCatching { c.filesDir.resolve(FILE_NAME).readText() }.getOrNull()
    }

    private fun writeCache(raw: String) {
        val c = ctx() ?: return
        val _r4 = runCatching {
            val tmp = c.filesDir.resolve("$FILE_NAME.tmp")
            tmp.writeText(raw)
            tmp.renameTo(c.filesDir.resolve(FILE_NAME))
        }
    }
}
