package az.qoshul.app.features.events

import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.background
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.NearMe
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.HourglassEmpty
import androidx.compose.material.icons.filled.LocalCafe
import androidx.compose.material.icons.filled.MilitaryTech
import androidx.compose.material.icons.filled.NorthEast
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.SportsVolleyball
import androidx.compose.material.icons.filled.Terrain
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Casino
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.VolunteerActivism
import androidx.compose.material.icons.filled.Flight
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Hiking
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.TableRestaurant
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material.icons.outlined.AddCircleOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.Image
import az.qoshul.app.core.data.RemoteContent
import az.qoshul.app.core.engine.EcosystemEngine
import az.qoshul.app.core.engine.EventsEngine
import az.qoshul.app.core.engine.NotificationEngine
import az.qoshul.app.core.engine.ProfileEngine
import az.qoshul.app.core.engine.QrEngine
import az.qoshul.app.core.engine.TourEngine
import az.qoshul.app.core.engine.VenueEngine
import az.qoshul.app.core.glass.glassCard
import az.qoshul.app.core.theme.Q
import az.qoshul.app.core.model.QoshulEvent
import az.qoshul.app.core.model.XpRules
import az.qoshul.app.core.motion.Motion
import az.qoshul.app.core.motion.StaggerIn
import az.qoshul.app.core.motion.scaleTap
import az.qoshul.app.core.motion.pressable
import az.qoshul.app.core.theme.Onest
import az.qoshul.app.core.theme.T
import az.qoshul.app.core.ui.CommunityBanner
import az.qoshul.app.core.ui.EmptyState
import az.qoshul.app.core.ui.MapFocusState
import az.qoshul.app.core.ui.SelectBoxTrigger
import az.qoshul.app.core.ui.PickHostOverlay
import az.qoshul.app.core.ui.PickOption
import az.qoshul.app.core.ui.pickAnchor
import az.qoshul.app.core.ui.pickHost
import az.qoshul.app.core.ui.rememberPickHostState
import az.qoshul.app.core.ui.NavState
import az.qoshul.app.core.ui.Route
import az.qoshul.app.core.ui.SafetyNote
import az.qoshul.app.core.ui.SearchBarField
import az.qoshul.app.core.ui.SectionHeading
import az.qoshul.app.core.ui.SectionLink
import az.qoshul.app.core.ui.Segmented
import az.qoshul.app.core.ui.imagePaint
import kotlinx.coroutines.launch

/**
 * Tədbirlər görünüşü — Flutter events_screen.dart portu (ROL TAB 3, D-034):
 * Kəşfin "Tədbirlər" daxili tabı: axtarış (pinned), kateqoriya çipləri,
 * Yaxınlaşan / Mənim tədbirlərim / Yaratdığım + D-026 L.1 sıralama.
 * D-055: onFinishActivity/onOpenChat ötürülür — bitirmə axını və qrup
 * söhbəti keçidi əvvəl MainAktivite-də kəsılırdı.
 */
