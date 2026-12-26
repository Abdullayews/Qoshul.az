package az.qoshul.app.features.admin

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BusinessCenter
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ConfirmationNumber
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Percent
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.TableRestaurant
import androidx.compose.material.icons.filled.Toll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.draw.clip
import androidx.compose.runtime.rememberCoroutineScope
import androidx.core.net.toUri
import kotlinx.coroutines.launch
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import az.qoshul.app.core.engine.AdminEngine
import az.qoshul.app.core.engine.ProfileEngine
import az.qoshul.app.core.engine.VenueEngine
import az.qoshul.app.core.engine.XpEngine
import az.qoshul.app.core.model.ADMIN_VENUE_ID
import az.qoshul.app.core.model.AdminDeposit
import az.qoshul.app.core.model.AdminZoneStatus
import az.qoshul.app.core.model.AdminZoneType
import az.qoshul.app.core.model.ResvStatus
import az.qoshul.app.core.theme.Q
import az.qoshul.app.core.theme.T
import az.qoshul.app.core.ui.EmptyState
import az.qoshul.app.core.ui.NavState
import az.qoshul.app.core.ui.PushScreenScaffold
import az.qoshul.app.core.ui.QRDropDown

/**
 * ADMIN PANEL — Loop 29 (sahib direktivi 2.3 + 3 + 4 + 5):
 *
 * Giriş qapısı: hər girişdə müstəqil admin PIN tələb olunur (direktiv 2.3 —
 * şəxsi hesab açıq olsa da kənar şəxs panelə daxil ola bilmir). Paneldən
 * çıxanda avtomatik BLOKLANIR (DisposableEffect onDispose → adminLock).
 *
 * Tablar (kart/bölmə strukturu — direktiv 6.1):
 *  1. Rezervasiyalar (3.3): siyahı + status idarəsi + kənar rezerv (3.2b)
 *  2. Zonalar (3.1/3.2a/4.1/4.2): resurslar + Açıq/Bağlı/Məşğul + depozit
 *  3. Təkliflər (5.2): yarat/redaktə/aktiv-passiv (feed-də görünür)
 *  4. Kupon & Coin (5.3): kod yoxlama + istifadə statusu + iştirak
 *  5. Profil & Media (5.1): təsvir/saat/əlaqə + fotoqalereya
 *  6. Statistika (5.4): saylar, doluluq faizi, ləğv/gəlməmə, aktivlik
 *  7. Ayarlar (5.5): PIN dəyişmə, bildiriş səsləri, dəstək
 */
@Composable
fun AdminPanelScreen(profile: ProfileEngine, venue: VenueEngine, xp: XpEngine, admin: AdminEngine, nav: NavState) {
    val st by profile.state.collectAsStateWithLifecycle()

    // Direktiv 2.3: paneldən çıxanda kilid — növbəti giriş yenidən PIN tələb edir
    DisposableEffect(Unit) {
        onDispose { admin.adminLock() }
    }

    if (!st.adminUnlocked) {
        AdminPinGate(admin, venueName = st.adminApplication?.venueName ?: "Məkan")
        return
    }

    var tab by rememberSaveable { mutableIntStateOf(0) }
    // Loop 37 (direktiv 4.3): 8-ci tab — Status (məkanda baş verən
    // hadisələr barədə status paylaşımları).
    val tabs = listOf(
        "Rezervasiyalar", "Zonalar", "Təkliflər", "Kupon & Coin",
        "Profil & Media", "Statistika", "Ayarlar", "Status",
    )

    PushScreenScaffold(title = "Admin panel", onBack = { nav.pop() }) { mod ->
        Column(mod.fillMaxSize()) {
            // Tab zolağı — yatay sürüşən çiplər (7 bölmə, mobil ekranda rahat)
            Row(
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                tabs.forEachIndexed { i, label ->
                    val active = tab == i
                    Box(
                        Modifier
                            .clickable { tab = i }
                            .background(
                                if (active) Q.primary else Q.card,
                                RoundedCornerShape(Q.rPill),
                            )
                            .border(
                                1.dp, if (active) Q.primaryText else Q.border,
                                RoundedCornerShape(Q.rPill),
                            )
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                    ) {
                        Text(
                            label,
                            style = (if (active) T.chipActive else T.chip).copy(
                                fontWeight = if (active) FontWeight.W800 else FontWeight.W500,
                            ),
                        )
                    }
                }
            }
            when (tab) {
                0 -> ReservationsTab(admin)
                1 -> ZonesTab(admin)
                2 -> OffersTab(admin)
                3 -> CouponCoinTab(admin)
                4 -> ProfileMediaTab(admin)
                5 -> StatsTab(profile)
                6 -> SettingsTab(profile, venue, xp, admin, nav)
                else -> VenueStatusTab(admin)
            }
        }
    }
}

// ═══════════════════ 0. PIN QAPISI (direktiv 2.3) ═══════════════════

@Composable
private fun AdminPinGate(engine: AdminEngine, venueName: String) {
    var pin by rememberSaveable { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var wrongShake by remember { mutableIntStateOf(0) }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(48.dp))
        Icon(Icons.Filled.Lock, null, tint = Q.primaryText, modifier = Modifier.size(40.dp))
        Spacer(Modifier.height(14.dp))
        Text("Admin PIN", style = T.h1, textAlign = TextAlign.Center)
        Spacer(Modifier.height(6.dp))
        Text(
            "„$venueName“ idarəetmə paneli qorunur.\nŞəxsi hesabından AYRI admin PIN-i daxil et.",
            style = T.subtitle, textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(20.dp))
        OutlinedTextField(
            value = pin,
            onValueChange = {
                if (it.length <= 6) pin = it.filter(Char::isDigit)
                if (error != null) error = null
            },
            placeholder = { Text("PIN", style = T.input.copy(color = Q.mutedFg)) },
            singleLine = true,
            textStyle = T.input.copy(color = Q.foreground, textAlign = TextAlign.Center),
            shape = RoundedCornerShape(Q.rPill),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
            isError = error != null,
            modifier = Modifier.fillMaxWidth(),
        )
        error?.let {
            Spacer(Modifier.height(6.dp))
            Text(it, style = T.metaSm.copy(color = Q.destructive))
        }
        Spacer(Modifier.height(14.dp))
        Button(
            onClick = {
                // 6.2: anlaşılan xəbərdarlıq + cəhdləri sayma
                if (!engine.adminUnlock(pin)) {
                    wrongShake++
                    error = "PIN yanlışdır — yenidən daxil et."
                }
            },
            modifier = Modifier.fillMaxWidth().height(50.dp),
            shape = RoundedCornerShape(Q.rPill),
            colors = ButtonDefaults.buttonColors(
                containerColor = Q.primary, contentColor = Q.primaryFg,
            ),
        ) { Text("Paneli aç", style = T.button) }
        Spacer(Modifier.height(28.dp))
    }
}

// ═══════════ 1. REZERVASİYALAR (direktiv 3.3 + 3.2b) ═══════════

