package az.qoshul.app.features.events

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.mutableIntStateOf
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.filled.Hiking
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Toll
import androidx.compose.material.icons.outlined.Circle
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.OndemandVideo
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import az.qoshul.app.core.data.dateLabelFor
import az.qoshul.app.core.engine.EventsEngine
import az.qoshul.app.core.engine.ProfileEngine
import az.qoshul.app.core.engine.TourEngine
import az.qoshul.app.core.engine.VenueEngine
import az.qoshul.app.core.location.QoshulLocation
import az.qoshul.app.core.model.ActivityXpResult
import az.qoshul.app.core.glass.glassCard
import az.qoshul.app.core.theme.Q
import az.qoshul.app.core.model.QoshulEvent
import az.qoshul.app.core.model.XpRules
import az.qoshul.app.core.model.LocalDate
import az.qoshul.app.core.motion.Motion
import az.qoshul.app.core.motion.PopIn
import az.qoshul.app.core.motion.scaleTap
import az.qoshul.app.core.motion.pressable
import androidx.compose.foundation.interaction.MutableInteractionSource
import az.qoshul.app.core.theme.Onest
import az.qoshul.app.core.theme.T
import az.qoshul.app.core.ui.AiBox
import az.qoshul.app.core.ui.EmptyState
import az.qoshul.app.core.ui.QrCode
import az.qoshul.app.core.ui.SheetScaffold
import az.qoshul.app.core.ui.PickHostOverlay
import az.qoshul.app.core.ui.PickHostState
import az.qoshul.app.core.ui.PickOption
import az.qoshul.app.core.ui.PickPlacement
import az.qoshul.app.core.ui.pickAnchor
import az.qoshul.app.core.ui.rememberPickHostState
import az.qoshul.app.features.auth.QoshulTextField
import az.qoshul.app.core.ui.VenueImage
import az.qoshul.app.features.venues.VenueNearbyData
import az.qoshul.app.features.venues.fetchVenuesNearby
import az.qoshul.app.features.venues.formatDistanceKm
import androidx.compose.material.icons.filled.NearMe
import androidx.compose.material.icons.filled.NorthEast
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneOffset

/**
 * "Birlikdə yeni plan quraq" — Flutter create_event_sheet.dart portu.
 * [initial] — Assistant [TƏDBİR] təklifindən prefill.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreateEventSheet(
    profile: ProfileEngine, events: EventsEngine, tour: TourEngine,
    onDismiss: () -> Unit,
    initial: az.qoshul.app.core.model.EventProposal? = null,
    presetCity: String = "",
    venue: az.qoshul.app.core.model.Partner? = null,
    // Loop 37 (direktiv 6.1/6.2): „Tur“ kateqoriyası seçiləndə xüsusi
    // tur axınına yönləndirmə (tur şirkəti paneli / qeydiyyatı).
    onOpenTourFlow: () -> Unit = {},
) {
    // Loop 37 (6.1): „Tur“ axını üçün operator statusu — StateFlow.value
    // kompozisiya DAXILINDA çağırıla bilməz (StateFlowValueCalledInComposition);
    // state collectAsStateWithLifecycle ilə toplanır.
    val st by profile.state.collectAsStateWithLifecycle()
    // U2.2 (UI-02): forma sahələri proses ölümündən sağ qalır (audit:
    // „CreateFinishSheets formaları sıfırlanır“). LocalDate/Boolean — Serializable.
    var title by rememberSaveable { mutableStateOf(initial?.title ?: "") }
    var idea by rememberSaveable { mutableStateOf("") }
    var location by rememberSaveable { mutableStateOf("") }
    var desc by rememberSaveable { mutableStateOf(initial?.description ?: "") }
    var tags by rememberSaveable { mutableStateOf("") }
    var price by rememberSaveable { mutableStateOf("") }
    var city by rememberSaveable {
        // A.1 (D-170): profil şəhəri boş ola bilər (onboarding öncəsi) —
        // forma sahəsi boş qala bilməz (server NOT NULL); seçim siyahısının
        // ilk şəhəri başlanğıc dəyər kimi götürülür
        mutableStateOf(
            presetCity.ifEmpty {
                venue?.city
                    ?: st.city.ifBlank {
                        profile.dataSource.cities.firstOrNull()?.name ?: ""
                    }
            }
        )
    }
    var category by rememberSaveable {
        // D-051 fix: initial==null → NPE riski aradan qaldırıldı (takeIf zənciri)
        mutableStateOf(initial?.category?.takeIf { profile.dataSource.allCategories.contains(it) } ?: "Qəhvə")
    }
    var format by rememberSaveable { mutableStateOf("Oflayn") }
    // D-051 fix: əvvəl düyməsiz ölü placeholder idi (onSelect boş, tipo "üçun")
    var ageLimit by rememberSaveable { mutableStateOf("Hamı üçün") }
    var date by rememberSaveable { mutableStateOf(profile.today().plusDays(1)) } // A2: vahid clock
    var time by rememberSaveable { mutableStateOf("18:00") }
    // D-053 fix: capacity artıq xam mətn kimi saxlanılır — əvvəl Int state
    // sahəni idarə edirdi, "1" yazmaq (15-in ilk rəqəmi) SİLMİŞ sayılırdı
    // (1 ∉ 2..500 → dəyər rədd edilirdi). Submittə clamp olunur.
    var capacityText by rememberSaveable {
        mutableStateOf(initial?.capacity?.takeIf { it in 2..500 }?.toString() ?: "8")
    }
    var paid by rememberSaveable { mutableStateOf(false) }
    var approval by rememberSaveable { mutableStateOf(false) }
    // D-114: tarix/saat PICKER dialoqları (kalendar + saat seçici — əl ilə
    // yazmaq/dropdown siyahısı əvəzinə)
    var dateOpen by remember { mutableStateOf(false) }
    var timeOpen by remember { mutableStateOf(false) }
    var aiBusy by remember { mutableStateOf(false) }
    // V2 (Addım 5): müddət (dəqiqə) — default „2 saat“
    var durationMin by rememberSaveable { mutableIntStateOf(120) }
    // V2 (Addım 6): „Öz Ekskursiyanı Qur“ — icma turu forması
    var communityTourOpen by remember { mutableStateOf(false) }
    var aiLocation by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    // ── V2 (Addım 1): MEDIA KARUSEL — foto (maks. 6) + qısa video ──────
    // Yükləmə SEÇİM ANINDA gedir (storage event-media bucket, 1280px
    // sıxma — MediaUpload); submit anında URL-lər create_event-ə birləşir.
    var mediaUrls by rememberSaveable {
        mutableStateOf(listOf<String>())
    }
    // §3.1: göstəricilər fırlanmada/proses-death-də QORUNUR (əvvəl itirdi —
    // „upload zonası yox olur“ bug-unun kök səbəblərindən biri).
    var mediaBusy by rememberSaveable { mutableIntStateOf(0) }
    var mediaError by rememberSaveable { mutableStateOf("") }
    var failedUris by rememberSaveable { mutableStateOf(listOf<String>()) }
    var videoUrl by rememberSaveable { mutableStateOf("") }
    var videoBusy by rememberSaveable { mutableStateOf(false) }
    val uploadJobs = remember { androidx.compose.runtime.mutableStateListOf<kotlinx.coroutines.Job>() }
    val mediaCtx = LocalContext.current

    fun cancelUploads() {
        uploadJobs.forEach { it.cancel() }
        uploadJobs.clear()
        mediaBusy = 0
        videoBusy = false
        mediaError = "Yükləmə ləğv olundu."
    }

    fun uploadPhotos(uris: List<android.net.Uri>) {
        val room = (6 - mediaUrls.size).coerceAtLeast(0)
        if (uris.size > room) {
            mediaError = "Karuseldə maksimum 6 foto ola bilər — ilk $room əlavə olundu."
        }
        uris.take(room).forEachIndexed { i, uri ->
            uploadJobs += scope.launch {
                mediaBusy++
                az.qoshul.app.core.backend.MediaUpload.uploadImage(
                    uri = uri,
                    resolver = mediaCtx.contentResolver,
                    bucket = "event-media",
                    prefix = "event",
                    index = i,
                ).onSuccess { url ->
                    mediaUrls = mediaUrls + url
                    failedUris = failedUris - uri.toString()
                }
                    .onFailure { t ->
                        mediaError = "Foto yüklənmədi: ${t.message?.take(60)}"
                        failedUris = failedUris + uri.toString()
                    }
                mediaBusy--
            }
        }
    }

    // §3.1: uğursuz yükləmələri TƏK toxunuşla təkrar cəhd et.
    fun retryFailedPhotos() {
        if (failedUris.isEmpty()) return
        val retry = failedUris.map { it.toUri() }
        failedUris = listOf()
        mediaError = ""
        uploadPhotos(retry)
    }

    fun uploadVideo(uri: android.net.Uri) {
        uploadJobs += scope.launch {
            videoBusy = true
            az.qoshul.app.core.backend.MediaUpload.uploadVideo(
                uri = uri,
                resolver = mediaCtx.contentResolver,
                bucket = "event-media",
                prefix = "event-video",
            ).onSuccess { videoUrl = it }
                .onFailure { t ->
                    mediaError = "Video yüklənmədi: ${t.message?.take(80)}"
                }
            videoBusy = false
        }
    }

    val mediaPhotoPicker = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.PickMultipleVisualMedia(6),
    ) { uris -> if (uris.isNotEmpty()) uploadPhotos(uris) }
    val mediaVideoPicker = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia(),
    ) { uri -> if (uri != null) uploadVideo(uri) }

    // ── D-206 (Loop 16, sahib direktivi): MƏKAN AVTO-TAMAMLAMA ──
    // „Sahəyə toxunulduqdan dərhal sonra istifadəçinin cari mövqeyinə ən
    // yaxın və tədbirin kateqoriyasına uyğun tərəfdaş məkanların siyahısı
    // göstərilməlidir. Eyni zamanda istifadəçi sərbəst mətn daxil edə bilməlidir.“
    var venueId by rememberSaveable { mutableStateOf<String?>(null) }
    var venueListOpen by remember { mutableStateOf(false) }
    var venueListLoaded by remember { mutableStateOf(false) }
    var venueSuggestions by remember { mutableStateOf<List<VenueNearbyData>>(emptyList()) }
    var myLat by remember { mutableStateOf<Double?>(null) }
    var myLng by remember { mutableStateOf<Double?>(null) }
    val locCtx = LocalContext.current
    LaunchedEffect(Unit) {
        when (val r = QoshulLocation.locateOnce(locCtx)) {
            is QoshulLocation.LocateResult.Found -> { myLat = r.lat; myLng = r.lng }
            else -> Unit // koordinat yoxdursa RPC şəhər-rating sıralaması ilə
        }
    }
    LaunchedEffect(venueListOpen, category, myLat, myLng) {
        if (!venueListOpen) return@LaunchedEffect
        venueSuggestions = fetchVenuesNearby(lat = myLat, lng = myLng, category = category, limit = 8)
        venueListLoaded = true
    }


    // D-089: forma pick-ləri üçün host — panel sheet-in kök qatında açılır
    val pickHost = rememberPickHostState()

    // ═══ Loop 21: REAL AI doldurma (M4 /ai/chat Gemini proxy) ═══
    // Köhnə `aiFill` SAXTA idi: delay(1100) + hardcoded if/else şablonlar.
    // İndi: strukturlaşdırılmış prompt → TITLE/CATEGORY/DESC/CAPACITY parse;
    // AI xəta/boş cavab versə → ŞABLON fallback (offline belə işləyir).
    // Böyük layihə taktikası: AI cavabı UNTRUSTED INPUT kimi parse olunur —
    // hər sahə müdafiəli, kateqoriya server siyahısına MƏCBURİ uyğunlaşdırılır.
    fun aiFill() {
        scope.launch {
            aiBusy = true
            val cats = profile.dataSource.allCategories
            val prompt = "Azərbaycan dilində tədbir təklifi yaz. Tədbirin ideyası: \"" +
                idea.trim() + "\". " +
                "Cavabı YALNIZ bu formatda ver, başqa heç nə yazma:\n" +
                "TITLE: qısa cəlbedici başlıq (max 60 simvol)\n" +
                "CATEGORY: bu siyahıdan birini seç: ${cats.joinToString(", ")}\n" +
                "DESC: 2 cümləlik təsvir (kimlər üçün, nə ediləcək)\n" +
                "CAPACITY: 2-100 arası uyğun iştirakçı sayı (yalnız rəqəm)"
            val reply = runCatching {
                az.qoshul.app.core.backend.GeminiClient.chat(prompt)
            }.getOrDefault("")
            val titleM = Regex("TITLE:\\s*(.+)", RegexOption.IGNORE_CASE)
                .find(reply)?.groupValues?.get(1)?.trim()?.take(65)
            val catM = Regex("CATEGORY:\\s*(.+)", RegexOption.IGNORE_CASE)
                .find(reply)?.groupValues?.get(1)?.trim()
            val descM = Regex("DESC:\\s*(.+(?:\\n(?!(?:TITLE|CATEGORY|CAPACITY):).+)*)",
                RegexOption.IGNORE_CASE)
                .find(reply)?.groupValues?.get(1)?.trim()?.take(2000)
            val capM = Regex("CAPACITY:\\s*(\\d{1,3})", RegexOption.IGNORE_CASE)
                .find(reply)?.groupValues?.get(1)?.toIntOrNull()
            if (titleM.isNullOrBlank() || descM.isNullOrBlank()) {
                // AI gəlmədi → şablon fallback (əvvəlki davranış mənbəyi)
                val i = idea.lowercase()
                if (i.contains("dağ") || i.contains("yürüş")) {
                    title = "Şənbə səhəri dağa yürüş"; category = "Yürüş"
                    desc = "Orta çətinlikdə marşrut, gözəl mənzərəli dayanacaqlar. Su və rahat ayaqqabı yanına al."
                } else if (i.contains("qəhvə") || i.contains("çay")) {
                    title = "Qəhvə və tanışlıq səhəri"; category = "Qəhvə"
                    desc = "Səhər qəhvəsi ətrafında asan söhbət. Yeni insanlarla tanış ol, həftəni planlaşdır."
                } else {
                    title = "Şənbə üçün birgə plan"; category = "Stolüstü oyunlar"
                    desc = "Maraqlı keçirmək istəyənlər üçün açıq dəvət. Oyunlar, söhbət, yaxşı əhval."
                }
                capacityText = "10"
            } else {
                title = titleM
                // kateqoriya MÜTLƏQ etibarlı siyahıdan — AI uydurmasına icazə YOX
                category = cats.firstOrNull { it.equals(catM, ignoreCase = true) }
                    ?: cats.firstOrNull { catM?.contains(it, true) == true }
                    ?: category
                desc = descM
                capacityText = (capM?.coerceIn(2, 500) ?: 10).toString()
            }
            aiBusy = false
        }
    }

    fun submit() {
        // UI-7 (D-098): əl ilə yazılan saatın format yoxlaması —
        // "H:MM"/"HH:MM" qəbul olunur; səhv/boş yazılışda default 18:00.
        val t = time.trim()
        val safeTime = if (TIME_REGEX.matches(t)) t else "18:00"
        // D-206: seçilmiş tərəfdaş məkan → events.venue_id + venue koordinatları
        val chosen = venueSuggestions.firstOrNull { it.id == venueId }
        events.createEvent(
            title = title.trim(), category = category, city = city,
            location = aiLocation ?: location.trim(),
            date = "%04d-%02d-%02d".format(date.year, date.monthValue, date.dayOfMonth),
            time = safeTime,
            // D-053: xam mətn submittə clamp olunur (boşa/toxunulmaya → 8)
            capacity = capacityText.toIntOrNull()?.coerceIn(2, 500) ?: 8,
            description = desc.trim(),
            epochDay = date.toEpochDay().toInt(),
            price = if (paid) price.toIntOrNull() ?: 0 else 0,
            format = format, approval = approval,
            ageLimit = ageLimit,
            tags = tags.split(",").map { it.trim() }.filter { it.isNotEmpty() },
            lat = chosen?.lat?.takeIf { it != 0.0 },
            lng = chosen?.lng?.takeIf { it != 0.0 },
            venueId = chosen?.id,
            // V2 (Addım 1): media karusel URL-ləri create_event-ə gedir
            mediaUrls = mediaUrls,
            videoUrl = videoUrl,
            // V2 (Addım 5): müddət — 3-lü info kartı
            durationMinutes = durationMin,
        )
        onDismiss()
    }

    SheetScaffold(
        onDismiss = onDismiss,
        overlay = {
            // D-089: pick panelləri formanın ÜZƏRİNƏ — sheet kök qatı;
            // D-110: vahid sütun (ikon + başlıq siyahısı)
            // §1.2 (Green Campus spec): mərkəz dialoqu LƏĞV — panel
            // ANKER altında/üstündə açılır (ANCHOR_AUTO default; OverlayPick).
            PickHostOverlay(
                host = pickHost,
                panelModifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                maxHeight = 300.dp,
            )
        },
        // V2 (Addım 1): STICKY FOOTER — „Planı Paylaş“ + „Tədbiri AI ilə
        // doldur“ daimi sabit; klaviatura açılanda da kliklənən (92vh cap).
        footer = {
            Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
                if (title.isBlank() || desc.isBlank()) {
                    Text(
                        "Davam etmək üçün tədbirin adı və təsviri mütləqdir",
                        style = T.chipXs.copy(color = Q.mutedFg),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Button(
                        onClick = { aiFill() },
                        enabled = !aiBusy && idea.isNotBlank(),
                        modifier = Modifier.weight(1f).height(52.dp),
                        shape = RoundedCornerShape(Q.rPill),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Q.secondary, contentColor = Q.primaryText,
                            disabledContainerColor = Q.muted, disabledContentColor = Q.mutedFg),
                    ) {
                        if (aiBusy) {
                            CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(14.dp))
                        } else {
                            Icon(Icons.Filled.AutoFixHigh, null, modifier = Modifier.size(16.dp))
                        }
                        Spacer(Modifier.width(6.dp))
                        Text("Tədbiri AI ilə doldur", style = T.button, maxLines = 1)
                    }
                    Spacer(Modifier.width(10.dp))
                    Button(
                        onClick = { if (title.isNotBlank() && desc.isNotBlank()) submit() },
                        enabled = title.isNotBlank() && desc.isNotBlank(),
                        modifier = Modifier.weight(1.3f).height(52.dp),
                        shape = RoundedCornerShape(Q.rPill),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Q.primary, contentColor = Q.primaryFg),
                    ) {
                        Icon(Icons.Filled.Add, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Planı Paylaş", style = T.button)
                    }
                }
                Spacer(Modifier.height(12.dp))
            }
        },
    ) {
        Column(Modifier.padding(horizontal = 20.dp)) {
            Text("Birlikdə yeni plan quraq", style = T.h2)
            Spacer(Modifier.height(4.dp))
            Text("İstədiyin formada tədbir yarat və maraqlarını bölüşən insanlarla tanış ol.", style = T.subtitle)
            // — AI bloku (V2: ideya sahəsi burada, düymə STICKY FOOTER-də) —
            AiBox {
                Column {
                    Text("AI köməkçisi: fikrini qısa yaz",
                        style = T.bodySmSemi)
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.AutoFixHigh, null, tint = Q.primaryText, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(6.dp))
                        Box(Modifier.weight(1f)) {
                            QoshulTextField(value = idea, onValueChange = { idea = it },
                                hint = "Məsələn, şənbə səhəri dağa yürüş")
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "„Tədbiri AI ilə doldur“ düyməsi aşağıdakı sabit paneldədir.",
                        style = T.chipXs.copy(color = Q.mutedFg),
                    )
                }
            }
            // ── V2 (Addım 1): media karuseli — foto (maks. 6) + qısa video ──
            FormLine("Media (şəkillər + qısa video)") {
                Column {
                    // §3.1: sabit enli Row daşırdı (6x72dp) → hər uğurlu
                    // upload „+ Foto“ düyməsini sıxırdı. LazyRow: ölçü
                    // sabit, toxunma ilə sürüşür, "+ Foto" həmişə görünür.
                    androidx.compose.foundation.lazy.LazyRow(
                        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        items(mediaUrls.size, key = { i -> "ev-media-$i" }) { i ->
                            val url = mediaUrls[i]
                            Box(
                                Modifier
                                    .size(72.dp)
                                    .glassCard(RoundedCornerShape(Q.rMd.dp))
                                    .border(1.dp, Q.border, RoundedCornerShape(Q.rMd.dp)),
                            ) {
                                VenueImage(
                                    imageUrl = url, assetKey = "", category = "",
                                    contentDescription = "Tədbir şəkli ${i + 1}",
                                    modifier = Modifier.fillMaxWidth().height(72.dp),
                                )
                                Box(
                                    Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(4.dp)
                                        .size(22.dp)
                                        .background(Q.foreground.copy(alpha = 0.55f), CircleShape)
                                        .pressable(onClick = {
                                            mediaUrls = mediaUrls.toMutableList().apply { removeAt(i) }
                                        }),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        androidx.compose.material.icons.Icons.Filled.Close, null,
                                        tint = Q.primaryFg,
                                        modifier = Modifier.size(13.dp),
                                    )
                                }
                            }
                        }
                        if (mediaUrls.size < 6) item(key = "ev-add-photo") {
                            Box(
                                Modifier
                                    .size(72.dp)
                                    .background(Q.muted, RoundedCornerShape(Q.rMd.dp))
                                    .border(1.dp, Q.border, RoundedCornerShape(Q.rMd.dp))
                                    .pressable(onClick = {
                                        mediaError = ""
                                        mediaPhotoPicker.launch(
                                            androidx.activity.result.PickVisualMediaRequest(
                                                androidx.activity.result.contract.ActivityResultContracts
                                                    .PickVisualMedia.ImageOnly,
                                            ))
                                    }),
                                contentAlignment = Alignment.Center,
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Icon(Icons.Filled.AddPhotoAlternate, null, tint = Q.mutedFg, modifier = Modifier.size(20.dp))
                                    Spacer(Modifier.height(2.dp))
                                    Text("Foto", style = T.chipXs.copy(color = Q.mutedFg))
                                }
                            }
                        }
                        if (videoUrl.isBlank()) item(key = "ev-add-video") {
                            Box(
                                Modifier
                                    .size(72.dp)
                                    .background(Q.muted, RoundedCornerShape(Q.rMd.dp))
                                    .border(1.dp, Q.border, RoundedCornerShape(Q.rMd.dp))
                                    .pressable(onClick = {
                                        mediaError = ""
                                        mediaVideoPicker.launch(
                                            androidx.activity.result.PickVisualMediaRequest(
                                                androidx.activity.result.contract.ActivityResultContracts
                                                    .PickVisualMedia.VideoOnly,
                                            ))
                                    }),
                                contentAlignment = Alignment.Center,
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Icon(Icons.Filled.OndemandVideo, null, tint = Q.mutedFg, modifier = Modifier.size(20.dp))
                                    Spacer(Modifier.height(2.dp))
                                    Text("Video", style = T.chipXs.copy(color = Q.mutedFg))
                                }
                            }
                        }
                    }
                    if (mediaBusy > 0) {
                        Spacer(Modifier.height(6.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(12.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Şəkil yüklənir (${mediaUrls.size} hazır)...", style = T.chipXs.copy(color = Q.mutedFg))
                            Spacer(Modifier.weight(1f))
                            Text(
                                "Ləğv et",
                                style = T.chipXs.copy(color = Q.destructive),
                                modifier = Modifier.pressable(onClick = { cancelUploads() }),
                            )
                        }
                    }
                    if (videoBusy) {
                        Spacer(Modifier.height(6.dp))
                        Text("Video yüklənir...", style = T.chipXs.copy(color = Q.mutedFg))
                    } else if (videoUrl.isNotBlank()) {
                        Spacer(Modifier.height(6.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .background(Q.secondary, RoundedCornerShape(Q.rPill))
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                        ) {
                            Icon(Icons.Filled.OndemandVideo, null, tint = Q.primaryText, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Qısa video əlavə olundu", style = T.chipXs.copy(color = Q.primaryText))
                            Spacer(Modifier.weight(1f))
                            Text(
                                "Sil",
                                style = T.chipXs.copy(color = Q.destructive),
                                modifier = Modifier.pressable(onClick = { videoUrl = "" }),
                            )
                        }
                    }
                    if (mediaError.isNotBlank()) {
                        Spacer(Modifier.height(6.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(mediaError, style = T.chipXs.copy(color = Q.destructive), modifier = Modifier.weight(1f))
                            if (failedUris.isNotEmpty()) {
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    "Yenidən cəhd et (${failedUris.size})",
                                    style = T.chipXs.copy(color = Q.primaryText, fontWeight = androidx.compose.ui.text.font.FontWeight.W700),
                                    modifier = Modifier.pressable(onClick = { retryFailedPhotos() }),
                                )
                            }
                        }
                    }
                }
            }
            // — Forma —
            FormLine("Tədbirin adı") {
                QoshulTextField(value = title, onValueChange = { if (it.length <= 65) title = it },
                    hint = "Məsələn, şənbə günü qəhvə görüşü")
            }
            FormLine("Kateqoriya") {
                DropdownLine(
                    host = pickHost, key = "cat",
                    // Loop 37 (direktiv 6.1): kateqoriyalara „Tur“ əlavəsi —
                    // seçiləndə adi tədbir forması yerinə TUR XÜSÜSİ AXINI.
                    options = listOf("Tur") + profile.dataSource.allCategories,
                    selected = category, onSelect = { category = it },
                )
            }
            // ═══ Loop 37 (direktiv 6.1 + 6.2 — „Tur üçün Xüsusi Axın“): „Tur“
            // seçilibsə adi tədbir forması GİZLİDİR — tur şirkətləri avtobus
            // növü, oturacaq sayı, marşrut və dayanacaqlar kimi xüsusi
            // parametrlərlə xüsusi interfeysə yönləndirilir. ═══
            if (category == "Tur") {
                Spacer(Modifier.height(12.dp))
                Column(
                    Modifier
                        .fillMaxWidth()
                        .glassCard(RoundedCornerShape(Q.rLg.dp))
                        .padding(16.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Filled.Hiking, null,
                            tint = Q.primaryText, modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(10.dp))
                        Text("Turlar xüsusi interfeyslə yaradılır", style = T.bodySmBold)
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Tur şirkəti təsdiqlənibsə tur buradan yayımlanır — avtobus " +
                            "növü, oturacaq sayı, marşrut və dayanacaqlar xüsusi tur " +
                            "formasında daxil edilir. Şirkət deyilsənsə — bir dəqiqəlik " +
                            "qeydiyyatdan keç.",
                        style = T.meta.copy(color = Q.mutedFg),
                    )
                    Spacer(Modifier.height(12.dp))
                    val opActive = st.tourOperator != null
                    Button(
                        onClick = {
                            onOpenTourFlow()
                            onDismiss()
                        },
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        shape = RoundedCornerShape(Q.rPill),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Q.primary, contentColor = Q.primaryFg),
                    ) {
                        Text(
                            if (opActive) "Tur panelini aç — xüsusi formada yarat"
                            else "Tur şirkəti kimi qeydiyyatdan keç",
                            style = T.button,
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    // V2 (Addım 6): icma istifadəçisi üçün — öz ekskursiyasını
                    // birbaşa buradan yarat (şirkət qeydiyyatı GƏRƏK MİR; AI doldurma)
                    OutlinedButton(
                        onClick = { communityTourOpen = true },
                        modifier = Modifier.fillMaxWidth().height(46.dp),
                        shape = RoundedCornerShape(Q.rPill),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = Q.card, contentColor = Q.foreground),
                        border = androidx.compose.foundation.BorderStroke(
                            1.dp, az.qoshul.app.core.ui.V2Brand.emerald),
                    ) {
                        Icon(
                            Icons.Filled.Hiking, null, modifier = Modifier.size(16.dp),
                            tint = az.qoshul.app.core.ui.V2Brand.emerald,
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Öz Ekskursiyanı Qur — icma turu", style = T.button)
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
            if (category != "Tur") {
              Row {
                Box(Modifier.weight(1f)) {
                    FormLine("Format") {
                        DropdownLine(host = pickHost, key = "format", options = listOf("Oflayn", "Onlayn"), selected = format, onSelect = { format = it })
                    }
                }
                Spacer(Modifier.width(12.dp))
                Box(Modifier.weight(1f)) {
                    FormLine("Şəhər") {
                        DropdownLine(
                            host = pickHost, key = "city",
                            options = profile.dataSource.cities.map { it.name },
                            selected = city, onSelect = { city = it },
                        )
                    }
                }
            }
            if (format == "Oflayn") {
                FormLine("Məkan və ünvan") {
                    Column {
                        QoshulTextField(
                            value = location,
                            // D-206: sərbəst mətn HƏMİŞA mümkün — istifadəçi
                            // yazanda seçilmiş venue əlaqəsi ləğv olunur
                            onValueChange = {
                                location = it
                                venueId = null
                            },
                            hint = "Məkanın adı və ünvanı",
                            modifier = Modifier.onFocusChanged {
                                // „toxunulduqdan dərhal sonra“ — fokus siyahını açır
                                if (it.isFocused) venueListOpen = true
                            },
                        )
                        if (venueListOpen) {
                            Spacer(Modifier.height(8.dp))
                            if (venueSuggestions.isNotEmpty()) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Filled.NearMe, null, tint = Q.mutedFg, modifier = Modifier.size(13.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        "Ən yaxın tərəfdaş məkanlar ($category) — toxun: yazmaq lazım deyil",
                                        style = T.chipXs.copy(color = Q.mutedFg),
                                    )
                                }
                                Spacer(Modifier.height(6.dp))
                                Column(
                                    Modifier
                                        .fillMaxWidth()
                                        .heightIn(max = 224.dp)
                                        .verticalScroll(rememberScrollState()),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    venueSuggestions.forEach { v ->
                                        VenueSuggestRow(v) {
                                            location = listOf(v.name, v.address)
                                                .filter { it.isNotBlank() }
                                                .joinToString(", ")
                                            venueId = v.id
                                            venueListOpen = false
                                        }
                                    }
                                }
                            } else if (venueListLoaded) {
                                Text(
                                    "Kateqoriyaya uyğun tərəfdaş məkan yoxdur — məkanı sərbəst yaza bilərsiniz.",
                                    style = T.chipXs.copy(color = Q.mutedFg),
                                )
                            }
                        }
                    }
                }
            }
            Row {
                Box(Modifier.weight(1f)) {
                    FormLine("Tarix") {
                        // D-114 (direktiv: „tarix və saat tarix seçici kalendar
                        // ilə açılsın“): etiket tarixin oxunaqlı adı („Sabah“/
                        // „Bu gün"/„Noy 12"), klik KALENDAR dialoqu açır.
                        PickerFieldTrigger(
                            value = dateLabelFor(date.toEpochDay(), profile.today()),
                            icon = Icons.Filled.CalendarMonth,
                            onClick = { dateOpen = true },
                        )
                    }
                }
                Spacer(Modifier.width(12.dp))
                Box(Modifier.weight(1f)) {
                    FormLine("Saat") {
                        // D-114: saat da seçicidir („saat da onunla birlikdə“) —
                        // 24s TimePicker dialoqu; əl ilə yazmaq ləğv.
                        PickerFieldTrigger(
                            value = time,
                            icon = Icons.Filled.Schedule,
                            onClick = { timeOpen = true },
                        )
                    }
                }
            }
            // D-132 (direktiv 2026-11-11: „iştirakçı sayı minimum 2 yazılsın,
            // 2-500 yox“): etiket artıq yuxarı həddi göstərmir — yalnız
            // minimumu (daxili clamp 2..500 qorunur — Rust core pariteti).
            // V2 (Addım 5): MÜDDƏT — tədbir detalının 3-lü info kartı üçün.
            // Sadə seçim siyahısı (30dk → bütün gün); default 2 saat.
            FormLine("Müddət") {
                val durationOptions = listOf(
                    "30 dk" to 30, "1 saat" to 60, "2 saat" to 120,
                    "3 saat" to 180, "4 saat" to 240, "Bütün gün" to 480,
                )
                Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(6.dp)) {
                    durationOptions.forEach { (label, mins) ->
                        val sel = durationMin == mins
                        Text(
                            label,
                            style = T.chipXs.copy(
                                color = if (sel) Q.primaryText else Q.mutedFg,
                                fontWeight = if (sel) androidx.compose.ui.text.font.FontWeight.W700
                                else androidx.compose.ui.text.font.FontWeight.W500,
                            ),
                            modifier = Modifier
                                .background(
                                    if (sel) Q.secondary else Q.card,
                                    RoundedCornerShape(Q.rPill),
                                )
                                .border(
                                    1.dp,
                                    if (sel) Q.primaryText else Q.border,
                                    RoundedCornerShape(Q.rPill),
                                )
                                .pressable(onClick = { durationMin = mins })
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                        )
                    }
                }
            }
            FormLine("İştirakçı sayı (minimum 2)") {
                // D-053: yalnız rəqəm + max 3 rəqəm; dəyər submittə clamp olunur
                QoshulTextField(
                    value = capacityText,
                    onValueChange = { if (it.length <= 3 && it.all(Char::isDigit)) capacityText = it },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Number,
                        imeAction = ImeAction.Done,
                    ),
                )
            }
            // U4-1 (D-097): qonşu FormLine strukturuna keçid — əvvəl sağ sütun
            // nested FormLine idi (öz etiketi + 15dp üst doldurma) → sol dropdown
            // sahəsi ilə eyni bazada düz gəlmirdi (testçinin 31.10 telefon
            // skrinşotundakı "Yaş həddi aşağıda düşür" sinfi). Format/Şəhər və
            // Tarix/Saat sətirləri ilə eyni pattern.
            Row {
                Box(Modifier.weight(1f)) {
                    FormLine("İştirak haqqı") {
                        DropdownLine(host = pickHost, key = "paid", options = listOf("Pulsuz", "Ödənişli"), selected = if (paid) "Ödənişli" else "Pulsuz") {
                            paid = it == "Ödənişli"
                        }
                    }
                }
                Spacer(Modifier.width(12.dp))
                Box(Modifier.weight(1f)) {
                    FormLine(if (paid) "Qiymət (AZN)" else "Yaş həddi") {
                        if (paid) {
                            QoshulTextField(value = price,
                                onValueChange = { price = it.filter { c -> c.isDigit() } },
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Number,
                                    imeAction = ImeAction.Done,
                                ))
                        } else {
                            DropdownLine(
                                host = pickHost, key = "age",
                                options = listOf("Hamı üçün", "16+", "18+", "18–25", "25–35"),
                                selected = ageLimit, onSelect = { ageLimit = it },
                            )
                        }
                    }
                }
            }
            FormLine("Teqlər (vergüllə)") {
                QoshulTextField(value = tags, onValueChange = { tags = it }, hint = "tələbələr, açıq hava, pulsuz")
            }
            Spacer(Modifier.height(12.dp))
            // approval checkbox
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .androidxApprovalToggle { approval = !approval }
                    .padding(vertical = 6.dp),
            ) {
                Box(
                    Modifier
                        .size(20.dp)
                        .background(if (approval) Q.primaryText else Q.card, RoundedCornerShape(Q.rSm.dp))
                        .border(1.4.dp, if (approval) Q.primaryText else Q.border, RoundedCornerShape(Q.rSm.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    if (approval) Icon(Icons.Filled.CheckCircle, null, tint = Q.primaryFg, modifier = Modifier.size(14.dp))
                }
                Spacer(Modifier.width(10.dp))
                Text("Qoşulma istəklərini özüm təsdiqləyim",
                    style = T.bodyXs)
            }
            FormLine("Tədbir haqqında") {
                QoshulTextField(value = desc, onValueChange = { if (it.length <= 2000) desc = it },
                    maxLines = 4, hint = "Birlikdə nə edəcəyik?")
            }
            // V2 (Addım 1): köhnə inline „Tədbir yarat“ düyməsi + ipucu
            // mətni silindi — STICKY FOOTER-dəki „Planı Paylaş“ onları əvəz
            // edir (klaviatura açılanda kəsilmir — 92vh cap).
            } // Loop 37: category != "Tur" bağlanışı
            Spacer(Modifier.height(16.dp))
        }
    }

    // — D-114: TARİX KALENDARI (material3 DatePicker dialoqu) —
    if (dateOpen) {
        val dateState = rememberDatePickerState(
            initialSelectedDateMillis = date.toEpochDay() * 86_400_000L,
        )
        DatePickerDialog(
            onDismissRequest = { dateOpen = false },
            confirmButton = {
                TextButton(onClick = {
                    dateState.selectedDateMillis?.let { ms ->
                        // Loop 21: KEÇMİŞ tarix seçimi RƏDD — tədbir sabiq gündə
                        // yaradıla bilməz (əvvəl keçmiş tarix seçilib göndərilirdi)
                        val picked = Instant.ofEpochMilli(ms).atZone(ZoneOffset.UTC).toLocalDate()
                        if (!picked.isBefore(profile.today())) date = picked
                    }
                    dateOpen = false
                }) { Text("Təsdiqlə") }
            },
            dismissButton = {
                TextButton(onClick = { dateOpen = false }) { Text("Ləğv et") }
            },
        ) {
            DatePicker(state = dateState)
        }
    }

    // — D-114: SAAT SEÇİCİSİ (24s TimePicker dialoqu) —
    if (timeOpen) {
        val parts = time.split(":")
        val timeState = rememberTimePickerState(
            initialHour = parts.getOrNull(0)?.toIntOrNull() ?: 18,
            initialMinute = parts.getOrNull(1)?.toIntOrNull() ?: 0,
            is24Hour = true,
        )
        AlertDialog(
            onDismissRequest = { timeOpen = false },
            title = { Text("Saatı seç", style = T.h3) },
            text = { TimePicker(state = timeState) },
            confirmButton = {
                TextButton(onClick = {
                    time = "%02d:%02d".format(timeState.hour, timeState.minute)
                    timeOpen = false
                }) { Text("Təsdiqlə") }
            },
            dismissButton = {
                TextButton(onClick = { timeOpen = false }) { Text("Ləğv et") }
            },
        )
    }
    // V2 (Addım 6): icma turu forması (tam-ekran dialoq overlay-i)
    if (communityTourOpen) {
        CommunityTourForm(
            engine = tour,
            onDismiss = { communityTourOpen = false },
        )
    }
}

private fun Modifier.androidxApprovalToggle(onClick: () -> Unit): Modifier =
    this.then(Modifier.pressable(onClick = onClick))

/** UI-7 (D-098 → D-114): saat PICKER-dən gəlir — format həmişə HH:MM;
 * regex yalnız müdafiə qalıdır (xarici prefill üçün). */