@Composable
fun EventsScreen(
    profile: ProfileEngine, events: EventsEngine, venue: VenueEngine, tours: TourEngine, notif: NotificationEngine, ecosystem: EcosystemEngine, qr: QrEngine,
    nav: NavState,
    focus: MapFocusState,
    onFinishActivity: (QoshulEvent) -> Unit = {},
    onOpenChat: (QoshulEvent) -> Unit = {},
    // D-125: üst tab zolağı (FeedScreen-dən) — opsional, LC-nin ilk elementi
    // kimi məzmunla birgə sürüşür; birbaşa istifadədə (PickerOverlayTest) yoxdur.
    /** V2 (Addım 3): „İlk Planı Sən Yarat!“ CTA kartı üçün create açarı. */
    onCreate: (() -> Unit)? = null,
) {
    var tab by remember { mutableIntStateOf(0) }
    var search by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("Hamısı") }
    // Loop 33 (direktiv 2.1): ALT KATEQORİYA — „Yarat“ ekranındakı TAM
    // kateqoriya siyahısı (Qəhvə, Çay söhbəti, Piknik, At sürmə, Quş
    // müşahidəsi, Voleybol, Padel, Tennis, Dil mübadiləsi, Qaçış, Seminar,
    // Kino, Teatr və s. — dataSource.allCategories) tədbir filtrinə inteqrasiya.
    var subcategory by remember { mutableStateOf("Bütün") }
    // Loop 33 (direktiv 2.2): ümumi filtrlər — tarix, məsafə (şəhər
    // mərkəzindən), ödəniş statusu, maraq dairəsi.
    var dateFilter by remember { mutableStateOf("Hamısı") }
    var distanceFilter by remember { mutableStateOf("Hamısı") }
    var priceFilter by remember { mutableStateOf("Hamısı") }
    var interestOnly by remember { mutableStateOf(false) }
    // ═══ V2 (Addım 5): 7 günlük tarix lenti + sürətli açarlar ═══
    // stripDay: null = Hamısı; seçilən gün = 1-toxunuşlu filtr.
    var stripDay by remember { mutableStateOf<Int?>(null) }
    var nearOnly by remember { mutableStateOf(false) }
    var partnerOnly by remember { mutableStateOf(false) }
    var freeOnly by remember { mutableStateOf(false) }
    var tourOnly by remember { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var detailEvent by remember { mutableStateOf<QoshulEvent?>(null) }
    // D-089: kateqoriya pick host-u — root Box host, trigger anchor ölçür
    val pickHost = rememberPickHostState()

    // D-110: kateqoriya ikonları + izahları (selector box panel sətirləri);
    // direktiv „biznes ilə əlaəqli yerləri sil“ — „Biznes və karyera“ qrupu
    // filterdən çıxarıldı (biznes məzmunu tərəfdaş/şirkət axınına aiddir,
    // sosial kəşf axınında YOX — D-115)
    val groupIcons = linkedMapOf(
        "Hamısı" to Icons.Filled.Explore, "İdman" to Icons.Filled.SportsVolleyball,
        "Təbiət" to Icons.Filled.Terrain, "Mədəniyyət" to Icons.Filled.AccountBalance,
        "Musiqi" to Icons.Filled.MusicNote, "Yemək və içki" to Icons.Filled.LocalCafe,
        "Təhsil" to Icons.AutoMirrored.Filled.MenuBook, "Texnologiya" to Icons.Filled.Memory, // U4-4: MenuBook AutoMirrored
        "Oyunlar" to Icons.Filled.Casino,
        "İncəsənət" to Icons.Filled.Palette, "Könüllülük" to Icons.Filled.VolunteerActivism,
        "Səyahət və digər" to Icons.Filled.Flight,
    )
    val groupHints = mapOf(
        "Hamısı" to "Bütün kateqoriyalarda axtarış",
        "İdman" to "Futbol, voleybol, qaçış, fitnes",
        "Təbiət" to "Yürüşlər, pikniklər, açıq hava",
        "Mədəniyyət" to "Teatr, muzey, sərgilər",
        "Musiqi" to "Canlı musiqi, konsertlər",
        "Yemək və içki" to "Kafe, restoran, qəhvə görüşləri",
        "Təhsil" to "Dil klubları, seminarlar, kurslar",
        "Texnologiya" to "IT görüşlər, hackathonlar",
        "Oyunlar" to "Stolüstü oyunlar, oyun gecələri",
        "İncəsənət" to "Rəsm, foto, dizayn",
        "Könüllülük" to "Xeyriyyə aksiyaları, təmizlik",
        "Səyahət və digər" to "Səfərlər və digər tədbirlər",
    )

    // D-126: axtarışa uyğun şəhər nəticələri (üst 5, A-Z) — hesablama
    // LazyColumn-dən ƏVVƏL (LazyListScope @Composable kontekst deyil);
    // filtr yalnız axtarış mətnindən asılıdır, „selected“ işarəsi st.city
    // dəyişəndə recompose ilə yenilənir.
    val cityHits = remember(search) {
        if (search.isBlank()) emptyList()
        else profile.dataSource.cities.filter {
            it.name.lowercase().contains(search.lowercase())
        }.take(5)
    }

    // D-125 (direktiv: „ana menyuda şəhər və tabların olduğu yeri
    // sürüşdürərkən sabit yox adi qalacağı moda gətir“): tablar (ötürüldükdə)
    // və axtarış sətri LC-nin İLK elementləridir — sabit deyil, məzmunla
    // sürüşür (köhnə Column+pinned-Box ləğv; axtarışın altındakı 6+4dp
    // ritm bottom-10dp-də qorunub).
    Box(Modifier.fillMaxSize().pickHost(pickHost)) {
        val st by profile.state.collectAsStateWithLifecycle()
        // Loop 78 (D-132): LazyColumn Modifier.fillMaxSize() — v2 sinxronunda
        // modifier itmişdi: ölçü olmadan siyahı 0 genişlikdə render olunur
        // (ekran tam boş — probe-events-overlay PNG sübutu). AxinScreen
        // naxışı ilə eyniləşdirildi (fillMaxSize).
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(
                start = 20.dp, end = 20.dp, top = 0.dp, bottom = 132.dp
            ),
        ) {
            // 0.96: Tədbirlər tabı ANA MENYUDAN TAM AYRIDIR — daxili tab
            // zolağı (Sənin üçün/Paylaşımlar) burada GÖRÜNMÜR (istifadəçi direktivi)
            item(key = "eventsSearch") {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp, bottom = 10.dp)
                ) {
                    SearchBarField(value = search, onValueChange = { search = it }, hint = "Tədbir və ya şəhər axtar...")
                }
            }
            // — D-126: Şəhərlər bölməsi — Ana menyunun hər iki görünüşündə eyni
            // axtarış dili (FeedScreen pariteti): şəhər adına tuş olanda üst 5
            // nəticə; seçəndə şəhər dəyişir (tədbir siyahısı yeni şəhərə keçir),
            // axtarış təmizlənir.
            if (cityHits.isNotEmpty()) {
                item(key = "cityHitsHeading") {
                    SectionHeading(
                        title = "Şəhərlər", icon = Icons.Filled.LocationOn,
                        trailing = {
                            Text("${cityHits.size} nəticə", style = T.chipXs.copy(fontWeight = FontWeight.W600, color = Q.mutedFg))
                        },
                    )
                }
                items(cityHits, key = { "city-${it.name}" }) { c ->
                    val selected = st.city == c.name
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .pressable(onClick = {
                                profile.setCity(c.name)
                                search = ""
                            })
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                    ) {
                        Icon(
                            Icons.Filled.LocationOn, null,
                            tint = if (selected) Q.primaryText else Q.mutedFg,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            c.name,
                            style = T.personName.copy(
                                fontWeight = if (selected) FontWeight.W700 else FontWeight.W500,
                                color = if (selected) Q.primaryText else Q.foreground,
                            ),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            c.region,
                            style = T.metaSm.copy(color = Q.mutedFg),
                            modifier = Modifier.weight(1f),
                        )
                        if (selected) {
                            Icon(Icons.Filled.Check, null, tint = Q.primaryText, modifier = Modifier.size(18.dp))
                        }
                    }
                }
                item(key = "cityHitsSpace") { Spacer(Modifier.height(12.dp)) }
            }
            // ── Loop 37 (direktiv 5.3 — „Tədbirlər bölməsindəki axtarış
            // sisteminə turlar və məkanlar da inteqrasiya edilsin. Axtarış
            // nəticələri alt-alta, vizual olaraq zəngin və estetik kartlarla
            // göstərilsin“): axtarış aktiv olanda TUR və MƏKAN nəticələri
            // tam-en zəngin kartlarla göstərilir (tədbirlər öz siyahısında
            // aşağıda davam edir). ──
            if (search.trim().length >= 2) {
                val qLow = search.trim().lowercase()
                val tourHits = st.tours.filter {
                    !it.cancelled &&
                        "${it.title} ${it.company} ${it.category} ${it.startPoint}"
                            .lowercase().contains(qLow)
                }
                val venueHits = venue.partners.filter { v ->
                    (st.city.isBlank() || v.city == st.city) &&
                        "${v.name} ${v.category} ${v.address}".lowercase().contains(qLow)
                }
                if (tourHits.isNotEmpty()) {
                    item(key = "tourHitsHeading") {
                        SectionHeading(
                            title = "Turlar", icon = Icons.Filled.Hiking,
                            trailing = {
                                Text(
                                    "${tourHits.size} nəticə",
                                    style = T.chipXs.copy(fontWeight = FontWeight.W600, color = Q.mutedFg),
                                )
                            },
                        )
                    }
                    items(tourHits, key = { "srch-tour-${it.id}" }) { t ->
                        TourResultCard(t) { nav.push(Route.TourDetail(t.id)) }
                        Spacer(Modifier.height(12.dp))
                    }
                }
                if (venueHits.isNotEmpty()) {
                    item(key = "venueHitsHeading") {
                        SectionHeading(
                            title = "Məkanlar", icon = Icons.Filled.Storefront,
                            trailing = {
                                Text(
                                    "${venueHits.size} nəticə",
                                    style = T.chipXs.copy(fontWeight = FontWeight.W600, color = Q.mutedFg),
                                )
                            },
                        )
                    }
                    items(venueHits, key = { "srch-venue-${it.id}" }) { v ->
                        VenueResultCard(v) { nav.push(Route.VenueDetail(v.id)) }
                        Spacer(Modifier.height(12.dp))
                    }
                }
                if (tourHits.isEmpty() && venueHits.isEmpty()) {
                    item(key = "tourVenueNoHit") {
                        Text(
                            "„$search“ üzrə tur və ya məkan tapılmadı (tədbirlər aşağıda).",
                            style = T.metaSm.copy(color = Q.mutedFg),
                            modifier = Modifier.padding(vertical = 8.dp),
                        )
                    }
                }
            }
                // — kateqoriya çipləri —
                item {
                    StaggerIn(0) {
                        // D-110: selector box — etiket + cari dəyər qutusu; panel
                        // siyahının ÜZƏRİNƏ çıxır (PickHostOverlay, vahid sütun)
                        SelectBoxTrigger(
                            fieldLabel = "Kateqoriya",
                            value = category,
                            icon = groupIcons[category] ?: Icons.Filled.Explore,
                            open = pickHost.openReq?.key == "cat",
                            onClick = {
                                pickHost.toggle(
                                    "cat",
                                    groupIcons.map {
                                        PickOption(it.key, it.value, groupHints[it.key])
                                    },
                                    category,
                                ) {
                                    category = it
                                    // qrup dəyişəndə alt kateqoriya sıfırlanır
                                    subcategory = "Bütün"
                                }
                            },
                            modifier = Modifier.pickAnchor(pickHost, "cat"),
                        )
                    }
                }
                // — Loop 33 (direktiv 2.1): ALT KATEQORİYA seçimi — tam
                // siyahı („Yarat“ pariteti); qrup seçilibsə yalnız həmin
                // qrupun alt kateqoriyaları göstərilir.
                // §3.4: kateqoriya və alt-kateqoriya arasında eyni ritm (10dp)
                item(key = "v2SubcatGap") { Spacer(Modifier.height(12.dp)) }
                item(key = "eventSubcategory") {
                    StaggerIn(0) {
                        val subOptions = if (category == "Hamısı") profile.dataSource.allCategories
                        else profile.dataSource.allCategories.filter { profile.dataSource.groupOf(it) == category }
                        SelectBoxTrigger(
                            fieldLabel = "Alt kateqoriya",
                            value = subcategory,
                            icon = if (subcategory == "Bütün") Icons.Filled.Explore
                        else groupIcons[profile.dataSource.groupOf(subcategory)] ?: Icons.Filled.Category,
                            open = pickHost.openReq?.key == "sub",
                            onClick = {
                                pickHost.toggle(
                                    "sub",
                                    (listOf("Bütün") + subOptions).map { s ->
                                        PickOption(
                                            s,
                                            if (s == "Bütün") Icons.Filled.Explore
                                            else groupIcons[profile.dataSource.groupOf(s)],
                                            if (s == "Bütün") "Bütün alt kateqoriyalar"
                                            else profile.dataSource.groupOf(s),
                                        )
                                    },
                                    subcategory,
                                ) { sub ->
                                    subcategory = sub
                                    // alt kateqoriya başqa qrupdandırsa qrupu ona uyğunlaşdır
                                    if (sub != "Bütün" && category != profile.dataSource.groupOf(sub)) {
                                        category = profile.dataSource.groupOf(sub)
                                    }
                                }
                            },
                            modifier = Modifier.pickAnchor(pickHost, "sub"),
                        )
                    }
                }
                // ═══ V2 (Addım 5): 7 GÜNLÜK ÜFİQİ TARİX LENTİ — „B.e 10“
                // .. „B. 16“ dinamik, bu günündən başlayır; bir toxunuşla
                // həmin günün tədbirləri süzülür (ağır təqvim menyusu YOX).
                item(key = "v2DateStrip") {
                    // §3.3 (Green Campus spec): TAM AY — ayın HƏR günü toxunma
                    // ilə hər iki istiqamətdə scroll edilərək çatılmalıdır
                    // (18-dən sonrakılar da); ox düymələri YOX; LazyRow +
                    // stabil tarix açarları + qorunan scroll state.
                    val todayD = java.time.LocalDate.now()
                    val firstD = todayD.withDayOfMonth(1)
                    val total = todayD.lengthOfMonth()
                    val days = (0 until total).map { firstD.plusDays(it.toLong()) }
                    androidx.compose.foundation.lazy.LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        // „Bütün“ — lenti sıfırlayır („Hamısı“ DEYİL —
                        // kateqoriya triggeri ilə mətn toqquşması olmasın)
                        item(key = "v2DateAll") {
                            DateStripCell(
                                top = "Bütün", bottom = "",
                                active = stripDay == null,
                            ) { stripDay = null }
                        }
                        items(days.size, key = { i -> "v2Date-${days[i].toEpochDay()}" }) { i ->
                            val d = days[i]
                            val epoch = d.toEpochDay().toInt()
                            val dow = when (d.dayOfWeek) {
                                java.time.DayOfWeek.MONDAY -> "B.e"
                                java.time.DayOfWeek.TUESDAY -> "Ç.a"
                                java.time.DayOfWeek.WEDNESDAY -> "Ç"
                                java.time.DayOfWeek.THURSDAY -> "C.a"
                                java.time.DayOfWeek.FRIDAY -> "C"
                                java.time.DayOfWeek.SATURDAY -> "Ş"
                                else -> "B"
                            }
                            DateStripCell(
                                top = dow, bottom = "${d.dayOfMonth}",
                                active = stripDay == epoch,
                            ) { stripDay = if (stripDay == epoch) null else epoch }
                        }
                    }
                }
                // — V2 (Addım 5): SÜRƏTLİ FİLTR AÇARLARI — bir-toxunuşlu
                // toggle pillər (spec: Yaxınlıqda · Partnyor Məkan ·
                // Ödənişsiz · Turlar & Ekskursiyalar · Kateqoriyalar).
                item(key = "eventFilters") {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        FilterPill(
                            label = "Yaxınlıqda",
                            active = nearOnly,
                            icon = Icons.Filled.NearMe,
                            modifier = Modifier.weight(1f, fill = false),
                            onClick = { nearOnly = !nearOnly },
                        )
                        FilterPill(
                            label = "Partnyor Məkan",
                            active = partnerOnly,
                            icon = Icons.Filled.Storefront,
                            modifier = Modifier.weight(1f, fill = false),
                            onClick = { partnerOnly = !partnerOnly },
                        )
                        FilterPill(
                            label = "Ödənişsiz",
                            active = freeOnly,
                            icon = Icons.Filled.VolunteerActivism,
                            modifier = Modifier.weight(1f, fill = false),
                            onClick = { freeOnly = !freeOnly },
                        )
                        FilterPill(
                            label = "Turlar",
                            active = tourOnly,
                            icon = Icons.Filled.Hiking,
                            modifier = Modifier.weight(1f, fill = false),
                            onClick = { tourOnly = !tourOnly },
                        )
                        FilterPill(
                            label = "Kateqoriyalar",
                            active = category != "Hamısı" || subcategory != "Bütün",
                            icon = Icons.Filled.Category,
                            modifier = Modifier.pickAnchor(pickHost, "cat-v2").weight(1f, fill = false),
                            onClick = {
                                pickHost.toggle(
                                    "cat-v2",
                                    groupIcons.map { PickOption(it.key, it.value, groupHints[it.key]) },
                                    category,
                                ) { picked ->
                                    category = picked
                                    subcategory = "Bütün"
                                }
                            },
                        )
                        FilterPill(
                            label = "Maraqlarım",
                            active = interestOnly,
                            icon = Icons.Filled.Favorite,
                            onClick = { interestOnly = !interestOnly },
                        )
                    }
                }
                // D-063: çiplər → seqment                // D-063: çiplər → seqment 20dp ayrılıq (tək kontrol zolağı kimi
                // birləşib görünürdü — vizual audit tapıntısı)
                item { Spacer(Modifier.height(4.dp)) }
                item {
                    StaggerIn(1) {
                        Segmented(
                            labels = listOf("Yaxınlaşan", "Mənim tədbirlərim", "Yaratdığım"),
                            active = tab, onChanged = { tab = it },
                        )
                    }
                }

                val q = search.lowercase()
                fun ok(vararg parts: String) = q.isEmpty() || parts.joinToString(" ").lowercase().contains(q)
                // D-053 fix: "Yaxınlaşan" artıq tarixə görə artan sıralanır —
                // əvvəl yeni yaradılan tədbir index 0-a düşdüyündən gələcək
                // həftənin tədbiri bu gününkündən öndə görünürdü.
                val upcoming = st.events.filter { !it.past && ok(it.title, it.location, it.category, it.city) }
                    .sortedBy { it.epochDay }
                // Loop 85 (eyni sahə axtarışı): „Mənim“ və „Yaratdığım“
                // tabları əvvəl YALNIZ title+location axtarırdı, „Yaxınlaşan“
                // isə title+location+category+city — eyni sorğu fərqli tabda
                // fərqli nəticə verirdi. İndi ÜÇ tabda EYNİ sahə dəsti.
                val mine = st.events.filter {
                    (it.id in st.joined || it.id in st.pending) &&
                        ok(it.title, it.location, it.category, it.city)
                }
                val createdByMe = st.events.filter {
                    it.host == st.profileName &&
                        ok(it.title, it.location, it.category, it.city)
                }
                val base = when (tab) { 0 -> upcoming; 1 -> mine; else -> createdByMe }
                // Loop 33 (direktiv 2.1 + 2.2): vahid filtr zənciri — qrup +
                // alt kateqoriya (TAM „Yarat“ siyahısı) + tarix + məsafə +
                // ödəniş statusu + maraq dairəsi.
                val today = java.time.LocalDate.now()
                val todayEpoch = today.toEpochDay().toInt()
                val cityPos = profile.dataSource.findCity(st.city)
                val myInterests = st.interests.toSet()
                val list = base.filter { e ->
                    val groupOk = category == "Hamısı" || profile.dataSource.groupOf(e.category) == category
                    val subOk = subcategory == "Bütün" || e.category == subcategory
                    val dateOk = when (dateFilter) {
                        "Bu gün" -> e.epochDay == todayEpoch
                        "Bu həftə" -> e.epochDay in todayEpoch..todayEpoch + 6
                        "Bu ay" -> {
                            val d = java.time.LocalDate.ofEpochDay(e.epochDay.toLong())
                            d.year == today.year && d.month == today.month
                        }
                        else -> true
                    }
                    val distOk = when (distanceFilter) {
                        "1 km-ə qədər" -> eventDistanceKm(e, cityPos)?.let { it <= 1.0 } == true
                        "5 km-ə qədər" -> eventDistanceKm(e, cityPos)?.let { it <= 5.0 } == true
                        "20 km-ə qədər" -> eventDistanceKm(e, cityPos)?.let { it <= 20.0 } == true
                        else -> true
                    }
                    val priceOk = when (priceFilter) {
                        "Pulsuz" -> (e.price ?: 0) == 0
                        "Ödənişli" -> (e.price ?: 0) > 0
                        else -> true
                    }
                    val interestOk = !interestOnly ||
                        az.qoshul.app.core.data.RemoteContent.slugOf(e.category) in myInterests
                    // ═══ V2 (Addım 5) filtrləri ═══
                    // tarix lenti: seçilən gün
                    val stripOk = stripDay == null || e.epochDay == stripDay
                    // Yaxınlıqda: şəhər mərkəzindən 20 km-ə qədər
                    val nearOk = !nearOnly ||
                        eventDistanceKm(e, cityPos)?.let { it <= 20.0 } == true
                    // Partnyor Məkan: partnyor obyektində keçirilir
                    val partnerOk = !partnerOnly || (e.venueId != null || e.source == az.qoshul.app.core.model.EventSource.PARTNER)
                    // Ödənişsiz
                    val freeOk = !freeOnly || (e.price ?: 0) == 0
                    // Turlar & Ekskursiyalar
                    val tourOk = !tourOnly || e.source == az.qoshul.app.core.model.EventSource.TUR
                    groupOk && subOk && dateOk && distOk && priceOk && interestOk &&
                        stripOk && nearOk && partnerOk && freeOk && tourOk
                }

                // D-026 (L.1): "Sənin səviyyənə görə"
                val proRanked = list.sortedByDescending {
                    XpRules.proWeight(it.level) * (st.rankIndex + 1)
                }
                if (tab == 0 && proRanked.isNotEmpty()) {
                    item {
                        SectionHeading(
                            title = "Sənin səviyyənə görə", icon = Icons.Filled.MilitaryTech,
                            trailing = { SectionLink(text = st.rank, icon = Icons.Filled.WorkspacePremium) },
                        )
                    }
                    // D-051 fix: items(2) siyahı 1 elementli olanda IndexOutOfBounds
                    // atırdı (proRanked[1]) — minOf ilə sərhədləndi.
                    // U2.1 (UI-01): key = stabil id (take(2) — D-051 sərhədi qorunur).
                    // LazyColumn açarları BÜTÜN siyahı üzrə unikal olmalıdır — "pro-"
                    // prefiksi aşağıdakı tam list ilə toqquşmur (CI dərsi: e12 ×2)
                    items(proRanked.take(2), key = { "pro-${it.id}" }) { e ->
                        EventCard(
                            event = e, joined = e.id in st.joined,
                            pending = e.id in st.pending, saved = e.id in st.saved,
                            showLevel = true,
                            onToggleSave = { events.toggleSave(e.id) },
                            onOpen = { detailEvent = e },
                            onJoin = {
                                val okJoin = events.join(e.id)
                                if (okJoin) scope.launch {
                                    snackbar.showSnackbar(
                                        if (e.approval) "Sorğun təşkilatçıya göndərildi."
                                        else "Tədbirə qoşuldun! +${XpRules.JOIN_XP} Qoşul Coin"
                                    )
                                }
                            },
                        )
                        Spacer(Modifier.height(16.dp))
                    }
                    item { Spacer(Modifier.height(8.dp)) }
                }

                item {
                    if (list.isEmpty()) {
                        EmptyState(
                            icon = if (tab == 2) Icons.Outlined.AddCircleOutline else Icons.Filled.Event,
                            text = if (tab == 0) {
                                if (q.isEmpty()) "Hazırda yaxınlaşan tədbir yoxdur."
                                else "„$q“ üzrə tədbir tapılmadı."
                            } else if (tab == 1) {
                                "Hələ heç bir tədbirə qoşulmamısan. „Yaxınlaşan“ siyahısından birini seç."
                            } else {
                                "Heç bir tədbir yaratmamısan. Mərkəzdəki „Yarat“ düyməsi ilə başla."
                            },
                        )
                    }
                }
                items(list, key = { "ev-${it.id}" }) { e ->
                    EventCard(
                        event = e, joined = e.id in st.joined, pending = e.id in st.pending,
                        saved = e.id in st.saved, showLevel = false,
                        onToggleSave = { events.toggleSave(e.id) },
                        onOpen = { detailEvent = e },
                        onJoin = {
                            val okJoin = events.join(e.id)
                            if (okJoin) scope.launch {
                                snackbar.showSnackbar(
                                    if (e.approval) "Sorğun təşkilatçıya göndərildi."
                                    else "Tədbirə qoşuldun! +${XpRules.JOIN_XP} Qoşul Coin"
                                )
                            }
                        },
                    )
                    Spacer(Modifier.height(16.dp))
                }
                // ═══ V2 (Addım 6): TURLAR & EKSKURSİYALAR — server turları
                // (0035 tours): marşrut həbi + müddət + canlı yer sayğacı +
                // iştirakçı avatarları + „Tura Qoşul“ (auto qrup çatı). ═══
                if (tab == 0 && (st.toursEco.isNotEmpty()) &&
                    (tourOnly || !tourOnly && list.size < 3 && stripDay == null)
                ) {
                    item(key = "v2-tours-heading") {
                        SectionHeading(
                            title = "Turlar & Ekskursiyalar",
                            icon = Icons.Filled.Hiking,
                        )
                    }
                    items(st.toursEco.take(6), key = { "v2tour-${it.id}" }) { tour ->
                        TourEcoCard(
                            tour = tour,
                            onJoin = { tours.joinTourEco(tour.id) },
                            onLeave = { tours.leaveTourEco(tour.id) },
                        )
                        Spacer(Modifier.height(16.dp))
                    }
                }
                // ═══ V2 (Addım 3, spec „Addım C“): COLD-START FALLBACK ═══
                // Yaxın 10 km radiusda tədbir 3-dən azdırsa „0 nəticə“
                // məyusluğu olmur: (1) İlk Planı Sən Yarat! CTA, (2) bütün
                // Azərbaycan üzrə populyar tədbirlər, (3) keçmiş uğurlu
                // görüşlər arxivi (social proof). Axtarış/filtr aktiv olanda
                // göstərilmir (o, axtarış nəticəsidir, boşluq deyil).
                if (tab == 0 && list.size < 3 && q.isEmpty() &&
                    dateFilter == "Hamısı" && distanceFilter == "Hamısı"
                ) {
                    if (onCreate != null) {
                        item(key = "v2-create-cta") {
                            CommunityBanner(
                                icon = Icons.Filled.AddCircleOutline,
                                title = "İlk Planı Sən Yarat!",
                                subtitle = "Yaxınlıqda plan yoxdur — bir addımda hamının qoşulacağı ilk tədbiri sən qur.",
                                onClick = onCreate,
                                trailing = { Icon(Icons.Filled.NorthEast, null, tint = Q.primaryText, modifier = Modifier.height(20.dp)) },
                            )
                        }
                    }
                    val popularAz = upcoming
                        .filter { e -> e.id !in list.map { it.id } }
                        .sortedByDescending { it.participants }
                        .take(5)
                    if (popularAz.isNotEmpty()) {
                        item(key = "v2-popular-heading") {
                            SectionHeading(
                                title = "Azərbaycan üzrə Populyar Tədbirlər",
                                icon = Icons.Filled.WorkspacePremium,
                            )
                        }
                        items(popularAz, key = { "v2pop-${it.id}" }) { e ->
                            EventCard(
                                event = e, joined = e.id in st.joined, pending = e.id in st.pending,
                                saved = e.id in st.saved, showLevel = false,
                                onToggleSave = { events.toggleSave(e.id) },
                                onOpen = { detailEvent = e },
                                onJoin = {
                                    val okJoin = events.join(e.id)
                                    if (okJoin) scope.launch {
                                        snackbar.showSnackbar(
                                            if (e.approval) "Sorğun təşkilatçıya göndərildi."
                                            else "Tədbirə qoşuldun! +${XpRules.JOIN_XP} Qoşul Coin"
                                        )
                                    }
                                },
                            )
                            Spacer(Modifier.height(16.dp))
                        }
                    }
                    val pastHits = st.events
                        .filter { it.past && it.participants >= 2 }
                        .sortedByDescending { it.participants }
                        .take(5)
                    if (pastHits.isNotEmpty()) {
                        item(key = "v2-past-heading") {
                            SectionHeading(
                                title = "Keçmiş Uğurlu Görüşlər",
                                icon = Icons.Filled.EmojiEvents,
                            )
                        }
                        items(pastHits, key = { "v2past-${it.id}" }) { e ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 10.dp)
                                    .glassCard(RoundedCornerShape(Q.rLg.dp))
                                    .pressable(onClick = { detailEvent = e })
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                            ) {
                                Icon(
                                    Icons.Filled.CheckCircle, null,
                                    tint = Q.primaryText, modifier = Modifier.size(18.dp),
                                )
                                Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f)) {
                                    // 0.96: ad TAM göstərilir — alt sətirə düşür
                                    Text(e.title, style = T.bodySemi)
                                    Text(
                                        "${e.participants} nəfər qoşulmuşdu · ${e.city}",
                                        style = T.metaSm.copy(color = Q.mutedFg),
                                        maxLines = 1,
                                    )
                                }
                                Icon(
                                    Icons.Filled.NorthEast, null,
                                    tint = Q.mutedFg, modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                    }
                }
                if (tab == 0) {
                    item {
                        CommunityBanner(
                            icon = Icons.Filled.TableRestaurant,
                            title = "Tədbir yoxdur? Məkan rezerv et",
                            subtitle = "Partnyor məkanlarda stol ayır, QR al və iştirakla Qoşul Coin qazan.",
                            onClick = { nav.push(Route.Partners) },
                            trailing = { Icon(Icons.Filled.NorthEast, null, tint = Q.primaryText, modifier = Modifier.height(20.dp)) },
                        )
                    }
                }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(bottom = 120.dp))
        // D-110: kateqoriya paneli — siyahının ÜZƏRİNƏ (root Box son qatı);
        // pickAuto paneli avtomatik aşağı/yuxarı açır; sətirlər ikon +
        // başlıq + izah ilə (vahid sütun — şəkil direktivi dili).
        PickHostOverlay(
            host = pickHost,
            panelModifier = Modifier.align(Alignment.TopStart)
                .fillMaxWidth()
                .padding(horizontal = 0.dp),
            maxHeight = 376.dp,
        )
        detailEvent?.let { ev ->
            EventDetailSheet(
                events, notif, ecosystem, qr, nav, ev,
                onDismiss = { detailEvent = null },
                onShowOnMap = { e -> detailEvent = null; focus.event(e.id) },
                onFinishActivity = onFinishActivity,
                onOpenChat = onOpenChat,
            )
        }
    }
}

