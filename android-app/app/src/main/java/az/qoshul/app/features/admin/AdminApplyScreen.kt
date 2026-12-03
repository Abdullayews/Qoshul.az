package az.qoshul.app.features.admin

import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.horizontalScroll
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.sp
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.maps.android.compose.GoogleMap
import com.google.maps.android.compose.MapProperties
import com.google.maps.android.compose.MapType
import com.google.maps.android.compose.MapUiSettings
import com.google.maps.android.compose.Marker
import com.google.maps.android.compose.rememberCameraPositionState
import com.google.maps.android.compose.rememberMarkerState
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BusinessCenter
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import az.qoshul.app.BuildConfig
import az.qoshul.app.core.engine.AppEngine
import az.qoshul.app.core.model.AdminApplyStatus
import az.qoshul.app.core.theme.Q
import az.qoshul.app.core.theme.T
import az.qoshul.app.core.ui.CategoryChip
import az.qoshul.app.core.ui.FormFieldX
import az.qoshul.app.core.ui.NavState
import az.qoshul.app.core.ui.QoshulLogo
import az.qoshul.app.core.ui.QRDropDown
import az.qoshul.app.core.ui.Route
import az.qoshul.app.core.ui.ViewHeading
import az.qoshul.app.features.map.resolveMapBackend

/**
 * ŞİRKƏT QEYDİYYATI / MÜRACİƏT FORMASI — Loop 29 (sahib direktivi,
 * 2026-12-03): „İstifadəçi Ayarlar > Şirkət hesabına keç düyməsinə
 * basdıqda birbaşa admin panelə keçmir, əvvəlcə məkan qeydiyyatı/müraciət
 * forması açılır.“
 *
 * Ekranın 4 vəziyyəti var (engine state-indən törəyir):
 *  1. Müraciət YOXDUR → TAM FORMA (direktiv 1.2 bütün sahələr);
 *  2. PENDING/CODE_SENT → STATUS GÖRÜNÜŞÜ: „Təsdiq gözləyir“ + təsdiq
 *     kodu daxiletmə (direktiv 2.1/2.2);
 *  3. ACTIVE + PIN yoxdur → MÜSTƏQİL ADMIN PIN QURULUŞU (direktiv 2.3);
 *  4. ACTIVE + PIN var → admin panelə yönləndirilir.
 */
@Composable
fun AdminApplyScreen(engine: AppEngine, nav: NavState) {
    val st by engine.state.collectAsStateWithLifecycle()
    val app = st.adminApplication
    var sentDialog by remember { mutableStateOf(false) }
    var workerSheet by remember { mutableStateOf(false) }

    // 4-cü vəziyyət: aktiv + PIN qurulub → PIN qapısından panel
    LaunchedEffect(app?.status, st.adminPin) {
        if (app?.status == AdminApplyStatus.ACTIVE && st.adminPin.isNotEmpty()) {
            nav.push(Route.AdminPanel)
        }
    }

    when {
        app == null -> ApplyForm(
            engine,
            onSent = { sentDialog = true },
            onOpenWorker = { workerSheet = true },
        )
        app.status == AdminApplyStatus.PENDING || app.status == AdminApplyStatus.CODE_SENT ->
            ApplyStatusView(engine, app)
        // ACTIVE + PIN yoxdur → PIN qur (2.3)
        else -> AdminPinSetup(engine)
    }

    if (sentDialog) {
        AlertDialog(
            onDismissRequest = { sentDialog = false },
            title = { Text("Müraciət göndərildi") },
            text = {
                Text(
                    "Müraciətin Qoşul komandasının rəsmi e-poçtuna yönləndirildi " +
                        "və „Təsdiq gözləyir“ statusuna düşdü.\n\nKomanda e-poçt üzərindən " +
                        "geri dönüş edib aylıq ödəniş və əməkdaşlıq şərtlərini razılaşdıracaq, " +
                        "sonra məkana xüsusi təsdiq kodu göndəriləcək.",
                    style = T.subtitle.copy(lineHeight = 21.sp),
                )
            },
            confirmButton = {
                TextButton(onClick = { sentDialog = false }) { Text("Anlaşıldı", style = T.button) }
            },
        )
    }

    // D-131: işçi (biznes) rejimi — yeganə digər giriş bu formadan qalır
    if (workerSheet) {
        az.qoshul.app.features.partners.BusinessModeSheet(engine, onDismiss = { workerSheet = false })
    }
}

