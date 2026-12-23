package az.qoshul.app.core.model

/**
 * Domen modelləri — Flutter `core/models/models.dart` portu (D-036).
 * Yoxlanış: docs/audit-flutter-v0.7.0.md bölmə 4.
 *
 * A6 düzəlişi (audit): tədbirə `epochDay` əlavə olundu — real tarix sıralaması/
 * filtri üçün; `date` göstəri etiketi olaraq qalır (birebir görünüş).
 */

// ═════════════════════════ Tədbir ═════════════════════════

data class QoshulEvent(
    val id: String,
    val title: String,
    val category: String,
    val image: String,          // res açarı ("coffee" və s. — ImageKey bax)
    /** D-202: istifadəçi tədbir şəkli (storage URL; boş = paket ikonu). */
    val imageUrl: String = "",
    val city: String,
    val location: String,
    val lat: Double,
    val lng: Double,
    val distance: Double,
    val time: String,
    val date: String,           // göstəri etiketi: 'Şənbə', 'Bu gün', 'Noy 8'...
    val epochDay: Int,          // A6: real tarix (1970-01-01-dən gün sayı); keçmiş = Int.MIN_VALUE
    val past: Boolean,
    val capacity: Int,
    val participants: Int,
    val host: String,
    val description: String,
    val price: Int? = null,
    val ageLimit: String? = null,
    val language: String? = null,
    val level: String? = null,
    val format: String = "Oflayn",
    val approval: Boolean = false,
    val recurring: String = "Bir dəfəlik",
    val tags: List<String> = emptyList(),
    /** D-026 (L.3): bitirmə axını üçün partnyor obyekt id-si. */
    val venueId: String? = null,
    // ══ Loop 30 (sahib direktivi 2026-12-03): VAHİD EVENT MÜHƏRRİKİ ══
    /** Direktiv 1.1a: eventin mənbəyi — istifadəçi / partnyor / tur. */
    val source: EventSource = EventSource.USER,
    /** Direktiv 1.2: tur mərhələsi kimi yaradılıbsa bağlı turun ID-si. */
    val tourId: String? = null,
    /** Direktiv 1.1b: qısa qaydalar (iştirak şərtləri mətni). */
    val rules: String = "",
    /** Direktiv 4.2: moderasiya status etiketi (təsdiqlənib/gözləmədə/ləğv). */
    var modStatus: EventModStatus = EventModStatus.APPROVED,
    /** V2 (Addım 5): media karusel fotoları (storage URL; maks. 6). */
    val mediaUrls: List<String> = emptyList(),
    /** V2 (Addım 5): karusel üçün qısa video URL; boş = video yoxdur. */
    val videoUrl: String = "",
    /** V2 (Addım 5): müddət (dəqiqə) — 3-lü info kartının „Müddət“ hüceyrəsi. */
    val durationMinutes: Int = 60,
    /** V2 (Addım 5): kart avatar stack — ilk 3 qoşulan (0037). */
    val participantAvatars: List<TourParticipantAvatar> = emptyList(),
) {
    /** V2: insan-oxunan müddət etiketi („2 saat“, „45 dəqiqə“). */
    val durationLabel: String
        get() = when {
            durationMinutes >= 60 && durationMinutes % 60 == 0 -> "${durationMinutes / 60} saat"
            durationMinutes >= 60 -> "${durationMinutes / 60}s ${durationMinutes % 60}dk"
            else -> "$durationMinutes dəqiqə"
        }
    val spotsLeft: Int get() = (capacity - participants).coerceAtLeast(0)
    val isFull: Boolean get() = participants >= capacity

    /** D-026: host dəyişimi üçün nüsxə (onboarding-də demo tədbir götürülür). */
    fun copyWithHost(host: String) = copy(host = host)
}

// Loop 34: ImageKey → shared/commonMain (SharedDomain.kt)

// ═════════════════════════ İnsan ═════════════════════════