@Composable
private fun ReservationsTab(engine: AdminEngine) {
    val st by engine.state.collectAsStateWithLifecycle()
    var addOpen by remember { mutableStateOf(false) }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(
            start = 20.dp, end = 20.dp, bottom = 28.dp,
        ),
    ) {
        item {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "Gələn rezervasiyalar (${st.adminReservations.size})",
                    style = T.bodySmBold,
                )
                TextButton(onClick = { addOpen = true }) {
                    Icon(Icons.Filled.Add, null, modifier = Modifier.height(15.dp), tint = Q.primaryText)
                    Spacer(Modifier.width(4.dp))
                    Text("Kənar rezerv", style = T.button)
                }
            }
        }
        if (st.adminReservations.isEmpty()) {
            item {
                EmptyState(
                    icon = Icons.Filled.Schedule,
                    text = "Hələ rezervasiya yoxdur.\nTətbiqdən gələn və kənar (telefon, WhatsApp,\nyerində gələn) rezervlər burada görünür.",
                )
            }
        } else {
            itemsIndexed(st.adminReservations, key = { _, r -> r.id }) { _, r ->
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp)
                        .background(Q.card, RoundedCornerShape(Q.rLg.dp))
                        .padding(14.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(r.sourceIcon(), null, tint = Q.primaryText, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(8.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                r.customerName.ifBlank { "Tətbiq istifadəçisi" },
                                style = T.bodySm.copy(fontWeight = FontWeight.W700),
                            )
                            Text(
                                "${r.zoneName} · ${r.date} ${r.time} · ${r.party} nəfər",
                                style = T.metaSm.copy(color = Q.mutedFg),
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                r.status.label,
                                style = T.chipXs.copy(
                                    fontWeight = FontWeight.W800,
                                    color = when (r.status) {
                                        ResvStatus.CONFIRMED, ResvStatus.USED -> Q.primaryText
                                        ResvStatus.CANCELLED, ResvStatus.NO_SHOW, ResvStatus.REJECTED -> Q.destructive
                                        else -> Q.mutedFg
                                    },
                                ),
                            )
                            Text(r.source.label, style = T.metaSm.copy(color = Q.mutedFg))
                        }
                    }
                    if (r.deposit > 0) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "Depozit: ${r.deposit} ₼",
                            style = T.metaSm.copy(color = Q.primaryText, fontWeight = FontWeight.W600),
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    // 3.3: status idarəsi — təsdiq / ləğv / tamamlandı / gəlmədi
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SmallAction("Təsdiqlə", enabled = r.status == ResvStatus.PENDING) {
                            engine.adminSetResvStatus(r.id, ResvStatus.CONFIRMED)
                        }
                        SmallAction("Tamamlandı", enabled = r.status == ResvStatus.CONFIRMED) {
                            engine.adminSetResvStatus(r.id, ResvStatus.USED)
                        }
                        SmallAction("Gəlmədi", enabled = r.status != ResvStatus.CANCELLED) {
                            engine.adminSetResvStatus(r.id, ResvStatus.NO_SHOW)
                        }
                        SmallAction("Ləğv et", enabled = r.status == ResvStatus.PENDING || r.status == ResvStatus.CONFIRMED) {
                            engine.adminSetResvStatus(r.id, ResvStatus.CANCELLED)
                        }
                    }
                }
            }
        }
    }

    if (addOpen) {
        ExternalResvDialog(engine, onDismiss = { addOpen = false })
    }
}

/** 3.2b: platformadan kənar rezerv — zona dərhal MƏŞĞUL olur. */
@Composable
private fun ExternalResvDialog(engine: AdminEngine, onDismiss: () -> Unit) {
    val st by engine.state.collectAsStateWithLifecycle()
    val openZones = st.adminZones.filter { it.status != AdminZoneStatus.CLOSED }
    var zoneId by remember { mutableStateOf<String?>(null) }
    var name by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var date by remember { mutableStateOf("") }
    var time by remember { mutableStateOf("") }
    var party by remember { mutableStateOf("") }
    var source by remember { mutableStateOf(az.qoshul.app.core.model.AdminResvSource.PHONE) }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Kənar rezervasiya əlavə et") },
        text = {
            Column {
                Text(
                    "Telefon zəngi, WhatsApp və ya yerində gələn qonaq üçün — " +
                        "rezerv əlavə olunanda həmin zona dərhal MƏŞĞUL olur və tətbiqdə görünmür.",
                    style = T.meta.copy(color = Q.mutedFg),
                )
                Spacer(Modifier.height(10.dp))
                QPicker("Zona", openZones.map { "${it.name} (${it.capacity} nəfər)" }.ifEmpty { listOf("Zona yoxdur") }) {
                    zoneId = openZones.getOrNull(it)?.id
                }
                Spacer(Modifier.height(8.dp))
                MiniInput(name, { name = it }, "Müştəri adı")
                Spacer(Modifier.height(8.dp))
                MiniInput(phone, { phone = it }, "Telefon", KeyboardType.Phone)
                Spacer(Modifier.height(8.dp))
                MiniInput(date, { date = it }, "Tarix (məs. Bu gün / Noy 28)")
                Spacer(Modifier.height(8.dp))
                MiniInput(time, { time = it }, "Saat (məs. 19:00)")
                Spacer(Modifier.height(8.dp))
                MiniInput(party, { party = it }, "Nəfər sayı", KeyboardType.Number)
                Spacer(Modifier.height(8.dp))
                QRDropDown(
                    label = "Mənbə",
                    options = az.qoshul.app.core.model.AdminResvSource.entries.map { it.label },
                    selected = source.label,
                ) { picked ->
                    source = az.qoshul.app.core.model.AdminResvSource.entries.first { it.label == picked }
                }
                error?.let {
                    Spacer(Modifier.height(6.dp))
                    Text(it, style = T.metaSm.copy(color = Q.destructive))
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val z = zoneId
                val partyNum = party.toIntOrNull()
                val err = when {
                    z == null -> "Zona seç."
                    name.isBlank() -> "Müştəri adını yaz."
                    date.isBlank() || time.isBlank() -> "Tarix və saatı yaz."
                    partyNum == null || partyNum <= 0 -> "Nəfər sayını rəqəmlə yaz."
                    else -> null
                }
                if (err != null) {
                    error = err
                } else if (engine.adminAddExternalReservation(
                        z!!, name.trim(), phone.trim(), date.trim(), time.trim(),
                        partyNum!!, source,
                    ) != null
                ) {
                    onDismiss()
                } else {
                    error = "Bu zona bağlıdır — başqa zona seç."
                }
            }) { Text("Rezervi əlavə et", style = T.button) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Bağla", style = T.button) }
        },
    )
}

private fun az.qoshul.app.core.model.AdminReservation.sourceIcon() = when (source) {
    az.qoshul.app.core.model.AdminResvSource.APP -> Icons.Filled.ConfirmationNumber
    az.qoshul.app.core.model.AdminResvSource.PHONE -> Icons.Filled.Phone
    az.qoshul.app.core.model.AdminResvSource.WHATSAPP -> Icons.Filled.Schedule
    az.qoshul.app.core.model.AdminResvSource.WALKIN -> Icons.Filled.Storefront
}

