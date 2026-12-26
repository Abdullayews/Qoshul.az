package az.qoshul.app.features.tours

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
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Hiking
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import az.qoshul.app.core.engine.AdminEngine
import az.qoshul.app.core.engine.EventsEngine
import az.qoshul.app.core.engine.TourEngine
import az.qoshul.app.core.model.AdminApplyStatus
import az.qoshul.app.core.model.TourOperator
import az.qoshul.app.core.model.TourStageKind
import az.qoshul.app.core.model.Tour
import az.qoshul.app.core.theme.Q
import az.qoshul.app.core.theme.T
import az.qoshul.app.core.ui.FormFieldX
import az.qoshul.app.core.ui.MapLocationPicker
import az.qoshul.app.core.ui.NavState
import az.qoshul.app.core.ui.PushScreenScaffold
import az.qoshul.app.core.ui.QRDropDown
import az.qoshul.app.core.ui.QoshulLogo
import az.qoshul.app.core.ui.ViewHeading

/**
 * TUR ŞİRKƏTİ PANELİ — Loop 30 (sahib direktivi 3.3): partnyor məkan
 * paneli İLƏ EYNİ mərhələli təsdiq/aktivləşmə məntiqi:
 *  (1) qeydiyyat formu (şirkət adı, drop-down kateqoriya, xəritə konumu,
 *      həcm/parametrlər, əlaqə e-poçtu) → Qoşul komandasına göndəriş;
 *  (2) razılaşma + təsdiq kodu ilə aktivləşmə;
 *  (3) ayrı şifrə/PIN ilə qorunan panel — tur yaratma, daxili
 *      aktivliklərin (eventlərin) planlanması, qrup/tarix idarəetməsi,
 *      müraciət/əlaqə və performans izləmə.
 */
@Composable
fun TourCompanyPanelScreen(events: EventsEngine, tour: TourEngine, admin: AdminEngine, nav: NavState) {
    val st by events.state.collectAsStateWithLifecycle()
    val op = st.tourOperator
    var sentDialog by remember { mutableStateOf(false) }

    // Paneldən çıxan kimi kilid — növbəti giriş yenidən PIN tələb edir
    DisposableEffect(Unit) {
        onDispose { tour.tourLock() }
    }

    when {
        op == null -> OperatorApplyForm(tour, onSent = { sentDialog = true })
        op.status == AdminApplyStatus.PENDING -> OperatorStatusView(tour, op)
        st.tourPin.isEmpty() -> OperatorPinSetup(tour)
        !st.tourUnlocked -> OperatorPinGate(tour, op)
        else -> OperatorPanel(events, tour, admin, nav)
    }

    if (sentDialog) {
        AlertDialog(
            onDismissRequest = { sentDialog = false },
            title = { Text("Tur müraciəti göndərildi") },
            text = {
                Text(
                    "Müraciətin Qoşul komandasının rəsmi e-poçtuna yönləndirildi və " +
                        "„Təsdiq gözləyir“ statusuna düşdü.\n\nKomanda aylıq ödəniş və " +
                        "əməkdaşlıq şərtlərini razılaşdırıb təsdiq kodunu göndərəcək.",
                    style = T.subtitle.copy(lineHeight = 21.sp),
                )
            },
            confirmButton = {
                TextButton(onClick = { sentDialog = false }) { Text("Anlaşıldı", style = T.button) }
            },
        )
    }
}

// ─────────────────── 1. QEYDİYYAT FORMU (direktiv 3.3) ───────────────────

