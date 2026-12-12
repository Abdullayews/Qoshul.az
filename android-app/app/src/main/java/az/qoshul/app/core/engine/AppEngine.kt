package az.qoshul.app.core.engine

import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive

import az.qoshul.app.core.data.QoshulDataSource
import az.qoshul.app.core.data.Taxonomy
import az.qoshul.app.core.data.ServerDataSource
import az.qoshul.app.core.data.dateLabelFor
import az.qoshul.app.core.data.dateLabelToIso
import az.qoshul.app.core.model.ActivityXpResult
import az.qoshul.app.core.model.AppNotification
import az.qoshul.app.core.model.AssistantParse
import az.qoshul.app.core.model.BadgeDef
import az.qoshul.app.core.model.ChatMessage
import az.qoshul.app.core.model.CouponOffer
import az.qoshul.app.core.model.CouponPurchase
import az.qoshul.app.core.model.EventProposal
import az.qoshul.app.core.model.LocalDate
import az.qoshul.app.core.model.MapVisibility
import az.qoshul.app.core.model.NotifType
import az.qoshul.app.core.model.NotificationPrefs
import az.qoshul.app.core.model.Partner
import az.qoshul.app.core.model.Person
import az.qoshul.app.core.model.PersonalityResult
import az.qoshul.app.core.model.QoshulEvent
import az.qoshul.app.core.model.ReportEntry
import az.qoshul.app.core.model.ImageKey
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Columns
import io.github.jan.supabase.postgrest.query.Order
import az.qoshul.app.core.model.ResvStatus
import az.qoshul.app.core.model.ADMIN_VENUE_ID
import az.qoshul.app.core.model.AdminApplication
import az.qoshul.app.core.model.AdminApplyStatus
import az.qoshul.app.core.model.AdminDeposit
import az.qoshul.app.core.model.AdminOffer
import az.qoshul.app.core.model.AdminReservation
import az.qoshul.app.core.model.AdminResvSource
import az.qoshul.app.core.model.AdminZone
import az.qoshul.app.core.model.AdminZoneStatus
import az.qoshul.app.core.model.AdminZoneType
import az.qoshul.app.core.model.EventModStatus
import az.qoshul.app.core.model.EventSource
import az.qoshul.app.core.model.Tour
import az.qoshul.app.core.model.TourOperator
import az.qoshul.app.core.model.TourStage
import az.qoshul.app.core.model.TourStageKind
import az.qoshul.app.core.model.Reservation
import az.qoshul.app.core.model.SpendError
import az.qoshul.app.core.model.SpendPreview
import az.qoshul.app.core.model.UserCoupon
import az.qoshul.app.core.model.VenueXpAccount
import az.qoshul.app.core.model.XpCardCode
import az.qoshul.app.core.model.XpRules
import az.qoshul.app.core.model.ChatConversation
import az.qoshul.app.core.model.ChatMsg
import az.qoshul.app.core.model.MsgState
import az.qoshul.app.core.model.ActivityCategory
import az.qoshul.app.core.model.ActivityEntry
import az.qoshul.app.core.model.ReferralLink
import az.qoshul.app.core.model.PassedPerson
import az.qoshul.app.core.model.AdItem
import az.qoshul.app.core.model.AdPlacement
import az.qoshul.app.core.model.AdsConfig
import az.qoshul.app.core.ads.AdsGate
import az.qoshul.app.core.analytics.Analytics
import az.qoshul.app.core.model.badgeDefs
import az.qoshul.app.core.model.isQuietHours
import az.qoshul.app.core.backend.SyncEvent
import az.qoshul.app.core.backend.SyncSink
import az.qoshul.app.core.safety.Safety
import az.qoshul.app.core.model.parseAssistantEvent
import az.qoshul.app.core.theme.DesignColor
import az.qoshul.app.core.theme.DesignMode
import az.qoshul.app.core.theme.Q
import java.time.LocalDateTime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.asStateFlow

/**
 * Tətbiq mühərriki — Flutter `core/state/app_state.dart` (1009 sətir) portu.
 *
 * Arxitektura (D-036):
 *  - MÜHƏRRİK (bu sinif) saf Kotlin-dir — Android asılılığı YOX; JVM testləri
 *    ilə Flutter testlərinin əhatəsi birebir təkrarlanır (Phase 7).
 *  - UI, [state] axınından (StateFlow) oxuyur — hər mutasiya yeni immutabl
 *    snapshot yayır (`version` artır → data-class equals həmişə false →
 *    recompose; Flutter ChangeNotifier semantikası ilə eyni).
 *  - Vaxt əvəzləməsi: [clock] injeksiyası — testlərdə vaxt idarə olunur
 *    (Flutter-də DateTime.now hardcode idi; burada yaxşılaşdırma).
 *  - A2 düzəlişi (audit): həftəlik rəy limiti indi həqiqətən həftədə sıfırlanır.
 *  - A10 düzəlişi: uzun gedişlər Job ləğvi ilə təhlükəsizdir.
 *
 * Bütün məntiq qaydaları ROL (docs/product-spec.md) + D-026 ilə eynidir.
 */
