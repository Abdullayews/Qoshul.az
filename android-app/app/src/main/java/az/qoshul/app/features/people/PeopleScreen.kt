package az.qoshul.app.features.people

/*
 * ════════════════════════════════════════════════════════════════════
 * Sənə uyğun insanlar — iOS STİLİ kart desti (Loop 21 fizikası +
 * Loop 24 vizual yenidənqurma)
 *
 * SAHİB DİREKTİVİ (2026-12-02, Loop 24): „sıfırdan araşdırıb tam yenidən
 * yaz — eyni məntiq və məqsədi saxla, amma dizaynı yaxşılaşdır; görüntü
 * xətalarını, daşmaları, köhnə stilli yerləri yenidən yaz — iOS orijinal
 * proqramlarının stilində olmalıdır“.
 *
 * MƏNTİQ BİRBİRU EYNİ QALIR (dəyişməz — testlərlə qorunur):
 *  • D-202/D-203 hostile-parse: PeopleCardData hər sahə defaultlu,
 *    skalyar/null/corrupted elementlər skip, dublikat id distinctBy
 *  • people_for_you RPC (0010) — hər xəta boş siyahıya düşür
 *  • D-176 swipe server avtoriteti (engine.swipe); D-187 maraq =
 *    söhbət başlanğıcı (match-siz də); match → dialoq → söhbət
 *  • Loop 18: swipe suspend — main thread bloklanmır
 *  • Loop 21 SwipeCard fizikası: 110dp DPI-uyğun hədd, 12° fırlanma,
 *    tween(D2) uçuş ×1.4, springSpec geri qayıdış, düymə tetikleyicisi
 *
 * iOS DİLİ (yalnız vizual qat — Loop 24):
 *  • Kart: 24dp fasiləsiz künc (rXl), zərif kontur + yumşaq kölgə
 *  • Uyğunluq çipi: yarı-şəffaf photoShade kapsul (iOS pill)
 *  • Möhürlər (MARAQLIYAM/KEÇ): kapsul kontur, tərs fırlanma — eyni
 *    tinder məntiqi, SF-stil təmizlik
 *  • Maraqlar: FlowRow — 4 çip uzun olanda daşma DÜZƏLDİLDİ
 *    (əvvəl sətir kartdan kənara axırdı; indi qatlanır)
 *  • Düymələr: iOS dairəvi hərəkət dili — KEÇ (ağ dairə + qırmızı X),
 *    MARAQLIYAM (brend dairə + ağ ürək) — eyni buttonSwipe məntiqi
 *  • QAYDA U1: bütün rənglər Q tokenlərindən; magic number YOX
 * ════════════════════════════════════════════════════════════════════
 */

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material.icons.filled.History
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import az.qoshul.app.core.backend.SupabaseBackend
import io.github.jan.supabase.postgrest.postgrest
import az.qoshul.app.core.engine.AppEngine
import az.qoshul.app.core.motion.Motion
import az.qoshul.app.core.motion.PopIn
import az.qoshul.app.core.motion.pressable
import az.qoshul.app.core.ui.AvatarImage
import az.qoshul.app.core.ui.EmptyState
import az.qoshul.app.core.ui.NavState
import az.qoshul.app.core.ui.PushScreenScaffold
import az.qoshul.app.core.ui.SafetyNote
import az.qoshul.app.core.theme.Q
import az.qoshul.app.core.theme.T
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlin.math.abs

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
    // Loop 21 (çökmə qoruması): server dublikat sətirləri (JOIN artığı) eyni
    // id-ni iki dəfə qaytara bilər — dest kartları id ilə identiklikləşdirir.
    return out.distinctBy { it.id }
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