@Composable
private fun OperatorApplyForm(engine: TourEngine, onSent: () -> Unit) {
    val ctx = LocalContext.current
    var company by rememberSaveable { mutableStateOf("") }
    var phone by rememberSaveable { mutableStateOf("") }
    var email by rememberSaveable { mutableStateOf("") }
    var category by rememberSaveable { mutableStateOf("") }
    var subcategory by rememberSaveable { mutableStateOf("") }
    var address by rememberSaveable { mutableStateOf("") }
    var lat by rememberSaveable { mutableDoubleStateOf(40.4093) }
    var lng by rememberSaveable { mutableDoubleStateOf(49.8671) }
    var mapTouched by rememberSaveable { mutableStateOf(false) }
    var fleetSize by rememberSaveable { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    // Loop 37 (direktiv 4.2 — „kateqoriya və alt-kateqoriya seçimləri
    // genişləndirilsin“ — həm məkan, həm TUR qeydiyyatı): 6 → 11 baş
    // kateqoriya + hər birinin alt-kateqoriyaları.
    val categories = listOf(
        "Gəzinti turları", "Dağ turları", "Tarixi-kultural", "Şəhər turu",
        "Macəra / Ekstremal", "Gastro-tur", "Dəniz / Sahil turları",
        "Qış turları", "Şəfa / Sağlamlıq", "Foto-səfərlər", "Uşaq / Ailəvi turlar",
    )
    val subcategories = mapOf(
        "Gəzinti turları" to listOf("Bir günlük", "Çox günlük", "Təbiət gəzintisi"),
        "Dağ turları" to listOf("Talanlar", "Yürüş turları", "Kamp / Düşərgə"),
        "Tarixi-kultural" to listOf("Qala-qalalar", "Muzey səfərləri", "Yerli mədəniyyət"),
        "Şəhər turu" to listOf("Bakı turu", "Region şəhərləri", "Gecə turu"),
        "Macəra / Ekstremal" to listOf("Rafting", "Zip-line", "At sürmə", "Off-road"),
        "Gastro-tur" to listOf("Milli mətbəx", "Şərab / Taste", "Çay mərasimi"),
        "Dəniz / Sahil turları" to listOf("Xəzər sahil turu", "Ada turları", "Gəmi gəzintisi"),
        "Qış turları" to listOf("Şahdağ", "Şəki-Qəbələ qış", "Xizək / Snowboard"),
        "Şəfa / Sağlamlıq" to listOf("İstisu / Masajır", "Naftalan", "Termal kaynaklar"),
        "Foto-səfərlər" to listOf("Təbiət foto", "Şəhər foto", "Astrofoto"),
        "Uşaq / Ailəvi turlar" to listOf("Əyləncə parkları", "Zoo / Ekspozisiya", "Ailəvi düşərgə"),
    )

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp),
    ) {
        Spacer(Modifier.height(18.dp))
        ViewHeading(
            title = "Tur şirkəti qeydiyyatı",
            subtitle = "Turlarını Qoşul-da yayımla: mərhələlər (toplanış, marşrut, " +
                "düşərgə, aktivliklər) avtomatik tətbiqin vahid event cədvəlinə düşür — " +
                "istifadəçilər həm tura, həm ayrı-ayrı aktivliklərə qoşulur.",
            leading = { QoshulLogo(size = 34.dp) },
        )
        Spacer(Modifier.height(6.dp))

        FormFieldX(label = "Şirkətin adı") {
            QTextInput(company, { company = it }, "məs. Xəzər Travel")
        }
        FormFieldX(label = "Əlaqə telefonu", hint = "müraciətlər üçün — zəng və WhatsApp") {
            QTextInput(phone, { phone = it }, "+994 50 000 00 00", KeyboardType.Phone)
        }
        FormFieldX(label = "Rəsmi e-poçt ünvanı") {
            QTextInput(email, { email = it }, "info@tur.az", KeyboardType.Email)
        }
        FormFieldX(label = "Kateqoriya") {
            QRDropDown(
                label = "", options = categories, selected = category,
                allowEmpty = true, emptyLabel = "Kateqoriya seç",
            ) {
                category = it
                subcategory = ""
            }
        }
        // Loop 37 (direktiv 4.2): tur qeydiyyatında da ALT-KATEGORİYA.
        FormFieldX(label = "Alt-kateqoriya") {
            QRDropDown(
                label = "", options = subcategories[category] ?: emptyList(),
                selected = subcategory, allowEmpty = true, emptyLabel = "Alt-kateqoriya seç",
            ) { subcategory = it }
        }
        FormFieldX(
            label = "Xəritədə ofis / başlanğıc nöqtəsi",
            hint = "Xəritəyə toxun — istifadəçilər turların başlanğıc nöqtəsini elə orada görəcək.",
        ) {
            MapLocationPicker(lat = lat, lng = lng, onPick = { la, ln -> lat = la; lng = ln; mapTouched = true })
        }
        FormFieldX(label = "Ünvan təsdiqi") {
            QTextInput(address, { address = it }, "məs. Bakı, İçərişəhər, Qız Qalası yanı")
        }
        FormFieldX(label = "Parkın həcmi / nəqliyyat sayı", hint = "məs. 3 minibus və ya 2 avtobus") {
            QTextInput(fleetSize, { fleetSize = it }, "3 minibus")
        }

        error?.let {
            Spacer(Modifier.height(8.dp))
            Text(it, style = T.metaSm.copy(color = Q.destructive), modifier = Modifier.fillMaxWidth())
        }
        Spacer(Modifier.height(10.dp))
        Button(
            onClick = {
                error = when {
                    company.isBlank() -> "Şirkətin adını yaz."
                    phone.isBlank() -> "Əlaqə telefonunu yaz."
                    email.isBlank() || !email.contains('@') -> "Rəsmi e-poçtu düzgün yaz."
                    category.isBlank() -> "Kateqoriya seç."
                    address.isBlank() || !mapTouched -> "Xəritədə konumu seç və ünvanı təsdiq et."
                    else -> null
                } ?: run {
                    engine.submitTourOperatorApplication(
                        TourOperator(
                            id = "tour-op-1",
                            companyName = company.trim(), phone = phone.trim(), email = email.trim(),
                            category = category, lat = lat, lng = lng, address = address.trim(),
                            submittedAt = engine.now(),
                            // Loop 37 (4.2/4.3): alt-kateqoriya + park həcmi
                            subcategory = subcategory,
                            fleetSize = fleetSize.trim(),
                        ),
                    )
                    // 3.3: məlumatlar Qoşul komandasına göndərilir (e-poçt intenti)
                    val _r1 = runCatching {
                        val body = "Tur şirkəti: ${company.trim()}\nTelefon: ${phone.trim()}\n" +
                            "E-poçt: ${email.trim()}\nKateqoriya: $category" +
                            (if (subcategory.isNotBlank()) " / $subcategory" else "") + "\n" +
                            "Ünvan: ${address.trim()}\n" +
                            "Konum: ${"%.5f".format(lat)}, ${"%.5f".format(lng)}\n" +
                            "Həcm: ${fleetSize.trim()}"
                        ctx.startActivity(
                            Intent(Intent.ACTION_SENDTO, "mailto:turs@qoshul.az".toUri()).apply {
                                putExtra(Intent.EXTRA_SUBJECT, "Tur şirkəti müraciəti — ${company.trim()}")
                                putExtra(Intent.EXTRA_TEXT, body)
                            },
                        )
                    }
                    onSent()
                    null
                }
            },
            modifier = Modifier.fillMaxWidth().height(50.dp),
            shape = RoundedCornerShape(Q.rPill),
            colors = ButtonDefaults.buttonColors(containerColor = Q.primary, contentColor = Q.primaryFg),
        ) {
            Icon(Icons.Filled.Email, null, modifier = Modifier.height(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Göndər — müraciəti tamamla", style = T.button)
        }
        Spacer(Modifier.height(10.dp))
        Text(
            "Müraciət „Təsdiq gözləyir“ statusuna düşür; şərtlər razılaşdırılandan " +
                "sonra təsdiq kodu e-poçtla göndərilir.",
            style = T.meta.copy(color = Q.mutedFg), textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(28.dp))
    }
}

// ─────────────── 2. STATUS + TƏSDİQ KODU (eyni mərhələ) ───────────────

@Composable
private fun OperatorStatusView(engine: TourEngine, op: TourOperator) {
    var code by rememberSaveable { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp),
    ) {
        Spacer(Modifier.height(18.dp))
        ViewHeading(
            title = "Tur müraciətinin statusu",
            subtitle = "„${op.companyName}“ — komanda e-poçtla əlaqə saxlayıb şərtləri razılaşdıracaq.",
            leading = { QoshulLogo(size = 34.dp) },
        )
        Spacer(Modifier.height(16.dp))
        Column(
            Modifier
                .fillMaxWidth()
                .background(Q.card, RoundedCornerShape(Q.rLg.dp))
                .padding(16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Schedule, null, tint = Q.primaryText, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(10.dp))
                Text(
                    op.status.label,
                    style = T.bodySm.copy(fontWeight = FontWeight.W800, color = Q.primaryText),
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                "Müraciət Qoşul komandasına göndərilib. Razılaşmadan sonra şirkətin rəsmi " +
                    "e-poçtuna 6 rəqəmli təsdiq kodu gələcək — kodu daxil et, tur paneli açılır.",
                style = T.meta.copy(color = Q.mutedFg),
            )
            Spacer(Modifier.height(6.dp))
            Text(
                "${op.category} · ${op.address}",
                style = T.metaSm.copy(color = Q.mutedFg),
            )
        }
        Spacer(Modifier.height(16.dp))
        FormFieldX(label = "Təsdiq kodu", hint = "Kod e-poçtla göndərilib (6 rəqəm).") {
            QTextInput(
                code,
                { if (it.length <= 6) code = it.filter(Char::isDigit) },
                "000000", KeyboardType.NumberPassword,
            )
        }
        Text(
            "(Sınaq kodu: ${op.verifyCode})",
            style = T.metaSm.copy(color = Q.mutedFg),
            modifier = Modifier.padding(top = 4.dp),
        )
        error?.let {
            Spacer(Modifier.height(6.dp))
            Text(it, style = T.metaSm.copy(color = Q.destructive))
        }
        Spacer(Modifier.height(12.dp))
        Button(
            onClick = {
                if (code.length != 6) {
                    error = "Kod 6 rəqəmdən ibarət olmalıdır."
                } else if (!engine.tourOperatorVerifyCode(code)) {
                    error = "Kod yanlışdır — e-poçtla göndərilən kodu daxil et."
                } else {
                    error = null
                }
            },
            modifier = Modifier.fillMaxWidth().height(50.dp),
            shape = RoundedCornerShape(Q.rPill),
            colors = ButtonDefaults.buttonColors(containerColor = Q.primary, contentColor = Q.primaryFg),
        ) {
            Text("Kodu təsdiqlə — paneli aç", style = T.button)
        }
        Spacer(Modifier.height(28.dp))
    }
}

