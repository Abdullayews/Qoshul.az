package az.qoshul.app.features.map

import android.os.Build
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Hiking
import androidx.compose.material.icons.filled.LocalCafe
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Circle
import androidx.compose.material.icons.filled.NearMe
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.Park
import androidx.compose.material.icons.filled.Percent
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.LocationOff
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.SportsVolleyball
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import az.qoshul.app.BuildConfig
import az.qoshul.app.core.engine.AppEngine
import az.qoshul.app.core.location.QoshulLocation
import kotlinx.coroutines.launch
import az.qoshul.app.core.glass.GlassPill
import az.qoshul.app.core.glass.GlassSurface
import az.qoshul.app.core.model.MapVisibility
import az.qoshul.app.core.model.Partner
import az.qoshul.app.core.theme.Q
import az.qoshul.app.core.model.QoshulEvent
import az.qoshul.app.core.theme.T
import az.qoshul.app.core.motion.pressable
import az.qoshul.app.core.motion.scaleTap
import az.qoshul.app.core.ui.MapFocusState
import az.qoshul.app.core.ui.SelectBoxTrigger
import az.qoshul.app.core.ui.PickHostOverlay
import az.qoshul.app.core.ui.PickOption
import az.qoshul.app.core.ui.pickAnchor
import az.qoshul.app.core.ui.pickHost
import az.qoshul.app.core.ui.rememberPickHostState
import az.qoshul.app.core.ui.NavState
import az.qoshul.app.core.ui.Route
import az.qoshul.app.core.ui.imagePaint
import az.qoshul.app.features.events.EventDetailSheet
import az.qoshul.app.features.venues.ReserveSheet

/**
 * Xəritə tabı (ROL TAB 2, D-027/D-030/D-048): pinlər + filtr + alt kart.
 *
 * D-108 (v0.39.0, direktif 2026-11-09: „map da google sdk keçmək üçün
 * hazırlaş“): kanvas BACKEND-SEÇİLƏNDir — MapScreen özü yalnız məlumat
 * (pinlər, filtrlər, seçim) və xromu (filtr paneli, sayğac, alt kart)
 * saxlayır; tile səthini çəkən kanvas BuildConfig.MAP_BACKEND ilə seçilir.
 * Pin modeli (MapPins.kt) backend-agnostikdir — hər iki kanvas eyni
 * siyahını render edir.
 *
 * D-109 (v0.40.0, direktif 2026-11-09: „google ilə dəyişdirib“): GOOGLE
 * ƏSAS backenddir — default MAP_BACKEND=google (local.properties/env);
 * açar (MAPS_API_KEY → BuildConfig.MAPS_KEY_PRESENT) olanda
 * GoogleMapCanvas (maps-compose 9.0.1, MarkerComposable pin dili),
 * açarsızda maplibre fallback (D-048 açarsız OpenFreeMap). Seçim məntiqi
 * resolveMapBackend (MapPins.kt) saf funksiyasındadır.
 *
 * Pinlər (D-027 görünüş rejimi): məkan = yaşal dot + storefront qlifi,
 * tədbir = narıncı dot + təqvim qlifi, insan = adın baş hərfi. Seçim
 * halosu, boş toxunma = seçimi buraxır.
 */