// ═══════════ 2. ZONALAR (direktiv 3.1 + 3.2a + 4.1 + 4.2) ═══════════

@Composable
private fun ZonesTab(engine: AdminEngine) {
    val st by engine.state.collectAsStateWithLifecycle()
    var addOpen by remember { mutableStateOf(false) }
    var depositZone by remember { mutableStateOf<String?>(null) }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(
            start = 20.dp, end = 20.dp, bottom = 28.dp,
        ),
    ) {
        item {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Məkan zonaları (${st.adminZones.size})", style = T.bodySmBold)
                TextButton(onClick = { addOpen = true }) {
                    Icon(Icons.Filled.Add, null, modifier = Modifier.height(15.dp), tint = Q.primaryText)
                    Spacer(Modifier.width(4.dp))
                    Text("Zona əlavə et", style = T.button)
                }
            }
        }
        if (st.adminZones.isEmpty()) {
            item {
                EmptyState(
                    icon = Icons.Filled.TableRestaurant,
                    text = "Hələ zona yoxdur.\nKabinetləri, masaları, bar yerlərini ad,\ntutum və tip üzrə burada daxil et.",
                )
            }
        } else {
            itemsIndexed(st.adminZones, key = { _, z -> z.id }) { _, z ->
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp)
                        .background(Q.card, RoundedCornerShape(Q.rLg.dp))
                        .padding(14.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.TableRestaurant, null, tint = Q.primaryText, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(8.dp))
                        Column(Modifier.weight(1f)) {
                            Text(z.name, style = T.bodySm.copy(fontWeight = FontWeight.W700))
                            Text(
                                "${z.type.label} · ${z.capacity} nəfərlik",
                                style = T.metaSm.copy(color = Q.mutedFg),
                            )
                        }
                        // 4.1: depozit göstəricisi
                        Text(
                            z.deposit?.let { "${it.amount} ₼ depozit" } ?: "depozitsiz",
                            style = T.metaSm.copy(
                                color = if (z.deposit != null) Q.primaryText else Q.mutedFg,
                                fontWeight = if (z.deposit != null) FontWeight.W600 else FontWeight.W400,
                            ),
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    // 3.2a: status idarəsi — AÇIQ / MƏŞĞUL / BAĞLI
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AdminZoneStatus.entries.forEach { s ->
                            val active = z.status == s
                            Box(
                                Modifier
                                    .clickable { engine.adminSetZoneStatus(z.id, s) }
                                    .background(
                                        if (active) Q.primary else Q.card,
                                        RoundedCornerShape(Q.rPill),
                                    )
                                    .border(
                                        1.dp, if (active) Q.primaryText else Q.border,
                                        RoundedCornerShape(Q.rPill),
                                    )
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                            ) {
                                Text(
                                    s.label,
                                    style = T.chipXs.copy(
                                        fontWeight = FontWeight.W800,
                                        color = if (active) Q.primaryFg else Q.mutedFg,
                                    ),
                                )
                            }
                        }
                        Spacer(Modifier.weight(1f))
                        Icon(
                            Icons.Filled.Payments, "Depozit qaydası",
                            tint = if (z.deposit != null) Q.primaryText else Q.mutedFg,
                            modifier = Modifier
                                .size(22.dp)
                                .clickable { depositZone = z.id },
                        )
                        Icon(
                            Icons.Filled.Delete, "Zonanı sil",
                            tint = Q.mutedFg,
                            modifier = Modifier
                                .size(20.dp)
                                .clickable { engine.adminDeleteZone(z.id) },
                        )
                    }
                }
            }
            item {
                Spacer(Modifier.height(6.dp))
                Text(
                    "İstifadəçilər tətbiqdə yalnız AÇIQ zonaları görüb rezervasiya edə bilər. " +
                        "Platformadan kənar rezerv olduqda zonanı MƏŞĞUL et — həmin saat tətbiqdə satılmır.",
                    style = T.meta.copy(color = Q.mutedFg),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }

    if (addOpen) {
        ZoneAddDialog(engine, onDismiss = { addOpen = false })
    }
    depositZone?.let { zid ->
        DepositDialog(
            engine = engine,
            zone = st.adminZones.first { it.id == zid },
            onDismiss = { depositZone = null },
        )
    }
}

/** 3.1: zona qeydiyyatı — ad + tutum + tip. */
@Composable
private fun ZoneAddDialog(engine: AdminEngine, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf("") }
    var type by remember { mutableStateOf(AdminZoneType.ROOM) }
    var capacity by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Zona əlavə et") },
        text = {
            Column {
                Text(
                    "Kabinet/otaq, masa/stol, bar yeri və ya digər zonanı sistemə daxil et.",
                    style = T.meta.copy(color = Q.mutedFg),
                )
                Spacer(Modifier.height(10.dp))
                MiniInput(name, { name = it }, "Zonanın adı (məs. VIP kabinet 2)")
                Spacer(Modifier.height(8.dp))
                QRDropDown(
                    label = "Tip",
                    options = AdminZoneType.entries.map { it.label },
                    selected = type.label,
                ) { picked -> type = AdminZoneType.entries.first { it.label == picked } }
                Spacer(Modifier.height(8.dp))
                MiniInput(capacity, { capacity = it }, "Tutum (nəfər)", KeyboardType.Number)
                error?.let {
                    Spacer(Modifier.height(6.dp))
                    Text(it, style = T.metaSm.copy(color = Q.destructive))
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val cap = capacity.toIntOrNull()
                val err = when {
                    name.isBlank() -> "Zonanın adını yaz."
                    cap == null || cap <= 0 -> "Tutumu rəqəmlə yaz."
                    else -> null
                }
                if (err != null) {
                    error = err
                } else {
                    engine.adminAddZone(name.trim(), type, cap!!)
                    onDismiss()
                }
            }) { Text("Əlavə et", style = T.button) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Bağla", style = T.button) } },
    )
}