// ─────────────────── 3. PIN QURULUŞU + QAPISI (2.3 pariteti) ───────────────────

@Composable
private fun OperatorPinSetup(engine: TourEngine) {
    var pin by rememberSaveable { mutableStateOf("") }
    var confirm by rememberSaveable { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(24.dp))
        QoshulLogo(size = 52.dp)
        Spacer(Modifier.height(12.dp))
        Text("Tur paneli açıldı!", style = T.h1, textAlign = TextAlign.Center)
        Spacer(Modifier.height(6.dp))
        Text(
            "İlk addım: müstəqil tur PIN-i təyin et. Bu PIN şəxsi hesabından AYRIDIR — " +
                "kənar şəxs bu PIN olmadan tur panelinə daxil ola bilməz.",
            style = T.subtitle, textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(18.dp))
        FormFieldX(label = "Yeni tur PIN-i (4–6 rəqəm)") {
            QTextInput(pin, { if (it.length <= 6) pin = it.filter(Char::isDigit) }, "••••", KeyboardType.NumberPassword)
        }
        FormFieldX(label = "PIN-i təkrar yaz") {
            QTextInput(confirm, { if (it.length <= 6) confirm = it.filter(Char::isDigit) }, "••••", KeyboardType.NumberPassword)
        }
        error?.let {
            Spacer(Modifier.height(6.dp))
            Text(it, style = T.metaSm.copy(color = Q.destructive))
        }
        Spacer(Modifier.height(14.dp))
        Button(
            onClick = {
                error = when {
                    pin.length < 4 -> "PIN ən azı 4 rəqəmdən ibarət olmalıdır."
                    pin != confirm -> "PIN-lər üst-üstə düşmür — yenidən yaz."
                    else -> { engine.setTourPin(pin); null }
                }
            },
            modifier = Modifier.fillMaxWidth().height(50.dp),
            shape = RoundedCornerShape(Q.rPill),
            colors = ButtonDefaults.buttonColors(containerColor = Q.primary, contentColor = Q.primaryFg),
        ) { Text("PIN-i saxla və panelə keç", style = T.button) }
        Spacer(Modifier.height(28.dp))
    }
}

@Composable
private fun OperatorPinGate(engine: TourEngine, op: TourOperator) {
    var pin by rememberSaveable { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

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
        Text("Tur PIN-i", style = T.h1, textAlign = TextAlign.Center)
        Spacer(Modifier.height(6.dp))
        Text(
            "„${op.companyName}“ tur paneli qorunur.\nŞəxsi hesabından AYRI tur PIN-i daxil et.",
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
                if (!engine.tourUnlock(pin)) {
                    error = "PIN yanlışdır — yenidən daxil et."
                }
            },
            modifier = Modifier.fillMaxWidth().height(50.dp),
            shape = RoundedCornerShape(Q.rPill),
            colors = ButtonDefaults.buttonColors(containerColor = Q.primary, contentColor = Q.primaryFg),
        ) { Text("Paneli aç", style = T.button) }
        Spacer(Modifier.height(28.dp))
    }
}

// ─────────────────── 4. PANEL — 4 TAB (direktiv 3.3) ───────────────────