/**
 * Kart desti ekranı — Loop 24 iOS vizualı, eyni məntiq:
 * dartılabilir dəst + dairəvi iOS hərəkət düymələri; swipe → engine.swipe
 * (server avtoriteti, D-176); match → dialoq → söhbət; maraq (match-siz)
 * → D-187 qaydasıyla birbaşa söhbət.
 */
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
        // BUG-FIX (swipe göndərilə bilmirdi): dəst insanları engine reyestrinə
        // yazılır — yoxsa personById bunları tanımayıb RPC-ni heç göndərmirdi
        engine.registerDeckPeople(r.map { c ->
            az.qoshul.app.core.model.Person(
                id = c.id, firstName = c.firstName, lastName = c.lastName,
                username = c.username, image = c.photoUrl, city = c.city,
                status = c.status.ifBlank { "other" }, org = "",
                interest = c.interests.joinToString(" · "),
                match = c.matchPercent, reason = "",
                age = if (c.age > 0) c.age else 24,
                distanceKm = ((c.distanceM ?: 1500.0) / 1000.0).coerceAtLeast(0.1),
            )
        })
    }

    LaunchedEffect(Unit) { reload() }

    // D-202: server state — engine.state (showDistance kimi parametrlər)
    val st by engine.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()

    // Tinder-paritet: hər swipe fəaliyyəti titrəyişlə təsdiqlənir
    val haptic = LocalHapticFeedback.current

    // görünən dəst: hələ keçilməmiş kartlar (top → swipe)
    // Loop 25: server pariteti — engine.swipes (ERROR halında kart qayıdır)
    val deck = remember(cards, dismissed.size, st.swipes.size) {
        cards.filter { it.id !in dismissed && !st.swipes.containsKey(it.id) }
    }
    val top = deck.firstOrNull()

    // Loop 39 (sahib direktivi: „sənə uyğun insanlar yerində əvvəlkilər
    // görünmür … user hansı pəncərəni açsa anlıq olaraq ordakı fielddən
    // databaseyə info versin“): dest boşalan kimi serverdən YENİDƏN çəkilir
    // — yeni qoşulan/swipe-lənməmiş insanlar dərhal görünür. Qoruma:
    // ekran açılışında yalnız BİR dəfə (sonsuz dövr yoxdur — server boş
    // qayıdarsa avto-yeniləmə dayanır).
    var autoReloaded by remember { mutableStateOf(false) }
    LaunchedEffect(deck.size, loading) {
        if (deck.isEmpty() && !loading && !autoReloaded) {
            autoReloaded = true
            reload()
        }
    }

    // match dialoqu — Söhbətə keç / Davam et
    var matchDialog by remember { mutableStateOf<PeopleCardData?>(null) }
    // maraq (match-siz) → uçuş animasiyası bitəndən sonra birbaşa söhbət
    var likedOpen by remember { mutableStateOf<PeopleCardData?>(null) }
    // düymə ilə proqramatik swipe: kart id → maraqlı? (null = jest gözlənir)
    var buttonSwipe by remember { mutableStateOf<Pair<String, Boolean>?>(null) }

    LaunchedEffect(likedOpen) {
        val p = likedOpen ?: return@LaunchedEffect
        // uçuş tween (D2=250ms) bitməsinə imkan — dərhal keçid lag hissi verirdi
        kotlinx.coroutines.delay(260)
        likedOpen = null
        nav.pop()
        onOpenChat(p.id)
    }

    /** Ortak swipe nəticəsi: server avtoriteti + UI keçidi (jest də, düymə də). */
    fun onSwiped(card: PeopleCardData, interested: Boolean) {
        dismissed.add(card.id)
        scope.launch {
            // Loop 18: swipe suspend — main thread heç vaxt bloklanmır
            val matched = engine.swipe(card.id, interested)
            if (matched) {
                matchDialog = card
            } else if (interested && !engine.lastSwipeFailed) {
                // D-187: maraq = söhbət başlanğıcı (match-siz də).
                // Loop 25: ERROR halında maraq serverə ÇATMAYIB — keçid YOX
                likedOpen = card
            }
        }
    }

    // Loop 31: ləğv edilənlərin tarixçəsi (serverdən) — açılışda yenilə
    var historyOpen by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { engine.refreshPassedHistory() }
    if (historyOpen) {
        PassedHistorySheet(
            engine = engine,
            onDismiss = { historyOpen = false },
            onOpenChat = onOpenChat,
        )
    }

    PushScreenScaffold(
        title = "Sənə uyğun insanlar",
        onBack = { nav.pop() },
        // Loop 38 (sahib direktivi): tarixçə düyməsi SOLDA deyil — SAĞDA
        // (başlığın sağında; iOS NavigationBar pariteti: auxiliary action
        // trailing slotsunda). Keçmiş Loop 31 yerləşdirməsi geri alındı.
        actions = {
            IconButton(onClick = { historyOpen = true }) {
                Icon(
                    Icons.Filled.History,
                    contentDescription = "Keçdiklərimin tarixçəsi",
                    tint = Q.primaryText,
                )
            }
        },
    ) { mod ->
        PullToRefreshBox(
            isRefreshing = loading,
            onRefresh = { scope.launch { reload() } },
            modifier = mod.fillMaxSize(),
        ) {
            if (!loading && top == null) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    EmptyState(
                        icon = Icons.Filled.Search,
                        text = if (error == "EMPTY")
                            "Yaxınlıqda yeni insan yoxdur.\nGörüşlərə qoşul, tanış ol!"
                        else "Siyahı boşdur.",
                    )
                }
            } else if (top != null) {
                Column(
                    Modifier.fillMaxSize().padding(horizontal = 20.dp),
                ) {
                    Spacer(Modifier.height(14.dp))
                    // — dəst: arxa kartlar (dərinlik) + üst kart (dartma) —
                    Box(Modifier.weight(1f)) {
                        val visible = deck.take(3)
                        visible.drop(1).reversed().forEachIndexed { i, p ->
                            val depth = visible.size - 1 - i
                            Box(
                                Modifier
                                    .fillMaxSize()
                                    .graphicsLayer {
                                        // D-054: dp əsaslı dərinlik ofseti (xam px YOX)
                                        translationY = -12.dp.toPx() * depth
                                        scaleX = 1f - 0.05f * depth
                                        scaleY = 1f - 0.05f * depth
                                    }
                            ) {
                                PeopleCardFace(p, showDistance = st.showDistance, showInfo = false)
                            }
                        }
                        SwipeCard(
                            card = top,
                            showDistance = st.showDistance,
                            buttonTrigger = buttonSwipe,
                            onTriggerConsumed = { buttonSwipe = null },
                            onSwiped = { interested -> onSwiped(top, interested) },
                        )
                    }
                    if (deck.size > 3) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "...və daha ${deck.size - 3} insan növbəti kartlarda",
                            textAlign = TextAlign.Center, style = T.meta,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    Spacer(Modifier.height(14.dp))
                    // — iOS dairəvi hərəkət düymələri: KEÇ / MARAQLIYAM —
                    Row(
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        IosCircleButton(
                            size = 56.dp,
                            bg = Q.card,
                            border = Q.border,
                            icon = Icons.Filled.Close,
                            iconTint = Q.destructive,
                            iconSize = 24.dp,
                            contentDescription = "Keç",
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                buttonSwipe = top.id to false
                            },
                        )
                        Spacer(Modifier.width(20.dp))
                        IosCircleButton(
                            size = 64.dp,
                            bg = Q.primary,
                            border = Q.primary,
                            icon = Icons.Filled.Favorite,
                            iconTint = Q.primaryFg,
                            iconSize = 28.dp,
                            contentDescription = "Maraqlıyam",
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                buttonSwipe = top.id to true
                            },
                        )
                    }
                    Spacer(Modifier.height(14.dp))
                    SafetyNote()
                    Spacer(Modifier.height(16.dp))
                }
            }
        }
    }

    // — match dialoqu — Söhbətə keç / Davam et —
    matchDialog?.let { p ->
        AlertDialog(
            onDismissRequest = { matchDialog = null },
            text = {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    PopIn {
                        Box(
                            Modifier.size(68.dp).background(
                                Q.secondary,
                                androidx.compose.foundation.shape.CircleShape,
                            ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                Icons.Filled.Favorite, null,
                                tint = Q.primaryText, modifier = Modifier.size(32.dp),
                            )
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    Text("Match!", style = T.statSm)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "${p.displayName} də sənə maraq göstərdi. Söhbəti başla!",
                        textAlign = TextAlign.Center,
                        style = T.bodySm,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { matchDialog = null; nav.pop(); onOpenChat(p.id) }) {
                    Text("Söhbətə keç")
                }
            },
            dismissButton = {
                TextButton(onClick = { matchDialog = null }) { Text("Davam et") }
            },
        )
    }
}

