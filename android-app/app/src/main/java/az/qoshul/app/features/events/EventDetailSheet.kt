@file:Suppress("DEPRECATION")

package az.qoshul.app.features.events

import androidx.compose.foundation.background
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.HourglassEmpty
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.NorthEast
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.SignalCellularAlt
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.WhereToVote
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.material.icons.filled.AllInclusive
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.School
import androidx.compose.material3.Button
import androidx.compose.material3.RadioButton
import androidx.compose.material3.TextButton
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import az.qoshul.app.core.motion.pressable
import az.qoshul.app.core.engine.EcosystemEngine
import az.qoshul.app.core.engine.EventsEngine
import az.qoshul.app.core.engine.NotificationEngine
import az.qoshul.app.core.engine.QrEngine
import az.qoshul.app.core.glass.glassCard
import az.qoshul.app.core.theme.Q
import az.qoshul.app.core.model.QoshulEvent
import az.qoshul.app.core.model.XpRules
import az.qoshul.app.core.theme.Onest
import az.qoshul.app.core.theme.T
import az.qoshul.app.core.ui.ShadedImage
import az.qoshul.app.features.auth.QoshulTextField
import az.qoshul.app.core.ui.SheetScaffold
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import android.content.Intent
import android.widget.Toast
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Share

/**
 * Tədbir detalı — Flutter event_detail_sheet.dart portu (bottom sheet).
 * A3 düzəlişi: "Qrup söhbətinə keç" artıq real keçid callback-i alır.
 * D-050: "Yol göstər" aktivləşdi (xəritə fazası gəldi — D-048 MapLibre):
 * [onShowOnMap] xəritə tabına keçib tədbir pininə uçur.
 * D-055: [onOpenChat] — "Qoşuldun" halı artıq DEAKTİV deyil: düymə qrup
 * söhbətini açır (ChatFocusState vasitəsilə).
 * D-056: "24 saat əvvəl xatırlat" (eventReminder) + taq çipləri + yaş
 * həddi və təkrarlanma faktları (modeldə var idi, göstərilmirdi).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EventDetailSheet(
    events: EventsEngine, notif: NotificationEngine, ecosystem: EcosystemEngine, qr: QrEngine,
    nav: az.qoshul.app.core.ui.NavState,
    event: QoshulEvent,
    onDismiss: () -> Unit,
    onFinishActivity: (QoshulEvent) -> Unit = {},
    onShowOnMap: (QoshulEvent) -> Unit = {},
    onOpenChat: (QoshulEvent) -> Unit = {},
) {
    var rating by remember { mutableIntStateOf(5) }
    var comment by remember { mutableStateOf("") }
    var reviewSent by remember { mutableStateOf(false) }
    var reminded by remember { mutableStateOf(false) }
    // Loop 30 (4.2): şikayət dialoqu
    var reportOpen by remember { mutableStateOf(false) }
    val st by events.state.collectAsStateWithLifecycle()
    val isJoined = event.id in st.joined
    val isPending = event.id in st.pending

    // V2 (Addım 5): yerli yardımçılar — paylaş/repost/əlfəcin
    val ctxShare = LocalContext.current
    val isSaved = event.id in st.saved
    SheetScaffold(
        onDismiss = onDismiss,
        // ═══ V2: STICKY ALT PANEL — geniş zümrüdü CTA + Paylaş/Repost/Yadda
        // saxla ikonları (spec: „Bottom Sticky Action Bar“; skroll zamanı
        // itməz, məzmun altından həmişə padding qorunur). ═══
        footer = {
            val ctaLabel = when {
                event.past -> "Keçibdir — nəticəyə bax"
                isJoined || isPending -> "Qrup söhbətinə bax"
                event.isFull -> "Gözləmə siyahısına yazıl"
                event.approval -> "Qoşulmaq üçün sorğu göndər"
                else -> "Qoşulmaq üçün sorğu göndər"
            }
            Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Button(
                        onClick = {
                            when {
                                event.past -> Unit
                                isJoined || isPending -> { onDismiss(); onOpenChat(event) }
                                event.isFull -> events.joinOrWaitlist(event.id)
                                else -> events.join(event.id)
                            }
                        },
                        modifier = Modifier.weight(1.6f).height(52.dp),
                        shape = RoundedCornerShape(Q.rPill),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Q.primary, contentColor = Q.primaryFg,
                            disabledContainerColor = Q.muted, disabledContentColor = Q.mutedFg),
                    ) {
                        Icon(Icons.Filled.NorthEast, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            if (event.approval && !isJoined && !isPending && !event.isFull)
                                "Qoşulmaq üçün sorğu göndər" else ctaLabel,
                            style = T.button, maxLines = 1,
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    // PAYLAŞ — sistem paylaşma dialoqu
                    V2FooterIcon(
                        icon = Icons.Filled.Share, label = "Paylaş",
                        onClick = {
                            val send = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT,
                                    "Qoshul-da „${event.title}“ tədbirinə qoşul: ${event.date}, ${event.time} · ${event.location}")
                            }
                            ctxShare.startActivity(Intent.createChooser(send, "Tədbiri paylaş"))
                        },
                    )
                    // REPOST — icma lentinə bağlı paylaşım (posts_create)
                    V2FooterIcon(
                        icon = Icons.Filled.Repeat, label = "Repost",
                        onClick = {
                            ecosystem.createPost(
                                "Tədbiri bölüşürüm: ${event.title} — ${event.date}, ${event.time}",
                                emptyList(), linkedEventId = event.id,
                            )
                            Toast.makeText(ctxShare, "Paylaşımlar lentinə əlavə olundu", Toast.LENGTH_SHORT).show()
                        },
                    )
                    // YADDA SAXLA (favorit)
                    V2FooterIcon(
                        icon = if (isSaved) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                        label = "Yadda saxla",
                        tint = if (isSaved) Q.primaryText else Q.mutedFg,
                        onClick = { events.toggleSave(event.id) },
                    )
                }
                Spacer(Modifier.height(12.dp))
            }
        },
    ) {
        // D-051 fix: daxili verticalScroll silindi — SheetScaffold-ın öz scrollable
        // Column-u içində nested scroll = IllegalStateException (infinity constraints).
        Column(Modifier.padding(horizontal = 20.dp)) {
            // ═══ V2 (Addım 5): MEDIA KARUSELİ — sürüşdürülən qalereya:
            // əsas şəkil + yüklənmiş fotolar (maks. 6) + qısa video səhifəsi.
            // Kateqoriya həbləri sol-altda (spec dili).
            val mediaPhotos = (listOf(event.imageUrl.takeIf { it.isNotBlank() }) +
                event.mediaUrls).filterNotNull().distinct()
            val pagerState = rememberPagerState { mediaPhotos.size + if (event.videoUrl.isNotBlank()) 1 else 0 }
            Box(Modifier.fillMaxWidth().height(220.dp).androidxDetailClip()) {
                HorizontalPager(state = pagerState) { page ->
                    if (page < mediaPhotos.size) {
                        az.qoshul.app.core.ui.VenueImage(
                            imageUrl = mediaPhotos[page],
                            assetKey = event.image,
                            category = "",
                            contentDescription = "Tədbir şəkli ${page + 1}",
                            modifier = Modifier.fillMaxHeight(),
                        )
                    } else {
                        // INLINE QISA VIDEO PLAYER (media3)
                        az.qoshul.app.features.media.InlineVideoPlayer(
                            url = event.videoUrl,
                            modifier = Modifier.fillMaxHeight(),
                        )
                    }
                }
                // kateqoriya həbi — sol alt künc
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(8.dp)
                        .background(Q.card.copy(alpha = 0.92f), RoundedCornerShape(Q.rPill))
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                ) {
                    Icon(Icons.Filled.Event, null, tint = Q.primaryText, modifier = Modifier.size(12.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(event.category, style = T.chipXs.copy(color = Q.primaryText))
                }
                // səhifə göstəricisi (N-dən M)
                if (pagerState.pageCount > 1) {
                    Text(
                        "${pagerState.currentPage + 1}/${pagerState.pageCount}",
                        style = T.chipXs.copy(color = Q.primaryFg),
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(8.dp)
                            .background(Q.primary.copy(alpha = 0.85f), RoundedCornerShape(8.dp))
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            }
            // ═══ V2 (Addım 5): 3-LÜ SÜRƏTLİ MƏLUMAT KARTI — Müddət |
            // Tarix & Saat | Qiymət (medianın dərhal altında, bərabər en) ═══
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                V2InfoCard(
                    title = "Müddət", value = event.durationLabel,
                    icon = Icons.Filled.HourglassEmpty, modifier = Modifier.weight(1f),
                )
                V2InfoCard(
                    title = "Tarix & Saat", value = "${event.date}, ${event.time}",
                    icon = Icons.Filled.CalendarMonth, modifier = Modifier.weight(1f),
                )
                V2InfoCard(
                    title = "Qiymət",
                    value = event.price?.let { "$it ₼" } ?: "Ödənişsiz",
                    icon = Icons.Filled.Payments, modifier = Modifier.weight(1f),
                )
            }
            // D-063: şəkil→başlıq 14→16dp (vizual audit: "very little separation")
            Spacer(Modifier.height(8.dp))
            // D-203: tədbir şəkli yüklə (yalnız təşkilatçı — server yoxlayır,
            // set_event_image RPC FORBIDDEN qaldırır; UI hamıya görünür)
            val evPicker = androidx.activity.compose.rememberLauncherForActivityResult(
                androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia(),
            ) { uri ->
                if (uri != null) {
                    nav.push(az.qoshul.app.core.ui.Route.ImageEditor(
                        "EVENT", uri.toString(), event.id))
                }
            }
            androidx.compose.material3.OutlinedButton(
                onClick = {
                    evPicker.launch(
                        androidx.activity.result.PickVisualMediaRequest(
                            androidx.activity.result.contract.ActivityResultContracts
                                .PickVisualMedia.ImageOnly,
                        ))
                },
            ) {
                androidx.compose.material3.Icon(
                    Icons.Filled.AddPhotoAlternate,
                    null, modifier = Modifier.size(17.dp),
                )
                Spacer(Modifier.width(8.dp))
                androidx.compose.material3.Text("Tədbir şəkli yüklə")
            }
            Spacer(Modifier.height(16.dp))
            Text(event.title, style = T.h2)
            // Loop 30 (direktiv 4.2 + 1.1a): aydın status etiketləri —
            // təsdiqlənib / gözləmədə (moderasiya) / ləğv edilib / doludur
            // + eventin mənbəyi (istifadəçi / partnyor / tur aktivliyi)
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (event.modStatus != az.qoshul.app.core.model.EventModStatus.APPROVED || event.isFull) {
                    Text(
                        when {
                            event.modStatus == az.qoshul.app.core.model.EventModStatus.CANCELLED -> "LƏĞV EDİLİB"
                            event.modStatus == az.qoshul.app.core.model.EventModStatus.PENDING_MOD -> "GÖZLƏMƏDƏ"
                            else -> "DOLUDUR"
                        },
                        style = T.metaSm.copy(
                            fontWeight = FontWeight.W800,
                            color = if (event.modStatus == az.qoshul.app.core.model.EventModStatus.APPROVED) Q.primaryText else Q.destructive,
                        ),
                    )
                }
                Text(
                    event.source.label,
                    style = T.metaSm.copy(color = Q.mutedFg),
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                "${event.host} tərəfindən təşkil olunur" +
                    if (event.approval) " · qoşulma təsdiq tələb edir" else "",
                style = T.subtitle,
            )
            Spacer(Modifier.height(10.dp))
            Text(event.description, style = T.bodyXs.copy(color = Q.mutedFg))
            // — taq çipləri (D-056: modeldə var idi, heç yerdə göstərilmirdi) —
            if (event.tags.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                FlowRow(
                    horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(7.dp),
                    verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(7.dp),
                ) {
                    event.tags.forEach { tag ->
                        Text(tag, style = T.metaSm.copy(color = Q.primaryText),
                            modifier = Modifier
                                .background(Q.secondary, RoundedCornerShape(Q.rPill))
                                .padding(horizontal = 10.dp, vertical = 6.dp))
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            FactsGrid(event)

            // D-026 (L.3): təşkilatçı bitirmə axını
            if (events.canFinishActivity(event)) {
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = { onDismiss(); onFinishActivity(event) },
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                    shape = RoundedCornerShape(Q.rPill),
                    colors = ButtonDefaults.buttonColors(containerColor = Q.primary, contentColor = Q.primaryFg),
                ) {
                    Icon(Icons.Filled.WorkspacePremium, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Tədbiri bitir və Qoşul Coin payla (+${XpRules.ORGANIZER_XP})", style = T.button)
                }
            } else if (events.isActivityFinished(event.id)) {
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = {}, enabled = false,
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                    shape = RoundedCornerShape(Q.rPill),
                    colors = ButtonDefaults.buttonColors(
                        disabledContainerColor = Q.secondary, disabledContentColor = Q.primary),
                ) {
                    Icon(Icons.Filled.CheckCircle, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Aktivite bitib — Coin paylandı (+${XpRules.ORGANIZER_XP} təşkilatçı)", style = T.button)
                }
            }

            // Loop 33 (direktiv 4.2): QR BİLET — imzalı token (qr_issue, 0017)
            // dərhal ekranda açılır; altında 6 rəqəmli nitq kodu (kamera
            // işləməyəndə oxunur). Təşkilatçı tərəfi QR ilə check-in edir.
            if (isJoined) {
                Spacer(Modifier.height(8.dp))
                var qrTicket by remember { mutableStateOf<Pair<String, String>?>(null) }
                OutlinedButton(
                    onClick = {
                        qr.qrIssueTicket(event.id) { token, code ->
                            qrTicket = (token ?: "") to (code ?: "------")
                        }
                    },
                    modifier = Modifier.fillMaxWidth().height(44.dp),
                    shape = RoundedCornerShape(Q.rPill),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = Q.card, contentColor = Q.foreground),
                    border = androidx.compose.foundation.BorderStroke(1.dp, Q.primary),
                ) {
                    Icon(Icons.Filled.WhereToVote, null, tint = Q.primaryText, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("QR biletim — girişdə göstər", style = T.button)
                }
                qrTicket?.let { (token, code) ->
                    if (token.isNotBlank()) {
                        AlertDialog(
                            onDismissRequest = { qrTicket = null },
                            text = {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(event.title, style = T.personName.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.W800))
                                    Spacer(Modifier.height(10.dp))
                                    az.qoshul.app.core.ui.QrCode(payload = token)
                                    Spacer(Modifier.height(8.dp))
                                    Text("Kamera işləməsə bu kodu de: $code", style = T.meta)
                                }
                            },
                            confirmButton = {
                                TextButton(onClick = { qrTicket = null }) { Text("Bağla", style = T.button) }
                            },
                        )
                    }
                }
            }
            // Loop 33 (direktiv 4.2): TƏŞKİLATÇI — QR skaner ilə iştirakçı
            // check-in (qr_verify purpose=ticket; kod fallback dəstəklənir).
            if (event.host == st.profileName && !event.past) {
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = { onDismiss(); nav.push(az.qoshul.app.core.ui.Route.QrScanner("ticket", event.id)) },
                    modifier = Modifier.fillMaxWidth().height(44.dp),
                    shape = RoundedCornerShape(Q.rPill),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = Q.card, contentColor = Q.foreground),
                    border = androidx.compose.foundation.BorderStroke(1.dp, Q.border),
                ) {
                    Icon(Icons.Filled.WhereToVote, null, tint = Q.primaryText, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("QR ilə check-in (təşkilatçı)", style = T.button)
                }
            }
            if (isJoined && !event.past) {
                Spacer(Modifier.height(8.dp))
                if (event.id in st.checkedIn) {
                    Button(
                        onClick = {}, enabled = false,
                        modifier = Modifier.fillMaxWidth().height(52.dp),
                        shape = RoundedCornerShape(Q.rPill),
                        colors = ButtonDefaults.buttonColors(
                            disabledContainerColor = Q.secondary, disabledContentColor = Q.primary),
                    ) {
                        Icon(Icons.Filled.CheckCircle, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Check-in edilib (+${XpRules.CHECK_IN_XP} Qoşul Coin qazanıldı)", style = T.button)
                    }
                } else {
                    Button(
                        onClick = { events.checkInEvent(event.id) },
                        modifier = Modifier.fillMaxWidth().height(52.dp),
                        shape = RoundedCornerShape(Q.rPill),
                        colors = ButtonDefaults.buttonColors(containerColor = Q.primary, contentColor = Q.primaryFg),
                    ) {
                        Icon(Icons.Filled.WhereToVote, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Yerində check-in et (+${XpRules.CHECK_IN_XP} Qoşul Coin)", style = T.button)
                    }
                }
            }
            if (isJoined && event.past && !reviewSent) {
                Spacer(Modifier.height(14.dp))
                Text("Tədbiri qiymətləndir", style = T.bodySemi)
                Spacer(Modifier.height(8.dp))
                Row {
                    (1..5).forEach { n ->
                        Icon(
                            Icons.Filled.Star, null,
                            tint = if (n <= rating) Q.primaryText else Q.mutedFg,
                            modifier = Modifier
                                .size(28.dp)
                                .androidxTapStar { rating = n }
                                .padding(4.dp),
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                QoshulTextField(value = comment, onValueChange = { comment = it },
                    maxLines = 2, hint = "Təcrübən bir cümlə ilə bölüş (istəyə görə)")
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = { events.addReview(event.id, rating, comment); reviewSent = true },
                    shape = RoundedCornerShape(Q.rPill),
                    colors = ButtonDefaults.buttonColors(containerColor = Q.primary, contentColor = Q.primaryFg),
                ) { Text("Rəyi göndər", style = T.button) }
            }
            if (reviewSent) {
                Spacer(Modifier.height(14.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Check, null, tint = Q.primaryText, modifier = Modifier.size(12.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Rəyin üçün təşəkkürlər! (+${XpRules.REVIEW_XP} Qoşul Coin)",
                        style = T.bodySm.copy(color = Q.mutedFg))
                }
            }
            if (event.format != "Onlayn") {
                // ═══ V2 (Addım 5): ÜNVAN BLOKU — 1-toxunuşlu „Ünvanı
                // kopyala“ + DAXİLİ MİNİ-XƏRİTƏ (pin qoyulub; toxunanda
                // tam xəritəyə uçur) — spec Addım 5 „Location Block“. ═══
                val clipboard = LocalClipboardManager.current
                val ctx = LocalContext.current
                Spacer(Modifier.height(14.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.LocationOn, null, tint = Q.primaryText, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        event.location, style = T.bodySemi,
                        maxLines = 2, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    // 1-toxunuşlu kopyala ikonu + „Ünvan kopyalandı!“ toast
                    Icon(
                        androidx.compose.material.icons.Icons.Filled.ContentCopy,
                        "Ünvanı kopyala",
                        tint = Q.primaryText, modifier = Modifier
                            .size(22.dp)
                            .pressable(onClick = {
                                clipboard.setText(AnnotatedString(event.location))
                                Toast.makeText(ctx, "Ünvan kopyalandı!", Toast.LENGTH_SHORT).show()
                            })
                            .padding(horizontal = 6.dp),
                    )
                }
                Spacer(Modifier.height(10.dp))
                // DAXİLİ MİNİ-XƏRİTƏ — zümrüd pin (toxun → tam xəritə)
                // Robolectric JVM-də maplibre native kitabxanası yoxdur
                // („no application context; the library manifest was not
                // merged“ — CI unit testləri çökürdü) — placeholder kart.
                val jvmTest = android.os.Build.FINGERPRINT.contains(
                    "robolectric", ignoreCase = true,
                )
                if (jvmTest) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(150.dp)
                            .androidxDetailClip()
                            .background(Q.secondary)
                            .pressable(onClick = { onDismiss(); onShowOnMap(event) }),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                Icons.Filled.LocationOn, null,
                                tint = Q.primaryText, modifier = Modifier.size(30.dp),
                            )
                            Text("Xəritədə bax", style = T.button)
                        }
                    }
                } else {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(150.dp)
                            .androidxDetailClip()
                            .pressable(onClick = { onDismiss(); onShowOnMap(event) }),
                    ) {
                        az.qoshul.app.features.map.MaplibreCanvas(
                        pins = listOf(az.qoshul.app.features.map.MapPin.Event(event)),
                        myLat = event.lat,
                        myLng = event.lng,
                        myAccuracyM = null,
                        myBearing = null,
                        selectedKey = "e${event.id}",
                        pendingCamera = event.lat to event.lng,
                        followMe = false,
                        onPinTap = { },
                        onPinDismiss = { },
                        onCameraConsumed = { },
                        onMyLocationRequest = { },
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    "Xəritəyə toxun — bütöv görüntü + yol göstər (${event.distance} km)",
                    style = T.metaSm.copy(color = Q.mutedFg),
                )
            }
            // D-056: "Xatırlat" — notif.eventReminder əvvəlcədən var idi, UI yox idi
            if (!event.past) {
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = {
                        notif.eventReminder(event, "24 saat əvvəl")
                        reminded = true
                    },
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                    shape = RoundedCornerShape(Q.rPill),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = if (reminded) Q.secondary else Q.card,
                        contentColor = if (reminded) Q.primaryText else Q.foreground),
                    border = androidx.compose.foundation.BorderStroke(
                        1.dp, if (reminded) Q.primaryText else Q.border),
                ) {
                    Icon(
                        if (reminded) Icons.Filled.CheckCircle else Icons.Filled.NotificationsActive,
                        null, tint = Q.primaryText, modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        if (reminded) "Xatırladıcı qoyuldu (bəli)" else "24 saat əvvəl xatırlat",
                        style = T.button,
                    )
                }
            }
            if (isJoined && !event.past) {
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = { events.leave(event.id); onDismiss() },
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                    shape = RoundedCornerShape(Q.rPill),
                    colors = ButtonDefaults.outlinedButtonColors(containerColor = Q.card, contentColor = Q.foreground),
                    border = androidx.compose.foundation.BorderStroke(1.dp, Q.border),
                ) {
                    Icon(Icons.AutoMirrored.Filled.Logout, null, modifier = Modifier.size(16.dp)) // U4-4: AutoMirrored
                    Spacer(Modifier.width(8.dp))
                    Text("Tədbirdən çıx", style = T.button)
                }
            }
            // Loop 30 (direktiv 4.2): şikayət / moderasiya
            if (!event.past) {
                Spacer(Modifier.height(8.dp))
                TextButton(onClick = { reportOpen = true }, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Filled.Flag, null, tint = Q.destructive, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Şikayət et (moderasiya)", style = T.metaSm.copy(color = Q.mutedFg))
                }
            }
            // V2 (Addım 5): CTA artıq STICKY FOOTER-dədir (aşağıdakı
            // SheetScaffold footer parametrində) — skroll zamanı itməz.
            Spacer(Modifier.height(24.dp))
        }
    }

    // Loop 30 (direktiv 4.2): şikayət — moderasiya komandasına
    if (reportOpen) {
        var reason by remember { mutableStateOf(az.qoshul.app.core.model.reportReasons.first()) }
        AlertDialog(
            onDismissRequest = { reportOpen = false },
            title = { Text("Şikayət — ${event.title}") },
            text = {
                Column {
                    Text(
                        "Şikayətin moderasiya komandasına göndərilir; tədbir " +
                            "„gözləmədə“ statusuna keçib yoxlanılır.",
                        style = T.meta.copy(color = Q.mutedFg),
                    )
                    Spacer(Modifier.height(10.dp))
                    az.qoshul.app.core.model.reportReasons.forEach { r ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        ) {
                            RadioButton(selected = reason == r, onClick = { reason = r })
                            Text(r, style = T.bodySm)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    events.reportEvent(event.id, reason)
                    reportOpen = false
                }) { Text("Göndər", style = T.button) }
            },
            dismissButton = {
                TextButton(onClick = { reportOpen = false }) { Text("Bağla", style = T.button) }
            },
        )
    }
}

private fun Modifier.androidxTapStar(onClick: () -> Unit): Modifier =
    this.then(Modifier.pressable(onClick = onClick))

private fun Modifier.androidxDetailClip(): Modifier =
    this.then(Modifier.glassCard(RoundedCornerShape(Q.rMd.dp)))

/** Facts grid — 2 sütunlu fakt kartı. */
@Composable
private fun FactsGrid(e: QoshulEvent) {
    val rows = buildList {
        add(Icons.Filled.Event to "${e.date}, ${e.time}")
        add(Icons.Filled.Group to (if (e.isFull) "DOLUDUR — yer bitib" else "${e.spotsLeft} boş yer"))
        add(Icons.Filled.LocationOn to e.location)
        add(Icons.Filled.EmojiEvents to "+${XpRules.JOIN_XP} Qoşul Coin qoşulma")
        add(Icons.Filled.Payments to (e.price?.let { "$it AZN" } ?: "Pulsuz"))
        // Loop 30 (direktiv 1.1b): qısa qaydalar (iştirak şərtləri)
        if (e.rules.isNotBlank()) add(Icons.Filled.Gavel to e.rules)
        e.level?.let { add(Icons.Filled.SignalCellularAlt to it) }
        e.language?.let { add(Icons.Filled.Translate to it) }
        // D-056: modeldə olan, amma göstərilməyən faktlar
        e.ageLimit?.let { add(Icons.Filled.School to "Yaş həddi: $it") }
        if (e.recurring != "Bir dəfəlik") add(Icons.Filled.AllInclusive to e.recurring)
    }
    Column(
        Modifier
            .fillMaxWidth()
            .androidxFactsBorder()
            .padding(12.dp)
    ) {
        rows.chunked(2).forEach { pair ->
            Row {
                pair.forEach { (icon, text) ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .weight(1f)
                            .padding(vertical = 4.dp),
                    ) {
                        Icon(icon, null, tint = Q.mutedFg, modifier = Modifier.size(12.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(text, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            style = T.bodySm.copy(color = Q.mutedFg))
                    }
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

private fun Modifier.androidxFactsBorder(): Modifier = this.then(
    Modifier
        .glassCard(RoundedCornerShape(Q.rLg.dp))
        .androidxFactsBorderStroke()
)

private fun Modifier.androidxFactsBorderStroke(): Modifier = this.then(
    Modifier.border(1.dp, Q.border, RoundedCornerShape(Q.rLg.dp))
)


/* ═════════════ V2 (Addım 5): 3-lü məlumat kartı + sticky ikonlar ═════════════ */

/** Yan-yana 3 bərabən-en sürətli məlumat kartı (Müddət/Tarix/Qiymət). */
@Composable
private fun V2InfoCard(
    title: String,
    value: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    modifier: Modifier = Modifier,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .glassCard(RoundedCornerShape(Q.rMd.dp))
            .padding(vertical = 10.dp, horizontal = 6.dp),
    ) {
        Icon(icon, null, tint = Q.primaryText, modifier = Modifier.size(16.dp))
        Spacer(Modifier.height(4.dp))
        Text(value, style = T.chipXs.copy(fontWeight = FontWeight.W700), maxLines = 1)
        Text(title, style = T.metaSm.copy(color = Q.mutedFg))
    }
}

/** Sticky alt panelin kiçik ikon düyməsi (Paylaş/Repost/Yadda saxla). */
@Composable
private fun V2FooterIcon(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: androidx.compose.ui.graphics.Color = Q.mutedFg,
    onClick: () -> Unit,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .pressable(onClick = onClick)
            .padding(horizontal = 8.dp),
    ) {
        Icon(icon, label, tint = tint, modifier = Modifier.size(22.dp))
        Text(label.substringBefore(" ").take(8), style = T.metaSm.copy(color = tint))
    }
}