@Composable
private fun OperatorPanel(events: EventsEngine, tour: TourEngine, admin: AdminEngine, nav: NavState) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    // Loop 37 (direktiv 4.3): 5-ci tab — Profil & Status (cover redaktəsi +
    // status paylaşımları — „məkanlarında/turlarında baş verən hadisələr“).
    val tabs = listOf("Turlarım", "Tur yarat", "Müraciətlər", "Statistika", "Profil & Status")

    PushScreenScaffold(title = "Tur şirkəti paneli", onBack = { nav.pop() }) { mod ->
        Column(mod.fillMaxSize()) {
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
                            .background(if (active) Q.primary else Q.card, RoundedCornerShape(Q.rPill))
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
                0 -> ToursTab(tour)
                1 -> CreateTourTab(tour)
                2 -> ApplicationsTab(events)
                3 -> TourStatsTab(events)
                else -> OperatorProfileTab(tour, admin)
            }
        }
    }
}

/** Tab 1: Turlarım — siyahı + mərhələ idarəsi + ləğv/sil. */
@Composable
private fun ToursTab(engine: TourEngine) {
    val st by engine.state.collectAsStateWithLifecycle()
    var stageTour by remember { mutableStateOf<String?>(null) }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 20.dp, end = 20.dp, bottom = 28.dp),
    ) {
        item {
            Text("Turlarım (${st.tours.size})", style = T.bodySmBold)
            Spacer(Modifier.height(4.dp))
            Text(
                "Hər mərhələ (toplanış, marşrut, fasilə, düşərgə, aktivlik) tətbiqin " +
                    "vahid event cədvəlinə düşür — istifadəçilər ayrıca da qoşula bilir.",
                style = T.meta.copy(color = Q.mutedFg),
            )
        }
        if (st.tours.isEmpty()) {
            item {
                Spacer(Modifier.height(12.dp))
                Text(
                    "Hələ tur yoxdur. „Tur yarat“ tabından ilk turunu yayımla.",
                    style = T.meta.copy(color = Q.mutedFg),
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Q.card, RoundedCornerShape(Q.rLg.dp))
                        .padding(16.dp),
                )
            }
        } else {
            itemsIndexed(st.tours, key = { _, t -> t.id }) { _, t ->
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp)
                        .background(Q.card, RoundedCornerShape(Q.rLg.dp))
                        .padding(14.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Hiking, null, tint = Q.primaryText, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(8.dp))
                        Column(Modifier.weight(1f)) {
                            Text(t.title, style = T.bodySm.copy(fontWeight = FontWeight.W700))
                            Text(
                                "${t.startDate} · ${t.startPoint} · ${t.stages.size} mərhələ",
                                style = T.metaSm.copy(color = Q.mutedFg),
                            )
                        }
                        // 2.2b: DOLUDUR / yer bitib avtomatik etiketi
                        Text(
                            when {
                                t.cancelled -> "LƏĞV EDİLİB"
                                t.isFull -> "DOLUDUR"
                                else -> "${t.spotsLeft} yer qalıb"
                            },
                            style = T.metaSm.copy(
                                fontWeight = FontWeight.W800,
                                color = when {
                                    t.cancelled -> Q.destructive
                                    t.isFull -> Q.primaryText
                                    else -> Q.mutedFg
                                },
                            ),
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "${t.participants}/${t.capacity} iştirakçı" +
                            (if (t.priceAzn > 0) " · ${t.priceAzn} ₼" else " · ödənişsiz") +
                            (if (t.depositAzn > 0) " · depozit ${t.depositAzn} ₼" else ""),
                        style = T.metaSm.copy(color = Q.mutedFg),
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SmallAction("Mərhələ əlavə et") { stageTour = t.id }
                        SmallAction("Ləğv et", enabled = !t.cancelled) { engine.tourCancel(t.id) }
                        SmallAction("Sil") { engine.tourDelete(t.id) }
                    }
                    // mərhələlərin qısa siyahısı
                    if (t.stages.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        t.stages.forEach { s ->
                            Text(
                                "• ${s.kind.label}: ${s.title} — ${s.date} ${s.time}, ${s.location}",
                                style = T.metaSm.copy(color = Q.mutedFg),
                            )
                        }
                    }
                }
            }
        }
    }

    stageTour?.let { tid ->
        StageDialog(
            engine,
            tour = st.tours.first { it.id == tid },
            onDismiss = { stageTour = null },
        )
    }
}

/** Tab 2: Tur yarat — tam forma (qiymət, depozit, tutum, başlanğıc, əlaqə). */
/** Loop 37 (direktiv 6.2): nəqliyyat seçimləri — „Piyada“ seçilibsə nəqliyyat
 *  parametrləri tura yazılmır. */
private val busTypeOptions = listOf(
    "Piyada / nəqliyyatsız", "Avtobus (45+)", "Midibüs (25-35)",
    "Minibus (10-15)", "Van (6-8)", "Avtomobil (4-5)",
)

