package az.qoshul.app.features.tours

@file:Suppress("DEPRECATION")

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.DirectionsBus
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Hiking
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import az.qoshul.app.core.engine.AdminEngine
import az.qoshul.app.core.engine.EventsEngine
import az.qoshul.app.core.engine.TourEngine
import az.qoshul.app.core.model.Tour
import az.qoshul.app.core.model.TourStageKind
import az.qoshul.app.core.model.reportReasons
import az.qoshul.app.core.glass.glassCard
import az.qoshul.app.core.theme.Q
import az.qoshul.app.core.theme.T
import az.qoshul.app.core.ui.EmptyState
import az.qoshul.app.core.ui.NavState
import az.qoshul.app.core.ui.PushScreenScaffold
import az.qoshul.app.core.ui.Route

/**
 * TUR DETAYI — Loop 30 (direktiv 3.1 + 1.2 + 2.2b): istifadəçi tərəfi.
 * Bütöv tur (başlıq, qiymət/depozit/ödənişsiz statusu, tutum, başlanğıc
 * nöqtəsi) + MARŞRUT TİMELAYNI — hər mərhələ vahid event mühərrikində
 * qeyd olunduğundan ayrıca qoşulma mümkündür. Əlaqə: zəng, WhatsApp,
 * tətbiqdaxili söhbət. Doludursa gözləmə siyahısı (2.2b).
 */