private val TIME_REGEX = Regex("^([01]?\\d|2[0-3]):[0-5]\\d$")

/** Sadə forma sətri. */
@Composable
private fun FormLine(label: String, content: @Composable () -> Unit) {
    // Loop 21: üst padding 15→12dp — vahid 4dp şəbəkəsi (4/8/12/16);
    // etiket→sahə 7dp qalır (vizual audit qaydası: "cramped text stacking" yox)
    Column(Modifier.padding(top = 12.dp)) {
        Text(label, style = T.label)
        Spacer(Modifier.height(8.dp))
        content()
    }
}

/**
 * D-206: tədbir yaratma məkan avto-tamamlama sətri — ən yaxın tərəfdaş
 * məkan kartı (şəkil + ad + kateqoriya + məsafə). Toxunuş → sahə doldurulur
 * + events.venue_id əlaqələnir (FOSSASIA Open Event autocomplete patterni:
 * təklif siyahısı + sərbəst mətn birlikdə).
 */
@Composable
private fun VenueSuggestRow(
    v: az.qoshul.app.features.venues.VenueNearbyData,
    onClick: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .glassCard(RoundedCornerShape(12.dp))
            .pressable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
    ) {
        VenueImage(
            imageUrl = v.imageUrl,
            assetKey = v.image,
            category = v.category,
            contentDescription = v.name,
            modifier = Modifier.size(width = 52.dp, height = 40.dp),
        )
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(v.name.ifBlank { "Məkan" }, style = T.bodySmW, maxLines = 1)
            Spacer(Modifier.height(2.dp))
            Text("${v.category} · ${v.priceRange}", style = T.meta, maxLines = 1)
        }
        val d = v.distanceM
        if (d != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.NearMe, null, tint = Q.mutedFg, modifier = Modifier.size(12.dp))
                Spacer(Modifier.width(4.dp))
                Text(formatDistanceKm(d), style = T.meta)
            }
        }
        Spacer(Modifier.width(6.dp))
        Icon(Icons.Filled.NorthEast, null, tint = Q.mutedFg, modifier = Modifier.size(14.dp))
    }
}