@Composable
private fun CreateTourTab(engine: TourEngine) {
    val st by engine.state.collectAsStateWithLifecycle()
    var title by rememberSaveable { mutableStateOf("") }
    var category by rememberSaveable { mutableStateOf("Gəzinti turları") }
    var description by rememberSaveable { mutableStateOf("") }
    var price by rememberSaveable { mutableStateOf("") }
    var deposit by rememberSaveable { mutableStateOf("") }
    var capacity by rememberSaveable { mutableStateOf("") }
    var daysFromNow by rememberSaveable { mutableStateOf("7") }
    var time by rememberSaveable { mutableStateOf("09:00") }
    var startPoint by rememberSaveable { mutableStateOf("") }
    var lat by rememberSaveable { mutableDoubleStateOf(40.4093) }
    var lng by rememberSaveable { mutableDoubleStateOf(49.8671) }
    var phone by rememberSaveable { mutableStateOf("") }
    var whatsapp by rememberSaveable { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var created by remember { mutableStateOf(false) }
    // ── Loop 37 (direktiv 6.2 — tur xüsusi parametrləri): nəqliyyat,
    // oturacaq sayı + marşrut dayanacaqları (vaxt → ad cütlüyü kimi
    // redaktə olunur, yaratmada TourStop-a çevrilir). ──
    var busType by rememberSaveable { mutableStateOf(busTypeOptions.first()) }
    var seatText by rememberSaveable { mutableStateOf("") }
    val stopDrafts = remember { androidx.compose.runtime.mutableStateListOf<Pair<String, String>>() }

    val op = st.tourOperator
    val categories = listOf(
        "Gəzinti turları", "Dağ turları", "Tarixi-kultural", "Şəhər turu",
        "Macəra / Ekstremal", "Gastro-tur",
    )

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 20.dp, end = 20.dp, bottom = 28.dp),
    ) {
        item {
            Text("Yeni tur", style = T.bodySmBold)
            Spacer(Modifier.height(4.dp))
            Text(
                "Tur yayımlanan kimi istifadəçilərə bildiriş gedir, xəritədə və event " +
                    "cədvəlində görünür.",
                style = T.meta.copy(color = Q.mutedFg),
            )
            Spacer(Modifier.height(10.dp))
            QMiniInput(title, { title = it; created = false }, "Turun adı (məs. Quba-Xınalıq 2 günlük)")
            Spacer(Modifier.height(8.dp))
            QRDropDown(
                label = "Kateqoriya", options = categories, selected = category,
            ) { picked -> category = picked }
            Spacer(Modifier.height(8.dp))
            QMiniInput(description, { description = it; created = false }, "Qısa təsvir və marşrut izahı")
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.weight(1f)) {
                    QMiniInput(price, { price = it }, "Qiymət (₼)", KeyboardType.Number)
                }
                Box(Modifier.weight(1f)) {
                    QMiniInput(deposit, { deposit = it }, "Depozit (₼)", KeyboardType.Number)
                }
            }
            Spacer(Modifier.height(8.dp))
            QMiniInput(capacity, { capacity = it }, "Maksimum iştirakçı", KeyboardType.Number)
            Spacer(Modifier.height(8.dp))
            // ═══ Loop 37 (direktiv 6.2 — „Tur üçün Xüsusi Axın“): tur
            // adi tədbirdən FƏRQLİ parametrlərlə yaradılır — nəqliyyat
            // növü, oturacaq sayı, marşrut və dayanacaqlar. İştirakçılara
            // vizual qrafiklə (nəqliyyat kartı + marşrut timeline)
            // göstərilir (TourDetailScreen). ═══
            Text("Nəqliyyat və marşrut (tur xüsusi)", style = T.label)
            Spacer(Modifier.height(8.dp))
            QRDropDown(
                label = "Avtobus növü", options = busTypeOptions, selected = busType,
            ) { picked -> busType = picked }
            Spacer(Modifier.height(8.dp))
            QMiniInput(
                seatText, { seatText = it }, "Oturacaq sayı (boş = iştirakçı limiti)",
                KeyboardType.Number,
            )
            Spacer(Modifier.height(8.dp))
            Text("Marşrut dayanacaqları", style = T.label)
            Spacer(Modifier.height(4.dp))
            Text(
                "Toplanış/istirahət nöqtələrini vaxtı ilə birlikdə əlavə et — iştirakçılara marşrut qrafiki kimi görünür.",
                style = T.metaSm.copy(color = Q.mutedFg),
            )
            Spacer(Modifier.height(6.dp))
            stopDrafts.forEachIndexed { si, draft ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(Modifier.weight(0.28f)) {
                        QMiniInput(draft.first, {
                            stopDrafts[si] = it to draft.second
                        }, "07:30", KeyboardType.Text)
                    }
                    Box(Modifier.weight(1f)) {
                        QMiniInput(draft.second, {
                            stopDrafts[si] = draft.first to it
                        }, "Dayanacağın adı (məs. Gəncə avtovağzalı)")
                    }
                    Icon(
                        Icons.Filled.Delete, "Dayancağı sil",
                        tint = Q.destructive,
                        modifier = Modifier
                            .size(30.dp)
                            .clickable { stopDrafts.removeAt(si) }
                            .padding(4.dp),
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            SmallAction("+ Dayanacaq əlavə et") { stopDrafts.add("" to "") }
            Spacer(Modifier.height(6.dp))
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.weight(1f)) {
                    QMiniInput(daysFromNow, { daysFromNow = it }, "Neçə gün sonra başlayır", KeyboardType.Number)
                }
                Box(Modifier.weight(1f)) {
                    QMiniInput(time, { time = it }, "Başlama saatı")
                }
            }
            Spacer(Modifier.height(8.dp))
            QMiniInput(startPoint, { startPoint = it }, "Başlanğıc nöqtəsi (məs. Gəncə avtovağzalı)")
            Spacer(Modifier.height(12.dp))
            Text("Başlanğıc konumu (xəritə)", style = T.label)
            Spacer(Modifier.height(8.dp))
            MapLocationPicker(lat = lat, lng = lng, onPick = { la, ln -> lat = la; lng = ln })
            Spacer(Modifier.height(12.dp))
            QMiniInput(phone, { phone = it }, "Zəng üçün telefon", KeyboardType.Phone)
            Spacer(Modifier.height(8.dp))
            QMiniInput(whatsapp, { whatsapp = it }, "WhatsApp nömrəsi (rəqəmlərlə)", KeyboardType.Phone)
            error?.let {
                Spacer(Modifier.height(6.dp))
                Text(it, style = T.metaSm.copy(color = Q.destructive))
            }
            if (created) {
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Filled.Add, "Yaradıldı",
                        tint = Q.primaryText, modifier = Modifier.size(14.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        "Tur yayımlandı — bildiriş göndərildi, xəritədə görünür.",
                        style = T.metaSm.copy(color = Q.primaryText, fontWeight = FontWeight.W600),
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            Button(
                onClick = {
                    val cap = capacity.toIntOrNull()
                    val days = daysFromNow.toIntOrNull()
                    val err = when {
                        title.isBlank() -> "Turun adını yaz."
                        description.isBlank() -> "Qısa təsvir yaz."
                        cap == null || cap <= 0 -> "Maksimum iştirakçını rəqəmlə yaz."
                        days == null || days < 0 -> "Başlanğıc gününü yoxla."
                        startPoint.isBlank() -> "Başlanğıc nöqtəsini yaz."
                        phone.isBlank() -> "Zəng üçün telefonu yaz."
                        else -> null
                    }
                    if (err != null) {
                        error = err
                    } else {
                        val epochDay = engine.today().toEpochDay().toInt() + days!!
                        // Loop 37 (6.2): tur xüsusi parametrləri — nəqliyyat,
                        // oturacaq, marşrut dayanacaqları (yalnız dolu sətirlər)
                        val bus = if (busType == busTypeOptions.first()) "" else busType
                        val stops = stopDrafts
                            .filter { it.first.isNotBlank() && it.second.isNotBlank() }
                            .mapIndexed { i, d ->
                                az.qoshul.app.core.model.TourStop(
                                    id = "stop-${i + 1}",
                                    time = d.first.trim(), name = d.second.trim(),
                                )
                            }
                        engine.tourCreate(
                            title = title.trim(), category = category, description = description.trim(),
                            priceAzn = price.toIntOrNull() ?: 0,
                            depositAzn = deposit.toIntOrNull() ?: 0,
                            capacity = cap!!, startDate = az.qoshul.app.core.data.dateLabelFor(
                                epochDay.toLong(), engine.today(),
                            ),
                            epochDay = epochDay, time = time.trim(), startPoint = startPoint.trim(),
                            lat = lat, lng = lng, phone = phone.trim(), whatsapp = whatsapp.trim(),
                            busType = bus,
                            seatCount = seatText.toIntOrNull() ?: 0,
                            routeStops = stops,
                        )
                        created = true
                        error = null
                    }
                },
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = RoundedCornerShape(Q.rPill),
                colors = ButtonDefaults.buttonColors(containerColor = Q.primary, contentColor = Q.primaryFg),
            ) { Text("Turu yayımla", style = T.button) }
            if (op == null) {
                Spacer(Modifier.height(8.dp))
                Text("Operator müraciəti aktiv deyil.", style = T.metaSm.copy(color = Q.destructive))
            }
        }
    }
}