// ─────────────────────────── 1. TAM FORMA ───────────────────────────

/** Direktiv 1.2: bütün məlumat sahələri + xəritə pin + şəkillər. */
@Composable
private fun ApplyForm(engine: AppEngine, onSent: () -> Unit, onOpenWorker: () -> Unit) {
    val ctx = LocalContext.current
    // — 1.2a: ad / telefon / e-poçt —
    var venueName by rememberSaveable { mutableStateOf("") }
    var phone by rememberSaveable { mutableStateOf("") }
    var email by rememberSaveable { mutableStateOf("") }
    // — 1.2b: kateqoriya / alt-kateqoriya —
    var category by rememberSaveable { mutableStateOf("") }
    var subcategory by rememberSaveable { mutableStateOf("") }
    // — 1.2c: xəritə pin + ünvan təsdiqi —
    var address by rememberSaveable { mutableStateOf("") }
    var lat by rememberSaveable { mutableStateOf(40.4093) }
    var lng by rememberSaveable { mutableStateOf(49.8671) }
    var mapTouched by rememberSaveable { mutableStateOf(false) }
    // — 1.2d: tutum / sahə / saatlar / xüsusiyyətlər / şəkillər —
    var capacity by rememberSaveable { mutableStateOf("") }
    var sizeSqm by rememberSaveable { mutableStateOf("") }
    var openFrom by rememberSaveable { mutableStateOf("10:00") }
    var openTo by rememberSaveable { mutableStateOf("23:00") }
    val features = rememberSaveable { mutableStateOf(listOf<String>()) }
    val photos = remember { mutableStateListOf<String>() }
    var error by remember { mutableStateOf<String?>(null) }

    val photoPicker = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia(),
    ) { uri -> if (uri != null && photos.size < 6) photos.add(uri.toString()) }

    val categories = listOf("Restoran", "Kafe", "Anti-kafe", "Lounge", "Pub", "Tədbir məkanı")
    val subcategories = mapOf(
        "Restoran" to listOf("Milli mətbəx", "Avropa mətbəxi", "İtal­yan", "Fast food", "Şirniyyat"),
        "Kafe" to listOf("Kofe evi", "Çay evi", "Desert kafe", "İnternet kafe"),
        "Anti-kafe" to listOf("Oyun anti-kafe", "Bilərsəyən", "Anti-lounge"),
        "Lounge" to listOf("Rooftop", "Cigar lounge", "Music lounge"),
        "Pub" to listOf("Sport pub", "İrland pub", "Brewpub"),
        "Tədbir məkanı" to listOf("Banket zalı", "Konfrans zalı", "Açıq tədbir meydanı"),
    )
    val allFeatures = listOf(
        "Wi-Fi", "Açıq hava", "Parkinq", "Canlı musiqi",
        "Tüstüsüz zona", "VIP otaq", "Uşaq zonası", "Təkərli giriş",
    )

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp),
    ) {
        Spacer(Modifier.height(18.dp))
        ViewHeading(
            title = "Məkan qeydiyyatı",
            subtitle = "Şirkət hesabı üçün məkan müraciəti. Təsdiqləndikdən sonra " +
                "məkanının admin paneli açılır — rezervasiyalar, zonalar, təkliflər bir paneldə.",
            leading = { QoshulLogo(size = 34.dp) },
        )
        Spacer(Modifier.height(6.dp))

        FormFieldX(label = "Məkanın adı") {
            QTextInput(value = venueName, onValueChange = { venueName = it }, hint = "məs. Nurgül Lounge")
        }
        FormFieldX(label = "Əlaqə telefonu", hint = "geri dönüş və şərtlərin razılaşdırılması üçün") {
            QTextInput(
                value = phone, onValueChange = { phone = it }, hint = "+994 50 000 00 00",
                keyboard = KeyboardType.Phone,
            )
        }
        FormFieldX(label = "Rəsmi e-poçt ünvanı") {
            QTextInput(
                value = email, onValueChange = { email = it }, hint = "info@mekan.az",
                keyboard = KeyboardType.Email,
            )
        }
        FormFieldX(label = "Kateqoriya") {
            QRDropDown(
                label = "", options = categories, selected = category,
                allowEmpty = true, emptyLabel = "Kateqoriya seç",
            ) {
                category = it; subcategory = ""
            }
        }
        FormFieldX(label = "Alt-kateqoriya") {
            QRDropDown(
                label = "", options = subcategories[category] ?: emptyList(),
                selected = subcategory, allowEmpty = true, emptyLabel = "Alt-kateqoriya seç",
            ) { subcategory = it }
        }

        // — 1.2c: xəritədə dəqiq konum —
        FormFieldX(
            label = "Xəritədə məkanın yeri",
            hint = "Xəritəyə toxun və ya pini sürüşdür — istifadəçilər məkanı elə orada görəcək.",
        ) {
            AdminMapPicker(lat = lat, lng = lng, onPick = { la, ln -> lat = la; lng = ln; mapTouched = true })
        }
        FormFieldX(label = "Ünvan təsdiqi", hint = "Pinin üzərinə açıq ünvan yaz — küçə, bina, istiqamət.") {
            QTextInput(value = address, onValueChange = { address = it }, hint = "məs. Nərimanov r-nu, Ə. Haqverdiyev pr. 12")
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.weight(1f)) {
                FormFieldX(label = "Ümumi tutum (nəfər)") {
                    QTextInput(
                        value = capacity, onValueChange = { capacity = it },
                        hint = "120", keyboard = KeyboardType.Number,
                    )
                }
            }
            Box(Modifier.weight(1f)) {
                FormFieldX(label = "Sahəsi (m²)") {
                    QTextInput(
                        value = sizeSqm, onValueChange = { sizeSqm = it },
                        hint = "240", keyboard = KeyboardType.Number,
                    )
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.weight(1f)) {
                FormFieldX(label = "Açılış saatı") {
                    QTextInput(value = openFrom, onValueChange = { openFrom = it }, hint = "10:00")
                }
            }
            Box(Modifier.weight(1f)) {
                FormFieldX(label = "Bağlanma saatı") {
                    QTextInput(value = openTo, onValueChange = { openTo = it }, hint = "23:00")
                }
            }
        }

        FormFieldX(label = "Xüsusiyyətlər") {
            // U2 (UI-28): FlowRow qatlanır — böyük fontda da qırılmır
            androidx.compose.foundation.layout.FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                allFeatures.forEach { f ->
                    CategoryChip(
                        label = f, icon = Icons.Filled.CheckCircle, active = f in features.value,
                    ) {
                        features.value =
                            if (f in features.value) features.value - f else features.value + f
                    }
                }
            }
        }

        FormFieldX(label = "Əsas şəkillər (maks 6)", hint = "Məkanın əsas fotoları — qalereyada görünəcək.") {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    Modifier
                        .size(84.dp)
                        .photoSlot()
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
                        Text("${photos.size}/6", style = T.metaSm)
                    }
                }
                photos.forEach { p ->
                    Box(Modifier.size(84.dp).photoSlot()) {
                        AsyncThumb(
                            uri = p, modifier = Modifier.fillMaxSize(),
                        )
                        Icon(
                            Icons.Filled.Delete, "Şəkli sil",
                            tint = Q.destructive,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(4.dp)
                                .size(18.dp)
                                .background(Q.card, CircleShape)
                                .clickable { photos.remove(p) },
                        )
                    }
                }
            }
        }

        error?.let {
            Spacer(Modifier.height(8.dp))
            Text(
                it, style = T.metaSm.copy(color = Q.destructive),
                modifier = Modifier.fillMaxWidth(),
            )
        }

        Spacer(Modifier.height(10.dp))
        Button(
            onClick = {
                // 6.2: aydın xəbərdarlıq — hansı sahə, nə qeyri-düzgün
                error = when {
                    venueName.isBlank() -> "Məkanın adını yaz."
                    phone.isBlank() -> "Əlaqə telefonunu yaz."
                    email.isBlank() || !email.contains('@') -> "Rəsmi e-poçt ünvanını düzgün yaz."
                    category.isBlank() -> "Kateqoriya seç."
                    subcategory.isBlank() -> "Alt-kateqoriya seç."
                    address.isBlank() || !mapTouched -> "Xəritədə pini yerləşdir və ünvanı təsdiq et."
                    capacity.toIntOrNull() == null || capacity.toInt() <= 0 -> "Ümumi tutumu rəqəmlə yaz."
                    else -> null
                } ?: run {
                    val application = az.qoshul.app.core.model.AdminApplication(
                        id = "admin-app-1",
                        venueName = venueName.trim(), phone = phone.trim(), email = email.trim(),
                        category = category, subcategory = subcategory,
                        lat = lat, lng = lng, address = address.trim(),
                        capacity = capacity.toInt(),
                        sizeSqm = sizeSqm.toIntOrNull() ?: 0,
                        hours = "$openFrom – $openTo",
                        features = features.value.toList(),
                        photos = photos.toList(),
                        submittedAt = engine.now(),
                    )
                    engine.submitAdminApplication(application)
                    // 1.3: məlumatlar Qoşul komandasının rəsmi e-poçtuna yönləndirilir
                    runCatching {
                        val body = "Məkan adı: ${application.venueName}\n" +
                            "Telefon: ${application.phone}\nE-poçt: ${application.email}\n" +
                            "Kateqoriya: ${application.category} / ${application.subcategory}\n" +
                            "Ünvan: ${application.address}\n" +
                            "Konum: ${"%.5f".format(application.lat)}, ${"%.5f".format(application.lng)}\n" +
                            "Tutum: ${application.capacity} nəfər · ${application.sizeSqm} m²\n" +
                            "İş saatları: ${application.hours}\n" +
                            "Xüsusiyyətlər: ${application.features.joinToString(", ")}\n" +
                            "Şəkillər: ${application.photos.size} ədəd"
                        ctx.startActivity(
                            Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:partners@qoshul.az")).apply {
                                putExtra(Intent.EXTRA_SUBJECT, "Məkan müraciəti — ${application.venueName}")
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
            colors = ButtonDefaults.buttonColors(
                containerColor = Q.primary, contentColor = Q.primaryFg,
            ),
        ) {
            Icon(Icons.Filled.Email, null, modifier = Modifier.height(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Göndər — müraciəti tamamla", style = T.button)
        }
        Spacer(Modifier.height(10.dp))
        Text(
            "„Göndər“ basılanda məlumatlar Qoşul komandasının rəsmi e-poçtuna " +
                "yönləndirilir və müraciət „Təsdiq gözləyir“ statusuna düşür.",
            style = T.meta.copy(color = Q.mutedFg), textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(14.dp))
        // D-131: işçi rejimi (tərəfdaş məkan işçilərinin endirim modu) girişi
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
        ) {
            TextButton(onClick = onOpenWorker) {
                Text(
                    "İşçisən? Biznes (işçi) rejimini aç",
                    style = T.metaSm.copy(color = Q.primaryText),
                )
            }
        }
        Spacer(Modifier.height(28.dp))
    }
}

// ─────────────────────── 2. STATUS + KOD (2.1/2.2) ───────────────────────

/** „Təsdiq gözləyir“ + təsdiq kodu daxiletmə (aktivləşmə). */
@Composable
private fun ApplyStatusView(engine: AppEngine, app: az.qoshul.app.core.model.AdminApplication) {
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
            title = "Müraciətin statusu",
            subtitle = "„${app.venueName}“ — komanda e-poçtla əlaqə saxlayıb aylıq ödəniş və " +
                "əməkdaşlıq şərtlərini razılaşdıracaq.",
            leading = { QoshulLogo(size = 34.dp) },
        )
        Spacer(Modifier.height(16.dp))

        // Status kartı
        Column(
            Modifier
                .fillMaxWidth()
                .background(Q.card, RoundedCornerShape(Q.rLg.dp))
                .border(1.dp, Q.border, RoundedCornerShape(Q.rLg.dp))
                .padding(16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Schedule, null, tint = Q.primaryText, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(10.dp))
                Text(
                    app.status.label,
                    style = T.bodySm.copy(fontWeight = FontWeight.W800, color = Q.primaryText),
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                "Müraciət Qoşul komandasına göndərilib və təsdiq gözləyir. Şərtlər " +
                    "razılaşdırılandan sonra məkanın rəsmi e-poçtuna xüsusi təsdiq kodu " +
                    "göndəriləcək — kodu aşağıda daxil et, admin panel açılır.",
                style = T.meta.copy(color = Q.mutedFg),
            )
            Spacer(Modifier.height(6.dp))
            Text(
                "Məlumat: ${app.category} · ${app.capacity} nəfər · ${app.hours}",
                style = T.metaSm.copy(color = Q.mutedFg),
            )
        }
        Spacer(Modifier.height(16.dp))

        FormFieldX(
            label = "Təsdiq kodu",
            hint = "Kod e-poçtla göndərilib (6 rəqəm). Sınaq quruluşunda kod göstərilir.",
        ) {
            QTextInput(
                value = code, onValueChange = { if (it.length <= 6) code = it.filter(Char::isDigit) },
                hint = "000000", keyboard = KeyboardType.NumberPassword,
            )
        }
        // Sınaq köməyi — real axında kod yalnız e-poçtla gəlir
        Text(
            "(Sınaq kodu: ${app.verifyCode})",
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
                } else if (!engine.adminVerifyCode(code)) {
                    error = "Kod yanlışdır — e-poçtla göndərilən kodu daxil et."
                } else {
                    error = null
                }
            },
            modifier = Modifier.fillMaxWidth().height(50.dp),
            shape = RoundedCornerShape(Q.rPill),
            colors = ButtonDefaults.buttonColors(
                containerColor = Q.primary, contentColor = Q.primaryFg,
            ),
        ) {
            Icon(Icons.Filled.CheckCircle, null, modifier = Modifier.height(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Kodu təsdiqlə — paneli aç", style = T.button)
        }
        Spacer(Modifier.height(28.dp))
    }
}

// ─────────────────────── 3. PIN QURULUŞU (2.3) ───────────────────────

/** Müstəqil admin PIN — şəxsi istifadəçi hesabından tam ayrı. */
@Composable
private fun AdminPinSetup(engine: AppEngine) {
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
        Text("Admin paneli açıldı!", style = T.h1, textAlign = TextAlign.Center)
        Spacer(Modifier.height(6.dp))
        Text(
            "İlk addım: müstəqil admin PIN təyin et. Bu PIN şəxsi hesabından AYRIDIR — " +
                "telefonunda hesabın açıq qalsa da, kənar şəxs bu PIN olmadan idarəetmə " +
                "panelinə daxil ola bilməz.",
            style = T.subtitle, textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(18.dp))
        FormFieldX(label = "Yeni admin PIN (4–6 rəqəm)") {
            QTextInput(
                value = pin, onValueChange = { if (it.length <= 6) pin = it.filter(Char::isDigit) },
                hint = "••••", keyboard = KeyboardType.NumberPassword,
            )
        }
        FormFieldX(label = "PIN-i təkrar yaz") {
            QTextInput(
                value = confirm, onValueChange = { if (it.length <= 6) confirm = it.filter(Char::isDigit) },
                hint = "••••", keyboard = KeyboardType.NumberPassword,
            )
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
                    else -> {
                        engine.setAdminPin(pin); null
                    }
                }
            },
            modifier = Modifier.fillMaxWidth().height(50.dp),
            shape = RoundedCornerShape(Q.rPill),
            colors = ButtonDefaults.buttonColors(
                containerColor = Q.primary, contentColor = Q.primaryFg,
            ),
        ) {
            Text("PIN-i saxla və panelə keç", style = T.button)
        }
        Spacer(Modifier.height(28.dp))
    }
}