/**
 * .event-card — Flutter event_card.dart portu.
 * A4 düzəlişi: saxta avatar stack əvəzinə iştirakçı sayı çipi.
 * A5 düzəlişi: düymələr min 48dp toxunma hədəfi.
 */
@Composable
fun EventCard(
    event: QoshulEvent,
    joined: Boolean,
    pending: Boolean,
    saved: Boolean,
    showLevel: Boolean,
    onToggleSave: () -> Unit,
    onOpen: () -> Unit,
    onJoin: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    StaggerIn(0) {
        Column(
            Modifier
                .fillMaxWidth()
                .androidxCardTap(interaction, onOpen)
                .clip(RoundedCornerShape(20.dp))
                .androidxCardBg()
        ) {
            // — şəkil + nişanlar —
            Box(Modifier.fillMaxWidth().height(180.dp)) {
                Image(
                    painter = imagePaint(event.image), contentDescription = event.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxWidth().height(180.dp),
                )
                Box(
                    Modifier.fillMaxWidth().height(180.dp).androidxShade(),
                )
                if (event.past) {
                    WhiteBadge(Icons.Filled.Event, "Keçib", Modifier.padding(start = 12.dp, top = 12.dp))
                }
                // D-061: level null olsa (nə olar əgər) nişan sadəcə yoxdur
                val lvl = event.level
                // Loop 17: listOf hər renderdə yığılırdı — sadə || zənciri
                if (showLevel && !event.past && lvl != null &&
                    (lvl == "Peşəkar" || lvl == "Orta" || lvl == "Başlanğıc")) {
                    WhiteBadge(
                        if (lvl == "Peşəkar") Icons.Filled.MilitaryTech else Icons.Filled.School,
                        lvl,
                        Modifier.align(Alignment.BottomStart).padding(start = 12.dp, bottom = 12.dp),
                    )
                }
                if (!event.past) {
                    // D-138: 38→48dp — Material/WCAG minimum toxunma hədəfi;
                    // vizual dairə 34dp qalır (görmə balansı), hit sahəsi böyüyür.
                    Box(
                        Modifier
                            .align(Alignment.TopEnd)
                            .padding(4.dp)
                            .size(48.dp)
                            .androidxMinTouch { onToggleSave() },
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            Modifier
                                .size(34.dp)
                                .background(Q.photoFg.copy(alpha = 0.9f), CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            // D-139: etiket vəziyyəti bildirir (TalkBack üçün)
                            Icon(
                                if (saved) Icons.Filled.Bookmark else Icons.Filled.BookmarkBorder,
                                if (saved) "Saxlanmışlardan çıxart" else "Yadda saxla",
                                tint = if (saved) Q.primaryText else Q.foreground,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
                if (!event.past) {
                    // Loop 72 (VLM audit 03-events): "3.1 km" sətri "Peşəkar"
                    // badge-i ilə eyni BottomStart küncündə üst-üstə düşürdü.
                    // Level badge (bottom=12) olduqca məsafə onun üstünə çıxır
                    // (bottom 10→46dp), yoxsa əvvəlki 10dp qalır.
                    val lvlShown = showLevel && !event.past && lvl != null &&
                        (lvl == "Peşəkar" || lvl == "Orta" || lvl == "Başlanğıc")
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(start = 12.dp, bottom = if (lvlShown) 46.dp else 10.dp),
                    ) {
                        Icon(Icons.Filled.LocationOn, null, tint = Q.photoFg, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("${event.distance} km",
                            style = T.metaSm.copy(color = Q.photoFg))
                    }
                }
            }
            // — info —
            Column(Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        if (event.category == "Qəhvə") Icons.Filled.LocalCafe else Icons.Filled.Groups,
                        null, tint = if (event.category == "Qəhvə") Q.accentFg else Q.primaryText,
                        modifier = Modifier.size(14.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(event.category, maxLines = 2, overflow = TextOverflow.Ellipsis,
                        style = T.metaSm.copy(fontWeight = FontWeight.W700, color = if (event.category == "Qəhvə") Q.accentFg else Q.primaryText))
                }
                Spacer(Modifier.height(8.dp))
                // 0.96: ad TAM göstərilir (2 sətir limiti + nöqtələr ləğv)
                Text(event.title, style = T.titleLg)
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.LocationOn, null, tint = Q.mutedFg, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(event.location, maxLines = 2, overflow = TextOverflow.Ellipsis,
                        style = T.meta, modifier = Modifier.weight(1f))
                }
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Event, null, tint = Q.mutedFg, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("${event.date}, ${event.time}", style = T.meta)
                }
                // — footer —
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(top = 16.dp),
                ) {
                    // V2 (Addım 5): CANLI yer sayğacı + qoşulmuş iştirakçıların
                    // dairəvi avatar stack-i („+N“) — real simalar social proof.
                    // A4-ün „saxta avatar“ qadağası pozulmur: bunlar SERVERDƏN
                    // gələn REAL iştirakçı şəkilləridir (0037 preview).
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (event.participantAvatars.isNotEmpty()) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                event.participantAvatars.take(3).forEachIndexed { i, av ->
                                    Box(
                                        Modifier
                                            .padding(start = if (i == 0) 0.dp else (-8).dp)
                                            .size(24.dp)
                                            .background(Q.card, CircleShape)
                                            .border(1.5.dp, Q.card, CircleShape),
                                    ) {
                                        az.qoshul.app.core.ui.AvatarImage(
                                            av.avatar.ifBlank { av.name.take(1) },
                                            "İştirakçı ${av.name}",
                                            Modifier.fillMaxSize(),
                                        )
                                    }
                                }
                                if (event.participants > event.participantAvatars.size) {
                                    Text(
                                        "+${event.participants - event.participantAvatars.size}",
                                        style = T.chipXs.copy(
                                            color = Q.primaryText,
                                            fontWeight = androidx.compose.ui.text.font.FontWeight.W700,
                                        ),
                                        modifier = Modifier.padding(start = 4.dp),
                                    )
                                }
                                Spacer(Modifier.width(8.dp))
                            }
                        } else {
                            Icon(Icons.Filled.Groups, null, tint = Q.mutedFg, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                        }
                        Text(
                            "${event.participants}/${event.capacity} yer" +
                                if (event.spotsLeft > 0) " · ${event.spotsLeft} boş" else " · DOLUDUR",
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                            style = T.metaSm,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    JoinButton(event, joined, pending, onJoin)
                }
            }
        }
    }
}

private data class JoinBtn(
    val label: String, val icon: ImageVector?, val enabled: Boolean, val secondary: Boolean,
)

@Composable
private fun JoinButton(event: QoshulEvent, joined: Boolean, pending: Boolean, onJoin: () -> Unit) {
    val b = when {
        event.past -> JoinBtn("Keçib", null, false, true)
        joined -> JoinBtn("Qoşuldun", Icons.Filled.Check, true, true)
        pending -> JoinBtn("Təsdiq gözləyir", Icons.Filled.HourglassEmpty, false, true)
        event.isFull -> JoinBtn("Yer yoxdur", null, false, true)
        else -> JoinBtn("Qoşul", Icons.Filled.NorthEast, true, false)
    }
    Button(
        onClick = onJoin,
        enabled = b.enabled,
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 14.dp),
        modifier = Modifier.height(44.dp),
        shape = RoundedCornerShape(Q.rPill),
        colors = ButtonDefaults.buttonColors(
            containerColor = if (b.secondary) Q.secondary else Q.primary,
            contentColor = if (b.secondary) Q.primaryText else Q.primaryFg,
            disabledContainerColor = Q.secondary,
            disabledContentColor = Q.primary,
        ),
    ) {
        b.icon?.let {
            Icon(it, null, modifier = Modifier.size(14.dp))
            Spacer(Modifier.width(4.dp))
        }
        Text(b.label, style = T.bodySmSemi)
    }
}

