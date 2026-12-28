package az.qoshul.app.core.backend

import az.qoshul.app.core.freshness.Freshness
import az.qoshul.app.core.freshness.FreshnessState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

/**
 * D-193 (sahib direktivi: „localda hesab datasının lazım olan hissəsini
 * cache et, proqramdan çıxıb yenidən girdikdə o cache ilə açılsın“):
 * load_home cavabının XAM JSON-u diskdə saxlanılır.
 *
 * AXIN:
 *  1. Uğurlu refresh → [save] (xam cavab + istifadəçi ID-si);
 *  2. App açılışı → [load] (AYNI istifadəçidirsə) → SupabaseReader.
 *     fromHomeJson → applyServerData → UI ANİ (0 şəbəkə sorğusu);
 *  3. Şəbəkə refresh arxa planda davam edir → yeni məlumat keşi yazılır;
 *  4. Çıxış → [clear] (başqa hesabın datası göstərilməz).
 *
 * KEŞ FAYLI: filesDir/home_cache.json — {"user": "<uid>", "savedAt": <epoch-ms>,
 * "payload": {...}}. İstifadəçi uyğunsuzluğu (başqa hesabla giriş) keşi LƏĞV edir.
 *
 * Loop 82 (KMP): keşin YAŞI artıq ölçülür — [Freshness] (shared/commonMain,
 * Android+iOS üçün eyni nüvə) savedAt-ı oxuyub FRESH/STALE/EXPIRED
 * verir; "N saat əvvəl" etiketi UI-a [loadStamp]/[label] ilə çatır.
 *
 * JVM/Robolectric testlərində [instance] null-dur → bütün əməliyyatlar
 * səssiz no-op-dur (testlər diskə asılı deyil).
 */
object HomeCache {

    private const val FILE_NAME = "home_cache.json"

    /** Loop 82: platforma saati — Android tərəfi (Freshness.Clock inject).
     *  public: SyncEngine açılış qərarında eyni saatı istifadə edir. */
    val CLOCK: Freshness.Clock = Freshness.Clock { System.currentTimeMillis() }

    private val clock: Freshness.Clock get() = CLOCK

    /**
     * Keşin vaxtı (savedAt) — köhnə formatda (Loop ≤81) yoxdur → null.
     * [Freshness.CacheStamp.fromSavedAt] qayda: 0/mənfi/null → null
     * (saat geri alınıbsa keş etibarsız sayılır, təhlükəsiz default).
     */
    fun loadStamp(userId: String?): Freshness.CacheStamp? {
        if (userId.isNullOrBlank()) return null
        return runCatching {
            val ctx = az.qoshul.app.QoshulApplication.instance
            val f = ctx.filesDir.resolve(FILE_NAME)
            if (!f.exists()) return@runCatching null
            val obj: JsonObject = Json.parseToJsonElement(f.readText()).jsonObject
            if (obj["user"]?.jsonPrimitive?.contentOrNull != userId) return@runCatching null
            Freshness.CacheStamp.fromSavedAt(
                userId,
                obj["savedAt"]?.jsonPrimitive?.contentOrNull?.toLongOrNull()
            )
        }.getOrNull()
    }

    /** Keşin freshnesi — fayl yoxdursa/vaxt keçərsizdirsə [null]. */
    fun loadState(userId: String?): FreshnessState? =
        loadStamp(userId)?.let { Freshness.classify(it.savedAt, clock) }

    /** "5 saat əvvəl" etiketi — keş yoxdursa null (UI öz fallback-i). */
    fun label(userId: String?): String? =
        loadStamp(userId)?.let { Freshness.relativeLabel(it.savedAt, clock) }

    /**
     * Test/proses-death müdafiəsi: [QoshulApplication.instance] lateinit-dır —
     * JVM testlərdə işlənməmişdir və ERİTMA (UninitializedPropertyAccess)
     * verir; ona görə BÜTÜN girişlər runCatching DAXİLİNDƏDIR (səssiz no-op).
     */
    fun save(json: String, userId: String?) {
        if (userId.isNullOrBlank()) return
        val _r1 = runCatching {
            val ctx = az.qoshul.app.QoshulApplication.instance
            val wrapper = buildJsonObject {
                put("user", userId)
                // Loop 82 (KMP Freshness): yazılış vaxtı — keşin yaşı
                // açılışda ölçülsün (FRESH/STALE/EXPIRED qaydası shared-də).
                put("savedAt", clock.now())
                put("payload", Json.parseToJsonElement(json))
            }
            ctx.filesDir.mkdirs()
            // Loop 25: atomik yazılış — tmp + rename (yazma ortasında proses
            // ölümü yarımçıq JSON buraxmır)
            val target = ctx.filesDir.resolve(FILE_NAME)
            val tmp = ctx.filesDir.resolve("$FILE_NAME.tmp")
            tmp.writeText(wrapper.toString())
            if (!tmp.renameTo(target)) target.writeText(wrapper.toString())
        }
    }

    /** Keşlənmiş xam JSON — yalnız eyni istifadəçi üçün; yoxsa null. */
    fun load(userId: String?): String? {
        if (userId.isNullOrBlank()) return null
        return runCatching {
            val ctx = az.qoshul.app.QoshulApplication.instance
            val f = ctx.filesDir.resolve(FILE_NAME)
            if (!f.exists()) return@runCatching null
            val obj: JsonObject = Json.parseToJsonElement(f.readText()).jsonObject
            if (obj["user"]?.jsonPrimitive?.contentOrNull != userId) return@runCatching null
            obj["payload"]?.jsonObject?.toString()
        }.getOrNull()
    }

    /** Çıxışda keş tam silinir (məxfilik: başqa hesab görməz). */
    fun clear() {
        val _r2 = runCatching {
            val ctx = az.qoshul.app.QoshulApplication.instance
            ctx.filesDir.resolve(FILE_NAME).delete()
        }
    }

    /** Keşin yazılması IO thread-də (UI bloklanmır). */
    suspend fun saveAsync(json: String, userId: String?) = withContext(Dispatchers.IO) {
        save(json, userId)
    }
}