/** 4.1/4.2: zona üzrə depozit qaydası — məbləğ, saat aralığı, həftəsonu, qeyd. */
@Composable
private fun DepositDialog(engine: AdminEngine, zone: az.qoshul.app.core.model.AdminZone, onDismiss: () -> Unit) {
    var active by remember(zone.id) { mutableStateOf(zone.deposit != null) }
    var amount by remember(zone.id) { mutableStateOf(zone.deposit?.amount?.toString() ?: "") }
    var fromH by remember(zone.id) { mutableStateOf(zone.deposit?.fromHour?.toString() ?: "19") }
    var toH by remember(zone.id) { mutableStateOf(zone.deposit?.toHour?.toString() ?: "23") }
    var weekend by remember(zone.id) { mutableStateOf(zone.deposit?.weekendOnly ?: false) }
    var note by remember(zone.id) { mutableStateOf(zone.deposit?.note ?: "") }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Depozit — ${zone.name}") },
        text = {
            Column {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Məcburi depozit aktiv", style = T.bodySm)
                    Switch(
                        checked = active,
                        onCheckedChange = {
                            active = it
                            if (it && amount.isBlank()) amount = "20"
                        },
                    )
                }
                if (active) {
                    Spacer(Modifier.height(8.dp))
                    MiniInput(amount, { amount = it }, "Məbləğ (₼)", KeyboardType.Number)
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(Modifier.weight(1f)) {
                            MiniInput(fromH, { fromH = it }, "Saat-dan (məs. 19)", KeyboardType.Number)
                        }
                        Box(Modifier.weight(1f)) {
                            MiniInput(toH, { toH = it }, "Saat-a (məs. 23)", KeyboardType.Number)
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Yalnız həftəsonu/xüsusi günlər", style = T.meta)
                        Switch(checked = weekend, onCheckedChange = { weekend = it })
                    }
                    Spacer(Modifier.height(8.dp))
                    MiniInput(note, { note = it }, "Qısa şərt/qeyd (məs. VIP günləri)")
                }
                error?.let {
                    Spacer(Modifier.height(6.dp))
                    Text(it, style = T.metaSm.copy(color = Q.destructive))
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (!active) {
                    engine.adminSetZoneDeposit(zone.id, null)
                    onDismiss()
                } else {
                    val a = amount.toIntOrNull()
                    val f = fromH.toIntOrNull()
                    val t = toH.toIntOrNull()
                    val err = when {
                        a == null || a <= 0 -> "Məbləği rəqəmlə yaz."
                        f == null || t == null || f < 0 || t > 24 || f >= t -> "Saat aralığını yoxla (məs. 19 – 23)."
                        else -> null
                    }
                    if (err != null) {
                        error = err
                    } else {
                        engine.adminSetZoneDeposit(
                            zone.id,
                            AdminDeposit(a!!, f!!, t!!, weekend, note.trim()),
                        )
                        onDismiss()
                    }
                }
            }) { Text("Saxla", style = T.button) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Bağla", style = T.button) } },
    )
}

// ═══════════ 3. TƏKLİFLƏR (direktiv 5.2) ═══════════

@Composable
private fun OffersTab(engine: AdminEngine) {
    val st by engine.state.collectAsStateWithLifecycle()
    var edit by remember { mutableStateOf<String?>(null) }
    var addOpen by remember { mutableStateOf(false) }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(
            start = 20.dp, end = 20.dp, bottom = 28.dp,
        ),
    ) {
        item {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Təkliflər və kampaniyalar", style = T.bodySmBold)
                TextButton(onClick = { addOpen = true }) {
                    Icon(Icons.Filled.Add, null, modifier = Modifier.height(15.dp), tint = Q.primaryText)
                    Spacer(Modifier.width(4.dp))
                    Text("Təklif yarat", style = T.button)
                }
            }
        }
        item {
            Text(
                "Aktiv təkliflər əsas səhifədə „Partnyor endirimləri“ blokunda " +
                    "məkan kartının altında görünür.",
                style = T.meta.copy(color = Q.mutedFg),
            )
        }
        if (st.adminOffers.isEmpty()) {
            item {
                EmptyState(
                    icon = Icons.Filled.Percent,
                    text = "Hələ təklif yoxdur.\nEndirim və xüsusi təklifləri buradan yarat.",
                )
            }
        } else {
            itemsIndexed(st.adminOffers, key = { _, o -> o.id }) { _, o ->
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp)
                        .background(Q.card, RoundedCornerShape(Q.rLg.dp))
                        .padding(14.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Percent, null, tint = Q.primaryText, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(8.dp))
                        Column(Modifier.weight(1f)) {
                            Text(o.label, style = T.bodySm.copy(fontWeight = FontWeight.W700))
                            Text(
                                if (o.percent > 0) "−${o.percent}% endirim"
                                else "${o.xpPrice} Qoşul Coin",
                                style = T.metaSm.copy(color = Q.mutedFg),
                            )
                        }
                        // aktiv/passiv idarəsi
                        Text(
                            if (o.active) "AKTİV" else "PASSİV",
                            style = T.chipXs.copy(
                                fontWeight = FontWeight.W800,
                                color = if (o.active) Q.primaryText else Q.mutedFg,
                            ),
                        )
                        Spacer(Modifier.width(8.dp))
                        Switch(
                            checked = o.active,
                            onCheckedChange = { engine.adminSetOfferActive(o.id, it) },
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SmallAction("Redaktə", enabled = true) { edit = o.id }
                        SmallAction("Sil", enabled = true) { engine.adminDeleteOffer(o.id) }
                    }
                }
            }
        }
    }

    if (addOpen) {
        OfferDialog(engine, offerId = null, onDismiss = { addOpen = false })
    }
    edit?.let { oid ->
        OfferDialog(engine, offerId = oid, onDismiss = { edit = null })
    }
}