@Composable
fun TourDetailScreen(events: EventsEngine, tours: TourEngine, admin: AdminEngine, nav: NavState, tourId: String) {
    val st by events.state.collectAsStateWithLifecycle()
    val tour = remember(tourId, st.version) { tours.tourById(tourId) }
    var reportOpen by remember { mutableStateOf(false) }

    if (tour == null) {
        PushScreenScaffold(title = "Tur", onBack = { nav.pop() }) { mod ->
            Box(mod.fillMaxSize(), contentAlignment = Alignment.Center) {
                EmptyState(icon = Icons.Filled.Hiking, text = "Tur tapılmadı.")
            }
        }
        return
    }

    val joined = tourId in st.myTours
    val inWaitlist = events.waitlistFor(tourId).contains(st.profileName.ifBlank { "İstifadəçi" })

    PushScreenScaffold(title = "Tur", onBack = { nav.pop() }) { mod ->
        LazyColumn(
            mod.fillMaxSize(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 20.dp, end = 20.dp, bottom = 28.dp),
        ) {
            item {
                Spacer(Modifier.height(6.dp))
                Text(tour.title, style = T.h1)
                Spacer(Modifier.height(4.dp))
                Text(
                    "${tour.company} · ${tour.category}",
                    style = T.subtitle.copy(color = Q.mutedFg),
                )
                Spacer(Modifier.height(10.dp))
            }
            // 2.2b + 4.2: aydın status etiketi
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatusChip(
                        when {
                            tour.cancelled -> "LƏĞV EDİLİB"
                            tour.isFull -> "DOLUDUR — yer bitib"
                            else -> "TƏSDİQLƏNİB"
                        },
                        color = when {
                            tour.cancelled -> Q.destructive
                            tour.isFull -> Q.primaryText
                            else -> Q.primaryText
                        },
                    )
                    StatusChip(
                        if (tour.priceAzn > 0) "${tour.priceAzn} ₼" else "Ödənişsiz",
                        color = Q.mutedFg,
                    )
                    if (tour.depositAzn > 0) {
                        StatusChip("Depozit ${tour.depositAzn} ₼", color = Q.mutedFg)
                    }
                }
            }
            item {
                Spacer(Modifier.height(12.dp))
                Column(
                    Modifier
                        .fillMaxWidth()
                        .glassCard(RoundedCornerShape(Q.rLg.dp))
                        .padding(14.dp),
                ) {
                    InfoRow(Icons.Filled.Schedule, "${tour.startDate} · başlama ${tour.time}")
                    Spacer(Modifier.height(6.dp))
                    InfoRow(Icons.Filled.LocationOn, tour.startPoint)
                    Spacer(Modifier.height(6.dp))
                    InfoRow(Icons.Filled.People, "${tour.participants}/${tour.capacity} iştirakçı" +
                        if (tour.isFull) " — gözləmə siyahısı açıqdır" else "")
                    Spacer(Modifier.height(6.dp))
                    InfoRow(Icons.Filled.Hiking, "${tour.stages.size} mərhələ")
                    Spacer(Modifier.height(10.dp))
                    Text(tour.description, style = T.meta.copy(color = Q.foreground))
                }
            }
            // ── Loop 37 (direktiv 6.2): NƏQLİYYAT KARTI — avtobus növü,
            // oturacaq sayı və DOLULUQ PROGRESSİ (iştirakçı/oturacaq) —
            // iştirakçılara vizual qrafiklə təqdim olunur. ──
            if (tour.busType.isNotBlank()) {
                item(key = "tourTransport") {
                    Spacer(Modifier.height(12.dp))
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .glassCard(RoundedCornerShape(Q.rLg.dp))
                            .padding(14.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                Modifier.size(30.dp).background(Q.secondary, CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    Icons.Filled.DirectionsBus, null,
                                    tint = Q.primaryText, modifier = Modifier.size(16.dp),
                                )
                            }
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text("Nəqliyyat", style = T.metaSm.copy(color = Q.mutedFg, fontWeight = FontWeight.W700))
                                Text(tour.busType, style = T.bodySm.copy(fontWeight = FontWeight.W800))
                            }
                            if (tour.seatCount > 0) {
                                Text(
                                    "${tour.seatCount} oturacaq",
                                    style = T.metaSm.copy(color = Q.mutedFg),
                                )
                            }
                        }
                        if (tour.seatCount > 0) {
                            Spacer(Modifier.height(10.dp))
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    "Doluluk: ${tour.participants}/${tour.seatCount} oturacaq",
                                    style = T.metaSm.copy(color = Q.foreground),
                                )
                                Text(
                                    "${tour.seatFillPct}%",
                                    style = T.metaSm.copy(
                                        color = if (tour.seatFillPct >= 100) Q.primaryText else Q.mutedFg,
                                        fontWeight = FontWeight.W800,
                                    ),
                                )
                            }
                            Spacer(Modifier.height(6.dp))
                            // VİZUAL DOLULUQ ZOLAĞI — oturacaqların dolma faizi
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .background(Q.muted, RoundedCornerShape(Q.rPill.dp)),
                            ) {
                                Box(
                                    Modifier
                                        .fillMaxWidth(tour.seatFillPct / 100f)
                                        .height(8.dp)
                                        .background(Q.primary, RoundedCornerShape(Q.rPill.dp)),
                                )
                            }
                        }
                    }
                }
            }
            // ── Loop 37 (direktiv 6.2): MARŞRUT DAYANACAQLARI — VERTİKAL
            // TİMELAYN qrafiki (nöqtə + bağlayıcı xətt + vaxt çipi + ad). ──
            if (tour.routeStops.isNotEmpty()) {
                item(key = "tourRoute") {
                    Spacer(Modifier.height(14.dp))
                    Text("Marşrut və dayanacaqlar", style = T.bodySmBold)
                    Spacer(Modifier.height(8.dp))
                    RouteTimeline(tour.routeStops)
                }
            }
            // ── Loop 37 (direktiv 4.3): tur şirkətinin STATUS PAYLAŞIMLARI —─
            val opPosts = admin.businessStatusPosts("TOUR")
            if (opPosts.isNotEmpty()) {
                item(key = "tourStatus") {
                    Spacer(Modifier.height(14.dp))
                    Text("Şirkət statusları", style = T.bodySmBold)
                    Spacer(Modifier.height(8.dp))
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .glassCard(RoundedCornerShape(Q.rLg.dp))
                            .padding(14.dp),
                    ) {
                        opPosts.take(3).forEachIndexed { i, p ->
                            if (i > 0) {
                                Spacer(Modifier.height(8.dp))
                                Box(
                                    Modifier.fillMaxWidth()
                                        .height(1.dp)
                                        .background(Q.border),
                                )
                                Spacer(Modifier.height(8.dp))
                            }
                            Text(
                                p.text,
                                style = T.bodySm.copy(color = Q.foreground),
                            )
                            Text(
                                p.createdAt.format(
                                    java.time.format.DateTimeFormatter.ofPattern(
                                        "d MMM, HH:mm",
                                        java.util.Locale.forLanguageTag("az"),
                                    ),
                                ),
                                style = T.metaSm.copy(color = Q.mutedFg),
                            )
                        }
                    }
                }
            }
            // 3.1: qoşulma axını (2.2b: doludursa gözləmə)
            item {
                Spacer(Modifier.height(12.dp))
                if (tour.cancelled) {
                    Text(
                        "Bu tur ləğv edilib.",
                        style = T.bodySm.copy(color = Q.destructive, fontWeight = FontWeight.W700),
                        modifier = Modifier.fillMaxWidth(),
                        textAlign = TextAlign.Center,
                    )
                } else if (joined) {
                    Button(
                        onClick = { tours.tourLeave(tourId) },
                        modifier = Modifier.fillMaxWidth().height(50.dp),
                        shape = RoundedCornerShape(Q.rPill),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Q.secondary, contentColor = Q.primaryText,
                        ),
                    ) { Text("Qoşuldun — turdan çıx", style = T.button) }
                } else if (inWaitlist) {
                    Text(
                        "Gözləmə siyahısındasan — yer açılan kimi bildiriş alacaqsan.",
                        style = T.meta.copy(color = Q.primaryText, fontWeight = FontWeight.W600),
                        modifier = Modifier.fillMaxWidth(),
                        textAlign = TextAlign.Center,
                    )
                } else {
                    Button(
                        onClick = { tours.tourJoin(tourId) },
                        modifier = Modifier.fillMaxWidth().height(50.dp),
                        shape = RoundedCornerShape(Q.rPill),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Q.primary, contentColor = Q.primaryFg,
                        ),
                    ) {
                        Text(
                            if (tour.isFull) "Doludur — gözləmə siyahısına yazıl" else "Tura qoşul",
                            style = T.button,
                        )
                    }
                }
            }
            // 3.1: əlaqə — zəng, WhatsApp, tətbiqdaxili
            item {
                Spacer(Modifier.height(10.dp))
                Text("Əlaqə və müraciət", style = T.bodySmBold)
                Spacer(Modifier.height(8.dp))
                val ctx = LocalContext.current
                Column(
                    Modifier
                        .fillMaxWidth()
                        .glassCard(RoundedCornerShape(Q.rLg.dp))
                        .padding(14.dp),
                ) {
                    ContactRow(Icons.Filled.Call, "Zəng et — ${tour.phone}") {
                        ignoreResult {
                            ctx.startActivity(Intent(Intent.ACTION_DIAL, "tel:${tour.phone}".toUri()))
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    ContactRow(Icons.AutoMirrored.Filled.Chat, "WhatsApp ilə yaz") {
                        val digits = tour.whatsapp.filter(Char::isDigit)
                        ignoreResult {
                            ctx.startActivity(
                                Intent(Intent.ACTION_VIEW, "https://wa.me/${digits}".toUri()),
                            )
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    ContactRow(Icons.AutoMirrored.Filled.Chat, "Tətbiqdaxili söhbət — sual ver") {
                        nav.push(Route.Assistant)
                    }
                }
            }
            // 1.2: marşrut timeline — hər mərhələ EVENT kimi ayrıca qoşulur
            item {
                Spacer(Modifier.height(14.dp))
                Text("Marşrut — mərhələlər (event cədvəli)", style = T.bodySmBold)
                Spacer(Modifier.height(4.dp))
                Text(
                    "Hər mərhələ tətbiqin vahid event cədvəlindədir — bütöv tura " +
                        "qoşulmadan ayrıca da qoşula bilərsən.",
                    style = T.meta.copy(color = Q.mutedFg),
                )
                Spacer(Modifier.height(8.dp))
            }
            if (tour.stages.isEmpty()) {
                item {
                    EmptyState(
                        icon = Icons.Filled.Schedule,
                        text = "Mərhələlər hələ daxil edilməyib.\nTur şirkəti marşrutu hazırlayır.",
                    )
                }
            } else {
                itemsIndexed(tour.stages, key = { _, s -> s.id }) { i, s ->
                    StageRow(events, index = i, stage = s)
                }
            }
            // 4.2: şikayət / moderasiya
            item {
                Spacer(Modifier.height(14.dp))
                OutlinedButton(
                    onClick = { reportOpen = true },
                    modifier = Modifier.fillMaxWidth().height(44.dp),
                    shape = RoundedCornerShape(Q.rPill),
                    border = androidx.compose.foundation.BorderStroke(1.dp, Q.border),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = Q.card, contentColor = Q.foreground,
                    ),
                ) {
                    Icon(Icons.Filled.Flag, null, modifier = Modifier.height(15.dp), tint = Q.destructive)
                    Spacer(Modifier.width(8.dp))
                    Text("Şikayət et (moderasiya)", style = T.button)
                }
            }
        }
    }

    if (reportOpen) {
        ReportTourDialog(tours, tour = tour, onDismiss = { reportOpen = false })
    }
}

