package az.qoshul.app.features.onboarding

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.imePadding
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Cake
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Female
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Male
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Nightlife
import androidx.compose.material.icons.filled.LocalCafe
import androidx.compose.material.icons.filled.SportsVolleyball
import androidx.compose.material.icons.filled.Terrain
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.BusinessCenter
import androidx.compose.material.icons.filled.Casino
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.VolunteerActivism
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import az.qoshul.app.core.engine.AppEngine
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import az.qoshul.app.core.theme.Q
import az.qoshul.app.core.model.XpRules
import az.qoshul.app.core.model.LocalDate
import az.qoshul.app.core.motion.Motion
import az.qoshul.app.core.motion.PopIn
import az.qoshul.app.core.motion.pressable
import az.qoshul.app.core.theme.OpenSans
import az.qoshul.app.core.theme.T
import az.qoshul.app.core.ui.CommunityBanner
import az.qoshul.app.core.ui.Route
import az.qoshul.app.core.ui.FormFieldX
import az.qoshul.app.core.ui.LogoMark
import az.qoshul.app.core.ui.Wordmark
import az.qoshul.app.features.auth.QoshulTextField
import az.qoshul.app.core.model.PersonalityResult
import az.qoshul.app.features.profile.computeResult
import androidx.compose.material3.OutlinedButton
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.toMutableStateList
import kotlinx.coroutines.launch

/**
 * Onboarding — Flutter onboarding_screen.dart portu (ROL B):
 * 0) 3 slaydlıq tanışlıq (Kəşf et / Qoşul / Qazan) + "Keç"
 * 1) Profil: ad, doğum tarixi (18+), cins (ist.), şəkil 1–6, bio 150
 * 2) Maraqlar: 9 kateqoriya, min 3, maks 8
 * 3) İcazələr: məkan + bildirişlər (rdd mümkün) → finishOnboarding (+50 Qoşa Coin)
 */
@Composable
fun OnboardingScreen(engine: AppEngine, nav: az.qoshul.app.core.ui.NavState) {
    // U2.2 (UI-02): addım proses ölümündən bərpa olunur
    var step by rememberSaveable { mutableStateOf(0) }

    // U1.2 (UI-36): GERİ bir addım geri qayıdır (0-cı addımda İŞLƏMİR —
    // default back davranışı qalır; əvvəl: back addımları udurdu).
    BackHandler(enabled = step > 0) { step-- }
    androidx.compose.animation.AnimatedContent(
        targetState = step,
        transitionSpec = {
            androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(200))
                .togetherWith(
                    androidx.compose.animation.fadeOut(
                        androidx.compose.animation.core.tween(200)
                    )
                )
        },
        label = "onboarding",
    ) { s ->
        when (s) {
            0 -> WelcomeStep(onNext = { step = 1 })
            1 -> ProfileStep(engine, nav, onNext = { step = 2 })
            2 -> InterestsStep(engine, onNext = { step = 3 })
            // 0009 (sahib direktivi: „databasedə olan hər field proqramda
            // istifadə olunmalıdır, qeydiyyat hissəsini genişləndir“):
            // qeydiyyat artıq BÜTÜN profil sahələrini işləyir — şəhər/status/
            // təhsil-iş, dillər (səviyyə ilə), hədəflər, şəxsiyyət testi
            // (sürətli 12 sual), üstünlüklər (müsaitlik, qrup ölçüsü, büdcə).
            3 -> AboutStep(engine, onNext = { step = 4 })
            4 -> LanguagesStep(engine, onNext = { step = 5 })
            5 -> GoalsStep(engine, onNext = { step = 6 })
            6 -> PersonalityStep(engine, onNext = { step = 7 })
            7 -> PreferencesStep(engine, onNext = { step = 8 })
            else -> PermissionsStep(engine)
        }
    }
}

// ───────────────────────── Addım 0: slaydlar ─────────────────────────

@Composable
private fun WelcomeStep(onNext: () -> Unit) {
    val slides = listOf(
        Triple(Icons.Filled.Explore, "Kəşf et",
            "Yaxınlığındakı insanları, tədbirləri və məkanları kəşf et. Ortaq maraqlar sizi birləşdirir."),
        Triple(Icons.Filled.GroupAdd, "Qoşul",
            "Tədbirlərə qoşul, stol rezerv et, qrup söhbətlərində tanış olduğun insanlarla plan et."),
        Triple(Icons.Filled.EmojiEvents, "Qazan",
            "Hər addımda Qoşa Coin qazan. Qoşa Coin ilə səviyyə qalx və partnyor məkanlarda endirim kuponları al."),
    )
    val pager = rememberPagerState { slides.size }
    val scope = rememberCoroutineScope()

    Column(
        Modifier
            .fillMaxSize()
            .background(Q.background)
            .androidxStatusPadding()
            // D-053 fix: "İrəli" düyməsi gesture/3-düymə nav barının altında qalırdı
            .navigationBarsPadding()
    ) {
        TextButton(
            onClick = onNext,
            modifier = Modifier.align(Alignment.End).padding(end = 12.dp),
        ) { Text("Keç", style = T.bodyXs) }
        // Müvəqqəti brend nişanı (D-046) — tanışlıq slaydları üzərində
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            PopIn { LogoMark(size = 60.dp) }
        }
        HorizontalPager(state = pager, modifier = Modifier.weight(1f)) { page ->
            val (icon, title, text) = slides[page]
            PopIn(key = title) {
                Column(
                    Modifier
                        .fillMaxSize()
                        .padding(horizontal = 34.dp),
                    verticalArrangement = Arrangement.Center,
                ) {
                    Box(
                        Modifier.size(84.dp).background(Q.secondary, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(icon, null, tint = Q.primaryText, modifier = Modifier.size(38.dp))
                    }
                    Spacer(Modifier.height(28.dp))
                    Text(title, style = T.hero)
                    Spacer(Modifier.height(12.dp))
                    Text(text, style = T.body.copy(color = Q.mutedFg))
                }
            }
        }
        // nöqtələr — aktiv enlənir (D-025 morph)
        Row(
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier.fillMaxWidth().padding(bottom = 24.dp),
        ) {
            repeat(slides.size) { i ->
                val active = pager.currentPage == i
                val w by animateDpAsState(
                    targetValue = if (active) 18.dp else 6.dp,
                    animationSpec = tween(Motion.D2, easing = Motion.ease),
                    label = "dot",
                )
                Box(
                    Modifier
                        .padding(horizontal = 3.dp)
                        .width(w)
                        .height(6.dp)
                        .background(
                            if (active) Q.primaryText else Q.border,
                            RoundedCornerShape(3.dp),
                        )
                )
            }
        }
        Button(
            onClick = {
                if (pager.currentPage < slides.size - 1) {
                    scope.launch { pager.animateScrollToPage(pager.currentPage + 1) }
                } else onNext()
            },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 28.dp)
                .height(52.dp),
            shape = RoundedCornerShape(Q.rPill),
            colors = ButtonDefaults.buttonColors(containerColor = Q.primary, contentColor = Q.primaryFg),
        ) {
            Text(
                if (pager.currentPage < slides.size - 1) "İrəli" else "Başlayaq!",
                style = T.button,
            )
        }
        Spacer(Modifier.height(22.dp))
    }
}