/** Ağ nişan (şəkil üzərində). */
@Composable
private fun WhiteBadge(icon: ImageVector, label: String, modifier: Modifier = Modifier) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .glassCard(RoundedCornerShape(9.dp))
            .padding(horizontal = 8.dp, vertical = 5.5.dp),
    ) {
        Icon(icon, null, tint = Q.primaryText, modifier = Modifier.size(14.dp))
        Spacer(Modifier.width(4.dp))
        Text(label, style = T.chipXs.copy(fontWeight = FontWeight.W700, color = Q.primaryText))
    }
}

// — Modifier köməkçiləri (fayl daxili) —

private fun Modifier.androidxCardTap(interaction: MutableInteractionSource, onOpen: () -> Unit): Modifier =
    this.then(
        Modifier
            .scaleTap(interaction)
            .clickable(interactionSource = interaction, indication = null, onClick = onOpen)
    )

private fun Modifier.androidxCardBg(): Modifier = this.then(
    Modifier
        .glassCard(RoundedCornerShape(20.dp))
)

private fun Modifier.androidxShade(): Modifier = this.then(
    Modifier.background(
        androidx.compose.ui.graphics.Brush.verticalGradient(
            0.4f to Color.Transparent,
            1.0f to Q.photoShade.copy(alpha = 0.5f),
        )
    )
)