/** iOS dairəvi hərəkət düyməsi — basıqda miqyas + haptik (pressable dili). */
@Composable
private fun IosCircleButton(
    size: androidx.compose.ui.unit.Dp,
    bg: Color,
    border: Color,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    iconTint: Color,
    iconSize: androidx.compose.ui.unit.Dp,
    contentDescription: String,
    onClick: () -> Unit,
) {
    Box(
        Modifier
            .size(size)
            .shadow(6.dp, androidx.compose.foundation.shape.CircleShape,
                ambientColor = Q.overlayDark.copy(alpha = 0.08f),
                spotColor = Q.overlayDark.copy(alpha = 0.12f))
            .pressable(onClick = onClick)
            .clip(androidx.compose.foundation.shape.CircleShape)
            .background(bg, androidx.compose.foundation.shape.CircleShape)
            .border(1.dp, border, androidx.compose.foundation.shape.CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            icon, contentDescription,
            tint = iconTint, modifier = Modifier.size(iconSize),
        )
    }
}

/**
 * Dartılabilir üst kart — tinder fizikası (MatchScreen SwipeCard pariteti):
 *  • drag → translation + fırlanma (12° ~ hər 88dp);
 *  • hədd (110dp DPI-uyğun) keçilsə → UÇUŞ (tween D2/ease, ekran eni ×1.4);
 *  • keçməsə → yay ilə geri qayıdış (springSpec);
 *  • [buttonTrigger] — düymə ilə eyni uçuşu tetikləyir (proqramatik swipe).
 */