/**
 * V2 (Addım 1): Məqsəd Nişanı kataloqu — profil şəklinin üstündəki
 * niyyət etiketi. Yalnız bu 3 dəyər qəbul olunur (0034 CHECK ilə eyni).
 */
val intentBadgeOptions = listOf(
    "Dostluq üçün buradayam",
    "Tədbir axtarıram",
    "Səyahət yoldaşı axtarıram",
)

/**
 * V2 (Addım 1): sosial şəbəkə linkləri — profil vitrinində Boy/Çəki
 * əvəzinə göstərilən kliklənə bilən linklər (0034 profiles.social_links).
 */
data class SocialLinks(
    val instagram: String = "",
    val tiktok: String = "",
    val telegram: String = "",
) {
    val isEmpty: Boolean get() = instagram.isBlank() && tiktok.isBlank() && telegram.isBlank()
}

data class Person(
    val id: String,
    val firstName: String,
    val lastName: String,
    /** 0007: username (ad.soyad əvəzinə birinci dərəcəli identifikator). */
    val username: String = "",
    val image: String,
    val city: String,
    val status: String,          // student / working / ...
    val org: String,
    val interest: String,
    val match: Int,              // 0-100
    val reason: String,
    val age: Int = 24,
    val distanceKm: Double = 1.5,
    val rolInterests: List<String> = emptyList(),
    /** A7 düzəlişi (audit): xəritə pini üçün sabit koordinat (saxta törəmə əvəzinə). */
    val mapLat: Double = 40.37,
    val mapLng: Double = 49.83,
    /** V0.104.2: onlaynlıq (dəqiqə) — 0038 profile_cards.last_seen_min;
     *  null = məlum deyil / OFF-görünürlük. „Onlayn“ = <= 15 dəqiqə. */
    val lastSeenMin: Int? = null,
    /**
     * D-176: hədəfin mənə LIKE edib-etmədiyi — SERVERDƏN gəlir (record_swipe
     * cavabındaki matched bayrağı / read_swipe). Model sahəsi kimi
     * köhnə sahə SİLİNDİ: match qərarı serverin cavabıdır, klient proqnozu yox.
     */
    val likedMe: Boolean = false,
    /** V2 (Addım 1): Məqsəd Nişanı — profil şəklinin üstündəki niyyət etiketi. */
    val intentBadge: String = "",
) {
    val fullName: String get() = "$firstName $lastName"

    /**
     * 0007 (sahib direktivi: „ad.soyad əvəzinə username yaz“): göstərilən
     * identifikator — @username; username yoxdursa ad.soyad fallback.
     */
    val handle: String get() = if (username.isBlank()) fullName else "@$username"

    /** ROL: yalnız təxmini məsafə göstərilir. */
    val distanceLabel: String
        get() = if (distanceKm < 1) "~500 m" else "~${distanceKm.round()} km"

    private fun Double.round(): Int = kotlin.math.round(this).toInt()
}

// ═════════════════════════ Tərəfdaş məkan ═════════════════════════