private fun Modifier.androidxMinTouch(onClick: () -> Unit): Modifier = this.then(
    Modifier.pressable(onClick = onClick)
)

/**
 * Loop 33 (direktiv 2.2): filtr çipi — tarix/məsafə/ödəniş/maraq filtrləri
 * üçün kompakt pill; overlay paneli (PickHostOverlay) açır və ya toggle edir.
 */
/**
 * V2 (Addım 5): tarix lenti hüceyrəsi — üst: gün qısası („B.e“), alt:
 * gün rəqəmi („10“); seçili = zümrüd dolgu. Bir toxunuş = həmin gün.
 */
@Composable
private fun DateStripCell(
    top: String,
    bottom: String,
    active: Boolean,
    onClick: () -> Unit,
) {
    Column(
        horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally,
        modifier = Modifier
            .background(
                if (active) Q.primary else Q.card,
                RoundedCornerShape(14.dp),
            )
            .pressable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Text(
            top,
            style = T.chipXs.copy(
                color = if (active) Q.primaryFg else Q.mutedFg,
                fontWeight = androidx.compose.ui.text.font.FontWeight.W700,
            ),
        )
        if (bottom.isNotEmpty()) {
            Text(
                bottom,
                style = T.h3.copy(
                    color = if (active) Q.primaryFg else Q.foreground,
                ),
            )
        }
    }
}