@Composable
private fun SwipeCard(
    card: PeopleCardData,
    showDistance: Boolean,
    buttonTrigger: Pair<String, Boolean>?,
    onTriggerConsumed: () -> Unit,
    onSwiped: (Boolean) -> Unit,
) {
    // Loop 25 (benchmark review B): kart açarlı — dest dəyişəndə köhnə
    // dragX/dragY YENİ karta keçmirdi (kart ofsetli/fırlanmış donurdu)
    val dragX = remember(card.id) { Animatable(0f) }
    val dragY = remember(card.id) { Animatable(0f) }
    val scope = rememberCoroutineScope()
    // D-054: DPI-uyğun hədd — 110dp hər ekranda eyni fiziki məsafə
    val density = LocalDensity.current
    val threshold = with(density) { 110.dp.toPx() }
    // uçuş məsafəsi: ekran eni ×1.4 — PointerInputScope.size YALNIZ jest
    // blokunda görünür; proqramatik (düymə) yolu üçün configuration eni
    val flyWidthPx = with(density) {
        androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp.dp.toPx()
    }

    /** Ortak uçuş yolu — jest həddi və düymə eyni animasiyadan keçir. */
    suspend fun flyOut(interested: Boolean) {
        dragX.animateTo(
            if (interested) flyWidthPx * 1.4f else -flyWidthPx * 1.4f,
            tween(Motion.D2, easing = Motion.ease),
        )
        onSwiped(interested)
        dragX.snapTo(0f); dragY.snapTo(0f)
    }

    // düymə ilə proqramatik swipe (KEÇ / MARAQLIYAM): eyni uçuş animasiyası
    LaunchedEffect(buttonTrigger, card.id) {
        val t = buttonTrigger ?: return@LaunchedEffect
        if (t.first != card.id) { onTriggerConsumed(); return@LaunchedEffect }
        flyOut(t.second)
        // Loop 25: consume SONRA — əvvəl state yazılırdı, key dəyişib
        // flyOut-u bir kadrda ləğv edirdi (düymələr ÖLÜ idi, swipe getmirdi)
        onTriggerConsumed()
    }

    Box(
        Modifier
            .fillMaxSize()
            .pointerInput(card.id) {
                detectDragGestures(
                    onDragEnd = {
                        if (abs(dragX.value) > threshold) {
                            scope.launch { flyOut(dragX.value > 0) }
                        } else {
                            // YAY ilə geri qayıdış (springSpec — bounce)
                            scope.launch {
                                dragX.animateTo(0f, animationSpec = Motion.springSpec)
                                dragY.animateTo(0f, animationSpec = Motion.springSpec)
                            }
                        }
                    },
                    onDragCancel = {
                        scope.launch {
                            dragX.animateTo(0f, animationSpec = Motion.springSpec)
                            dragY.animateTo(0f, animationSpec = Motion.springSpec)
                        }
                    },
                ) { change, drag ->
                    change.consume()
                    scope.launch {
                        dragX.snapTo(dragX.value + drag.x)
                        dragY.snapTo(dragY.value + drag.y)
                    }
                }
            }
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    translationX = dragX.value
                    translationY = dragY.value
                    // D-054: fırlanma DPI-uyğun — 12° ~ hər 88dp dartma
                    rotationZ = (dragX.value * 12f / 88.dp.toPx()).coerceIn(-12f, 12f)
                }
        ) {
            PeopleCardFace(
                card, showDistance = showDistance, showInfo = true,
                dragX = dragX.value, threshold = threshold,
            )
        }
    }
}