data class Partner(
    val id: String,
    val name: String,
    val category: String,
    val address: String,
    val city: String,
    val deal: String? = null,
    val hours: String,
    /** Paket asset açarı (brend şəkil dəsti) — supabase venues.image. */
    val image: String,
    val lat: Double,
    val lng: Double,
    /**
     * D-177: serverdən gələn TAM URL (venues.image_url) — məkanın öz
     * fotoşəkli. NULL = şəkil yoxdur → UI kateqoriya ikonlu placeholder
     * göstərir (brend assetə düşmür).
     */
    val imageUrl: String? = null,
    /**
     * D-205 (Loop 16, sahib direktivi): məkan QALEREYASI — venues.photo_urls
     * (atmosfer + keçirilən tədbir fotoları). Hər element ya Storage TAM URL
     * (http ilə başlayır) ya da brend asset açarıdır. Boş = qalereya gizli.
     */
    val photoUrls: List<String> = emptyList(),
    // ROL E genişlənmələri
    val priceRange: String = "₼₼",
    val autoAccept: Boolean = true,
    val rating: Double = 4.6,
    val reviewsCount: Int = 12,
    val openFrom: Int = 9,
    val openTo: Int = 22,
    val discountPercent: Int = 0,
    /**
     * Loop 17 (kod yoxlaması): XP məzənnəsi artıq SERVERDƏN gəlir
     * (venues.xp_per_azn / max_discount_percent / min_bill_azn — 0001).
     * Əvvəl bu sütunlar oxunur amma atılırdı və klient 20/20/0 hardcode
     * edirdi — server avtoriteti (qayda 8) pozulurdu. Default = 0001 sxemi.
     */
    val xpPerAzn: Int = 20,
    val maxDiscountPercent: Int = 25,
    val minBillAzn: Int = 0,
) {
    // Loop 25 (Yelp open_now pariteti): gecə-axşam (openFrom > openTo,
    // məs. 20:00-02:00) halında "həmişə bağlı" idi — wrap-around düzgündür
    fun isOpenAt(hour: Int): Boolean =
        if (openFrom <= openTo) hour >= openFrom && hour < openTo
        else hour >= openFrom || hour < openTo
    val hasDiscount: Boolean get() = discountPercent > 0
}

// ═════════════════════════ Şəhər / kateqoriya ═════════════════════════
// Loop 34 (KMP mərhələ 1): City, AzCollation, CategoryGroupData
// shared/commonMain-ə köçdü (SharedDomain.kt) — paket EYNİ qaldığı üçün
// importlar dəyişməz; iOS hədəfi eyni nüvəni qazanır.

// ═════════════════════════ Söhbət ═════════════════════════

data class ChatMessage(
    val sender: String,
    val body: String,
    val mine: Boolean = false,
    /**
     * M4 (audit v0.49): mesaj identikliyi — LazyColumn key-i. əvvəl
     * "index-hashCode(body)" kompoziti işlədilirdi; yazı simulyasiyası
     * (typing effect) body-ni hər 24ms-də dəyişdiyindən key də dəyişir,
     * item silinib yenidən yaradılırdı (state/animasiya pozulurdu).
     * Defolt: unikal sayğac; typing .copy(body=…) ilə yayır → id qalır.
     * Bərabərlik eşitimən id DAHİL DEYİL (aşağıda override) — testlərdə
     * və eyni məzmunlu mesajlarda semantik bərabərlik qorunur.
     *
     * Loop 25 (Telegram SendMessagesHelper pariteti): göndərilən mesajlar
     * OPTIMISTIC local echo-dur — server RPC hələ cavab verməyib:
     *  • [pending] = „göndərilir“ (saat ikonu); server siyahısında eyni
     *    mətn göründükdə birləşmə zamanı silinir (təsdiq);
     *  • [failed]  = „göndərilmədi“ (RPC xətası — reportFailure
     *    işarələyir); istifadəçiyə itirmə YOXDUR, mesaj siyahıda qalır.
     * Server mesajları üçün hər ikisi false-dur.
     */
    val id: String = "m${counter.incrementAndGet()}",
    val pending: Boolean = false,
    val failed: Boolean = false,
) {
    override fun equals(other: Any?): Boolean =
        other is ChatMessage && other.sender == sender && other.body == body && other.mine == mine

    override fun hashCode(): Int = 31 * (31 * sender.hashCode() + body.hashCode()) + mine.hashCode()

    private companion object {
        val counter = java.util.concurrent.atomic.AtomicLong(0)
    }
}

// ═════════════════════════ Şəxsiyyət testi ═════════════════════════

data class PersonalityResult(
    val type: String,
    val summary: String,
    val traits: Map<String, Int>,
)