@Composable
private fun OfferDialog(engine: AdminEngine, offerId: String?, onDismiss: () -> Unit) {
    val st by engine.state.collectAsStateWithLifecycle()
    val existing = st.adminOffers.firstOrNull { it.id == offerId }
    var label by remember(offerId) { mutableStateOf(existing?.label ?: "") }
    var percent by remember(offerId) { mutableStateOf(existing?.percent?.toString() ?: "") }
    var xpPrice by remember(offerId) { mutableStateOf(existing?.xpPrice?.toString() ?: "") }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Təklif yarat" else "Təklifi redaktə et") },
        text = {
            Column {
                MiniInput(label, { label = it }, "Təklifin adı (məs. İş günü menyu)")
                Spacer(Modifier.height(8.dp))
                MiniInput(percent, { percent = it }, "Faiz endirimimi (məs. 15 — boşsa 0)", KeyboardType.Number)
                Spacer(Modifier.height(8.dp))
                MiniInput(xpPrice, { xpPrice = it }, "Coin qiyməti (məs. 200 — boşsa 0)", KeyboardType.Number)
                error?.let {
                    Spacer(Modifier.height(6.dp))
                    Text(it, style = T.metaSm.copy(color = Q.destructive))
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val p = percent.toIntOrNull() ?: 0
                val x = xpPrice.toIntOrNull() ?: 0
                val err = when {
                    label.isBlank() -> "Təklifin adını yaz."
                    p < 0 || p > 100 -> "Faiz 0–100 arasında olmalıdır."
                    p == 0 && x == 0 -> "Faiz və ya Coin qiymətindən birini yaz."
                    else -> null
                }
                if (err != null) {
                    error = err
                } else {
                    engine.adminUpsertOffer(offerId, label.trim(), p, x)
                    onDismiss()
                }
            }) { Text("Saxla", style = T.button) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Bağla", style = T.button) } },
    )
}

// ═══════════ 4. KUPON & COIN (direktiv 5.3) ═══════════

@Composable
private fun CouponCoinTab(engine: AdminEngine) {
    val st by engine.state.collectAsStateWithLifecycle()
    var code by remember { mutableStateOf("") }
    var coinCode by remember { mutableStateOf("") }
    var checked by remember { mutableStateOf<String?>(null) }
    var xpChecked by remember { mutableStateOf<String?>(null) }
    // məkanın kuponları + Coin balansı
    val venueCoupons = remember(st.version) { st.coupons.filter { it.venueId == ADMIN_VENUE_ID } }
    val venueAccount = remember(st.version) { st.venueXp[ADMIN_VENUE_ID] }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(
            start = 20.dp, end = 20.dp, bottom = 28.dp,
        ),
    ) {
        item {
            Text("Kupon yoxlama", style = T.bodySmBold)
            Spacer(Modifier.height(4.dp))
            Text(
                "Müştəri kupon kodunu təqdim edəndə burada yoxla — statusu gör və " +
                    "istifadəni qeyd et.",
                style = T.meta.copy(color = Q.mutedFg),
            )
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = code,
                    onValueChange = { code = it.uppercase().take(10) },
                    placeholder = { Text("KUPON KODU", style = T.input.copy(color = Q.mutedFg)) },
                    singleLine = true,
                    textStyle = T.input.copy(color = Q.foreground, fontWeight = FontWeight.W700),
                    shape = RoundedCornerShape(Q.rPill),
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                Button(
                    onClick = {
                        checked = code
                        xpChecked = null
                    },
                    shape = RoundedCornerShape(Q.rPill),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Q.primary, contentColor = Q.primaryFg,
                    ),
                ) { Text("Yoxla", style = T.button) }
            }
        }
        item {
            val c = checked?.let { engine.adminLookupCoupon(it) }
            if (checked != null) {
                Spacer(Modifier.height(10.dp))
                if (c == null) {
                    Text(
                        "„$checked“ kodu tapılmadı — kodu yenidən yoxla.",
                        style = T.metaSm.copy(color = Q.destructive),
                    )
                } else {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .background(Q.card, RoundedCornerShape(Q.rLg.dp))
                            .padding(14.dp),
                    ) {
                        Text(c.label, style = T.bodySm.copy(fontWeight = FontWeight.W800))
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "${c.venueName} · ${c.code}\n" +
                                "Status: ${c.statusLabel(engine.now())}",
                            style = T.meta.copy(color = Q.mutedFg),
                        )
                        Spacer(Modifier.height(8.dp))
                        if (!c.used && c.isActive(engine.now())) {
                            SmallAction("İstifadə olundu kimi qeyd et", enabled = true) {
                                engine.adminMarkCouponUsed(c.code)
                            }
                        } else {
                            Text(
                                "Bu kupon artıq istifadə olunub və ya vaxtı bitib.",
                                style = T.metaSm.copy(color = Q.mutedFg),
                            )
                        }
                    }
                }
            }
        }
        item {
            Spacer(Modifier.height(8.dp))
            Text("Coin (XP kart) yoxlama", style = T.bodySmBold)
            Spacer(Modifier.height(4.dp))
            Text(
                "Müştərinin XP kartında olan 6 rəqəmli kodu daxil et — 60 saniyə etibarlıdır.",
                style = T.meta.copy(color = Q.mutedFg),
            )
        }
        item {
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = coinCode,
                    onValueChange = { coinCode = it },
                    placeholder = { Text("COIN KODU", style = T.input.copy(color = Q.mutedFg)) },
                    singleLine = true,
                    textStyle = T.input.copy(color = Q.foreground, fontWeight = FontWeight.W700),
                    shape = RoundedCornerShape(Q.rPill),
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                Button(
                    onClick = {
                        xpChecked = coinCode
                        checked = null
                    },
                    shape = RoundedCornerShape(Q.rPill),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Q.primary, contentColor = Q.primaryFg,
                    ),
                ) { Text("Yoxla", style = T.button) }
            }
            xpChecked?.let { x ->
                Spacer(Modifier.height(6.dp))
                Text(
                    if (engine.adminVerifyXpCard(x)) "Coin kodu ETİBARLIDIR — kassada endirimi tətbiq et."
                    else "Kod etibarsızdır — vaxtı bitib və ya mövcud deyil.",
                    style = T.metaSm.copy(
                        color = if (engine.adminVerifyXpCard(x)) Q.primaryText else Q.destructive,
                        fontWeight = FontWeight.W600,
                    ),
                )
            }
        }
        // — məkanın öz kuponları (iştirak izləməsi) —
        item {
            Spacer(Modifier.height(14.dp))
            Text("Məkanın kuponları (${venueCoupons.size})", style = T.bodySmBold)
        }
        if (venueCoupons.isEmpty()) {
            item {
                EmptyState(
                    icon = Icons.Filled.ConfirmationNumber,
                    text = "Bu məkana aid kupon hələ yoxdur.\nİstifadəçilər Coin ilə kupon aldıqca burada görünür.",
                )
            }
        } else {
            itemsIndexed(venueCoupons, key = { _, c -> c.id }) { _, c ->
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp)
                        .background(Q.card, RoundedCornerShape(Q.rLg.dp))
                        .padding(14.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Toll, null, tint = Q.primaryText, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(c.label, style = T.bodySm.copy(fontWeight = FontWeight.W700), modifier = Modifier.weight(1f))
                        Text(
                            c.statusLabel(engine.now()),
                            style = T.chipXs.copy(
                                fontWeight = FontWeight.W800,
                                color = if (c.used) Q.mutedFg else Q.primaryText,
                            ),
                        )
                    }
                }
            }
        }
        item {
            Spacer(Modifier.height(14.dp))
            Text("Məkanın Coin hesabatı", style = T.bodySmBold)
            Spacer(Modifier.height(8.dp))
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(Q.card, RoundedCornerShape(Q.rLg.dp))
                    .padding(14.dp),
            ) {
                if (venueAccount == null) {
                    Text(
                        "Hələ Coin hərəkəti yoxdur — müştərilər tədbirlərə qoşulduqca qazanır.",
                        style = T.meta.copy(color = Q.mutedFg),
                    )
                } else {
                    Text(
                        "Endirim Coin balansı: ${venueAccount.balance}",
                        style = T.bodySm.copy(fontWeight = FontWeight.W800),
                    )
                    Spacer(Modifier.height(6.dp))
                    venueAccount.recentLedger.take(5).forEach { e ->
                        Text(
                            "• ${e.note} (${if (e.grant) "+" else "−"}${e.amount})",
                            style = T.metaSm.copy(color = Q.mutedFg),
                        )
                    }
                }
            }
        }
    }
}

// ═══════════ 5. PROFİL & MEDIA (direktiv 5.1) ═══════════

