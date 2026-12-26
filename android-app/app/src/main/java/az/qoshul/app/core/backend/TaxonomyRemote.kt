package az.qoshul.app.core.backend

import az.qoshul.app.core.data.RemoteContent
import az.qoshul.app.core.model.CategoryGroupData
import az.qoshul.app.core.model.City
import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * TAKSONOMİYA UZAQ MƏNBƏYİ (0046): bütün statik məzmun (şəhərlər,
 * kateqoriyalar, universitetlər, onboarding siyahıları) `load_taxonomy`
 * RPC-dən oxunur. CACHE REJİMİ: diskdə son payload + versiya saxlanılır;
 * serverdəki versiya DƏYİŞMƏYİBDİRSƏ payload YENİDƏN PARSE OLUNMUR
 * (yalnız versiya sorğusu gedir — direktiv: „yalnız yenilik gələndə
 * bütün data yenilənsin“).
 *
 * Offline-first: şəbəkə alınmadıqda keşdəki (yoxsa APK builtin) məzmun
 * qalır; xəta UI-yə DAŞINMIR (məzmun kritik deyil).
 */
object TaxonomyRemote {

    private const val FILE_NAME = "taxonomy_cache.json"
    private const val KEY_VERSION = "version"

    /** Keşdəki versiyanı diskdən oxu (app start, 0 RTT). */
    suspend fun preloadFromDisk() {
        val _r1 = runCatching {
            val raw = withContext(Dispatchers.IO) { readCache() } ?: return
            applyPayload(raw)
        }
    }

    /**
     * Versiya yoxlaması: server versiyası keşdəkindən fərqlidirsə
     * payload çək → tətbiq et → diskə yaz. Eynidirsə heç nə etmə.
     */
    suspend fun refreshIfChanged() {
        val _r2 = runCatching {
            val serverVersion = fetchVersion() ?: return
            val cachedVersion = readCacheVersion()
            if (serverVersion == cachedVersion) return
            val payload = fetchPayload() ?: return
            // JsonObject-u birbaşa kopyala — versiyanı üstünə yaz.
            val raw = kotlinx.serialization.json.buildJsonObject {
                payload.forEach { (k, v) -> put(k, v) }
            }.let { obj ->
                kotlinx.serialization.json.JsonObject(
                    obj.toMutableMap().apply {
                        put(KEY_VERSION, kotlinx.serialization.json.JsonPrimitive(serverVersion))
                    },
                )
            }.toString()
            applyPayload(raw)
            withContext(Dispatchers.IO) { writeCache(raw) }
        }
    }

    private suspend fun readCacheVersion(): String? {
        val cached = withContext(Dispatchers.IO) { readCache() } ?: return null
        // Loop 80 (warning=0): cached String JSON mətnidir — birbaşa
        // cast mümkünsüz (cast can never succeed); parse edib oxuyuruq.
        return runCatching {
            val root = kotlinx.serialization.json.Json.parseToJsonElement(cached)
            (root as? kotlinx.serialization.json.JsonObject)
                ?.get(KEY_VERSION) as? kotlinx.serialization.json.JsonPrimitive
        }.getOrNull()?.content
    }

    private suspend fun fetchVersion(): String? = runCatching {
        val el = SupabaseBackend.rpcNow(
            RpcCall("load_taxonomy", buildJsonObject { }),
        ).getOrNull() as? JsonObject ?: return null
        el["version"]?.jsonPrimitive?.contentOrNull
    }.getOrNull()

    private suspend fun fetchPayload(): JsonObject? = runCatching {
        SupabaseBackend.rpcNow(
            RpcCall("load_taxonomy", buildJsonObject { }),
        ).getOrNull() as? JsonObject
    }.getOrNull()

    private fun applyPayload(raw: String) {
        val _r3 = runCatching {
            val root = Json.parseToJsonElement(raw).jsonObject
            val cities = root["cities"]?.jsonArray?.mapNotNull { el ->
                runCatching {
                    val o = el.jsonObject
                    City(
                        o["name"]?.jsonPrimitive?.content ?: return@mapNotNull null,
                        o["region"]?.jsonPrimitive?.content ?: "",
                        o["lat"]?.jsonPrimitive?.content?.toDoubleOrNull() ?: 0.0,
                        o["lng"]?.jsonPrimitive?.content?.toDoubleOrNull() ?: 0.0,
                    )
                }.getOrNull()
            }
            val groups = root["groups"]?.jsonArray?.mapNotNull { el ->
                runCatching {
                    val o = el.jsonObject
                    CategoryGroupData(
                        o["title"]?.jsonPrimitive?.content ?: return@mapNotNull null,
                        o["items"]?.jsonArray?.map { it.jsonPrimitive.content } ?: emptyList(),
                    )
                }.getOrNull()
            }
            val lists = root["lists"]?.jsonObject
            fun list(key: String): List<String>? =
                lists?.get(key)?.jsonArray?.map { it.jsonObject["value"]?.jsonPrimitive?.content ?: "" }
            fun labeledList(key: String): Map<String, String>? =
                lists?.get(key)?.jsonArray?.mapNotNull { el ->
                    val o = el.jsonObject
                    val v = o["value"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                    v to (o["label"]?.jsonPrimitive?.contentOrNull ?: "")
                }?.toMap()

            RemoteContent.applyRemote(
                cities = cities,
                groups = groups,
                statusLabels = labeledList("statuses"),
                universities = list("universities"),
                schools = list("schools"),
                workFields = list("work_fields"),
                languageOptions = list("language_options"),
                languageLevels = list("language_levels"),
                goals = list("goals"),
                availability = list("availability_options"),
                groupSizes = list("group_sizes"),
                budgets = list("budgets"),
                rolCategories = list("rol_categories"),
                rolHints = labeledList("rol_category_hints"),
                traitLabels = labeledList("trait_labels"),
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