private fun Modifier.androidxStatusPadding(): Modifier = this.statusBarsPadding()

// ───────────────────────── Addım 1: profil ─────────────────────────

@Composable
private fun ProfileStep(engine: AppEngine, nav: az.qoshul.app.core.ui.NavState, onNext: () -> Unit) {
    // U2.2 (UI-02): forma sahələri saveable (LocalDate — Serializable)
    // D-167: initial ad PROFİLDƏN — Google girişində 0008 triggeri adı
    // profiles.first_name-ə yazır; ad artıq məlum olanda təkrar
    // soruşmuruq („özü haqqında məlumat istəməsini əngəllə“).
    val st by engine.state.collectAsStateWithLifecycle()
    var name by rememberSaveable(st.firstName, st.lastName) {
        mutableStateOf(
            listOf(st.firstName, st.lastName)
                .filter { it.isNotBlank() }
                .joinToString(" ").trim()
        )
    }
    var bio by rememberSaveable { mutableStateOf("") }
    var birth by rememberSaveable { mutableStateOf<LocalDate?>(null) }
    var gender by rememberSaveable { mutableStateOf("") }
    var photos by rememberSaveable { mutableStateOf(1) }
    var error by remember { mutableStateOf<String?>(null) }

    Column(
        Modifier
            .fillMaxSize()
            .background(Q.background)
            // D-053 fix: (1) insetlər scroll-dan ƏVVƏL — əvvəl padding scroll
            // ilə birlikdə yuxarı qaçırdı, məzmun status barın altına sürüşürdü;
            // (2) navigationBarsPadding — alt bar altında məzmun;
            // (3) imePadding — klaviatura ad/bio sahələrini örtürdü
            // (edge-to-edge + adjustResize klaviatura üçün kifayət etmir).
            .androidxStatusPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp)
            .imePadding()
    ) {
        Spacer(Modifier.height(18.dp))
        Wordmark(fontSize = 22)
        Spacer(Modifier.height(14.dp))
        Text("Profilini yarad", style = T.h1)
        Spacer(Modifier.height(4.dp))
        Text("Səni tanımağa başlayaq — sonra maraqlarını seçəcəyik.", style = T.subtitle)
        FormFieldX("Ad və soyad") {
            QoshulTextField(value = name, onValueChange = { if (it.length <= 60) name = it },
                hint = "Məs: Aysel Əliyeva")
        }
        FormFieldX("Doğum tarixi (18+)", hint = "Yaş həddi yoxlaması aparılır") {
            var showPicker by remember { mutableStateOf(false) }
            Button(
                onClick = { showPicker = true },
                shape = RoundedCornerShape(Q.rPill),
                colors = ButtonDefaults.buttonColors(containerColor = Q.card, contentColor = Q.foreground),
                border = androidx.compose.foundation.BorderStroke(1.dp, Q.border),
            ) {
                Icon(Icons.Filled.Cake, null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(8.dp))
                Text(birth?.let {
                    "%02d.%02d.%d".format(it.dayOfMonth, it.monthValue, it.year)
                } ?: "Tarix seç", style = T.button)
            }
            if (showPicker) {
                BirthDatePicker(
                    initial = birth,
                    onPick = {
                        birth = it
                        showPicker = false
                    },
                    onDismiss = { showPicker = false },
                )
            }
        }
        FormFieldX("Cins (istəyə bağlı)") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Kişi" to Icons.Filled.Male, "Qadın" to Icons.Filled.Female,
                    "Digər" to Icons.Filled.MoreHoriz).forEach { (g, ic) ->
                    GenderChip(g, ic, gender == g) {
                        gender = if (gender == g) "" else g
                    }
                }
            }
        }
        // D-177 (ikinci dalğa): şəkil yükləmə backendi (0011 avatars bucket)
        // hələ AKTİV DEYİL — PHOTO_UPLOAD_ENABLED=false olanda bu addım
        // GİZLİDİR (yarımçıq "şəkil seç" UI göstərilmir; istifadəçi brend
        // avatara düşür, real yükləmə gələndə addım qayıdır).
        if (az.qoshul.app.core.backend.BackendConfig.photoUploadEnabled) {
            // D-203 (Loop 15): HƏQİQƏTƏN şəkil seçmə — Photo Picker →
            // ŞƏKİL EDİTORU (kəs → təsdiq → kayd et → add_profile_photo →
            // DB). Yalnız sayğac deyil (əvvəl photos = i idi).
            val onbPicker = androidx.activity.compose.rememberLauncherForActivityResult(
                androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia(),
            ) { uri ->
                if (uri != null) {
                    nav.push(Route.ImageEditor("PROFILE_PHOTO", uri.toString()))
                }
            }
            androidx.compose.material3.OutlinedButton(
                onClick = {
                    onbPicker.launch(
                        androidx.activity.result.PickVisualMediaRequest(
                            androidx.activity.result.contract.ActivityResultContracts
                                .PickVisualMedia.ImageOnly,
                        ))
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                androidx.compose.material3.Icon(
                    Icons.Filled.AddPhotoAlternate,
                    null, modifier = Modifier.size(17.dp),
                )
                Spacer(Modifier.width(7.dp))
                Text("Şəkil seç və kəs")
            }
            FormFieldX("Şəkil ($photos/${XpRules.MAX_PHOTOS})", hint = "Azı 1 şəkil məcburidir — yüklənəndə moderasiyaya düşür") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    (1..XpRules.MAX_PHOTOS).forEach { i ->
                        Box(
                            Modifier
                                .size(46.dp)
                                .background(
                                    if (i <= photos) Q.secondary else Q.card,
                                    RoundedCornerShape(Q.rMd.dp),
                                )
                                .border(
                                    1.4.dp.takeIf { i <= photos } ?: 1.dp,
                                    if (i <= photos) Q.primaryText else Q.border,
                                    RoundedCornerShape(Q.rMd.dp),
                                )
                                .clickable { photos = i },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                if (i <= photos) Icons.Filled.Check else Icons.Filled.AddPhotoAlternate,
                                null, tint = if (i <= photos) Q.primaryText else Q.mutedFg,
                                modifier = Modifier.size(19.dp),
                            )
                        }
                    }
                }
            }
        }
        FormFieldX("Qısa bio (${bio.length}/${XpRules.BIO_LIMIT})") {
            QoshulTextField(value = bio, onValueChange = { if (it.length <= XpRules.BIO_LIMIT) bio = it },
                maxLines = 3, hint = "Özün haqqında bir-iki cümlə...")
        }
        error?.let {
            Spacer(Modifier.height(8.dp))
            Text(it, color = Q.destructive,
                style = T.bodySm)
        }
        Spacer(Modifier.height(18.dp))
        Button(
            onClick = {
                when {
                    name.isBlank() -> error = "Adını yaz."
                    birth == null -> error = "Doğum tarixini seç."
                    birth?.let { !XpRules.isAdult(it, engine.today()) } == true ->
                        error = "Qoshul 18+ platformadır. (Rəsmi yaş həddi təsdiq gözləyir)"
                    else -> {
                        val parts = name.trim().split(Regex("\\s+"))
                        // D-061: when-şöbəsi artıq null-u yoxlayır; yerli dəyişən
                        // ilə !! tam aradan qalxır (nə olar əgər recompose yarışsa).
                        val b = birth ?: return@Button
                        engine.setProfileCreation(
                            first = parts.first(),
                            last = if (parts.size > 1) parts.subList(1, parts.size).joinToString(" ") else "",
                            birth = b,
                            gdr = gender,
                            bioText = bio.trim(),
                            photos = photos,
                        )
                        onNext()
                    }
                }
            },
            modifier = Modifier.fillMaxWidth().height(52.dp),
            shape = RoundedCornerShape(Q.rPill),
            colors = ButtonDefaults.buttonColors(containerColor = Q.primary, contentColor = Q.primaryFg),
        ) { Text("Davam et", style = T.button) }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun GenderChip(label: String, icon: ImageVector, active: Boolean, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .height(36.dp)
            .background(if (active) Q.primary else Q.card, RoundedCornerShape(Q.rMd.dp))
            .border(1.dp, if (active) Q.primaryText else Q.border, RoundedCornerShape(Q.rMd.dp))
            .pressable(onClick = onClick)
            .padding(horizontal = 13.dp),
    ) {
        Icon(icon, null, tint = if (active) Q.primaryFg else Q.mutedFg, modifier = Modifier.size(14.5.dp))
        Spacer(Modifier.width(6.dp))
        Text(label, style = if (active) T.chipActive else T.chip)
    }
}