// ─────────────────────── köməkçi komponentlər ───────────────────────

/** Vahid mətn sahəsi — brend pill forması (QRDropDown ilə eyni dil). */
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

private fun Modifier.photoSlot(): Modifier = this
    .background(Q.secondary, RoundedCornerShape(12.dp))
    .border(1.dp, Q.border, RoundedCornerShape(12.dp))

/** AsyncThumb — uri şəkil miniatürü (galeriya seçimi). */
@Composable
private fun AsyncThumb(uri: String, modifier: Modifier = Modifier) {
    // Lokal urilər üçün Coil yoxdur — brend placeholder (şəkil əlavə edilib,
    // sayı görünür; öz url yükləməsi gələcək fazada qalır)
    Box(modifier.background(Q.primary.copy(alpha = 0.12f)), contentAlignment = Alignment.Center) {
        Icon(Icons.Filled.Image, uri, tint = Q.primaryText, modifier = Modifier.size(20.dp))
    }
}

/** Xəritə seçici — Robolectric/JVM-də və açar olmadıqda əl koordinatı fallback. */
@Composable
private fun AdminMapPicker(lat: Double, lng: Double, onPick: (Double, Double) -> Unit) {
    val isJvmTest = remember { Build.FINGERPRINT.contains("robolectric", ignoreCase = true) }
    val backend = remember {
        resolveMapBackend(BuildConfig.MAP_BACKEND, BuildConfig.MAPS_KEY_PRESENT)
    }
    Column {
        Text(
            "Konum: ${"%.5f".format(lat)}, ${"%.5f".format(lng)}",
            style = T.metaSm.copy(color = Q.mutedFg),
        )
        Spacer(Modifier.height(8.dp))
        if (!isJvmTest && backend == "google") {
            AdminGoogleMapPicker(lat = lat, lng = lng, onPick = onPick)
        } else {
            // Fallback (test/acsiz): mərkəzə pin qoyma düyməsi — real pin
            // interaktiv xəritədədir (CI-də Robolectric xəritəni çəkmir)
            Column(
                Modifier
                    .fillMaxWidth()
                    .height(160.dp)
                    .background(Q.secondary, RoundedCornerShape(Q.rLg.dp))
                    .border(1.dp, Q.border, RoundedCornerShape(Q.rLg.dp)),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Icon(Icons.Filled.LocationOn, null, tint = Q.primaryText, modifier = Modifier.size(30.dp))
                Spacer(Modifier.height(6.dp))
                Text("Bu quruluşda xəritə mövcud deyil", style = T.meta, color = Q.mutedFg)
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = { onPick(40.4093, 49.8671) },
                    shape = RoundedCornerShape(Q.rPill),
                ) { Text("Mərkəzə pin qoy", style = T.button) }
            }
        }
    }
}