/**
 * D-114: tarix/saat sahəsi — DropdownLine görünüşü ilə eyni dil (ikon +
 * dəyər + çevrilən chevron YOX — dialoq açılır), amma pick host-u YOX:
 * klik material3 kalendar/saat dialoqu açır.
 */
@Composable
private fun PickerFieldTrigger(
    value: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .scaleTap(interaction)
            .androidxPickerFieldTap(interaction, onClick)
            .androidxDropdownBg()
            .padding(horizontal = 12.dp, vertical = 12.dp),
    ) {
        Icon(icon, null, tint = Q.mutedFg, modifier = Modifier.size(17.dp))
        Spacer(Modifier.width(8.dp))
        Text(value, style = T.input, modifier = Modifier.weight(1f))
        Icon(
            Icons.Filled.ExpandMore, "seç",
            tint = Q.mutedFg,
            modifier = Modifier.size(18.dp),
        )
    }
}

private fun Modifier.androidxPickerFieldTap(
    interaction: MutableInteractionSource,
    onClick: () -> Unit,
): Modifier = this.then(
    Modifier.clickable(interactionSource = interaction, indication = null, onClick = onClick)
)

/** D-089: dropdown — üzərinə çıxan seçim paneli (PickHostOverlay
 * vasitəsilə, sheet-in kök Box-ında; əvvəlki 200dp scroll siyahısı
 * ləğv — "sürüşdürmək yerinə üzərinə çıxan format" direktivi).
 * Trigger: input sahəsi + çevrilən chevron. */