/**
 * Loop 27 (sahib direktivi: „testin sonunda 16 şəxsiyyət tipindən birinin
 * dəqiq və birmənalı deyilməsi“): 4 ox (E/I · N/S · F/T · J/P) → 16 tip.
 * 5-ci cəhət (emosional sabitlik) 16personalities paritetindəki kimi
 * -A (Qətiyyətli) / -T (Həyəcanlı) şəkilçisidir — 16-lıq dəstin İÇİNƏ
 * DAXİL DEYİL, nəticəni dəqiqləşdirir.
 */
data class PersonalityType(
    /** 4 hərfli kod — „ENFP“ (şəkilçisiz). */
    val code: String,
    /** Azərbaycanca ad — „Kampaniyaçı“. */
    val name: String,
    /** Bir cümləlik xarakteristika. */
    val description: String,
)

/** 16 şəxsiyyət tipi — kod → tip (deterministik, birmənalı). */
val personalityTypes: Map<String, PersonalityType> = listOf(
    PersonalityType("INTJ", "Memar", "Strategik və müstəqil — hər addımı planlaşdırır."),
    PersonalityType("INTP", "Mütəfəkkir", "Maraqlı və analitik — ideyalar aləmində yaşayır."),
    PersonalityType("ENTJ", "Komandir", "Qətiyyətli lider — məqsədə birbaşa gedir."),
    PersonalityType("ENTP", "Müzakirəçi", "Kəşfindən zövq alan debatçı — yeni ideyalar adamı."),
    PersonalityType("INFJ", "Müdafiəçi", "Sakit, prinsipial idealist — dərin mənalara üstünlük verir."),
    PersonalityType("INFP", "Arzuçu", "Yumşaq, yaradıcı xəyallar adamı — dəyərlərinə sadiqdir."),
    PersonalityType("ENFJ", "Protagonist", "İnsanları ruhlandıran təbii lider — hamını birləşdirir."),
    PersonalityType("ENFP", "Kampaniyaçı", "Həvəsli və dostcanlı ruh — hər günü macəraya çevirir."),
    PersonalityType("ISTJ", "Loqistikçi", "Etibarlı və məsuliyyətli — sözü söz, işi işdir."),
    PersonalityType("ISFJ", "Qoruyucu", "Sədaqətli və qayğıkeş — yaxınlarını əsirgəyir."),
    PersonalityType("ESTJ", "İcraçı", "Praktik təşkilatçı — qayda-quruluşu ilə nəticə alır."),
    PersonalityType("ESFJ", "Konsul", "Sosial və diqqətcil — icmanın bağlayıcı qüvvəsidir."),
    PersonalityType("ISTP", "Virtuoz", "Səbirli sənətkar — əllərilə həll edir, sərbəst yaşayır."),
    PersonalityType("ISFP", "Macəraçı", "Estetik və sərbəst ruh — anın dadını çıxarır."),
    PersonalityType("ESTP", "Təşəbbüskar", "Enerjili və praktik — hərəkət edərək öyrənir."),
    PersonalityType("ESFP", "Əyləncəçi", "Şən və səmimi — hər məclisin ürəyidir."),
).associateBy { it.code }

// ═════════════════════════ XP qaydaları (ROL F) ═════════════════════════

/**
 * XP qaydaları — ROL F dəyərləri (Flutter XpRules portu).
 * UI fazası: simulyasiya; backend fazasında server tərəfində (qayda 8).
 */
