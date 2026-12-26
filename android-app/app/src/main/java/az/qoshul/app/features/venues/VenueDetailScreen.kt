@file:Suppress("DEPRECATION")

package az.qoshul.app.features.venues

import androidx.activity.compose.BackHandler
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.NearMe
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Percent
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.RateReview
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.TableRestaurant
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.WhereToVote
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.NorthEast
import androidx.compose.material.icons.filled.Event
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import android.widget.Toast
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.TextButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import az.qoshul.app.core.data.nextDateLabels
import az.qoshul.app.core.engine.AdminEngine
import az.qoshul.app.core.engine.EcosystemEngine
import az.qoshul.app.core.engine.EventsEngine
import az.qoshul.app.core.engine.NotificationEngine
import az.qoshul.app.core.engine.QrEngine
import az.qoshul.app.core.engine.VenueEngine
import az.qoshul.app.core.model.Partner
import az.qoshul.app.core.model.ADMIN_VENUE_ID
import az.qoshul.app.core.model.AdminZoneStatus
import az.qoshul.app.core.glass.glassCard
import az.qoshul.app.core.theme.Q
import az.qoshul.app.core.model.XpRules
import az.qoshul.app.core.motion.Motion
import az.qoshul.app.core.motion.PopIn
import az.qoshul.app.core.motion.pressable
import az.qoshul.app.core.theme.Onest
import az.qoshul.app.core.theme.T
import az.qoshul.app.core.ui.CategoryChip
import az.qoshul.app.core.ui.CommunityBanner
import az.qoshul.app.core.ui.EmptyState
import az.qoshul.app.core.ui.MapFocusState
import az.qoshul.app.core.ui.NavState
import az.qoshul.app.core.ui.QrCode
import az.qoshul.app.core.ui.RatingStars
import az.qoshul.app.core.ui.ResvStatusChip
import az.qoshul.app.core.ui.SectionHeading
import az.qoshul.app.core.ui.SectionLink
import az.qoshul.app.core.ui.SheetScaffold
import az.qoshul.app.core.ui.imagePaint
import az.qoshul.app.features.auth.QoshulTextField
import kotlinx.coroutines.launch

/**
 * Məkan detal + Rezerv axını — Flutter venue_detail_screen.dart +
 * reserve_sheet.dart portu (ROL E). Onlayn ödəniş YOXDUR.
 * D-050: "Yol tap" aktivdir — xəritəyə keçib məkan pininə uçur ([focus]).
 */