/**
 * maps-compose 9.0.1 — xəritədə dəqiq konum seçimi (direktiv 1.2c):
 * xəritəyə toxun / uzun basış pin qoyur; pin sonradan sürüşdürülə bilər
 * (onMarkerDragEnd) — hər dəyişiklikdə konum yuxarıdakı forma state-inə
 * düşür və „ünvan təsdiqi“ məcburi olur.
 */
@Composable
private fun AdminGoogleMapPicker(lat: Double, lng: Double, onPick: (Double, Double) -> Unit) {
    val cameraState = rememberCameraPositionState {
        position = CameraPosition.fromLatLngZoom(LatLng(lat, lng), 14f)
    }
    var pin by remember { mutableStateOf(LatLng(lat, lng)) }
    Box(
        Modifier
            .fillMaxWidth()
            .height(180.dp)
            .background(Q.card, RoundedCornerShape(Q.rLg.dp))
            .border(1.dp, Q.border, RoundedCornerShape(Q.rLg.dp))
            .clip(RoundedCornerShape(Q.rLg.dp)),
    ) {
        GoogleMap(
            cameraPositionState = cameraState,
            properties = MapProperties(mapType = MapType.NORMAL),
            uiSettings = MapUiSettings(zoomControlsEnabled = true),
            onMapClick = {
                pin = it
                onPick(it.latitude, it.longitude)
            },
            onMapLongClick = {
                pin = it
                onPick(it.latitude, it.longitude)
            },
        ) {
            // maps-compose 9.0.1: Marker drag callback-ləri yoxdur — pin
            // xəritəyə toxunuş/uzun basışla qoyulur (onMapClick/y onMapLongClick)
            Marker(
                state = rememberMarkerState(position = pin),
                title = "Məkanın yeri",
            )
        }
    }
}