object XpRules {
    // §8.2 (Green Campus spec): YENİ mükafat cədvəli — 2026-12-12.
    // Telefon təsdiqi SİLİNDİ (email təsdiqi əvəz edir); 7-gün streak
    // yeganə 10-luq streak mükafatıdır; sadə/gündəlik hərəkətlər maks 3.
    // Server tərəfi (0045 miqrasiyası) EYNİ dəyərləri verir — bu sabitlər
    // optimistic güzgüdür (avtoritet: xp_events + RPC-lər).
    const val REGISTRATION_XP = 50
    const val PROFILE_COMPLETE_XP = 3
    const val EMAIL_VERIFY_XP = 5
    const val PERSONALITY_QUIZ_XP = 3
    const val DAILY_LOGIN_XP = 3
    const val STREAK_BONUS_XP = 10
    const val MATCH_XP = 3
    const val JOIN_XP = 10
    const val CHECK_IN_XP = 5
    const val HOSTING_XP = 20
    const val RESERVATION_XP = 10
    const val REVIEW_XP = 3
    const val INVITE_XP = 30
    const val BODY_INFO_XP = 5
    const val COVER_XP = 3
    const val FIRST_FRIEND_XP = 3

    // limitlər
    const val MATCH_XP_DAILY_CAP = 3
    const val REVIEW_XP_WEEKLY_CAP = 3
    const val HOSTING_MIN_PARTICIPANTS = 3
    const val NO_SHOW_LIMIT = 3
    const val NO_SHOW_RESTRICTION_DAYS = 7
    const val COUPON_VALIDITY_DAYS = 14

    // B2 (istifadəçi qərarı, 2026-11-07): ardıcıl seriya semantikası —
    // 1-2 gün gəlməyəndə seriya DONDURULUR (dəyişməz qalır),
    // 3+ gün gəlməyəndə SIFIRLANIR (yeni seriya 1-dən başlayır).
    const val STREAK_FREEZE_DAYS = 2
    const val STREAK_RESET_DAYS = 3

    // onboarding qaydaları (ROL B).
    // İstifadəçi qərarı (2026-11-07): maraq seçimi LIMITSİZ — köhnə
    // MAX_INTERESTS = 8 həddi ləğv olundu (D-074); minimum 3 qalır.
    const val MIN_AGE = 18
    const val MIN_INTERESTS = 3
    const val BIO_LIMIT = 150
    const val MAX_PHOTOS = 6

    // check-in qorunması (ROL F)
    const val CHECK_IN_MAX_DISTANCE_M = 200

    // D-026: Endirim XP (product-spec L.3)
    const val ORGANIZER_XP = 50
    const val TAGGED_PARTICIPANT_XP = 25
    const val XP_CARD_TTL_SECONDS = 60
    // D-151 (master-spec bölmə 7): iştirakçı təhlükəsizlik kodu 4 rəqəmdir
    const val FALLBACK_CODE_DIGITS = 4

    /** Kəşf peşəkar sıralaması (L.1) — səviyyə etiketi çəkisi. */
    fun proWeight(level: String?): Int = when (level) {
        "Peşəkar" -> 3
        "Orta" -> 2
        "Başlanğıc" -> 1
        else -> 0
    }

    // səviyyələr (ROL F)
    val rankMax = intArrayOf(99, 299, 699, 1499, 2999)
    val rankNames = listOf("Yeni", "Kəşfiyyatçı", "Aktiv", "Sosial", "Lider", "Əfsanə")

    fun rankForXp(xp: Int): String = rankNames[rankIndexForXp(xp)]

    /** Səviyyə indeksi (0=Yeni .. 5=Əfsanə). */
    fun rankIndexForXp(xp: Int): Int {
        for (i in rankMax.indices) if (xp <= rankMax[i]) return i
        return rankNames.size - 1
    }

    data class XpProgress(val nextName: String?, val toNext: Int, val pct: Int)