// U2.5 (UI-13): focus məcburi parametrdir — default-ifadə hər çağırışda
// YENİ MapFocusState yaradırdı (audit UI-13).
@Composable
fun VenueDetailScreen(events: EventsEngine, venues: VenueEngine, admin: AdminEngine, notif: NotificationEngine, ecosystem: EcosystemEngine, qr: QrEngine, nav: NavState, venueId: String,
    focus: MapFocusState) {
    val st by events.state.collectAsStateWithLifecycle()
    val venue = venues.venueById(venueId) ?: return
    var reserveOpen by remember { mutableStateOf(false) }
    // D-178: rəy yazma dialoqu (ulduz + mətn → server)
    var reviewOpen by remember { mutableStateOf(false) }
    // Loop 25 (benchmark review C-T13): hər kompozisiyada cari saat —
    // remember açıq qalan ekranda saat sınırını keçəndə köhnəlirdi
    val hour = events.now().hour
    val openNow = venue.isOpenAt(hour)
    val reviews = venues.venueReviews(venue.id)

    Column(Modifier.fillMaxSize().background(Q.background)) {
        // — şəkil başlıq (SliverAppBar portu) —
        Box(Modifier.fillMaxWidth().height(230.dp)) {
            // D-177: server şəkli (imageUrl) VƏYA kateqoriya ikonlu placeholder
            az.qoshul.app.core.ui.VenueImage(
                imageUrl = venue.imageUrl,
                assetKey = venue.image,
                category = venue.category,
                contentDescription = venue.name,
                modifier = Modifier.fillMaxSize(),
            )
            Box(
                Modifier.fillMaxSize().androidxVenueShade(),
            )
            IconButton(
                onClick = { nav.pop() },
                modifier = Modifier
                    .align(Alignment.TopStart)
                    // D-051 fix: geri düyməsi status barın altında qalırdı;
                    // şəkil full-bleed qalır, düymə inset alır.
                    .statusBarsPadding()
                    .padding(6.dp)
                    .size(40.dp)
                    // U3.1 (UI-06): glass → opaq photoShade dili (audit D-096)
                    .background(Q.photoShade.copy(alpha = 0.55f), CircleShape),
            ) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Geri", tint = Q.photoFg)
            }
        }
        Column(
            Modifier
                .weight(1f)
                // D-053 fix: məzmun alt sistem barının altında qalırdı — inset əlavə
                // olundu (şəkil başlıq full-bleed qalır, yalnız scroll hissə inset alır)
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
        ) {
            Spacer(Modifier.height(16.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(venue.name, style = T.stat, modifier = Modifier.weight(1f))
                if (venue.hasDiscount) {
                    Text(
                        "-${venue.discountPercent}% endirim",
                        style = T.bodySmW.copy(color = Q.accentFg),
                        modifier = Modifier
                            .background(Q.rankBadgeBg, RoundedCornerShape(Q.rMd.dp))
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                RatingStars(rating = venue.rating, size = 15.dp)
                Spacer(Modifier.width(6.dp))
                Text(String.format(java.util.Locale.US, "%.1f (%d rəy)", venue.rating, venue.reviewsCount), style = T.meta)
                Spacer(Modifier.width(10.dp))
                Text("${venue.category} · ${venue.priceRange}", style = T.meta)
            }
            // ═══ V2 (Addım 6): ÜNVAN + 1-toxunuşlu „Ünvanı kopyala“ +
            // Qızılı-Zümrüdü „Qoshul Partnyor“ nişanı ═══
            val clipboard = LocalClipboardManager.current
            val ctxV = LocalContext.current
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.LocationOn, null, tint = Q.primaryText, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    venue.address, style = T.meta, maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Icon(
                    Icons.Filled.ContentCopy, "Ünvanı kopyala",
                    tint = Q.primaryText,
                    modifier = Modifier
                        .size(19.dp)
                        .pressable(onClick = {
                            clipboard.setText(AnnotatedString(venue.address))
                            Toast.makeText(ctxV, "Ünvan kopyalandı!", Toast.LENGTH_SHORT).show()
                        })
                        .padding(horizontal = 4.dp),
                )
                // Qızılı-Zümrüdü partnyor nişanı (B2B status)
                Text(
                    "Qoshul Partnyor",
                    style = T.chipXs.copy(
                        color = az.qoshul.app.core.ui.V2Brand.emeraldDeep,
                        fontWeight = androidx.compose.ui.text.font.FontWeight.W800,
                    ),
                    modifier = Modifier
                        .padding(start = 4.dp)
                        .background(
                            az.qoshul.app.core.ui.V2Brand.mint,
                            androidx.compose.foundation.shape.RoundedCornerShape(Q.rPill),
                        )
                        .androidxPartnerBorder()
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }
            Spacer(Modifier.height(14.dp))
            // info kart
            Column(
                Modifier
                    .fillMaxWidth()
                    .androidxInfoCard()
                    .padding(14.dp)
            ) {
                InfoRow(Icons.Filled.Schedule, "${venue.hours} · " +
                    (if (openNow) "İndi açıqdır" else "Bağlıdır"),
                    color = if (openNow) Q.primaryText else Q.mutedFg)
                androidx.compose.material3.HorizontalDivider(color = Q.border, modifier = Modifier.padding(vertical = 8.dp))
                InfoRow(Icons.Filled.Payments, "Qiymət aralığı: ${venue.priceRange}")
                androidx.compose.material3.HorizontalDivider(color = Q.border, modifier = Modifier.padding(vertical = 8.dp))
                InfoRow(Icons.Filled.TableRestaurant,
                    "Rezerv: " + (if (venue.autoAccept) "avtomatik təsdiq" else "partnyor təsdiqi ilə"))
            }
            Spacer(Modifier.height(14.dp))
            if (venue.deal != null) {
                CommunityBanner(
                    icon = Icons.Filled.Percent,
                    title = "Aktiv təklif: ${venue.deal}",
                    subtitle = if (venue.autoAccept) "Rezerv avtomatik təsdiqlənir."
                    else "Rezerv partnyorun təsdiqini gözləyir (GÖZLƏYİR).",
                )
            }
            // ── Loop 37 (direktiv 4.3/2): məkanın STATUS PAYLAŞIMLARI —
            // sahib panelindən paylaşılan son hadisələr (məkan
            // admininin öz auditoriyasına yayını) ──
            val venuePosts = admin.businessStatusPosts("VENUE")
            if (venuePosts.isNotEmpty()) {
                Spacer(Modifier.height(14.dp))
                Column(
                    Modifier
                        .fillMaxWidth()
                        .androidxInfoCard()
                        .padding(14.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Filled.Storefront, null,
                            tint = Q.primaryText, modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Məkan statusları", style = T.bodySmBold)
                    }
                    Spacer(Modifier.height(8.dp))
                    venuePosts.take(3).forEachIndexed { i, p ->
                        if (i > 0) {
                            androidx.compose.material3.HorizontalDivider(
                                color = Q.border, modifier = Modifier.padding(vertical = 8.dp),
                            )
                        }
                        Text(p.text, style = T.bodySm.copy(color = Q.foreground))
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

            // ═══ V2 (Addım 6): BU MƏKANDA TƏDBİRLƏR — bu partnyor obyektində
            // keçirilən / planlaşdırılan görüşlər (event.venueId bağı) ═══
            val venueEvents = st.events.filter { it.venueId == venueId }.take(4)
            if (venueEvents.isNotEmpty()) {
                Spacer(Modifier.height(14.dp))
                SectionHeading(title = "Bu Məkanda Tədbirlər", icon = Icons.Filled.Event)
                Spacer(Modifier.height(8.dp))
                var detailEvent by remember {
                    mutableStateOf<az.qoshul.app.core.model.QoshulEvent?>(null)
                }
                venueEvents.forEach { e ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp)
                            .background(Q.card, androidx.compose.foundation.shape.RoundedCornerShape(Q.rLg.dp))
                            .androidxPartnerBorder()
                            .pressable(onClick = { detailEvent = e })
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                    ) {
                        Icon(Icons.Filled.Event, null, tint = Q.primaryText, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(e.title, style = T.bodySemi, maxLines = 1)
                            Text(
                                "${e.date}, ${e.time} · ${e.participants}/${e.capacity} nəfər",
                                style = T.metaSm.copy(color = Q.mutedFg), maxLines = 1,
                            )
                        }
                        Icon(
                            androidx.compose.material.icons.Icons.Filled.NorthEast, null,
                            tint = Q.mutedFg, modifier = Modifier.size(15.dp),
                        )
                    }
                }
                // tədbir detalı (Bu Məkanda Tədbirlər sətirlərindən)
                detailEvent?.let { ev ->
                    az.qoshul.app.features.events.EventDetailSheet(
                        events, notif, ecosystem, qr, nav = nav, event = ev,
                        onDismiss = { detailEvent = null },
                        onShowOnMap = { }, onOpenChat = { },
                    )
                }
            }

            // ── D-205 (Loop 16, sahib direktivi): MƏKAN QALEREYASI ──
            // „Tərəfdaş məkanların profillərində xüsusi qalereya — atmosferi
            // və keçirdikləri tədbirlərin şəkillərini nümayiş etdirmək üçün."
            // Mənbə: venues.photo_urls (0011) — Storage URL və ya brend açarı.
            if (venue.photoUrls.isNotEmpty()) {
                SectionHeading(title = "Qalereya", icon = Icons.Filled.PhotoLibrary)
                var galleryOpen by remember { mutableStateOf<Int?>(null) }
                androidx.compose.foundation.lazy.LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    itemsIndexed(
                        venue.photoUrls,
                        key = { i, _ -> i },
                    ) { i, item ->
                        VenueGalleryThumb(
                            item = item,
                            fallbackCategory = venue.category,
                            contentDescription = "${venue.name} qalereya şəkli ${i + 1}",
                            modifier = Modifier
                                .size(width = 132.dp, height = 96.dp)
                                .clip(RoundedCornerShape(Q.rMd.dp))
                                .pressable(onClick = { galleryOpen = i }),
                        )
                    }
                }
                galleryOpen?.let { idx ->
                    androidx.compose.ui.window.Dialog(onDismissRequest = { galleryOpen = null }) {
                        Box(
                            Modifier
                                .fillMaxSize()
                                .background(Q.photoShade.copy(alpha = 0.92f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            VenueGalleryThumb(
                                item = venue.photoUrls[idx],
                                fallbackCategory = venue.category,
                                contentDescription = "Qalereya şəkli tam görünüş",
                                modifier = Modifier.fillMaxSize(),
                            )
                            androidx.compose.material3.TextButton(
                                onClick = { galleryOpen = null },
                                modifier = Modifier.align(Alignment.TopEnd).statusBarsPadding(),
                            ) { Text("Bağla", style = T.button, color = Q.photoFg) }
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
            }

            SectionHeading(title = "Rəylər", icon = Icons.Filled.RateReview)
            // D-178: rəy yazma UI — serverə (add_venue_review, PENDING).
            // Bir məkana bir rəy (serverdən oxunan myVenueReviews ilə).
            if (!venues.venueReviewedByMe(venue.id)) {
                OutlinedButton(
                    onClick = { reviewOpen = true },
                    modifier = Modifier.fillMaxWidth().height(46.dp),
                    shape = RoundedCornerShape(Q.rPill),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = Q.card, contentColor = Q.foreground),
                    border = androidx.compose.foundation.BorderStroke(1.dp, Q.border),
                ) {
                    Icon(Icons.Filled.RateReview, null, tint = Q.primaryText, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Rəy yaz", style = T.button)
                }
                Spacer(Modifier.height(10.dp))
            } else {
                Text(
                    "Rəyin göndərilib — moderasiyadan sonra burada görünəcək.",
                    style = T.meta.copy(color = Q.mutedFg),
                )
                Spacer(Modifier.height(10.dp))
            }
            if (reviews.isEmpty()) {
                EmptyState(icon = Icons.Filled.RateReview, text = "Hələ rəy yazılmayıb.")
            } else {
                reviews.forEach { r ->
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .padding(bottom = 10.dp)
                            .androidxReviewCard()
                            .padding(12.dp)
                    ) {
                        Row {
                            Text(r.author, style = T.metaBold)
                            Spacer(Modifier.weight(1f))
                            RatingStars(rating = r.stars.toDouble(), size = 11.dp)
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(r.text, style = T.bodySm.copy(color = Q.mutedFg))
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            Row {
                // D-050: "Yol tap" AKTİV — xəritəyə keçib məkan pininə uçur
                OutlinedButton(
                    onClick = { nav.pop(); focus.venue(venue.id) },
                    modifier = Modifier.weight(1f).height(52.dp),
                    shape = RoundedCornerShape(Q.rPill),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = Q.card, contentColor = Q.foreground),
                    border = androidx.compose.foundation.BorderStroke(1.dp, Q.border),
                ) {
                    Icon(Icons.Filled.NearMe, null, tint = Q.primaryText, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Yol tap", style = T.button)
                }
                Spacer(Modifier.width(10.dp))
                Button(
                    onClick = { reserveOpen = true },
                    modifier = Modifier.weight(2f).height(52.dp),
                    shape = RoundedCornerShape(Q.rPill),
                    colors = ButtonDefaults.buttonColors(containerColor = Q.primary, contentColor = Q.primaryFg),
                ) {
                    Icon(Icons.Filled.TableRestaurant, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Rezerv et", style = T.button)
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(
                "Onlayn ödəniş yoxdur — rezerv yalnız yer ayırmadır. (Depozit məsələsi təsdiq gözləyir)",
                textAlign = TextAlign.Center, style = T.meta,
                modifier = Modifier.fillMaxWidth().padding(bottom = 24.dp),
            )
        }
    }

    if (reserveOpen) {
        ReserveSheet(venues, venue, onDismiss = { reserveOpen = false })
    }

    // D-178: rəy yazma dialoqu — ulduz seçimi + mətn; göndər → server
    if (reviewOpen) {
        AddVenueReviewDialog(
            venueName = venue.name,
            onDismiss = { reviewOpen = false },
            onSubmit = { stars, body ->
                venues.addVenueReview(venue.id, stars, body)
                reviewOpen = false
            },
        )
    }
}

/**
 * D-178: məkan rəyi dialoqu — 1-5 ulduz + mətn (200 hədd). Göndəriləndə
 * add_venue_review serverə yazır (PENDING); cavabda dialoq bağlanır.
 */
@Composable
private fun AddVenueReviewDialog(
    venueName: String,
    onDismiss: () -> Unit,
    onSubmit: (stars: Int, body: String) -> Unit,
) {
    var stars by remember { mutableIntStateOf(5) }
    var body by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Rəy yaz — $venueName") },
        text = {
            Column {
                Text("Təcrübəni qiymətləndir:", style = T.subtitle)
                Spacer(Modifier.height(10.dp))
                Row {
                    (1..5).forEach { i ->
                        IconButton(onClick = { stars = i }) {
                            Icon(
                                if (i <= stars) Icons.Filled.Star else Icons.Outlined.StarBorder,
                                null,
                                tint = if (i <= stars) Q.accent else Q.mutedFg,
                                modifier = Modifier.size(30.dp),
                            )
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
                QoshulTextField(
                    value = body,
                    onValueChange = { if (it.length <= 200) body = it },
                    maxLines = 3,
                    hint = "Nə yaxşı idi, nə yaxşılaşmalı?",
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onSubmit(stars, body.trim()) }) { Text("Göndər") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("İmtina") }
        },
    )
}

/** Məkan info sətri — D-063: vertical 6dp əlavə (toxunma hədəfi ~44dp). */
@Composable
private fun InfoRow(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String,
                    color: Color = Q.foreground) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
    ) {
        Icon(icon, null, tint = Q.mutedFg, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(10.dp))
        Text(text, style = T.bodyXs.copy(color = color))
    }
}

/** Rezerv axını: tarix → saat → nəfər → qeyd+kupon → təsdiq → status+QR. */
@Composable
fun ReserveSheet(engine: VenueEngine, venue: Partner, onDismiss: () -> Unit) {
    // U2.2 (UI-02): rezerv addımları/seçimlər proses ölümündən sağ qalır
    // (result — business nəticəsi: müvəqqətidir, bərpa lazım deyil)
    var step by rememberSaveable { mutableIntStateOf(0) }
    var date by rememberSaveable { mutableStateOf<String?>(null) }
    var time by rememberSaveable { mutableStateOf<String?>(null) }
    var party by rememberSaveable { mutableIntStateOf(2) }
    // Loop 29 (direktiv 3.2c): admin məkanında zona seçimi — yalnız
    // HAZIRDA AÇIQ olan zonalar göstərilir/seçilir
    var zoneId by rememberSaveable { mutableStateOf<String?>(null) }
    var note by rememberSaveable { mutableStateOf("") }
    var couponCode by rememberSaveable { mutableStateOf<String?>(null) }
    var result by remember { mutableStateOf<az.qoshul.app.core.model.Reservation?>(null) }
    val st by engine.state.collectAsStateWithLifecycle()

    // U1.2 (UI-16): çoxaddımlı rezerv sheet-ində GERİ bir addım geri qayıdır;
    // 1-ci addımda və ya nəticə ekranında sheet-i bağlayır (əvvəl: back
    // hər addımda bütün sheet-i qapatırdı — audit UI-16).
    BackHandler {
        if (result != null || step == 0) onDismiss() else step--
    }
    val dates = remember { nextDateLabels(today = engine.today()) } // A2: vahid clock
    val slots = engine.venueSlots(venue.id)
    // Loop 29: admin məkanı — yalnız açıq zonalar (BAĞLI/MƏŞĞUL gizli)
    val isAdminVenue = venue.id == ADMIN_VENUE_ID
    val openZones = remember(st.version) {
        if (isAdminVenue) st.adminZones.filter { it.status == AdminZoneStatus.OPEN } else emptyList()
    }
    val zonesRequired = isAdminVenue && st.adminZones.isNotEmpty()
    val selectedZone = openZones.firstOrNull { it.id == zoneId }
    val myCoupons = engine.activeCouponsFor(venue.id)
    val canConfirm = date != null && time != null &&
        // Loop 29: zonaları olan admin məkanında zonasız təsdiq YOX
        (!zonesRequired || zoneId != null)

    SheetScaffold(onDismiss = onDismiss) {
        Column(Modifier.padding(horizontal = 20.dp)) {
            Text("Rezerv — ${venue.name}", style = T.titleLg)
            Spacer(Modifier.height(4.dp))
            Text(
                if (step == 4) "Rezerv yaradıldı."
                else "Addım ${step + 1}/4 — " +
                    listOf("tarix", "saat", "nəfər sayı", "qeyd və kupon")[step],
                style = T.subtitle,
            )
            Spacer(Modifier.height(16.dp))
            when (step) {
                0 -> {
                    SectionTitle("Tarix seç")
                    Spacer(Modifier.height(10.dp))
                    Column {
                        dates.chunked(4).forEach { row ->
                            Row {
                                row.forEach { d ->
                                    Box(Modifier.padding(end = 8.dp, bottom = 8.dp)) {
                                        CategoryChip(label = d, icon = Icons.Filled.CalendarToday,
                                            active = date == d) {
                                            date = d; step = 1
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                1 -> {
                    // Loop 29 (direktiv 3.2c): admin məkanı — əvvəlcə ZONA:
                    // istifadəçi yalnız boş və açıq olan yerləri görür
                    if (zonesRequired) {
                        SectionTitle("Zona seç")
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Yalnız hazırda boş və açıq olan yerlər görünür — " +
                                "partnyor canlı idarə edir.",
                            style = T.meta,
                        )
                        Spacer(Modifier.height(10.dp))
                        if (openZones.isEmpty()) {
                            EmptyState(
                                icon = Icons.Filled.TableRestaurant,
                                text = "Hazırda bütün zonalar məşğuldur.\n" +
                                    "Başqa tarixə bax və ya bir azdan yenidən yoxla.",
                            )
                        } else {
                            Column {
                                openZones.chunked(2).forEach { row ->
                                    Row {
                                        row.forEach { z ->
                                            Box(Modifier.padding(end = 8.dp, bottom = 8.dp)) {
                                                CategoryChip(
                                                    label = "${z.name} (${z.capacity} nəfər)",
                                                    icon = Icons.Filled.TableRestaurant,
                                                    active = zoneId == z.id,
                                                ) { zoneId = z.id }
                                            }
                                        }
                                    }
                                }
                            }
                            // Loop 29 (direktiv 4.1/4.2): seçilən zonanın depozit şərti
                            selectedZone?.let { z ->
                                val d = z.deposit
                                if (d != null) {
                                    val dep = buildString {
                                        append("Depozit: ${d.amount} ₼ · saat ${d.fromHour}:00–${d.toHour}:00")
                                        if (d.weekendOnly) append(" · yalnız həftəsonu")
                                        if (d.note.isNotBlank()) append(" · ${d.note}")
                                    }
                                    Text(
                                        dep,
                                        style = T.metaSm.copy(color = Q.primaryText, fontWeight = FontWeight.W600),
                                    )
                                    Spacer(Modifier.height(8.dp))
                                } else {
                                    Text(
                                        "Depozit tələb olunmur.",
                                        style = T.metaSm.copy(color = Q.mutedFg),
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                    }
                    SectionTitle("Saat slotu seç")
                    Spacer(Modifier.height(10.dp))
                    if (slots.isEmpty()) {
                        // D-177 (ikinci dalğa): server slot siyahısı BOŞDURSA fallback
                        // saat siyahısı GÖSTƏRİLMİR (əvvəl uydurma 09:00-21:00
                        // toru çıxarırdı) — məkan partnyoru slotları
                        // daxil etməyib; istifadəçi başqa tarixə/axına baxır.
                        EmptyState(
                            icon = Icons.Filled.Schedule,
                            text = "Bu məkan üçün saat slotları hələ daxil edilməyib.\n" +
                                "Partnyor təsdiqi gözlənilir — bir azdan yenidən yoxla.",
                        )
                    } else {
                        Column {
                            slots.chunked(4).forEach { row ->
                                Row {
                                    row.forEach { s ->
                                        Box(Modifier.padding(end = 8.dp, bottom = 8.dp)) {
                                            CategoryChip(label = s, icon = Icons.Filled.Schedule,
                                                active = time == s) {
                                                time = s; step = 2
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    SectionLink(text = "← tarixə qayıt", onClick = { step = 0 })
                }
                2 -> {
                    SectionTitle("Nəfər sayı")
                    Spacer(Modifier.height(4.dp))
                    Text("Məkanın tutumuna görə (maks. 8 nəfər)", style = T.meta)
                    Spacer(Modifier.height(12.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        IconButton(onClick = { if (party > 1) party-- }) {
                            // U1.3 (UI-05): cd=null → adlandır; Check → Add ikonu
                            Icon(Icons.Filled.Remove, "Nəfəri azalt")
                        }
                        Text("$party nəfər", style = T.titleLg,
                            modifier = Modifier.width(76.dp), textAlign = TextAlign.Center)
                        IconButton(onClick = { if (party < 8) party++ }) {
                            Icon(Icons.Filled.Add, "Nəfəri artır")
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    Button(
                        onClick = { step = 3 },
                        modifier = Modifier.fillMaxWidth().height(52.dp),
                        shape = RoundedCornerShape(Q.rPill),
                        colors = ButtonDefaults.buttonColors(containerColor = Q.primary, contentColor = Q.primaryFg),
                    ) { Text("Davam et", style = T.button) }
                    Spacer(Modifier.height(12.dp))
                    SectionLink(text = "← saata qayıt", onClick = { step = 1 })
                }
                3 -> {
                    Text("Qeyd (istəyə bağlı)", style = T.label)
                    Spacer(Modifier.height(8.dp))
                    QoshulTextField(value = note,
                        onValueChange = { if (it.length <= 200) note = it },
                        maxLines = 2, hint = "Ad günü, pəncərə kənarı və s.")
                    Spacer(Modifier.height(6.dp))
                    SectionTitle("Kupon seç")
                    Spacer(Modifier.height(10.dp))
                    if (myCoupons.isEmpty()) {
                        Text(
                            "Bu məkan üçün aktiv kuponun yoxdur. " +
                                "„Endirimlər“ bölməsindən Qoşul Coin ilə ala bilərsən.",
                            style = T.subtitle,
                        )
                    } else {
                        CouponTile(null, "Kuponsuz rezerv", couponCode == null) { couponCode = null }
                        myCoupons.forEach { c ->
                            CouponTile(c.code, "${c.label} · ${c.code}", couponCode == c.code) {
                                couponCode = c.code
                            }
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    Button(
                        onClick = {
                            // D-061 "nə olar əgər": canConfirm (enabled) vizual
                            // qapadır; daxili müdafiə də — null olsa rezerv
                            // yaranmır, çökmür (əlçatımlıq xidmətləri üçün də).
                            val d = date
                            val t = time
                            if (d == null || t == null) return@Button
                            val r = engine.createReservation(
                                venue = venue, date = d, time = t, party = party,
                                note = note.trim(), couponCode = couponCode,
                                zoneId = zoneId, // Loop 29: admin zonası
                            )
                            if (r == null) {
                                onDismiss()
                            } else {
                                result = r; step = 4
                            }
                        },
                        enabled = canConfirm,
                        modifier = Modifier.fillMaxWidth().height(52.dp),
                        shape = RoundedCornerShape(Q.rPill),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Q.primary, contentColor = Q.primaryFg,
                            disabledContainerColor = Q.muted, disabledContentColor = Q.mutedFg),
                    ) { Text("Təsdiqlə", style = T.button) }
                    Spacer(Modifier.height(12.dp))
                    SectionLink(text = "← nəfər sayına qayıt", onClick = { step = 2 })
                }
                else -> {
                    // — nəticə: status + QR —
                    result?.let { r ->
                        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                            ResvStatusChip(status = r.status)
                            Spacer(Modifier.height(14.dp))
                            PopIn { QrCode(payload = r.qrCode) }
                            Spacer(Modifier.height(8.dp))
                            Text(r.qrCode, style = T.metaBold)
                        }
                        Spacer(Modifier.height(14.dp))
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .androidxResultCard()
                                .padding(12.dp)
                        ) {
                            FactRow("${r.venueName} · ${r.date}, ${r.time}")
                            FactRow("${r.party} nəfər" +
                                (r.couponCode?.let { " · kupon: $it" } ?: ""))
                            FactRow(
                                if (r.status == az.qoshul.app.core.model.ResvStatus.CONFIRMED)
                                    "Avtomatik təsdiqləndi — TƏSDİQLƏNDİ"
                                else "Partnyor təsdiqi gözlənilir — GÖZLƏYİR",
                            )
                            FactRow("Xatırlatmalar: 24 saat və 2 saat əvvəl bildiriş")
                            FactRow("Məkanda QR kodu göstər — partnyor skan edəndə +${XpRules.RESERVATION_XP} Qoşul Coin")
                        }
                        Spacer(Modifier.height(14.dp))
                        Button(
                            onClick = onDismiss,
                            modifier = Modifier.fillMaxWidth().height(52.dp),
                            shape = RoundedCornerShape(Q.rPill),
                            colors = ButtonDefaults.buttonColors(containerColor = Q.primary, contentColor = Q.primaryFg),
                        ) { Text("Hazırdır", style = T.button) }
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, style = T.bodyBold)
}

@Composable
private fun FactRow(text: String) {
    Row(Modifier.padding(vertical = 4.dp)) {
        Icon(Icons.Filled.Check, null, tint = Q.primaryText, modifier = Modifier.size(13.dp))
        Spacer(Modifier.width(8.dp))
        Text(text, style = T.bodySm)
    }
}

@Composable
private fun CouponTile(code: String?, label: String, active: Boolean, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp)
            .androidxCouponTile(active, onClick)
            .padding(horizontal = 12.dp, vertical = 12.dp),
    ) {
        Icon(
            if (active) Icons.Filled.CheckCircle else Icons.Filled.Percent, null,
            tint = if (active) Q.primaryText else Q.mutedFg, modifier = Modifier.size(16.dp),
        )
        Spacer(Modifier.width(10.dp))
        Text(label, style = T.bodyXs)
    }
}

private fun Modifier.androidxVenueShade(): Modifier = this.then(
    Modifier.background(
        androidx.compose.ui.graphics.Brush.verticalGradient(
            0.0f to Color.Transparent,
            0.6f to Color.Transparent,
            1.0f to Q.photoShade.copy(alpha = 0.6f),
        )
    )
)

private fun Modifier.androidxInfoCard(): Modifier = this.then(
    Modifier
        .glassCard(RoundedCornerShape(Q.rLg.dp))
        .androidxInfoBorder()
)

private fun Modifier.androidxInfoBorder(): Modifier = this.then(
    Modifier.border(1.dp, Q.border, RoundedCornerShape(Q.rLg.dp))
)

private fun Modifier.androidxReviewCard(): Modifier = this.then(
    Modifier
        .glassCard(RoundedCornerShape(Q.rLg.dp))
        .androidxReviewBorder()
)

private fun Modifier.androidxReviewBorder(): Modifier = this.then(
    Modifier.border(1.dp, Q.border, RoundedCornerShape(Q.rLg.dp))
)

private fun Modifier.androidxResultCard(): Modifier = this.then(
    Modifier
        .glassCard(RoundedCornerShape(Q.rLg.dp))
        .androidxResultBorder()
)

private fun Modifier.androidxResultBorder(): Modifier = this.then(
    Modifier.border(1.dp, Q.border, RoundedCornerShape(Q.rLg.dp))
)

private fun Modifier.androidxCouponTile(active: Boolean, onClick: () -> Unit): Modifier = this.then(
    Modifier
        .pressable(onClick = onClick)
        .background(if (active) Q.secondary else Q.card, RoundedCornerShape(Q.rMd.dp))
        .androidxCouponBorder(active)
)

private fun Modifier.androidxCouponBorder(active: Boolean): Modifier = this.then(
    Modifier.border(
        1.4.dp.takeIf { active } ?: 1.dp,
        if (active) Q.primaryText else Q.border,
        RoundedCornerShape(Q.rMd.dp),
    )
)


/**
 * D-205: qalereya şəkli — element YA Storage TAM URL (http, asinxron
 * VenueImage patterni) YA brend asset açarı (imagePaint). Boş/hər ikisi
 * yoxdursa kateqoriya ikonlu placeholder (çökməmə təmənası — D-203).
 */
@Composable
private fun VenueGalleryThumb(
    item: String,
    fallbackCategory: String,
    contentDescription: String,
    modifier: Modifier = Modifier,
) {
    val url = item.takeIf { it.startsWith("http") }
    if (url != null) {
        az.qoshul.app.core.ui.VenueImage(
            imageUrl = url,
            assetKey = "",
            category = fallbackCategory,
            contentDescription = contentDescription,
            modifier = modifier,
        )
    } else {
        androidx.compose.foundation.Image(
            painter = az.qoshul.app.core.ui.imagePaint(item),
            contentDescription = contentDescription,
            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
            modifier = modifier,
        )
    }
}


/** V2 (Addım 6): partnyor nişanı konturu — zümrüd kənar (1dp). */
private fun Modifier.androidxPartnerBorder(): Modifier = this.border(
    1.dp, az.qoshul.app.core.ui.V2Brand.emerald,
    androidx.compose.foundation.shape.RoundedCornerShape(Q.rPill),
)