// ───────────────────────── Addım 2: maraqlar ─────────────────────────

@Composable
private fun InterestsStep(engine: AppEngine, onNext: () -> Unit) {
    val selected = rememberSaveable { mutableStateOf(setOf<String>()) }
    val icons = mapOf(
        "Əyləncə və Gecə həyatı" to Icons.Filled.Nightlife,
        "Kafe və Yemək" to Icons.Filled.LocalCafe,
        "İdman və Aktivlik" to Icons.Filled.SportsVolleyball,
        "Təbiət və Səyahət" to Icons.Filled.Terrain,
        "Mədəniyyət və İncəsənət" to Icons.Filled.Palette,
        "Oyun və Hobbi" to Icons.Filled.Casino,
        "Musiqi" to Icons.Filled.MusicNote,
        "Könüllülük və Sosial" to Icons.Filled.VolunteerActivism,
    )
    val ok = selected.value.size >= XpRules.MIN_INTERESTS

    Column(
        Modifier
            .fillMaxSize()
            .background(Q.background)
            // D-053 fix: insetlər scroll-dan əvvəl + navbar + ime (yuxarıda izah)
            .androidxStatusPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp)
            .imePadding()
    ) {
        Spacer(Modifier.height(18.dp))
        Wordmark(fontSize = 22)
        Spacer(Modifier.height(14.dp))
        Text("Maraqlarını seç", style = T.h1)
        Spacer(Modifier.height(4.dp))
        Text(
            // D-074 (istifadəçi qərarı, 2026-11-07): maraq seçimi LIMITSİZ —
            // köhnə maksimum-8 həddi ləğv olundu; minimum 3 qalır.
            "Ən azı ${XpRules.MIN_INTERESTS} kateqoriya — limit yoxdur, istədiyin qədər seç. " +
                "Bunlar kəşf axınını, match sırasını və bildirişləri müəyyən edir.",
            style = T.subtitle,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            "Seçilib: ${selected.value.size}",
            style = T.bodySmBold,
        )
        Spacer(Modifier.height(14.dp))
        engine.dataSource.rolCategories.forEach { c ->
            val isSel = c in selected.value
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 10.dp)
                    .background(
                        if (isSel) Q.secondary else Q.card,
                        RoundedCornerShape(Q.rLg.dp),
                    )
                    .border(
                        1.4.dp.takeIf { isSel } ?: 1.dp,
                        if (isSel) Q.primaryText else Q.border,
                        RoundedCornerShape(Q.rLg.dp),
                    )
                    .clickable {
                        // D-074: limitsiz — maksimum hədd yoxdur
                        selected.value = if (isSel) selected.value - c else selected.value + c
                    }
                    .padding(horizontal = 14.dp, vertical = 13.dp),
            ) {
                Icon(icons[c] ?: Icons.Filled.Explore, null,
                    tint = if (isSel) Q.primaryText else Q.mutedFg, modifier = Modifier.size(19.dp))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(c, style = T.bodyBold)
                    Spacer(Modifier.height(2.dp))
                    Text(engine.dataSource.rolCategoryHints[c] ?: "", style = T.meta)
                }
                if (isSel) Icon(Icons.Filled.CheckCircle, null, tint = Q.primaryText, modifier = Modifier.size(19.dp))
            }
        }
        Spacer(Modifier.height(8.dp))
        Button(
            onClick = {
                engine.setInterests(selected.value.toList())
                onNext()
            },
            enabled = ok,
            modifier = Modifier.fillMaxWidth().height(52.dp),
            shape = RoundedCornerShape(Q.rPill),
            colors = ButtonDefaults.buttonColors(
                containerColor = Q.primary, contentColor = Q.primaryFg,
                disabledContainerColor = Q.muted, disabledContentColor = Q.mutedFg,
            ),
        ) {
            Text(
                if (ok) "Davam et (${selected.value.size} maraq)"
                else "Ən azı ${XpRules.MIN_INTERESTS} maraq seç",
                style = T.button,
            )
        }
        Spacer(Modifier.height(24.dp))
    }
}