    /**
     * {nextName, toNext, pct} — web xpProgress portu.
     *
     * A4 invariantı (M0): **pct == 100 ⟺ toNext == 0**.
     * Keçmişdə xp tam rankMax sərhəddinə çatanda (99/299/699/1499/2999)
     * pct = 100 VƏ toNext = 1 eyni anda qayıdırdı ("100% tamamlandıb, amma
     * 1 XP qalıb" ziddiyyəti). Artıq sərhəddə pct 99-da saxlanılır —
     * toNext düzgün qalır (yalan danılmır), 100% yalnız terminal haldadır
     * (Əfsanə, xp ≥ 3000). Rust paraleli M2-də proptest ilə sübut olunacaq.
     */
    fun xpProgress(xp: Int): XpProgress {
        var lower = 0
        for (i in rankMax.indices) {
            val max = rankMax[i]
            if (xp <= max) {
                val span = max - lower
                val toNext = max + 1 - xp
                val pct = (((xp - lower) * 100.0 / span).toInt())
                    .coerceIn(0, if (toNext == 0) 100 else 99)
                return XpProgress(rankNames[i + 1], toNext, pct)
            }
            lower = max
        }
        return XpProgress(null, 0, 100)
    }

    /**
     * ROL B: 18+ yoxlaması.
     * A2: `now` məcburidir — gizli LocalDate.now() bypass-ı aradan qalxıb;
     * çağıran vahid clock-dan ötürür.
     */
    fun isAdult(birth: LocalDate, now: LocalDate): Boolean {
        var age = now.year - birth.year
        val hadBirthday = now.monthValue > birth.monthValue ||
            (now.monthValue == birth.monthValue && now.dayOfMonth >= birth.dayOfMonth)
        if (!hadBirthday) age--
        return age >= MIN_AGE
    }
}

/** JVM/Android ortaq tarix tipi (java.time — minSdk 24-də desugaring olmadan da
 *  API 26+; minSdk 24 üçün coreLibraryDesugaring aktiv edilib — app/build.gradle.kts). */
typealias LocalDate = java.time.LocalDate

// ═════════════════════════ Nişanlar (ROL F) ═════════════════════════

data class BadgeDef(val id: String, val name: String, val description: String)

// ═════════════════════════ Task Center (master-spec §9, D-155) ═════════════════════════

/**
 * Vizual Tapşırıqlar Mərkəzi — 3 dərəcəli iyerarxiya:
 *   Novice (onboarding) · Daily (gündəlik) · Advanced (irəli).
 * Mükafatlar „Qoşul Coin“ (XP) ilə — XpRules dəyərləri ilə sinxron.
 */
enum class TaskTier(val label: String, val hint: String) {
    // §8.2: „Novice“ ingiliscə etiket YOX — yalnız „Başlanğıc“.
    NOVICE("Başlanğıc", "Onboarding və profil doldurulması"),
    DAILY("Gündəlik", "Gündəlik aktivliyin saxlanılması"),
    ADVANCED("İrəli", "Yüksək sosial aktivlik"),
}

data class TaskDef(
    val id: String,
    val tier: TaskTier,
    val title: String,
    val rewardXp: Int,
    /** Award açarları — engine.award() idempotentdir (bir dəfə verilir). */
    val awardKey: String,
)

/** Tapşırıq kataloqu — mükafatlar XpRules sabitləridir (spec cədvəli).
 *
 * Loop 27 (sahib direktivi: „daha çox və müxtəlif tapşırıqlar, hamısı real
 * Qoşul Coin inteqrasiyası ilə“): 8 → 14 tapşırıq. HƏR BİRİNİN awardKey
 * prefiksi motorun award() çağırışlarına BİRBİRƏ-BİR uyğundur (AppEngine
 * award() call-saytları + 0014 server RPC-ləri) — ölü/kəşfiyyi tapşırıq YOX. */