@Composable
fun DropdownLine(
    host: PickHostState,
    key: String,
    options: List<String>,
    selected: String,
    onSelect: (String) -> Unit,
) {
    val open = host.openReq?.key == key
    val chev by animateFloatAsState(
        targetValue = if (open) 180f else 0f,
        animationSpec = tween(Motion.D1, easing = Motion.ease),
        label = "ddChev",
    )
    Box(
        Modifier
            .fillMaxWidth()
            .pickAnchor(host, key)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .androidxDropdownBg()
                .androidxDropdownClick {
                    host.toggle(key, options.map { PickOption(it) }, selected, onSelect)
                }
                .padding(horizontal = 12.dp, vertical = 12.dp),
        ) {
            Text(
                selected.ifEmpty { "Seç" }, style = T.input,
                modifier = Modifier.weight(1f),
            )
            Icon(
                Icons.Filled.ExpandMore, if (open) "bağla" else "seç",
                tint = if (open) Q.primaryText else Q.mutedFg,
                modifier = Modifier.size(18.dp).rotate(chev),
            )
        }
    }
}

private fun Modifier.androidxDropdownBg(): Modifier = this.then(
    Modifier
        // D-058: input sahəsi — reference 16px radius
        .glassCard(RoundedCornerShape(16.dp))
)