/** Mərhələ sətri — vahid event mühərriki ilə bağlı eventə qoşulma. */
@Composable
private fun StageRow(
    engine: EventsEngine,
    index: Int,
    stage: az.qoshul.app.core.model.TourStage,
) {
    val st by engine.state.collectAsStateWithLifecycle()
    val linked = stage.linkedEventId?.let { engine.eventById(it) }
    val joinedEvent = linked != null && (linked.id in st.joined || linked.id in st.pending)

    Column(
        Modifier
            .fillMaxWidth()
            .padding(top = 10.dp)
            .glassCard(RoundedCornerShape(Q.rLg.dp))
            .padding(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            // timeline nömrə dairəsi
            Box(
                Modifier
                    .size(26.dp)
                    .background(Q.primary, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Text("${index + 1}", style = T.metaSm.copy(color = Q.primaryFg, fontWeight = FontWeight.W800))
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    stage.title,
                    style = T.bodySm.copy(fontWeight = FontWeight.W700),
                )
                Text(
                    "${stage.kind.label} · ${stage.date} ${stage.time} · ${stage.durationMin} dəq",
                    style = T.metaSm.copy(color = Q.mutedFg),
                )
                Text(stage.location, style = T.metaSm.copy(color = Q.mutedFg))
            }
        }
        if (linked != null) {
            Spacer(Modifier.height(8.dp))
            if (linked.modStatus == az.qoshul.app.core.model.EventModStatus.CANCELLED) {
                Text(
                    "Bu aktivlik ləğv edilib.",
                    style = T.metaSm.copy(color = Q.destructive, fontWeight = FontWeight.W700),
                )
            } else if (joinedEvent) {
                Text(
                    "Bu aktivliyə qoşulsan.",
                    style = T.metaSm.copy(color = Q.primaryText, fontWeight = FontWeight.W700),
                )
            } else if (linked.isFull) {
                Text(
                    "Doludur — gözləmə siyahısı açıqdır.",
                    style = T.metaSm.copy(color = Q.mutedFg),
                )
            } else {
                Text(
                    "Qalan yer: ${linked.spotsLeft}",
                    style = T.metaSm.copy(color = Q.mutedFg),
                )
            }
        }
    }
}