// ───────────────────────── Addım 3: icazələr ─────────────────────────

@Composable
private fun PermissionsStep(engine: AppEngine) {
    // D-129 (direktiv 2026-11-11: „istifadəçidən lokasiya, şəkil, saxlama
    // icazələri al“): SAXTA keçidlər (kartı basanda lokal boolean true edirdi,
    // heç bir sistem dialoqu açılmırdı) → REAL runtime sorğuları.
    // API-uyğun icazə: şəkil = READ_MEDIA_IMAGES (33+) / saxlama =
    // READ_EXTERNAL_STORAGE (<=32); bildiriş yalnız API 33+ runtime-dır.
    val ctx = androidx.compose.ui.platform.LocalContext.current
    fun isGranted(p: String) =
        androidx.core.content.ContextCompat.checkSelfPermission(ctx, p) ==
            android.content.pm.PackageManager.PERMISSION_GRANTED

    val imagePerm =
        if (android.os.Build.VERSION.SDK_INT >= 33) android.Manifest.permission.READ_MEDIA_IMAGES
        else android.Manifest.permission.READ_EXTERNAL_STORAGE
    val notifPerm: String? =
        if (android.os.Build.VERSION.SDK_INT >= 33) android.Manifest.permission.POST_NOTIFICATIONS else null

    var locGranted by rememberSaveable {
        mutableStateOf(
            isGranted(android.Manifest.permission.ACCESS_FINE_LOCATION) ||
                isGranted(android.Manifest.permission.ACCESS_COARSE_LOCATION)
        )
    }
    var imageGranted by rememberSaveable { mutableStateOf(isGranted(imagePerm)) }
    var notifGranted by rememberSaveable { mutableStateOf(notifPerm?.let { isGranted(it) } ?: true) }

    // D-208: MƏCBURİ consent — şərtlər qəbul olunmadan qeydiyyat tamamlanmır
    var consent by rememberSaveable { mutableStateOf(false) }

    val locLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission()
    ) { locGranted = it }
    val imgLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission()
    ) { imageGranted = it }
    val notifLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission()
    ) { notifGranted = it }

    Column(
        Modifier
            .fillMaxSize()
            .background(Q.background)
            // D-053 fix: insetlər scroll-dan əvvəl + navbar + ime (yuxarıda izah)
            .androidxStatusPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp)
            .imePadding()
    ) {
        Spacer(Modifier.height(18.dp))
        Wordmark(fontSize = 22)
        Spacer(Modifier.height(14.dp))
        Text("İcazələr", style = T.h1)
        Spacer(Modifier.height(4.dp))
        Text("Hamısı istəyə bağlıdır — rədd etsən də tətbiq işləməyə davam edir.", style = T.subtitle)
        Spacer(Modifier.height(18.dp))
        PermCard(Icons.Filled.LocationOn, "Məkan",
            "Yaxınlıq üçün · „tətbiq istifadə olunarkən”\nDəqiq koordinat yalnız sənə görünür, başqalarına ~məsafə.",
            locGranted) { locLauncher.launch(android.Manifest.permission.ACCESS_FINE_LOCATION) }
        PermCard(Icons.Filled.PhotoLibrary, "Şəkil və saxlama",
            "Profil şəkli və tədbir fotoları üçün qalereya girişi.\nBeta mərhələsində brend şəkil dəsti ilə davam edir.",
            imageGranted) { imgLauncher.launch(imagePerm) }
        PermCard(Icons.Filled.Notifications, "Bildirişlər",
            "Match, mesaj, xatırlatma və rezerv yenilikləri (FCM).",
            notifGranted) {
            if (notifPerm != null) notifLauncher.launch(notifPerm) else notifGranted = true
        }
        Spacer(Modifier.height(16.dp))
        CommunityBanner(
            icon = Icons.Filled.EmojiEvents,
            title = "Hazırsan!",
            subtitle = "Qeydiyyatı tamamladıqda +${XpRules.REGISTRATION_XP} Qoşa Coin qazanacaqsan. " +
                "Sonra profilini 100% doldurub əlavə +${XpRules.PROFILE_COMPLETE_XP} Qoşa Coin qazana bilərsən.",
        )

        // ── D-208 (Loop 16, sahib direktivi): HÜQUQİ ŞƏFFAFLIQ ──
        // „Yeni istifadəçi qeydiyyatı prosesinə məxfilik siyasəti və istifadə
        // şərtlərini əks etdirən xüsusi bölmə: qısa xülasə + 'Daha ətraflı
        // oxumaq üçün' linki + MƏCBURİ checkbox. Təsdiqsiz qeydiyyat
        // tamamlanmır.“ (GDPR/Play opt-in tələbi)
        Spacer(Modifier.height(16.dp))
        var showTerms by remember { mutableStateOf(false) }
        Column(
            Modifier
                .fillMaxWidth()
                .background(Q.card, RoundedCornerShape(Q.rLg.dp))
                .border(1.dp, Q.border, RoundedCornerShape(Q.rLg.dp))
                .padding(14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.PrivacyTip, null, tint = Q.primaryText, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Məxfilik və istifadə şərtləri", style = T.h3)
            }
            Spacer(Modifier.height(8.dp))
            az.qoshul.app.core.ui.termsSummaryLines().forEach { line ->
                Row(Modifier.padding(vertical = 3.dp)) {
                    Text("•  ", style = T.chipXs.copy(color = Q.primaryText))
                    Text(line, style = T.chipXs.copy(color = Q.mutedFg))
                }
            }
            Spacer(Modifier.height(10.dp))
            androidx.compose.material3.TextButton(
                onClick = { showTerms = true },
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 4.dp),
            ) {
                Text("Daha ətraflı oxumaq üçün →", style = T.chipXs.copy(color = Q.primaryText))
            }
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                androidx.compose.material3.Checkbox(
                    checked = consent,
                    onCheckedChange = { consent = it },
                )
                Text(
                    "Şərtləri oxudum və qəbul edirəm (məcburi)",
                    style = T.chipXs,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        if (showTerms) {
            androidx.compose.material3.AlertDialog(
                onDismissRequest = { showTerms = false },
                title = { Text("Şərtlər və məxfilik") },
                // D-209: vahid hüquqi mənbə — Ayarlar ilə EYNİ TermsContent
                text = { az.qoshul.app.core.ui.TermsContent() },
                confirmButton = {
                    androidx.compose.material3.TextButton(
                        onClick = { showTerms = false },
                    ) { Text("Bağla", style = T.button) }
                },
            )
        }

        Spacer(Modifier.height(10.dp))
        Button(
            onClick = { engine.finishOnboarding() },
            // D-208: MƏCBURİ consent — təsdiq yoxdursa qeydiyyat tamamlanmır
            enabled = consent,
            modifier = Modifier.fillMaxWidth().height(52.dp),
            shape = RoundedCornerShape(Q.rPill),
            colors = ButtonDefaults.buttonColors(
                containerColor = Q.primary,
                contentColor = Q.primaryFg,
                disabledContainerColor = Q.muted,
                disabledContentColor = Q.mutedFg,
            ),
        ) { Text("Qoshula başla", style = T.button) }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun PermCard(
    icon: ImageVector, title: String, subtitle: String,
    granted: Boolean, onAsk: () -> Unit,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(bottom = 12.dp)
            .background(Q.card, RoundedCornerShape(Q.rLg.dp))
            .border(
                1.4.dp.takeIf { granted } ?: 1.dp,
                if (granted) Q.primaryText else Q.border,
                RoundedCornerShape(Q.rLg.dp),
            )
            .padding(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(44.dp).background(
                    if (granted) Q.secondary else Q.muted,
                    RoundedCornerShape(Q.rMd.dp),
                ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, null, tint = if (granted) Q.primaryText else Q.mutedFg, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = T.h3)
                Spacer(Modifier.height(4.dp))
                Text(subtitle, style = T.chipXs.copy(color = Q.mutedFg))
            }
            if (granted) {
                Icon(Icons.Filled.CheckCircle, null, tint = Q.primaryText, modifier = Modifier.size(22.dp))
            } else {
                TextButton(onClick = onAsk) { Text("İcazə ver", style = T.button) }
            }
        }
    }
}

