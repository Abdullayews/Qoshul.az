package az.qoshul.app.core.v3

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import java.io.File

/**
 * V3 ÇAT OFFLINE KEŞİ (docs/V3_ARCHITECTURE.md §A qayda 1 — offline-first,
 * V0.100 Faza 2): söhbət siyahısının XAM server JSON-u (chat_conversations)
 * faylda saxlanılır — restartdan sonra Çat tabı BOŞ GÖZLƏMİR, keşdəki
 * siyahı ANINDA göstərilir, arxadan server yeniləməsi əvəz edir.
 *
 * Keş raw JsonArray şəklindədir — bərpa EYNİ parseConversations()
 * parserindən keçir (parse yeri birdir → bug yeri birdir; V0.99 dərsi).
 * Yazma atomikdir (tmp + rename); test mühitində (init olmadan) no-op.
 */
object ChatOfflineCache {

    @Volatile private var dir: File? = null

    fun init(context: Context) {
        if (dir != null) return
        synchronized(this) {
            if (dir != null) return
            dir = File(context.filesDir, "v3").apply { mkdirs() }
        }
    }

    private val file: File?
        get() = dir?.let { File(it, "chats.json") }

    /** Uğurlu fetch-dən sonra çağırılır (raw massiv). */
    suspend fun save(arr: JsonArray) {
        val f = file ?: return
        withContext(Dispatchers.IO) {
            runCatching {
                val tmp = File(dir, "chats.tmp")
                tmp.writeText(arr.toString())
                if (!tmp.renameTo(f)) {
                    f.writeText(arr.toString())
                    tmp.delete()
                }
                // Loop 68: keş yazılışı (ölçü strukturdur, məzmun loqa düşmür)
                az.qoshul.app.core.log.AppLog.db("çat offline keşi yazıldı: ${arr.size} söhbət · ${f.length()} bayt")
            }.onFailure {
                az.qoshul.app.core.log.AppLog.err("çat offline keşi yazılmadı", it)
            }
        }
    }

    /** Restartda hidratasiya üçün (parser çağıran tərəfdə). */
    suspend fun load(): JsonArray? {
        val f = file ?: return null
        return withContext(Dispatchers.IO) {
            runCatching {
                if (!f.exists()) {
                    az.qoshul.app.core.log.AppLog.db("çat offline keşi: fayl yoxdur (ilk açılış və ya çıxışda silinib)")
                    return@withContext null
                }
                val arr = Json.parseToJsonElement(f.readText()) as? JsonArray
                az.qoshul.app.core.log.AppLog.db(
                    if (arr != null) "çat offline keşi oxundu: ${arr.size} söhbət" else "çat offline keşi: format xətası (JsonArray deyil)",
                )
                arr
            }.onFailure {
                az.qoshul.app.core.log.AppLog.err("çat offline keşi oxunmadı", it)
            }.getOrNull()
        }
    }

    /**
     * Çıxışda (sign-out) keş təmizlənir — privacy. suspend-sizdir:
     * signOut funksiyası korotin işləmir; silmə öz IO scope-una düşür.
     */
    fun clear() {
        val f = file ?: return
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO)
            val _wa1 = .launch { runCatching { f.delete() } }
    }
}