@Composable
private fun InfoRow(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = Q.primaryText, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(8.dp))
        Text(text, style = T.meta.copy(color = Q.foreground))
    }
}

/** Əlaqə kartı — bütün sıra kliklənəndir (zəng/WhatsApp/tətbiqdaxili). */
@Composable
private fun ContactRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .background(Q.secondary, RoundedCornerShape(Q.rPill))
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Icon(icon, null, tint = Q.primaryText, modifier = Modifier.size(17.dp))
        Spacer(Modifier.width(10.dp))
        Text(label, style = T.bodySm.copy(color = Q.foreground), modifier = Modifier.weight(1f))
        Text("Aç", style = T.metaSm.copy(color = Q.primaryText, fontWeight = FontWeight.W700))
        Spacer(Modifier.width(6.dp))
    }
}

@Composable
private fun StatusChip(text: String, color: androidx.compose.ui.graphics.Color) {
    Box(
        Modifier
            .background(color.copy(alpha = 0.12f), RoundedCornerShape(Q.rPill))
            .border(1.dp, color.copy(alpha = 0.45f), RoundedCornerShape(Q.rPill))
            .padding(horizontal = 10.dp, vertical = 4.dp),
    ) {
        Text(text, style = T.metaSm.copy(color = color, fontWeight = FontWeight.W800))
    }
}