/** Material3 DatePicker — doğum tarixi seçimi (18+ yoxlaması AppEngine-də). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BirthDatePicker(
    initial: LocalDate?,
    onPick: (LocalDate) -> Unit,
    onDismiss: () -> Unit,
) {
    val state = rememberDatePickerState(
        initialSelectedDateMillis = initial?.atStartOfDay(java.time.ZoneOffset.UTC)
            ?.toInstant()?.toEpochMilli()
            ?: java.time.LocalDate.of(2004, 1, 15)
                .atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli(),
        selectableDates = object : androidx.compose.material3.SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long): Boolean {
                return utcTimeMillis <= System.currentTimeMillis()
            }
        },
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = {
                state.selectedDateMillis?.let { ms ->
                    onPick(
                        java.time.Instant.ofEpochMilli(ms)
                            .atZone(java.time.ZoneOffset.UTC).toLocalDate()
                    )
                } ?: onDismiss()
            }) { Text("Seç", style = T.button) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Ləğv et", style = T.button) } },
    ) {
        DatePicker(state = state)
    }
}

// ═══════════════════ Addım 3: şəhər / status / təhsil-iş (0009) ═══════════════════

/** Seçim çipi — şəhər/status/qrup kimi qısa seçimlər üçün (InterestsStep kartı kiçik variantı). */
@Composable
private fun PickChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .padding(end = 8.dp, bottom = 8.dp)
            .background(
                if (selected) Q.secondary else Q.card,
                RoundedCornerShape(Q.rPill),
            )
            .border(1.dp, if (selected) Q.primaryText else Q.border, RoundedCornerShape(Q.rPill))
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        if (selected) {
            Icon(Icons.Filled.Check, null, tint = Q.primaryText, modifier = Modifier.size(14.dp))
            Spacer(Modifier.width(4.dp))
        }
        Text(label, style = T.chipXs.copy(fontWeight = FontWeight.W600))
    }
}

