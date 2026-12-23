package az.qoshul.app.features.partners

import androidx.activity.compose.BackHandler
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Handshake
import androidx.compose.material.icons.filled.NorthEast
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material3.Button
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import az.qoshul.app.core.engine.VenueEngine
import az.qoshul.app.core.engine.XpEngine
import az.qoshul.app.core.model.SpendError
import az.qoshul.app.core.theme.Q
import az.qoshul.app.core.model.VenueXpAccount
import az.qoshul.app.core.motion.PopIn
import az.qoshul.app.core.motion.countUpAsState
import az.qoshul.app.core.motion.pressable
import az.qoshul.app.core.theme.Onest
import az.qoshul.app.core.theme.T
import az.qoshul.app.core.ui.CommunityBanner
import az.qoshul.app.core.ui.EmptyState
import az.qoshul.app.core.ui.NavState
import az.qoshul.app.core.ui.PushScreenScaffold
import az.qoshul.app.core.ui.SheetScaffold
import az.qoshul.app.core.ui.ViewHeading
import az.qoshul.app.core.ui.imagePaint
// Loop 21: yaxınlıq lenti (D-205 dəyəri — məkanlar əvvəlki yerinə qaytarıldı)
import az.qoshul.app.core.ui.Route
import az.qoshul.app.core.ui.SectionHeading
import az.qoshul.app.core.ui.VenueMiniCard
import az.qoshul.app.features.venues.VenueNearbyData
import az.qoshul.app.features.venues.fetchVenuesNearby
import az.qoshul.app.features.venues.formatDistanceKm
import az.qoshul.app.features.venues.venueDistanceM
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.filled.NearMe
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalContext
import az.qoshul.app.core.location.QoshulLocation
import az.qoshul.app.features.auth.QoshulTextField
import az.qoshul.app.features.events.CreateEventSheet

/**
 * Tərəfdaşlar — Flutter partners_screen.dart portu.
 *
 * D-131 (v0.44.0, direktiv 2026-11-11: „şəkildəki bölmədən biznes ilə
 * əlaqəli yerləri çıxart, yalnız ayarlarda biznes hesabına keçiləndə olsun“):
 * biznes CTA kartları (məkan qeydiyyatı təklifi + işçi/Endirim rejimi)
 * LƏĞV — istifadəçi axını yalnız tərəfdaş MƏKANLAR + „Görüş təşkil et“
 * (host üçün) buraxılır. Biznes tərəfi (işçi modu) ARTIQ yalnız
 * Ayarlar → „Şirkət hesabına keç“ dialoqundan açılır (SettingsScreen).
 * BusinessModeSheet (D-026 L.4: skan → balans → hesab → endirim →
 * receipt) burada qalır — public, ayarlardan çağırılır.
 */
