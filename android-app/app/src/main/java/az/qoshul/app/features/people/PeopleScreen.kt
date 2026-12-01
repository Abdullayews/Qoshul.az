package az.qoshul.app.features.people

/*
 * ════════════════════════════════════════════════════════════════════
 * Sənə uyğun insanlar — SIFIRDAN (D-202, Loop 15)
 *
 * SAHİB DİREKTİVİ: „sənə uyğun insanlar yerinin apk və backend tərəfini
 * tam sıfırdan yarat … mesajlar bölməsinə girdikdə və ya sənə uyğun
 * insanlar yerində proqramın çökməsi problemini həll et“.
 *
 * KÖK DÜZƏLİŞ (çökmə):
 *   1. Əvvəl siyahı LOKAL idi (dataSource.people — brend şəkillərlə);
 *      server məlumatı yox idi. Yeni: SERVER avtoriteti — people_for_you
 *      RPC (0010) — məsafə + ortaq maraqlar + uyğunluq skoru serverdə.
 *   2. Parse TAM MÜDAFİƏLİDİR: HƏR sahə optString/optInt/optDouble
 *      defaultlarla (D-203 — 22023 dərsi: jsonb-null/skalyar qiymət
 *      client-i çökdürürdü). Boş/corrupted cavab → BOŞ siyahı (crash YOX).
 *   3. Yükləmə coroutine-da runCatching ilə — xəta CARDDIR, proqram YOX.
 *
 * UI: kart siyahısı — foto (real URL + paket fallback), @username,
 * ad/yaş, şəhər/məsafə, uyğunluq %, ortaq maraq çipləri, Keç/Maraqlıyam
 * (record_swipe RPC — D-176 server avtoriteti), eşleşmə → söhbətə keç.
 * ════════════════════════════════════════════════════════════════════
 */

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import az.qoshul.app.core.backend.SupabaseBackend
import io.github.jan.supabase.postgrest.postgrest
import az.qoshul.app.core.engine.AppEngine
import az.qoshul.app.core.ui.AvatarImage
import az.qoshul.app.core.ui.EmptyState
import az.qoshul.app.core.ui.NavState
import az.qoshul.app.core.theme.Q
import az.qoshul.app.core.theme.T
import az.qoshul.app.core.ui.PushScreenScaffold
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** Server tərəfli insan kartı — HƏR sahə defaultlu (D-203 crash-qoruması). */
data class PeopleCardData(
    val id: String = "",
    val username: String = "",
    val firstName: String = "",
    val lastName: String = "",
    val age: Int = 0,
    val city: String = "",
    val status: String = "",
    val bio: String = "",
    val photoUrl: String = "",
    val interests: List<String> = emptyList(),
    val commonInterests: List<String> = emptyList(),
    val distanceM: Double? = null,
    val matchPercent: Int = 0,
) {
    val displayName: String get() = username.takeIf { it.isNotBlank() }
        ?: listOf(firstName, lastName).filter { it.isNotBlank() }.joinToString(" ")
        .ifBlank { "İstifadəçi" }
}

/** D-203: hostile-parse — boş/null/məzmun-corrupted JSON heç vaxt çökdürmür. */
internal fun parsePeopleCards(raw: JsonArray): List<PeopleCardData> {
    val out = mutableListOf<PeopleCardData>()
    for (el in raw) {
        // element obyekt deyilsə (skalyar/null — 22023 patterni) → SKIP
        val o = (el as? JsonObject) ?: continue
        val card = PeopleCardData(
            id = o.str("id"),
            username = o.str("username"),
            firstName = o.str("first_name"),
            lastName = o.str("last_name"),
            age = o.num("age")?.toInt() ?: 0,
            city = o.str("city"),
            status = o.str("status"),
            bio = o.str("bio"),
            photoUrl = o.str("photo_url"),
            interests = o.strList("interests"),
            commonInterests = o.strList("common_interests"),
            distanceM = o.num("distance_m"),
            matchPercent = (o.num("match_percent")?.toInt() ?: 0).coerceIn(0, 99),
        )
        if (card.id.isNotBlank()) out.add(card)
    }
    return out
}