/**
 * Kart üzü — iOS təmizliyi: tam-ölçü foto + qradiyent + kapsul çiplər.
 * Loop 24: maraqlar FLOW-ROW-da qatlanır (4 uzun çip artıq daşmır);
 * uyğunluq çipi və möhürlər kapsul dili; ad + yaş SF-tiqoqrafiyası.
 * [showInfo]=false arxa dərinlik kartları üçün (yalnız foto).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PeopleCardFace(
    card: PeopleCardData,
    showDistance: Boolean,
    showInfo: Boolean,
    dragX: Float = 0f,
    threshold: Float = 300f,
) {
    Box(
        Modifier
            .fillMaxSize()
            .shadow(10.dp, RoundedCornerShape(Q.rXl.dp),
                ambientColor = Q.overlayDark.copy(alpha = 0.10f),
                spotColor = Q.overlayDark.copy(alpha = 0.14f))
            .background(Q.card, RoundedCornerShape(Q.rXl.dp))
            .border(1.dp, Q.border, RoundedCornerShape(Q.rXl.dp))
    ) {
        // Real istifadəçi fotosu (storage URL); boşdursa paket fallback
        AvatarImage(
            avatarKey = card.photoUrl.ifBlank { "friends" },
            contentDescription = card.displayName,
            modifier = Modifier.fillMaxSize(),
        )
        // aşağı qradiyent — mətn oxunaqlığı (D-025 photoShade dili)
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    0f to Color.Transparent,
                    0.42f to Color.Transparent,
                    1.0f to Q.photoShade.copy(alpha = 0.94f),
                )
            )
        )
        // uyğunluq çipi (üst sağ) — iOS kapsul, yarı-şəffaf (UI-06)
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(12.dp)
                .background(Q.photoShade.copy(alpha = 0.55f), RoundedCornerShape(Q.rPill))
                .border(1.dp, Q.photoShade.copy(alpha = 0.7f), RoundedCornerShape(Q.rPill))
                .padding(horizontal = 11.dp, vertical = 5.dp),
        ) {
            Text(
                "%${card.matchPercent} uyğunluq",
                style = T.chipXs.copy(fontWeight = FontWeight.W700, color = Q.photoFg),
            )
        }
        // — tinder möhürləri — dartma istiqamətinə görə (D-025; iOS kapsul)
        if (dragX > 12f) {
            Text(
                "MARAQLIYAM",
                style = T.h3.copy(color = Q.primaryText),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(start = 18.dp, top = 34.dp)
                    .graphicsLayer { rotationZ = -10f }
                    .border(2.5.dp, Q.primaryText, RoundedCornerShape(Q.rPill))
                    .padding(horizontal = 12.dp, vertical = 5.dp),
            )
        } else if (dragX < -12f) {
            Text(
                "KEÇ",
                style = T.h3.copy(color = Q.destructive),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(end = 18.dp, top = 34.dp)
                    .graphicsLayer { rotationZ = 10f }
                    .border(2.5.dp, Q.destructive, RoundedCornerShape(Q.rPill))
                    .padding(horizontal = 12.dp, vertical = 5.dp),
            )
        }
        if (showInfo) {
            // — məlumat qatı (alt) — ad, yaş, şəhər/məsafə, maraqlar, bio —
            Column(
                Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, bottom = 16.dp)
            ) {
                Row(verticalAlignment = Alignment.Bottom) {
                    // ad (iOS: qalın ad + zəif yaş)
                    Text(
                        card.displayName,
                        style = T.statSm.copy(color = Q.photoFg),
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (card.age > 0) {
                        Text(
                            ", ${card.age}",
                            style = T.statSm.copy(
                                fontWeight = FontWeight.W400, color = Q.photoFg,
                            ),
                        )
                    }
                }
                Spacer(Modifier.height(5.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Filled.LocationOn, null,
                        tint = Q.photoFg.copy(alpha = 0.7f), modifier = Modifier.size(11.dp),
                    )
                    Spacer(Modifier.width(3.dp))
                    Text(
                        buildString {
                            append(card.city.ifBlank { "—" })
                            val d = card.distanceM
                            if (showDistance && d != null) {
                                append(" · ")
                                append(
                                    if (d < 1000) "${d.toInt()} m"
                                    else "%.1f km".format(d / 1000)
                                )
                            }
                            if (card.status.isNotBlank()) append(" · ${card.status}")
                        },
                        style = T.chipXs.copy(color = Q.photoFg.copy(alpha = 0.7f)),
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
                if (card.commonInterests.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    // Loop 24: FLOW-ROW — uzun maraq adları QATLANIR, kənara
                    // daşmır (əvvəlki Row-da 4 uzun çip kartdan çıxırdı)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        card.commonInterests.take(4).forEach { c ->
                            Text(
                                c,
                                style = T.metaSm.copy(
                                    fontWeight = FontWeight.W700, color = Q.photoFg,
                                ),
                                modifier = Modifier
                                    .background(
                                        Q.primary.copy(alpha = 0.32f),
                                        RoundedCornerShape(Q.rPill),
                                    )
                                    .border(
                                        1.dp, Q.primary.copy(alpha = 0.65f),
                                        RoundedCornerShape(Q.rPill),
                                    )
                                    .padding(horizontal = 10.dp, vertical = 5.dp),
                            )
                        }
                    }
                }
                if (card.bio.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        card.bio,
                        style = T.chipXs.copy(color = Q.photoFg.copy(alpha = 0.8f)),
                        maxLines = 2, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}


// ═════════ Loop 31: LƏĞV EDİLMİŞLƏR TARİXÇƏSİ + YENİDƏN YAZ ═════════

/**
 * Keçdiklərinin (ləğv etdiklərinin) tarixçəsi — sol-üst düymədən açılır.
 * Hər sətirdə „Yenidən yaz“ düyməsi: serverdə ən yeni hərəkət LIKE
 * yazılır (kart qayıtmır) və şəxsi söhbət açılır.
 */