@Composable
private fun FilterPill(
    label: String,
    active: Boolean,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .scaleTap(interaction)
            .pressable(interaction, onClick = onClick)
            .background(
                if (active) Q.secondary else Q.muted,
                RoundedCornerShape(Q.rPill),
            )
            .heightIn(min = 44.dp)
            .padding(horizontal = 14.dp, vertical = 8.dp),
    ) {
        Icon(
            icon, null,
            tint = if (active) Q.primaryText else Q.mutedFg,
            modifier = Modifier.height(14.dp),
        )
        Spacer(Modifier.width(6.dp))
        Text(
            label,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = T.metaSm.copy(
                fontWeight = if (active) FontWeight.W700 else FontWeight.W500,
                color = if (active) Q.primaryText else Q.mutedFg,
            ),
        )
    }
}

/**
 * Loop 33 (direktiv 2.2): tədbirin şəhər mərkəzindən məsafəsi (km) —
 * event.lat/lng ilə şəhərin koordinatı arasındakı haversine. Koordinatı
 * olmayan tədbir üçün null (məsafə filtri təsdiqlənə bilməz).
 */
private fun eventDistanceKm(
    e: QoshulEvent,
    cityPos: az.qoshul.app.core.model.City?,
): Double? {
    if (cityPos == null || e.lat == 0.0 || e.lng == 0.0) return null
    val r = 6371.0
    val dLat = Math.toRadians(e.lat - cityPos.lat)
    val dLng = Math.toRadians(e.lng - cityPos.lng)
    val a = Math.sin(dLat / 2) * Math.sin(dLat / 2) +
        Math.cos(Math.toRadians(cityPos.lat)) * Math.cos(Math.toRadians(e.lat)) *
        Math.sin(dLng / 2) * Math.sin(dLng / 2)
    return 2 * r * Math.asin(Math.sqrt(a))
}