/** 4.2: şikayət dialoqu — moderasiya komandasına. */
@Composable
private fun ReportTourDialog(engine: TourEngine, tour: Tour, onDismiss: () -> Unit) {
    var reason by remember { mutableStateOf(reportReasons.first()) }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Şikayət — ${tour.title}") },
        text = {
            Column {
                Text(
                    "Şikayətin moderasiya komandasına göndərilir; tur „gözləmədə“ " +
                        "statusuna keçib yoxlanılır.",
                    style = T.meta.copy(color = Q.mutedFg),
                )
                Spacer(Modifier.height(10.dp))
                reportReasons.forEach { r ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                    ) {
                        androidx.compose.material3.RadioButton(
                            selected = reason == r,
                            onClick = { reason = r },
                        )
                        Text(r, style = T.bodySm)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                engine.reportTour(tour.id, reason)
                onDismiss()
            }) { Text("Göndər", style = T.button) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Bağla", style = T.button) } },
    )
}

/**
 * Loop 37 (direktiv 6.2): MARŞRUT TİMELAYNI — dayanacaqların VİZUAL
 * QRAFİKİ: yaşıl nöqtə + bağlayıcı xətt + vaxt çipi + dayanacağın adı.
 * Xətt IntrinsicSize.Min ilə sətirin tam hündürlüyünü tutur (iki sətirli
 * dayanacaqlarda da kəsilmir).
 */
@Composable
private fun RouteTimeline(stops: List<az.qoshul.app.core.model.TourStop>) {
    Column(Modifier.fillMaxWidth()) {
        stops.forEachIndexed { i, s ->
            Row(Modifier.height(IntrinsicSize.Min)) {
                // sol sütun: nöqtə + bağlayıcı xətt (son dayanacaqda yox)
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.fillMaxHeight().width(20.dp),
                ) {
                    Box(
                        Modifier
                            .size(14.dp)
                            .background(Q.primary, CircleShape),
                    )
                    if (i < stops.size - 1) {
                        Box(
                            Modifier
                                .width(2.dp)
                                .weight(1f)
                                .padding(top = 2.dp)
                                .background(Q.primary.copy(alpha = 0.35f)),
                        )
                    }
                }
                Spacer(Modifier.width(12.dp))
                Column(
                    Modifier
                        .weight(1f)
                        .padding(bottom = if (i < stops.size - 1) 16.dp else 0.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            s.time,
                            style = T.metaSm.copy(
                                color = Q.primaryText,
                                fontWeight = FontWeight.W800,
                            ),
                            modifier = Modifier
                                .background(Q.secondary, RoundedCornerShape(Q.rPill.dp))
                                .padding(horizontal = 8.dp, vertical = 2.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            if (i == 0) "Toplanış" else if (i == stops.size - 1) "Son nöqtə" else "Dayanacaq",
                            style = T.metaSm.copy(color = Q.mutedFg),
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        s.name,
                        style = T.bodySm.copy(color = Q.foreground, fontWeight = FontWeight.W700),
                    )
                    if (s.note.isNotBlank()) {
                        Text(s.note, style = T.metaSm.copy(color = Q.mutedFg))
                    }
                }
            }
        }
    }
}
