package az.qoshul.app.core.backend

import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

/**
 * Server həqiqəti — badge-lər və XP ledger (0046). Keş rejimi: hər
 * uğurlu [refreshAll] çağırışında yalnız yüngül RPC-lər gedir; alınan
 * dəyərlər AppEngine state-inə tətbiq olunur (restart-da itmirdi → indi
 * serverdən gəlir).
 */
object ServerTruth {

    /** Badge açarları (my_badges) — boş siyahı = heç biri yoxdur. */
    suspend fun myBadges(): List<String> = runCatching {
        val el = SupabaseBackend.rpcNow(
            RpcCall("my_badges", buildJsonObject { }),
        ).getOrNull() ?: return emptyList()
        when (el) {
            is kotlinx.serialization.json.JsonArray ->
                el.mapNotNull { (it as? JsonPrimitive)?.content }
            else -> emptyList()
        }
    }.getOrDefault(emptyList())

    /** Badge-i serverdə qeyd et (lokaldan asılı olmayaraq). */
    suspend fun grantBadge(key: String): Boolean = runCatching {
        val el = SupabaseBackend.rpcNow(
            RpcCall("badge_grant", buildJsonObject { put("p_key", key) }),
        ).getOrNull()
        (el as? JsonPrimitive)?.content != "false"
    }.getOrDefault(false)

    /**
     * XP hərəkətləri (my_venue_ledger) — [venueId, delta, balance, note, at].
     * XpCardScreen artıq lokal optimistic ledger deyil, bunu göstərir.
     */
    suspend fun venueLedger(limit: Int = 50): List<LedgerRow> = runCatching {
        val el = SupabaseBackend.rpcNow(
            RpcCall("my_venue_ledger", buildJsonObject { put("p_limit", limit) }),
        ).getOrNull() ?: return emptyList()
        (el as? kotlinx.serialization.json.JsonArray)?.mapNotNull { row ->
            runCatching {
                val o = row.jsonObject
                LedgerRow(
                    venueId = o["venue_id"]?.jsonPrimitive?.content ?: return@mapNotNull null,
                    delta = o["delta"]?.jsonPrimitive?.content?.toIntOrNull() ?: 0,
                    balance = o["balance"]?.jsonPrimitive?.content?.toIntOrNull() ?: 0,
                    note = o["note"]?.jsonPrimitive?.contentOrNull ?: "",
                    at = o["created_at"]?.jsonPrimitive?.contentOrNull ?: "",
                )
            }.getOrNull()
        } ?: emptyList()
    }.getOrDefault(emptyList())

    /** Ledger sətri — server formatı. */
    data class LedgerRow(
        val venueId: String,
        val delta: Int,
        val balance: Int,
        val note: String,
        val at: String,
    )
}