@Composable
private fun OnbStepScaffold(title: String, subtitle: String, content: @Composable () -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .background(Q.background)
            .androidxStatusPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp)
            .imePadding()
    ) {
        Spacer(Modifier.height(18.dp))
        Wordmark(fontSize = 22)
        Spacer(Modifier.height(14.dp))
        Text(title, style = T.h1)
        Spacer(Modifier.height(4.dp))
        Text(subtitle, style = T.subtitle)
        Spacer(Modifier.height(18.dp))
        content()
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun AboutStep(engine: AppEngine, onNext: () -> Unit) {
    val st by engine.state.collectAsStateWithLifecycle()
    var city by rememberSaveable(st.city) { mutableStateOf(st.city) }
    var status by rememberSaveable(st.status) { mutableStateOf(st.status) }
    var university by rememberSaveable(st.university) { mutableStateOf(st.university) }
    var workField by rememberSaveable(st.workField) { mutableStateOf(st.workField) }
    val ok = city.isNotBlank() && status.isNotBlank()
    val studyStatus = status in listOf("school", "student")
    val workStatus = status in listOf("working", "job_seeking", "entrepreneur", "freelancer")

    OnbStepScaffold(
        "Səni harada tapaq?",
        "Şəhərin və məşğuliyyətin — doğru insanları və tədbirləri göstərməyimiz üçün lazımdır.",
    ) {
        FormFieldX("Şəhər") {
            Column {
                engine.dataSource.cities.forEach { c ->
                    PickChip(c.name, city == c.name) { city = if (city == c.name) "" else c.name }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        FormFieldX("Status") {
            Column {
                engine.dataSource.statuses.forEach { s ->
                    PickChip(engine.statusLabel(s), status == s) { status = if (status == s) "" else s }
                }
            }
        }
        if (studyStatus) {
            Spacer(Modifier.height(10.dp))
            FormFieldX("Universitet") {
                Column {
                    engine.dataSource.universities.forEach { u ->
                        PickChip(u, university == u) { university = if (university == u) "" else u }
                    }
                }
            }
        }
        if (workStatus) {
            Spacer(Modifier.height(10.dp))
            FormFieldX("İş sahəsi") {
                QoshulTextField(
                    value = workField,
                    onValueChange = { if (it.length <= 60) workField = it },
                    hint = "Məs: marketinq, mühasibatlıq, IT…",
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        Button(
            onClick = {
                engine.setCity(city)
                engine.setStatus(status)
                engine.setUniversity(if (studyStatus) university else "")
                engine.setWorkField(if (workStatus) workField else "")
                onNext()
            },
            enabled = ok,
            modifier = Modifier.fillMaxWidth().height(52.dp),
            shape = RoundedCornerShape(Q.rPill),
            colors = ButtonDefaults.buttonColors(
                containerColor = Q.primary, contentColor = Q.primaryFg,
                disabledContainerColor = Q.muted, disabledContentColor = Q.mutedFg,
            ),
        ) {
            Text(if (ok) "Davam et" else "Şəhər və status seç", style = T.button)
        }
    }
}

// ═══════════════════ Addım 4: dillər (0009) ═══════════════════

@Composable
private fun LanguagesStep(engine: AppEngine, onNext: () -> Unit) {
    val st by engine.state.collectAsStateWithLifecycle()
    // DB „Dil (Səviyyə)“ formatı — ProfileEditScreen ilə eyni; saveable
    // dəst (Bundle-uyğun — LinkedHashMap yox)
    val selected = rememberSaveable(st.languages) {
        mutableStateOf(
            st.languages.filter { it.isNotBlank() }.toSet()
        )
    }
    fun langOf(entry: String) = entry.substringBefore(" (")
    fun lvlOf(entry: String) = entry.substringAfter(" (", "Ana dili").removeSuffix(")")
    val levels = listOf("Başlanğıc", "Orta", "Yaxşı", "Ana dili")
    val ok = selected.value.isNotEmpty()

    OnbStepScaffold(
        "Hansı dillərdə danışırsan?",
        "Dil ortaqları ən yaxşı tanışlıq səbəbidir — səviyyəni də seç (DB „Dil (Səviyyə)“ formatında saxlanılır).",
    ) {
        FormFieldX("Dillər") {
            Column {
                engine.dataSource.languageOptions.forEach { lang ->
                    // Loop 17: any + firstOrNull (İKİ skan) → tək firstOrNull
                    val entry = selected.value.firstOrNull { langOf(it) == lang }
                    val isSel = entry != null
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp)
                            .background(
                                if (isSel) Q.secondary else Q.card,
                                RoundedCornerShape(Q.rLg.dp),
                            )
                            .border(1.dp, if (isSel) Q.primaryText else Q.border, RoundedCornerShape(Q.rLg.dp))
                            .clickable {
                                selected.value = if (isSel) selected.value.filterNot { langOf(it) == lang }.toSet()
                                else selected.value + "$lang (Ana dili)"
                            }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(lang, style = T.bodyBold, modifier = Modifier.weight(1f))
                            if (isSel) Icon(Icons.Filled.CheckCircle, null, tint = Q.primaryText, modifier = Modifier.size(18.dp))
                        }
                        if (isSel && entry != null) {
                            Spacer(Modifier.height(6.dp))
                            Row {
                                levels.forEach { lvl ->
                                    PickChip(lvl, lvlOf(entry) == lvl) {
                                        selected.value = selected.value.filterNot { langOf(it) == lang }.toSet() +
                                            setOf("$lang ($lvl)")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        Button(
            onClick = {
                engine.setLanguages(selected.value.toList())
                onNext()
            },
            enabled = ok,
            modifier = Modifier.fillMaxWidth().height(52.dp),
            shape = RoundedCornerShape(Q.rPill),
            colors = ButtonDefaults.buttonColors(
                containerColor = Q.primary, contentColor = Q.primaryFg,
                disabledContainerColor = Q.muted, disabledContentColor = Q.mutedFg,
            ),
        ) {
            Text(if (ok) "Davam et (${selected.value.size} dil)" else "Ən azı bir dil seç", style = T.button)
        }
    }
}

// ═══════════════════ Addım 5: hədəflər (0009) ═══════════════════

@Composable
private fun GoalsStep(engine: AppEngine, onNext: () -> Unit) {
    val st by engine.state.collectAsStateWithLifecycle()
    var selected by rememberSaveable(st.goals) { mutableStateOf(st.goals.toSet()) }
    val ok = selected.isNotEmpty()

    OnbStepScaffold(
        "Qoşul-dan nə gözləyirsən?",
        "Hədəflərin axtarış sırasını və tövsiyələri müəyyən edir — bir neçəsini seçə bilərsən.",
    ) {
        FormFieldX("Hədəflər") {
            Column {
                engine.dataSource.goals.forEach { g ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp)
                            .background(
                                if (g in selected) Q.secondary else Q.card,
                                RoundedCornerShape(Q.rLg.dp),
                            )
                            .border(1.dp, if (g in selected) Q.primaryText else Q.border, RoundedCornerShape(Q.rLg.dp))
                            .clickable { selected = if (g in selected) selected - g else selected + g }
                            .padding(horizontal = 14.dp, vertical = 13.dp),
                    ) {
                        Icon(Icons.Filled.EmojiEvents, null,
                            tint = if (g in selected) Q.primaryText else Q.mutedFg, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(12.dp))
                        Text(g, style = T.body, modifier = Modifier.weight(1f))
                        if (g in selected) Icon(Icons.Filled.CheckCircle, null, tint = Q.primaryText, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        Button(
            onClick = { engine.setGoals(selected.toList()); onNext() },
            enabled = ok,
            modifier = Modifier.fillMaxWidth().height(52.dp),
            shape = RoundedCornerShape(Q.rPill),
            colors = ButtonDefaults.buttonColors(
                containerColor = Q.primary, contentColor = Q.primaryFg,
                disabledContainerColor = Q.muted, disabledContentColor = Q.mutedFg,
            ),
        ) {
            Text(if (ok) "Davam et (${selected.size} hədəf)" else "Ən azı bir hədəf seç", style = T.button)
        }
    }
}

// ═══════════════════ Addım 6: şəxsiyyət testi — sürətli (0009) ═══════════════════

/**
 * Sürətli 12 suallıq versiya (hər 5-ci sual — 5 ölcü bərabər örtülür; tam
 * 60 suallıq test profildə qalır — D-155). Nəticə serverdə personality
 * jsonb-ə yazılır (computeResult — PersonalityQuizScreen ilə eyni funksiya).
 */
@Composable
private fun PersonalityStep(engine: AppEngine, onNext: () -> Unit) {
    // Loop 17: sual dəsti bir dəfə yadda saxlanılır (əvvəl hər
    // recomposition-da yenidən filterIndexed yığılırdı)
    val questions = remember {
        engine.dataSource.personalityQuestions
            .filterIndexed { i, _ -> i % 5 == 0 }
            .take(12)
    }
    val traitLabels = engine.dataSource.traitLabels
    var q by rememberSaveable { mutableStateOf(-1) }
    // Loop 18: SnapshotStateList Bundle-ə yazıla BİLMİR (Parcelable/
    // Serializable deyil) — fırlanma/proses-ölümü save zamanı crash.
    // listSaver: Bundle-yazıla bilən sadə siyahı ⇄ state list.
    val answers = rememberSaveable(
        saver = androidx.compose.runtime.saveable.listSaver<androidx.compose.runtime.snapshots.SnapshotStateList<Int>, Int>(
            save = { it.toList() },
            restore = { it.toMutableStateList() },
        ),
    ) { mutableStateListOf<Int>() }

    fun next() {
        if (q < questions.size) q += 1
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(Q.background)
            .androidxStatusPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp)
    ) {
        Spacer(Modifier.height(18.dp))
        Wordmark(fontSize = 22)
        Spacer(Modifier.height(14.dp))
        if (q < 0) {
            Text("Şəxsiyyət testi", style = T.h1)
            Spacer(Modifier.height(4.dp))
            Text(
                "12 sual — təxminən 1 dəqiqə. 5 ölçü: " +
                    traitLabels.values.joinToString(", ") + ". Nəticən uyğun insanları tapmağımıza kömək edir.",
                style = T.subtitle,
            )
            Spacer(Modifier.height(18.dp))
            traitLabels.values.forEach { tr ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
                        .background(Q.card, RoundedCornerShape(Q.rLg.dp))
                        .border(1.dp, Q.border, RoundedCornerShape(Q.rLg.dp))
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                ) {
                    Icon(Icons.Filled.Psychology, null, tint = Q.primaryText, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(12.dp))
                    Text(tr, style = T.body)
                }
            }
            Spacer(Modifier.height(14.dp))
            Button(
                onClick = { q = 0; answers.clear() },
                modifier = Modifier.fillMaxWidth().height(52.dp),
                shape = RoundedCornerShape(Q.rPill),
                colors = ButtonDefaults.buttonColors(containerColor = Q.primary, contentColor = Q.primaryFg),
            ) { Text("Testə başla", style = T.button) }
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = { onNext() },
                modifier = Modifier.fillMaxWidth().height(44.dp),
                shape = RoundedCornerShape(Q.rPill),
                colors = ButtonDefaults.buttonColors(containerColor = Q.card, contentColor = Q.foreground),
            ) { Text("Sonra keç", style = T.button) }
        } else if (q < questions.size) {
            val (text, _) = questions[q]
            Text("${q + 1}/${questions.size}", style = T.button.copy(color = Q.primaryText, fontWeight = FontWeight.W800))
            Spacer(Modifier.height(10.dp))
            Text(text, style = T.statSm.copy(fontWeight = FontWeight.W800))
            Spacer(Modifier.height(22.dp))
            listOf("Razıyam" to 2, "Qismən" to 1, "Razı deyiləm" to 0).forEach { (label, score) ->
                OutlinedButton(
                    onClick = { answers.add(score); next() },
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.outlinedButtonColors(containerColor = Q.card, contentColor = Q.foreground),
                    border = androidx.compose.foundation.BorderStroke(1.5.dp, Q.border),
                ) { Text(label, style = T.button.copy(fontWeight = FontWeight.W600)) }
                Spacer(Modifier.height(12.dp))
            }
        } else {
            // nəticə bir dəfə hesablanır; saxlama LaunchedEffect-də (yan
            // təsirsiz kompozisiya — setPersonality RPC + XP mükafatı)
            val result = remember { computeResult(questions, answers.toList(), traitLabels) }
            androidx.compose.runtime.LaunchedEffect(result) { engine.setPersonality(result) }
            Text("Test tamamlandı!", style = T.h1)
            Spacer(Modifier.height(4.dp))
            Text("Nəticən profildə saxlanıldı — istədiyin vaxt tam 60 suallıq versiyanı profildən keçə bilərsən.", style = T.subtitle)
            Spacer(Modifier.height(18.dp))
            result.traits.forEach { (tr, pct) ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp)
                        .background(Q.card, RoundedCornerShape(Q.rLg.dp))
                        .border(1.dp, Q.border, RoundedCornerShape(Q.rLg.dp))
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                ) {
                    Text(traitLabels[tr] ?: tr, style = T.body, modifier = Modifier.weight(1f))
                    Text("%$pct", style = T.bodyBold.copy(color = Q.primaryText))
                }
            }
            Spacer(Modifier.height(14.dp))
            Button(
                onClick = { onNext() },
                modifier = Modifier.fillMaxWidth().height(52.dp),
                shape = RoundedCornerShape(Q.rPill),
                colors = ButtonDefaults.buttonColors(containerColor = Q.primary, contentColor = Q.primaryFg),
            ) { Text("Davam et", style = T.button) }
        }
        Spacer(Modifier.height(24.dp))
    }
}

// ═══════════════════ Addım 7: üstünlüklər (0009) ═══════════════════

@Composable
private fun PreferencesStep(engine: AppEngine, onNext: () -> Unit) {
    val st by engine.state.collectAsStateWithLifecycle()
    var availability by rememberSaveable(st.availability) { mutableStateOf(st.availability.toSet()) }
    var groupSize by rememberSaveable(st.groupSize) { mutableStateOf(st.groupSize) }
    var budget by rememberSaveable(st.budget) { mutableStateOf(st.budget) }
    val ok = availability.isNotEmpty()

    OnbStepScaffold(
        "Nə vaxt, necə?",
        "Müsaitliyin və üstünlüklərin — tədbir tövsiyələri və qrup tapmaq üçün.",
    ) {
        FormFieldX("Nə vaxt müsait olursan?") {
            Column {
                engine.dataSource.availabilityOptions.forEach { a ->
                    PickChip(a, a in availability) {
                        availability = if (a in availability) availability - a else availability + a
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        FormFieldX("Qrup ölçüsü") {
            Column {
                engine.dataSource.groupSizes.forEach { g ->
                    PickChip(g, groupSize == g) { groupSize = if (groupSize == g) "" else g }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        FormFieldX("Büdcə") {
            Column {
                engine.dataSource.budgets.forEach { b ->
                    PickChip(b, budget == b) { budget = if (budget == b) "" else b }
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        Button(
            onClick = {
                engine.setAvailability(availability.toList())
                engine.setGroupSize(groupSize)
                engine.setBudget(budget)
                onNext()
            },
            enabled = ok,
            modifier = Modifier.fillMaxWidth().height(52.dp),
            shape = RoundedCornerShape(Q.rPill),
            colors = ButtonDefaults.buttonColors(
                containerColor = Q.primary, contentColor = Q.primaryFg,
                disabledContainerColor = Q.muted, disabledContentColor = Q.mutedFg,
            ),
        ) {
            Text(if (ok) "Davam et" else "Müsaitliyini seç", style = T.button)
        }
    }
}