/**
 * Loop 37 (direktiv 5.3): TUR NƏTİCƏ KARTI — axtarış nəticələri üçün
 * tam-en zəngin kart: ikon dairəsi + başlıq + şirkət/tarix/başlanğıc
 * sətri + qiymət/doluluq çipi + açılış istiqaməti.
 */
@Composable
private fun TourResultCard(
    t: az.qoshul.app.core.model.Tour,
    onClick: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .pressable(onClick = onClick)
            .glassCard(RoundedCornerShape(Q.rLg.dp))
            .padding(12.dp),
    ) {
        Box(
            Modifier.size(42.dp).background(Q.secondary, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Filled.Hiking, null,
                tint = Q.primaryText, modifier = Modifier.size(20.dp),
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            // 0.96: tur adı TAM göstərilir
            Text(
                t.title,
                style = T.bodySm.copy(fontWeight = FontWeight.W800),
            )
            Spacer(Modifier.height(2.dp))
            Text(
                "${t.company} · ${t.startDate} ${t.time} · ${t.startPoint}",
                style = T.metaSm.copy(color = Q.mutedFg),
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                if (t.isFull) "DOLUDUR — gözləmə açıqdır" else "${t.spotsLeft} yer qalıb",
                style = T.metaSm.copy(
                    color = if (t.isFull) Q.primaryText else Q.mutedFg,
                    fontWeight = if (t.isFull) FontWeight.W800 else FontWeight.W500,
                ),
            )
        }
        Spacer(Modifier.width(8.dp))
        Text(
            if (t.priceAzn > 0) "${t.priceAzn} ₼" else "Ödənişsiz",
            style = T.metaSm.copy(color = Q.primaryText, fontWeight = FontWeight.W800),
        )
        Spacer(Modifier.width(4.dp))
        Icon(
            Icons.Filled.NorthEast, null,
            tint = Q.mutedFg, modifier = Modifier.size(15.dp),
        )
    }
}