@Composable
private fun ProfileMediaTab(engine: AdminEngine) {
    val st by engine.state.collectAsStateWithLifecycle()
    val app = st.adminApplication ?: return
    var name by remember(app.id) { mutableStateOf(app.venueName) }
    var hours by remember(app.id) { mutableStateOf(app.hours) }
    var phone by remember(app.id) { mutableStateOf(app.phone) }
    var email by remember(app.id) { mutableStateOf(app.email) }
    var saved by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val photoUris = remember { mutableStateListOf<String>().also { it.addAll(app.photos) } }
    // Loop 37 (direktiv 4.3): məkan COVER şəkli — storage öz-qovluq RLS
    // (0006/0019) ilə eyni axın (covers/{uid}/…), URL məkan profilində.
    val ctx = LocalContext.current
    val uiScope = rememberCoroutineScope()
    var coverBusy by remember { mutableStateOf(false) }
    var coverError by remember { mutableStateOf<String?>(null) }
    val coverPicker = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        coverBusy = true
        coverError = null
        val resolver = ctx.contentResolver
        uiScope.launch {
            val res = runCatching {
                az.qoshul.app.core.backend.SupabaseBackend
                    .uploadUserPhoto("cover", uri, resolver)
            }.getOrNull() ?: Result.failure<String>(IllegalStateException())
            res.fold(
                onSuccess = { url ->
                    engine.adminSetVenueCover(url)
                    coverBusy = false
                },
                onFailure = { e ->
                    coverError = "Cover yüklənmədi: ${e.message ?: "şəbəkə xətası"}"
                    coverBusy = false
                },
            )
        }
    }

    val photoPicker = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia(),
    ) { uri -> if (uri != null && photoUris.size < 6) photoUris.add(uri.toString()) }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(
            start = 20.dp, end = 20.dp, bottom = 28.dp,
        ),
    ) {
        item {
            // ── Loop 37 (direktiv 4.3): COVER ŞƏKLİ — panel üzərindən yüklə —─
            Text("Cover şəkli", style = T.bodySmBold)
            Spacer(Modifier.height(4.dp))
            Text(
                "Məkan səhifəsinin üst zolağı — paneldən yüklə, dərhal görünür.",
                style = T.meta.copy(color = Q.mutedFg),
            )
            Spacer(Modifier.height(8.dp))
            if (app.coverUrl.isNotBlank()) {
                az.qoshul.app.core.ui.AvatarImage(
                    app.coverUrl, "Məkan cover şəkli",
                    Modifier
                        .fillMaxWidth()
                        .height(120.dp)
                        .clip(RoundedCornerShape(Q.rMd.dp)),
                )
            } else {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(120.dp)
                        .background(Q.secondary, RoundedCornerShape(Q.rMd.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Filled.Storefront, null,
                        tint = Q.primaryText, modifier = Modifier.size(28.dp),
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                onClick = {
                    coverPicker.launch(
                        androidx.activity.result.PickVisualMediaRequest(
                            androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly,
                        ),
                    )
                },
                enabled = !coverBusy,
                shape = RoundedCornerShape(Q.rPill),
            ) {
                if (coverBusy) {
                    androidx.compose.material3.CircularProgressIndicator(
                        modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                    Text("Yüklənir…", style = T.button)
                } else {
                    Text("Cover şəkli yüklə", style = T.button)
                }
            }
            coverError?.let {
                Spacer(Modifier.height(4.dp))
                Text(it, style = T.metaSm.copy(color = Q.destructive))
            }
            Spacer(Modifier.height(16.dp))
            // ── profil sahələri —─
            Text("Məkan profili", style = T.bodySmBold)
            Spacer(Modifier.height(4.dp))
            Text(
                "Bu məlumatlar tətbiqdə məkan səhifəsində görünür.",
                style = T.meta.copy(color = Q.mutedFg),
            )
            Spacer(Modifier.height(10.dp))
            MiniInput(name, { name = it; saved = false }, "Məkanın adı")
            Spacer(Modifier.height(8.dp))
            MiniInput(hours, { hours = it; saved = false }, "İş saatları (məs. 10:00 – 23:00)")
            Spacer(Modifier.height(8.dp))
            MiniInput(phone, { phone = it; saved = false }, "Əlaqə telefonu", KeyboardType.Phone)
            Spacer(Modifier.height(8.dp))
            MiniInput(email, { email = it; saved = false }, "Rəsmi e-poçt", KeyboardType.Email)
            error?.let {
                Spacer(Modifier.height(6.dp))
                Text(it, style = T.metaSm.copy(color = Q.destructive))
            }
            Spacer(Modifier.height(12.dp))
            Button(
                onClick = {
                    error = when {
                        name.isBlank() -> "Ad boş ola bilməz."
                        hours.isBlank() -> "İş saatlarını yaz."
                        email.isBlank() || !email.contains('@') -> "E-poçtu düzgün yaz."
                        else -> null
                    } ?: run {
                        engine.adminUpdateProfile(name.trim(), hours.trim(), phone.trim(), email.trim())
                        saved = true
                        null
                    }
                },
                modifier = Modifier.fillMaxWidth().height(46.dp),
                shape = RoundedCornerShape(Q.rPill),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Q.primary, contentColor = Q.primaryFg,
                ),
            ) { Text("Profili saxla", style = T.button) }
            if (saved) {
                Spacer(Modifier.height(6.dp))
                // 6.2: aydın təsdiq bildirişi (✓ simvolu YOX — subset fontda
                // qlifi yoxdur; CheckCircle ikonu ilə eyni vizual dil)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Filled.CheckCircle, "Yadda saxlanıldı",
                        tint = Q.primaryText, modifier = Modifier.size(14.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        "Profil yeniləndi — dəyişikliklər tətbiqdə görünür.",
                        style = T.metaSm.copy(color = Q.primaryText, fontWeight = FontWeight.W600),
                    )
                }
            }
        }
        item {
            Spacer(Modifier.height(16.dp))
            Text("Fotoqalereya (${photoUris.size}/6)", style = T.bodySmBold)
            Spacer(Modifier.height(8.dp))
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    Modifier
                        .size(84.dp)
                        .background(Q.secondary, RoundedCornerShape(12.dp))
                        .border(1.dp, Q.border, RoundedCornerShape(12.dp))
                        .clickable {
                            photoPicker.launch(
                                androidx.activity.result.PickVisualMediaRequest(
                                    androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly,
                                ),
                            )
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Filled.Image, null, tint = Q.primaryText, modifier = Modifier.size(22.dp))
                        Spacer(Modifier.height(4.dp))
                        Text("${photoUris.size}/6", style = T.metaSm)
                    }
                }
                photoUris.forEach { p ->
                    Box(
                        Modifier
                            .size(84.dp)
                            .background(Q.primary.copy(alpha = 0.12f), RoundedCornerShape(12.dp))
                            .border(1.dp, Q.border, RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Filled.Image, p, tint = Q.primaryText, modifier = Modifier.size(20.dp))
                        Icon(
                            Icons.Filled.Delete, "Şəkli sil",
                            tint = Q.destructive,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(4.dp)
                                .size(18.dp)
                                .clickable { photoUris.remove(p) },
                        )
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = { engine.adminSetPhotos(photoUris.toList()) },
                modifier = Modifier.fillMaxWidth().height(44.dp),
                shape = RoundedCornerShape(Q.rPill),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Q.primary, contentColor = Q.primaryFg,
                ),
            ) { Text("Qalereyanı saxla", style = T.button) }
        }
        item {
            Spacer(Modifier.height(14.dp))
            Text(
                "Məkan təsviri: ${app.category} · ${app.subcategory}\n" +
                    "Tutum: ${app.capacity} nəfər · ${app.sizeSqm} m²\n" +
                    "Xüsusiyyətlər: ${app.features.joinToString(", ").ifBlank { "—" }}",
                style = T.meta.copy(color = Q.mutedFg),
            )
        }
    }
}

