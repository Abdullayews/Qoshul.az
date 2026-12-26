package az.qoshul.app.core.analytics

/*
 * ════════════════════════════════════════════════════════════════════
 * Loop 31 (sahib direktivi 2026-12-04) — ANALİTİKA + USER İZLƏNMƏSİ.
 *
 * Vahid izləmə kanalı: hər ekran baxışı və funksiya hadisəsi
 * `track_events` RPC-si ilə analytics_events cədvəlinə düşür
 * (sessiya ID + ekran + prop-lar). Yalnız aqreqat məlumat oxunur —
 * şəxsi məzmun YOX (privacy: heç bir mətn/başlıq göndərilmir).
 *
 * Dizayn qərarı — BATCH: hər hadisə üçün ayrıca RPC YOX; növbədə
 * toplanır, 20 hadisədə və ya flush() çağırışında bir batch gedir
 * (network yükü ~20x azalır, zəif şəbəkədə itki yalnız növbədə qalır).
 * ════════════════════════════════════════════════════════════════════
 */

import az.qoshul.app.core.backend.RpcCall
import az.qoshul.app.core.backend.SupabaseBackend
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** İzləmə hadisəsi (növbəyə salınmamış forma). */
data class TrackEvent(
    val eventName: String,
    val screen: String = "",
    val props: Map<String, String> = emptyMap(),
)

/**
 * Bütün tətbiq üçün tək analitika izləyicisi. Session-scoped sinqlton —
 * ekranlar `Analytics.track(...)` / `Analytics.screen(...)` çağırır.
 */
object Analytics {

    /** Cihaz-sessiya ID-si (app açılışından bəri sabit). */
    val sessionId: String = UUID.randomUUID().toString().take(16)

    /** Test rejimi: true olanda network çağırışı getmir (növbə yığılır). */
    @Volatile
    var dryRun: Boolean = false

    private val scope = CoroutineScope(Dispatchers.IO)
    private val mutex = Mutex()
    private val queue = mutableListOf<TrackEvent>()
    private const val FLUSH_AT = 20

    /** App versiyası — BuildConfig-dən set olunur (MainActivity). */
    @Volatile
    var appVersion: String = ""

    /** Ekran baxışı — hər Route açılışında. */
    fun screen(name: String) = track("screen_view", screen = name)

    /** Funksiya hadisəsi — mesaj göndərildi, swipe, qoşulma, reklam baxışı... */
    fun track(name: String, screen: String = "", props: Map<String, String> = emptyMap()) {
        val uid = runCatching { SupabaseBackend.currentUserId() }.getOrNull()
        // anonim (girişdən əvvəl) hadisələr də yığılır — profileId boş gedir
        enqueue(TrackEvent(name, screen, props), uid)
        // Loop 68: hər izlənən əməliyyat diaqnostika loqunda da var (lokal)
        az.qoshul.app.core.log.AppLog.user(
            name,
            listOfNotNull(
                if (screen.isNotBlank()) "screen=$screen" else null,
                if (props.isNotEmpty()) az.qoshul.app.core.log.LogFormat.clip(props.toString(), 300) else null,
            ).joinToString(" · "),
        )
    }

    /** Reklam hadisələri — qısa yollar (AdsManager-dən). */
    fun adImpression(placement: String) = track("ad_impression", props = mapOf("placement" to placement))
    fun adClick(placement: String, adId: String) =
        track("ad_click", props = mapOf("placement" to placement, "adId" to adId))
    fun adReward(placement: String, xp: Int) =
        track("ad_reward", props = mapOf("placement" to placement, "xp" to xp.toString()))

    private fun enqueue(e: TrackEvent, uid: String?) {
        scope.launch {
            val flushNow = mutex.withLock {
                queue.add(e)
                queue.size >= FLUSH_AT
            }
            if (flushNow) flush()
        }
    }

    /**
     * Növbəni serverə göndərir (batch). Uğursuzluqda növbə BƏRPA olunmur —
     * analitika itkidir, istifadəçi axını pozulmur (best-effort).
     */
    suspend fun flush() {
        val uid = runCatching { SupabaseBackend.currentUserId() }.getOrNull()
        val batch: List<TrackEvent> = mutex.withLock {
            if (queue.isEmpty()) return
            val out = queue.toList()
            queue.clear()
            out
        }
        if (dryRun || batch.isEmpty()) return
        val events = buildJsonArray {
            for (e in batch) {
                add(
                    buildJsonObject {
                        put("eventName", e.eventName)
                        put("screen", e.screen)
                        put("sessionId", sessionId)
                        put("appVersion", appVersion)
                        put("profileId", uid ?: "")
                        put("props", buildJsonObject { e.props.forEach { (k, v) -> put(k, v) } })
                    },
                )
            }
        }
        val _r1 = runCatching {
            SupabaseBackend.rpcNow(
                RpcCall(
                    "track_events",
                    buildJsonObject { put("p_events", events) },
                ),
            )
        }
    }

    /** Aqreqat dashboard (admin panel) — analytics_dashboard RPC. */
    suspend fun dashboard(days: Int = 14): JsonObject? {
        val res = runCatching {
            SupabaseBackend.rpcNow(
                RpcCall(
                    "analytics_dashboard",
                    buildJsonObject { put("p_days", days) },
                ),
            )
        }.getOrNull()
        return (res?.getOrNull()) as? JsonObject
    }
}

/** Dashboard parsinq köməkçiləri — bütün sahələr defaultlu (hostile-parse). */
data class DashboardDay(val day: String, val users: Int, val events: Int)
data class DashboardCount(val name: String, val count: Int)

fun parseDashboard(o: JsonObject?): DashboardData {
    fun JsonElement?.str(): String = (this as? JsonPrimitive)?.content ?: ""
    fun JsonElement?.int(): Int = (this as? JsonPrimitive)?.content?.toIntOrNull() ?: 0
    fun arr(name: String): List<JsonObject> =
        (o?.get(name) as? kotlinx.serialization.json.JsonArray)
            ?.mapNotNull { it as? JsonObject } ?: emptyList()
    val dau = arr("dau").map {
        DashboardDay(it["day"].str(), it["users"].int(), it["events"].int())
    }
    val topEvents = arr("top_events").map {
        DashboardCount(it["event_name"].str().ifEmpty { it["name"].str() }, it["count"].int())
    }
    val topScreens = arr("top_screens").map {
        DashboardCount(it["screen"].str(), it["count"].int())
    }
    val totals = o?.get("totals") as? JsonObject ?: JsonObject(emptyMap())
    return DashboardData(
        dau = dau, topEvents = topEvents, topScreens = topScreens,
        totalEvents = totals["events"].int(),
        activeUsers = totals["active_users"].int(),
        todayUsers = totals["today_users"].int(),
        adImpressions = totals["ads_impressions"].int(),
        adClicks = totals["ads_clicks"].int(),
        adRewards = totals["ads_rewards"].int(),
    )
}

data class DashboardData(
    val dau: List<DashboardDay> = emptyList(),
    val topEvents: List<DashboardCount> = emptyList(),
    val topScreens: List<DashboardCount> = emptyList(),
    val totalEvents: Int = 0,
    val activeUsers: Int = 0,
    val todayUsers: Int = 0,
    val adImpressions: Int = 0,
    val adClicks: Int = 0,
    val adRewards: Int = 0,
)