@Composable
fun MapScreen(engine: AppEngine, nav: NavState, focus: MapFocusState) {
    val st by engine.state.collectAsStateWithLifecycle()
    // Loop 25 (benchmark review D): tab keçidi MapScreen-i dispose edir —
    // filtrlər saveable (istifadəçi seçimi itmir)
    var category by rememberSaveable { mutableStateOf("Hamısı") }
    // §4.3 (Green Campus spec): məsafə — dəqiq 1/3/5/10 km + „Hər yerdə“
    // (null). Real Haversine məsafəsi gözlənilir (aşağıda myLat/myLng ilə).
    var distanceKm by rememberSaveable { mutableStateOf<Int?>(10) }
    // §4.3: xəritə kontrol düymələri filtri FİKSLƏRİLMİŞ koordinatda YOX —
    // filtr konteynerinin ÖLÇÜLMÜŞ hündürlüyünə görə dinamik yerləşir.
    var filterHeightDp by remember { mutableStateOf(150.dp) }
    // §4.3: onGloballyPositioned lambda-sı non-composabledir — sıxlıq
    // qabaqcadan tutulur.
    val measuredDensity = LocalDensity.current
    var openNow by remember { mutableStateOf(false) }
    // V0.104.2: insan filtrİ — 0=Hamını gör, 1=Yalnız onlayn (0038 real
    // presence), 2=Yalnız dostlarım; + görünürlük açarı
    var peopleFilter by remember { mutableIntStateOf(0) }
    var withDiscount by remember { mutableStateOf(false) }
    // D-155 (master-spec §8): müstəqil lay sistemi — İnsanlar/Hadisələr/Məkanlar.
    // Sadə məsafə filtrindən çıxarılaraq 3 ana laya ayrılır; Məkanlar layı
    // aktiv olanda sürətli alt-filtrlər (İndi açıqdır / Endirim var) açılır.
    // D-206 (Loop 16, sahib direktivi): ÇOXSEÇİMLİ — istifadəçi eyni anda
    // həm İnsanlar, həm Hadisələr, həm də Məkanlar seçə bilər. Boş dəst =
    // hamısı görünür (köhnə „Hamısı“ mənası — Organic Maps/OsmAnd POI
    // multi-select patterni: araşdırma ≥5 layihə, Loop 16).
    var layers by remember { mutableStateOf(emptySet<MapLayer>()) }
    var selected by remember { mutableStateOf<MapPin?>(null) }
    var reserveVenue by remember { mutableStateOf<Partner?>(null) }
    var detailEvent by remember { mutableStateOf<QoshulEvent?>(null) }
    var pendingCamera by remember { mutableStateOf<Pair<Double, Double>?>(null) }
    // D-184 (Loop 3): İZLƏMƏ REJİMİ — „Mənim yerimə get“ basılınca
    // true; istifadəçi xəritəni jestlə hərəkət etdirincə kanvaslar
    // onUserGesture çağırır → false (izləmə dayanır). Növbəti „mənim
    // yerim“ basqısı yenidən aktivləşdirir.
    var followMe by remember { mutableStateOf(false) }
    // D-089: xəritə filtr pick host-u (kateqoriya + məsafə panelləri)
    val pickHost = rememberPickHostState()
    val hour = remember { engine.now().hour } // A2: vahid clock

    // D-129 (direktiv 2026-11-11: „istifadəçidən lokasiya, şəkil, saxlama
    // icazələri al“): xəritə ilk dəfə açılanda (SESSİYA başına bir dəfə —
    // bayraq MapFocusState-də, tab keçidlərində ölmür) lokasiya icazəsi
    // istənilir — yaxınlıq pinləri/məsafə filtrləri üçün. Rədd → seçilmiş
    // şəhərin mərkəzi ilə davam (mövcud demo davranışı dəyişmir).
    val locCtx = androidx.compose.ui.platform.LocalContext.current

    // M2 (audit v0.49): icazə dialoqundan qayıdış recompose TETİKLƏYİR —
    // launcher callback-i (əvvəl boş idi) permission GRANTED halında
    // locateRequest sayğacını artırır → aşağıdakı LaunchedEffect yenidən
    // işə düşür və fix dərhal alınır (əvvəl "Allow" basanda heç nə olmurdı).
    var locateRequest by remember { mutableStateOf(0) }
    // D-193: icazə VERİLDİKDƏN dərhal sonra GPS söndürüülübsə ANDROID sistem
    // paneli (Settings.Panel.ACTION_LOCATION) açılır — „sözlə yox, androiddən“
    // (sahib direktivi). Sessiya başına bir dəfə.
    var locationServicesAsked by rememberSaveable { mutableStateOf(false) }
    val locLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            locateRequest++
            if (!locationServicesAsked &&
                !QoshulLocation.isLocationEnabled(locCtx) &&
                QoshulLocation.requestEnableLocationServices(locCtx)
            ) {
                locationServicesAsked = true
            }
        }
    }
    if (!focus.locationPermissionAsked &&
        android.content.pm.PackageManager.PERMISSION_GRANTED !=
        androidx.core.content.ContextCompat.checkSelfPermission(
            locCtx, android.Manifest.permission.ACCESS_FINE_LOCATION
        )
    ) {
        androidx.compose.runtime.LaunchedEffect(Unit) {
            focus.locationPermissionAsked = true
            locLauncher.launch(android.Manifest.permission.ACCESS_FINE_LOCATION)
        }
    }

    // U1.1 (UI-03 pattern): seçilmiş pinin alt kartı açıqdırsa GERİ kartı
    // bağlayır (app-i yox). PickHost overlay (D-089) öz BackHandler-ini
    // qoyur — içdə olduğu üçün (innermost) üstünlük onundur.
    BackHandler(enabled = selected != null) { selected = null }

    // D-143 (direktiv 2026-11-14: „istifadəçi lokasiyası mock data ola
    // bilməz“): „mənim yerim“ dotu real telefon lokasiyasındandır —
    // QoshulLocation (framework LocationManager, mock fix RƏDD). Fix
    // yoxdursa seçilmiş şəhərin mərkəzi ilə davam (əvvəlki demo dəyəri
    // FALLBACK kimi qalır — kamera buna uçmur, yalnız dot kənar halda).
    var myRealLat by rememberSaveable { mutableStateOf<Double?>(null) }
    var myRealLng by rememberSaveable { mutableStateOf<Double?>(null) }
    var locating by remember { mutableStateOf(false) }
    // G.2 (D-170): dəqiqlik dairəsi + istiqamət + stale izləmə
    var myAccuracyM by remember { mutableStateOf<Float?>(null) }
    var myBearing by remember { mutableStateOf<Float?>(null) }
    var myFixAtMs by remember { mutableStateOf<Long?>(null) }
    var myFixStale by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    // İcazə verilibsə fix al — bir dəfəlik (locateRequest açılışda 0-dır,
    // yalnız icazə YENİ verildikdə artır; myRealLat qoruyur: tab keçidlə-
    // rində təkrar GPS dinləməsi YOX — M2-nin ikinci yarısı).
    // P0.1 (D-182): (1) lokasiya XİDMƏTLƏRİ söndürüülübsə istifadəçi
    // ayarlara yönlənir (gpsOff chip); (2) axtarış gedişatı UI-da görünür
    // ("Dəqiq mövqe axtarılır…" — locating=true ikən); (3) locateOnce
    // artıq yalnız təsdiqlənmiş fix (mock rədd + <=20m + 10s təzə) qaytarır.
    var gpsOff by remember { mutableStateOf(false) }
    LaunchedEffect(locateRequest) {
        if (myRealLat == null && QoshulLocation.hasPermission(locCtx)) {
            gpsOff = !QoshulLocation.isLocationEnabled(locCtx)
            // D-193: icazə VAR, xidmət BAĞLI → sistem panelini BİR DƏFƏ istə
            if (gpsOff && !locationServicesAsked &&
                QoshulLocation.requestEnableLocationServices(locCtx)
            ) {
                locationServicesAsked = true
            }
            if (!gpsOff) {
                locating = true
                when (val r = QoshulLocation.locateOnce(locCtx)) {
                    is QoshulLocation.LocateResult.Found -> {
                        myRealLat = r.lat; myRealLng = r.lng
                    }
                    else -> Unit // fallback ilə davam (aşagıda myLat/myLng)
                }
                locating = false
            }
        }
    }

    // BUG-FIX (istifadəçi hesabatı: „lokasiya açıq olsa da ‚Lokasiya
    // söndürülüb‘ görünür“): gpsOff BİR DƏFƏ true olanda heç vaxt
    // yenidən yoxlanmırdı — istifadəçi xidməti yandırdıqdan sonra da çip
    // qalırdı. ON_RESUME-da (ayarlardan qayıdış) yenidən yoxlanılır;
    // xidmət açıqdırsa və fix hələ yoxdursa axtarış DA başlayır.
    val mapLifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    androidx.compose.runtime.DisposableEffect(mapLifecycleOwner) {
        val obs = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME &&
                QoshulLocation.hasPermission(locCtx)
            ) {
                val nowOn = QoshulLocation.isLocationEnabled(locCtx)
                if (gpsOff && nowOn && !locating) {
                    gpsOff = false
                    locating = true
                    scope.launch {
                        when (val r = QoshulLocation.locateOnce(locCtx)) {
                            is QoshulLocation.LocateResult.Found -> {
                                myRealLat = r.lat; myRealLng = r.lng
                            }
                            else -> Unit
                        }
                        locating = false
                    }
                } else {
                    gpsOff = !nowOn
                }
            }
        }
        mapLifecycleOwner.lifecycle.addObserver(obs)
        onDispose { mapLifecycleOwner.lifecycle.removeObserver(obs) }
    }

    // G.1 (D-170, Snapchat məntiqi): DAVAMLI lokasiya axını — dəqiqlik
    // filtri (<=20m, D-189), hərəkət yumşaltması (≥15m), throttle (4s). Hər
    // qəbul edilən fix: (1) xəritə dotu yenilənir + dəqiqlik/bearing
    // state-i; (2) LocationUpdateIntent → update_location (serverdə
    // yaxınlıq sorğuları üçün). Mock fix-lər axında RƏDD olunur (G.4).
    // D-193: İLK DƏQİQ fix gələn kimi kamera avtomatik istifadəçiyə uçur
    // (followMe) — mərkəz düyməsi gözlənilmir (sahib direktivi). DB yazması
    // (update_location) MainActivity-də APP-WIDE aparılır.
    var autoFlew by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (QoshulLocation.hasPermission(locCtx)) {
            QoshulLocation.locationStream(locCtx).collect { fix ->
                myRealLat = fix.lat; myRealLng = fix.lng
                myAccuracyM = fix.accuracyM
                myBearing = fix.bearing
                myFixAtMs = fix.atMs
                myFixStale = false
                // real fix gəlir → xidmət AÇIQDIR, köhnə gpsOff ləğv
                if (gpsOff) gpsOff = false
                if (!autoFlew) {
                    autoFlew = true
                    pendingCamera = fix.lng to fix.lat
                    followMe = true
                }
            }
        }
    }

    // G.2: stale izləmə — 30 s yeni fix gəlməyəndə dairə/istiqamət
    // gizlədilir (nöqtə QALIR, köhnə dəqiqlik göstərilmir).
    // D-180 BUG-FİX: əvvəlki LaunchedEffect(myFixAtMs) yalnız fix VAXTI
    // dəyişəndə yenidən başlayırdı — GPS modulu eyni `location.time`-ı
    // göndərirdisə (bir çox cihazda bearing/accuracy dəyişir, time xeyir
    // dəyişmir) 30 s-liyə timer ƏVVƏLKİ qalığı ilə qalırdı: dairə həmişə
    // stale görünürdü / heç vaxt stale olmurdu. İndi hər yeni fix state-i
    // (lat/lng/accuracy/bearing/at) dəyişəndə timer SIFIRDAN başlayır.
    LaunchedEffect(myFixAtMs, myAccuracyM, myBearing, myRealLat, myRealLng) {
        if (myFixAtMs != null) {
            kotlinx.coroutines.delay(QoshulLocation.STALE_MS)
            myFixStale = true
        }
    }

    // M1 (audit v0.49): fallback sabit Bakı deyil — SEÇİLƏN ŞƏHƏRİN mərkəzi
    // (istifadəçi Gəncədədirsə dot Gəncədə düşür; şəhər tapılmasa Bakı).
    val cityCenter = remember(st.city) {
        engine.dataSource.findCity(st.city) ?: engine.dataSource.findCity("Bakı")
    }
    val myLat = myRealLat ?: cityCenter?.lat ?: 40.4093
    val myLng = myRealLng ?: cityCenter?.lng ?: 49.8671

    // D-143: „Mənim yerimə get“ həbi — icazə yoxdursa İSTƏYİR (bir dəfə
    // rədd edilibsə sistem dialoqu bir daha avtomatik gəlmir — Settings
    // zənciri lazım olur, amma launcher yenə də soruşur; rədd cavabı
    // boş keçilir və istifadəçi xəritəni normal istifadə edir). İcazə
    // varsa real fix alınıb kameraya uçurulur (mock fix RƏDD olunur —
    // QoshulLocation müdafiəsi).
    // G.3 (D-170): icazə KALICI rədd edilibsə (system dialoq bir daha
    // gəlmir) — istifadəçini tətbiq ayarlarına aparır (permission revokesi
    // oradan edilir). shouldShowRequestPermissionRationale=false + rədd =
    // „bir daha soruşma“ deməkdir.
    val onMyLocation: () -> Unit = {
        if (!QoshulLocation.hasPermission(locCtx)) {
            val pm = locCtx as android.app.Activity
            if (!pm.shouldShowRequestPermissionRationale(
                    android.Manifest.permission.ACCESS_FINE_LOCATION)) {
                // sistem artıq avtomatik soruşmur → AYARLARA keçid yolu
                try {
                    val intent = android.content.Intent(
                        android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        android.net.Uri.parse("package:" + locCtx.packageName))
                    locCtx.startActivity(intent)
                } catch (_: Exception) {
                    locLauncher.launch(android.Manifest.permission.ACCESS_FINE_LOCATION)
                }
            } else {
                locLauncher.launch(android.Manifest.permission.ACCESS_FINE_LOCATION)
            }
        } else if (!locating) {
            // P0.1 (D-182): xidmətlər söndürüülübsə AYARLARA yönləndir —
            // səssiz "Unavailable" yox (istifadəçi nə olduğunu bilməli)
            if (!QoshulLocation.isLocationEnabled(locCtx)) {
                gpsOff = true
                try {
                    locCtx.startActivity(android.content.Intent(
                        android.provider.Settings.ACTION_LOCATION_SOURCE_SETTINGS))
                } catch (_: Exception) { /* ayarlar açılmadı — chip qalır */ }
            } else {
            locating = true
            scope.launch {
                when (val r = QoshulLocation.locateOnce(locCtx)) {
                    is QoshulLocation.LocateResult.Found -> {
                        myRealLat = r.lat; myRealLng = r.lng
                        pendingCamera = r.lng to r.lat
                        // D-184: dəqiq fix → izləmə rejimi BAŞLAYIR (hər
                        // yeni fix-də kamera izləyir, zoom 16; jest → dayanır)
                        followMe = true
                    }
                    // İcazə var, amma fix yoxdur / yalnız mock: kamera
                    // saxta koordinata uçmur — səssizcə fallback dotu qalır
                    else -> Unit
                }
                locating = false
            }
            }
        }
    }

    // — pinlər (filtrlərlə, D-027 görünüş rejimi) —
    // §4.5: smart-cast üçün lokal (distanceKm delegated Int?)
    val maxKm = distanceKm
    val venuePins = engine.partners.filter { v ->
        // Loop 25 (benchmark review D-P0): geo-suz məkanlar (0,0)
        // "okeanda" yığılırdı — yalnız insanlara tətbiq olunurdu
        !(v.lat == 0.0 && v.lng == 0.0) &&
        (st.city.isBlank() || v.city == st.city) && (category == "Hamısı" || v.category == category) &&
            (!openNow || v.isOpenAt(hour)) && (!withDiscount || v.hasDiscount)
    }.map { MapPin.Venue(it) }
    val eventPins = engine.cityEvents.filter {
        // H2 (audit v0.49): tədbir kateqoriyaları QRUP-lardır ("Futbol" →
        // "İdman") — EventsScreen (groupOf) pariteti; əvvəl birbaşa
        // müqayisə "İdman"/"Texnologiya" seçimində hamını süpürürdü.
        (category == "Hamısı" || engine.dataSource.groupOf(it.category) == category) &&
            // §4.5: köhnə `it.distance` serverdən HƏMİŞƏ 0.0 gəlirdi → filtr
            // işləmirdi. İndi REAL Haversine (istifadəçi GPS mövqeyindən).
            // Mövqe məlum deyilsə / „Hər yerdə“ seçilibsə → süzgəcdən keçir.
            (maxKm == null || (myLat != 0.0 && myLng != 0.0 &&
                QoshulLocation.distanceM(myLat, myLng, it.lat, it.lng) / 1000.0 <= maxKm))
    }.map { MapPin.Event(it) }
    // Loop 30 (direktiv 2.1): turların başlanğıc nöqtələri — ləğv edilməyənlər
    val tourPins = st.tours.filter { !it.cancelled }.map { MapPin.Tour(it) }
    // §4.1/§4.5 (Green Campus spec): köhnə `distanceKm = 1.5` hardcode idi
    // (hamısı „~2 km“ göstərirdi). İndi: GPS mövqe varsa REAL Haversine;
    // yoxdursa məsafə GÖSTƏRİLMİR (fake data qadağası — §0).
    val peoplePins = engine.matchCandidates
        .map { p ->
            if (myLat != 0.0 && myLng != 0.0)
                p.copy(distanceKm = QoshulLocation.distanceM(myLat, myLng, p.mapLat, p.mapLng) / 1000.0)
            else p.copy(distanceKm = -1.0)
        }
        .filter { maxKm == null || (it.distanceKm > 0 && it.distanceKm <= maxKm) }
        // D-151 (spec 4.2): bloklanmış istifadəçilər xəritədə görünmür
        // (matchCandidates artıq blok filtri aparır — cəmi 2qat qoruma)
        .filter {
            st.mapVisibility == MapVisibility.EVERYONE ||
                (st.mapVisibility == MapVisibility.FRIENDS && st.friendships[it.id] == "accepted")
        }
        // G.5 (D-170): geo-suz insanlar (0.0, 0.0) xəritədə GÖRÜNMÜR —
        // SupabaseReader belələrini (0,0) ilə yazır; null-island pinləri
        // istifadəçini aldatmalı deyil
        .filter { p -> !(p.mapLat == 0.0 && p.mapLng == 0.0) }
        // V0.104.2 (0038): REAL onlayn filtri — last_seen_min <= 15; dostlar
        // qarşılıqlı accepted. (0.104.1-da presence yox idi və „onlayn“
        // əvəzinə dost filtri işlədirdi — indi hər ikisi də mövcuddur.)
        .filter { p ->
            when (peopleFilter) {
                1 -> p.lastSeenMin != null && p.lastSeenMin <= 15
                2 -> p.id in st.friendships.filterValues { it == "accepted" }
                else -> true
            }
        }
        .map { MapPin.PersonP(it) }
    // D-206: lay filtri ÇOXSEÇİMLİ — seçilən layların BİRLİŞMƏSİ;
    // boş dəst = hamısı (köhnə ALL mənası)
    val pins = buildList {
        if (layerActive(layers, MapLayer.VENUES)) addAll(venuePins)
        if (layerActive(layers, MapLayer.EVENTS)) addAll(eventPins)
        if (layerActive(layers, MapLayer.PEOPLE)) addAll(peoplePins)
        if (layerActive(layers, MapLayer.TOURS)) addAll(tourPins)
    }

    // D-206: alt-filtrlər seçilən laylara görə görünür (boş dəst = hamısı)
    val layerVisible = layerActive(layers, MapLayer.VENUES)
    val showEventLayerChips = layerActive(layers, MapLayer.EVENTS)

    // D-089: xəritə filtr ikonları (əvvəl inline siyahı idi) + D-110 izahları
    val mapCatIcons = linkedMapOf(
        "Hamısı" to Icons.Filled.Public, "İdman" to Icons.Filled.SportsVolleyball,
        "Qəhvə" to Icons.Filled.LocalCafe, "Texnologiya" to Icons.Filled.Memory,
        "Piknik" to Icons.Filled.Park,
    )
    val mapCatHints = mapOf(
        "Hamısı" to "Bütün pinlər görünür",
        "İdman" to "İdman məkanları və tədbirlər",
        "Qəhvə" to "Kafe və qəhvə görüşləri",
        "Texnologiya" to "IT məkanları",
        "Piknik" to "Açıq hava məkanları",
    )

    // Robolectric (JVM test): MapLibre FFI .so yüklənə bilməz, Google SDK
    // isə Play Services gözləyir → hər iki kanvas JVM testdə YOXDUR; UI
    // smoke-testləri qalan qatları (çiplər, kartlar) yoxlayır.
    val isJvmTest = remember { Build.FINGERPRINT.contains("robolectric", ignoreCase = true) }

    // — D-050: xəritə fokus istəyi ("Yol göstər"/"Yol tap") — pin seç + kameraya al
    LaunchedEffect(focus.request) {
        when (val t = focus.request) {
            is MapFocusState.Target.Venue ->
                venuePins.find { it.v.id == t.venueId }?.let {
                    selected = it; pendingCamera = it.lng to it.lat
                }
            is MapFocusState.Target.Event ->
                eventPins.find { it.e.id == t.eventId }?.let {
                    selected = it; pendingCamera = it.lng to it.lat
                }
            null -> Unit
        }
        focus.consume()
    }

    Box(Modifier.fillMaxSize().pickHost(pickHost).background(Q.tileFallback)) {
        // — XƏRİTƏ KANVASI (D-108 seam + D-109 keçidi: google əsas,
        // açarsız maplibre fallback — resolveMapBackend) —
        val backend = remember {
            resolveMapBackend(BuildConfig.MAP_BACKEND, BuildConfig.MAPS_KEY_PRESENT)
        }
        if (!isJvmTest) {
            if (backend == "google") {
                GoogleMapCanvas(
                    pins = pins,
                    // §4.3: kontrol düymələri filtr konteynerinin ALTINDA
                    // dinamik (ölçülmüş hündürlük + 20dp margin).
                    controlsTop = filterHeightDp + 20.dp,
                    myLat = myLat,
                    myLng = myLng,
                    // G.2 (D-170): dəqiqlik dairəsi + istiqamət oxu; stale
                    // fix-də (30s+) hər ikisi gizlədilir (null ötürülür)
                    myAccuracyM = if (myFixStale) null else myAccuracyM,
                    myBearing = if (myFixStale) null else myBearing,
                    selectedKey = selected?.key(),
                    pendingCamera = pendingCamera,
                    followMe = followMe,
                    onUserGesture = { followMe = false },
                    onPinTap = { selected = it },
                    onPinDismiss = { selected = null },
                    onCameraConsumed = { pendingCamera = null },
                    onMyLocationRequest = onMyLocation,
                )
            } else {
                MaplibreCanvas(
                    pins = pins,
                    // §4.3: kontrol düymələri filtr konteynerinin ALTINDA
                    // dinamik (ölçülmüş hündürlük + 20dp margin).
                    controlsTop = filterHeightDp + 20.dp,
                    myLat = myLat,
                    myLng = myLng,
                    // G.2 (D-170): dəqiqlik dairəsi + istiqamət oxu; stale
                    // fix-də (30s+) hər ikisi gizlədilir (null ötürülür)
                    myAccuracyM = if (myFixStale) null else myAccuracyM,
                    myBearing = if (myFixStale) null else myBearing,
                    selectedKey = selected?.key(),
                    pendingCamera = pendingCamera,
                    followMe = followMe,
                    onUserGesture = { followMe = false },
                    onPinTap = { selected = it },
                    onPinDismiss = { selected = null },
                    onCameraConsumed = { pendingCamera = null },
                    onMyLocationRequest = onMyLocation,
                )
            }
        }

        // — P0.1 (D-182): GPS STATUS ÇİPİ — axtarış gedişatı / xidmət söndürü-
        // lüb. „Dəqiq mövqe axtarılır… (±X m)“ — accuracy həddi hələ
        // təmin olunmayıbsa görünür; stream-dən təsdiqlənmiş fix gələndə
        // çip yox olur. gpsOff — lokasiya xidmətləri söndürüülüb (toxunuş
        // sistem ayarlarına aparır).
        if (locating || gpsOff) {
            GlassSurface(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    // §4.3: fixed koordinat YOX — filtri ölçülən hündürlüyün
                    // altında (əvvəl 76dp panelin ÜSTÜNƏ düşürdü).
                    .padding(top = filterHeightDp + 20.dp),
                shape = RoundedCornerShape(12.dp),
                sigma = 12.dp,
                luminance = 0.5f,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .pressable {
                            if (gpsOff) {
                                try {
                                    locCtx.startActivity(android.content.Intent(
                                        android.provider.Settings.ACTION_LOCATION_SOURCE_SETTINGS))
                                } catch (_: Exception) { }
                            }
                        }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                ) {
                    if (gpsOff) {
                        Icon(
                            Icons.Filled.LocationOff, null,
                            tint = Q.destructive, modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            "Lokasiya söndürülüb — toxun, ayarlardan yandır",
                            style = T.meta,
                        )
                    } else {
                        CircularProgressIndicator(
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(14.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            "Dəqiq mövqe axtarılır… (±${QoshulLocation.MAX_ACCURACY_M.toInt()} m-ə qədər)",
                            style = T.meta,
                        )
                    }
                }
            }
        }

        // — şüşə filtr paneli (D-025 səth #2) —
        GlassSurface(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .onGloballyPositioned { coords ->
                    with(measuredDensity) { filterHeightDp = coords.size.height.toDp() }
                }
                .padding(top = 8.dp, start = 12.dp, end = 12.dp),
            shape = RoundedCornerShape(16.dp),
            sigma = 16.dp,
            luminance = 0.5f,
        ) {
            Column(Modifier.padding(10.dp)) {
                // D-155 (master-spec §8): müstəqil lay seçici — İnsanlar /
                // Hadisələr / Məkanlar (+ Hamısı). Lay seçimi pinləri filtrləyir;
                // kateqoriya/məsafə qutuları yalnız uyğun laylarda göstərilir.
                Row {
                    MapLayer.entries.forEach { layer ->
                        if (layer != MapLayer.ALL) {
                            GlassFilterChip(
                                layer.label,
                                when (layer) {
                                    MapLayer.PEOPLE -> Icons.Filled.Groups
                                    MapLayer.EVENTS -> Icons.Filled.Event
                                    MapLayer.VENUES -> Icons.Filled.Storefront
                                    MapLayer.TOURS -> Icons.Filled.Hiking
                                    MapLayer.ALL -> Icons.Filled.Public
                                },
                                // D-206: çoxseçimli — çip aktivliyi dəst üzvlüyüdür
                                layer in layers,
                            ) { layers = toggleLayer(layers, layer) }
                            Spacer(Modifier.width(7.dp))
                        }
                    }
                }
                Spacer(Modifier.height(9.dp))
                // D-110: iki sürüşən filtr zolağı → iki SELECTOR BOX (etiketli
                // qutu; panellər PickHostOverlay-də — root Box-da, aşağıda)
                Row {
                    Box(Modifier.weight(1f)) {
                        SelectBoxTrigger(
                            fieldLabel = "Kateqoriya",
                            value = category,
                            icon = mapCatIcons[category] ?: Icons.Filled.Public,
                            open = pickHost.openReq?.key == "mcat",
                            onClick = {
                                pickHost.toggle(
                                    "mcat",
                                    mapCatIcons.map {
                                        PickOption(it.key, it.value, mapCatHints[it.key])
                                    },
                                    category,
                                ) { category = it }
                            },
                            modifier = Modifier.pickAnchor(pickHost, "mcat"),
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Box(Modifier.weight(1f)) {
                        SelectBoxTrigger(
                            fieldLabel = "Məsafə",
                            // §4.3 (Green Campus spec): dəqiq siyahı — 1 km,
                            // 3 km, 5 km, 10 km və „Hər yerdə“.
                            value = distanceKm?.let { "$it km" } ?: "Hər yerdə",
                            icon = Icons.Filled.NearMe,
                            open = pickHost.openReq?.key == "mdist",
                            onClick = {
                                pickHost.toggle(
                                    "mdist",
                                    (listOf(1, 3, 5, 10).map { PickOption("$it km", Icons.Filled.NearMe) } +
                        listOf(PickOption("Hər yerdə", Icons.Filled.NearMe))),
                                    distanceKm?.let { "$it km" } ?: "Hər yerdə",
                                ) { sel ->
                                    distanceKm =
                                        if (sel == "Hər yerdə") null
                                        else sel.removeSuffix(" km").toInt()
                                }
                            },
                            modifier = Modifier.pickAnchor(pickHost, "mdist"),
                        )
                    }
                }
                Spacer(Modifier.height(9.dp))
                Row {
                    GlassFilterChip("indi açıqdır", Icons.Filled.Schedule, openNow) { openNow = !openNow }
                    Spacer(Modifier.width(7.dp))
                    GlassFilterChip("endirimi var", Icons.Filled.Percent, withDiscount) { withDiscount = !withDiscount }
                }
                // ═══ V2 (Addım 8): AŞAĞI İDARƏETMƏ SİYAHISI — Hamını gör /
                // Yalnız dostlarım + „Məni hamıya göstər“ (mapVisibility) ═══
                Spacer(Modifier.height(9.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    GlassFilterChip("Hamını gör", Icons.Filled.Public, peopleFilter == 0) {
                        peopleFilter = 0
                    }
                    Spacer(Modifier.width(7.dp))
                    GlassFilterChip(
                        "Yalnız onlayn", Icons.Filled.Circle,
                        peopleFilter == 1,
                    ) { peopleFilter = if (peopleFilter == 1) 0 else 1 }
                    Spacer(Modifier.width(7.dp))
                    GlassFilterChip(
                        "Yalnız dostlarım", Icons.Filled.Group,
                        peopleFilter == 2,
                    ) { peopleFilter = if (peopleFilter == 2) 0 else 2 }
                    Spacer(Modifier.width(7.dp))
                    GlassFilterChip(
                        "Məni hamıya göstər", Icons.Filled.Visibility,
                        st.mapVisibility == az.qoshul.app.core.model.MapVisibility.EVERYONE,
                    ) {
                        engine.setMapVisibility(
                            if (st.mapVisibility == az.qoshul.app.core.model.MapVisibility.EVERYONE) {
                                az.qoshul.app.core.model.MapVisibility.FRIENDS
                            } else {
                                az.qoshul.app.core.model.MapVisibility.EVERYONE
                            },
                        )
                    }
                }
            }
        }

        // D-110: xəritə filtr panelləri — xəritənin ÜZƏRİNƏ (vahid sütun,
        // ikon + başlıq + izah sətirləri)
        PickHostOverlay(
            host = pickHost,
            panelModifier = Modifier.align(Alignment.TopStart)
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            maxHeight = 320.dp,
        )
        // — sayğac (şüşə həb) —
        // D-053 fix: nav pill zone-unun üstünə qaldırıldı (əvvəl arxasında gizlənirdi)
        GlassPill(
            // §4.2: nav ilə artıq boşluq azaldıldı (96→86dp — ~10dp niyyətli
            // margin; nav zone = inset + 10 + 68dp).
            modifier = Modifier.align(Alignment.BottomStart)
                .navigationBarsPadding().padding(start = 12.dp, bottom = 86.dp),
            dense = true, horizontal = 9.dp, vertical = 6.dp,
        ) {
            // §4.1: sayğclar GÖSTƏRİLƏN pin dataset-indən (lay filtri daxil) —
            // əvvəl söndürülmüş laylar sayğaca düşmürdü („0 məkan“ bug-u).
            val shownVenue = pins.count { it is MapPin.Venue }
            val shownEvent = pins.count { it is MapPin.Event }
            val shownPeople = pins.count { it is MapPin.PersonP }
            Text(
                "$shownVenue məkan · $shownEvent tədbir · $shownPeople insan",
                style = T.glassText(w = FontWeight.W600), // default 11sp — UI-25: 10sp qadağan
            )
        }

        // — D-027: görünüş rejimi həbi —
        if (st.mapVisibility != MapVisibility.EVERYONE) {
            // U3.1 (UI-06): görünüş rejimi həbi glass deyil (D-096) —
            // opaq photoShade dili (zoom pilləri ilə eyni qayda deyil: tünd scrim,
            // çünki xəritə üzərində şəffaf ağ oxunmur); mətn T.badge (UI-25)
            Box(
                // §4.2 (Green Campus spec): light temada İŞIQLI səth + oxunaqlı
                // tünd mətn (əvvəl hər temada tünd photoShade idi); dark/AMOLED
                // köhnə dil qalır. Blur/scrim bottom-nav-ə toxunmur.
                modifier = Modifier.align(Alignment.BottomEnd)
                    .navigationBarsPadding().padding(end = 12.dp, bottom = 86.dp)
                    .background(
                        if (Q.isDark) Q.photoShade.copy(alpha = 0.55f) else Q.card.copy(alpha = 0.94f),
                        RoundedCornerShape(Q.rPill),
                    )
                    .border(1.dp, if (Q.isDark) androidx.compose.ui.graphics.Color.Transparent else Q.border, RoundedCornerShape(Q.rPill))
                    .padding(horizontal = 9.dp, vertical = 6.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        if (st.mapVisibility == MapVisibility.FRIENDS) Icons.Filled.Group
                        else Icons.Filled.VisibilityOff, null,
                        tint = if (Q.isDark) Q.photoFg else Q.foreground, modifier = Modifier.size(12.dp),
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        if (st.mapVisibility == MapVisibility.FRIENDS) "Yalnız dostlar görünür" else "Gizli rejim",
                        style = T.badge.copy(
                            fontWeight = FontWeight.W600,
                            color = if (Q.isDark) Q.photoFg else Q.foreground,
                        ),
                    )
                }
            }
        }

        // — D-187 (sahib direktivi: „xəritədə openstreetmap sözünü sil“):
        // attribution çipi xəritə ÜZƏRİNDƏ GÖSTƏRİLMİR. Lisenziya krediti
        // („© OpenStreetMap contributors“) Ayarlar→Haqqında bölməsində
        // qalır (SettingsScreen D-117/D-183 — hüquqi tələb qorunur).

        // — seçilmiş pinin alt kartı (D-025 səth #3) —
        // D-053 fix: kart nav pill-in arxasında qalırdı — „Ətraflı“/„Rezerv et“
        // düymələri basıla bilmirdi. Pill zone = navbar inset + 10 + 68dp;
        // kart inset + 96dp-dən yuxarı başlayır (18dp boşluq, hər navbar növündə).
        selected?.let { pin ->
            GlassSurface(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(start = 12.dp, end = 12.dp, bottom = 96.dp),
                shape = RoundedCornerShape(Q.rXl.dp),
                sigma = 18.dp,
                luminance = 0.58f,
            ) {
                BottomCardContent(
                    pin = pin,
                    onVenueDetail = { nav.push(Route.VenueDetail(it.id)); selected = null },
                    onReserve = { reserveVenue = it },
                    onEventDetail = { detailEvent = it },
                    onMeetPerson = { nav.push(Route.Match); selected = null },
                    onTourDetail = { t ->
                        selected = null
                        nav.push(Route.TourDetail(t.id))
                    },
                )
            }
        }
    }

    // — alt kartın açdığı sheetlər (D-050: ölü düymələr canlandı) —
    reserveVenue?.let { v ->
        ReserveSheet(engine, v, onDismiss = { reserveVenue = null })
    }
    detailEvent?.let { ev ->
        EventDetailSheet(
            engine, nav, ev,
            onDismiss = { detailEvent = null },
            onShowOnMap = { e -> detailEvent = null; focus.event(e.id) },
        )
    }
}

/** Alt kart məzmunu — pin tipinə görə (D-050: bütün düymələr canlıdır). */
@Composable
private fun BottomCardContent(
    pin: MapPin,
    onVenueDetail: (Partner) -> Unit,
    onReserve: (Partner) -> Unit,
    onEventDetail: (QoshulEvent) -> Unit,
    onMeetPerson: () -> Unit,
    onTourDetail: (az.qoshul.app.core.model.Tour) -> Unit = {},
) {
    when (pin) {
        is MapPin.Venue -> {
            val v = pin.v
            Column(Modifier.padding(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Image(
                        painter = imagePaint(v.image), contentDescription = v.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.size(56.dp).clip(RoundedCornerShape(Q.rMd.dp)),
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(v.name, style = T.glassText(size = 14))
                        Spacer(Modifier.height(4.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Star, null, tint = Q.accent, modifier = Modifier.size(12.dp))
                            Spacer(Modifier.width(3.dp))
                            Text(String.format(java.util.Locale.US, "%.1f · %s", v.rating, v.priceRange), style = T.meta)
                            if (v.hasDiscount) {
                                Spacer(Modifier.width(6.dp))
                                Text("-${v.discountPercent}%", style = T.chipXs.copy(fontWeight = FontWeight.W800, color = Q.accentFg))
                            }
                        }
                        Spacer(Modifier.height(3.dp))
                        Text(v.address, style = T.metaSm)
                    }
                }
                Spacer(Modifier.height(12.dp))
                Row {
                    BottomCardButton("Ətraflı", primary = false, onClick = { onVenueDetail(v) })
                    Spacer(Modifier.width(8.dp))
                    BottomCardButton("Rezerv et", primary = true, onClick = { onReserve(v) })
                }
            }
        }
        is MapPin.Event -> {
            val e = pin.e
            Column(Modifier.padding(14.dp)) {
                Text(e.title, style = T.glassText(size = 14))
                Spacer(Modifier.height(4.dp))
                Text("${e.category} · ${e.date}, ${e.time} · ~${e.distance} km", style = T.meta)
                Spacer(Modifier.height(12.dp))
                BottomCardButton("Ətraflı", primary = true, onClick = { onEventDetail(e) }, fill = true)
            }
        }
        is MapPin.Tour -> {
            // Loop 30: tur pininə toxunma — alt kart + Ətraflı → tur detayı
            val t = pin.t
            Column(Modifier.padding(14.dp)) {
                Text(t.title, style = T.glassText(size = 14))
                Spacer(Modifier.height(4.dp))
                Text(
                    "${t.company} · ${t.startDate} · ${t.startPoint}",
                    style = T.meta,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "${t.participants}/${t.capacity} iştirakçı" +
                        (if (t.priceAzn > 0) " · ${t.priceAzn} ₼" else " · ödənişsiz"),
                    style = T.metaSm,
                )
                Spacer(Modifier.height(12.dp))
                BottomCardButton("Ətraflı", primary = true, onClick = { onTourDetail(t) }, fill = true)
            }
        }
        is MapPin.PersonP -> {
            val p = pin.p
            Column(Modifier.padding(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Image(
                        painter = imagePaint(p.image), contentDescription = p.fullName,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.size(44.dp).clip(CircleShape),
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("${p.firstName}, ${p.age}", style = T.glassText(size = 14))
                        Spacer(Modifier.height(3.dp))
                        // §0 DATA RULE: fake „50% uyğunluq“ (match=50
                        // placeholder idi) SİL; məsafə YALNIZ real GPS
                        // hesabından gələndə göstərilir (-1 = gizli).
                        if (p.distanceKm > 0) {
                            Text(p.distanceLabel, style = T.meta)
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                BottomCardButton("Tanış ol", primary = true, onClick = onMeetPerson, fill = true)
            }
        }
    }
}

@Composable
private fun BottomCardButton(
    label: String, primary: Boolean, onClick: () -> Unit, fill: Boolean = false,
) {
    // D-121: pressable dili — pressScale + haptik + indication=null
    val interaction = remember { MutableInteractionSource() }
    val bg = if (primary) Q.primaryText else Q.mapPin.copy(alpha = 0.5f)
    val fg = if (primary) Q.primaryFg else Q.foreground
    val line = if (fill) Modifier.fillMaxWidth() else Modifier.fillMaxWidth(0.42f)
    Box(
        line
            .height(42.dp)
            .pressable(interaction, onClick = onClick)
            .background(bg, RoundedCornerShape(Q.rPill)),
        contentAlignment = Alignment.Center,
    ) { Text(label, style = T.button.copy(color = fg)) }
}

/** Şüşə filtr çipi — xəritə üzərində üzən seçim həbi. */
@Composable
private fun GlassFilterChip(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, active: Boolean, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .pressable(interaction, onClick = onClick)
            .height(31.dp)
            .androidxChipBg(active)
            .padding(horizontal = 11.dp),
    ) {
        Icon(icon, null, tint = if (active) Q.primaryFg else Q.foreground, modifier = Modifier.size(14.dp))
        Spacer(Modifier.width(5.dp))
        Text(label, style = T.chipXs.copy(fontWeight = if (active) FontWeight.W700 else FontWeight.W500, color = if (active) Q.primaryFg else Q.foreground))
    }
}

private fun Modifier.androidxChipBg(active: Boolean): Modifier = this.then(
    Modifier
        .background(if (active) Q.primary.copy(alpha = 0.88f) else Q.mapPin.copy(alpha = 0.42f), RoundedCornerShape(Q.rMd.dp))
        .border(
            if (active) 1.2.dp else 1.dp,
            if (active) Q.primaryText else Q.mapPin.copy(alpha = 0.6f),
            RoundedCornerShape(Q.rMd.dp),
        )
)

/** D-155 (master-spec §8): xəritə ana layları — müstəqil idarəetmə. */
enum class MapLayer(val label: String) {
    ALL("Hamısı"),
    PEOPLE("İnsanlar"),
    EVENTS("Hadisələr"),
    VENUES("Məkanlar"),
    /** Loop 30 (direktiv 2.1): turların başlanğıc nöqtələri. */
    TOURS("Turlar"),
}

// ── D-206: ÇOXSEÇİMLİ lay məntiqi — təmiz funksiyalar (test olunur) ──

/** Çip klik: lay dəstdədirsə çıxar, yoxdursa əlavə et. */
internal fun toggleLayer(current: Set<MapLayer>, layer: MapLayer): Set<MapLayer> =
    if (layer in current) current - layer else current + layer

/** Lay pinlərinin görünməsi: boş dəst = hamısı; əks hal dəst üzvlüyü. */
internal fun layerActive(selected: Set<MapLayer>, layer: MapLayer): Boolean =
    selected.isEmpty() || layer in selected