// ═══════════ Loop 37 (direktiv 4.3): STATUS PAYLAŞIMLARI TABI ═══════════

/**
 * Loop 37 (direktiv 4.3/2 — „status paylaşımları“): məkan sahibi öz
 * məkanında baş verən hadisələr barədə auditoriyanla paylaşır („Bu
 * həftə sonu canlı musiqi!“, „Zal təmirə bağlıdır“). Yayımlar məkan
 * detallarında görünür (VenueDetailScreen).
 */
@Composable
private fun VenueStatusTab(engine: AdminEngine) {
    val st by engine.state.collectAsStateWithLifecycle()
    val app = st.adminApplication ?: return
    var statusText by rememberSaveable { mutableStateOf("") }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(
            start = 20.dp, end = 20.dp, bottom = 28.dp,
        ),
    ) {
        item {
            Text("Status paylaşımları", style = T.bodySmBold)
            Spacer(Modifier.height(4.dp))
            Text(
                "„${app.venueName}“ məkanında baş verən hadisələr barədə " +
                    "auditoriyanla paylaş — yayınlar məkan səhifəsində görünür.",
                style = T.meta.copy(color = Q.mutedFg),
            )
            Spacer(Modifier.height(10.dp))
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(Q.card, RoundedCornerShape(Q.rLg.dp))
                    .padding(12.dp),
            ) {
                androidx.compose.material3.OutlinedTextField(
                    value = statusText,
                    onValueChange = { if (it.length <= 500) statusText = it },
                    placeholder = {
                        Text(
                            "Nə paylaşırsan? (məs. Bu həftə sonu canlı musiqi!)",
                            style = T.input.copy(color = Q.mutedFg),
                        )
                    },
                    textStyle = T.input.copy(color = Q.foreground),
                    shape = RoundedCornerShape(Q.rMd.dp),
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = {
                        engine.businessPostStatus("VENUE", statusText)
                        statusText = ""
                    },
                    enabled = statusText.isNotBlank(),
                    shape = RoundedCornerShape(Q.rPill),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Q.primary, contentColor = Q.primaryFg),
                    modifier = Modifier.align(Alignment.End),
                ) { Text("Paylaş", style = T.button) }
            }
        }
        val posts = engine.businessStatusPosts("VENUE")
        if (posts.isEmpty()) {
            item {
                Spacer(Modifier.height(10.dp))
                Text(
                    "Hələ status paylaşımı yoxdur.",
                    style = T.metaSm.copy(color = Q.mutedFg),
                )
            }
        } else {
            itemsIndexed(posts, key = { _, p -> p.id }) { _, p ->
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp)
                        .background(Q.card, RoundedCornerShape(Q.rLg.dp))
                        .padding(14.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier
                                .size(26.dp)
                                .background(Q.secondary, androidx.compose.foundation.shape.CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                Icons.Filled.Storefront, null,
                                tint = Q.primaryText, modifier = Modifier.size(13.dp),
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Column(Modifier.weight(1f)) {
                            Text(p.author, style = T.metaSm.copy(fontWeight = FontWeight.W800))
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
                    Spacer(Modifier.height(8.dp))
                    Text(p.text, style = T.bodySm.copy(color = Q.foreground))
                }
            }
        }
    }
}

// ═══════════ 6. STATİSTİKA (direktiv 5.4) ═══════════

@Composable
private fun StatsTab(engine: ProfileEngine) {
    val st by engine.state.collectAsStateWithLifecycle()
    val resv = st.adminReservations
    val zones = st.adminZones
    val confirmed = resv.count { it.status == ResvStatus.CONFIRMED }
    val cancelled = resv.count { it.status == ResvStatus.CANCELLED }
    val noShow = resv.count { it.status == ResvStatus.NO_SHOW }
    val used = resv.count { it.status == ResvStatus.USED }
    val busy = zones.count { it.status == AdminZoneStatus.BUSY }
    val occupancy = if (zones.isEmpty()) 0 else busy * 100 / zones.size
    val withDeposit = zones.count { it.deposit != null }
    val activeOffers = st.adminOffers.count { it.active }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(
            start = 20.dp, end = 20.dp, bottom = 28.dp,
        ),
    ) {
        item {
            Text("Statistika və hesabatlar", style = T.bodySmBold)
            Spacer(Modifier.height(4.dp))
            Text("Dövr üzrə qısa icmal — bütün dəyişənlər canlı məlumatdan hesablanır.",
                style = T.meta.copy(color = Q.mutedFg))
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatCard("Ümumi rezervasiya", "${resv.size}", Modifier.weight(1f))
            }
        }
        item {
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatCard("Təsdiqlənib", "$confirmed", Modifier.weight(1f))
                StatCard("Tamamlanıb", "$used", Modifier.weight(1f))
            }
        }
        item {
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatCard("Ləğv edilib", "$cancelled", Modifier.weight(1f))
                StatCard("Gəlməmə", "$noShow", Modifier.weight(1f))
            }
        }
        item {
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatCard("Doluluq (indi)", "$occupancy%", Modifier.weight(1f))
                StatCard("Aktiv təklif", "$activeOffers", Modifier.weight(1f))
            }
        }
        item {
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatCard("Depozitli zona", "$withDeposit/${zones.size}", Modifier.weight(1f))
                StatCard("Kənar rezerv", "${resv.count { it.source != az.qoshul.app.core.model.AdminResvSource.APP }}", Modifier.weight(1f))
            }
        }
        item {
            Spacer(Modifier.height(14.dp))
            Text(
                "Doluluq faizi hazırda MƏŞĞUL statusundakı zonaların ümumi zonaların " +
                    "nisbətidir. Ləğv və gəlməmə göstəriciləri rezervasiya siyahısından " +
                    "avtomatik hesablanır.",
                style = T.meta.copy(color = Q.mutedFg),
            )
        }
    }
}

@Composable
private fun StatCard(title: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier
            .background(Q.card, RoundedCornerShape(Q.rLg.dp))
            .padding(14.dp),
    ) {
        Text(title, style = T.chipXs.copy(color = Q.mutedFg, fontWeight = FontWeight.W600))
        Spacer(Modifier.height(4.dp))
        Text(value, style = T.h1.copy(fontWeight = FontWeight.W800))
    }
}

// ═══════════ 7. AYARLAR (direktiv 5.5) ═══════════