@Composable
fun PartnersScreen(engine: VenueEngine, nav: NavState, onOpenCreateAtVenue: (az.qoshul.app.core.model.Partner) -> Unit) {
    // U2 (UI-43): donmuş remember → hər kompozisiyada yenidən hesablanır
    // (SERVER_ONLY-da partnyorlar gec yüklənəndə köhnə/null qalırdı).
    // Loop 17: getter hər çağırışda LIST KOPYASI qaytarır (toList) — bir
    // dəyişənə alınır, recomposition başına 3 kopya → 1.
    val partners = engine.partners
    val firstVenue = partners.firstOrNull()

    PushScreenScaffold(title = "Tərəfdaşlar", onBack = { nav.pop() }) { mod ->
        LazyColumn(
            modifier = mod.fillMaxSize(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(
                start = 20.dp, end = 20.dp, top = 21.dp, bottom = 24.dp
            ),
        ) {
            item {
                ViewHeading(title = "Sevdiyin məkanlar",
                    subtitle = "Görüşlərə ev sahibliyi edən tərəfdaşlarımız.")
            }
            // ═══ Loop 21: YAXINLIQDAKİ MƏKANLAR (üfüqi lent) ═══
            // D-205-in dəyəri QORUNUR (məsafə mütləq + toxunuş → profil),
            // amma ƏVVƏLKİ YERDƏ: məkanlar alt-nav tabı deyil, Tərəfdaşlar
            // ekranının başında (header ikonu → bura).
            item {
                SectionHeading(title = "Yaxınlıqdakı məkanlar", icon = Icons.Filled.NearMe)
            }
            item {
                NearbyVenuesRow(engine, nav)
            }
            // UI-7 (D-098): „görüş təşkil et və xp qazan“ 1-ci sıra (host
            // axını — istifadəçi tərəfi, biznes DEYİL); D-055: saxta „+150 XP“
            // iddiası əvəzinə real hərəkət — tədbir yaratma sheeti partnyor
            // məkanla açılır. D-131: biznes kartları (2-3-cü sıralar) silindi.
            if (firstVenue != null) {
                item {
                    CommunityBanner(
                        icon = Icons.Filled.Handshake,
                        title = "Görüş təşkil et — Qoşul Coin qazan",
                        subtitle = "Tərəfdaş məkanda tədbir yarat: qoşulma +10, check-in +40 Qoşul Coin.",
                        onClick = { onOpenCreateAtVenue(firstVenue) },
                        trailing = { Icon(Icons.Filled.NorthEast, null, tint = Q.primaryText, modifier = Modifier.height(20.dp)) },
                    )
                }
            }
            // D-061: server rejimində siyahı boş ola bilər — placeholder
            if (partners.isEmpty()) {
                item {
                    EmptyState(
                        icon = Icons.Filled.Storefront,
                        text = "Hazırda tərəfdaş məkan yoxdur. " +
                            "Bağlantı gələndə yenidən yoxla.",
                    )
                }
            } else {
                itemsIndexed(partners, key = { _, p -> p.id }) { _, p ->
                    PartnerCard(p, onCreate = { onOpenCreateAtVenue(p) })
                    Spacer(Modifier.height(20.dp))
                }
            }
        }
    }
}

/**
 * Loop 21: yaxınlıqdakı məkanların ÜFÜQİ LENTİ („Sənə uyğun insanlar“
 * patterni). Mənbə: venues_nearby RPC (0011, mövqeyə görü); server
 * boş/xətalı olsa → engine.partners + Haversine fallback (hər halda
 * lentdə məsafə VAR). Kart toxunuşu → məkan profili (D-205 qaydası).
 */
@Composable
private fun NearbyVenuesRow(engine: VenueEngine, nav: NavState) {
    val ctx = LocalContext.current

    // İstifadəçi mövqeyi (P0 filtrləri locateOnce-dadır: 20m-dən dəqiq)
    var myLat by rememberSaveable { mutableStateOf<Double?>(null) }
    var myLng by rememberSaveable { mutableStateOf<Double?>(null) }
    LaunchedEffect(Unit) {
        when (val r = QoshulLocation.locateOnce(ctx)) {
            is QoshulLocation.LocateResult.Found -> { myLat = r.lat; myLng = r.lng }
            else -> Unit // fallback: Haversine etiketi gizli qalır
        }
    }

    // Server lent — venues_nearby (xəta → partners fallback aşağıda)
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

    // Loop 17: kartlar yalnız (nearby, mövqe) dəyişəndə yenidən qurulur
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

    if (cards.isEmpty()) {
        Text(
            "Hazırda yaxınlıq məkanı yoxdur — bütün məkanlar aşağıda.",
            style = az.qoshul.app.core.theme.T.bodySm.copy(color = az.qoshul.app.core.theme.Q.mutedFg),
            modifier = Modifier.padding(vertical = 4.dp),
        )
    } else {
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 4.dp),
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

/**
 * D-205: public (yaxınlıq lenti yenidən istifadə edir).
 * - onClick != null → KART TOXUNUŞU məkan profilini açır (sahib direktivi:
 *   „toxunulduqda birbaşa həmin məkanın profili açılmalıdır").
 * - onCreate != null → „Burada tədbir yarat" düyməsi görünür (PartnersScreen).
 */
@Composable
fun PartnerCard(
    p: az.qoshul.app.core.model.Partner,
    onCreate: (() -> Unit)? = null,
    onClick: (() -> Unit)? = null,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .androidxPartnerCard()
            // D-205: kart toxunuşu → məkan profili (VenuesScreen)
            .then(
                if (onClick != null) {
                    Modifier.pressable(onClick = onClick)
                } else Modifier
            )
    ) {
        // D-177: server şəkli (imageUrl) VƏYA kateqoriya ikonlu placeholder
        az.qoshul.app.core.ui.VenueImage(
            imageUrl = p.imageUrl,
            assetKey = p.image,
            category = p.category,
            contentDescription = p.name,
            modifier = Modifier.fillMaxWidth().height(200.dp),
        )
        Column(Modifier.padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Storefront, null, tint = Q.primaryText, modifier = Modifier.size(11.dp))
                Spacer(Modifier.width(4.dp))
                Text(p.category, style = T.metaSm.copy(fontWeight = FontWeight.W700, color = Q.primaryText))
            }
            Spacer(Modifier.height(8.dp))
            Text(p.name, style = T.h2)
            Spacer(Modifier.height(8.dp))
            Text("${p.address}, ${p.city}", style = T.meta)
            // D-061: !! əvəzinə yerli dəyişən (nə olar əgər deal null-dırsa —
            // kart heç vaxt çökmür, endirim sətri sadəcə gizlənir)
            val deal = p.deal
            if (deal != null) {
                Spacer(Modifier.height(16.dp))
                Row(
                    Modifier
                        .fillMaxWidth()
                        .androidxDealBg()
                        .padding(10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(deal, style = T.bodySmW.copy(color = Q.primaryText))
                    Text(p.hours, style = T.bodySm.copy(color = Q.primaryText))
                }
            }
            // D-205: düymə yalnız onCreate verilibsə (VenuesScreen-də kart
            // toxunuşu profili açır — düymə lazım deyil)
            if (onCreate != null) {
                Spacer(Modifier.height(16.dp))
                Button(
                    onClick = onCreate,
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                    shape = RoundedCornerShape(Q.rPill),
                    colors = ButtonDefaults.buttonColors(containerColor = Q.primary, contentColor = Q.primaryFg),
                ) {
                    Icon(Icons.Filled.Add, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Burada tədbir yarat", style = T.button)
                }
            }
        }
    }
}

// ═══════════════════ Biznes rejimi (D-026 L.4) ═══════════════════

/**
 * İşçi tərəfi: obyekt seç → müştəri QR oxu → balans → hesab+XP →
 * canlı endirim önizləməsi → atomik düşüm → receipt.
 */
@Composable
fun BusinessModeSheet(venue: VenueEngine, xp: XpEngine, onDismiss: () -> Unit) {
    var step by remember { mutableIntStateOf(0) }
    // Loop 25 (benchmark review C-T7): hardcode "v5" server rejimində ölü
    // axın verirdi — XP hesabı olan İLK obyektlə başlayır
    var venueId by remember { mutableStateOf(
        venue.partners.firstOrNull { xp.venueXp[it.id] != null }?.id ?: ""
    ) }
    var scanFailed by remember { mutableStateOf(false) }
    var bill by remember { mutableStateOf("") }
    var xpSpend by remember { mutableStateOf("100") }
    val st by venue.state.collectAsStateWithLifecycle()
    val acct = venue.venueXpFor(venueId)

    // U1.2 (UI-16): GERİ bir addım geri; 1-ci addımda bağlanır
    // (əvvəl: back bütün sheet-i qapatırdı — audit UI-16).
    BackHandler {
        if (step == 0) onDismiss() else step--
    }

    SheetScaffold(onDismiss = onDismiss) {
        Column(Modifier.padding(horizontal = 20.dp)) {
            Text("Biznes rejimi — Coin endirimi", style = T.eventTitle)
            Spacer(Modifier.height(4.dp))
            Text("Müştərinin dinamik Coin kodunu oxu, hesabı yaz — endirim avtomatik hesablanır.",
                style = T.chipXs.copy(color = Q.mutedFg))
            Spacer(Modifier.height(16.dp))
            if (acct == null) {
                Text("Obyekt tapılmadı.", style = T.subtitle)
            } else when (step) {
                0 -> {
                    // — obyekt seç + skan —
                    Text("Obyekt", style = T.meta.copy(fontWeight = FontWeight.W700))
                    Spacer(Modifier.height(8.dp))
                    Column {
                        venue.partners.filter { venue.venueXpFor(it.id) != null }
                            .forEach { v ->
                                val sel = venueId == v.id
                                Text(
                                    v.name,
                                    style = T.bodySmBold.copy(fontWeight = if (sel) FontWeight.W700 else FontWeight.W400, color = if (sel) Q.primaryText else Q.foreground),
                                    modifier = Modifier
                                        .padding(end = 8.dp, bottom = 8.dp)
                                        .androidxVenueChip(sel) { venueId = v.id; scanFailed = false }
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                )
                            }
                    }
                    Spacer(Modifier.height(18.dp))
                    if (scanFailed) {
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .padding(bottom = 12.dp)
                                .androidxScanErrBg()
                                .padding(10.dp)
                        ) {
                            Row {
                                Icon(Icons.Filled.ErrorOutline, null, tint = Q.destructive, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    "Kod oxunmadı: müştərinin XP kartı bu obyekt üçün etibarlı " +
                                        "deyil və ya vaxtı bitib. Müştəri „Profil → XP kartım“ səhifəsindən " +
                                        "bu obyekt üçün yeni kod almalıdır (60 saniyəlik, tək istifadəlik).",
                                    style = T.chipXs.copy(color = Q.destructive),
                                )
                            }
                        }
                    }
                    Button(
                        onClick = {
                            if (venue.xpCardValidFor(venueId)) {
                                scanFailed = false; step = 1
                            } else scanFailed = true
                        },
                        modifier = Modifier.fillMaxWidth().height(52.dp),
                        shape = RoundedCornerShape(Q.rPill),
                        colors = ButtonDefaults.buttonColors(containerColor = Q.primary, contentColor = Q.primaryFg),
                    ) {
                        Icon(Icons.Filled.QrCodeScanner, null, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Müştəri Coin kodunu oxu", style = T.button)
                    }
                }
                1 -> {
                    // — balans —
                    PopIn {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .androidxBalanceBg()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                Modifier.size(36.dp).background(Q.primary, CircleShape),
                                contentAlignment = Alignment.Center,
                            ) { Icon(Icons.Filled.Person, null, tint = Q.primaryFg, modifier = Modifier.size(18.dp)) }
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text("${st.profileName}",
                                    style = T.h3)
                                Text("Kod təsdiqləndi · ${acct.venueName} bazası",
                                    style = T.chipXs.copy(color = Q.mutedFg))
                            }
                            val bal = countUpAsState(acct.balance)
                            Column(horizontalAlignment = Alignment.End) {
                                Text("$bal Qoşul Coin", style = T.titleLg.copy(color = Q.primaryText))
                                Text("balans", style = T.metaSm)
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "Məzənnə: ${acct.config.describe()} · Endirim hesabın maks " +
                            "${acct.config.maxDiscountPercent}%-i qədər ola bilər.",
                        style = T.chipXs.copy(color = Q.mutedFg),
                    )
                    Spacer(Modifier.height(14.dp))
                    Button(
                        onClick = { step = 2 },
                        modifier = Modifier.fillMaxWidth().height(52.dp),
                        shape = RoundedCornerShape(Q.rPill),
                        colors = ButtonDefaults.buttonColors(containerColor = Q.primary, contentColor = Q.primaryFg),
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ReceiptLong, null, modifier = Modifier.size(16.dp)) // U4-4: AutoMirrored
                        Spacer(Modifier.width(6.dp))
                        Text("Hesabı yaz", style = T.button)
                    }
                }
                2 -> {
                    // — hesab + XP → canlı önizləmə —
                    val billD = bill.replace(',', '.').toDoubleOrNull() ?: 0.0
                    val xpI = xpSpend.toIntOrNull() ?: 0
                    val p = venue.previewSpend(venueId, xpI, billD)
                    // A1 (M0): xətalar TYPED — "hesap" tipo-orfoqrafiyası
                    // səssiz udulurdu; indi hər yolun öz izahatı var.
                    val errText = when (p.error) {
                        SpendError.INSUFFICIENT_BALANCE -> "Balansda kifayət qədər Qoşul Coin yoxdur — " +
                            "yalnız hesabda olan qədər istifadə oluna bilər."
                        SpendError.BILL_BELOW_MIN -> "Hesab minimum ${acct.config.minBillAzn} ₼ olmalıdır (obyekt qaydası)."
                        SpendError.CAP_EXCEEDED -> "Endirim hesabın ${acct.config.maxDiscountPercent}%-i həddini aşır — " +
                            String.format(java.util.Locale.US, "%.2f", p.discount) + " ₼-dən çox ola bilməz. Daha az Coin yaz."
                        SpendError.INVALID_INPUT -> "Məbləğ və Coin düzgün daxil edilməyib."
                        SpendError.NO_ACCOUNT -> "Bu obyektin Coin hesabı tapılmadı."
                        SpendError.BAD_CONFIG -> "Bu obyektin Coin məzənnəsi düzgün qurulmayıb — obyektlə əlaqə saxlayın."
                        else -> ""
                    }
                    QoshulTextField(value = bill,
                        onValueChange = { bill = it },
                        hint = "48.00",
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Decimal,
                            imeAction = ImeAction.Next,
                        ))
                    Spacer(Modifier.height(4.dp))
                    Text("Hesab məbləği (₼)", style = T.label)
                    Spacer(Modifier.height(10.dp))
                    QoshulTextField(value = xpSpend, onValueChange = { xpSpend = it },
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Number,
                            imeAction = ImeAction.Done,
                        ))
                    Spacer(Modifier.height(4.dp))
                    Text("Xərclənəcək Coin", style = T.label)
                    Spacer(Modifier.height(14.dp))
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .androidxPreviewBg(p.ok)
                            .padding(12.dp)
                    ) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Endirim", style = T.bodySmBold)
                            Text(
                                if (p.ok) "− ${String.format(java.util.Locale.US, "%.2f", p.discount)} ₼" else "—",
                                style = T.personName.copy(fontWeight = FontWeight.W800, color = if (p.ok) Q.primaryText else Q.destructive),
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Müştəri ödəyir", style = T.bodySm.copy(color = Q.mutedFg))
                            Text(
                                if (p.ok) "${String.format(java.util.Locale.US, "%.2f", billD - p.discount)} ₼" else "—",
                                style = T.metaBold,
                            )
                        }
                        if (!p.ok && errText.isNotEmpty()) {
                            Spacer(Modifier.height(8.dp))
                            Text(errText, style = T.chipXs.copy(color = Q.destructive))
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    Row {
                        OutlinedButton(
                            onClick = { step = 1 },
                            modifier = Modifier.weight(1f).height(52.dp),
                            shape = RoundedCornerShape(Q.rPill),
                            colors = ButtonDefaults.outlinedButtonColors(containerColor = Q.card, contentColor = Q.foreground),
                            border = androidx.compose.foundation.BorderStroke(1.dp, Q.border),
                        ) { Text("Geri", style = T.button) }
                        Spacer(Modifier.width(10.dp))
                        Button(
                            onClick = {
                                val d = venue.spendVenueXp(venueId, xpI, billD)
                                if (d != null) {
                                    venue.markXpCardUsed()
                                    step = 3
                                }
                            },
                            enabled = p.ok,
                            modifier = Modifier.weight(2f).height(52.dp),
                            shape = RoundedCornerShape(Q.rPill),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Q.primary, contentColor = Q.primaryFg,
                                disabledContainerColor = Q.muted, disabledContentColor = Q.mutedFg),
                        ) {
                            Icon(Icons.Filled.Check, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Təsdiqlə və endirim ver", style = T.button)
                        }
                    }
                }
                else -> {
                    // — receipt —
                    // D-061: first() əvəzinə firstOrNull — ledger boş olsa
                    // (nə olar əgər) receipt ümumi mətnlə açılır, çökmür.
                    val last = acct.recentLedger.firstOrNull()
                    PopIn {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                            Box(Modifier.size(62.dp).background(Q.primary, CircleShape),
                                contentAlignment = Alignment.Center) {
                                Icon(Icons.Filled.CheckCircle, null,
                                    tint = Q.primaryFg, modifier = Modifier.size(34.dp))
                            }
                            Spacer(Modifier.height(14.dp))
                            Text("Endirim tətbiq olundu", style = T.personName)
                            Spacer(Modifier.height(6.dp))
                            Text(
                                if (last != null)
                                    "${acct.venueName} bazasından ${last.amount} Coin xərcləndi. " +
                                        "Hər iki tərəfə receipt göndərildi — əməliyyat ledger'də izlənilir."
                                else
                                    "${acct.venueName} bazasından Coin xərcləndi. " +
                                        "Hər iki tərəfə receipt göndərildi.",
                                style = T.chipXs.copy(color = Q.mutedFg), textAlign = TextAlign.Center,
                            )
                            Spacer(Modifier.height(16.dp))
                            if (last != null) {
                                ReceiptRow("İştirak edən Coin", "${last.amount} Qoşul Coin")
                                ReceiptRow("Qalıq balans", "${last.balanceAfter} Qoşul Coin")
                                ReceiptRow("Ledger qeydi", last.id)
                            }
                            Spacer(Modifier.height(16.dp))
                            Button(
                                onClick = onDismiss,
                                modifier = Modifier.fillMaxWidth().height(52.dp),
                                shape = RoundedCornerShape(Q.rPill),
                                colors = ButtonDefaults.buttonColors(containerColor = Q.primary, contentColor = Q.primaryFg),
                            ) { Text("Bitir", style = T.button) }
                        }
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun ReceiptRow(k: String, v: String) {
    Row(
        Modifier.fillMaxWidth().padding(bottom = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(k, style = T.bodySm.copy(color = Q.mutedFg))
        Text(v, style = T.bodySmBold)
    }
}

private fun Modifier.androidxPartnerCard(): Modifier = this.then(
    Modifier
        .background(Q.card, RoundedCornerShape(Q.rLg.dp))
        .androidxPartnerBorder()
)

private fun Modifier.androidxPartnerBorder(): Modifier = this.then(
    Modifier.border(1.dp, Q.border, RoundedCornerShape(Q.rLg.dp))
)

private fun Modifier.androidxDealBg(): Modifier = this.then(
    Modifier.background(Q.secondary, RoundedCornerShape(5.dp))
)

private fun Modifier.androidxVenueChip(sel: Boolean, onClick: () -> Unit): Modifier = this.then(
    Modifier
        .androidxChipClick(onClick)
        .background(if (sel) Q.secondary else Q.card, RoundedCornerShape(Q.rMd.dp))
        .androidxVenueChipBorder(sel)
)

private fun Modifier.androidxChipClick(onClick: () -> Unit): Modifier =
    this.then(Modifier.pressable(onClick = onClick))

private fun Modifier.androidxVenueChipBorder(sel: Boolean): Modifier = this.then(
    Modifier.border(
        1.4.dp.takeIf { sel } ?: 1.dp,
        if (sel) Q.primaryText else Q.border,
        RoundedCornerShape(Q.rMd.dp),
    )
)

private fun Modifier.androidxScanErrBg(): Modifier = this.then(
    Modifier
        .background(Q.destructive.copy(alpha = 0.08f), RoundedCornerShape(Q.rMd.dp))
        .androidxScanErrBorder()
)

private fun Modifier.androidxScanErrBorder(): Modifier = this.then(
    Modifier.border(1.dp, Q.destructive.copy(alpha = 0.4f), RoundedCornerShape(Q.rMd.dp))
)

private fun Modifier.androidxBalanceBg(): Modifier = this.then(
    Modifier
        .background(Q.secondary, RoundedCornerShape(Q.rLg.dp))
        .androidxBalanceBorder()
)

private fun Modifier.androidxBalanceBorder(): Modifier = this.then(
    Modifier.border(1.dp, Q.border, RoundedCornerShape(Q.rLg.dp))
)

private fun Modifier.androidxPreviewBg(ok: Boolean): Modifier = this.then(
    Modifier
        .background(
            if (ok) Q.secondary else Q.destructive.copy(alpha = 0.07f),
            RoundedCornerShape(Q.rMd.dp),
        )
        .androidxPreviewBorder(ok)
)

private fun Modifier.androidxPreviewBorder(ok: Boolean): Modifier = this.then(
    Modifier.border(
        1.dp,
        if (ok) Q.border else Q.destructive.copy(alpha = 0.4f),
        RoundedCornerShape(Q.rMd.dp),
    )
)
