package az.qoshul.app.features.venues

/*
 * ════════════════════════════════════════════════════════════════════
 * Yaxınlıqdakı məkanlar — MƏLUMAT QATI (Loop 21)
 *
 * D-205 (Loop 16): venues_nearby RPC (0011) + hostile-parse (D-203
 * dərsi) + məsafə formatı + Haversine fallback.
 * Loop 21: köhnə VenuesScreen komponenti LƏĞV edildi — məkanlar
 * ƏVVƏLKİ yerinə (header ikonu → Tərəfdaşlar ekranı) qaytarıldı;
 * bu məlumat qatı PartnersScreen-in „Yaxınlıqdakı məkanlar“ lenti,
 * CreateFinishSheets-in məkan avto-tamamlaması və VenuesNearbyParseTest
 * tərəfindən istifadə olunur (single source of truth).
 * ════════════════════════════════════════════════════════════════════
 */

import az.qoshul.app.core.backend.SupabaseBackend
import az.qoshul.app.core.location.QoshulLocation
import az.qoshul.app.core.model.Partner
import io.github.jan.supabase.postgrest.postgrest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.put

/** Server kartı — HƏR sahə defaultlu (D-203 hostile-parse dərsi). */
data class VenueNearbyData(
    val id: String = "",
    val name: String = "",
    val category: String = "",
    val address: String = "",
    val city: String = "",
    val deal: String? = null,
    val image: String = "",
    val imageUrl: String? = null,
    val priceRange: String = "₼₼",
    val rating: Double = 4.6,
    val reviewsCount: Int = 0,
    val openFrom: Int = 9,
    val openTo: Int = 22,
    val discountPercent: Int = 0,
    val photoUrls: List<String> = emptyList(),
    val distanceM: Double? = null,
    val lat: Double = 0.0,
    val lng: Double = 0.0,
)

/** D-203 dərsi: boş/null/məzmun-corrupted JSON heç vaxt çökdürmür. */
internal fun parseVenueNearby(raw: JsonArray): List<VenueNearbyData> {
    val out = mutableListOf<VenueNearbyData>()
    for (el in raw) {
        // element obyekt deyilsə (skalyar/null — 22023 patterni) → SKIP
        val o = (el as? JsonObject) ?: continue
        val card = VenueNearbyData(
            id = o.str("id"),
            name = o.str("name"),
            category = o.str("category"),
            address = o.str("address"),
            city = o.str("city"),
            deal = o.strOrNull("deal"),
            image = o.str("image"),
            imageUrl = o.strOrNull("image_url"),
            priceRange = o.str("price_range").ifBlank { "₼₼" },
            rating = o.num("rating") ?: 4.6,
            reviewsCount = (o.num("reviews_count")?.toInt() ?: 0),
            openFrom = (o.num("open_from")?.toInt() ?: 9),
            openTo = (o.num("open_to")?.toInt() ?: 22),
            discountPercent = (o.num("discount_percent")?.toInt() ?: 0),
            photoUrls = o.strList("photo_urls"),
            distanceM = o.num("distance_m"),
            lat = o.num("lat") ?: 0.0,
            lng = o.num("lng") ?: 0.0,
        )
        if (card.id.isNotBlank()) out.add(card)
    }
    return out
}

private fun JsonObject.str(k: String): String =
    runCatching { (this[k] as? JsonPrimitive)?.contentOrNull }.getOrNull() ?: ""

private fun JsonObject.strOrNull(k: String): String? =
    runCatching { (this[k] as? JsonPrimitive)?.contentOrNull }.getOrNull()

private fun JsonObject.num(k: String): Double? =
    runCatching { (this[k] as? JsonPrimitive)?.doubleOrNull }.getOrNull()

private fun JsonObject.strList(k: String): List<String> = runCatching {
    (this[k] as? JsonArray)?.mapNotNull { e ->
        (e as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull?.takeIf { it.isNotBlank() }
    } ?: emptyList()
}.getOrNull() ?: emptyList()

/** venues_nearby RPC (0011) — hər xəta boş siyahıya düşür, proqram çökmür. */
internal suspend fun fetchVenuesNearby(
    lat: Double? = null, lng: Double? = null,
    category: String? = null, limit: Int = 20,
): List<VenueNearbyData> = withContext(Dispatchers.IO) {
    runCatching {
        val c = SupabaseBackend.client ?: return@runCatching emptyList()
        val root = c.postgrest.rpc(
            function = "venues_nearby",
            parameters = buildJsonObject {
                lat?.let { put("p_lat", kotlinx.serialization.json.JsonPrimitive(it)) }
                lng?.let { put("p_lng", kotlinx.serialization.json.JsonPrimitive(it)) }
                if (!category.isNullOrBlank()) {
                    put("p_category", kotlinx.serialization.json.JsonPrimitive(category))
                }
                put("p_limit", kotlinx.serialization.json.JsonPrimitive(limit))
            },
        ).decodeAs<JsonElement>()
        val arr = (root as? JsonArray)
            ?: ((root as? JsonObject)?.get("data") as? JsonArray)
            ?: return@runCatching emptyList()
        parseVenueNearby(arr)
    }.getOrDefault(emptyList())
}

/** Məsafə etiketi — insan kartları (PeopleScreen) ilə EYNİ dil:
 *  <1000 m → „850 m“, əks hal → „2.1 km“. */
internal fun formatDistanceKm(meters: Double): String =
    if (meters < 1000) "${meters.toInt()} m"
    else "%.1f km".format(java.util.Locale.US, meters / 1000.0)

/** İstifadəçi ↔ venue Haversine (server məsafəsi yoxdursa fallback). */
internal fun venueDistanceM(
    myLat: Double?, myLng: Double?, v: Partner,
): Double? {
    if (myLat == null || myLng == null) return null
    return QoshulLocation.distanceM(myLat, myLng, v.lat, v.lng)
}