private fun Modifier.androidxDropdownClick(onClick: () -> Unit): Modifier =
    this.then(Modifier.pressable(onClick = onClick))

// ═══════════════════════════════════════════════════════════════════
// Bitirmə axını — Flutter finish_activity_sheet.dart portu (D-026 L.3)
// ═══════════════════════════════════════════════════════════════════

/**
 * Təşkilatçı bitirmə axını: statik QR → şəkil → taq → nəticə.
 * Təşkilatçı +50, hər taq edilən +25 Endirim XP.
 */
@Composable
fun FinishActivitySheet(
    profile: ProfileEngine, events: EventsEngine, venue: VenueEngine,
    event: QoshulEvent,
    onDismiss: () -> Unit,
) {
    var step by rememberSaveable { mutableIntStateOf(0) }
    val tagged = rememberSaveable { mutableStateOf(setOf<String>()) }
    val sharedPhotos = rememberSaveable { mutableStateOf(setOf<Int>()) }
    var result by remember { mutableStateOf<ActivityXpResult?>(null) }
    val st by profile.state.collectAsStateWithLifecycle()

    // U1.2 (UI-16): GERİ bir addım geri; 1-ci addımda / nəticədə bağlanır
    // (əvvəl: back hər addımda sheet-i qapatırdı — audit UI-16).
    BackHandler {
        if (result != null || step == 0) onDismiss() else step--
    }
    val acct = venue.venueXpFor(event.venueId ?: "")
    val participants = profile.dataSource.people.take(event.participants.coerceIn(1, 5))

    SheetScaffold(onDismiss = onDismiss) {
        Column(Modifier.padding(horizontal = 20.dp)) {
            Text("Tədbiri bitir — „${event.title}“",
                style = T.personName)
            Spacer(Modifier.height(4.dp))
            Text(
                "Obyektin statik QR-ı → şəkil paylaş → iştirakçıları taq et → " +
                    "Endirim Qoşul Coin paylanır (təşkilatçı +${XpRules.ORGANIZER_XP}, " +
                    "hər taq +${XpRules.TAGGED_PARTICIPANT_XP}).",
                style = T.chipXs.copy(color = Q.mutedFg),
            )
            Spacer(Modifier.height(16.dp))
            if (acct == null) {
                EmptyState(icon = Icons.Filled.WorkspacePremium,
                    text = "Bu tədbir partnyor obyektinə bağlı deyil.")
            } else when (step) {
                0 -> {
                    // — statik QR —
                    PopIn {
                        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                            // D-063: 148→200dp — kamera üçün etibarlı oxuma ölçüsü
                            // (vizual audit: "~160dp looks too small for reliable scanning")
                            QrCode(payload = "STATIC-${acct.venueId}-${acct.venueName}", size = 200.dp)
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Text(
                        "${acct.venueName} · obyektin statik QR-ı.\n" +
                            "Kassada və ya çıxışda oxu — tədbir obyektlə əlaqələnir.",
                        style = T.chipXs.copy(color = Q.mutedFg),
                        modifier = Modifier.fillMaxWidth(),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    )
                    Spacer(Modifier.height(16.dp))
                    Button(
                        onClick = { step = 1 },
                        modifier = Modifier.fillMaxWidth().height(52.dp),
                        shape = RoundedCornerShape(Q.rPill),
                        colors = ButtonDefaults.buttonColors(containerColor = Q.primary, contentColor = Q.primaryFg),
                    ) {
                        Icon(Icons.Filled.QrCodeScanner, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("QR-ı oxudum", style = T.button)
                    }
                }
                1 -> {
                    // — şəkil paylaşımı —
                    Text("Şəkilləri paylaş",
                        style = T.bodySmBold.copy(color = Q.mutedFg))
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Şəkli yalnız SƏN (təşkilatçı) paylaşa bilərsən — Aktivite şəkilləri " +
                            "obyektin biznes hesabına düşür (İnstagram-model).",
                        style = T.chipXs.copy(color = Q.mutedFg),
                    )
                    Spacer(Modifier.height(12.dp))
                    Row {
                        (0..2).forEach { i ->
                            val sel = i in sharedPhotos.value
                            Box(
                                Modifier
                                    .weight(1f)
                                    .padding(end = if (i < 2) 10.dp else 0.dp)
                                    .height(92.dp)
                                    .androidxPhotoTile(sel) { sharedPhotos.value = if (sel) sharedPhotos.value - i else sharedPhotos.value + i },
                                contentAlignment = Alignment.Center,
                            ) {
                                if (sel) Icon(Icons.Filled.CheckCircle, null, tint = Q.primaryText, modifier = Modifier.size(30.dp))
                                else Icon(Icons.Filled.AddPhotoAlternate, null,
                                    tint = Q.mutedFg.copy(alpha = 0.7f), modifier = Modifier.size(26.dp))
                            }
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    Button(
                        onClick = { step = 2 },
                        enabled = sharedPhotos.value.isNotEmpty(),
                        modifier = Modifier.fillMaxWidth().height(52.dp),
                        shape = RoundedCornerShape(Q.rPill),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Q.primary, contentColor = Q.primaryFg,
                            disabledContainerColor = Q.muted, disabledContentColor = Q.mutedFg),
                    ) {
                        Icon(Icons.Filled.Share, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            if (sharedPhotos.value.isEmpty()) "Ən azı bir şəkil seç"
                            else "${sharedPhotos.value.size} şəkli biznes hesabına paylaş",
                            style = T.button,
                        )
                    }
                }
                2 -> {
                    // — taq —
                    Text("İştirakçıları taq et",
                        style = T.bodySmBold.copy(color = Q.mutedFg))
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Taq edilməyən iştirakçı Qoşul Coin almır. Hər taq edilənə " +
                            "+${XpRules.TAGGED_PARTICIPANT_XP} Qoşul Coin, sənə təşkilatçı kimi " +
                            "+${XpRules.ORGANIZER_XP} Qoşul Coin",
                        style = T.chipXs.copy(color = Q.mutedFg),
                    )
                    Spacer(Modifier.height(12.dp))
                    participants.forEach { p ->
                        val sel = p.id in tagged.value
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 8.dp)
                                .androidxTagRow(sel) { tagged.value = if (sel) tagged.value - p.id else tagged.value + p.id }
                                .padding(10.dp),
                        ) {
                            Box(
                                Modifier.size(32.dp).background(Q.muted, CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(p.firstName.take(1), style = T.metaBold)
                            }
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(p.fullName, style = T.metaBold)
                                Text("${p.distanceLabel} · ortaq maraq", style = T.metaSm)
                            }
                            Icon(
                                if (sel) Icons.Filled.CheckCircle else Icons.Outlined.Circle, null,
                                tint = if (sel) Q.primaryText else Q.mutedFg, modifier = Modifier.size(21.dp),
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    // canlı XP önizləməsi
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .androidxPreviewBg()
                            .padding(12.dp)
                    ) {
                        XpRow("Sən (təşkilatçı)", "+${XpRules.ORGANIZER_XP} Qoşul Coin", Icons.Filled.WorkspacePremium)
                        Spacer(Modifier.height(4.dp))
                        XpRow("Taq edilən ${tagged.value.size} iştirakçı",
                            "+${tagged.value.size * XpRules.TAGGED_PARTICIPANT_XP} Qoşul Coin", Icons.Filled.Groups)
                        Spacer(Modifier.height(8.dp))
                        Box(Modifier.fillMaxWidth().height(1.dp).androidxFooterDivider())
                        Spacer(Modifier.height(8.dp))
                        XpRow("Cəmi paylanacaq",
                            "+${XpRules.ORGANIZER_XP + tagged.value.size * XpRules.TAGGED_PARTICIPANT_XP} Qoşul Coin",
                            Icons.Filled.Toll)
                    }
                    Spacer(Modifier.height(14.dp))
                    Button(
                        onClick = {
                            result = events.finishActivity(event, tagged.value.toList())
                            step = 3
                        },
                        enabled = tagged.value.isNotEmpty(),
                        modifier = Modifier.fillMaxWidth().height(52.dp),
                        shape = RoundedCornerShape(Q.rPill),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Q.primary, contentColor = Q.primaryFg,
                            disabledContainerColor = Q.muted, disabledContentColor = Q.mutedFg),
                    ) {
                        Icon(Icons.Filled.WorkspacePremium, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            if (tagged.value.isEmpty()) "Ən azı bir iştirakçı taq et" else "Bitir və Qoşul Coin payla",
                            style = T.button,
                        )
                    }
                }
                else -> {
                    // — nəticə —
                    val r = result
                    if (r == null) {
                        EmptyState(icon = Icons.Filled.WorkspacePremium, text = "Coin paylanmadı — yenidən cəhd et.")
                    } else {
                        PopIn {
                            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                                Box(Modifier.size(62.dp).background(Q.primary, CircleShape),
                                    contentAlignment = Alignment.Center) {
                                    Icon(az.qoshul.app.core.ui.emojiEventsIcon, null, tint = Q.primaryFg,
                                        modifier = Modifier.size(32.dp))
                                }
                                Spacer(Modifier.height(14.dp))
                                Text("Aktivite bitdi!", style = T.personName)
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    "${sharedPhotos.value.size} şəkil ${r.venueName}-in biznes hesabına düşdü. " +
                                        "${r.taggedCount} iştirakçı taq edildi — hər birinə " +
                                        "+${r.perParticipantXp} Endirim Coin yazıldı.",
                                    style = T.chipXs.copy(color = Q.mutedFg),
                                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                )
                                Spacer(Modifier.height(16.dp))
                                KvRow("Sənə (təşkilatçı)", "+${r.organizerXp} Qoşul Coin · ${r.venueName} bazası")
                                KvRow("İştirakçılara", "+${r.participantsTotal} Qoşul Coin (hərəsinə ${r.perParticipantXp})")
                                KvRow("Yeni balansın", "${acct.balance} Qoşul Coin")
                                Spacer(Modifier.height(14.dp))
                                Text(
                                    "Qoşul Coin yalnız ${r.venueName} bazasında keçərlidir — digər obyektdən " +
                                        "endirim almaq olmaz (ayrı baza qaydası).",
                                    style = T.metaSm,
                                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                )
                                Spacer(Modifier.height(14.dp))
                                Button(
                                    onClick = onDismiss,
                                    modifier = Modifier.fillMaxWidth().height(52.dp),
                                    shape = RoundedCornerShape(Q.rPill),
                                    colors = ButtonDefaults.buttonColors(containerColor = Q.primary, contentColor = Q.primaryFg),
                                ) { Text("Əla!", style = T.button) }
                            }
                        }
                    }
                }
            }
            // D-063: 24→8dp — SheetScaffold özü artıq 24dp alt boşluq verir
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun XpRow(label: String, value: String, icon: androidx.compose.ui.graphics.vector.ImageVector) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = Q.primaryText, modifier = Modifier.size(14.dp))
        Spacer(Modifier.width(8.dp))
        Text(label, style = T.bodySm.copy(color = Q.mutedFg), modifier = Modifier.weight(1f))
        Text(value, style = T.metaBold.copy(color = Q.primaryText))
    }
}

