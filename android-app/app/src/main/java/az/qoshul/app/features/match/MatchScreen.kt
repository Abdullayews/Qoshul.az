package az.qoshul.app.features.match

import androidx.compose.foundation.Image
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.HealthAndSafety
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.HealthAndSafety
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.animation.core.tween
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import az.qoshul.app.core.engine.PeopleEngine
import az.qoshul.app.core.engine.VenueEngine
import az.qoshul.app.core.motion.Motion
import az.qoshul.app.core.motion.PopIn
import az.qoshul.app.core.motion.pressable
import az.qoshul.app.core.model.Person
import az.qoshul.app.core.theme.Q
import az.qoshul.app.core.theme.T
import az.qoshul.app.core.ui.EmptyState
import az.qoshul.app.core.ui.NavState
import az.qoshul.app.core.ui.PushScreenScaffold
import az.qoshul.app.core.ui.SafetyNote
import az.qoshul.app.core.ui.imagePaint
import kotlinx.coroutines.launch
import kotlin.math.abs

/*
 * ════════════════════════════════════════════════════════════════════
 * „TANIŞ OL“ — LOOP 60 YENİDƏNQURMA (PeopleScreen ilə eyni kart dili):
 * dartılabilir dəst + dairəvi hərəkət düymələri (KEÇ ağ kontur + qırmızı
 * ✕ / MARAQLIYAM brend dairə + ağ ürək), 24dp radius kart, kapsul
 * uyğunluq çipi, maraq çipləri.
 *
 * MƏNTİQ EYNİ (qorunur): swipe server avtoriteti (engine.swipe),
 * D-187 maraq = söhbət başlanığıcı (match-siz də), match → dialoq →
 * söhbət, report/blokla menyu, təhlükəsizlik məsləhətləri.
 * D-054: hədd dp əsaslı (DPI-uyğun). D-055: [onOpenChat] konkret
 * şəxsi söhbəti açır (ChatFocusState).
 * ════════════════════════════════════════════════════════════════════
 */
