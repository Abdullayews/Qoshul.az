package az.qoshul.app.core.engine

import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive

import az.qoshul.app.core.data.RemoteContent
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
 * LOOP 63 (V3 Faza 6b/7): profil, onboarding, dizayn seçimləri — AppEngine-dən
 * ayrılıb; body-lər VERBATIM köçürülüb (davranış dəyişməz).
 */
class ProfileEngine internal constructor(c: QoshulCore) : EngineBase(c) {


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
            SyncEvent.SaveProfileIntent(interests = intr.flatMap { RemoteContent.slugsForSelection(it) }.distinct()),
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
        g.xp.dailyLogin(today)
        emit()
        // D-188: ana menyu ANİ açılır — AuthManager phase final qərarı
        // alır (onboarded=true) + keşə yazılır (restart-da da birbaşa)
        az.qoshul.app.core.auth.AuthManager.onProfileLoaded(true)
        // V2 (Addım 3, spec „Addım B“): onboarding bitən kimi istifadəçi
        // (1) öz şəhərinin icma çatına qoşulur və (2) „Qoshul Bələdçi“
        // salamlama dialoqu alır — çat siyahısı heç vaxt boş açılmır.
        if (cityV.isNotBlank()) g.ecosystem.communityChatJoin(cityV)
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
                g.auth.signOut()
                onResult(true)
            } else {
                onResult(false)
            }
            emit()
        }
    }

}