@Composable
private fun KvRow(k: String, v: String) {
    Row(
        Modifier.fillMaxWidth().padding(bottom = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(k, style = T.bodySm.copy(color = Q.mutedFg))
        Text(v, style = T.bodySmBold.copy(color = Q.primaryText))
    }
}

private fun Modifier.androidxPhotoTile(sel: Boolean, onClick: () -> Unit): Modifier = this.then(
    Modifier
        .pressable(onClick = onClick)
        .background(if (sel) Q.secondary else Q.muted, RoundedCornerShape(Q.rMd.dp))
        .border(
            if (sel) 2.dp else 1.dp,
            if (sel) Q.primaryText else Q.border,
            RoundedCornerShape(Q.rMd.dp),
        )
)

private fun Modifier.androidxTagRow(sel: Boolean, onClick: () -> Unit): Modifier = this.then(
    Modifier
        .pressable(onClick = onClick)
        .background(if (sel) Q.secondary else Q.card, RoundedCornerShape(Q.rMd.dp))
        .border(
            if (sel) 2.dp else 1.dp,
            if (sel) Q.primaryText else Q.border,
            RoundedCornerShape(Q.rMd.dp),
        )
)

private fun Modifier.androidxPreviewBg(): Modifier = this.then(
    Modifier
        .background(Q.secondary, RoundedCornerShape(Q.rMd.dp))
        .border(1.dp, Q.border, RoundedCornerShape(Q.rMd.dp))
)

private fun Modifier.androidxFooterDivider(): Modifier = this.then(Modifier.background(Q.border))