/**
 * Loop 37 (direktiv 5.3): MƏKAN NƏTİCƏ KARTI — axtarış nəticələri üçün
 * tam-en zəngin kart: kateqoriya ikonu + ad + ünvan/saat + endirim çipi.
 */
@Composable
private fun VenueResultCard(
    v: az.qoshul.app.core.model.Partner,
    onClick: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .pressable(onClick = onClick)
            .glassCard(RoundedCornerShape(Q.rLg.dp))
            .padding(12.dp),
    ) {
        Box(
            Modifier.size(42.dp).background(Q.secondary, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Filled.Storefront, null,
                tint = Q.primaryText, modifier = Modifier.size(20.dp),
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                v.name,
                style = T.bodySm.copy(fontWeight = FontWeight.W800),
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                "${v.category} · ${v.address}",
                style = T.metaSm.copy(color = Q.mutedFg),
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                "${v.hours} · ${v.priceRange}",
                style = T.metaSm.copy(color = Q.mutedFg),
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(8.dp))
        if (v.hasDiscount) {
            Text(
                "-${v.discountPercent}%",
                style = T.metaSm.copy(color = Q.accentFg, fontWeight = FontWeight.W800),
            )
        }
        Spacer(Modifier.width(4.dp))
        Icon(
            Icons.Filled.NorthEast, null,
            tint = Q.mutedFg, modifier = Modifier.size(15.dp),
        )
    }
}


/* ═════════════ V2 (Addım 6): SERVER TUR KARTI (TourEco) ═════════════ */

/**
 * V2 tur kartı — marşrut etiketi („Bakı → Şəki → Qax“), müddət nişanı,
 * çıxış vaxtı, qiymət, daxil xidmətlər, canlı yer sayğacı + avatar
 * stack və „Tura Qoşul“ CTA (qoşulma avtomatik qrup çatını açır —
 * server tərəfində 0035 tours_join).
 */
@Composable
private fun TourEcoCard(
    tour: az.qoshul.app.core.model.TourEco,
    onJoin: () -> Unit,
    onLeave: () -> Unit,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .glassCard(RoundedCornerShape(Q.rLg.dp))
            .padding(16.dp),
    ) {
        // marşrut həbi + müddət
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                tour.routePill.ifBlank { tour.startPoint.ifBlank { tour.title } },
                style = T.bodySemi.copy(color = Q.primaryText),
                maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                tour.durationText.ifBlank { "~1 gün" },
                style = T.chipXs.copy(color = az.qoshul.app.core.ui.V2Brand.emeraldDeep),
                modifier = Modifier
                    .background(az.qoshul.app.core.ui.V2Brand.mint, RoundedCornerShape(Q.rPill))
                    .padding(horizontal = 8.dp, vertical = 4.dp),
            )
        }
        Spacer(Modifier.height(8.dp))
        Text(tour.title, style = T.body, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(4.dp))
        Text(
            "Çıxış: " + tour.startDatetimeIso.substringBefore("T") +
                (if (tour.priceAzn > 0) " · ${tour.priceAzn} ₼" else " · Ödənişsiz") +
                (if (tour.company.isNotBlank()) " · ${tour.company}" else ""),
            style = T.metaSm.copy(color = Q.mutedFg), maxLines = 1,
        )
        // daxil xidmətlər
        if (tour.includedServices.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Text(
                "Daxildir: " + tour.includedServices.joinToString(" · "),
                style = T.chipXs.copy(color = Q.mutedFg), maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.height(12.dp))
        // canlı yer sayğacı + avatar stack + CTA
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "${tour.participants}/${tour.maxParticipants} yer",
                style = T.metaSm.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.W700),
            )
            if (tour.participantAvatars.isNotEmpty()) {
                Spacer(Modifier.width(6.dp))
                tour.participantAvatars.take(3).forEachIndexed { i, av ->
                    Box(
                        Modifier
                            .padding(start = if (i == 0) 0.dp else (-8).dp)
                            .size(22.dp)
                            .background(Q.card, CircleShape)
                            .border(1.5.dp, Q.card, CircleShape),
                    ) {
                        az.qoshul.app.core.ui.AvatarImage(
                            av.avatar.ifBlank { av.name.take(1) }, "İştirakçı", Modifier.fillMaxSize(),
                        )
                    }
                }
                if (tour.participants > tour.participantAvatars.size) {
                    Text(
                        "+${tour.participants - tour.participantAvatars.size}",
                        style = T.chipXs.copy(color = Q.primaryText),
                        modifier = Modifier.padding(start = 4.dp),
                    )
                }
            }
            Spacer(Modifier.weight(1f))
            Button(
                onClick = onJoin,
                enabled = !tour.joined && !tour.isFull,
                shape = RoundedCornerShape(Q.rPill),
                colors = ButtonDefaults.buttonColors(
                    containerColor = az.qoshul.app.core.ui.V2Brand.emerald,
                    contentColor = Q.photoFg,
                    disabledContainerColor = Q.muted, disabledContentColor = Q.mutedFg),
                modifier = Modifier.height(40.dp),
            ) {
                Text(
                    when {
                        tour.joined -> "Qoşulubsan"
                        tour.isFull -> "Doludur"
                        else -> "Tura Qoşul"
                    },
                    style = T.button,
                )
            }
        }
    }
}