private fun JsonObject.str(k: String): String =
    runCatching { (this[k] as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull }
        .getOrNull() ?: ""

private fun JsonObject.num(k: String): Double? =
    runCatching { (this[k] as? kotlinx.serialization.json.JsonPrimitive)?.doubleOrNull }
        .getOrNull()

private fun JsonObject.strList(k: String): List<String> = runCatching {
    // D-203: yalnız HƏQİQİ string primitive-lər (rəqəm/null skip — 22023 dərsi)
    (this[k] as? JsonArray)?.mapNotNull { e ->
        (e as? kotlinx.serialization.json.JsonPrimitive)
            ?.takeIf { it.isString }?.contentOrNull?.takeIf { it.isNotBlank() }
    } ?: emptyList()
}.getOrNull() ?: emptyList()

/** people_for_you RPC (0010) — hər xəta boş siyahıya düşür, proqram çökmür. */
internal suspend fun fetchPeopleForYou(limit: Int = 20): List<PeopleCardData> =
    withContext(Dispatchers.IO) {
        runCatching {
            val c = SupabaseBackend.client ?: return@runCatching emptyList()
            // reader patterni (load_home kimi): decodeAs → JsonElement
            val root = c.postgrest.rpc(
                function = "people_for_you",
                parameters = kotlinx.serialization.json.buildJsonObject {
                    put("p_limit", kotlinx.serialization.json.JsonPrimitive(limit))
                },
            ).decodeAs<JsonElement>()
            val arr = (root as? JsonArray)
                ?: ((root as? JsonObject)?.get("data") as? JsonArray)
                ?: return@runCatching emptyList()
            parsePeopleCards(arr)
        }.getOrDefault(emptyList())
    }

@Composable
fun PeopleScreen(
    engine: AppEngine,
    nav: NavState,
    onOpenChat: (String) -> Unit,
) {
    var cards by remember { mutableStateOf<List<PeopleCardData>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf("") }
    // Keçilən/kartdakı id-lər — server listi ilə birləşir (swipe → dərhal yox)
    val dismissed = remember { mutableStateListOf<String>() }

    suspend fun reload() {
        loading = true; error = ""
        val r = fetchPeopleForYou()
        cards = r; loading = false
        if (r.isEmpty()) error = "EMPTY"
    }

    LaunchedEffect(Unit) { reload() }

    // D-202: server state — engine.state (showDistance kimi parametrlər)
    val st by engine.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()

    PushScreenScaffold(
        title = "Sənə uyğun insanlar",
        onBack = { nav.pop() },
    ) { mod ->
        PullToRefreshBox(
            isRefreshing = loading,
            onRefresh = { },
            modifier = mod.fillMaxSize(),
        ) {
            if (!loading && cards.none { it.id !in dismissed }) {
                EmptyState(
                    icon = Icons.Filled.Search,
                    text = if (error == "EMPTY")
                        "Yaxınlıqda yeni insan yoxdur.\nGörüşlərə qoşul, tanış ol!"
                    else "Siyahı boşdur.",
                )
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(
                        start = 16.dp, end = 16.dp, top = 14.dp, bottom = 24.dp,
                    ),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    items(cards.size, key = { cards[it].id }) { i ->
                        val p = cards[i]
                        if (p.id in dismissed) return@items
                        PeopleCard(
                            p = p,
                            showDistance = st.showDistance,
                            onPass = {
                                // Loop 18: swipe artıq suspend — main thread
                                // heç vaxt bloklanmır (əvvəl 5 s-ə qədər ANR)
                                scope.launch { engine.swipe(p.id, false) }
                                dismissed.add(p.id)
                            },
                            onLike = {
                                dismissed.add(p.id)
                                scope.launch {
                                    val matched = engine.swipe(p.id, true)
                                    if (matched) onOpenChat(p.id)
                                }
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PeopleCard(
    p: PeopleCardData,
    showDistance: Boolean,
    onPass: () -> Unit,
    onLike: () -> Unit,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .fillMaxWidth()
            .background(Q.card, RoundedCornerShape(Q.rLg.dp))
            .border(1.dp, Q.border, RoundedCornerShape(Q.rLg.dp))
            .padding(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            // Real istifadəçi fotosu (storage URL); boşdursa paket fallback
            AvatarImage(
                avatarKey = p.photoUrl.ifBlank { "friends" },
                contentDescription = p.displayName,
                modifier = Modifier.size(84.dp).clip(CircleShape),
            )
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(p.displayName, style = T.titleLg, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (p.age > 0) {
                    Spacer(Modifier.height(2.dp))
                    Text("${p.age} yaşında", style = T.meta)
                }
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.LocationOn, null, tint = Q.mutedFg, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(3.dp))
                    Text(
                        buildString {
                            append(p.city.ifBlank { "—" })
                            val d = p.distanceM
                            if (showDistance && d != null) {
                                append(" · ")
                                append(if (d < 1000) "${d.toInt()} m" else "%.1f km".format(d / 1000))
                            }
                        },
                        style = T.meta, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
                // Uyğunluq + status sətri
                Spacer(Modifier.height(4.dp))
                Text(
                    "%${p.matchPercent} uyğunluq" +
                        (p.status.takeIf { it.isNotBlank() }?.let { " · $it" } ?: ""),
                    style = T.badge.copy(color = Q.primaryFg),
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(40.dp)
                    .background(Q.primary, CircleShape),
            ) {
                Text("${p.matchPercent}%", style = T.badge.copy(color = Q.primaryFg))
            }
        }

        if (p.bio.isNotBlank()) {
            Spacer(Modifier.height(10.dp))
            Text(p.bio, style = T.body, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        if (p.commonInterests.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                p.commonInterests.take(3).forEach { c ->
                    Text(
                        c,
                        style = T.badge,
                        modifier = Modifier
                            .background(Q.card, RoundedCornerShape(Q.rPill))
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            IconButton(
                onClick = onPass,
                modifier = Modifier
                    .weight(1f)
                    .background(Q.card, RoundedCornerShape(Q.rPill)),
            ) { Icon(Icons.Filled.Close, "Keç", tint = Q.mutedFg) }
            IconButton(
                onClick = onLike,
                modifier = Modifier
                    .weight(1f)
                    .background(Q.primary, RoundedCornerShape(Q.rPill)),
            ) { Icon(Icons.Filled.Favorite, "Maraqlıyam", tint = Q.primaryFg) }
        }
    }
}
