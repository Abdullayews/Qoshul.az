package az.qoshul.app.features.venues

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import az.qoshul.app.core.backend.SupabaseBackend
import az.qoshul.app.core.engine.AppEngine
import az.qoshul.app.core.location.QoshulLocation
import az.qoshul.app.core.model.Partner
import az.qoshul.app.core.ui.EmptyState
import az.qoshul.app.core.ui.NavState
import az.qoshul.app.core.ui.PushScreenScaffold
import az.qoshul.app.core.ui.Route
import az.qoshul.app.core.ui.SectionHeading
import az.qoshul.app.core.ui.VenueMiniCard
import az.qoshul.app.core.ui.ViewHeading
import az.qoshul.app.features.partners.PartnerCard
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

// ═══════════════════════════════════════════════════════════════════════
// D-205 (Loop 16, sahib direktivi 2026-12-01):
//   „Tərəfdaş Məkanlar bölməsini ana menyunun ən alt hissəsinə köçürün;
//   üfüqi sürüşdürülə bilən lent halına gətirin (eynilə 'Sənə uyğun
//   insanlar' kimi); hər kartda məsafə mütləq göstərilməlidir;
//   karta toxunulduqda birbaşa həmin məkanın profili açılmalıdır.“
//
// Ekran: alt-nav MƏKANLAR tabı (index 4) → istifadəçinin mövqeyinə ən
// yaxın məkanların ÜFÜQİ LENTİ (venues_nearby RPC — 0011) + bütün
// məkanların siyahısı (kart toxunuşu → VenueDetail). Məsafə: server
// distance_m; koordinat yoxdursa Haversine fallback (QoshulLocation.distanceM).
// ═══════════════════════════════════════════════════════════════════════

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

@Composable
fun VenuesScreen(engine: AppEngine, nav: NavState) {
    val ctx = LocalContext.current

    // İstifadəçi mövqeyi (P0 filtrləri locateOnce-dadır: 20m-dən dəqiq, mock/stale rədd)
    var myLat by rememberSaveable { mutableStateOf<Double?>(null) }
    var myLng by rememberSaveable { mutableStateOf<Double?>(null) }
    LaunchedEffect(Unit) {
        when (val r = QoshulLocation.locateOnce(ctx)) {
            is QoshulLocation.LocateResult.Found -> { myLat = r.lat; myLng = r.lng }
            else -> Unit // fallback: Haversine etiketi gizli qalır
        }
    }

    // Server lent — venues_nearby (koordinatla; xəta → engine.partners fallback)
    var nearby by remember { mutableStateOf<List<VenueNearbyData>>(emptyList()) }
    LaunchedEffect(myLat, myLng) {
        nearby = fetchVenuesNearby(lat = myLat, lng = myLng, limit = 12)
    }

    // Karusel kartları: server gəlirsə RPC məlumatı; gəlmirsə
    // engine.partners + Haversine fallback (hər halda LENTDƏ məsafə VAR)
    data class RibbonCard(
        val id: String, val name: String, val category: String, val priceRange: String,
        val rating: Double, val discountPercent: Int, val image: String,
        val imageUrl: String?, val distanceLabel: String?,
    )

    // Loop 17: kartlar yalnız (nearby, mövqe) dəyişəndə yenidən qurulur —
    // əvvəl hər recomposition-da partners kopyası + Haversine + sort
    val cards: List<RibbonCard> = remember(nearby, myLat, myLng) { if (nearby.isNotEmpty()) {
        nearby.map { v ->
            RibbonCard(
                id = v.id, name = v.name, category = v.category, priceRange = v.priceRange,
                rating = v.rating, discountPercent = v.discountPercent,
                image = v.image, imageUrl = v.imageUrl,
                distanceLabel = v.distanceM?.let { formatDistanceKm(it) },
            )
        }
    } else {
        engine.partners
            .map { v -> v to venueDistanceM(myLat, myLng, v) }
            .sortedBy { it.second ?: Double.MAX_VALUE }
            .take(12)
            .map { (v, d) ->
                RibbonCard(
                    id = v.id, name = v.name, category = v.category, priceRange = v.priceRange,
                    rating = v.rating, discountPercent = v.discountPercent,
                    image = v.image, imageUrl = v.imageUrl,
                    distanceLabel = d?.let { formatDistanceKm(it) },
                )
            }
    } }

    PushScreenScaffold(title = "Tərəfdaş Məkanlar", onBack = { nav.pop() }) { mod ->
        LazyColumn(
            modifier = mod.fillMaxSize(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 21.dp, bottom = 24.dp),
        ) {
            item {
                ViewHeading(
                    title = "Ən yaxın məkanlar",
                    subtitle = "Mövqeyinizə görə — toxunun, profil açılsın.",
                )
            }
            if (cards.isEmpty()) {
                item {
                    EmptyState(
                        icon = Icons.Filled.Storefront,
                        text = "Hazırda tərəfdaş məkan yoxdur. Bağlantı gələndə yenidən yoxla.",
                    )
                }
            } else {
                // ÜFÜQİ LENT — „Sənə uyğun insanlar“ patterni (LazyRow)
                item {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        contentPadding = PaddingValues(vertical = 4.dp),
                    ) {
                        items(cards, key = { it.id }, contentType = { "venue" }) { v ->
                            VenueMiniCard(
                                imageKey = v.image,
                                name = v.name,
                                category = v.category,
                                priceRange = v.priceRange,
                                rating = v.rating,
                                discount = v.discountPercent.takeIf { it > 0 },
                                imageUrl = v.imageUrl,
                                distanceLabel = v.distanceLabel,
                                onClick = { nav.push(Route.VenueDetail(v.id)) },
                            )
                        }
                    }
                }
            }
            // — Bütün məkanlar (siyahı, kart toxunuşu → profil) —
            item {
                Spacer(Modifier.height(16.dp))
                SectionHeading(title = "Bütün məkanlar", icon = Icons.Filled.Storefront)
            }
            if (engine.partners.isEmpty()) {
                item {
                    EmptyState(
                        icon = Icons.Filled.Storefront,
                        text = "Məkan siyahısı boşdur.",
                    )
                }
            } else {
                items(engine.partners, key = { it.id }, contentType = { "partner" }) { p ->
                    PartnerCard(
                        p,
                        onClick = { nav.push(Route.VenueDetail(p.id)) },
                    )
                    Spacer(Modifier.height(20.dp))
                }
            }
        }
    }
}