@Composable
fun MatchScreen(engine: PeopleEngine, venue: VenueEngine, nav: NavState, onOpenChat: (Person) -> Unit = {}) {
    // Loop 18: swipe suspend çağırışları üçün scope (main heç vaxt bloklanmır)
    val scope = rememberCoroutineScope()
    var reportFor by remember { mutableStateOf<Person?>(null) }
    var safetyOpen by remember { mutableStateOf(false) }
    var matchDialog by remember { mutableStateOf<Person?>(null) }
    // D-187: maraq bildirilən (match olmayan) şəxs — animasyondan sonra chatə keç
    var lastLiked by remember { mutableStateOf<Person?>(null) }
    val st by engine.state.collectAsStateWithLifecycle()
    val candidates = engine.matchCandidates

    // D-187: LIKE (match-siz) → kart uçub getdikdən ~200ms sonra söhbətə keç.
    // Gecikmə: kartın uçuş animasiyası (D2=250ms tween) bitməsinə IMKAN —
    // dərhal keçid animasiyanı kəsib lag hissi verirdi.
    LaunchedEffect(lastLiked) {
        val p = lastLiked ?: return@LaunchedEffect
        kotlinx.coroutines.delay(260)
        lastLiked = null
        nav.pop()
        onOpenChat(p)
    }

    PushScreenScaffold(
        title = "Tanış ol",
        onBack = { nav.pop() },
        actions = {
            IconButton(onClick = { safetyOpen = true }) {
                Icon(Icons.Outlined.HealthAndSafety, "Təhlükəsizlik məsləhətləri", modifier = Modifier.size(20.dp))
            }
        },
    ) { mod ->
        if (candidates.isEmpty()) {
            Box(mod.fillMaxSize(), contentAlignment = Alignment.Center) {
                EmptyState(
                    icon = Icons.Filled.FavoriteBorder,
                    text = if (st.swipes.isEmpty())
                        "Hazırda yeni kart yoxdur.\nYaxınlıqdakı insanlar burada görünəcək."
                    else "Bu günlük kartlar bitdi.\nYeni insanlar üçün sabah yenidən bax!",
                    action = null,
                )
            }
        } else {
            Column(mod.fillMaxSize().padding(horizontal = 20.dp)) {
                Spacer(Modifier.height(14.dp))
                Box(Modifier.weight(1f)) {
                    val deck = candidates.take(3)
                    // arxa kartlar — dərinlik
                    deck.drop(1).reversed().forEachIndexed { i, p ->
                        val depth = deck.size - 1 - i
                        Box(
                            Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    // D-054: dp əsaslı dərinlik ofseti
                                    translationY = -12.dp.toPx() * depth
                                    scaleX = 1f - 0.05f * depth
                                    scaleY = 1f - 0.05f * depth
                                }
                        ) {
                            CardFace(
                                person = p, people = engine, venue = venue, showActions = false,
                                onReport = { reportFor = p },
                                onPass = {}, onInterested = {},
                            )
                        }
                    }
                    // üst kart — dartılabilir
                    // D-061: first() əvəzinə firstOrNull — dəstə boşalsa
                    // üst kart sadəcə çizilmir, çökmür.
                    val top = deck.firstOrNull() ?: return@Box
                    SwipeCard(
                        person = top,
                        people = engine, venue = venue,
                        onSwiped = { interested ->
                            // Loop 18: swipe suspend — scope.launch ilə (əvvəl
                            // runBlocking 5 s main-i blokluyurdu → ANR riski)
                            scope.launch {
                                val matched = engine.swipe(top.id, interested)
                                if (matched) {
                                    matchDialog = top
                                } else if (interested && !engine.lastSwipeFailed) {
                                    // D-187: maraq = söhbət başlanğıcı (match-siz də)
                                    lastLiked = top
                                }
                            }
                        },
                        onReport = { reportFor = top },
                    )
                }
                if (candidates.size > 3) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "...və daha ${candidates.size - 3} insan növbəti kartlarda",
                        textAlign = TextAlign.Center, style = T.meta,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Spacer(Modifier.height(16.dp))
                SafetyNote()
                Spacer(Modifier.height(16.dp))
            }
        }
    }

    // — match dialoqu —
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
                            Modifier.size(68.dp).background(Q.secondary, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) { Icon(Icons.Filled.Favorite, null, tint = Q.primaryText, modifier = Modifier.size(32.dp)) }
                    }
                    Spacer(Modifier.height(14.dp))
                    Text("Match!", style = T.statSm)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "${p.fullName} də sənə maraq göstərdi. Söhbəti başla " +
                            "(+10 Qoşul Coin, gündə max 3).",
                        textAlign = TextAlign.Center,
                        style = T.bodySm,
                    )
                }
            },
            confirmButton = {
                // D-055: konkret söhbətə keçir
                TextButton(onClick = { matchDialog = null; nav.pop(); onOpenChat(p) }) { Text("Söhbətə keç") }
            },
            dismissButton = {
                TextButton(onClick = { matchDialog = null }) { Text("Davam et") }
            },
        )
    }

    // — təhlükəsizlik dialoqu —
    if (safetyOpen) {
        AlertDialog(
            onDismissRequest = { safetyOpen = false },
            title = { Text("İlk görüş məsləhətləri") },
            text = {
                Column {
                    az.qoshul.app.core.model.safetyTips.forEach { (title, text) ->
                        Column(Modifier.padding(bottom = 10.dp)) {
                            Text(title, style = T.metaBold)
                            Spacer(Modifier.height(4.dp))
                            Text(text, style = T.bodySm.copy(color = Q.mutedFg))
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = { safetyOpen = false }) { Text("Bağla") }
            },
        )
    }

    // — report sheet —
    reportFor?.let { p ->
        var reason by remember { mutableStateOf(az.qoshul.app.core.model.reportReasons.first()) }
        AlertDialog(
            onDismissRequest = { reportFor = null },
            title = { Text("Report et") },
            text = {
                Column {
                    Text("${p.fullName} haqqında bildiriş. Səbəb seç:", style = T.subtitle)
                    Spacer(Modifier.height(8.dp))
                    az.qoshul.app.core.model.reportReasons.forEach { r ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            RadioButton(
                                selected = reason == r, onClick = { reason = r },
                                colors = RadioButtonDefaults.colors(selectedColor = Q.primaryText),
                            )
                            Text(r, style = T.bodyXs)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    engine.reportUser(p.id, reason)
                    reportFor = null
                }) { Text("Göndər") }
            },
            dismissButton = { TextButton(onClick = { reportFor = null }) { Text("Ləğv et") } },
        )
    }
}

/** Dartılabilir üst kart — swipe fizikası (D-025, Loop 25 ortaq yolu). */
@Composable
private fun SwipeCard(
    person: Person,
    people: PeopleEngine, venue: VenueEngine,
    onSwiped: (Boolean) -> Unit,
    onReport: () -> Unit,
) {
    // Loop 25: kart açarlı — köhnə dragX yeni karta ofset kimi keçirdi
    val dragX = remember(person.id) { androidx.compose.animation.core.Animatable(0f) }
    val dragY = remember(person.id) { androidx.compose.animation.core.Animatable(0f) }
    val scope = rememberCoroutineScope()
    // D-054: DPI-uyğun hədd — 110dp hər ekranda eyni fiziki məsafə
    val threshold = with(LocalDensity.current) { 110.dp.toPx() }
    val flyWidthPx = with(LocalDensity.current) {
        androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp.dp.toPx()
    }
    // Loop 25: düymə (KEÇ/MARAQLIYAM) + jest eyni uçuş yolundan keçir
    suspend fun flyOut(interested: Boolean) {
        dragX.animateTo(
            if (interested) flyWidthPx * 1.4f else -flyWidthPx * 1.4f,
            tween(Motion.D2, easing = Motion.ease),
        )
        onSwiped(interested)
        dragX.snapTo(0f); dragY.snapTo(0f)
    }
    var buttonSwipe by remember { androidx.compose.runtime.mutableStateOf<Pair<String, Boolean>?>(null) }
    androidx.compose.runtime.LaunchedEffect(buttonSwipe, person.id) {
        val t = buttonSwipe ?: return@LaunchedEffect
        if (t.first != person.id) { buttonSwipe = null; return@LaunchedEffect }
        flyOut(t.second)
        buttonSwipe = null
    }

    Box(
        Modifier
            .fillMaxSize()
            .pointerInput(person.id) {
                detectDragGestures(
                    onDragEnd = {
                        if (abs(dragX.value) > threshold) {
                            scope.launch { flyOut(dragX.value > 0) }
                        } else {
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
                    rotationZ = (dragX.value * 12f / 88.dp.toPx()).coerceIn(-12f, 12f)
                }
        ) {
            CardFace(
                person = person, people = people, venue = venue, showActions = true,
                onReport = onReport,
                onPass = { buttonSwipe = person.id to false },
                onInterested = { buttonSwipe = person.id to true },
                dragX = dragX.value, threshold = threshold,
            )
        }
    }
}

/**
 * Kart üzü — Loop 60 dili: 24dp radius + nazik kontur + yumşaq kölgə,
 * tam-ölçü foto + qradiyent, kapsul çiplər; KEÇ/MARAQLIYAM kart daxilində.
 */
@Composable
private fun CardFace(
    person: Person,
    people: PeopleEngine, venue: VenueEngine,
    showActions: Boolean,
    onReport: () -> Unit,
    onPass: () -> Unit,
    onInterested: () -> Unit,
    dragX: Float = 0f,
    threshold: Float = 300f,
) {
    val st by people.state.collectAsStateWithLifecycle()
    val shared = person.rolInterests.filter { it in st.interests }
    var menuOpen by remember { mutableStateOf(false) }

    Box(
        Modifier
            .fillMaxSize()
            .shadow(10.dp, RoundedCornerShape(Q.rXl.dp),
                ambientColor = Q.overlayDark.copy(alpha = 0.10f),
                spotColor = Q.overlayDark.copy(alpha = 0.14f))
            .background(Q.card, RoundedCornerShape(Q.rXl.dp))
    ) {
        Image(
            painter = imagePaint(person.image), contentDescription = person.fullName,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        // aşağı qradiyent — mətn oxunaqlığı
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        // Loop 72 (VLM audit): scrim 0.38 → 0.20-dən başlayır —
                        // "~1 km · Bakı" / "Tələbə · BDÜ" meta sətirləri orta zonada
                        // da tünd fon alır (əvvəl yalnız aşağı ~62%-də idi).
                        0f to Color.Transparent,
                        0.20f to Color.Transparent,
                        0.60f to Q.photoShade.copy(alpha = 0.55f),
                        1.0f to Q.photoShade.copy(alpha = 0.92f),
                    )
                ),
        )
        // uyğunluq çipi — yalnız real skor varsa (0046: saxta faiz YOX)
        if (person.match in 1..99) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(12.dp)
                    .background(Q.photoShade.copy(alpha = 0.55f), RoundedCornerShape(Q.rPill))
                    .border(1.dp, Q.photoShade.copy(alpha = 0.7f), RoundedCornerShape(Q.rPill))
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            ) {
                Text("${person.match}% uyğunluq",
                    style = T.badge.copy(fontWeight = FontWeight.W600, color = Q.photoFg))
            }
        }
        // report/blok menyu
        Box(Modifier.align(Alignment.TopStart).padding(4.dp)) {
            IconButton(onClick = { menuOpen = true }) {
                Icon(Icons.Filled.MoreVert, "Menyu", tint = Q.photoFg, modifier = Modifier.size(18.dp))
            }
            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                DropdownMenuItem(text = { Text("Report et") },
                    onClick = { menuOpen = false; onReport() })
                DropdownMenuItem(text = { Text("Blokla") },
                    onClick = {
                        menuOpen = false
                        people.blockUser(person.id)
                    })
            }
        }
        // — swipe möhürləri —
        if (dragX > 12f) {
            Text(
                "MARAQLIYAM",
                style = T.h3.copy(color = Q.primaryText),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(start = 18.dp, top = 34.dp)
                    .graphicsLayer { rotationZ = -10f }
                    .border(2.5.dp, Q.primaryText, RoundedCornerShape(Q.rPill))
                    .padding(horizontal = 10.dp, vertical = 4.dp),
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
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            )
        }
        // — məlumat + fəaliyyətlər —
        Column(
            Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, bottom = 16.dp)
        ) {
            Text("${person.firstName}, ${person.age}",
                style = T.statSm.copy(color = Q.photoFg))
            Spacer(Modifier.height(4.dp))
            Row {
                Icon(Icons.Filled.LocationOn, null, tint = Q.photoFg.copy(alpha = 0.7f), modifier = Modifier.size(11.dp))
                Spacer(Modifier.width(4.dp))
                Text(
                    (if (st.showDistance) "${person.distanceLabel} · ${person.city}" else person.city) +
                        "    ${venue.statusLabel(person.status)} · ${person.org}",
                    style = T.chipXs.copy(color = Q.photoFg.copy(alpha = 0.7f)),
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            if (person.rolInterests.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Row {
                    person.rolInterests.take(4).forEach { i ->
                        val isShared = i in shared
                        Text(
                            i,
                            style = T.metaSm.copy(
                                fontWeight = if (isShared) FontWeight.W700 else FontWeight.W500,
                                color = Q.photoFg),
                            modifier = Modifier
                                .padding(end = 6.dp)
                                .background(
                                    if (isShared) Q.primary.copy(alpha = 0.32f) else Q.photoFg.copy(alpha = 0.14f),
                                    RoundedCornerShape(Q.rPill),
                                )
                                .border(
                                    1.dp,
                                    if (isShared) Q.primary.copy(alpha = 0.65f) else Q.glassBorder,
                                    RoundedCornerShape(Q.rPill),
                                )
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Row {
                Icon(Icons.Filled.AutoAwesome, null,
                    tint = Q.photoFg.copy(alpha = 0.7f), modifier = Modifier.size(12.dp))
                Spacer(Modifier.width(6.dp))
                Text(person.reason, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    style = T.chipXs.copy(color = Q.photoFg.copy(alpha = 0.7f)))
            }
            if (showActions) {
                Spacer(Modifier.height(14.dp))
                Row {
                    // KEÇ — kontur pill (kartın öz daxilində)
                    Box(
                        Modifier
                            .weight(1f)
                            .height(48.dp)
                            .pressable(onClick = onPass)
                            .background(Q.photoFg.copy(alpha = 0.18f), RoundedCornerShape(12.dp))
                            .border(1.dp, Q.glassBorder, RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Close, null, tint = Q.photoFg, modifier = Modifier.size(17.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Keç", style = T.glassText(size = 13))
                        }
                    }
                    Spacer(Modifier.width(10.dp))
                    // MARAQLIYAM — brend pill
                    Box(
                        Modifier
                            .weight(2f)
                            .height(48.dp)
                            .pressable(onClick = onInterested)
                            .background(Q.primary, RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Favorite, null, tint = Q.primaryFg, modifier = Modifier.size(17.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Maraqlıyam", style = T.glassText(size = 13).copy(color = Q.primaryFg))
                        }
                    }
                }
            }
        }
    }
}