/** Tab 3: Müraciətlər — iştirakçılar + gözləmə siyahıları (2.2b). */
@Composable
private fun ApplicationsTab(engine: EventsEngine) {
    val st by engine.state.collectAsStateWithLifecycle()

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 20.dp, end = 20.dp, bottom = 28.dp),
    ) {
        item {
            Text("Müraciətlər və iştirakçılar", style = T.bodySmBold)
            Spacer(Modifier.height(4.dp))
            Text(
                "Hər tur üzrə iştirakçı sayı və doludursa gözləmə siyahısı. Yer açılan " +
                    "kimi ilk gözləyən avtomatik keçir.",
                style = T.meta.copy(color = Q.mutedFg),
            )
        }
        if (st.tours.isEmpty()) {
            item {
                Spacer(Modifier.height(12.dp))
                Text(
                    "Turlar yayımlandıqca müraciətlər burada görünür.",
                    style = T.meta.copy(color = Q.mutedFg),
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Q.card, RoundedCornerShape(Q.rLg.dp))
                        .padding(16.dp),
                )
            }
        } else {
            itemsIndexed(st.tours, key = { _, t -> t.id }) { _, t ->
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp)
                        .background(Q.card, RoundedCornerShape(Q.rLg.dp))
                        .padding(14.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.People, null, tint = Q.primaryText, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(t.title, style = T.bodySm.copy(fontWeight = FontWeight.W700), modifier = Modifier.weight(1f))
                        Text(
                            "${t.participants}/${t.capacity}",
                            style = T.metaSm.copy(fontWeight = FontWeight.W800, color = Q.primaryText),
                        )
                    }
                    val wl = engine.waitlistFor(t.id)
                    if (wl.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "Gözləmə siyahısı (${wl.size}): ${wl.joinToString(", ")}",
                            style = T.metaSm.copy(color = Q.mutedFg),
                        )
                    } else {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "Gözləmə siyahısı boşdur.",
                            style = T.metaSm.copy(color = Q.mutedFg),
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Əlaqə: ${t.phone}" + (if (t.whatsapp.isNotBlank()) " · WhatsApp: ${t.whatsapp}" else ""),
                        style = T.metaSm.copy(color = Q.mutedFg),
                    )
                }
            }
        }
    }
}

/** Tab 4: Performans / statistika izləmə. */
@Composable
private fun TourStatsTab(engine: EventsEngine) {
    val st by engine.state.collectAsStateWithLifecycle()
    val tours = st.tours
    val cancelled = tours.count { it.cancelled }
    val participants = tours.sumOf { it.participants }
    val stages = tours.sumOf { it.stages.size }
    val waitlisted = tours.sumOf { engine.waitlistFor(it.id).size }
    val avgFill = if (tours.isEmpty()) 0
        else tours.filter { !it.cancelled }.sumOf { if (it.capacity > 0) it.participants * 100 / it.capacity else 0 } / tours.size

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 20.dp, end = 20.dp, bottom = 28.dp),
    ) {
        item {
            Text("Performans izləmə", style = T.bodySmBold)
            Spacer(Modifier.height(4.dp))
            Text("Tur fəaliyyətinin canlı icmalı — bütün dəyişənlər məlumatdan hesablanır.",
                style = T.meta.copy(color = Q.mutedFg))
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatCard("Aktiv tur", "${tours.count { !it.cancelled }}", Modifier.weight(1f))
                StatCard("Ümumi tur", "${tours.size}", Modifier.weight(1f))
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatCard("İştirakçı", "$participants", Modifier.weight(1f))
                StatCard("Mərhələ", "$stages", Modifier.weight(1f))
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatCard("Gözləmədə", "$waitlisted", Modifier.weight(1f))
                StatCard("Ləğv edilib", "$cancelled", Modifier.weight(1f))
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatCard("Orta doluluq", "$avgFill%", Modifier.weight(1f))
                StatCard("Şikayətdə", "${tours.count { it.reported }}", Modifier.weight(1f))
            }
        }
    }
}

// ─────────────────── Loop 37 (direktiv 4.3): PROFİL & STATUS TABI ───────────────────