val taskDefs = listOf(
    // ── Novice: profil doldurulması (+50 planı spec-də; bizim iqtisadiyyatda
    //    qeydiyyat+profil ayrı-ayrı verilir — spec ilə uyğunlaşdırılmış) ──
    TaskDef("profile-photo", TaskTier.NOVICE, "Profil şəklini yüklə", XpRules.PROFILE_COMPLETE_XP, "profile-full"),
    TaskDef("test-16p", TaskTier.NOVICE, "16Personalities testini keç", XpRules.PERSONALITY_QUIZ_XP, "personality-set"),
    // 0014 (Loop 27): yeni Novice tapşırıqları — server award-ları ilə sinxron
    TaskDef("body-info", TaskTier.NOVICE, "Boy və çəkini doldur", XpRules.BODY_INFO_XP, "body-info"),
    TaskDef("cover-set", TaskTier.NOVICE, "Cover şəkli yüklə", XpRules.COVER_XP, "cover-set"),
    // §8.2: telefon təsdiqi SİLİNDİ — e-poçt təsdiqi əvəz edir (auth
    // təsdiqi → 0045 trigger: xp_events 'email-verify' +5, bir dəfə).
    TaskDef("email-verify", TaskTier.NOVICE, "E-poçtunu təsdiqlə", XpRules.EMAIL_VERIFY_XP, "email-verify"),
    // ── Daily: gündəlik aktivlik (+10 planı; login+streak sistemi birləşdirilir) ──
    TaskDef("daily-login", TaskTier.DAILY, "Hər gün proqrama daxil ol", XpRules.DAILY_LOGIN_XP, "login"),
    TaskDef("streak-7", TaskTier.DAILY, "7 günlük seriya tamamla", XpRules.STREAK_BONUS_XP, "streak-7"),
    TaskDef("browse-event", TaskTier.DAILY, "Bir tədbirə bax və qoşul", XpRules.JOIN_XP, "join"),
    TaskDef("match-first", TaskTier.DAILY, "Yeni Match qazan", XpRules.MATCH_XP, "match-"),
    TaskDef("venue-review", TaskTier.DAILY, "Tədbirə rəy yaz", XpRules.REVIEW_XP, "review-"),
    // ── Advanced: yüksək sosial aktivlik (+100 planı; təşkilatçılıq) ──
    TaskDef("host-event", TaskTier.ADVANCED, "Həftədə 2 tədbir təşkil et", XpRules.HOSTING_XP, "hosting"),
    // Loop 25 (benchmark review C): awardKey motorun award() prefiksi ilə DÜZ
    // uyğun olmalıdır — „check-in“ yazılışı „checkin-$id“ açarına tutuşmurdu
    // (tapşırıq heç vaxt tamamlanmırdı; TaskCenter „done.any{startsWith}“).
    TaskDef("checkin-event", TaskTier.ADVANCED, "Real tədbir iştirakını təsdiqlə", XpRules.CHECK_IN_XP, "checkin"),
    TaskDef("invite-friend", TaskTier.ADVANCED, "Dostunu dəvət et", XpRules.INVITE_XP, "invite"),
    // 0014 (Loop 27): yeni Advanced tapşırıqları
    TaskDef("first-friend", TaskTier.ADVANCED, "İlk dostluq sorğunuzu göndərin", XpRules.FIRST_FRIEND_XP, "first-friend"),
    TaskDef("first-resv", TaskTier.ADVANCED, "Rezervini məkanda istifadə et", XpRules.RESERVATION_XP, "resv-"),
)

/**
 * Gərginləşdirilmiş Nailiyyətlər (spec §9): nişanlar yalnız həqiqi sosial
 * aktivlikdən sonra kiliddən çıxır — kateqoriyalara görə tələb sayı artırılıb.
 */
val badgeDefs = listOf(
    BadgeDef("firstEvent", "İlk tədbir", "İlk tədbirinə qoşul"),
    BadgeDef("threeEvents", "3 tədbir", "3 tədbirdə iştirak et (birincidən sonra)"),
    BadgeDef("tenEvents", "10 tədbir", "10 tədbirdə iştirak et — real check-in ilə"),
    BadgeDef("host", "Təşkilatçı", "3 tədbir təşkil et və tamamla"),
    BadgeDef("traveler", "Səyyah", "Başqa şəhərdə tədbirə qoşul"),
    BadgeDef("nightOwl", "Gecə quşu", "Axşam 20:00-dan sonra check-in"),
    BadgeDef("verified", "Təsdiqlənmiş", "Telefon nömrəsini təsdiqlə"),
    BadgeDef("social-10", "Sosial", "10 yeni matç qazan"),
    BadgeDef("reviewer", "Tənqidçi", "3 məkana şərh yaz"),
)