@Composable
private fun PassedHistorySheet(
    engine: AppEngine,
    onDismiss: () -> Unit,
    onOpenChat: (String) -> Unit,
) {
    val st by engine.state.collectAsStateWithLifecycle()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Keçdiklərimin tarixçəsi") },
        text = {
            Column {
                Text(
                    "Ləğv etdiyin insanlar — istəyəndə yenidən yaz.",
                    style = T.bodyXs.copy(color = Q.mutedFg),
                )
                Spacer(Modifier.height(10.dp))
                if (st.passedHistory.isEmpty()) {
                    Text(
                        "Hələ heç kim ləğv edilməyib.",
                        style = T.bodySm,
                        modifier = Modifier.padding(vertical = 8.dp),
                    )
                } else {
                    // Loop 38 (crash fix): LazyColumn key DUPLİKAT OLMAZ —
                    // server (0016 read_pass_history DISTINCT ON) və klient
                    // (ChatBackend.passHistory distinctBy) qatlarından keçən
                    // tarixçə YENİ bir dən də idempotentləşir: eyni personId
                    // iki sətirdə gəlsə belə „Key was already used“ çökməsi
                    // MÜMKÜN DEYİL (üçüncü müdafiə xətti — belt & braces).
                    val history = remember(st.passedHistory) {
                        st.passedHistory.distinctBy { it.personId }
                    }
                    LazyColumn(
                        modifier = Modifier.height(320.dp),
                        verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(4.dp),
                    ) {
                        itemsIndexed(history, key = { _, p -> p.personId }) { _, person ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                if (person.photoUrl.isNotBlank()) {
                                    AvatarImage(
                                        person.photoUrl, person.name,
                                        Modifier.size(40.dp).clip(androidx.compose.foundation.shape.CircleShape),
                                    )
                                } else {
                                    Box(
                                        Modifier
                                            .size(40.dp)
                                            .clip(androidx.compose.foundation.shape.CircleShape)
                                            .background(Q.secondary),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            person.name.trim().take(1).uppercase().ifEmpty { "?" },
                                            style = T.titleLg.copy(color = Q.primaryText),
                                        )
                                    }
                                }
                                Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        person.name, style = T.bodySm.copy(
                                            fontWeight = FontWeight.W700,
                                        ),
                                    )
                                    Text(
                                        person.city.ifBlank { "Keçilib" },
                                        style = T.metaSm.copy(color = Q.mutedFg),
                                    )
                                }
                                TextButton(onClick = {
                                    engine.recontactPerson(person.personId, person.name)
                                    onOpenChat(person.personId)
                                    onDismiss()
                                }) { Text("Yenidən yaz") }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Bağla") }
        },
    )
}