/**
 * Loop 37 (direktiv 4.3 — Biznes Admin Paneli /1 + /2): tur şirkəti
 * öz PROFİLİNİ və COVER şəklini redaktə edir + STATUS PAYLAŞIMLARI edir
 * (turlarında baş verən hadisələr barədə qısa yayınlar — iştirakçılar
 * tur detallarında görür). Cover yükləmə 0006/0019 RLS öz-qovluq
 * siyasəti ilə EYNİ storage axınından gedir (covers/{uid}/…).
 */
@Composable
private fun OperatorProfileTab(tour: TourEngine, admin: AdminEngine) {
    val st by tour.state.collectAsStateWithLifecycle()
    val op = st.tourOperator ?: return
    val ctx = LocalContext.current
    val uiScope = rememberCoroutineScope()

    var phone by rememberSaveable { mutableStateOf(op.phone) }
    var email by rememberSaveable { mutableStateOf(op.email) }
    var address by rememberSaveable { mutableStateOf(op.address) }
    var fleet by rememberSaveable { mutableStateOf(op.fleetSize) }
    var category by rememberSaveable { mutableStateOf(op.category) }
    var subcategory by rememberSaveable { mutableStateOf(op.subcategory) }
    var profileSaved by remember { mutableStateOf(false) }
    var coverBusy by remember { mutableStateOf(false) }
    var coverError by remember { mutableStateOf<String?>(null) }
    var statusText by rememberSaveable { mutableStateOf("") }

    val tourCats = listOf(
        "Gəzinti turları", "Dağ turları", "Tarixi-kultural", "Şəhər turu",
        "Macəra / Ekstremal", "Gastro-tur", "Dəniz / Sahil turları",
        "Qış turları", "Şəfa / Sağlamlıq", "Foto-səfərlər", "Uşaq / Ailəvi turlar",
    )

    // Cover yükləmə — Photo Picker → storage (covers/{uid}/…) → panel state.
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
                    tour.tourSetCompanyCover(url)
                    coverBusy = false
                },
                onFailure = { e ->
                    coverError = "Cover yüklənmədi: ${e.message ?: "şəbəkə xətası"}"
                    coverBusy = false
                },
            )
        }
    }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 20.dp, end = 20.dp, bottom = 28.dp),
    ) {
        item {
            Text("Şirkət profili", style = T.bodySmBold)
            Spacer(Modifier.height(4.dp))
            Text(
                "Profilin, cover şəklin və status paylaşımların — auditoriyan buradan idarə edir.",
                style = T.meta.copy(color = Q.mutedFg),
            )
            Spacer(Modifier.height(12.dp))
            // — cover önizləməsi + yükləmə —
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(Q.card, RoundedCornerShape(Q.rLg.dp))
                    .padding(14.dp),
            ) {
                Text("Cover şəkli", style = T.label)
                Spacer(Modifier.height(8.dp))
                if (op.coverUrl.isNotBlank()) {
                    az.qoshul.app.core.ui.AvatarImage(
                        op.coverUrl, "Şirkət cover şəkli",
                        Modifier
                            .fillMaxWidth()
                            .height(120.dp)
                            .androidxCoverClip(),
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
                            Icons.Filled.Hiking, null,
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
            }
            Spacer(Modifier.height(12.dp))
            // — profil sahələri —
            QMiniInput(phone, { phone = it; profileSaved = false }, "Telefon", KeyboardType.Phone)
            Spacer(Modifier.height(8.dp))
            QMiniInput(email, { email = it; profileSaved = false }, "E-poçt", KeyboardType.Email)
            Spacer(Modifier.height(8.dp))
            QRDropDown(label = "Kateqoriya", options = tourCats, selected = category) {
                category = it
                subcategory = ""
                profileSaved = false
            }
            Spacer(Modifier.height(8.dp))
            QMiniInput(address, { address = it; profileSaved = false }, "Ünvan")
            Spacer(Modifier.height(8.dp))
            QMiniInput(fleet, { fleet = it; profileSaved = false }, "Parkın həcmi (məs. 3 minibus)")
            Spacer(Modifier.height(10.dp))
            Button(
                onClick = {
                    tour.tourOperatorUpdate(
                        phone = phone, email = email, category = category,
                        subcategory = subcategory, address = address, fleetSize = fleet,
                    )
                    profileSaved = true
                },
                modifier = Modifier.fillMaxWidth().height(46.dp),
                shape = RoundedCornerShape(Q.rPill),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Q.primary, contentColor = Q.primaryFg),
            ) { Text("Profili saxla", style = T.button) }
            if (profileSaved) {
                Spacer(Modifier.height(6.dp))
                Text(
                    "Profil yeniləndi — dəyişikliklər tətbiqdə görünür.",
                    style = T.metaSm.copy(color = Q.primaryText, fontWeight = FontWeight.W600),
                )
            }
        }
        // — STATUS PAYLAŞIMLARI (direktiv 4.3/2) —
        item(key = "statusHeader") {
            Spacer(Modifier.height(18.dp))
            Text("Status paylaşımları", style = T.bodySmBold)
            Spacer(Modifier.height(4.dp))
            Text(
                "Turlarında baş verən hadisələr barədə auditoriyanla paylaş — " +
                    "yayınlar tur detallarında görünür.",
                style = T.meta.copy(color = Q.mutedFg),
            )
            Spacer(Modifier.height(10.dp))
        }
        item(key = "statusComposer") {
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
                            "Nə paylaşırsan? (məs. Şəki marşrutuna 2 yer əlavə olundu)",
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
                        admin.businessPostStatus("TOUR", statusText)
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
        val posts = admin.businessStatusPosts("TOUR")
        if (posts.isEmpty()) {
            item(key = "statusEmpty") {
                Spacer(Modifier.height(10.dp))
                Text(
                    "Hələ status paylaşımı yoxdur.",
                    style = T.metaSm.copy(color = Q.mutedFg),
                )
            }
        } else {
            itemsIndexed(posts, key = { _, p -> p.id }) { _, p ->
                StatusPostCard(p)
            }
        }
    }
}