@Composable
private fun SettingsTab(profile: ProfileEngine, venue: VenueEngine, xp: XpEngine, admin: AdminEngine, nav: NavState) {
    val ctx = LocalContext.current
    val st by profile.state.collectAsStateWithLifecycle()
    var pinChange by remember { mutableStateOf(false) }
    var sounds by rememberSaveable { mutableStateOf(true) }
    var workerOpen by remember { mutableStateOf(false) }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(
            start = 20.dp, end = 20.dp, bottom = 28.dp,
        ),
    ) {
        item {
            Text("Təhlükəsizlik və ayarlar", style = T.bodySmBold)
            Spacer(Modifier.height(12.dp))
            // PIN dəyişmə
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(Q.card, RoundedCornerShape(Q.rLg.dp))
                    .padding(14.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Lock, null, tint = Q.primaryText, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Admin PIN", Modifier.weight(1f), style = T.bodySm.copy(fontWeight = FontWeight.W700))
                    TextButton(onClick = { pinChange = true }) { Text("Dəyiş", style = T.button) }
                }
                Text(
                    "Müstəqil admin şifrəsi — şəxsi hesabından ayrı qorunur.",
                    style = T.metaSm.copy(color = Q.mutedFg),
                )
            }
        }
        item {
            Spacer(Modifier.height(10.dp))
            // Bildiriş səsləri
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(Q.card, RoundedCornerShape(Q.rLg.dp))
                    .padding(14.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Schedule, null, tint = Q.primaryText, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "Yeni rezervasiya bildirişi",
                        Modifier.weight(1f),
                        style = T.bodySm.copy(fontWeight = FontWeight.W700),
                    )
                    Switch(checked = sounds, onCheckedChange = { sounds = it })
                }
                Text(
                    if (sounds) "Bildiriş səsləri AÇIQ — yeni rezervlər dərhal xəbər verir."
                    else "Bildiriş səsləri BAĞLI.",
                    style = T.metaSm.copy(color = Q.mutedFg),
                )
            }
        }
        item {
            Spacer(Modifier.height(10.dp))
            // Dəstək
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(Q.card, RoundedCornerShape(Q.rLg.dp))
                    .padding(14.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Email, null, tint = Q.primaryText, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Dəstək ilə əlaqə", Modifier.weight(1f), style = T.bodySm.copy(fontWeight = FontWeight.W700))
                }
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = {
                        val _r1 = runCatching {
                            ctx.startActivity(
                                Intent(Intent.ACTION_SENDTO, "mailto:support@qoshul.az".toUri()).apply {
                                    putExtra(Intent.EXTRA_SUBJECT, "Admin panel dəstəyi — ${st.adminApplication?.venueName ?: ""}")
                                },
                            )
                        }
                    },
                    shape = RoundedCornerShape(Q.rPill),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Q.primary, contentColor = Q.primaryFg,
                    ),
                ) { Text("support@qoshul.az — yaz", style = T.button) }
            }
        }
        item {
            Spacer(Modifier.height(10.dp))
            // D-131: işçi rejimi (tərəfdaş işçiləri) — admin üçün də əlçatandır
            OutlinedButton(
                onClick = { workerOpen = true },
                modifier = Modifier.fillMaxWidth().height(46.dp),
                shape = RoundedCornerShape(Q.rPill),
                border = androidx.compose.foundation.BorderStroke(1.dp, Q.border),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = Q.card, contentColor = Q.foreground,
                ),
            ) {
                Icon(Icons.Filled.BusinessCenter, null, modifier = Modifier.height(16.dp), tint = Q.primaryText)
                Spacer(Modifier.width(8.dp))
                Text("Biznes (işçi) rejimi", style = T.button)
            }
        }
    }

    if (pinChange) {
        PinChangeDialog(admin, onDismiss = { pinChange = false })
    }
    if (workerOpen) {
        az.qoshul.app.features.partners.BusinessModeSheet(venue, xp, onDismiss = { workerOpen = false })
    }
}

@Composable
private fun PinChangeDialog(engine: AdminEngine, onDismiss: () -> Unit) {
    var old by remember { mutableStateOf("") }
    var new by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Admin PIN-i dəyiş") },
        text = {
            Column {
                MiniInput(old, { old = it.filter(Char::isDigit) }, "Köhnə PIN", KeyboardType.NumberPassword)
                Spacer(Modifier.height(8.dp))
                MiniInput(new, { new = it.filter(Char::isDigit) }, "Yeni PIN (4–6 rəqəm)", KeyboardType.NumberPassword)
                Spacer(Modifier.height(8.dp))
                MiniInput(confirm, { confirm = it.filter(Char::isDigit) }, "Yeni PIN (təkrar)", KeyboardType.NumberPassword)
                error?.let {
                    Spacer(Modifier.height(6.dp))
                    Text(it, style = T.metaSm.copy(color = Q.destructive))
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                error = when {
                    !engine.adminUnlock(old) -> "Köhnə PIN yanlışdır."
                    new.length < 4 -> "Yeni PIN ən azı 4 rəqəm olmalıdır."
                    new != confirm -> "Yeni PIN-lər üst-üstə düşmür."
                    else -> {
                        engine.setAdminPin(new); onDismiss(); null
                    }
                }
            }) { Text("Saxla", style = T.button) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Bağla", style = T.button) } },
    )
}

// ═══════════ köməkçi komponentlər ═══════════

/** Dialoq daxili yığcam mətn sahəsi. */
@Composable
private fun MiniInput(
    value: String,
    onValueChange: (String) -> Unit,
    hint: String,
    keyboard: KeyboardType = KeyboardType.Text,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        placeholder = { Text(hint, style = T.input.copy(color = Q.mutedFg)) },
        singleLine = true,
        textStyle = T.input.copy(color = Q.foreground),
        shape = RoundedCornerShape(Q.rPill),
        keyboardOptions = KeyboardOptions(keyboardType = keyboard),
        modifier = Modifier.fillMaxWidth(),
    )
}

/** Dialoq daxili keçid seçimi (məs. zonalar) — qısa açılan menyu. */
@Composable
private fun QPicker(label: String, options: List<String>, onPick: (Int) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    var pickedLabel by remember { mutableStateOf<String?>(null) }
    Column {
        Text(label, style = T.label)
        Spacer(Modifier.height(6.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .background(Q.card, RoundedCornerShape(Q.rPill))
                .clickable { expanded = true }
                .padding(horizontal = 14.dp, vertical = 12.dp),
        ) {
            Text(
                pickedLabel ?: "Seç…",
                style = T.input.copy(color = if (pickedLabel == null) Q.mutedFg else Q.foreground),
            )
            androidx.compose.material3.DropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false },
            ) {
                options.forEachIndexed { i, o ->
                    androidx.compose.material3.DropdownMenuItem(
                        text = { Text(o, style = T.bodySm) },
                        onClick = {
                            pickedLabel = o
                            expanded = false
                            onPick(i)
                        },
                    )
                }
            }
        }
    }
}

/** Dialoq daxili kiçik əməliyyat düyməsi. */
@Composable
private fun SmallAction(label: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .background(if (enabled) Q.secondary else Q.card, RoundedCornerShape(Q.rPill))
            .border(
                1.dp,
                if (enabled) Q.primaryText.copy(alpha = 0.45f) else Q.border,
                RoundedCornerShape(Q.rPill),
            )
            .clickable(enabled = enabled) { onClick() }
            .padding(horizontal = 10.dp, vertical = 4.dp),
    ) {
        Text(
            label,
            style = T.chipXs.copy(
                fontWeight = FontWeight.W700,
                color = if (enabled) Q.primaryText else Q.mutedFg,
            ),
        )
    }
}