// ═════════════════════════ Assistant ═════════════════════════

data class EventProposal(
    val title: String,
    val category: String,
    val date: String,
    val time: String,
    val capacity: Int,
    val location: String,
    val description: String,
    val partner: String = "",
)

data class AssistantParse(val text: String, val proposal: EventProposal?)

/**
 * Assistant [TƏDBİR] parser — web assistant-event.ts portu.
 * (JSON parse — kotlinx.serialization əvəzinə sadə əl üsulu, sıfır asılılıq.)
 *
 * D-061 "nə olar əgər": format gözlənilmədən fərqli olsa da çökmür —
 * Safety.of fallback-i mətni olduğu kimi qaytarır, təklif null olur
 * (çağıran tərəf artıq null-gözənilən axında işləyir).
 */
fun parseAssistantEvent(text: String): AssistantParse =
    az.qoshul.app.core.safety.Safety.of(
        tag = "assistant-parse",
        fallback = AssistantParse(text, null),
    ) { parseAssistantEventUnsafe(text) }

/** Loop 17 (kod yoxlaması): Regex fayl səviyyəsində bir dəfə yığılır —
 *  hər assistant cavab parse-ında yenidən compile olunmurdu. */
private val leadingIntRegex = Regex("^-?\\d+")

private fun parseAssistantEventUnsafe(text: String): AssistantParse {
    val i = text.indexOf("[TƏDBİR]")
    if (i < 0) return AssistantParse(text, null)
    val clean = text.substring(0, i).trim()
    val raw = text.substring(i + 8).trim()
    val start = raw.indexOf('{')
    val end = raw.lastIndexOf('}')
    if (start < 0 || end <= start) return AssistantParse(clean, null)
    val json = raw.substring(start, end + 1)
    fun str(key: String): String {
        val k = json.indexOf("\"$key\"")
        if (k < 0) return ""
        val colon = json.indexOf(':', k)
        if (colon < 0) return ""
        val q1 = json.indexOf('"', colon)
        if (q1 < 0) return ""
        var q2 = q1 + 1
        while (q2 < json.length && json[q2] != '"') q2++
        return json.substring(q1 + 1, q2)
    }

    // D-061: sitatsız ədəd dəstəyi — əvvəl int() yalnız str() ilə oxuyurdu:
    // "capacity":10 (sitatsız) halında str() növbəti açarın sitatını tapırdı
    // və dəyər HƏMİŞƏ default qalırdı (real assistant cavablarında 10 yerinə 8).
    fun int(key: String, def: Int): Int {
        // 1) sitatsız ədəd: "key":10,
        val k = json.indexOf("\"$key\"")
        if (k >= 0) {
            val colon = json.indexOf(':', k)
            if (colon >= 0) {
                val rest = json.substring(colon + 1).trim()
                leadingIntRegex.find(rest)?.let { m ->
                    m.value.toIntOrNull()?.let { return it }
                }
            }
        }
        // 2) sitatlı ədəd: "key":"10"
        return str(key).toIntOrNull() ?: def
    }
    val proposal = EventProposal(
        title = str("title"),
        category = str("category"),
        date = str("date"),
        time = str("time"),
        capacity = int("capacity", 8),
        location = str("location"),
        description = str("description"),
        partner = str("partner"),
    )
    // D-061 "nə olar əgər": boş JSON ({}) və ya başlıqsız qalıq — təklif
    // YOX sayılır (boş "Təsdiqləndi: " kartı əvəzinə).
    return AssistantParse(clean, if (proposal.title.isBlank()) null else proposal)
}