/** Loop 37 (4.3): status paylaşım kartı — müəllif, vaxt, mətn. */
@Composable
private fun StatusPostCard(p: az.qoshul.app.core.model.BusinessStatusPost) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(top = 10.dp)
            .background(Q.card, RoundedCornerShape(Q.rLg.dp))
            .padding(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(26.dp).background(Q.secondary, androidx.compose.foundation.shape.CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Filled.Hiking, null,
                    tint = Q.primaryText, modifier = Modifier.size(13.dp),
                )
            }
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Text(p.author, style = T.metaSm.copy(fontWeight = FontWeight.W800))
                Text(
                    p.createdAt.format(
                        java.time.format.DateTimeFormatter.ofPattern("d MMM, HH:mm",
                            java.util.Locale.forLanguageTag("az")),
                    ),
                    style = T.metaSm.copy(color = Q.mutedFg),
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(p.text, style = T.bodySm.copy(color = Q.foreground))
    }
}

/** Cover önizləməsi üçün yumşaq künc. */
private fun Modifier.androidxCoverClip(): Modifier = this
    .then(Modifier.clip(RoundedCornerShape(Q.rMd.dp)))

// ─────────────────── mərhələ dialoqu (direktiv 1.2) ───────────────────

/** Tur mərhələsi — EVENT kimi qeyd olunur (vahid event mühərriki). */
@Composable
private fun StageDialog(engine: TourEngine, tour: Tour, onDismiss: () -> Unit) {
    var title by remember(tour.id) { mutableStateOf("") }
    var kindLabel by remember(tour.id) { mutableStateOf(TourStageKind.MEETUP.label) }
    var days by remember(tour.id) { mutableStateOf("0") }
    var time by remember(tour.id) { mutableStateOf("10:00") }
    var location by remember(tour.id) { mutableStateOf("") }
    var duration by remember(tour.id) { mutableStateOf("60") }
    var stageCap by remember(tour.id) { mutableStateOf("") }
    var lat by remember(tour.id) { mutableDoubleStateOf(tour.lat) }
    var lng by remember(tour.id) { mutableDoubleStateOf(tour.lng) }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Mərhələ əlavə et — ${tour.title}") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    "Mərhələ eyni anda tətbiqin vahid event cədvəlinə düşür — " +
                        "istifadəçilər həm tura, həm bu aktivliyə ayrıca qoşula bilir.",
                    style = T.meta.copy(color = Q.mutedFg),
                )
                Spacer(Modifier.height(10.dp))
                QMiniInput(title, { title = it }, "Mərhələnin adı (məs. Qız Qalası qarşısında toplanış)")
                Spacer(Modifier.height(8.dp))
                QRDropDown(
                    label = "Növ",
                    options = TourStageKind.entries.map { it.label },
                    selected = kindLabel,
                ) { picked -> kindLabel = picked }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(Modifier.weight(1f)) {
                        QMiniInput(days, { days = it }, "Gün (+neçə sonra)", KeyboardType.Number)
                    }
                    Box(Modifier.weight(1f)) {
                        QMiniInput(time, { time = it }, "Saat")
                    }
                }
                Spacer(Modifier.height(8.dp))
                QMiniInput(location, { location = it }, "Yer (məs. Xınalıq kənd girişi)")
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(Modifier.weight(1f)) {
                        QMiniInput(duration, { duration = it }, "Müddət (dəq)", KeyboardType.Number)
                    }
                    Box(Modifier.weight(1f)) {
                        QMiniInput(stageCap, { stageCap = it }, "Yer sayı (boş=tur tutumu)", KeyboardType.Number)
                    }
                }
                Spacer(Modifier.height(12.dp))
                Text("Konum (marşrut nöqtəsi)", style = T.label)
                Spacer(Modifier.height(8.dp))
                MapLocationPicker(lat = lat, lng = lng, onPick = { la, ln -> lat = la; lng = ln })
                error?.let {
                    Spacer(Modifier.height(6.dp))
                    Text(it, style = T.metaSm.copy(color = Q.destructive))
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val d = days.toIntOrNull()
                val dur = duration.toIntOrNull()
                val err = when {
                    title.isBlank() -> "Mərhələnin adını yaz."
                    d == null || d < 0 -> "Günü rəqəmlə yaz."
                    location.isBlank() -> "Yeri yaz."
                    dur == null || dur <= 0 -> "Müddəti dəqiqə ilə yaz."
                    else -> null
                }
                if (err != null) {
                    error = err
                } else {
                    engine.tourAddStage(
                        tourId = tour.id,
                        title = title.trim(),
                        kind = TourStageKind.entries.first { it.label == kindLabel },
                        epochDay = engine.today().toEpochDay().toInt() + d!!,
                        time = time.trim(),
                        location = location.trim(),
                        lat = lat, lng = lng,
                        durationMin = dur!!,
                        stageCapacity = stageCap.toIntOrNull() ?: 0,
                    )
                    onDismiss()
                }
            }) { Text("Mərhələni əlavə et", style = T.button) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Bağla", style = T.button) } },
    )
}

// ─────────────────── köməkçi komponentlər ───────────────────

@Composable
private fun QTextInput(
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

/** Dialoq/tab daxili yığcam mətn sahəsi. */
@Composable
private fun QMiniInput(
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

@Composable
private fun SmallAction(label: String, enabled: Boolean = true, onClick: () -> Unit) {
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
            style = T.metaSm.copy(
                fontWeight = FontWeight.W700,
                color = if (enabled) Q.primaryText else Q.mutedFg,
            ),
        )
    }
}

@Composable
private fun StatCard(title: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier
            .background(Q.card, RoundedCornerShape(Q.rLg.dp))
            .padding(14.dp),
    ) {
        Text(title, style = T.metaSm.copy(color = Q.mutedFg, fontWeight = FontWeight.W600))
        Spacer(Modifier.height(4.dp))
        Text(value, style = T.h1.copy(fontWeight = FontWeight.W800))
    }
}