class AppEngine(
    /**
     * D-151: yalnız server mənbəyi — başlanğıc BOŞ; [applyServerData]
     * [ServerDataSource] mutable listlərinə serverdən oxunan datanı yazır,
     * bütün getterlər dataSource üzərindən oxuyur (fake mənbə APK-da YOXDUR).
     */
    val dataSource: QoshulDataSource = ServerDataSource,
    private val scope: CoroutineScope? = null,
    private val clock: () -> LocalDateTime = { LocalDateTime.now() },
    /**
     * Backend güzgüsü. Mutasiyalar [SyncEvent] kimi [sync]-ə çatdırılır
     * (D-170: ikili rejim YOXDUR — testlər RecordingSync verir, istehsal
     * SupabaseSync qurur);
     * qaydaları server tərəfdə SQL funksiyaları zorlayır (supabase/0002).
     */
    private val sync: SyncSink? = null,
) {
    /**
     * A2 (M0): vahid vaxt mənbəyi — ARTIQ PUBLİK. Modellerin/UI-ın bütün
     * "indi" ehtiyacları bu tək nöqtədən ötürülür (clock injeksiyası
     * bypass edilə bilmir); testlərdə frozen clock məcburidir.
     */
    fun now(): LocalDateTime = clock()

    /** A2: tarix ehtiyacı olan UI-lar üçün (xəritə "indi açıqdır", tarix seçici). */
    fun today(): LocalDate = now().toLocalDate()

    // ═══════════════ Daxili dəyişən hal (Flutter field-ləri) ═══════════════

    // — auth/onboarding —
    private var signedInV = false
    private var onboardedV = false
    // C (D-170): onboarded qərarı YALNIZ serverdən gələn profillə verilir.
    // profileLoadedV=false → UI loading göstərir, onboarding AÇILMIR;
    // xəta → syncErrorV + UI retry düyməsi (səssiz udma YOXDUR)
    private var profileLoadedV = false
    private var syncErrorV = ""
    // A.1 (D-170): BÜTÜN başlanğıc dəyərlər BOŞ — static/default məlumat
    // yoxdur. Profil məlumatı yalnız qeydiyyatda istifadəçidən alınır
    // (onboarding) və ya serverdən gəlir (applyServerData). Boş String/
    // boş List tiplər saxlanılıb — UI-da null yoxlaması lazım deyil.
    private var profileNameV = ""
    private var firstNameV = ""
    private var lastNameV = ""
    // D-196: profil username-i (serverdən; empty = təyin edilməyib)
    private var profileUsernameV = ""
    // D-112: profil şəkli açarı (imagePaint açarları — coffee/padel/tech/
    // friends_baku); profil redaktə ekranından seçilir; boş → imagePaint
    // default avatar (friends_baku) göstərir
    private var avatarV = ""
    /** D-187: cover (uzun şəkil) açarı — profil başlığı fonu / kəşf kartı üzü. */
    private var coverImageKeyV = ""
    /** 0014 (Loop 27): boy (sm) — Information bloku; null = doldurulmayıb. */
    private var heightCmV: Int? = null
    /** 0014 (Loop 27): çəki (kq) — Information bloku; null = doldurulmayıb. */
    private var weightKgV: Int? = null
    private var cityV = ""
    private var statusV = ""
    private var universityV = ""
    private var workFieldV = ""
    private var languagesV = listOf<String>()
    private var interestsV = listOf<String>()
    private var goalsV = listOf<String>()
    private var personalityV: PersonalityResult? = null
    private var availabilityV = listOf<String>()
    private var groupSizeV = ""
    private var budgetV = ""

    // — ROL B: profil yaradılması —
    private var birthDateV: LocalDate? = null
    private var genderV = ""
    private var bioV = ""
    /** V2 (Addım 1): Məqsəd Nişanı — profil şəklinin üstündəki etiket. */
    private var intentBadgeV = ""
    /** V2 (Addım 1): sosial şəbəkə linkləri (Boy/Çəki vitrin əvəzi). */
    private var socialLinksV = az.qoshul.app.core.model.SocialLinks()
    /** V2 (Addım 1): öz istifadəçi ID-m — self-match filtri üçün. */
    private var myUserIdV = ""

    // ═══ V2 (Addım 2): EKOSİSTEM HALI — qeydlər, snaps, postlar, turlar ═══
    /** Mənim aktiv 24 saatlıq qeydim (null = yoxdur). */
    private var myNoteV: az.qoshul.app.core.model.UserNote? = null
    /** Şip-Şak zolağı (baxılmamışlar əvvəl). */
    private val snapTrayV = mutableListOf<az.qoshul.app.core.model.SnapTrayItem>()
    /** İcma paylaşım lenti („Paylaşımlar“ tabı). */
    private val communityPostsV = mutableListOf<az.qoshul.app.core.model.CommunityPost>()
    /** Server turları (V2 ekosistemi — Loop 30 klient modelindən ayrı). */
    private val toursEcoV = mutableListOf<az.qoshul.app.core.model.TourEco>()
    // E (D-170): şəkil backendi hələ AKTİV DEYİL — photo_count 0-dan
    // başlayır; storage API hazır olanda redaktə ekranı açılacaq
    private var photoCountV = 0
    private var phoneVerifiedV = false
    private var profileCompletedV = false

    // — ROL TAB 5 + D-027: məxfilik —
    private var mapVisibilityV = MapVisibility.EVERYONE
    private var showDistanceV = true

    // — D-119: dizayn seçimi (Rəng: Yaşıl default / Qızılı; Mod: Ağ default /
    // Qara) — başlanğıc Q tokenlərinin ilkin dəyərləri ilə eynidir —
    private var designColorV = DesignColor.GREEN
    private var designModeV = DesignMode.LIGHT
    // §9.5 (Green Campus spec): UI dili (az/ru/en) — L10n tərəfindən oxunur.
    private var uiLangV = "az"

    // — XP 1: Peşəkarlıq (xərclənmir) —
    // I.1 (D-170): başlanğıc XP 0 — köhnə 320 static idi; XP yalnız
    // serverdən (applyServerData → me.xp) gəlir
    private var xpV = 0
    private val xpEventIds = mutableSetOf<String>()
    private val earnedBadgesV = mutableSetOf<String>()
    private var matchXpToday = 0
    // A2: field-initsializatorlar artıq clock-dan bəslənir (bypass yoxdur)
    private var matchXpDay: LocalDate = clock().toLocalDate()
    private var reviewXpThisWeek = 0
    private var reviewXpWeekKey = weekKey(clock().toLocalDate())
    private var loginStreakV = 1
    // B2: son giriş günü (epochDay) — gap semantikası üçün; dailyLoginDone
    // proses-bayrağı əvəzinə (proseslərarası/saat-keçidi düzgün işləyir)
    private var lastLoginDayV: Long? = null

    // — XP 2: Endirim (obyektə-məxsus, D-026) — serverdən oxunur (D-151) —
    private val venueXpV: MutableMap<String, VenueXpAccount> =
        dataSource.initialVenueXp().toMutableMap()
    val venueXp: Map<String, VenueXpAccount> get() = venueXpV

    /**
     * A3 (M0): başlanğıc data invariantları — pozuntu SƏSSİZ deyil, qurulma
     * anda dərhal xəta (fail-fast; köhnə: v3 Techno Hub hesabsız qalıb
     * buyCoupon səssiz-null edirdi). M1-də FK, M2-də typed ID-lər bunu
     * tip səviyyəsinə daşıyacaq.
     */
    init {
        val problems = dataInvariants()
        check(problems.isEmpty()) {
            "DataSource invariantları pozulub (A3): ${problems.joinToString("; ")}"
        }
    }

    private fun dataInvariants(): List<String> = buildList {
        dataSource.partners.forEach { p ->
            if (venueXp[p.id] == null) {
                add("partner ${p.id} (${p.name}) üçün venue XP hesabı yoxdur")
            }
        }
        dataSource.offers.forEach { o ->
            if (dataSource.partners.none { it.id == o.venueId }) {
                add("təklif ${o.id} naməlum obyektə (${o.venueId}) istinad edir")
            }
        }
        dataSource.events.forEach { e ->
            val vid = e.venueId ?: return@forEach
            if (dataSource.partners.none { it.id == vid }) {
                add("tədbir ${e.id} naməlum obyektə ($vid) istinad edir")
            }
        }
    }

    private val finishedActivitiesV = mutableSetOf<String>()
    private var xpCardV: XpCardCode? = null
    private var xpCardVenueIdV: String? = null

    // — tədbirlər —
    // D-151: başlanğıc BOŞ — applyServerData serverdən oxunan tədbirləri
    // yazır; "e0" hardcoded demo iştirakı silindi.
    private val eventsV = dataSource.events.toMutableList()
    private val joinedV = mutableSetOf<String>()
    private val pendingV = mutableSetOf<String>()
    private val savedV = mutableSetOf<String>()
    private val checkedInV = mutableSetOf<String>()

    // — insanlar / dostluqlar —
    // D-176: başlanğıc hardcoded ("p2" to "accepted") SİLİNDİ — dostluqlar
    // yalnız serverdən gəlir (applyServerData → d.friendships)
    private val friendshipsV = mutableMapOf<String, String>()

    // — ROL D: match —
    // D-176: swipes serverdən bərpa olunur (applyServerData → d.swipedPeople);
    // köhnə proqnoz SİLİNDİ — match qərarı record_swipe cavabıdır
    private val swipesV = mutableMapOf<String, Boolean>()
    private val matchesV = mutableSetOf<String>()

    // — ROL E: rezervlər —
    private val reservationsV = mutableListOf<Reservation>()
    private var noShowCountV = 0
    private var restrictedUntilV: LocalDateTime? = null

    // — ROL G: kuponlar —
    private val offersV = dataSource.offers.toMutableList()
    private val couponsV = mutableListOf<UserCoupon>()

    // Loop 29 (sahib direktivi): ŞİRKƏT/ADMIN PANEL vəziyyəti — müraciət
    // forması, təsdiq kodu, müstəqil admin PIN, zonalar (masa/kabinet),
    // rezervasiyalar (tətbiqdən + kənar), təkliflər. Lokal-first (rezerv/
    // kupon axınları ilə eyni pattern — server sinonkronizasiyası gələcək
    // fazada eyni SyncEvent kanalından qoşulur).
    private var adminAppV: AdminApplication? = null
    private val adminZonesV = mutableListOf<AdminZone>()
    private val adminResvV = mutableListOf<AdminReservation>()
    private val adminOffersV = mutableListOf<AdminOffer>()
    private var adminPinV = ""
    private var adminUnlockedV = false

    // Loop 30 (sahib direktivi): TUR SİSTEMİ — operator müraciəti (eyni
    // mərhələli axın: forma → kod → PIN), turlar (mərhələləri event kimi),
    // gözləmə siyahıları (event + tur) və report/moderasiya.
    private var tourOpV: TourOperator? = null
    private val toursV = mutableListOf<Tour>()
    private var tourPinV = ""
    private var tourUnlockedV = false
    /** Loop 37 (direktiv 4.3): biznes status paylaşımları — məkan/tur
     *  sahiblərinin öz auditoriyası üçün qısa yayınları. */
    private val businessPostsV = mutableListOf<az.qoshul.app.core.model.BusinessStatusPost>()
    /** EventId / TourId → gözləmə siyahısı (adlar, sırayla). */
    private val waitlistV = mutableMapOf<String, MutableList<String>>()
    /** 4.2: məzmun (event/tur) reportları — id → səbəb (ROL I-in reportsV
     *  istifadəçi-report sayğacından FƏRQLİ ad: contentReportsV). */
    private val contentReportsV = mutableMapOf<String, String>()
    /** 3.1: mənim qoşulduğum turlar (UI vəziyyəti: Qoşuldun / Çıx). */
    private val tourJoinedV = mutableSetOf<String>()
    private var couponSeq = 1

    // — ROL H: bildirişlər —
    private val notificationsV = dataSource.initialNotifications.toMutableList()
    val notifPrefs = NotificationPrefs()

    // — ROL I: moderasiya —
    private val blockedV = mutableSetOf<String>()
    private val reportCountsV = mutableMapOf<String, Int>()
    private val restrictedUsersV = mutableSetOf<String>()
    private val reportsV = mutableListOf<ReportEntry>()

    // — söhbətlər —
    private val eventMessagesV =
        dataSource.initialEventMessages.mapValues { it.value.toMutableList() }.toMutableMap()
    private val friendMessagesV =
        dataSource.initialFriendMessages.mapValues { it.value.toMutableList() }.toMutableMap()

    // — D-195: QRUPLAR (eventlərdən ayrı qrup sistemi) —
    private val groupsV =
        mutableListOf<az.qoshul.app.core.backend.SupabaseReader.GroupInfo>()
    private val groupMessagesV =
        mutableMapOf<String, MutableList<ChatMessage>>()

    // ═══ Loop 31 (sahib direktivi 2026-12-04) ═══
    // ÇAT V2 — serverdə conversations/chat_messages üzərində; kursor
    // səhifələmə + optimistic göndəriş + oxunmamış sayı serverdən.
    private val conversationsV = mutableListOf<ChatConversation>()
    private var openConversationV: ChatConversation? = null
    private val chatMsgsV = mutableMapOf<String, MutableList<ChatMsg>>()
    private val chatHistoryEndV = mutableSetOf<String>()
    private var chatLoadingV = false
    private var chatLocalId = -1L
    // Universal tarixçə (bütün funksiyalar üçün) — növbə + nümayiş.
    private val activityV = mutableListOf<ActivityEntry>()
    private val pendingActivityV = mutableListOf<ActivityEntry>()
    private var activitySeqV = -1L
    // Referal linkləri + iddiaların tarixçəsi.
    private var referralLinksV = mutableListOf<ReferralLink>()
    // Ləğv edilənlər tarixçəsi („Sənə uyğun insanlar“).
    private var passedHistoryV = mutableListOf<PassedPerson>()
    // Reklam limitləri (günlük sayğac; gün dəyişəndə sıfırlanır).
    private var adsDayV = ""
    private var adsFeedShownV = 0
    private var adsRewardedV = 0

    // — D-193: reload gedişatı (pull-to-refresh spinner) —
    private val refreshingV =
        kotlinx.coroutines.flow.MutableStateFlow(false)
    /** Pull-to-refresh / reload vəziyyəti — UI spinner üçün. */
    val refreshing: kotlinx.coroutines.flow.StateFlow<Boolean> =
        refreshingV.asStateFlow()

    // — assistant —
    private val assistantMsgsV = mutableListOf<ChatMessage>()
    private var assistantBusyV = false
    private var assistantJob: Job? = null
    private var assistantErrorV = ""
    private val replyJobs = mutableListOf<Job>()

    // — D-179: AI tövsiyə skorları (serverdən; null = zolaq gizlədilir) —
    private var aiScoresV: Map<String, Int>? = null

    private var ledgerSeq = 100
    private var version = 0L

    // ═════════════════════════ State axını ═════════════════════════

    private val _state = kotlinx.coroutines.flow.MutableStateFlow(buildState())
    val state: kotlinx.coroutines.flow.StateFlow<AppUiState> get() = _state

    private fun buildState() = AppUiState(
        version = ++version,
        signedIn = signedInV, onboarded = onboardedV,
        profileLoaded = profileLoadedV, syncError = syncErrorV,
        profileName = profileNameV, firstName = firstNameV, lastName = lastNameV,
        username = profileUsernameV,
        avatar = avatarV,
        coverImageKey = coverImageKeyV,
        heightCm = heightCmV, weightKg = weightKgV,
        city = cityV, status = statusV, university = universityV, workField = workFieldV,
        languages = languagesV, interests = interestsV, goals = goalsV,
        personality = personalityV, availability = availabilityV,
        groupSize = groupSizeV, budget = budgetV,
        birthDate = birthDateV, gender = genderV, bio = bioV,
        // V2 (Addım 1): Məqsəd Nişanı + sosial linklər
        intentBadge = intentBadgeV,
        socialLinks = socialLinksV,
        photoCount = photoCountV, phoneVerified = phoneVerifiedV,
        profileCompleted = profileCompletedV,
        mapVisibility = mapVisibilityV, showDistance = showDistanceV,
        designColor = designColorV, designMode = designModeV, uiLang = uiLangV,
        xp = xpV, awardedKeys = xpEventIds.toSet(), earnedBadges = earnedBadgesV.toSet(), loginStreak = loginStreakV,
        venueXp = venueXp, discountXpTotal = venueXp.values.sumOf { it.balance },
        xpCard = xpCardV, xpCardVenueId = xpCardVenueIdV,
        events = eventsV.toList(), joined = joinedV.toSet(), pending = pendingV.toSet(),
        saved = savedV.toSet(), checkedIn = checkedInV.toSet(),
        friendships = friendshipsV.toMap(), swipes = swipesV.toMap(),
        matches = matchesV.toSet(),
        reservations = reservationsV.toList(), noShowCount = noShowCountV,
        restrictedUntil = restrictedUntilV,
        offers = offersV.toList(), coupons = couponsV.toList(),
        notifications = notificationsV.toList(),
        blocked = blockedV.toSet(), restrictedUsers = restrictedUsersV.toSet(),
        eventMessages = eventMessagesV.mapValues { it.value.toList() },
        friendMessages = friendMessagesV.mapValues { it.value.toList() },
        groups = groupsV.toList(),
        groupMessages = groupMessagesV.mapValues { it.value.toList() },
        // Loop 31: çat V2 + tarixçə + referal + reklam
        conversations = conversationsV.toList(),
        openConversation = openConversationV,
        chatMessages = chatMsgsV.mapValues { it.value.toList() },
        chatLoading = chatLoadingV,
        activity = activityV.toList(),
        referralLinks = referralLinksV.toList(),
        passedHistory = passedHistoryV.toList(),
        adsRewardedLeft = AdsGate.rewardedLeft(adsRewardedV),
        assistantMsgs = assistantMsgsV.toList(), assistantBusy = assistantBusyV,
        assistantError = assistantErrorV,
        aiRecommendationsAvailable = aiScoresV != null,
        finishedActivities = finishedActivitiesV.toSet(),
        // Loop 29: admin panel
        adminApplication = adminAppV,
        adminZones = adminZonesV.toList(),
        adminReservations = adminResvV.toList(),
        adminOffers = adminOffersV.toList(),
        adminPin = adminPinV,
        adminUnlocked = adminUnlockedV,
        // Loop 30: tur sistemi
        tourOperator = tourOpV,
        tours = toursV.toList(),
        // Loop 37 (direktiv 4.3): biznes status paylaşımları
        businessStatusPosts = businessPostsV.toList(),
        tourPin = tourPinV,
        tourUnlocked = tourUnlockedV,
        waitlists = waitlistV.mapValues { it.value.toList() },
        reports = contentReportsV.toMap(),
        myTours = tourJoinedV.toSet(),
        // ═══ V2 (Addım 2): ekosistem — qeydlər, snaps, posts, turlar ═══
        myNote = myNoteV,
        myUserId = myUserIdV,
        snapTray = snapTrayV.toList(),
        communityPosts = communityPostsV.toList(),
        toursEco = toursEcoV.toList(),
    )

    private fun emit() {
        _state.value = buildState()
    }

    private fun weekKey(d: LocalDate): String = "${d.year}-W${d.get(java.time.temporal.WeekFields.ISO.weekOfWeekBasedYear())}"

    // ═════════════════════════ Köməkçi getterlər ═════════════════════════

    val upcoming: List<QoshulEvent> get() = eventsV.filter { !it.past }
    // A.1 (D-170): şəhər seçilməyib (onboarding öncəsi / server boş) →
    // filtr YOXDUR: bütün şəhərlərin tədbirləri görünür (boş ekran əvəzinə)
    val cityEvents: List<QoshulEvent>
        get() = if (cityV.isBlank()) upcoming else upcoming.filter { it.city == cityV }
    /** D-054: bugünkü tədbirlər — ana ekranda "Aktiv tədbirlər" zolağı üçün. */
    val activeEvents: List<QoshulEvent>
        get() = cityEvents.filter { it.epochDay == today().toEpochDay().toInt() }
    val rank: String get() = XpRules.rankForXp(xpV)
    val rankIndex: Int get() = XpRules.rankIndexForXp(xpV)
    val xpProgress: XpRules.XpProgress get() = XpRules.xpProgress(xpV)
    val discountXpTotal: Int get() = venueXp.values.sumOf { it.balance }

    fun eventById(id: String): QoshulEvent? = eventsV.firstOrNull { it.id == id }
    fun venueXpFor(venueId: String): VenueXpAccount? = venueXp[venueId]
    fun personById(id: String): Person? =
        dataSource.people.firstOrNull { it.id == id } ?: deckPeopleV[id]

    /**
     * BUG-FIX (istifadəçi: „swipe göndərilə bilməir“): PeopleScreen dəsti
     * people_for_you RPC-dən gəlir — bu siyahı dataSource.people (load_home
     * profile_cards) ilə HƏMİŞƏ üst-üstə düşmür. Kart dataSource.people-də
     * olmadıqda personById null qayıdırdı → swipe RPC HEÇ GÖNDƏRİLMİRDİ
     * (kart səssizcə geri qayıdırdı, xəta mesajı YOX). Dəst insanları bu
     * reyestrə qeyd olunur; applyServerData əsl mənbəni əvəz edəndə təmizlənir.
     */
    private val deckPeopleV = mutableMapOf<String, Person>()

    /** PeopleScreen dəsti serverdən gələndə çağırılır (reload axını). */
    fun registerDeckPeople(list: List<Person>) {
        for (p in list) if (p.id.isNotBlank() && !deckPeopleV.containsKey(p.id)) deckPeopleV[p.id] = p
    }

    /**
     * 0048: TAKSONOMİYANI SERVERDƏN ÇƏK („static data qadağandır“) —
     * ref_* cədvəlləri taxonomy() RPC-si ilə bir JSON-da qayıdır;
     * ServerDataSource-a yazılır (Taxonomy yalnız offline fallback).
     * Bir dəfə çəkilir (proses ömrü); xəta SƏSSİZ — fallback qalır.
     */
    @Volatile private var taxonomyFetchedV = false
    fun fetchTaxonomyOnce() {
        if (taxonomyFetchedV) return
        val s = scope ?: return
        if (!az.qoshul.app.core.backend.BackendConfig.isConfigured) return
        val client = az.qoshul.app.core.backend.SupabaseBackend.client ?: return
        taxonomyFetchedV = true
        s.launch {
            try {
                val el = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    client.postgrest.rpc(
                        function = "taxonomy",
                        parameters = kotlinx.serialization.json.buildJsonObject { },
                    ).decodeAs<kotlinx.serialization.json.JsonElement>()
                }
                val o = el as? kotlinx.serialization.json.JsonObject ?: return@launch
                val sd = az.qoshul.app.core.data.ServerDataSource
                fun strList(k: String): List<String>? =
                    (o[k] as? kotlinx.serialization.json.JsonArray)?.mapNotNull {
                        (it as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull?.takeIf { c -> c.isNotBlank() }
                    }
                sd.serverCities = (o["cities"] as? kotlinx.serialization.json.JsonArray)?.mapNotNull { c ->
                    val co = c as? kotlinx.serialization.json.JsonObject ?: return@mapNotNull null
                    val nm = (co["name"] as? kotlinx.serialization.json.JsonPrimitive)?.content ?: return@mapNotNull null
                    az.qoshul.app.core.model.City(
                        nm,
                        (co["district"] as? kotlinx.serialization.json.JsonPrimitive)?.content ?: "",
                        (co["lat"] as? kotlinx.serialization.json.JsonPrimitive)?.content?.toDoubleOrNull() ?: 0.0,
                        (co["lng"] as? kotlinx.serialization.json.JsonPrimitive)?.content?.toDoubleOrNull() ?: 0.0,
                    )
                }
                sd.serverUniversities = strList("universities")
                sd.serverSchools = strList("schools")
                sd.serverWorkFields = strList("work_fields")
                sd.serverGoals = strList("goals")
                sd.serverAvailability = strList("availability")
                sd.serverGroupSizes = strList("group_sizes")
                sd.serverBudgets = strList("budgets")
            } catch (t: Throwable) {
                // səssiz — Taxonomy fallback qalır, istifadəçi axarı pozulmur
                az.qoshul.app.core.safety.Safety.onCaught?.invoke("taxonomy", t)
            }
        }
    }

    /** Loop 17: O(E+J) — hər joined id üçün eventsV üzərində firstOrNull (O(J×E)) əvəzinə
     *  upcoming-in id-dəsti bir dəfə qurulur və joinedV ilə kəsişir. */
    val joinedUpcomingCount: Int
        get() {
            val upcomingIds = HashSet<String>(eventsV.size)
            for (e in eventsV) if (!e.past) upcomingIds.add(e.id)
            var n = 0
            for (id in joinedV) if (id in upcomingIds) n++
            return n
        }

    val unreadCount: Int get() = notificationsV.count { !it.read }

    // ═════════════════════════ XP mühərriki ═════════════════════════

    /**
     * İdemponent Peşəkarlıq XP mükafatı — eyni açar ikinci dəfə sayılmır.
     *
     * I.1/I.4 (D-170): XP optimistic artırılır (UI dərhal reaksiya verir),
     * amma server avtoritativdir — sync xətası gələndə ROLLBACK olunur
     * ([onSyncError] kanalı) və növbəti refreshFromServer server XP-sini
     * qaytarır. XpAwarded güzgü getmir (qayda 8) — server eyni qaydanı
     * öz intent RPC-si daxilində icra edir.
     */
    private fun award(key: String, amount: Int): Boolean {
        if (xpEventIds.contains(key)) return false
        xpEventIds.add(key)
        val beforeRank = rankIndex
        xpV += amount
        pendingXpAwards[key] = amount
        report(SyncEvent.XpAwarded(key, amount, "award"))
        maybeLevelUp(beforeRank)
        return true
    }

    /**
     * I.4: gözləmədə olan optimistic XP məbləğləri (rollback üçün).
     * D-175 (ikinci dalğa): açar → (məbləğ, kritiklik). KRİTİK əməliyyatların
     * (join/leave/save/swipe/buy/spend/reserve/checkin/finish) XP-ləri
     * xətada rollback olunur; metadata-only hadisələr optimistic qalır.
     */
    private val pendingXpAwards = linkedMapOf<String, Int>()

    /**
     * D-176 (ikinci dalğa): report() təsnifatı — hər [SyncEvent] ya KRİTİK,
     * ya METADATA-dır. KRİTİK = server dəyişikliyi görünən state-i dəyişir;
     * xətada optimistic dəyişikliklər rollback olunmalıdır. METADATA =
     * güzgü məlumatı (prefslər, lokasiya, bildiriş seçimi); xətada yalnız
     * Snackbar ilə bildirilir, rollback lazım deyil (server refresh-də
     * doğruluğu bərpa edir).
     */
    internal fun criticalityOf(e: SyncEvent): Criticality = when (e) {
        is SyncEvent.XpAwarded -> Criticality.METADATA // güzgü getmir (qayda 8)
        is SyncEvent.JoinEventIntent,
        is SyncEvent.LeaveEventIntent,
        is SyncEvent.SaveEventIntent,
        is SyncEvent.SwipeIntent,
        is SyncEvent.BuyCouponIntent,
        is SyncEvent.SpendIntent,
        is SyncEvent.CreateReservationIntent,
        is SyncEvent.UseReservationIntent,
        is SyncEvent.CancelReservationIntent,
        is SyncEvent.NoShowIntent,
        is SyncEvent.CheckInIntent,
        is SyncEvent.GrantVenueXpIntent,
        is SyncEvent.RequestFriendIntent,
        is SyncEvent.RespondFriendIntent,
        is SyncEvent.AddVenueReviewIntent,
        is SyncEvent.CreateEventIntent -> Criticality.CRITICAL
        else -> Criticality.METADATA
    }

    /** D-176: əməliyyat kritikliyi (rollback siyasəti üçün). */
    enum class Criticality { CRITICAL, METADATA }

    /**
     * I.4 (D-170): sync xətası → optimistic dəyişikliklər geri qaytarılır
     * və istifadəçiyə xəta görünür. SupabaseSync.rpcAsync onFailure
     * kanalından çağırılır (aşağıda AppEngine.reportFailure).
     *
     * D-175 (ikinci dalğa): report() təsnifatı — kritik əməliyyatların
     * xətası rollback-in dəstəklənməsi (pendingXpAwards + əməliyyat-specific
     * rollback bərpası refreshFromServer ilə), metadata xətalar yalnız
     * syncErrorV-ə yazılır (Snackbar UI-da göstərir).
     */
    fun reportFailure(tag: String, err: Throwable) {
        // Loop 25 (Telegram rollback pariteti): əvvəl HƏR HANSI RPC xətası
        // (update_location kimi metadata daxil) BÜTÜN pending XP-ləri silirdi
        // və açarlar xpEventIds-də qalırdı (XP sessiya sonunadək itkin).
        // İndi: rollback YALNIZ həmin intent-ə aid açarlara; açarlar da
        // xpEventIds-dən silinir (istifadəçi retry edib yenidən qazana bilər).
        val fn = tag.removePrefix("sync:")
        val keys = xpAwardKeysFor(fn)
        if (keys.isNotEmpty()) {
            keys.forEach { k ->
                val amount = pendingXpAwards.remove(k)
                if (amount != null) xpV -= amount
                xpEventIds.remove(k)
            }
            syncErrorV = "Sinxronizasiya xətası — dəyişikliklər geri alındı (${err.message?.take(80) ?: err::class.simpleName})"
            emit()
        }
        // Loop 25 (Telegram markAsError pariteti): mesaj göndərmə RPC-i
        // alınmadı → optimistic mesajlar „göndərilmədi“ kimi qalır (İTİRMƏ YOX)
        if (fn == "send_message") markPendingMessagesFailed()
        az.qoshul.app.core.safety.Safety.onCaught?.invoke(tag, err)
    }

    /**
     * Loop 25: XP rollback korrelyasiyası — uğursuz RPC fn-i → həmin intent-ə
     * aid optimistic XP açarları (award() açar prefiksləri birmənalıdır).
     * Metadata RPC-lər (update_location, set_notif_pref, save_prefs, …)
     * BOŞ siyahı qaytarır → heç bir XP geri alınmır.
     */
    private fun xpAwardKeysFor(fn: String): List<String> = when (fn) {
        "save_profile" -> pendingXpAwards.keys.filter {
            it == "registration" || it == "profile-full" || it == "personality-set" ||
                it == "invite" || it == "phone-verify"
        }
        "daily_login" -> pendingXpAwards.keys.filter {
            it.startsWith("login-") || it.startsWith("streak-7-")
        }
        "join_event" -> pendingXpAwards.keys.filter { it.startsWith("join-") }
        "check_in_event" -> pendingXpAwards.keys.filter { it.startsWith("checkin-") }
        "create_event" -> pendingXpAwards.keys.filter { it.startsWith("hosting-") }
        "add_review" -> pendingXpAwards.keys.filter { it.startsWith("review-") }
        "record_swipe" -> pendingXpAwards.keys.filter { it.startsWith("match-") }
        "use_reservation" -> pendingXpAwards.keys.filter { it.startsWith("resv-") }
        else -> emptyList()
    }

    /** Loop 25: göndərilməmiş optimistic mesajlar „göndərilmədi“ işarəsi alır. */
    private fun markPendingMessagesFailed() {
        var changed = false
        for (store in listOf(eventMessagesV, friendMessagesV, groupMessagesV)) {
            for (k in store.keys.toList()) {
                val list = store[k] ?: continue
                for (i in list.indices) {
                    val m = list[i]
                    if (m.mine && m.pending) {
                        list[i] = m.copy(pending = false, failed = true)
                        changed = true
                    }
                }
            }
        }
        if (changed) emit()
    }

    /**
     * M1: güzgü çıxışı — heç vaxt atmır, heç vaxt bloklamır (Safety qatır).
     * Server tərəfdə eyni qayda intent RPC-ləri içində icra olunur (qayda 8).
     *
     * D-176 (ikinci dalğa): KRİTİK hadisələrin güzgüsi çıxışda kritiklik
     * etiketi ilə qeyd olunur — rpcAsync xətası gələndə reportFailure
     * yalnız kritik əməliyyatlar üçün rollback edir.
     */
    private fun report(e: SyncEvent) {
        // Loop 31: hər server intent-i eyni anda universal tarixçəyə
        // düşür (bütün funksiyalar üçün vahid jurnal).
        logActivityFrom(e)
        val s = sync ?: return
        Safety.run("engine:report") { s.report(e) }
    }

    private fun maybeLevelUp(beforeIndex: Int) {
        val after = rankIndex
        if (after > beforeIndex) {
            notify(
                NotifType.LEVEL_UP,
                "Yeni səviyyə: ${XpRules.rankNames[after]}",
                "Təbriklər! Səviyyə artımı yeni endirim imkanları açır.",
            )
        }
    }

    /** ROL B Addım 6: qeydiyyatı tamamlayana +50 XP (bir dəfə). */
    fun completeRegistration() {
        award("registration", XpRules.REGISTRATION_XP)
    }

    /** ROL F: profil 100% → +30 (bir dəfə). */
    fun completeProfileFull() {
        if (photoCountV >= 1 && bioV.isNotBlank() && interestsV.size >= XpRules.MIN_INTERESTS) {
            if (award("profile-full", XpRules.PROFILE_COMPLETE_XP)) {
                profileCompletedV = true
            }
        }
        emit()
    }

    /**
     * D-056: şəxsiyyət testi nəticəsi (engine-də setter yox idi — test
     * UI-ı heç vaxt personality-ni doldura bilmirdi, TraitBars boş qalırdı).
     * Nəticə profil tamamlanması (+30) şərtlərini də yoxlayır.
     */
    fun setPersonality(result: PersonalityResult) {
        personalityV = result
        // 0009: nəticə SERVERƏ YAZILIR — əvvəl YALNIZ lokal idi, personality
        // sahəsi DB-də heç vaxt dolmurdu (ölü sahə). traits Map'i jsonb-ə
        // obyekt kimi düşür (0008: typeof 'object' qoruması).
        report(SyncEvent.SaveProfileIntent(personality = result.traits))
        // D-155 TaskCenter: 16P testi tapşırığı (Novice tier)
        // Loop 25: PHONE_VERIFY_XP „borc“ götürülmüşdü — ayrı sabit (UI +40)
        award("personality-set", XpRules.PERSONALITY_QUIZ_XP)
        completeProfileFull()
    }

    /** D-056: dost dəvəti → +100 XP (bir dəfə, XpRules.INVITE_XP əvvələr ölü idi). */
    fun inviteFriend(): Boolean {
        report(SyncEvent.InviteIntent)
        val awarded = award("invite", XpRules.INVITE_XP)
        if (awarded) {
            notify(
                NotifType.LEVEL_UP,
                "+${XpRules.INVITE_XP} XP qazandın",
                "Dost dəvəti göndərildi — dostun qoşulanda tədbirləri birlikdə planlayın!",
            )
            emit()
        }
        return awarded
    }

    // §9.2 (Green Campus spec): verifyPhone SİLİNDİ — telefon təsdiqi axını
    // ləğv olundu; e-poçt təsdiqi əvəz edir (server: 0045 email-verify
    // trigger; UI: Ayarlar → E-poçt).

    /**
     * ROL F: günlük giriş +5; 7 günlük seriya bonusu +30.
     *
     * B2 (istifadəçi qərarı, 2026-11-07): seriya gap semantikası —
     *  - dünən gəlibsə: seriya +1 (ardıcıl);
     *  - 1-2 gün gəlməsə: seriya DONDURULUR (dəyəri yerində qalır);
     *  - 3+ gün gəlməsə: seriya SIFIRLANIR (bugünkü gün yeni seriyanın 1-inci günüdür).
     * Giriş edilen hər gün +5 XP verilir; 7-yə çatanda +30 bonus və dövrə yenidən başlayır.
     * A2: default parametr clock-dan.
     */
    fun dailyLogin(today: LocalDate = now().toLocalDate()) {
        report(SyncEvent.DailyLoginIntent)
        // Loop 31: dəvət linki ilə gələn istifadəçi ilk daxil olanda
        // inviter-in 100 Coin-i təsdiqlənir (server idempotentdir).
        confirmReferralIfNeeded()
        val day = today.toEpochDay()
        val last = lastLoginDayV
        if (last != null && day <= last) return // bu gün artıq sayılıb / saat geri
        val missedDays = if (last == null) 0 else (day - last - 1).toInt()
        when {
            missedDays <= 0 -> loginStreakV++ // ardıcıl gün
            missedDays <= XpRules.STREAK_FREEZE_DAYS -> Unit // dondurulma (B2)
            else -> loginStreakV = 1 // 3+ gün → sıfırlanma (B2)
        }
        lastLoginDayV = day
        award("login-$today", XpRules.DAILY_LOGIN_XP)
        if (loginStreakV == 7) {
            award("streak-7-$today", XpRules.STREAK_BONUS_XP)
            loginStreakV = 1
        }
        emit()
    }

    // ═════════════════════════ Auth ═════════════════════════

    /**
     * Giriş tamamlandı — UI-ni imza vəziyyətinə keçirir. D-149: real
     * GoTrue axını (SupabaseAuth) uğurdan sonra məhz bunu çağırır;
     * (test engine-ləri seeded state ilə eyni qapıdan keçir.)
     */

    // ═════════════════════════ D-151: server data tətbiqi ═════════════════════════

    /**
     * SupabaseReader nəticəsini engine state-inə tətbiq edir — login/
     * refresh zamanı çağırılır. Demo data mənbəyi YOXDUR: bütün listlər
     * serverdən gəlir, boş qalırsa UI empty state göstərir.
     */
    fun applyServerData(
        d: az.qoshul.app.core.backend.SupabaseReader.ServerData,
        fromCache: Boolean = false,
    ) {
        // I.2 (D-170): aktiv XP kartı SERVERDƏN (CSPRNG nonce) —
        // regenerateXpCard sonrası refresh-də bərpa olunur
        d.xpCard?.let { card ->
            val exp = runCatching {
                java.time.Instant.parse(card.expiresAtIso).atZone(java.time.ZoneId.systemDefault()).toLocalDateTime()
            }.getOrNull() ?: return@let
            xpCardV = az.qoshul.app.core.model.XpCardCode.fromServer(
                card.nonce, card.fallbackCode, exp)
            xpCardVenueIdV = card.venueId
        }
        // C (D-170): profil gəldi → onboarded qərarı serverdəndir.
        // D-181: profil NULL olsa belə qərar VERİLİR (sonsuz loading yox) —
        // sətir yoxdursa onboarded=false mənasıdır (0013 triggeri normalda
        // yaradır; race/köhnə sessiya halında onboarding təhlükəsizdir:
        // save_profile insert-on-conflict ilə sətri bərpa edir).
        profileLoadedV = true
        if (d.myProfile != null) syncErrorV = ""
        // D-188: onboarded qərarı birbaşa AuthManager-ə çatır — UI
        // loading gözləmir, ana menyu/onboarding dərhal açılır.
        // Profil NULL = xəta/reys — qərar keşə buraxılır (AuthManager
        // özü idarə edir: onProfileLoaded yalnız REAL profil gələndə).
        d.myProfile?.let {
            az.qoshul.app.core.auth.AuthManager.onProfileLoaded(it.onboarded)
        }
        // profil — D-152: onboarding sahələri və maraqlar da bərpa olunur
        d.myProfile?.let { me ->
            // A.1 (D-170): server fallback-i YOX — boş gəlirsə boş qalır
            // (onboarding tamamlanmayınca ad boş ola bilər)
            firstNameV = me.firstName
            lastNameV = me.lastName
            // D-196: username (server avtoriteti — 0024 avto-generasiya)
            profileUsernameV = me.username
            profileNameV = listOf(me.firstName, me.lastName)
                .filter { it.isNotBlank() }.joinToString(" ")
            cityV = me.city.ifBlank { cityV }
            bioV = me.bio
            // Loop 25 (XP rollback pariteti): CANLI server datası avtoritativdir
            // (intent RPC-ləri XP-ni serverdə verir) → pending optimistic
            // mükafatlar təsdiqləndi/etibarsızdır — rollback siyahısı təmizlənir
            // (əks halda sonrakı uzaq RPC xətası köhnə məbləği İKİDƏFƏ çıxırdı).
            // Keş (fromCache) datası isə pending-dən ƏVVƏLKI ola bilər → XP
            // üzərinə yazılmır (optimistic artım görsel itirmirdi), pending qalır.
            if (!fromCache) {
                xpV = me.xp
                pendingXpAwards.clear()
            } else if (pendingXpAwards.isEmpty()) {
                xpV = me.xp
            }
            onboardedV = me.onboarded
            photoCountV = me.photoCount
            if (me.gender.isNotBlank()) genderV = me.gender
            if (me.status.isNotBlank()) statusV = me.status
            if (me.university.isNotBlank()) universityV = me.university
            if (me.languages.isNotEmpty()) languagesV = me.languages
            if (me.goals.isNotEmpty()) goalsV = me.goals
            if (me.groupSize.isNotBlank()) groupSizeV = me.groupSize
            if (me.budget.isNotBlank()) budgetV = me.budget
            if (me.availability.isNotEmpty()) availabilityV = me.availability
            if (me.interests.isNotEmpty()) {
                // slug → insan-oxunan ad; Loop 17: əks-xəritə bir dəfə qurulur
                // (əvvəl hər slug üçün 89 kateqoriya üzrə firstOrNull — O(I×89))
                interestsV = me.interests.map { slug ->
                    Taxonomy.categoryBySlug[slug] ?: slug
                }
            }
            // D-176: avatar açarı serverdən bərpa (set_avatar orada yazır)
            if (me.avatar.isNotBlank()) avatarV = me.avatar
            // D-187: cover açarı serverdən bərpa
            if (me.coverImageKey.isNotBlank()) coverImageKeyV = me.coverImageKey
            // Loop 33 (direktiv 5.2): 14 günlük silinmə gözləməsi — hər giriş
            // (təzə oturum və ya mövcud sessiya ilə açılış — refresh hər ikisində
            // icra olunur) silinməni LƏĞV edir və hesabı BƏRPA edir (0018).
            cancelAccountDeletionSilently()
            // 0014 (Loop 27): boy/çəki serverdən (null = doldurulmayıb qalır)
            heightCmV = me.heightCm
            weightKgV = me.weightKg
            // V2 (Addım 1): Məqsəd Nişanı + sosial linklər serverdən
            if (me.intentBadge.isNotBlank()) intentBadgeV = me.intentBadge else intentBadgeV = ""
            socialLinksV = me.socialLinks
            // V2 (Addım 1): öz ID — „Sənə uyğun insanlar“ self-match filtri
            myUserIdV = me.id
        }
        // listlər — ServerDataSource mutable konteynerlərinə yazılır
        (dataSource as? ServerDataSource)?.apply {
            eventsM.clear(); eventsM.addAll(d.events)
            peopleM.clear(); peopleM.addAll(d.people)
            partnersM.clear(); partnersM.addAll(d.partners)
            // Loop 17: təklif başına partner siyahısında firstOrNull (O(O×P))
            // əvəzinə bir dəfə qurulmuş xəritə (O(O+P))
            val partnerById = HashMap<String, az.qoshul.app.core.model.Partner>(partnersM.size)
            for (p in partnersM) partnerById[p.id] = p
            offersM.clear(); offersM.addAll(
                d.offers.map { o ->
                    if (o.venueName.isBlank())
                        o.copy(venueName = partnerById[o.venueId]?.name ?: "")
                    else o
                },
            )
            notificationsM.clear(); notificationsM.addAll(d.notifications)
            eventMessagesM.clear(); eventMessagesM.putAll(d.eventMessages)
            friendMessagesM.clear(); friendMessagesM.putAll(d.friendMessagePeople)
            venueSlotsM.clear(); venueSlotsM.putAll(d.venueSlots)
        }
        // D-151 düzəliş: eventsV konstruktor anında dataSource surətini çəkib
        // dondururdu — serverdən gələn tədbirlər UI-a çatmırdı. İndi hər
        // applyServerData-da eventsV yenidən qurulur (upcoming/eventById/
        // activeEvents getterləri eventsV üzərindən oxuyur).
        eventsV.clear()
        eventsV.addAll(
            (dataSource as? ServerDataSource)?.eventsM?.toList() ?: d.events,
        )
        // iştiraklar
        joinedV.clear(); joinedV.addAll(d.joinedEventIds)
        // D-169: approval gözləyən iştiraklar serverdən bərpa olunur
        // (əvvəl PENDING joined-a qatılırdı — „Təsdiq gözləyir“ çipi itirdi)
        pendingV.clear(); pendingV.addAll(d.pendingEventIds)
        savedV.clear(); savedV.addAll(d.savedEventIds)
        checkedInV.clear(); checkedInV.addAll(d.checkedInEventIds)
        // iştirakçı sayları (JOINED sayı) — eventsV-də participants sahəsi
        // Loop 17: dəyişməyən tədbirlər üçün yeni obyekt YOX (copy() yalnız
        // joined/hosted olanlara — əvvəl HAMISI üçün yeni data-class yığılırdı)
        val joinedCount = d.joinedEventIds + d.hostedEventIds
        eventsV.replaceAll { e ->
            if (e.id in joinedCount && e.participants < 1) e.copy(participants = 1) else e
        }
        // sosial
        matchesV.clear(); matchesV.addAll(d.matchIds)
        blockedV.clear(); blockedV.addAll(d.blockedIds)
        // D-176: keçirilmiş kartlar və dostluqlar SERVERDƏN bərpa olunur —
        // əvvəl restart-da keçilən kartlar və dostluqlar İTİRİRDİ
        swipesV.clear(); swipesV.putAll(d.swipedPeople)
        friendshipsV.clear(); friendshipsV.putAll(d.friendships)
        // D-179: AI tövsiyə skorları serverdən (null → zolaq gizlədilir)
        aiScoresV = d.aiRecommendations
        // D-178: öz məkan rəylərim (dialoq birdəfəlik)
        myVenueReviewsV.clear(); myVenueReviewsV.putAll(d.myVenueReviews)
        // Loop 25 (Telegram local echo pariteti): təsdiqlənməmiş öz mesajlarımız
        // (pending=„göndərilir“ / failed=„göndərilmədi“) server siyahısında
        // eyni mətn görünməyibsə siyahının sonunda QALIR — refresh/keş artıq
        // mesajı səssizcə silmir (əvvəl applyServerData wholesale əvəz edirdi).
        val oldEventMsgs = eventMessagesV.toMap()
        val oldFriendMsgs = friendMessagesV.toMap()
        val oldGroupMsgs = groupMessagesV.toMap()
        eventMessagesV.clear()
        d.eventMessages.forEach { (k, v) -> eventMessagesV[k] = mergeMessages(v, oldEventMsgs[k]) }
        friendMessagesV.clear()
        d.friendMessagePeople.forEach { (k, v) -> friendMessagesV[k] = mergeMessages(v, oldFriendMsgs[k]) }
        notificationsV.clear(); notificationsV.addAll(d.notifications)
        // BUG-FIX (swipe): serverdən YENİ people gələndə dəst reyestri
        // köhnəlir — təmizlənir (PeopleScreen yenidən qeyd edəcək)
        deckPeopleV.clear()
        couponsV.clear(); couponsV.addAll(d.coupons)
        reservationsV.clear(); reservationsV.addAll(d.reservations)
        venueXpV.clear(); venueXpV.putAll(d.venueXp)
        // D-195: qruplar + qrup söhbətləri (eventlərdən AYRI sistem)
        groupsV.clear(); groupsV.addAll(d.groups)
        groupMessagesV.clear()
        d.groupMessages.forEach { (k, v) -> groupMessagesV[k] = mergeMessages(v, oldGroupMsgs[k]) }
        emit()
    }

    /** Loop 25: server siyahısı + təsdiqlənməmiş lokal mesajların birləşməsi. */
    private fun mergeMessages(
        server: List<ChatMessage>,
        oldLocal: List<ChatMessage>?,
    ): MutableList<ChatMessage> {
        val out = server.toMutableList()
        if (oldLocal != null) {
            oldLocal
                .filter { it.mine && (it.pending || it.failed) && server.none { s -> s.mine && s.body == it.body } }
                .forEach { out.add(it) }
        }
        return out
    }

    /**
     * Serverdən yenidən oxu (pull-to-refresh / re-entry).
     *
     * C (D-170): nəticə state-i — [AppUiState.profileLoaded] /
     * [AppUiState.syncError]. XƏTA SƏSSİZ UDULMUR: onFailure xətanı
     * syncErrorV-yə yazır (UI retry düyməsi göstərir) + Safety.log-a
     * düşür. Test engine-ləri (FakeData fixture) təsirlənmir —
     * PLACEHOLDER build-də funksiya heç başlamır.
     */
    fun refreshFromServer() {
        val s = scope ?: return
        if (!az.qoshul.app.core.backend.BackendConfig.isConfigured) return
        if (az.qoshul.app.core.backend.SupabaseBackend.client == null) return
        if (refreshingV.value) return
        refreshingV.value = true
        s.launch {
            try {
                // D-193 (sahib direktivi: „proqramdan çıxıb yenidən girdikdə
                // cache ilə açılsın“): ƏVVƏLCƏ disk keşindən DƏRHAL UI —
                // eyni istifadəçinin keşə yazılmış son uğurlu datası
                // şəbəkə gözləmədən tətbiq olunur (0 RTT), SONRA arxa
                // planda canlı refresh (load_home) gəlir və üstün olur.
                // Loop 25: keş oxu (disk I/O) + parse (CPU) artıq main-də
                // DEYİL — Android ANR sənədi: "disk reads while deriving
                // initial state" klassik ANR səbəbidir (network yolu ilə
                // eyni quruluş: IO oxu → Default parse).
                runCatching {
                    val uid = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                        az.qoshul.app.core.backend.SupabaseBackend.currentUserId()
                    }
                    val raw = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                        az.qoshul.app.core.backend.HomeCache.load(uid)
                    }
                    raw?.let { r ->
                        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                            az.qoshul.app.core.backend.SupabaseReader.fromHomeJson(r, now())
                        }?.let { applyServerData(it, fromCache = true) }
                    }
                }
                fetchTaxonomyOnce()
                runCatching {
                    // Loop 18: JSON parse/kodlaşdırma (CPU) Default pool-da —
                    // əvvəl main thread-də 300KB+ payload parse olunurdu
                    val data = kotlinx.coroutines.withContext(
                        kotlinx.coroutines.Dispatchers.Default,
                    ) { az.qoshul.app.core.backend.SupabaseReader.loadAll(now()) }
                    applyServerData(data)
                    // profil oxundu — onboarded qərarı artıq etibarlıdır
                    profileLoadedV = true
                    syncErrorV = ""
                    emit()
                }.onFailure {
                    az.qoshul.app.core.safety.Safety.onCaught?.invoke("refresh", it)
                    // C: xəta İSTİFADƏÇİYƏ AYDIN görünür (səssiz udma yoxdur)
                    profileLoadedV = false
                    syncErrorV = it.message?.take(160) ?: "Şəbəkə xətası — yenidən cəhd et"
                    emit()
                    // D-188: profil qərarı gəlmədi — AuthManager keşi qərar
                    // verir (keş varsa ana menyu qalır, yoxsa onboarding retry)
                    az.qoshul.app.core.auth.AuthManager.onProfileLoadFailed()
                }
            } finally {
                refreshingV.value = false
                // Loop 31: çat siyahısı + analitika növbəsi hər refresh-də
                refreshConversations()
                // V2 (Addım 2): ekosistem datası (qeydlər/snaps/posts/turlar)
                refreshEcosystem()
                Analytics.flush()
            }
        }
    }

    /**
     * Giriş + D-152: dərhal serverdən data yüklə.
     * D-188: UI qərarı (ana menyu/onboarding) artıq AuthManager-dədir —
     * signIn yalnız signedInV=true edir + refresh başladır; profil
     * gələndə applyServerData AuthManager.onProfileLoaded çağırır.
     */
    fun signIn() {
        signedInV = true
        emit()
        // Loop 31: giriş hadisəsi (analitika) + referal təsdiqi (dəvət
        // linki ilə girişdirsə inviter-ə +100 Coin burada təsdiqlənir)
        Analytics.track("login")
        confirmReferralIfNeeded()
        refreshFromServer()
    }

    // D-149: signInDemo() SİLİNDİ — vahid hardcoded demo hesabı (D-050
    // qalığı, demo@qoshul.com sabitləri) istifadəçi APK-sında görünmür.
    // Real axın: SupabaseAuth.signUp/signIn/signInWithGoogle → signIn().

    fun signOut() {
        signedInV = false
        // C: növbəti girişdə profil yenidən serverdən oxunana qədər loading
        profileLoadedV = false
        syncErrorV = ""
        onboardedV = false
        // D-193: disk keşi tam silinir (başqa hesabın datası göstərilməz)
        az.qoshul.app.core.backend.HomeCache.clear()
        emit()
        // D-188: UI qərarı AuthManager-dədir — çıxışda SignedOut-a qaytar
        az.qoshul.app.core.auth.AuthManager.resetToSignedOut()
    
    // V0.100: çat keşi təmizlənir (privacy — növbəti hesab keş görmür)
    runCatching { az.qoshul.app.core.v3.ChatOfflineCache.clear() }}

    // ═════════════════════════ Onboarding (ROL B) ═════════════════════════

    fun setProfileCreation(
        first: String, last: String, birth: LocalDate,
        gdr: String = "", bioText: String = "", photos: Int = 1,
    ) {
        firstNameV = first
        lastNameV = last
        profileNameV = "$first $last".trim()
        birthDateV = birth
        genderV = gdr
        bioV = bioText
        photoCountV = photos
        emit()
        // D-152: onboarding addımı serverə PERSIST olunur (restart-da itmir)
        report(
            SyncEvent.SaveProfileIntent(
                firstName = first.ifBlank { null },
                lastName = last.ifBlank { null },
                birthDateIso = birth.toString(),
                gender = gdr.ifBlank { null },
                bio = bioText.ifBlank { null },
                photoCount = photos,
            ),
        )
    }

    fun setInterests(intr: List<String>) {
        interestsV = intr
        emit()
        // D-152: maraqlar serverdə atomik əvəz olunur (slug-larla).
        // D-181: slugsForSelection — onboarding QRUPLARI göstərilir
        // (rolCategories); qrup → alt kateqoriya slüqları. Əvvəl qrup
        // adı fallback slüqa düşüb FK pozurdu (user_interests →
        // categories.slug). Buradan yalnız DB-də mövcud slüqlar çıxır.
        report(
            SyncEvent.SaveProfileIntent(interests = intr.flatMap { Taxonomy.slugsForSelection(it) }.distinct()),
        )
    }

    /**
     * Loop 37 (direktiv 1.2 — „Bio bölməsi“): profildən bio redaktəsi.
     * Mətn profildə görünür və serverdə profiles.bio-da saxlanılır
     * (save_profile p_bio — 0014-dən beri mövcuddur; redaktor UI-yə ilk
     * dəfə bu loopda bağlanır). 280 simvola qədər.
     */
    fun setBio(text: String) {
        val v = text.trim().take(280)
        bioV = v
        emit()
        report(SyncEvent.SaveProfileIntent(bio = v.ifBlank { null }))
    }

    /**
     * V2 (Addım 1): Məqsəd Nişanı — profil şəklinin üstündəki niyyət etiketi.
     * Yalnız [az.qoshul.app.core.model.intentBadgeOptions] siyahısından
     * qəbul olunur; boş string seçimi silir.
     */
    fun setIntentBadge(badge: String) {
        val v = badge.trim().takeIf {
            it in az.qoshul.app.core.model.intentBadgeOptions
        } ?: ""
        intentBadgeV = v
        emit()
        report(SyncEvent.SaveProfileIntent(intentBadge = v))
    }

    /** V2 (Addım 1): sosial şəbəkə linkləri — Boy/Çəki vitrin əvəzi. */
    fun setSocialLinks(links: az.qoshul.app.core.model.SocialLinks) {
        socialLinksV = links
        emit()
        report(SyncEvent.SaveProfileIntent(socialLinks = links))
    }

    /** ROL B axınının sonu: +50 XP, günlük giriş, onboarded. A2: default clock-dan. */
    fun finishOnboarding(today: LocalDate = now().toLocalDate()) {
        completeRegistration()
        onboardedV = true
        // D-181: onboarding TAMAMLANDI → profil qərarı VERİLDİ (MainActivity
        // !profileLoaded qapısı loading göstərir; lokal onboarding axınında
        // server profil oxunuşu olmur — sonsuz spinner qarşısı)
        profileLoadedV = true
        dailyLogin(today)
        emit()
        // D-188: ana menyu ANİ açılır — AuthManager phase final qərarı
        // alır (onboarded=true) + keşə yazılır (restart-da da birbaşa)
        az.qoshul.app.core.auth.AuthManager.onProfileLoaded(true)
        // V2 (Addım 3, spec „Addım B“): onboarding bitən kimi istifadəçi
        // (1) öz şəhərinin icma çatına qoşulur və (2) „Qoshul Bələdçi“
        // salamlama dialoqu alır — çat siyahısı heç vaxt boş açılmır.
        if (cityV.isNotBlank()) communityChatJoin(cityV)
        report(SyncEvent.GuideBotIntent)
        // D-152: onboarded=true serverdə qeyd alınır — restart-dan sonra
        // istifadəçi bir daha onboarding görmür; şəhər/status və s. də
        // bu son paketdə göndərilir (boş olmayanlar).
        // 0009: SON paket BÜTÜN şəxsi sahələri daşıyır — hansısa addımın
        // RPC-si uğursuz olsa belə final yazış tam profili qurur
        // (DB-dəki hər sahə qeydiyyatda istifadə olunur).
        report(
            SyncEvent.SaveProfileIntent(
                firstName = firstNameV.takeIf { it.isNotBlank() },
                lastName = lastNameV.takeIf { it.isNotBlank() },
                city = cityV.takeIf { it.isNotBlank() },
                status = statusV.takeIf { it.isNotBlank() },
                gender = genderV.takeIf { it.isNotBlank() },
                bio = bioV.takeIf { it.isNotBlank() },
                // V2 (Addım 1): Məqsəd Nişanı + sosial linklər final paketdə
                intentBadge = intentBadgeV.ifBlank { null },
                socialLinks = socialLinksV.takeIf { !it.isEmpty },
                university = universityV.takeIf { it.isNotBlank() },
                workField = workFieldV.takeIf { it.isNotBlank() },
                languages = languagesV.takeIf { it.isNotEmpty() },
                goals = goalsV.takeIf { it.isNotEmpty() },
                personality = personalityV?.traits,
                availability = availabilityV.takeIf { it.isNotEmpty() },
                groupSize = groupSizeV.takeIf { it.isNotBlank() },
                budget = budgetV.takeIf { it.isNotBlank() },
                onboarded = true,
            ),
        )
    }

    // D-151: adoptDemoHostedEvent() SİLİNDİ — "e-mafiya" demo tədbiri
    // (D-026 qalığı) server data ilə əvəz olundu; host adı serverdən gəlir.

    // ═════════════════════════ Profil ═════════════════════════

    fun setProfileName(name: String) {
        profileNameV = name
        val parts = name.trim().split(Regex("\\s+"))
        firstNameV = if (parts.isNotEmpty()) parts.first() else name
        lastNameV = if (parts.size > 1) parts.subList(1, parts.size).joinToString(" ") else ""
        emit()
    }

    /**
     * D-112 (profil redaktə ekranı): ad + soyad AYRI sahələr — vahid
     * profileName törəməsi "Ad Soyad" (boş soyadda yalnız ad).
     */
    fun setProfileFullName(first: String, last: String) {
        firstNameV = first.trim()
        lastNameV = last.trim()
        profileNameV = listOf(firstNameV, lastNameV)
            .filter { it.isNotEmpty() }.joinToString(" ")
        emit()
        // D-152: profil redaktə persistensiya
        report(
            SyncEvent.SaveProfileIntent(
                firstName = firstNameV.takeIf { it.isNotEmpty() },
                lastName = lastNameV.takeIf { it.isNotEmpty() },
            ),
        )
    }

    /**
     * D-203 (Loop 15): qalereya şəkli — editor təsdiqindən sonra KAYD ET
     * düyməsi ilə DB-yə yazılır (add_profile_photo RPC, 0010; 6-dək şəkil).
     */
    fun addProfilePhoto(url: String) {
        report(SyncEvent.AddProfilePhotoIntent(url))
    }

    /**
     * D-202 (Loop 15): tədbir şəkli — yalnız tədbir sahibi
     * (set_event_image RPC, 0010; events.image_url).
     */
    fun setEventImage(eventId: String, url: String) {
        report(SyncEvent.SetEventImageIntent(eventId, url))
    }

    /** D-112: profil şəkli seçimi — imagePaint açarı. */
    fun setAvatar(key: String) {
        avatarV = key
        emit()
        // D-152: avatar serverdə photo_urls[0] kəimi saxlanılır
        report(SyncEvent.SetAvatarIntent(key))
    }

    /**
     * D-187 (sahib direktivi: „userin özünün seçdiyi uzun şəklin … ətrafını
     * yuvarlaqlaşdır“): COVER (uzun şəkil) seçimi — brend açarlarından.
     * Serverdə profiles.cover_image_key saxlanılır (0016); kəşf kartının
     * üz şəkli və profil başlığı bu açardan göstərilir.
     */
    fun setCover(key: String) {
        coverImageKeyV = key
        // 0014 (Loop 27): ilk cover yükləmə +15 — server set_cover RPC-də də
        // eyni açarla verilir (award_xp idempotent); burada optimistic güzgü.
        if (key.isNotBlank()) award("cover-set", XpRules.COVER_XP)
        emit()
        report(SyncEvent.SetCoverIntent(key))
    }

    /**
     * 0014 (Loop 27): boy/çəki — Information bloku. Hər ikisi dolu olanda
     * bir dəfəlik +15 (server save_profile-da 'body-info' açarı ilə eyni
     * qədəri verir — award() idempotent optimistic güzgüdür).
     * Boş gələn dəyər DB NULL yazır (açıq silmə).
     */
    fun setBodyInfo(heightCm: Int?, weightKg: Int?) {
        heightCmV = heightCm
        weightKgV = weightKg
        if (heightCm != null && weightKg != null) {
            award("body-info", XpRules.BODY_INFO_XP)
        }
        emit()
        report(
            SyncEvent.SaveProfileIntent(
                heightCm = heightCm?.toString() ?: "",
                weightKg = weightKg?.toString() ?: "",
            ),
        )
    }

    /**
     * D.1 (D-170): profil seçimləri Ayarlardan idarə olunur — hər biri
     * dərhal serverə yazılır (SaveProfileIntent). Onboarding eyni
     * setter-ləri işlədir (mənbə fərqi yoxdur).
     */
    fun setStatus(id: String) {
        statusV = id
        emit()
        report(SyncEvent.SaveProfileIntent(status = id.ifBlank { null }))
    }

    fun setLanguages(langs: List<String>) {
        languagesV = langs
        emit()
        report(SyncEvent.SaveProfileIntent(languages = langs.ifEmpty { null }))
    }

    fun setGroupSize(gs: String) {
        groupSizeV = gs
        emit()
        // D-184: boş string ÖTÜRÜLÜR ("" → serverdə NULL yazır — 0015
        // miqrasiyası: btrim('')='' → null). Köhnə ifBlank{null} kontraktı
        // „toxunma“ idi — istifadəçi seçimi geri ala bilmirdi.
        report(SyncEvent.SaveProfileIntent(groupSize = gs))
    }

    fun setBudget(b: String) {
        budgetV = b
        emit()
        // D-184: boş string ÖTÜRÜLÜR ("" → serverdə NULL — 0015)
        report(SyncEvent.SaveProfileIntent(budget = b))
    }

    fun setCity(name: String) {
        cityV = name
        emit()
        // D-152: şəhər dəyişimi serverə yazılır
        report(SyncEvent.SaveProfileIntent(city = name.takeIf { it.isNotBlank() }))
    }

    // ── 0009 (sahib direktivi: „databasedə olan hər field proqramda
    // istifadə olunmalıdır, qeydiyyat hissəsini genişləndir“): əvvəl
    // university/work_field/goals/availability HEÇ BİR UI-da istifadə
    // olunmurdu (yalnız serverdən oxunurdu). Onboarding + profil
    // redaktəsi artıq bu sahələri də yazır.

    fun setUniversity(u: String) {
        universityV = u
        emit()
        report(SyncEvent.SaveProfileIntent(university = u.takeIf { it.isNotBlank() }))
    }

    fun setWorkField(w: String) {
        workFieldV = w
        emit()
        report(SyncEvent.SaveProfileIntent(workField = w.takeIf { it.isNotBlank() }))
    }

    fun setGoals(goals: List<String>) {
        goalsV = goals
        emit()
        report(SyncEvent.SaveProfileIntent(goals = goals.ifEmpty { null }))
    }

    fun setAvailability(avail: List<String>) {
        availabilityV = avail
        emit()
        report(SyncEvent.SaveProfileIntent(availability = avail.ifEmpty { null }))
    }

    fun setMapVisibility(v: MapVisibility) {
        mapVisibilityV = v
        emit()
        // H.1 (D-170): görünmə seçimi SERVERƏ yazılır (EVERYONE/FRIENDS/OFF);
        // server RLS ikinci cihazdan baxışda tətbiq edir, klient süzgəci
        // yalnız ikinci qatdır (server avtoriteti)
        report(SyncEvent.PrefsIntent(mapVisibility = v.name))
    }

    /**
     * G.1 (D-170): davamlı lokasiya axınından gələn real fix → server.
     * Throttle/dəqiqlik filtri QoshulLocation-da (<=20m D-189, ≥15m hərəkət,
     * 4s interval) — bura yalnız TƏMİZ fix-lər çatır.
     */
    fun reportLocation(lat: Double, lng: Double) {
        report(SyncEvent.LocationUpdateIntent(lat, lng))
    }

    fun setShowDistance(v: Boolean) {
        showDistanceV = v
        emit()
        // H.1 (D-170): məsafə göstərişi serverdə saxlanılır
        report(SyncEvent.PrefsIntent(showDistance = v))
    }

    // ═════════════════════════ Dizayn (D-118/D-119) ═════════════════════════

    /**
     * D-119 (direktiv 2026-11-10): dizayn seçimi — brend rəngi (Yaşıl default /
     * Qızılı) və mod (Ağ default / Qara). Setter Q.apply çağırır — bütün tokenlər
     * snapshot-state olduğundan bütün kompozisiyalar dərhal yenidən çəkilir.
     * (Demo mərhələsi: digər ayarlar kimi — şəhər, görünüş rejimi — sessiya
     * daxilində saxlanılır, saxlamanın D-079 backend-i gələndə davam edəcək.)
     */
    fun setDesignColor(c: DesignColor) {
        if (designColorV == c) return
        designColorV = c
        Q.apply(designColorV, designModeV)
        emit()
    }

    fun setDesignMode(m: DesignMode) {
        if (designModeV == m) return
        designModeV = m
        Q.apply(designColorV, designModeV)
        emit()
    }

    /** §9.5: UI dili — dərhal tətbiq olunur (L10n recompose) + hesabda saxlanır. */
    fun setUiLang(code: String) {
        if (uiLangV == code) return
        uiLangV = code
        az.qoshul.app.core.ui.L10n.lang = code
        report(SyncEvent.PrefsIntent(uiLang = code))
        emit()
    }

    // ═════════════════════════ Tədbir əməliyyatları (ROL TAB 3) ═════════════════════════

    fun join(id: String): Boolean {
        val e = eventById(id) ?: return false
        if (e.past || e.isFull || joinedV.contains(id)) return false
        // D-169: qoşulma SERVER-ə gedir (əvvəl yalnız lokal idi —
        // restart-da iştirak İTİRDİ; server FULL/PAST/approval yoxlaması
        // avtoritativdir, lokal optimistic UI dərhal göstərir)
        report(SyncEvent.JoinEventIntent(id))
        if (e.approval) {
            pendingV.add(id)
        } else {
            joinedV.add(id)
            award("join-$id", XpRules.JOIN_XP)
        }
        emit()
        return true
    }

    fun leave(id: String) {
        // D-169: çıxış serverdə (status LEFT) — əvvəl yalnız lokal idi
        report(SyncEvent.LeaveEventIntent(id))
        joinedV.remove(id)
        pendingV.remove(id)
        // Loop 30 (direktiv 2.2b): yer açıldı — gözləmə siyahısındakı İLK
        // şəxs avtomatik keçir + mərkəzi bildiriş alır.
        val e = eventById(id)
        if (e != null && !e.past && !e.isFull) {
            promoteFromWaitlist(id)
        }
        emit()
    }

    /** Loop 30 (direktiv 2.2b): event DOLUDURSA gözləmə siyahısına yazıl. */
    fun joinOrWaitlist(id: String): String? {
        val e = eventById(id) ?: return null
        if (e.past || joinedV.contains(id) || pendingV.contains(id)) return null
        if (e.modStatus == EventModStatus.CANCELLED) return null
        if (e.isFull) {
            val name = profileNameV.ifBlank { "İstifadəçi" }
            val list = waitlistV.getOrPut(id) { mutableListOf() }
            if (list.contains(name)) return null
            list.add(name)
            notify(
                NotifType.EVENT_JOIN,
                "Gözləmə siyahısına yazıldın",
                "„${e.title}“ doludur — yer açılarsa ilk növbə sənə xəbər verəcəyik.",
            )
            emit()
            return "WAITLIST"
        }
        return if (join(id)) "JOINED" else null
    }

    /** Gözləmədən ilk şəxsi iştirakçıya keçir + bildiriş. */
    private fun promoteFromWaitlist(id: String) {
        val list = waitlistV[id] ?: return
        val next = list.firstOrNull() ?: return
        list.removeAt(0)
        if (list.isEmpty()) waitlistV.remove(id)
        val e = eventById(id) ?: return
        notify(
            NotifType.EVENT_JOIN,
            "Yer açıldı — gözləmədən keçdin",
            "„${e.title}“ üçün yer boşaldı, ilk növbə sənə verildi.",
        )
    }

    fun toggleSave(id: String) {
        // D-169: saxla/sil serverdə (saved_events) — əvvəl yalnız lokal idi
        report(SyncEvent.SaveEventIntent(id))
        if (!savedV.remove(id)) savedV.add(id)
        emit()
    }

    /** ROL TAB 3: məkanda QR/yerləşmə ilə check-in → +40 XP + nişanlar. */
    fun checkInEvent(id: String, at: LocalDateTime = now()): Boolean {
        val e = eventById(id) ?: return false
        if (!joinedV.contains(id) || checkedInV.contains(id)) return false
        report(SyncEvent.CheckInIntent(id, lat = null, lng = null))
        checkedInV.add(id)
        award("checkin-$id", XpRules.CHECK_IN_XP)
        // Nişanlar (ROL F)
        if (!earnedBadgesV.contains("firstEvent")) {
            earnedBadgesV.add("firstEvent")
        } else if (checkedInV.size >= 10) {
            earnedBadgesV.add("tenEvents")
        }
        if (e.city != cityV) earnedBadgesV.add("traveler")
        if (at.hour >= 20) earnedBadgesV.add("nightOwl")
        // ROL F: öz tədbirimdə ≥3 iştirakçı gəlibsə hosting XP
        if (e.host == profileNameV && e.participants >= XpRules.HOSTING_MIN_PARTICIPANTS) {
            award("hosting-$id", XpRules.HOSTING_XP)
        }
        emit()
        return true
    }

    fun createEvent(
        title: String, category: String, city: String, location: String,
        date: String, time: String, capacity: Int, description: String,
        epochDay: Int, price: Int = 0, ageLimit: String = "Hamı üçün",
        language: String = "Azərbaycan dili", level: String = "Hamı üçün",
        format: String = "Oflayn", approval: Boolean = false,
        recurring: String = "Bir dəfəlik", tags: List<String> = emptyList(),
        lat: Double? = null, lng: Double? = null,
        // D-206 (Loop 16, sahib direktivi): tədbir yaratma sheetində
        // tərəfdaş məkan seçilərsə — events.venue_id serverdə qeyd olunur
        venueId: String? = null,
        // Loop 30 (direktiv 1.1): vahid event mühərriki — mənbə, tur bağı,
        // qısa qaydalar (istifadəçi eventi, partnyor tədbiri, tur aktivliyi)
        source: EventSource = EventSource.USER,
        tourId: String? = null,
        rules: String = "",
        // V2 (Addım 1): media karusel — foto URL-ləri + qısa video
        mediaUrls: List<String> = emptyList(),
        videoUrl: String = "",
        // V2 (Addım 5): müddət (dəqiqə) — 3-lü info kartı üçün
        durationMinutes: Int = 60,
    ) {
        val c = dataSource.findCity(city) // D-050: naməlum şəhər → Bakı mərkəzi
        val id = "c${eventsV.size + 1}-${now().nano / 1_000_000 % 100000}"
        eventsV.add(
            0,
            QoshulEvent(
                id = id, title = title, category = category,
                image = dataSource.imageForCategory(category),
                city = city, location = if (format == "Onlayn") "Onlayn görüş" else location,
                lat = lat ?: c?.lat ?: 40.4093, lng = lng ?: c?.lng ?: 49.8671, distance = 0.0,
                time = time,
                // D-051 fix: ISO tarix yerinə etiket ("Bu gün"/"Sabah"/"Noy 2") —
                // fake data ilə eyni format, kartlar və "Bu axşam" sayğısı tutarlı.
                date = dateLabelFor(epochDay.toLong(), today()),
                epochDay = epochDay, past = false,
                capacity = capacity, participants = 1, host = profileNameV,
                description = description,
                price = if (price > 0) price else null,
                ageLimit = ageLimit, language = language, level = level,
                format = format, approval = approval, recurring = recurring, tags = tags,
                // Loop 30 (direktiv 1.3): partnyor məkan bağı lokal eventdə də
                // qeyd olunur (bağlı rezervasiya/görüş nöqtəsi — D-206-ın
                // server tərəfinə əlavə lokal tərəf)
                venueId = venueId,
                source = source, tourId = tourId, rules = rules,
                mediaUrls = mediaUrls, videoUrl = videoUrl,
                durationMinutes = durationMinutes,
            ),
        )
        joinedV.add(id)
        // ROL F: yaratma XP dərhal YOX — ≥3 iştirakçı check-in-də verilir.
        report(
            SyncEvent.CreateEventIntent(
                localId = id, title = title, category = category, city = city,
                location = if (format == "Onlayn") "Onlayn görüş" else location,
                dateIso = java.time.LocalDate.ofEpochDay(epochDay.toLong()).toString(),
                time = time, capacity = capacity, description = description,
                priceAzn = if (price > 0) price else null,
                ageLimit = ageLimit, language = language, level = level,
                format = format, approval = approval, recurring = recurring,
                lat = lat ?: c?.lat, lng = lng ?: c?.lng, venueId = venueId,
                imageKey = dataSource.imageForCategory(category),
                mediaUrls = mediaUrls, videoUrl = videoUrl,
                durationMinutes = durationMinutes,
            )
        )
        emit()
    }

    /**
     * ROL F: rəy +15, həftədə max 3. A2: həftə dönüşündə sıfırlanır; default clock-dan.
     *
     * N3 (M0): həftə slotu yalnız REAL mükafatdan sonra yanır — eyni tədbirə
     * təkrar rəy (award idempotensiyası) slot YANDIRMIR. Əlavə: tədbir
     * mövcud olmalıdır (naməlum ID rədd).
     */
    fun addReview(eventId: String, rating: Int, comment: String, today: LocalDate = now().toLocalDate()): Boolean {
        if (eventById(eventId) == null) return false
        // Loop 25 (benchmark review C-T8): report əvvəl dedup-yoxlamadan ÖNCƏ
        // gedirdi — eyni tədbirə ikinci rəy serverə QƏBUL olunurdu (yalnız XP
        // idempotent idi). İndi: report yalnız dedup keçəndən sonra.
        val key = weekKey(today)
        if (key != reviewXpWeekKey) {
            reviewXpWeekKey = key
            reviewXpThisWeek = 0
        }
        if (xpEventIds.contains("review-$eventId")) return false // N3: təkrar — slot yanmır
        if (reviewXpThisWeek >= XpRules.REVIEW_XP_WEEKLY_CAP) return false
        report(SyncEvent.AddReviewIntent(eventId, rating, comment))
        if (!award("review-$eventId", XpRules.REVIEW_XP)) return false
        reviewXpThisWeek++
        emit()
        return true
    }

    // ═════════════════════════ Match (ROL D) ═════════════════════════

    /**
     * Match namizədləri: swipe edilməyib, bloklanıb YOX, məhdudlaşdırılıb YOX.
     * V2 (Addım 1, self-match bug): cari istifadəçinin ÖZ kartı da mütləq
     * süzülür (`candidate.id !== currentUser.id`) — people_for_you RPC bu
     * qayğıyı serverdə artıq edir; buradaki filter Feed karuseli və xəritə
     * pinlərinə (people siyahısı) ikinci qat kimi gəlir.
     */
    val matchCandidates: List<Person>
        get() = dataSource.people.filter { p ->
            p.id != myUserIdV &&
                !swipesV.containsKey(p.id) && !blockedV.contains(p.id) &&
                !restrictedUsersV.contains(p.id)
        }

    /**
     * ROL D: "Maraqlıyam"/"Keç". D-176 (ikinci dalğa): match qərarı SERVERDƏN
     * gəlir — record_swipe cavabındakı `matched` bayrağı. Köhnə klient
     * tərəfli `Person` proqnoz sahəsi SİLİNDİ (server avtoriteti, qayda 8).
     *
     * D-187 (sahib direktivi): „Keç“ → 30 GÜN bu insan görünmür (server
     * pəncərəsi — read_swipes/match_candidates 0016); „Maraqlanıram“
     * → kart TAM SİLİNİR (LIKE həmişə qalıcı) və söhbət açılır.
     *
     * Axın (maraq bildiriləndə): TƏK RPC — record_swipe birbaşa çağırılır
     * (ikili güzgü report() YOX — ikiqat yazma olmazdı). Cavab:
     *  • MATCHED     → optimistic match UI + XP (serverdə onsuz da hazır);
     *  • NOT_MATCHED → swipe serverdə qeyd olundu, match yoxdur — amma
     *                  kart yenə SİLİNİR və chat AÇILIR (D-187: maraq =
     *                  söhbət başlanğıcı, qarşılıqlılıq şərt deyil);
     *  • ERROR       → KART GERİ QAYIDIR (swipesV-dən silinir — istifadəçi
     *                  yenidən swipe edə bilər), xəta istifadəçiyə görünür;
     *  • OFFLINE     → server yoxdur (test engine / PLACEHOLDER) — güzgü
     *                  intent-i çıxır, match məlum deyil (false).
     */
    /** Loop 18: suspend — runBlocking(5s) main thread-i ANR həddinə qədər
     *  BLOKLAYIRDI (yavaş şəbəkədə toxunuş donması). UI scope.launch
     *  ilə çağırır; kart uçuş animasiyası + nəticə UX-u eyni qalır. */
    suspend fun swipe(personId: String, interested: Boolean): Boolean {
        if (swipesV.containsKey(personId) || blockedV.contains(personId)) return false
        // Loop 25: hər swipe başlanğıcında xəta bayrağı sıfırlanır (aşağıda)
        lastSwipeFailedV = false
        swipesV[personId] = interested
        if (!interested) {
            report(SyncEvent.SwipeIntent(personId, interested = false, matched = false))
            emit()
            return false
        }
        val p = personById(personId)
        if (p == null) {
            // D-176: naməlum ID — kartı keçmək olmaz, rollback (RPC getmir)
            swipesV.remove(personId)
            return false
        }
        when (swipeRpc(personId)) {
            SwipeOutcome.OFFLINE -> {
                // server yoxdur — yalnız güzgü intent-i (test/PLACEHOLDER)
                report(SyncEvent.SwipeIntent(personId, interested = true, matched = false))
                emit()
                return false
            }
            SwipeOutcome.ERROR -> {
                // D-176: RPC xətası — KART GERİ QAYIDIR + xəta görünür
                swipesV.remove(personId)
                lastSwipeFailedV = true
                syncErrorV = "Swipe göndərilə bilmədi — kart geri qayıtdı, yenidən cəhd et"
                emit()
                return false
            }
            SwipeOutcome.NOT_MATCHED -> {
                // D-187: maraq QEYDƏ ALINDI (kart silinir, chat açılır) —
                // qarşılıqlı match hələ yoxdur, amma söhbət açıqdır
                lastLikedPersonIdV = personId
                friendMessagesV.getOrPut(personId) { mutableListOf() }
                emit()
                return false
            }
            SwipeOutcome.MATCHED -> {
                // Match! → bildiriş + chat + XP (gündə max 3; serverdə də var)
                matchesV.add(personId)
                friendshipsV[personId] = "accepted"
                friendMessagesV.getOrPut(personId) { mutableListOf() }
                lastMatchedPersonIdV = personId
                lastLikedPersonIdV = personId
                notify(
                    NotifType.MATCH,
                    "Yeni match: ${p.fullName}",
                    "Qarşılıqlı maraq yarandı — söhbəti başlat!",
                )
                val today = now().toLocalDate()
                if (matchXpDay != today) {
                    matchXpDay = today
                    matchXpToday = 0
                }
                if (matchXpToday < XpRules.MATCH_XP_DAILY_CAP) {
                    matchXpToday++
                    award("match-$personId", XpRules.MATCH_XP)
                }
                emit()
                return true
            }
        }
    }

    /** D-176: record_swipe RPC nəticəsi. */
    enum class SwipeOutcome { MATCHED, NOT_MATCHED, ERROR, OFFLINE }

    /** Server təsdiqli son match (UI dialoq üçün; consume ilə təmizlənir). */
    private var lastMatchedPersonIdV: String? = null

    /**
     * D-187: son MARAQ bildirilən insan (match OLMASA da) — MatchScreen
     * swipe animasiyası bitəndə birbaşa söhbətə keçir. Consume ilə təmizlənir.
     */
    private var lastLikedPersonIdV: String? = null

    /** Loop 25: son swipe RPC XƏTASI — UI (likedOpen/chat keçidi) yoxlayır:
     *  ERROR halında maraq serverə ÇATMAYIB → söhbətə keçid YOX (itkin like
     *  qarşısı). Boolean swipe() ERROR-u NOT_MATCHED-dən ayırmadığı üçün ayrı
     *  bayraq lazımdır (imza testlərlə sabitdir). */
    private var lastSwipeFailedV = false

    /** Loop 25: son swipe RPC xətası (PeopleScreen/MatchScreen oxuyur). */
    val lastSwipeFailed: Boolean get() = lastSwipeFailedV

    /** D-187: son maraq bildirilən şəxs (match olsun-olmasın) — UI keçidi üçün. */
    fun consumeLastLiked(): String? {
        val v = lastLikedPersonIdV
        lastLikedPersonIdV = null
        return v
    }

    /**
     * D-176: swipe RPC — record_swipe birbaşa (sinxron, timeout qorumalı).
     * Match dialoqu kart uçuş animasiyası ilə birgə açılmalıdır (UX qərarı);
     * RPC xətası/timeout → ERROR (kart geri qayıdır). Test engine-lər
     * (scope=null / konfiqurasiyasız) → OFFLINE (güzgü report() gedir).
     * [swipeOutcomeOverride] — testlər nəticəni inyeksiya edir (SwipeServerTest).
     */
    internal var swipeOutcomeOverride: ((personId: String) -> SwipeOutcome)? = null

    internal suspend fun swipeRpc(personId: String): SwipeOutcome {
        swipeOutcomeOverride?.let { return it(personId) }
        if (scope == null) return SwipeOutcome.OFFLINE
        if (!az.qoshul.app.core.backend.BackendConfig.isConfigured) return SwipeOutcome.OFFLINE
        if (az.qoshul.app.core.backend.SupabaseBackend.client == null) return SwipeOutcome.OFFLINE
        val call = az.qoshul.app.core.backend.SupabaseSync.mapEvent(
            SyncEvent.SwipeIntent(personId, interested = true, matched = false),
        ) ?: return SwipeOutcome.ERROR
        // Loop 25 (Android offline-first sənədi — "retry with backoff"):
        // əvvəl TƏK cəhd idi — keçici şəbəkə flutter-i (QR/MTU/DNS) birbaşa
        // ERROR verib kartı geri qaytarırdı. İndi ERROR halında 1 retry
        // (300ms backoff); biznes cavabı (MATCHED/NOT_MATCHED) alınan kimi
        // dayanır (record_swipe idempotentdir — (swiper,target) unikal).
        var last: SwipeOutcome = SwipeOutcome.ERROR
        repeat(2) { attempt ->
            if (attempt == 1) kotlinx.coroutines.delay(300)
            last = kotlinx.coroutines.withTimeoutOrNull(SWIPE_RPC_TIMEOUT_MS) {
                val r = az.qoshul.app.core.backend.SupabaseBackend.rpcNow(call).getOrNull()
                // record_swipe → [{"matched": true, "awarded_xp": true}]
                val arr = r as? kotlinx.serialization.json.JsonArray
                val obj = arr?.firstOrNull() as? kotlinx.serialization.json.JsonObject
                val prim = obj?.get("matched") as? kotlinx.serialization.json.JsonPrimitive
                when (prim?.content) {
                    "true" -> SwipeOutcome.MATCHED
                    "false" -> SwipeOutcome.NOT_MATCHED
                    else -> SwipeOutcome.ERROR
                }
            } ?: SwipeOutcome.ERROR // timeout
            if (last != SwipeOutcome.ERROR) return last
        }
        return last
    }

    /** D-176: swipe RPC gözləmə həddi (kart animasiyası ~300ms; ANR qoruması). */
    private companion object {
        const val SWIPE_RPC_TIMEOUT_MS = 5000L
    }

    /** D-176: son server-təsdiqli match ID-si (MatchScreen dialoqu açır). */
    fun consumeLastMatch(): String? {
        val v = lastMatchedPersonIdV
        lastMatchedPersonIdV = null
        return v
    }


    // ═════════════════════════ Rezerv (ROL E) ═════════════════════════

    val reservationRestricted: Boolean
        get() = restrictedUntilV != null && now().isBefore(restrictedUntilV)

    /** ROL E axını: tarix → slot → nəfər → qeyd → kupon → təsdiq. */
    fun createReservation(
        venue: Partner, date: String, time: String, party: Int,
        note: String = "", couponCode: String? = null,
        // Loop 29 (direktiv 3.2c): admin məkanında zona seçimi — yalnız
        // AÇIQ zonalar seçilə bilər (UI tərəfindən filtrələnir)
        zoneId: String? = null,
    ): Reservation? {
        if (reservationRestricted) return null
        // Loop 29 (direktiv 3.2c): admin məkanı + zona seçilibsə zona AÇIQ
        // olmalıdır (BAĞLI/MƏŞĞUL zonaya istifadəçi rezerv edə BİLMƏZ —
        // istifadəçilər yalnız boş və açıq yerləri görür).
        val adminZone = if (venue.id == ADMIN_VENUE_ID) adminZonesV.firstOrNull { it.id == zoneId } else null
        if (venue.id == ADMIN_VENUE_ID && (zoneId == null || adminZone == null ||
                adminZone.status != AdminZoneStatus.OPEN)
        ) return null
        // Kupon yoxlaması (ROL G): aktiv + bu məkana aiddir
        var coupon: UserCoupon? = null
        if (couponCode != null) {
            coupon = couponsV.firstOrNull { it.code == couponCode }
            if (coupon == null || !coupon.isActive(now()) || coupon.venueId != venue.id) return null
            // Loop 25 (Yelp/Airbnb idempotensiya pariteti — server 0004-də
            // kupon create_reservation ANINDA USED olur): kupon başqa PENDING/
            // CONFIRMED rezervə bağlısa İKİNCİ dəfə istifadə OLUNMUR.
            if (coupon.used) return null
            val attached = reservationsV.any { r ->
                r.couponCode == coupon.code &&
                    (r.status == ResvStatus.PENDING || r.status == ResvStatus.CONFIRMED)
            }
            if (attached) return null
        }
        // Loop 25 (Stripe idempotensiya pariteti): eyni məkan+tarix+saat üçün
        // ikili toxunuş = bir rezerv — mövcud PENDING/CONFIRMED qaytarılır.
        reservationsV
            .firstOrNull { r ->
                r.venueId == venue.id && r.date == date && r.time == time &&
                    (r.status == ResvStatus.PENDING || r.status == ResvStatus.CONFIRMED)
            }
            ?.let { return it }
        val id = "local-${reservationsV.size + 1}"
        val resv = Reservation(
            id = id, venueId = venue.id, venueName = venue.name, venueImage = venue.image,
            date = date, time = time, party = party, note = note,
            couponCode = coupon?.code,
            // I.2 (D-170): QR KODU SERVERDƏ YARANIR (create_reservation —
            // CSPRNG). Klient mock QR ÜRETMİR: boş string = "kod gəlir";
            // refreshFromServer rezervasiyanı server ID/QR ilə əvəz edir.
            qrCode = "",
            createdAt = now(),
            status = if (venue.autoAccept) ResvStatus.CONFIRMED else ResvStatus.PENDING,
        )
        reservationsV.add(0, resv)
        // Loop 25: kupon REZERV ANINDA istifadə olunmuş kimi işarələnir —
        // server create_reservation eynini edir (0004: status='USED');
        // əvvəl yalnız checkInReservation işarələyirdi → kupon „Kupon seç“
        // siyahısında qalırdı və ikinci rezervə yapışdırıla bilirdi.
        if (coupon != null) coupon.used = true
        // M1: QR/share token serverdə yaranır (N1/N8) — bu görüntü yalnız lokal
        report(
            SyncEvent.CreateReservationIntent(
                venueId = venue.id,
                dateIso = dateLabelToIso(date, today()) ?: today().toString(),
                time = time, party = party, note = note,
                couponCode = coupon?.code, localId = id,
            )
        )
        notify(
            NotifType.RESV_UPDATE,
            if (venue.autoAccept) "Rezerv təsdiqləndi" else "Rezerv gözləyir",
            "${venue.name} · $date $time · $party nəfər" +
                if (venue.autoAccept) "" else " — partnyor təsdiqini gözləyir",
        )
        // Loop 29 (direktiv 3.2b/c): admin məkanında zona rezervlə MƏŞĞUL
        // olur + rezerv admin siyahısına düşür (mənbə: Tətbiqdən).
        if (venue.id == ADMIN_VENUE_ID && adminZone != null) {
            val zoneName = adminZone.name
            val deposit = zoneDepositForNow(adminZone.id, time)
            adminResvV.add(
                0,
                AdminReservation(
                    id = "ar-${adminResvV.size + 1}",
                    customerName = "${firstNameV} ${lastNameV}".trim(),
                    customerPhone = "",
                    zoneId = adminZone.id, zoneName = zoneName,
                    date = date, time = time, party = party,
                    source = AdminResvSource.APP, deposit = deposit,
                    createdAt = now(),
                    status = if (venue.autoAccept) ResvStatus.CONFIRMED else ResvStatus.PENDING,
                ),
            )
            adminZone.status = AdminZoneStatus.BUSY
        }
        emit()
        return resv
    }

    /** Loop 29 (direktiv 4.1/4.2): zonanın „12:00“ tipli saat üçün depoziti. */
    private fun zoneDepositForNow(zoneId: String, time: String): Int {
        val hour = time.trim().split(":").firstOrNull()?.toIntOrNull() ?: return 0
        return adminDepositFor(zoneId, hour, today())
    }

    /** ROL E-6: partnyor QR-i skan edir → İSTİFADƏ OLUNDU + XP + kupon istifadə. */
    fun checkInReservation(id: String): Boolean {
        val resv = reservationsV.firstOrNull { it.id == id } ?: return false
        if (!resv.canCheckIn) return false
        report(SyncEvent.UseReservationIntent(resv.qrCode))
        resv.status = ResvStatus.USED
        award("resv-$id", XpRules.RESERVATION_XP)
        if (resv.couponCode != null) {
            couponsV.filter { it.code == resv.couponCode }.forEach { it.used = true }
        }
        emit()
        return true
    }

    // ═════════════════════════════════════════════════════════════════
    // Loop 30 (sahib direktivi 2026-12-03): TUR ŞİRKƏTİ SİSTEMİ + VAHİD
    // EVENT MÜHƏRRİKİ (tur mərhələləri = eventlər)
    // ═════════════════════════════════════════════════════════════════

    /** Direktiv 3.3: operator müraciəti — eyni mərhələli axın. */
    fun submitTourOperatorApplication(op: TourOperator): TourOperator {
        val code = "%06d".format((100000..999999).random())
        op.status = AdminApplyStatus.PENDING
        op.verifyCode = code
        tourOpV = op
        notify(
            NotifType.SYSTEM,
            "Tur müraciəti göndərildi",
            "„${op.companyName}“ müraciəti təsdiq gözləyir — komanda e-poçtla əlaqə saxlayacaq.",
        )
        emit()
        return op
    }

    fun tourOperatorVerifyCode(code: String): Boolean {
        val op = tourOpV ?: return false
        if (op.status != AdminApplyStatus.PENDING || code != op.verifyCode) return false
        op.status = AdminApplyStatus.ACTIVE
        notify(NotifType.TOUR, "Tur paneli aktivləşdi", "„${op.companyName}“ tur paneli açıldı.")
        emit()
        return true
    }

    fun setTourPin(pin: String) {
        require(pin.length in 4..6 && pin.all { it.isDigit() }) { "PIN 4-6 rəqəmdən ibarət olmalıdır" }
        tourPinV = pin
        tourUnlockedV = true
        emit()
    }

    fun tourUnlock(pin: String): Boolean {
        if (tourPinV.isEmpty() || pin != tourPinV) return false
        tourUnlockedV = true
        emit()
        return true
    }

    fun tourLock() {
        tourUnlockedV = false
        emit()
    }

    fun tourById(id: String): Tour? = toursV.firstOrNull { it.id == id }

    /** Direktiv 3.3: tur yaratma (yalnız AKTİV operator). */
    fun tourCreate(
        title: String, category: String, description: String,
        priceAzn: Int, depositAzn: Int, capacity: Int,
        startDate: String, epochDay: Int, time: String, startPoint: String,
        lat: Double, lng: Double, phone: String, whatsapp: String,
        // ── Loop 37 (direktiv 6.2 — tur xüsusi axını): nəqliyyat + marşrut ──
        busType: String = "",
        seatCount: Int = 0,
        routeStops: List<az.qoshul.app.core.model.TourStop> = emptyList(),
    ): Tour? {
        val op = tourOpV ?: return null
        if (op.status != AdminApplyStatus.ACTIVE) return null
        val t = Tour(
            id = "tour-${toursV.size + 1}", title = title, category = category,
            company = op.companyName, description = description,
            priceAzn = priceAzn, depositAzn = depositAzn, capacity = capacity,
            participants = 0, startDate = startDate, epochDay = epochDay,
            time = time, startPoint = startPoint, lat = lat, lng = lng,
            phone = phone, whatsapp = whatsapp,
            busType = busType, seatCount = seatCount,
            routeStops = routeStops.toMutableList(),
        )
        toursV.add(0, t)
        notify(
            NotifType.TOUR,
            "Yeni tur yayımlandı",
            "„${t.title}“ — ${t.startDate}, ${t.capacity} yer. İndi qoşulmaq mümkündür.",
        )
        emit()
        return t
    }

    /**
     * Direktiv 1.2: tur mərhələsi — EYNİ ANDA ardıcıl EVENT kimi qeyd
     * olunur (vahid event mühərriki: source = TUR, tourId bağı ilə).
     * İstifadəçi həm bütöv tura, həm ayrılıqda event cədvəlinə baxır.
     */
    fun tourAddStage(
        tourId: String, title: String, kind: TourStageKind,
        epochDay: Int, time: String, location: String,
        lat: Double, lng: Double, durationMin: Int, stageCapacity: Int,
    ): TourStage? {
        val t = tourById(tourId) ?: return null
        val stage = TourStage(
            id = "st-${t.stages.size + 1}", title = title, kind = kind,
            date = dateLabelFor(epochDay.toLong(), today()),
            epochDay = epochDay, time = time, location = location,
            lat = lat, lng = lng, durationMin = durationMin,
            capacity = stageCapacity,
        )
        // VAHİD MÜHƏRRİK: mərhələ EVENT kimi yaranır (eventlər siyahısında +
        // xəritədə avtomatik görünür). Yaradıcı (operator) avtomatik qoşulur.
        createEvent(
            title = title, category = t.category, city = cityV.ifBlank { "Bakı" },
            location = location, date = stage.date, time = time,
            capacity = if (stageCapacity > 0) stageCapacity else t.capacity,
            description = "„${t.title}“ turu · ${kind.label}\n${t.description}",
            epochDay = epochDay, price = 0, format = "Oflayn",
            approval = false, lat = lat, lng = lng,
            source = EventSource.TUR, tourId = tourId, rules = "",
        )
        val linked = eventsV.firstOrNull { it.tourId == tourId && it.title == title }
        t.stages.add(stage.copy(linkedEventId = linked?.id))
        emit()
        return t.stages.last()
    }

    fun tourCancel(tourId: String) {
        val t = tourById(tourId) ?: return
        t.cancelled = true
        // Tur yenilənməsi — mərkəzi bildiriş (direktiv 4.1)
        notify(NotifType.TOUR, "Tur ləğv edildi", "„${t.title}“ turu ləğv edildi — iştirakçılara xəbər verildi.")
        // Mərhələ-eventlər də LƏĞV statusuna keçir (4.2 etiketləri)
        eventsV.filter { it.tourId == tourId }.forEach {
            it.modStatus = EventModStatus.CANCELLED
        }
        emit()
    }

    fun tourDelete(tourId: String) {
        toursV.removeAll { it.id == tourId }
        eventsV.removeAll { it.tourId == tourId }
        waitlistV.remove(tourId)
        contentReportsV.remove(tourId)
        emit()
    }

    // ═════════ Loop 37 (direktiv 4.3): BİZNES PROFİL + STATUS PAYLAŞIMLARI ═════════

    /**
     * Loop 37 (direktiv 4.3/1): tur şirkəti profilinin paneldən
     * redaktəsi (telefon, e-poçt, kateqoriya, alt-kateqoriya, ünvan,
     * park həcmi) + cover şəkli URL-i ayrıca [tourSetCompanyCover].
     */
    fun tourOperatorUpdate(
        phone: String, email: String, category: String,
        subcategory: String, address: String, fleetSize: String,
    ) {
        val op = tourOpV ?: return
        op.phone = phone.trim()
        op.email = email.trim()
        op.category = category
        op.subcategory = subcategory
        op.address = address.trim()
        op.fleetSize = fleetSize.trim()
        emit()
    }

    /** Loop 37 (direktiv 4.3/1): tur şirkəti panelinin cover şəkli. */
    fun tourSetCompanyCover(url: String) {
        val op = tourOpV ?: return
        op.coverUrl = url
        emit()
    }

    /** Loop 37 (direktiv 4.3/1): məkan (admin) panelinin cover şəkli. */
    fun adminSetVenueCover(url: String) {
        val app = adminAppV ?: return
        app.coverUrl = url
        emit()
    }

    /**
     * Loop 37 (direktiv 4.3/2 — „status paylaşımları“): məkan/tur
     * sahibinin öz auditoriyası üçün qısa yayını („Bu həftə sonu canlı
     * musiqi“, „Marşruta 2 yer əlavə olundu“). scope: „VENUE“ | „TOUR“.
     */
    fun businessPostStatus(scope: String, text: String) {
        val t = text.trim()
        if (t.isEmpty()) return
        val author = when (scope) {
            "TOUR" -> tourOpV?.companyName ?: return
            else -> adminAppV?.venueName ?: return
        }
        businessPostsV.add(
            0,
            az.qoshul.app.core.model.BusinessStatusPost(
                id = "post-${businessPostsV.size + 1}",
                scope = scope, author = author,
                text = t.take(500), createdAt = now(),
            ),
        )
        emit()
    }

    /** Loop 37 (direktiv 4.3/2): scope üzrə status paylaşımları. */
    fun businessStatusPosts(scope: String): List<az.qoshul.app.core.model.BusinessStatusPost> =
        businessPostsV.filter { it.scope == scope }


    /** Direktiv 2.2b: tura qoşul — doludursa gözləmə siyahısı. */
    fun tourJoin(tourId: String): String? {
        val t = tourById(tourId) ?: return null
        if (t.cancelled) return null
        if (t.isFull) {
            val name = profileNameV.ifBlank { "İstifadəçi" }
            val list = waitlistV.getOrPut(tourId) { mutableListOf() }
            if (list.contains(name)) return null
            list.add(name)
            notify(
                NotifType.TOUR,
                "Gözləmə siyahısında",
                "„${t.title}“ turu doludur — yer açılarsa xəbər verəcəyik.",
            )
            emit()
            return "WAITLIST"
        }
        t.participants += 1
        tourJoinedV.add(tourId)
        notify(NotifType.TOUR, "Tura qoşuldun", "„${t.title}“ — ${t.startDate}, ${t.startPoint}.")
        emit()
        return "JOINED"
    }

    fun tourLeave(tourId: String) {
        val t = tourById(tourId) ?: return
        tourJoinedV.remove(tourId)
        t.participants = (t.participants - 1).coerceAtLeast(0)
        // yer açıldı — gözləmədən ilk şəxs keçir (2.2b)
        if (!t.isFull) promoteTourWaitlist(t)
        emit()
    }

    private fun promoteTourWaitlist(t: Tour) {
        val list = waitlistV[t.id] ?: return
        val next = list.firstOrNull() ?: return
        list.removeAt(0)
        if (list.isEmpty()) waitlistV.remove(t.id)
        t.participants += 1
        notify(
            NotifType.TOUR,
            "Yer açıldı — tura keçdin",
            "„${t.title}“ üçün yer boşaldı, ilk növbə sənə verildi.",
        )
    }

    /** Direktiv 4.2: istifadəçi eventi / partnyor-tur paylaşımına şikayət. */
    fun reportEvent(id: String, reason: String): Boolean {
        val e = eventById(id) ?: return false
        contentReportsV[id] = reason
        e.modStatus = EventModStatus.PENDING_MOD
        notify(
            NotifType.SYSTEM,
            "Şikayət göndərildi",
            "„${e.title}“ moderasiyaya göndərildi — tezliklə baxılacaq.",
        )
        emit()
        return true
    }

    fun reportTour(id: String, reason: String): Boolean {
        val t = tourById(id) ?: return false
        contentReportsV[id] = reason
        t.reported = true
        notify(
            NotifType.SYSTEM,
            "Şikayət göndərildi",
            "„${t.title}“ turu moderasiyaya göndərildi.",
        )
        emit()
        return true
    }

    /** Moderasiya qərarı: təsdiqlə (məlumat təsdiqlənməsi — 4.2). */
    fun modApproveEvent(id: String) {
        val e = eventById(id) ?: return
        e.modStatus = EventModStatus.APPROVED
        contentReportsV.remove(id)
        notify(NotifType.SYSTEM, "Moderasiya: təsdiqləndi", "„${e.title}“ yayımda qalır.")
        emit()
    }

    /** Moderasiya qərarı: ləğv et (4.2 status etiketi: LƏĞV EDİLİB). */
    fun modCancelEvent(id: String) {
        val e = eventById(id) ?: return
        e.modStatus = EventModStatus.CANCELLED
        contentReportsV.remove(id)
        notify(NotifType.SYSTEM, "Moderasiya: ləğv edildi", "„${e.title}“ ləğv olundu.")
        emit()
    }

    fun modApproveTour(id: String) {
        val t = tourById(id) ?: return
        t.reported = false
        contentReportsV.remove(id)
        notify(NotifType.SYSTEM, "Moderasiya: təsdiqləndi", "„${t.title}“ turu yayımda qalır.")
        emit()
    }

    fun modCancelTour(id: String) {
        modCancelEventHelper(id)
    }

    private fun modCancelEventHelper(id: String) {
        val t = tourById(id) ?: return
        t.cancelled = true
        t.reported = false
        contentReportsV.remove(id)
        eventsV.filter { it.tourId == id }.forEach { it.modStatus = EventModStatus.CANCELLED }
        notify(NotifType.SYSTEM, "Moderasiya: ləğv edildi", "„${t.title}“ turu ləğv olundu.")
        emit()
    }

    /** Loop 30 (direktiv 1.1b): eventin gözləmə sırası. */
    fun waitlistFor(id: String): List<String> = waitlistV[id] ?: emptyList()

    // ═════════════════════════════════════════════════════════════════
    // Loop 29 (sahib direktivi 2026-12-03): ŞİRKƏT HESABI / ADMIN PANEL
    // ═════════════════════════════════════════════════════════════════

    /** Aktiv admin məkanının ID-si (müraciət aktivləşəndə yaranır). */
    private fun adminOffersActive() = adminOffersV.filter { it.active }

    /** Loop 29 (direktiv 1.3): „Göndər“ → müraciət TƏSDİQ GÖZLƏYİR.
     *  6 rəqəmli təsdiq kodu CSharp-random ilə yaranır (real axında Qoşul
     *  komandası e-poçtla göndərir — direktiv 2.1; demo bunu simulyasiya
     *  edir və status ekranında „sınaq kodu“ kimi göstərilir). */
    fun submitAdminApplication(app: AdminApplication): AdminApplication {
        val code = "%06d".format((100000..999999).random())
        app.status = AdminApplyStatus.PENDING
        app.verifyCode = code
        adminAppV = app
        notify(
            NotifType.SYSTEM,
            "Müraciət göndərildi",
            "„${app.venueName}“ müraciəti təsdiq gözləyir — komanda e-poçtla əlaqə saxlayacaq.",
        )
        emit()
        return app
    }

    /** Loop 29 (direktiv 2.2): təsdiq kodu daxil edildi → panel AKTİV. */
    fun adminVerifyCode(code: String): Boolean {
        val app = adminAppV ?: return false
        if (app.status != AdminApplyStatus.PENDING || code != app.verifyCode) return false
        app.status = AdminApplyStatus.ACTIVE
        notify(NotifType.SYSTEM, "Admin panel aktivləşdi", "„${app.venueName}“ admin paneli açıldı.")
        emit()
        return true
    }

    /** Loop 29 (direktiv 2.3): müstəqil admin PIN — şəxsi hesabdan AYRI. */
    fun setAdminPin(pin: String) {
        require(pin.length in 4..6 && pin.all { it.isDigit() }) { "PIN 4-6 rəqəmdən ibarət olmalıdır" }
        adminPinV = pin
        adminUnlockedV = true
        emit()
    }

    /** Loop 29 (direktiv 2.3): hər girişdə PIN qapısı. */
    fun adminUnlock(pin: String): Boolean {
        if (adminPinV.isEmpty() || pin != adminPinV) return false
        adminUnlockedV = true
        emit()
        return true
    }

    fun adminLock() {
        adminUnlockedV = false
        emit()
    }

    /** Direktiv 2.3-ün tam təmizliyi: müraciəti sıfırla (demo/testing). */
    fun adminReset() {
        adminAppV = null
        adminZonesV.clear()
        adminResvV.clear()
        adminOffersV.clear()
        adminPinV = ""
        adminUnlockedV = false
        emit()
    }

    /** Aktiv müraciət → Partner (xəritədə + „Partnyor endirimləri“ndə görünür). */
    private fun adminPartnerOrNull(): Partner? {
        val app = adminAppV ?: return null
        if (app.status != AdminApplyStatus.ACTIVE) return null
        val bestPercent = adminOffersActive().maxOfOrNull { it.percent } ?: 0
        return Partner(
            id = ADMIN_VENUE_ID, name = app.venueName,
            category = app.subcategory.ifBlank { app.category },
            address = app.address, city = cityV.ifBlank { "Bakı" },
            deal = null, hours = app.hours, image = ImageKey.COFFEE,
            lat = app.lat, lng = app.lng, photoUrls = emptyList(),
            priceRange = "₼₼", autoAccept = false,
            rating = 4.5, reviewsCount = 0,
            openFrom = 10, openTo = 23,
            discountPercent = bestPercent,
        )
    }

    /** Loop 29 (direktiv 3.1): zona əlavə et — ad + tutum + tip. */
    fun adminAddZone(name: String, type: AdminZoneType, capacity: Int): AdminZone {
        val z = AdminZone(
            id = "z-${adminZonesV.size + 1}", name = name, type = type,
            capacity = capacity, status = AdminZoneStatus.OPEN,
        )
        adminZonesV.add(z)
        emit()
        return z
    }

    fun adminDeleteZone(zoneId: String) {
        adminZonesV.removeAll { it.id == zoneId }
        adminResvV.removeAll { it.zoneId == zoneId && it.status == ResvStatus.PENDING }
        emit()
    }

    /** Loop 29 (direktiv 3.2): zona statusu — AÇIQ / MƏŞĞUL / BAĞLI. */
    fun adminSetZoneStatus(zoneId: String, status: AdminZoneStatus) {
        adminZonesV.firstOrNull { it.id == zoneId }?.status = status
        emit()
    }

    /** Loop 29 (direktiv 4.1/4.2): zona üzrə depozit qaydası (null = yox). */
    fun adminSetZoneDeposit(zoneId: String, deposit: AdminDeposit?) {
        adminZonesV.firstOrNull { it.id == zoneId }?.deposit = deposit
        emit()
    }

    /** Zonanın seçilən saat üçün tələb olunan depoziti (saat aralığı + həftəsonu). */
    fun adminDepositFor(zoneId: String, hour: Int, date: LocalDate): Int {
        val d = adminZonesV.firstOrNull { it.id == zoneId }?.deposit ?: return 0
        if (hour < d.fromHour || hour >= d.toHour) return 0
        if (d.weekendOnly && date.dayOfWeek !in listOf(java.time.DayOfWeek.SATURDAY, java.time.DayOfWeek.SUNDAY)) return 0
        return d.amount
    }

    /** Loop 29 (direktiv 3.2b): kənar rezervasiya (telefon/WhatsApp/yerində) —
     *  zona dərhal MƏŞĞUL olur + rezerv siyahıya düşür. */
    fun adminAddExternalReservation(
        zoneId: String, customerName: String, customerPhone: String,
        date: String, time: String, party: Int, source: AdminResvSource,
    ): AdminReservation? {
        val zone = adminZonesV.firstOrNull { it.id == zoneId } ?: return null
        if (zone.status == AdminZoneStatus.CLOSED) return null
        val resv = AdminReservation(
            id = "ar-${adminResvV.size + 1}",
            customerName = customerName, customerPhone = customerPhone,
            zoneId = zone.id, zoneName = zone.name,
            date = date, time = time, party = party, source = source,
            deposit = zone.deposit?.amount ?: 0,
            createdAt = now(), status = ResvStatus.CONFIRMED,
        )
        adminResvV.add(0, resv)
        zone.status = AdminZoneStatus.BUSY
        emit()
        return resv
    }

    /** Loop 29 (direktiv 3.3): rezerv statusu dəyişir — ləğvdə zona açılır. */
    fun adminSetResvStatus(resvId: String, status: ResvStatus) {
        val r = adminResvV.firstOrNull { it.id == resvId } ?: return
        r.status = status
        if (status == ResvStatus.CANCELLED || status == ResvStatus.NO_SHOW) {
            // zona boşaldı — yalnız başqa aktiv rezerv yoxdursa AÇIQ
            val stillBusy = adminResvV.any {
                it.zoneId == r.zoneId && it.status in listOf(ResvStatus.PENDING, ResvStatus.CONFIRMED)
            }
            if (!stillBusy) adminSetZoneStatus(r.zoneId, AdminZoneStatus.OPEN)
        }
        emit()
    }

    /** Loop 29 (direktiv 5.2): təklif yarat/redaktə (aktiv/passiv idarəsi ilə). */
    fun adminUpsertOffer(id: String?, label: String, percent: Int, xpPrice: Int) {
        if (id != null) {
            adminOffersV.firstOrNull { it.id == id }?.let {
                it.label = label; it.percent = percent; it.xpPrice = xpPrice
            }
        } else {
            adminOffersV.add(0, AdminOffer(id = "ao-${adminOffersV.size + 1}", label = label, percent = percent, xpPrice = xpPrice))
        }
        emit()
    }

    fun adminSetOfferActive(id: String, active: Boolean) {
        adminOffersV.firstOrNull { it.id == id }?.active = active
        emit()
    }

    fun adminDeleteOffer(id: String) {
        adminOffersV.removeAll { it.id == id }
        emit()
    }

    /** Loop 29 (direktiv 5.1): məkan profili yenilə (ad/saat/əlaqə/e-poçt). */
    fun adminUpdateProfile(venueName: String, hours: String, phone: String, email: String) {
        val app = adminAppV ?: return
        adminAppV = app.copy(
            venueName = venueName.ifBlank { app.venueName },
            hours = hours.ifBlank { app.hours },
            phone = phone.ifBlank { app.phone },
            email = email.ifBlank { app.email },
        ).also {
            it.status = app.status; it.verifyCode = app.verifyCode
        }
        emit()
    }

    /** Loop 29 (direktiv 5.1): məkan fotoqalereyasını yenilə (maks 6). */
    fun adminSetPhotos(photos: List<String>) {
        val app = adminAppV ?: return
        adminAppV = app.copy(photos = photos.take(6)).also {
            it.status = app.status; it.verifyCode = app.verifyCode
        }
        emit()
    }

    /** Loop 29 (direktiv 5.3): kupon kodunu YOXLA (istifadə statusu ilə). */
    fun adminLookupCoupon(code: String): UserCoupon? =
        couponsV.firstOrNull { it.code.equals(code.trim(), ignoreCase = true) }

    /** Loop 29 (direktiv 5.3): kuponu İSTİFADƏ OLUNDU kimi qeyd et. */
    fun adminMarkCouponUsed(code: String): Boolean {
        val c = adminLookupCoupon(code) ?: return false
        c.used = true
        emit()
        return true
    }

    /** Loop 29 (direktiv 5.3): Coin (XP kart) kodu yoxla — 60s etibarlılıq. */
    fun adminVerifyXpCard(code: String): Boolean {
        val card = xpCardV ?: return false
        return card.nonce == code.trim() && card.isValid(now())
    }

    /** ROL E-7: ləğv — server qaydası (cancel_reservation) avtoritativdir. */
    fun cancelReservation(id: String) {
        reservationsV.filter { it.id == id && it.canCancel }.forEach { r ->
            report(SyncEvent.CancelReservationIntent(id))
            r.status = ResvStatus.CANCELLED
            notify(
                NotifType.RESV_UPDATE,
                "Rezerv ləğv edildi",
                "${r.venueName} · ${r.date} ${r.time} rezervi ləğv olundu.",
            )
        }
        emit()
    }

    /** ROL E-7: gəlməmə — 3 dəfə → 7 gün rezerv hüququ məhdudiyyəti. */
    fun markNoShow(id: String) {
        reservationsV.filter { it.id == id && it.canCancel }.forEach { r ->
            report(SyncEvent.NoShowIntent(id))
            r.status = ResvStatus.NO_SHOW
            noShowCountV++
            if (noShowCountV >= XpRules.NO_SHOW_LIMIT) {
                restrictedUntilV = now().plusDays(XpRules.NO_SHOW_RESTRICTION_DAYS.toLong())
                notify(
                    NotifType.RESV_UPDATE,
                    "Rezerv hüququ müvəqqəti məhdudlaşdırıldı",
                    "3 dəfə gəlməmə qeydə alındı — ${XpRules.NO_SHOW_RESTRICTION_DAYS} " +
                        "gün sonra rezerv yenidən açılacaq.",
                )
            }
        }
        emit()
    }

    // ═════════════════════════ Kuponlar (ROL G) ═════════════════════════

    /** Bu istifadəçiyə görünən təkliflər: səviyyə-avto (açılıb) + XP ilə alınanlar. */
    val visibleOffers: List<CouponOffer>
        get() = offersV.filter { o -> if (o.autoByLevel) o.unlockedFor(rankIndex) else true } +
            // Loop 29 (direktiv 5.2): admin təklifləri də eyni blokda
            adminOffersActive().map { o ->
                CouponOffer(
                    id = "admin-offer-${o.id}", venueId = ADMIN_VENUE_ID,
                    venueName = adminAppV?.venueName ?: "Məkan", label = o.label,
                    percent = o.percent, xpPrice = o.xpPrice, autoByLevel = false,
                )
            }

    /**
     * D-026 (L.6): XP ilə kupon al — həmin obyektin Endirim XP balansından.
     *
     * N2/A3 (M0): köhnə 5 səssiz-null yolu typed nəticə ilə GÖRÜNƏNDİR —
     * [CouponPurchase.Failure.error] səbəbi UI-da izahat kimi göstərilir.
     * B6/istifadəçi qərarı (2026-11-07): balansda VAR OLANDAN çox xərcləmək
     * olmaz — kupon diskret alışdır, qismən alınmır → REDD.
     */
    fun buyCoupon(offerId: String): CouponPurchase {
        report(SyncEvent.BuyCouponIntent(offerId))
        val offer = offersV.firstOrNull { it.id == offerId }
            ?: return CouponPurchase.Failure(SpendError.OFFER_NOT_FOUND)
        if (offer.autoByLevel) return CouponPurchase.Failure(SpendError.AUTO_ONLY)
        if (!offer.unlockedFor(rankIndex)) return CouponPurchase.Failure(SpendError.LEVEL_LOCKED)
        val acct = venueXp[offer.venueId]
            ?: return CouponPurchase.Failure(SpendError.NO_ACCOUNT)
        if (acct.balance < offer.xpPrice) return CouponPurchase.Failure(SpendError.INSUFFICIENT_BALANCE)
        // B6: spend artıq mənfiləşmir — uğursuzluq (balans preview arası
        // dəyişibsə) yenə balans xətası kimi görünəndir.
        if (!acct.spend(offer.xpPrice, "Kupon alındı: ${offer.label}", "xl${ledgerSeq++}", now())) {
            return CouponPurchase.Failure(SpendError.INSUFFICIENT_BALANCE)
        }
        val coupon = UserCoupon(
            id = "uc$couponSeq",
            offerId = offer.id,
            code = "QSHUL-${couponSeq.toString().padStart(4, '0')}-${offer.venueId.uppercase()}",
            venueId = offer.venueId,
            venueName = offer.venueName,
            label = offer.label,
            expiresAt = now().plusDays(offer.validityDays.toLong()),
            purchasedAt = now(),
        )
        couponSeq++
        couponsV.add(0, coupon)
        notify(
            NotifType.COUPON_EXPIRING,
            "Kupon alındı: ${offer.label}",
            "${offer.venueName} · ${offer.validityDays} gün etibarlıdır. " +
                "Vaxtı bitərsə XP geri qaytarılmır.",
        )
        emit()
        return CouponPurchase.Success(coupon)
    }

    /** Bu məkanda rezervə tətbiq edilə bilən aktiv kuponlar (ROL E-3). A2: now parametrli. */
    fun activeCouponsFor(venueId: String): List<UserCoupon> =
        couponsV.filter { it.isActive(now()) && it.venueId == venueId }

    // ═════════════════════════ Endirim XP (D-026, product-spec L) ═════════════════════════

    /**
     * L.4-4: xərcləmə önizləməsi — məzənnə + limit yoxlaması.
     *
     * A1 (M0): xəta açarları TYPED ([SpendError]) — köhnə "hesap" tipo-
     * orfoqrafiyası UI-da `else -> ""` ilə səssiz yox olurdu.
     * C1 (istifadəçi qərarı, 2026-11-07): cap/balans aşımında əməliyyat
     * REDD edilir (CLAMP deyil) — "yalnız hesabda var olan qədəri istifadə
     * oluna bilər".
     */
    fun previewSpend(venueId: String, xpAmount: Int, billAzn: Double): SpendPreview {
        report(SyncEvent.PreviewSpendIntent(venueId, xpAmount, billAzn))
        val acct = venueXp[venueId]
            ?: return SpendPreview(false, 0.0, SpendError.NO_ACCOUNT)
        if (xpAmount <= 0 || billAzn <= 0) {
            return SpendPreview(false, 0.0, SpendError.INVALID_INPUT)
        }
        // D-061 "nə olar əgər": xp_per_azn konfiqurasiyası 0/negativ gəlsə
        // (gələcək server xp_config cədvəli) sıfıra bölmə/Infinity olmasın.
        if (acct.config.xpPerAzn <= 0) {
            return SpendPreview(false, 0.0, SpendError.BAD_CONFIG)
        }
        if (acct.balance < xpAmount) return SpendPreview(false, 0.0, SpendError.INSUFFICIENT_BALANCE)
        if (acct.config.minBillAzn > 0 && billAzn < acct.config.minBillAzn) {
            return SpendPreview(false, 0.0, SpendError.BILL_BELOW_MIN)
        }
        val discount = xpAmount.toDouble() / acct.config.xpPerAzn
        val cap = billAzn * acct.config.maxDiscountPercent / 100
        if (discount > cap + 0.001) {
            return SpendPreview(false, cap, SpendError.CAP_EXCEEDED)
        }
        return SpendPreview(true, discount, null)
    }

    /** L.4-5: atomik xərcləmə — double-spend qadağan (serverdə spend_venue_xp). */
    fun spendVenueXp(
        venueId: String, xpAmount: Int, billAzn: Double,
        note: String = "Kassada XP endirimi",
    ): Double? {
        report(SyncEvent.SpendIntent(venueId, xpAmount, billAzn, note))
        val p = previewSpend(venueId, xpAmount, billAzn)
        if (!p.ok) return null
        // D-061 "nə olar əgər" — preview ilə spend arası hesab yoxa çıxsa
        // (gələcək server sinxronu) !! əvəzinə təyin olunmuş null qayıdışı.
        val acct = venueXp[venueId] ?: return null
        // B6 (M0): atomik xərcləmə — spend mənfi balansa yol vermir;
        // uğursuzluq (preview arası balans dəyişibsə) səssiz deyil.
        if (!acct.spend(xpAmount, note, "xl${ledgerSeq++}", now())) return null
        notify(
            NotifType.COUPON_EXPIRING,
            "XP endirimi tətbiq olundu",
            "${acct.venueName} · $xpAmount XP → " +
                String.format(java.util.Locale.US, "%.2f", xpAmount.toDouble() / acct.config.xpPerAzn) +
                " ₼ endirim. Receipt ledger-ə yazıldı.",
        )
        emit()
        return p.discount
    }

    // — L.4-1: müştərinin dinamik XP kartı (60s, tək istifadəlik) —

    fun regenerateXpCard(venueId: String) {
        report(SyncEvent.XpCardIssueIntent(venueId))
        // I.2 (D-170): nonce SERVERDƏ yaranır (issue_xp_card_nonce —
        // pgcrypto CSPRNG). Klient köhnə mockCode-ı GÖSTƏRMİR: kart yalnız
        // server cavabından (applyServerData.xpCard) qurulur. Optimistic
        // boş kart = "yaradılır" vəziyyəti — refresh gələndə dolur.
        xpCardV = null
        xpCardVenueIdV = venueId
        emit()
    }

    /** Dinamik QR işlənib → təkrar istifadə mümkün deyil (L.4 qorunması). */
    fun markXpCardUsed() {
        xpCardV?.let { report(SyncEvent.XpCardConsumeIntent(it.nonce)) }
        xpCardV?.used = true
        emit()
    }

    /** XP kartı etibarlıdırmı (venue uyğun + vaxt bitməyib + işlənməyib). */
    fun xpCardValidFor(venueId: String): Boolean =
        // D-061: !! zənciri əvəzinə null-safe (vəziyyət paralel dəyişə bilər)
        xpCardV?.let { card -> xpCardVenueIdV == venueId && card.isValid(now()) } == true

    /**
     * D-175 (ikinci dalğa): XP kartının vaxtı bitəndə avtomatik RE-ISSUE.
     * XpCardScreen kartı açıq saxladıqda hər saniyə çağırılır (tick) —
     * vaxtı bitmiş kart (60s TTL) istifadəçinin əl ilə „Yenilə“ basmağını
     * gözləmir, serverdən yenisi dərhal istənir. Yalnız aktiv ekranda
     * işləyir (tick mənbəyi XpCardScreen-in LaunchedEffect-i).
     */
    fun reissueExpiredXpCard() {
        val venueId = xpCardVenueIdV ?: return
        val card = xpCardV ?: return
        if (!card.isValid(now()) && !card.used) {
            regenerateXpCard(venueId)
        }
    }

    // — L.3: təşkilatçı bitirmə axını (statik QR → şəkil → taq) —

    fun isActivityFinished(eventId: String): Boolean = finishedActivitiesV.contains(eventId)

    fun canFinishActivity(e: QoshulEvent): Boolean =
        e.past && e.venueId != null && e.host == profileNameV &&
            !finishedActivitiesV.contains(e.id)

    /** Aktivite bitir: təşkilatçı +50, hər taq edilən iştirakçı +25 (L.3). */
    fun finishActivity(e: QoshulEvent, taggedIds: List<String>): ActivityXpResult? {
        if (!canFinishActivity(e) || taggedIds.isEmpty()) return null
        // D-061: canFinishActivity venueId-ni yoxlayır, amma müdafiə
        // qatında təkrar null-check (gələcəkdə şərtlər dəyişərsə çökmə YOX)
        val venueId = e.venueId ?: return null
        val acct = venueXp[venueId] ?: return null
        finishedActivitiesV.add(e.id)

        // F2 (audit): server axını artıq finish_activity-dir — event ID +
        // taq edilmiş iştirakçılar gedir; məbləğ serverdə sabitlənib.
        report(SyncEvent.GrantVenueXpIntent(acct.venueId, e.id, taggedIds))

        // Təşkilatçı mükafatı — obyekt bazasına grant (A2: at = vahid clock).
        acct.grant(
            XpRules.ORGANIZER_XP,
            "Təşkilatçı mükafatı — „${e.title}“",
            "xl${ledgerSeq++}",
            now(),
        )

        val result = ActivityXpResult(
            organizerXp = XpRules.ORGANIZER_XP,
            perParticipantXp = XpRules.TAGGED_PARTICIPANT_XP,
            taggedCount = taggedIds.size,
            venueId = acct.venueId,
            venueName = acct.venueName,
        )

        notify(
            NotifType.LEVEL_UP,
            "+${XpRules.ORGANIZER_XP} Endirim Qoşul Coin qazandın",
            "${acct.venueName} · „${e.title}“ bitirildi. Şəkillər obyektin " +
                "biznes hesabına düşdü; ${taggedIds.size} iştirakçı taq edildi " +
                "(hər birinə +${XpRules.TAGGED_PARTICIPANT_XP} Qoşul Coin).",
        )
        emit()
        return result
    }

    // ═════════════════════════ Bildirişlər (ROL H) ═════════════════════════

    private fun notify(type: NotifType, title: String, body: String) {
        if (!notifPrefs.isEnabled(type)) return
        val t = now()
        if (type.isMarketing && isQuietHours(t)) return
        notificationsV.add(
            0,
            AppNotification(
                id = "n${notificationsV.size + 1}-${t.nano / 1_000_000 % 100000}",
                type = type, title = title, body = body, at = t,
            ),
        )
        if (notificationsV.size > 50) notificationsV.removeAt(notificationsV.size - 1)
    }

    fun markAllNotificationsRead() {
        // V0.98 (istifadəçi: „bildirişlər oxundu olmur“): optimistik yazı
        // RPC uğursuz olsa GERİ QAYTARILIR — əvvəl xəta udulurdu, refresh
        // isə read=false gətirirdi → „oxundu olmur“ təəssüratı yaranırdı.
        notificationsV.forEach { it.read = true }
        emit()
        // Loop 31 (sahib direktivi: „oxundu kimi qalması“): status
        // SERVERDƏ yazılır — refresh-dən sonra da oxundu qalır.
        val s = scope ?: return
        s.launch {
            val call = az.qoshul.app.core.backend.RpcCall(
                "mark_all_notifications_read",
                kotlinx.serialization.json.buildJsonObject { },
            )
            // dərhal + uğursuzsa 1.2s sonra bir təkrar (qısa şəbəkə kəsintisi)
            var ok = az.qoshul.app.core.backend.SupabaseBackend.rpcNow(call).isSuccess
            if (!ok) {
                kotlinx.coroutines.delay(1_200)
                ok = az.qoshul.app.core.backend.SupabaseBackend.rpcNow(call).isSuccess
            }
            if (!ok) {
                // server yazılmadı → lokal GERİ qaytar (doğru vəziyyət
                // göstərilir, istifadəçi yenidən cəhd edə bilər)
                notificationsV.forEach { it.read = false }
                emit()
            }
        }
    }

    /** Loop 31: tək bildiriş oxundu — serverdə qalıcı.
     *  V0.98: RPC uğursuz olsa lokal bayraq GERİ qaytarılır (1 təkrarla). */
    fun markNotificationRead(id: String) {
        val n = notificationsV.firstOrNull { it.id == id } ?: return
        if (!n.read) {
            n.read = true
            emit()
        }
        val s = scope ?: return
        s.launch {
            val call = az.qoshul.app.core.backend.RpcCall(
                "mark_notification_read",
                kotlinx.serialization.json.buildJsonObject {
                    put("p_notification_id", kotlinx.serialization.json.JsonPrimitive(id))
                },
            )
            var ok = az.qoshul.app.core.backend.SupabaseBackend.rpcNow(call).isSuccess
            if (!ok) {
                kotlinx.coroutines.delay(900)
                ok = az.qoshul.app.core.backend.SupabaseBackend.rpcNow(call).isSuccess
            }
            if (!ok) {
                notificationsV.firstOrNull { it.id == id }?.let {
                    it.read = false
                    emit()
                }
            }
        }
    }

    fun toggleNotifPref(t: NotifType, v: Boolean) {
        notifPrefs.setEnabled(t, v)
        emit()
        // 0.97: bildiriş seçimi ARTIQ SERVERƏ PERSIST olunur — əvvəl yalnız
        // lokal idi (restart-da itirdi; m4 push/xatırlatma tərcihləri
        // oxumurdu). notif_type DB tərəfi 0040-da uzlaşdırıldı (SYSTEM/TOUR).
        report(SyncEvent.NotifPrefIntent(notifType = t.name, enabled = v))
    }

    /** ROL H: tədbir xatırlatması (24s / 2s əvvəl) — m4 jobs cron tetikləyir. */
    fun eventReminder(e: QoshulEvent, whenText: String) {
        notify(
            NotifType.EVENT_REMINDER,
            "Tədbir $whenText",
            "${e.title} — ${e.date}, ${e.time} · ${e.location}",
        )
        emit()
    }

    // ═════════════════════════ Moderasiya (ROL I) ═════════════════════════

    /** ROL I: blok — qarşılıqlı görünməzlik, chat bağlanır. */
    fun blockUser(personId: String) {
        report(SyncEvent.BlockIntent(personId, blocked = true))
        blockedV.add(personId)
        friendshipsV.remove(personId)
        friendMessagesV.remove(personId)
        matchesV.remove(personId)
        emit()
    }

    /**
     * D-151 (master-spec bölmə 3): unmatch — uyğunluğu ləğv edir. Profil
     * aktiv matçlar və təkliflər siyahısından dərhal silinir (StateFlow
     * real-vaxt yenilənmə), blok siyahısına DÜŞMÜR (yumşaq ləğv).
     */
    fun unmatch(personId: String) {
        matchesV.remove(personId)
        friendshipsV.remove(personId)
        friendMessagesV.remove(personId)
        swipesV[personId] = false
        emit()
    }

    fun unblockUser(personId: String) {
        report(SyncEvent.BlockIntent(personId, blocked = false))
        blockedV.remove(personId)
        emit()
    }

    /** ROL I: report — eyni istifadəçiyə 3+ → avtomatik məhdudlaşdırma. */
    fun reportUser(personId: String, reason: String, note: String = "") {
        report(SyncEvent.ReportIntent("USER", personId, reason, note))
        reportsV.add(
            ReportEntry(
                targetType = "user", targetId = personId,
                reason = reason, note = note, at = now(),
            )
        )
        val count = (reportCountsV[personId] ?: 0) + 1
        reportCountsV[personId] = count
        if (count >= 3 && !restrictedUsersV.contains(personId)) {
            restrictedUsersV.add(personId)
        }
        emit()
    }

    // ═════════════ D-187: maraq bildirilən insanlar (chat siyahısı) ═════════════

    /**
     * D-187 (sahib direktivi: „maraqlanıram dedikdə onunla chat açılmalıdır
     * (chat açıldıqda tam o siyahıdan sil ki chatı olan insanı yenidən
     * görməsin)“): MARAQ BİLDİRİLMİŞ insanlar — kəşf dəstindən silinmiş,
     * Söhbətlər tabında göstərilir. Match olsun-olmasın: maraq = açıq
     * söhbət kanalı (LIKE serverdə qalıcıdır — read_swipes həmişə
     * qaytarır, kart bir daha geri gəlmir).
     */
    val likedPeople: List<Person>
        get() = dataSource.people.filter { p ->
            swipesV[p.id] == true && !blockedV.contains(p.id)
        }

    // ═════════════════════════ Söhbətlər ═════════════════════════

    // Loop 31: köhnə API-lər eyni imzada qalır, amma ARTIQ çat V2
    // (conversations/chat_messages) üzərindən gedir — çağırış yerləri
    // (EventDetail, profil DM, qrup) qırılmır.
    fun sendEventMessage(eventId: String, text: String) {
        val title = eventsV.firstOrNull { it.id == eventId }?.title ?: "Tədbir söhbəti"
        val conv = conversationsV.firstOrNull { it.isEvent && it.eventId == eventId }
            ?: ChatConversation(
                id = "ev-$eventId", kind = "EVENT", title = title, eventId = eventId,
            ).also { conversationsV.add(0, it) }
        sendChatMessage(conv, text)
        // legacy UI güzgüsü (EventDetail sheets) — qorunur
        eventMessagesV.getOrPut(eventId) { mutableListOf() }
            .add(ChatMessage("Sən", text, mine = true, pending = true))
        emit()
    }

    fun sendFriendMessage(personId: String, text: String) {
        val conv = conversationsV.firstOrNull { it.isDm && it.otherId == personId }
            ?: ChatConversation(
                id = "dm-$personId", kind = "DM",
                title = dataSource.people.firstOrNull { it.id == personId }?.firstName
                    ?: "Söhbət",
                otherId = personId,
            ).also { conversationsV.add(0, it) }
        sendChatMessage(conv, text)
        friendMessagesV.getOrPut(personId) { mutableListOf() }
            .add(ChatMessage("Sən", text, mine = true, pending = true))
        emit()
    }

    // ═════════════ D-195: QRUPLAR (eventlərdən ayrı) ═════════════

    /** D-195 → Loop 31: qrup mesajı çat V2 üzərindən. */
    fun sendGroupMessage(groupId: String, text: String) {
        val g = groupsV.firstOrNull { it.id == groupId }
        val conv = conversationsV.firstOrNull { it.isGroup && it.groupId == groupId }
            ?: ChatConversation(
                id = "gr-$groupId", kind = "GROUP",
                title = g?.name ?: "Qrup söhbəti", groupId = groupId,
            ).also { conversationsV.add(0, it) }
        sendChatMessage(conv, text)
        groupMessagesV.getOrPut(groupId) { mutableListOf() }
            .add(ChatMessage("Sən", text, mine = true, pending = true))
        emit()
    }

    /** D-195: qrup yarat — nəticə callback-də (uğurda refresh + açılış). */
    fun createGroup(
        username: String, name: String, bio: String, city: String,
        onResult: (ok: Boolean, error: String, groupId: String?) -> Unit,
    ) {
        val s = scope ?: return
        s.launch {
            val call = az.qoshul.app.core.backend.RpcCall(
                "create_group",
                kotlinx.serialization.json.buildJsonObject {
                    put("p_username", kotlinx.serialization.json.JsonPrimitive(username.trim().lowercase()))
                    put("p_name", kotlinx.serialization.json.JsonPrimitive(name.trim()))
                    put("p_bio", kotlinx.serialization.json.JsonPrimitive(bio.trim()))
                    put("p_city", kotlinx.serialization.json.JsonPrimitive(city.trim()))
                },
            )
            // Loop 33 (direktiv 6.2): client hazır deyilsə ÇÖKÜŞ YOX — səbirli xəta
            val res = runCatching {
                az.qoshul.app.core.backend.SupabaseBackend.rpcNow(call)
            }.getOrDefault(Result.failure(Exception("Bağlantı hazır deyil")))
            res.getOrNull()?.let { el ->
                val o = (el as? kotlinx.serialization.json.JsonArray)
                    ?.firstOrNull() as? kotlinx.serialization.json.JsonObject
                if (o != null) {
                    val ok = (o["ok"] as? kotlinx.serialization.json.JsonPrimitive)?.content == "true"
                    val err = (o["error"] as? kotlinx.serialization.json.JsonPrimitive)?.content ?: ""
                    val gid = (o["group_id"] as? kotlinx.serialization.json.JsonPrimitive)?.content
                    if (ok) refreshFromServer()
                    onResult(ok, err, gid)
                    return@launch
                }
            }
            val cause = res.exceptionOrNull()?.message?.take(80)
            onResult(
                false,
                if (cause != null) "Bağlantı xətası: $cause" else "Qrup yaradıla bilmədi — yenidən cəhd et",
                null,
            )
        }
    }

    /** D-195: username ilə qrupa qoşul (uğurda refresh + açılış). */
    fun joinGroup(
        groupUsername: String,
        onResult: (ok: Boolean, error: String) -> Unit,
    ) {
        val s = scope ?: return
        s.launch {
            val call = az.qoshul.app.core.backend.RpcCall(
                "join_group",
                kotlinx.serialization.json.buildJsonObject {
                    put("p_group_username", kotlinx.serialization.json.JsonPrimitive(groupUsername.trim().lowercase()))
                },
            )
            // Loop 33 (direktiv 6.2): client hazır deyilsə ÇÖKÜŞ YOX — səbirli xəta
            val res = runCatching {
                az.qoshul.app.core.backend.SupabaseBackend.rpcNow(call)
            }.getOrDefault(Result.failure(Exception("Bağlantı hazır deyil")))
            res.getOrNull()?.let { el ->
                val o = (el as? kotlinx.serialization.json.JsonArray)
                    ?.firstOrNull() as? kotlinx.serialization.json.JsonObject
                if (o != null) {
                    val ok = (o["ok"] as? kotlinx.serialization.json.JsonPrimitive)?.content == "true"
                    val err = (o["error"] as? kotlinx.serialization.json.JsonPrimitive)?.content ?: ""
                    if (ok) refreshFromServer()
                    onResult(ok, err)
                    return@launch
                }
            }
            val cause2 = res.exceptionOrNull()?.message?.take(80)
            onResult(
                false,
                if (cause2 != null) "Bağlantı xətası: $cause2" else "Qoşulma alınmadı — yenidən cəhd et",
            )
        }
    }

    /** D-195: qrupdan çıx (lokal + leave_group + refresh). */
    fun leaveGroup(groupId: String) {
        report(SyncEvent.LeaveGroupIntent(groupId))
        groupsV.removeAll { it.id == groupId }
        groupMessagesV.remove(groupId)
        emit()
    }

    /** D-195: qrup ID ilə tapma (söhbət başlığı üçün). */
    fun groupById(groupId: String): az.qoshul.app.core.backend.SupabaseReader.GroupInfo? =
        groupsV.firstOrNull { it.id == groupId }

    // ═════════════ D-196: USERNAME + AXTARIŞ ═════════════

    /** D-196: username dəyiş (profil redaktəsi; ad.soyad nöqtə formatı). */
    fun setUsername(username: String) {
        val u = username.trim().lowercase()
        if (u.isBlank()) return
        report(SyncEvent.SaveProfileIntent(username = u))
        // optimistic: lokal profil dərhal yenilənir (refresh təsdiqləyəcək)
        profileUsernameV = u
        emit()
    }

    /** D-196: söhbətlər üçün istifadəçi axtarışı (search_users). */
    suspend fun searchUsers(query: String): List<az.qoshul.app.core.backend.SupabaseReader.SearchUserResult> =
        az.qoshul.app.core.backend.SupabaseReader.searchUsers(query)

    /** D-196: söhbətlər üçün qrup axtarışı (search_groups). */
    suspend fun searchGroups(query: String): List<az.qoshul.app.core.backend.SupabaseReader.SearchGroupResult> =
        az.qoshul.app.core.backend.SupabaseReader.searchGroups(query)

    /** ROL TAB 4: "Söhbəti sil" — şəxsi söhbəti bağlayır (lokal UI state). */
    fun deleteChat(personId: String) {
        friendMessagesV.remove(personId)
        friendshipsV.remove(personId)
        // Loop 31: yeni sistemdəki söhbət də təmizlənir
        conversationsV.removeAll { it.isDm && it.otherId == personId }
        emit()
    }

    // ═════════════════ Loop 31: ÇAT V2 (sahib direktivi) ═════════════════

    /**
     * Çat V2 — söhbət siyahısını serverdən yeniləyir (chat_conversations
     * RPC; oxunmamış sayı + son mesaj serverdə hesablanır). Xəta → mövcud
     * lokal siyahı saxlanılır (səssiz).
     */
    fun refreshConversations() {
        val s = scope ?: return
        if (!az.qoshul.app.core.backend.BackendConfig.isConfigured) return
        s.launch {
            // Loop 38: ChatBackend.conversations — hostile-parse + dedup
            val list = az.qoshul.app.core.backend.ChatBackend.conversations()
            if (list.isNotEmpty()) {
                // lokalkı optimistic placeholder-lərin üzərinə server həqiqəti
                conversationsV.clear()
                conversationsV.addAll(list)
                openConversationV = openConversationV?.let { o ->
                    list.firstOrNull { it.id == o.id } ?: o
                }
                emit()
            } else if (conversationsV.isEmpty()) {
                // V0.100 (V3 Faza 2): server xətası / oflayn — keşdən
                // hidratasiya (Çat tab-ı restartdan sonra da dolu açılır;
                // şəbəkə qayıdanda növbəti refresh həqiqəti yazır)
                val cached = runCatching {
                    az.qoshul.app.core.backend.ChatBackend.cachedConversations()
                }.getOrNull()
                if (!cached.isNullOrEmpty()) {
                    conversationsV.addAll(cached)
                    emit()
                }
            }
        }
    }

    // ═══════════════ V2 (Addım 2): EKOSİSTEM AXINLARI ═══════════════

    /**
     * V2: qeydlər + Şip-Şak zolağı + icma postları + server turları —
     * hər refresh-də paralel yüklənir. Hər blok ayrıca runCatching:
     * biri xəta verəndə digərləri gəlir (qayda: boş siyahı = xəta yox).
     */
    fun refreshEcosystem() {
        val s = scope ?: return
        if (!az.qoshul.app.core.backend.BackendConfig.isConfigured) return
        s.launch {
            kotlinx.coroutines.coroutineScope {
                // V0.104.2 (0038): aktivlik „nəfəsi“ — bu yeniləmənin ÖZÜ də
                // presence yazır (onlaynlıq = son 15 dəqiqədə aktivlik)
                launch {
                    runCatching {
                        az.qoshul.app.core.backend.EcosystemBackend.touchPresence()
                    }
                }
                val notesD = async {
                    runCatching {
                        az.qoshul.app.core.backend.EcosystemBackend.notesTray()
                    }.getOrDefault(emptyList())
                }
                val snapsD = async {
                    runCatching {
                        az.qoshul.app.core.backend.EcosystemBackend.snapsTray()
                    }.getOrDefault(emptyList())
                }
                val postsD = async {
                    runCatching {
                        az.qoshul.app.core.backend.EcosystemBackend.postsFeed(20)
                    }.getOrDefault(emptyList())
                }
                val toursD = async {
                    runCatching {
                        az.qoshul.app.core.backend.EcosystemBackend.tours()
                    }.getOrDefault(emptyList())
                }
                val notes = notesD.await()
                myNoteV = notes.firstOrNull { it.userId == myUserIdV }
                snapTrayV.clear()
                snapTrayV.addAll(snapsD.await())
                communityPostsV.clear()
                communityPostsV.addAll(postsD.await())
                toursEcoV.clear()
                toursEcoV.addAll(toursD.await())
                emit()
            }
        }
    }

    /** V2: 24 saatlıq qeyd yaz/yenilə (boş = sil) + zolağı yenilə. */
    fun setNote(text: String, audience: String = "friends") {
        val v = text.trim().take(60)
        myNoteV = if (v.isBlank()) null else az.qoshul.app.core.model.UserNote(
            userId = myUserIdV, userName = profileNameV, text = v, audience = audience,
        )
        emit()
        report(SyncEvent.NoteSetIntent(text = v, audience = audience))
        scope?.launch {
            kotlinx.coroutines.delay(400)
            refreshEcosystem()
        }
    }

    /**
     * V2: Şip-Şak paylaş (media URL storage-də hazır — UI öncə yükləyir).
     * +15 Coin serverdə (günün ilki — snaps_send daxilində idempotent).
     */
    fun sendSnap(mediaUrl: String, caption: String, linkedEventId: String?,
                  linkedVenueId: String?, allowedViewerIds: List<String>) {
        if (mediaUrl.isBlank() || allowedViewerIds.isEmpty()) return
        report(
            SyncEvent.SnapSendIntent(
                mediaUrl = mediaUrl, caption = caption.trim().take(80),
                linkedEventId = linkedEventId, linkedVenueId = linkedVenueId,
                allowedViewerIds = allowedViewerIds,
            ),
        )
        scope?.launch {
            kotlinx.coroutines.delay(500)
            refreshEcosystem()
        }
    }

    /**
     * V2: 1x baxış — media yalnız ilk çağırışda qayıdır (server
     * viewed_by yazır); sonra həmişə null. UI zolağı dərhal bozaldır.
     */
    suspend fun viewSnap(snapId: String): az.qoshul.app.core.model.SnapViewResult? {
        val res = az.qoshul.app.core.backend.EcosystemBackend.viewSnap(snapId)
        if (res != null) {
            snapTrayV.replaceAll { t ->
                if (t.id == snapId) t.copy(unviewed = false) else t
            }
            emit()
        }
        return res
    }

    /** V2: icma paylaşımı yarat (mətn + maks. 4 foto + bağlı obyekt). */
    fun createPost(content: String, mediaUrls: List<String>,
                   linkedEventId: String? = null, linkedVenueId: String? = null) {
        val text = content.trim().take(2000)
        if (text.isBlank() && mediaUrls.isEmpty()) return
        report(
            SyncEvent.PostCreateIntent(
                content = text, mediaUrls = mediaUrls.take(4),
                linkedEventId = linkedEventId, linkedVenueId = linkedVenueId,
            ),
        )
        scope?.launch {
            kotlinx.coroutines.delay(500)
            refreshEcosystem()
        }
    }

    /** V2: bəyən toggle — optimistic, sonra server. */
    fun likePost(postId: String) {
        communityPostsV.replaceAll { p ->
            if (p.id == postId) p.copy(
                likedByMe = !p.likedByMe,
                likesCount = (p.likesCount + if (p.likedByMe) -1 else 1).coerceAtLeast(0),
            ) else p
        }
        emit()
        report(SyncEvent.PostLikeIntent(postId))
    }

    /** V2: cavab yaz (optimistic say + server). */
    fun replyPost(postId: String, body: String) {
        val v = body.trim().take(1000)
        if (v.isBlank()) return
        communityPostsV.replaceAll { p ->
            if (p.id == postId) p.copy(repliesCount = p.repliesCount + 1) else p
        }
        emit()
        report(SyncEvent.PostReplyIntent(postId, v))
    }

    /** V2: repost sayğacı. */
    fun repostPost(postId: String) {
        communityPostsV.replaceAll { p ->
            if (p.id == postId) p.copy(repostsCount = p.repostsCount + 1) else p
        }
        emit()
        report(SyncEvent.PostRepostIntent(postId))
    }

    /** V2: əlfəcin toggle — optimistic, sonra server. */
    fun bookmarkPost(postId: String) {
        communityPostsV.replaceAll { p ->
            if (p.id == postId) p.copy(bookmarkedByMe = !p.bookmarkedByMe) else p
        }
        emit()
        report(SyncEvent.PostBookmarkIntent(postId))
    }

    /**
     * V2 (Addım 6): icma ekskursiyası yarat — „Öz Ekskursiyanı Qur“.
     * Server: tours_create (0035) + avtomatik „Səyahət Qrup Çatı“.
     */
    fun createTourEco(
        title: String, category: String, company: String,
        description: String, routePoints: List<String>,
        durationText: String, startIso: String,
        priceAzn: Int, depositAzn: Int,
        includedServices: List<String>, maxParticipants: Int,
        busType: String, seatCount: Int,
        phone: String, whatsapp: String, startPoint: String,
        lat: Double?, lng: Double?,
    ) {
        val v = title.trim().take(120)
        if (v.isBlank() || startIso.isBlank() || maxParticipants < 2) return
        report(
            SyncEvent.TourCreateIntent(
                title = v, category = category.trim().take(40),
                company = company.trim().take(120),
                description = description.trim().take(2000),
                routePoints = routePoints.map { it.trim() }.filter { it.isNotBlank() }.take(12),
                durationText = durationText.trim().take(60),
                startIso = startIso,
                priceAzn = priceAzn.coerceAtLeast(0),
                depositAzn = depositAzn.coerceAtLeast(0),
                includedServices = includedServices.map { it.trim() }
                    .filter { it.isNotBlank() }.take(8),
                maxParticipants = maxParticipants.coerceIn(2, 100),
                busType = busType.trim().take(60),
                seatCount = seatCount.coerceAtLeast(0),
                phone = phone.trim().take(40),
                whatsapp = whatsapp.trim().take(40),
                startPoint = startPoint.trim().take(160),
                lat = lat, lng = lng,
            ),
        )
        scope?.launch {
            kotlinx.coroutines.delay(600)
            refreshEcosystem()
            refreshConversations()
        }
    }

    /** V2: server turuna qoşul → avtomatik qrup çatı (serverdə). */
    fun joinTourEco(tourId: String) {
        if (tourId.isBlank()) return
        toursEcoV.replaceAll { t ->
            if (t.id == tourId && !t.isFull) t.copy(
                joined = true, participants = t.participants + 1,
            ) else t
        }
        emit()
        report(SyncEvent.TourJoinIntent(tourId))
        scope?.launch {
            kotlinx.coroutines.delay(500)
            refreshEcosystem()
            refreshConversations()
        }
    }

    /** V2: turdan çıx. */
    fun leaveTourEco(tourId: String) {
        toursEcoV.replaceAll { t ->
            if (t.id == tourId) t.copy(
                joined = false,
                participants = (t.participants - 1).coerceAtLeast(0),
            ) else t
        }
        emit()
        report(SyncEvent.TourLeaveIntent(tourId))
        scope?.launch {
            kotlinx.coroutines.delay(400)
            refreshEcosystem()
        }
    }

    /** V2: şəhər icma çatına qoşul (onboarding tamamlananda çağırılır). */
    fun communityChatJoin(city: String) {
        if (city.isBlank()) return
        report(SyncEvent.CommunityChatJoinIntent(city))
        scope?.launch {
            kotlinx.coroutines.delay(500)
            refreshConversations()
        }
    }

    /**
     * Çat V2 — otağı açır: tarixçə kursorla yüklənir, serverdə oxundu
     * işarələnir (oxunmamış sıfırlanır), analitika qeydə alınır.
     */
    fun openConversation(c: ChatConversation) {
        openConversationV = c
        chatLoadingV = true
        chatHistoryEndV.remove(c.id)
        emit()
        Analytics.track("chat_open", props = mapOf("kind" to c.kind))
        val s = scope ?: return
        s.launch {
            // T1 (Loop 37 texniki tələb 1 — „söhbətə daxil olarkən çökmə“):
            // açılış korpusu TAM əhatəlidir — şəbəkə/oxunuş xətaları launch-ı
            // çökdürmür; loading state hər halda söndürülür (UI asılmır).
            // Loop 38: bütün RPC-lər ChatBackend-dən — uuid qapısı + total
            // try (placeholder id ilə mark_read/history çağrılmır belə).
            runCatching {
                az.qoshul.app.core.backend.ChatBackend.markRead(c.id)
                val msgs = az.qoshul.app.core.backend.ChatBackend.history(c.id)
                if (msgs.isNotEmpty()) {
                    // server DESC qaytarır → kronoloji ardıcıllıq üçün çevir
                    chatMsgsV[c.id] = msgs.asReversed().toMutableList()
                }
                val i = conversationsV.indexOfFirst { it.id == c.id }
                if (i >= 0) conversationsV[i] = conversationsV[i].copy(unread = 0)
            }
            chatLoadingV = false
            emit()
        }
    }

    /** Çat V2 — otağı qapat (geri: siyahı). */
    fun closeConversation() {
        openConversationV = null
        emit()
    }

    /** Çat V2 — köhnə mesajları yüklə (kursor səhifələmə, yuxarı scroll). */
    fun loadOlderMessages(convId: String) {
        val cur = chatMsgsV[convId] ?: return
        if (convId in chatHistoryEndV) return
        val first = cur.firstOrNull()?.id ?: return
        if (first < 0) return // optimistic ön sıra — server ID gözlənilir
        val s = scope ?: return
        s.launch {
            // T1 (Loop 37): köhnə səhifə yükləmə də eyni müdafiədədir.
            // Loop 38: ChatBackend.history — uuid qapısı (placeholder id ilə
            // RPC getmir, boş qayıdış).
            runCatching {
                val existing = cur.map { it.id }.toSet()
                val older = az.qoshul.app.core.backend.ChatBackend.history(
                    convId, before = first,
                )
                // deduplis: təkrar çağırışda eyni səhifə ikiqat prepend olmasın
                val fresh = older.filter { it.id !in existing }
                if (fresh.isEmpty()) {
                    chatHistoryEndV.add(convId)
                    return@runCatching
                }
                chatMsgsV[convId] = (fresh.asReversed() + cur).toMutableList()
                emit()
            }
        }
    }

    /**
     * Çat V2 — mesaj göndər (optimistic + chat_send RPC + keçid
     * PENDING→SENT / FAILED). Placeholder söhbət serverdə yaradılır.
     */
    fun sendChatMessage(conv: ChatConversation, text: String) {
        val t = text.trim()
        if (t.isEmpty() || t.length > 2000) return
        val kind = when {
            conv.isEvent -> "EVENT"
            conv.isGroup -> "GROUP"
            else -> "PERSONAL"
        }
        val local = ChatMsg(
            id = chatLocalId--, senderId = "me", senderName = "Sən",
            body = t, mine = true, createdAt = "", state = MsgState.PENDING,
        )
        chatMsgsV.getOrPut(conv.id) { mutableListOf() }.add(local)
        val i = conversationsV.indexOfFirst { it.id == conv.id }
        if (i >= 0) {
            conversationsV[i] = conversationsV[i].copy(
                lastMessage = t, lastMine = true, unread = 0,
            )
        }
        logActivity(ActivityCategory.CHAT, "Mesaj göndərildi", kind.lowercase(), conv.otherId)
        Analytics.track("message_sent", props = mapOf("kind" to kind.lowercase()))
        emit()
        val s = scope ?: return
        s.launch {
            // Loop 38: ChatBackend.send — uuid qapısı + total try (xəta
            // kallerə çatmır; FAILED state aşağıda qoyulur).
            val res = runCatching {
                az.qoshul.app.core.backend.ChatBackend.send(
                    kind = kind,
                    body = t,
                    eventId = conv.eventId,
                    recipientId = conv.otherId,
                    groupId = conv.groupId,
                )
            }.getOrNull() ?: az.qoshul.app.core.backend.ChatSendResult(error = "Şəbəkə xətası")
            val ok = res.ok
            val serverConv = res.conversationId
            val list = chatMsgsV[conv.id]
            if (ok && list != null) {
                val idx = list.indexOfFirst { it.id == local.id }
                if (idx >= 0) {
                    list[idx] = list[idx].copy(state = MsgState.SENT)
                }
                if (serverConv.isNotBlank() && serverConv != conv.id) {
                    // placeholder → server ID keçidi
                    chatMsgsV[serverConv] = list
                    chatMsgsV.remove(conv.id)
                    val ci = conversationsV.indexOfFirst { it.id == conv.id }
                    if (ci >= 0) {
                        conversationsV[ci] = conversationsV[ci].copy(id = serverConv)
                        openConversationV = openConversationV?.let { o ->
                            if (o.id == conv.id) o.copy(id = serverConv) else o
                        }
                    }
                }
            } else if (list != null) {
                // uğursuz → „göndərilmədi“ (itirilmir, yenidən cəhd mümkün)
                val idx = list.indexOfFirst { it.id == local.id }
                if (idx >= 0) list[idx] = list[idx].copy(state = MsgState.FAILED)
            }
            emit()
            if (ok) refreshConversations()
        }
    }

    /** Çat V2 — „mənim üçün təmizlə“ (cleared_before watermark serverdə). */
    fun clearConversation(convId: String) {
        chatMsgsV.remove(convId)
        conversationsV.removeAll { it.id == convId }
        if (openConversationV?.id == convId) openConversationV = null
        emit()
        val s = scope ?: return
        s.launch {
            runCatching {
                az.qoshul.app.core.backend.SupabaseBackend.rpcNow(
                    az.qoshul.app.core.backend.RpcCall(
                        "chat_clear_for_me",
                        kotlinx.serialization.json.buildJsonObject {
                            put("p_conversation_id", kotlinx.serialization.json.JsonPrimitive(convId))
                        },
                    ),
                )
            }
        }
    }

    /** Çat V2 — hədəfə görə söhbəti tap/aç (chatFocus keçidləri üçün). */
    fun openDmWith(personId: String, fallbackName: String = "Söhbət") {
        val conv = conversationsV.firstOrNull { it.isDm && it.otherId == personId }
            ?: ChatConversation(
                id = "dm-$personId", kind = "DM", title = fallbackName,
                otherId = personId,
            ).also { conversationsV.add(0, it) }
        openConversation(conv)
        // Loop 33 (direktiv 6.2): placeholder → REAL id (chat_open RPC)
        if (conv.id.startsWith("dm-")) resolveConversation(conv, "PERSONAL", null, null, personId)
    }

    /** Çat V2 — tədbir söhbətini aç (chatFocus.Event). */
    fun openEventChat(eventId: String, fallbackTitle: String = "Tədbir qrupu") {
        val conv = conversationsV.firstOrNull { it.isEvent && it.eventId == eventId }
            ?: ChatConversation(
                id = "ev-$eventId", kind = "EVENT",
                title = eventsV.firstOrNull { it.id == eventId }?.title ?: fallbackTitle,
                eventId = eventId,
            ).also { conversationsV.add(0, it) }
        openConversation(conv)
        // Loop 33 (direktiv 6.2): placeholder → REAL id (chat_open RPC)
        if (conv.id.startsWith("ev-")) resolveConversation(conv, "EVENT", eventId, null, null)
    }

    /** Çat V2 — qrup söhbətini aç (chatFocus.Group). */
    fun openGroupChat(groupId: String, fallbackTitle: String = "Qrup söhbəti") {
        val conv = conversationsV.firstOrNull { it.isGroup && it.groupId == groupId }
            ?: ChatConversation(
                id = "gr-$groupId", kind = "GROUP",
                title = groupsV.firstOrNull { it.id == groupId }?.name ?: fallbackTitle,
                groupId = groupId,
            ).also { conversationsV.add(0, it) }
        openConversation(conv)
        // Loop 33 (direktiv 6.2): placeholder → REAL id (chat_open RPC)
        if (conv.id.startsWith("gr-")) resolveConversation(conv, "GROUP", null, groupId, null)
    }

    // ═══════════ Loop 31: LƏĞV EDİLMİŞLƏR TARİXÇƏSİ + YENİDƏN YAZ ═══════════

    /** „Sənə uyğun insanlar“ — ləğv etdiklərinin tarixçəsi (serverdən).
     *  Loop 38: ChatBackend.passHistory — uuid/dekup/hostile qorumalı. */
    fun refreshPassedHistory() {
        val s = scope ?: return
        s.launch {
            val list = az.qoshul.app.core.backend.ChatBackend.passHistory()
            passedHistoryV.clear()
            passedHistoryV.addAll(list)
            emit()
        }
    }

    /**
     * „Yenidən yaz“ — ləğv edilmiş insana yenidən yazma.
     *
     * Loop 38 (crash fix — sahib direktivi: „yenidən yaz dedikdə proqramın
     * çökməsi problemini düzəlt“): gövdə TOTAL-TRY; server axını (0020
     * recontact_person) LIKE yazır + DM söhbətini YARADIR və REAL
     * conversation_id qaytarır — placeholder „dm-{id}“ heç bir uuid-RPC-yə
     * düşmür (Loop 31/33 çökmə siniflərinin kök səbəbi). Yeni axın:
     *   1) lokal güzgülər (swipe LIKE, tarixçə, analitika) — runCatching;
     *   2) placeholder-siz mövcud söhbət açılır (yoxdursa placeholder);
     *   3) recontact RPC → REAL id → placeholder dərhal əvəz olunur.
     */
    fun recontactPerson(personId: String, name: String = "Söhbət") {
        runCatching {
            swipesV[personId] = true
            logActivity(ActivityCategory.MATCH, "Yenidən yazıldı", "person", personId)
            Analytics.track("recontact")
        }
        emit()
        openDmWith(personId, name)
        val s = scope ?: return
        s.launch {
            runCatching {
                val r = az.qoshul.app.core.backend.ChatBackend.recontact(personId)
                if (r.ok && r.conversationId.isNotBlank()) {
                    swapConversationId("dm-$personId", r.conversationId, r.title.ifBlank { name })
                }
            }
        }
    }

    /**
     * Loop 38: placeholder → REAL server conversation_id keçidi (vahid
     * nöqtə — recontactPerson + resolveConversation yolları üçün).
     * Idempotentdir: artıq keçilibsə heç nə etmir.
     */
    private fun swapConversationId(oldId: String, newId: String, newTitle: String) {
        if (oldId == newId) return
        val i = conversationsV.indexOfFirst { it.id == oldId }
        if (i < 0) return // artıq keçilib / silinib — heç nə etmə
        val updated = conversationsV[i].copy(id = newId, title = newTitle.ifBlank { conversationsV[i].title })
        conversationsV[i] = updated
        chatMsgsV[newId] = chatMsgsV.remove(oldId) ?: mutableListOf()
        if (openConversationV?.id == oldId) {
            // real id ilə tarixçə + oxunmuş işarəsi yenidən yüklənir
            openConversation(updated)
        }
        emit()
    }

    // ═════════ Loop 33: HESAB SİLMƏ (14g) + QR + ÇAT AÇILIŞI (chat_open) ═════════

    /** Loop 33 (direktiv 5.2): Hesabı silmək — artıq YALNIZ çıxış DEYİL:
     *  delete_account RPC (0018) hesabı DONDURUR (restricted_until) +
     *  deletion_scheduled_at = now()+14g qeyd edir; uğurda lokal çıxış.
     *  14 gün ərzində hər giriş ləğv edir (aşağıda applyServerData),
     *  sonra Rust servisinin job dövrü qalıcı silir (purge_scheduled_accounts). */
    fun deleteAccount(onResult: (Boolean) -> Unit = {}) {
        val s = scope ?: return
        s.launch {
            val el = runCatching {
                az.qoshul.app.core.backend.SupabaseBackend.rpcNow(
                    az.qoshul.app.core.backend.RpcCall(
                        "delete_account",
                        kotlinx.serialization.json.buildJsonObject { },
                    ),
                )
            }.getOrNull()?.getOrNull()
            val ok = (el as? kotlinx.serialization.json.JsonObject)
                ?.get("ok")?.let { (it as? kotlinx.serialization.json.JsonPrimitive)?.content } == "true"
            if (ok) {
                signOut()
                onResult(true)
            } else {
                onResult(false)
            }
            emit()
        }
    }

    /** Loop 33 (direktiv 5.2): silinmə gözləməsini ləğv et + hesabı bərpa et
     *  (SQL idempotentdir — gözləmə yoxdursa heç nə dəyişmir). */
    private fun cancelAccountDeletionSilently() {
        val s = scope ?: return
        s.launch {
            runCatching {
                az.qoshul.app.core.backend.SupabaseBackend.rpcNow(
                    az.qoshul.app.core.backend.RpcCall(
                        "cancel_account_deletion",
                        kotlinx.serialization.json.buildJsonObject { },
                    ),
                )
            }
        }
    }

    /**
     * Loop 33 (direktiv 6.2): chat_open — REAL conversation_id al (placeholder
     * „dm-{id}“ uuid-cast xətasının kök həlli: chat_mark_read / chat_history
     * artıq real uuid ilə işləyir; tarixçə ilk açılışda düzgün gəlir).
     * RPC uğursuzsa köhnə placeholder davranışı qalır (crash YOX).
     */
    private fun resolveConversation(
        conv: ChatConversation,
        kind: String,
        eventId: String?,
        groupId: String?,
        recipientId: String?,
    ) {
        val s = scope ?: return
        s.launch {
            // Loop 38: ChatBackend.open — uuid qapısı (test/placeholder id-lər
            // RPC-yə düşmür), total try, hostile-parse. Uğurda placeholder
            // → REAL id (vahid swapConversationId nöqtəsi).
            runCatching {
                val r = az.qoshul.app.core.backend.ChatBackend.open(
                    kind = kind,
                    eventId = eventId,
                    groupId = groupId,
                    recipientId = recipientId,
                )
                if (r.ok && r.conversationId.isNotBlank()) {
                    swapConversationId(conv.id, r.conversationId, r.title)
                }
            }
        }
    }

    /** Loop 33 (direktiv 6.2): açıq söhbətin canlı sinxronu — serverdən
     *  YENİ mesaj varsa (id böyükdürsə) siyahı yenilənir; optimistic
     *  (mənfi id) sətirlər pozulmur. */
    fun refreshChatMessages(convId: String) {
        val s = scope ?: return
        s.launch {
            runCatching {
                // Loop 38: ChatBackend.history — uuid qapısı daxildə
                val msgs = az.qoshul.app.core.backend.ChatBackend.history(convId)
                val server = msgs.asReversed()
                val local = chatMsgsV[convId].orEmpty()
                val newestLocal = local.lastOrNull { it.id > 0 }?.id ?: 0
                val newestServer = server.lastOrNull { it.id > 0 }?.id ?: 0
                if (newestServer > newestLocal) {
                    chatMsgsV[convId] = server.toMutableList()
                    emit()
                }
            }
        }
    }

    /** Loop 33 (direktiv 4.2): tədbir bileti üçün imzalı QR token al. */
    fun qrIssueTicket(eventId: String, onResult: (token: String?, code: String?) -> Unit) {
        qrIssue("ticket", eventId, onResult)
    }

    /** Loop 33 (direktiv 4.2): aktiv kupon üçün imzalı QR token al. */
    fun qrIssueCoupon(couponId: String, onResult: (token: String?, code: String?) -> Unit) {
        qrIssue("coupon", couponId, onResult)
    }

    private fun qrIssue(purpose: String, ref: String, onResult: (String?, String?) -> Unit) {
        val s = scope ?: return
        s.launch {
            val el = runCatching {
                az.qoshul.app.core.backend.SupabaseBackend.rpcNow(
                    az.qoshul.app.core.backend.RpcCall(
                        "qr_issue",
                        kotlinx.serialization.json.buildJsonObject {
                            put("p_purpose", kotlinx.serialization.json.JsonPrimitive(purpose))
                            put("p_ref", kotlinx.serialization.json.JsonPrimitive(ref))
                        },
                    ),
                )
            }.getOrNull()?.getOrNull()
            val o = el as? kotlinx.serialization.json.JsonObject
            if (o?.get("ok")?.let { (it as? kotlinx.serialization.json.JsonPrimitive)?.content } == "true") {
                onResult(
                    o["token"]?.let { (it as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull },
                    o["code"]?.let { (it as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull },
                )
            } else {
                onResult(null, null)
            }
        }
    }

    /** Loop 33 (direktiv 4.2): təşkilatçı/partnyor skanı təsdiqlə (qr_verify). */
    fun qrVerify(
        token: String,
        purpose: String,
        ref: String?,
        onResult: (ok: Boolean, message: String) -> Unit,
    ) {
        val s = scope ?: return
        s.launch {
            val el = runCatching {
                az.qoshul.app.core.backend.SupabaseBackend.rpcNow(
                    az.qoshul.app.core.backend.RpcCall(
                        "qr_verify",
                        kotlinx.serialization.json.buildJsonObject {
                            put("p_token", kotlinx.serialization.json.JsonPrimitive(token.trim()))
                            put("p_purpose", kotlinx.serialization.json.JsonPrimitive(purpose))
                            put("p_ref", ref?.let { kotlinx.serialization.json.JsonPrimitive(it) }
                                ?: kotlinx.serialization.json.JsonNull)
                        },
                    ),
                )
            }.getOrNull()?.getOrNull()
            val o = el as? kotlinx.serialization.json.JsonObject
            if (o != null && o["ok"]?.let { (it as? kotlinx.serialization.json.JsonPrimitive)?.content } == "true") {
                val action = o["action"]?.let { (it as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull } ?: ""
                val name = o["profile_name"]?.let { (it as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull } ?: ""
                val extra = o["event_title"]?.let { (it as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull }
                    ?: o["coupon_label"]?.let { (it as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull } ?: ""
                onResult(
                    true,
                    if (action == "checkin") "$name — check-in təsdiqləndi ($extra)"
                    else "$name — endirim tətbiq olundu ($extra)",
                )
            } else {
                onResult(
                    false,
                    o?.get("error")?.let { (it as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull }
                        ?: "Kod təsdiqlənə bilmədi",
                )
            }
        }
    }

    // ═══════════════ Loop 31: UNIVERSAL TARİXÇƏ ═══════════════

    /** Funksiya hadisələrini tarixçəyə yaz (lokal nümayiş + server növbə). */
    fun logActivity(
        category: ActivityCategory,
        action: String,
        entityType: String = "",
        entityId: String = "",
    ) {
        val e = ActivityEntry(
            id = activitySeqV--, category = category, action = action,
            entityType = entityType, entityId = entityId, createdAt = "",
        )
        activityV.add(0, e)
        if (activityV.size > 300) activityV.removeAt(activityV.size - 1)
        pendingActivityV.add(e)
        if (pendingActivityV.size >= 15) flushActivity()
        emit()
    }

    /** Növbədəki tarixçə qeydlərini serverə bir batch ilə yazır. */
    private fun flushActivity() {
        val s = scope ?: return
        val batch = pendingActivityV.toList()
        pendingActivityV.clear()
        if (batch.isEmpty()) return
        s.launch {
            runCatching {
                val events = kotlinx.serialization.json.buildJsonArray {
                    for (e in batch) {
                        add(
                            kotlinx.serialization.json.buildJsonObject {
                                put("category", kotlinx.serialization.json.JsonPrimitive(e.category.name))
                                put("action", kotlinx.serialization.json.JsonPrimitive(e.action))
                                put("entityType", kotlinx.serialization.json.JsonPrimitive(e.entityType))
                                put("entityId", kotlinx.serialization.json.JsonPrimitive(e.entityId))
                                put("meta", kotlinx.serialization.json.buildJsonObject { })
                            },
                        )
                    }
                }
                az.qoshul.app.core.backend.SupabaseBackend.rpcNow(
                    az.qoshul.app.core.backend.RpcCall(
                        "record_activities",
                        kotlinx.serialization.json.buildJsonObject {
                            put("p_events", events)
                        },
                    ),
                )
            }
        }
    }

    /**
     * Tarixçə ekranı üçün serverdən səhifələnmiş qeydlər (kateqoriya
     * filtri ilə). Boş gələrsə lokal nümayiş qalır.
     */
    fun loadActivity(category: String = "") {
        val s = scope ?: return
        s.launch {
            val list = az.qoshul.app.core.backend.SupabaseReader.readActivity(
                limit = 100, before = null, category = category,
            )
            if (list.isNotEmpty()) {
                activityV.clear()
                activityV.addAll(list)
                emit()
            }
        }
    }

    /** Mərkəzi qeyd — report() kanalından (SyncEvent → tarixçə). */
    private fun logActivityFrom(e: SyncEvent) {
        when (e) {
            is SyncEvent.SwipeIntent -> logActivity(
                ActivityCategory.MATCH,
                if (e.interested) "Maraq bildirildi" else "Ləğv edildi (keçildi)",
                "person", e.targetId,
            )
            is SyncEvent.MessageIntent -> {} // çatda öz qeydi var (sendChatMessage)
            is SyncEvent.JoinEventIntent ->
                logActivity(ActivityCategory.EVENT, "Tədbirə qoşuldu", "event", e.eventId)
            is SyncEvent.LeaveEventIntent ->
                logActivity(ActivityCategory.EVENT, "Tədbirdən çıxıldı", "event", e.eventId)
            is SyncEvent.SaveEventIntent ->
                logActivity(ActivityCategory.EVENT, "Tədbir saxlanıldı", "event", e.eventId)
            is SyncEvent.CreateEventIntent ->
                logActivity(ActivityCategory.EVENT, "Tədbir yaradıldı", "event", e.title)
            is SyncEvent.CheckInIntent ->
                logActivity(ActivityCategory.EVENT, "Yerində yoxlanış (check-in)", "event", e.eventId)
            is SyncEvent.BuyCouponIntent ->
                logActivity(ActivityCategory.COUPON, "Kupon alındı", "offer", e.offerId)
            is SyncEvent.SpendIntent ->
                logActivity(ActivityCategory.COIN, "Coin xərcləndi", "venue", e.venueId)
            is SyncEvent.CreateReservationIntent ->
                logActivity(ActivityCategory.RESERVATION, "Rezerv yaradıldı", "venue", e.venueId)
            is SyncEvent.CancelReservationIntent ->
                logActivity(ActivityCategory.RESERVATION, "Rezerv ləğv edildi", "resv", e.reservationId)
            is SyncEvent.UseReservationIntent ->
                logActivity(ActivityCategory.RESERVATION, "Rezerv istifadə olundu", "resv", e.qrCode)
            is SyncEvent.RequestFriendIntent ->
                logActivity(ActivityCategory.MATCH, "Dostluq sorğusu göndərildi", "person", e.personId)
            is SyncEvent.RespondFriendIntent ->
                logActivity(ActivityCategory.MATCH, "Dostluq sorğusuna cavab verildi", "person", e.requesterId)
            is SyncEvent.CreateGroupIntent ->
                logActivity(ActivityCategory.CHAT, "Qrup yaradıldı", "group", e.name)
            is SyncEvent.JoinGroupIntent ->
                logActivity(ActivityCategory.CHAT, "Qrupa qoşulundu", "group", e.groupUsername)
            is SyncEvent.LeaveGroupIntent ->
                logActivity(ActivityCategory.CHAT, "Qrupdan çıxıldı", "group", e.groupId)
            is SyncEvent.ReportIntent ->
                logActivity(ActivityCategory.MODERATION, "Şikayət göndərildi", e.targetType, e.targetId)
            is SyncEvent.BlockIntent ->
                logActivity(ActivityCategory.MODERATION, if (e.blocked) "Blok edildi" else "Blok açıldı", "person", e.targetId)
            is SyncEvent.DailyLoginIntent ->
                logActivity(ActivityCategory.AUTH, "Giriş edildi (gündəlik)", "session", "")
            else -> {} // XP/metadata güzgüləri — tarixçədə şum olur, skip
        }
    }

    // ═══════════════ Loop 31: REFERAL LİNKLƏRİ (COİN SİSTEMİ) ═══════════════

    /** Yeni dəvət linki yarat — nəticə callback-də (kod + tam URL). */
    fun createReferralLink(onResult: (ok: Boolean, code: String) -> Unit) {
        logActivity(ActivityCategory.REFERRAL, "Dəvət linki yaradıldı")
        Analytics.track("referral_link_create")
        emit()
        val s = scope ?: return
        s.launch {
            val res = runCatching {
                az.qoshul.app.core.backend.SupabaseBackend.rpcNow(
                    az.qoshul.app.core.backend.RpcCall(
                        "create_referral_link",
                        kotlinx.serialization.json.buildJsonObject { },
                    ),
                )
            }.getOrNull()
            val row = (res?.getOrNull() as? kotlinx.serialization.json.JsonArray)
                ?.firstOrNull() as? kotlinx.serialization.json.JsonObject
            val ok = row?.get("ok")?.jsonPrimitive?.content == "true"
            val code = row?.get("code")?.jsonPrimitive?.content ?: ""
            if (ok) refreshReferralLinks()
            onResult(ok, code)
        }
    }

    /** Dəvət linklərim + iddiaların tarixçəsi (my_referral_links RPC). */
    fun refreshReferralLinks() {
        val s = scope ?: return
        s.launch {
            val list = az.qoshul.app.core.backend.SupabaseReader.readReferralLinks()
            referralLinksV.clear()
            referralLinksV.addAll(list)
            emit()
        }
    }

    /**
     * Dəvət linkinə girişi təsdiqlə — yalnız ONDA 100 Coin:
     * dəvətli onboarding-i bitirəndə serverdə inviter +100 yazır.
     * (claim_referral girişdə avtomatik çağırılır — deep-link axını.)
     */
    private fun confirmReferralIfNeeded() {
        val s = scope ?: return
        s.launch {
            runCatching {
                az.qoshul.app.core.backend.SupabaseBackend.rpcNow(
                    az.qoshul.app.core.backend.RpcCall(
                        "confirm_referral",
                        kotlinx.serialization.json.buildJsonObject { },
                    ),
                )
            }
        }
    }

    /** Deep-link girişində dəvət kodunu tələb et (girişdən sonra). */
    fun claimReferralCode(code: String) {
        val s = scope ?: return
        s.launch {
            runCatching {
                az.qoshul.app.core.backend.SupabaseBackend.rpcNow(
                    az.qoshul.app.core.backend.RpcCall(
                        "claim_referral",
                        kotlinx.serialization.json.buildJsonObject {
                            put("p_code", kotlinx.serialization.json.JsonPrimitive(code.trim().uppercase()))
                        },
                    ),
                )
            }
            logActivity(ActivityCategory.REFERRAL, "Dəvət linkindən giriş", "code", code)
            Analytics.track("referral_claim")
        }
    }

    // ═════════════════════ Loop 31: REKLAMLAR ═════════════════════

    /** Reklam günlük sayğacını gün dəyişəndə sıfırlayır. */
    private fun adsEnsureDay() {
        val today = java.time.LocalDate.now().toString()
        if (adsDayV != today) {
            adsDayV = today
            adsFeedShownV = 0
            adsRewardedV = 0
        }
    }

    /** Feed-də bu item indeksində reklam kartı göstərilsinmi (limitlə). */
    fun shouldShowFeedAd(itemIndex: Int): Boolean {
        adsEnsureDay()
        return AdsGate.feedSlot(itemIndex) &&
            AdsGate.underDailyCap(adsFeedShownV, AdsConfig.FEED_DAILY_CAP)
    }

    /** Feed reklam kartı göstərildi — limit sayğacı + analitika. */
    fun recordFeedAdShown() {
        adsEnsureDay()
        adsFeedShownV++
        logActivity(ActivityCategory.ADS, "Feed reklamı göstərildi")
        emit()
    }

    /** Ev reklamı məzmunu — aktiv təkliflərdən + gələcək tədbirlərdən. */
    fun houseAds(): List<AdItem> {
        val offerAds = offersV.map { o ->
            AdItem(
                id = "offer-" + o.id, title = o.label.ifBlank { "Partnyor endirimi" },
                subtitle = o.venueName.ifBlank { "Qoşul partnyoru" },
                targetId = o.venueId, isVenue = true,
            )
        }
        val eventAds = eventsV
            .filter { it.epochDay >= java.time.LocalDate.now().toEpochDay() }
            .take(10)
            .map { ev ->
                AdItem(
                    id = "event-" + ev.id, title = ev.title,
                    subtitle = "Yaxınlaşan tədbir — qoşul",
                    targetId = ev.id, isVenue = false,
                )
            }
        return offerAds + eventAds
    }

    /**
     * Mükafatlı reklam — bax → +REWARDED_XP Coin (gündə REWARDED_DAILY_CAP).
     * Google Ads gələndə məzmun provayderdən gələcək; İNDİ ev reklamı.
     */
    fun watchRewardedAd(onResult: (ok: Boolean, error: String) -> Unit) {
        adsEnsureDay()
        if (!AdsGate.underDailyCap(adsRewardedV, AdsConfig.REWARDED_DAILY_CAP)) {
            onResult(false, "Bugünlük reklam limiti bitib — sabah yenidən")
            return
        }
        adsRewardedV++
        val today = java.time.LocalDate.now().toString()
        val awarded = award("ad-reward-$today-${adsRewardedV}", AdsConfig.REWARDED_XP)
        if (awarded) {
            logActivity(ActivityCategory.ADS, "Mükafatlı reklama baxıldı (+${AdsConfig.REWARDED_XP} Coin)")
            Analytics.adReward(AdPlacement.REWARDED.name, AdsConfig.REWARDED_XP)
        }
        emit()
        onResult(awarded, if (awarded) "" else "Bugün artıq mükafatı qazanılmışdır")
    }

    /** Test köməkçisi: ləngimiş cavabların gözlənilməməsi üçün (keçidlilik). */
    fun deliverPendingReplies() {
        replyJobs.forEach { it.cancel() }
        replyJobs.clear()
    }

    // — insanlar —
    /**
     * D-176: dostluq sorğusu SERVERƏ gedir (request_friend). Optimistic
     * „sent“ statusu — RPC xətasında reportFailure rollback edir və
     * refreshFromServer server həqiqətini qaytarır.
     */
    fun requestFriend(personId: String) {
        friendshipsV[personId] = "sent"
        // 0014 (Loop 27): ilk dostluq sorğusu +20 — server request_friend
        // RPC-də eyni açarla verir; award() idempotent optimistic güzgüdür.
        award("first-friend", XpRules.FIRST_FRIEND_XP)
        emit()
        report(SyncEvent.RequestFriendIntent(personId))
    }

    /**
     * D-176: gələn sorğuya cavab SERVERƏ gedir (respond_friend).
     * [accept]=true → „accepted“, əks halda sorğu silinir.
     */
    fun acceptFriend(personId: String, accept: Boolean = true) {
        if (accept) {
            friendshipsV[personId] = "accepted"
        } else {
            friendshipsV.remove(personId)
        }
        emit()
        report(SyncEvent.RespondFriendIntent(personId, accept))
    }

    /**
     * 0014 (Loop 27): dostu sil (remove_friend RPC). Hər iki istiqamətdə
     * ləğv olunur — istər mən sorğu göndərmişəm, istərsə mənə gəlib.
     * Optimistic silmə — RPC xətasında refreshFromServer bərpa edir.
     */
    fun removeFriend(personId: String) {
        friendshipsV.remove(personId)
        emit()
        report(SyncEvent.RemoveFriendIntent(personId))
    }

    val acceptedFriends: List<Person>
        get() = dataSource.people.filter { p ->
            friendshipsV[p.id] == "accepted" && !blockedV.contains(p.id) &&
                !restrictedUsersV.contains(p.id)
        }

    // ═════════════════════════ Assistant (server axını, D-175) ═════════════════════════

    /**
     * D-175 (ikinci dalğa): „Qoşa“ köməkçisi — cavab SERVERDƏN gəlir.
     * D-187 (sahib direktivi: „sistemdə Gemini API məntiqi əlavə et“):
     * BİRİNCİL yol M4 `/ai/chat` Gemini PROKSİDİR (açar ai_api_keys
     * cədvəlində — klientə heç vaxt düşmür; Gemini API açarı M4-dən
     * istifadə olunur). M4 cavab verməsə (endpoint yoxdur / xəta),
     * KÖHNE assistant_reply RPC-yə qayıdış (fallback) — funksionallıq
     * heç vaxt tam sönük qalmır.
     *
     * Axın: sual → optimistic „Sən“ mesajı + busy → M4 POST /ai/chat
     * (Bearer = Supabase ANON; M4 JWT-ni doğrulayır) → cavab gələndə
     * mesaj əlavə olunur. Xətada: fallback RPC → o da alınmadısa xəta kartı.
     */
    /**
     * 0047: Qoşa söhbətini DB yaddaşından bərpa edir („databasedə memory
     * kimi qeyd etmir“ fix). Yalnız boş ekranda gəlir (istifadəçinin cari
     * yazdıqlarını silmir); m4 hər sual+cavabı ai_chat_messages-a yazır.
     */
    fun loadAssistantHistory() {
        if (assistantMsgsV.isNotEmpty()) return
        val s = scope ?: return
        if (!az.qoshul.app.core.backend.BackendConfig.isConfigured) return
        val client = az.qoshul.app.core.backend.SupabaseBackend.client ?: return
        val meId = myUserIdV ?: return
        s.launch {
            try {
                val rows: List<kotlinx.serialization.json.JsonObject> =
                    client.postgrest.from("ai_chat_messages")
                        .select(Columns.raw("role,content")) {
                            filter { eq("profile_id", meId) }
                            order("created_at", Order.ASCENDING)
                            limit(50)
                        }.decodeAs()
                val msgs = rows.mapNotNull { o ->
                    val role = (o["role"] as? kotlinx.serialization.json.JsonPrimitive)?.content ?: return@mapNotNull null
                    val content = (o["content"] as? kotlinx.serialization.json.JsonPrimitive)?.content ?: return@mapNotNull null
                    if (content.isBlank()) null
                    else ChatMessage(
                        if (role == "user") "Sən" else "Qoşa",
                        content,
                        mine = role == "user",
                    )
                }
                if (assistantMsgsV.isEmpty() && msgs.isNotEmpty()) {
                    assistantMsgsV.addAll(msgs)
                    emit()
                }
            } catch (t: Throwable) {
                // bərpa mümkün olmadı — mövcud axına təsir YOX
                az.qoshul.app.core.safety.Safety.onCaught?.invoke("assistant-history", t)
            }
        }
    }

    fun sendAssistant(text: String) {
        if (text.isBlank() || assistantBusyV) return
        assistantMsgsV.add(ChatMessage("Sən", text.trim(), mine = true))
        assistantBusyV = true
        assistantErrorV = ""
        emit()

        val s = scope
        if (s == null ||
            !az.qoshul.app.core.backend.BackendConfig.isConfigured ||
            az.qoshul.app.core.backend.SupabaseBackend.client == null
        ) {
            // Server yoxdur — köməkçi xəta kartı (uydurma cavab YOX)
            assistantBusyV = false
            assistantErrorV = "Köməkçi serverə qoşula bilmədi — internet bağlantını yoxla"
            emit()
            return
        }
        assistantJob?.cancel()
        assistantJob = s.launch {
            // 1) Gemini (M4 /ai/chat) — D-187 + 0047: SESSİYA KONTEKSTİ
            //    (son 12 mesaj sorğuyla gedir — „eyni sesionda xatırlamır“ fix)
            val history = assistantMsgsV.takeLast(12).map {
                az.qoshul.app.core.backend.GeminiClient.Turn(
                    role = if (it.mine) "user" else "model",
                    content = it.body,
                )
            }
            var reply = try {
                az.qoshul.app.core.backend.GeminiClient.chat(text.trim(), history)
            } catch (t: Throwable) {
                az.qoshul.app.core.safety.Safety.onCaught?.invoke("assistant-gemini", t)
                ""
            }
            // 2) Fallback: köhnə server RPC (assistant_reply)
            if (reply.isBlank()) {
                reply = try {
                    val call = az.qoshul.app.core.backend.SupabaseSync.mapEvent(
                        SyncEvent.AssistantIntent(text.trim()),
                    )
                    if (call == null) "" else {
                        val r = az.qoshul.app.core.backend.SupabaseBackend.rpcNow(call).getOrNull()
                        // assistant_reply → "cavab mətni" (skalar string)
                        (r as? kotlinx.serialization.json.JsonPrimitive)?.content ?: ""
                    }
                } catch (t: Throwable) {
                    az.qoshul.app.core.safety.Safety.onCaught?.invoke("assistant-rpc", t)
                    ""
                }
            }
            if (reply.isBlank()) {
                assistantErrorV = "Cavab alınmadı — bir azdan yenidən yaz"
                az.qoshul.app.core.safety.Safety.onCaught?.invoke(
                    "assistant",
                    IllegalStateException("Gemini və fallback RPC boş cavab"),
                )
            } else {
                assistantMsgsV.add(ChatMessage("Qoşa", reply))
            }
            assistantBusyV = false
            emit()
        }
    }

    /**
     * „AI ilə seç“ (Sənin üçün) — D-179 (ikinci dalğa): skor SERVERDƏN
     * gəlir (recommend_events → aiScoresV; applyServerData yazır).
     * RPC yoxdursa / xəta verərsə aiScoresV=null → BOŞ siyahı qayıdır →
     * „AI seçimi“ zolağı GİZLƏDİLİR (klient tərəfli 2-bit skor SİLİNDİ).
     * Səbəb izahları server skoruna görə: 2 = maraq uyğunluğu, 1 = yer az.
     */
    fun aiRecommendations(): List<Pair<QoshulEvent, String>> {
        val scores = aiScoresV ?: return emptyList()
        return cityEvents
            .mapNotNull { e -> scores[e.id]?.let { e to it } }
            .sortedByDescending { it.second }
            .take(3)
            .map { (e, score) ->
                e to when {
                    score >= 2 -> "Profilindəki maraqlarına uyğundur."
                    score == 1 -> "Yerlər az qalıb — tez qoşul."
                    else -> "Yeni başlayanlar üçün uyğun səviyyə."
                }
            }
    }

    /** Şəkil/qrup köməkçiləri UI üçün (D-050: mənbəyə yönəldilmiş). */
    fun statusLabel(id: String): String = dataSource.statusLabel(id)

    /** Bütün məkanlar (server rejimində serverdən gələn siyahı). */
    val partners: List<Partner> get() = dataSource.partners + listOfNotNull(adminPartnerOrNull())

    /** Məkan ID ilə (server rejimində server siyahısından). */
    fun venueById(id: String): Partner? = dataSource.partners.firstOrNull { it.id == id }

    /** Məkan rəyləri (D-178: readVenueReviews-dən — yalnız APPROVED). */
    fun venueReviews(venueId: String) = dataSource.venueReviewsSeed[venueId] ?: emptyList()

    /** D-178: bu məkana rəy yazıbmı? (serverdən — dialoq birdəfəlik). */
    fun venueReviewedByMe(venueId: String): Boolean = myVenueReviewsV[venueId] == true

    /** D-178: serverdən oxunan öz rəy statusları (applyServerData yazır). */
    private val myVenueReviewsV = mutableMapOf<String, Boolean>()

    /**
     * D-178: məkan rəyi SERVERƏ yazılır (add_venue_review — PENDING,
     * moderasiyadan sonra hamıya görünür). Klient tərəfdə rəy siyahısına
     * DƏRHAL ƏLAVƏ OLUNMUR (moderasiya gecikməsi var — yalnız APPROVED
     * rəylər oxunur); „yazıldı“状态 yalnız myVenueReviewsV ilə görünür.
     */
    fun addVenueReview(venueId: String, stars: Int, body: String): Boolean {
        if (stars !in 1..5) return false
        if (myVenueReviewsV[venueId] == true) return false
        myVenueReviewsV[venueId] = true
        emit()
        report(SyncEvent.AddVenueReviewIntent(venueId, stars, body.trim()))
        return true
    }

    /** Məkan rezerv slotları. */
    fun venueSlots(venueId: String) = dataSource.venueSlotTimes[venueId] ?: emptyList()
}

/** UI-nin oxuduğu immutabl snapshot. */
data class AppUiState(
    val version: Long,
    // auth/onboarding
    val signedIn: Boolean,
    val onboarded: Boolean,
    /** C (D-170): profil serverdən oxunub? false → loading ekranı. */
    val profileLoaded: Boolean = false,
    /** C (D-170): son sync xətası (boş = xəta yoxdur). */
    val syncError: String = "",
    val profileName: String,
    val firstName: String,
    val lastName: String,
    /** D-196: username (ad.soyad; boş = avto-generasiya gözlənilir). */
    val username: String = "",
    /** D-112: profil şəkli açarı (imagePaint). */
    val avatar: String,
    /** D-187: cover (uzun şəkil) açarı — profil başlığı / kəşf kartı üzü. */
    val coverImageKey: String = "",
    /** 0014 (Loop 27): boy (sm) — Information bloku; null = doldurulmayıb. */
    val heightCm: Int? = null,
    /** 0014 (Loop 27): çəki (kq) — Information bloku; null = doldurulmayıb. */
    val weightKg: Int? = null,
    val city: String,
    val status: String,
    val university: String,
    val workField: String,
    val languages: List<String>,
    val interests: List<String>,
    val goals: List<String>,
    val personality: PersonalityResult?,
    val availability: List<String>,
    val groupSize: String,
    val budget: String,
    val birthDate: LocalDate?,
    val gender: String,
    val bio: String,
    /** V2 (Addım 1): Məqsəd Nişanı (profil şəklinin üstündəki etiket). */
    val intentBadge: String = "",
    /** V2 (Addım 1): sosial şəbəkə linkləri (Boy/Çəki vitrin əvəzi). */
    val socialLinks: az.qoshul.app.core.model.SocialLinks = az.qoshul.app.core.model.SocialLinks(),
    val photoCount: Int,
    val phoneVerified: Boolean,
    val profileCompleted: Boolean,
    // məxfilik
    val mapVisibility: MapVisibility,
    val showDistance: Boolean,
    // dizayn (D-119) + §9.5 UI dili
    val designColor: DesignColor,
    val designMode: DesignMode,
    val uiLang: String = "az",
    // XP 1
    val xp: Int,
    /** D-155 TaskCenter: verilmiş XP açarları (prefiks uyğunluğu ilə yoxlanır). */
    val awardedKeys: Set<String> = emptySet(),
    val earnedBadges: Set<String>,
    val loginStreak: Int,
    // XP 2
    val venueXp: Map<String, VenueXpAccount>,
    val discountXpTotal: Int,
    val xpCard: XpCardCode?,
    val xpCardVenueId: String?,
    // tədbirlər
    val events: List<QoshulEvent>,
    val joined: Set<String>,
    val pending: Set<String>,
    val saved: Set<String>,
    val checkedIn: Set<String>,
    // insanlar
    val friendships: Map<String, String>,
    val swipes: Map<String, Boolean>,
    val matches: Set<String>,
    // rezervlər
    val reservations: List<Reservation>,
    val noShowCount: Int,
    val restrictedUntil: LocalDateTime?,
    // kuponlar
    val offers: List<CouponOffer>,
    val coupons: List<UserCoupon>,
    // bildirişlər
    val notifications: List<AppNotification>,
    // moderasiya
    val blocked: Set<String>,
    val restrictedUsers: Set<String>,
    // söhbətlər
    val eventMessages: Map<String, List<ChatMessage>>,
    val friendMessages: Map<String, List<ChatMessage>>,
    /** D-195: mənim qruplarım (eventlərdən ayrı). */
    val groups: List<az.qoshul.app.core.backend.SupabaseReader.GroupInfo> = emptyList(),
    /** D-195: qrup söhbətləri — groupId → mesajlar. */
    val groupMessages: Map<String, List<ChatMessage>> = emptyMap(),
    // Loop 31 (sahib direktivi): çat V2 — söhbət siyahısı + açıq otaq.
    val conversations: List<ChatConversation> = emptyList(),
    val openConversation: ChatConversation? = null,
    val chatMessages: Map<String, List<ChatMsg>> = emptyMap(),
    val chatLoading: Boolean = false,
    /** Loop 31: universal tarixçə (bütün funksiyalar). */
    val activity: List<ActivityEntry> = emptyList(),
    /** Loop 31: referal linkləri + iddialar tarixçəsi. */
    val referralLinks: List<ReferralLink> = emptyList(),
    /** Loop 31: ləğv edilmiş insanlar („Sənə uyğun insanlar“ tarixçəsi). */
    val passedHistory: List<PassedPerson> = emptyList(),
    /** Loop 31: bugün qalan mükafatlı reklam sayı. */
    val adsRewardedLeft: Int = 0,
    // assistant
    val assistantMsgs: List<ChatMessage>,
    val assistantBusy: Boolean,
    /** D-175: son köməkçi xətası (boş = xəta yoxdur; UI xəta kartı göstərir). */
    val assistantError: String = "",
    /** D-179: AI tövsiyə RPC mövcuddurmu? false → „AI seçimi“ zolağı gizlədilir. */
    val aiRecommendationsAvailable: Boolean = false,
    // bitmiş aktivitelər
    val finishedActivities: Set<String>,
    // Loop 29 (sahib direktivi): admin panel — müraciət, zonalar, kənar
    // rezervasiyalar, təkliflər + müstəqil admin PIN qapısı
    val adminApplication: AdminApplication? = null,
    val adminZones: List<AdminZone> = emptyList(),
    val adminReservations: List<AdminReservation> = emptyList(),
    val adminOffers: List<AdminOffer> = emptyList(),
    val adminPin: String = "",
    val adminUnlocked: Boolean = false,
    // Loop 30 (sahib direktivi): tur sistemi + gözləmə + moderasiya
    val tourOperator: TourOperator? = null,
    val tours: List<Tour> = emptyList(),
    val tourPin: String = "",
    val tourUnlocked: Boolean = false,
    val waitlists: Map<String, List<String>> = emptyMap(),
    val reports: Map<String, String> = emptyMap(),
    /** Loop 30: mənim qoşulduğum turların ID-ləri. */
    val myTours: Set<String> = emptySet(),
    // ═══ V2 (Addım 2): ekosistem — qeydlər, snaps, posts, turlar ═══
    /** Mənim aktiv 24 saatlıq qeydim (null = yoxdur). */
    val myNote: az.qoshul.app.core.model.UserNote? = null,
    /** Şip-Şak zolağı — baxılmamışlar əvvəl (server sırası). */
    val snapTray: List<az.qoshul.app.core.model.SnapTrayItem> = emptyList(),
    /** İcma paylaşım lenti („Paylaşımlar“ tabı). */
    val communityPosts: List<az.qoshul.app.core.model.CommunityPost> = emptyList(),
    /** Server turları — canlı tutum + iştirakçı avatarları ilə. */
    val toursEco: List<az.qoshul.app.core.model.TourEco> = emptyList(),
    /** V2 (Addım 7): öz profil ID-m (postsByAuthor/repliesByAuthor üçün). */
    val myUserId: String = "",
    /** Loop 37 (direktiv 4.3): məkan/tur şirkəti status paylaşımları. */
    val businessStatusPosts: List<az.qoshul.app.core.model.BusinessStatusPost> = emptyList(),
) {
    val rankIndex: Int get() = XpRules.rankIndexForXp(xp)
    val rank: String get() = XpRules.rankForXp(xp)
    val badgeList: List<BadgeDef> get() = badgeDefs

    /** U2.4 (UI-11): oxunmamış sayı STATE-dən törəmədir — badge reaktiv yenilənir
     *  (əvvəl: AppShell engine.unreadCount getter-indən oxuyurdu — state dəyişsə
     *  də recompose tetikleyə bilmirdi). */
    val unreadCount: Int get() = notifications.count { !it.read }
}
