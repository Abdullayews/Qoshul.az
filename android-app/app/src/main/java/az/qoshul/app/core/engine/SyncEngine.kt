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
 * LOOP 63 (V3 Faza 6b/7): server sinxronizasiyası: applyServerData/refresh — AppEngine-dən
 * ayrılıb; body-lər VERBATIM köçürülüb (davranış dəyişməz).
 */
class SyncEngine internal constructor(c: QoshulCore) : EngineBase(c) {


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
                    RemoteContent.categoryBySlug[slug] ?: slug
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
        couponsV.clear(); couponsV.addAll(d.coupons)
        reservationsV.clear(); reservationsV.addAll(d.reservations)
        venueXpV.clear(); venueXpV.putAll(d.venueXp)
        // D-195: qruplar + qrup söhbətləri (eventlərdən AYRI sistem)
        groupsV.clear(); groupsV.addAll(d.groups)
        groupMessagesV.clear()
        d.groupMessages.forEach { (k, v) -> groupMessagesV[k] = mergeMessages(v, oldGroupMsgs[k]) }
        emit()
    }


    fun refreshFromServer() {
        val s = scope ?: return
        if (!az.qoshul.app.core.backend.BackendConfig.isConfigured) return
        if (az.qoshul.app.core.backend.SupabaseBackend.client == null) return
        if (refreshingV.value) return
        refreshingV.value = true
        s.launch {
            try {
                // 0046 (keş rejimi): taksonomiya keşdən ANINDA (0 RTT);
                // versiya fərqi aşağıdakı canlı refreshdə yoxlanılır.
                // Loop 61 (0047): app məzmunu (report səbəbləri, təhlükəsizlik
                // məsləhətləri, şəxsiyyət sualları) eyni keş modelində.
                val _r1 = runCatching { az.qoshul.app.core.backend.TaxonomyRemote.preloadFromDisk() }
                val _r2 = runCatching { az.qoshul.app.core.backend.AppContentRemote.preloadFromDisk() }
                // D-193 (sahib direktivi: „proqramdan çıxıb yenidən girdikdə
                // cache ilə açılsın“): ƏVVƏLCƏ disk keşindən DƏRHAL UI —
                // eyni istifadəçinin keşə yazılmış son uğurlu datası
                // şəbəkə gözləmədən tətbiq olunur (0 RTT), SONRA arxa
                // planda canlı refresh (load_home) gəlir və üstün olur.
                // Loop 25: keş oxu (disk I/O) + parse (CPU) artıq main-də
                // DEYİL — Android ANR sənədi: "disk reads while deriving
                // initial state" klassik ANR səbəbidir (network yolu ilə
                // eyni quruluş: IO oxu → Default parse).
                val _r3 = runCatching {
                    val uid = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                        az.qoshul.app.core.backend.SupabaseBackend.currentUserId()
                    }
                    val raw = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                        az.qoshul.app.core.backend.HomeCache.load(uid)
                    }
                    // Loop 82 (KMP Freshness): keşin yaşı — shared nüvədən
                    // (Android+iOS eyni qayda). EXPIRED (24 saatdan köhnə)
                    // halında keş əsas UI mənbəyi DEYİL — boş state + arxa
                    // plan refresh (keş yalnız offline fallback kimi qalır).
                    val stamp = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                        az.qoshul.app.core.backend.HomeCache.loadStamp(uid)
                    }
                    val cacheOk = stamp == null ||
                        az.qoshul.app.core.freshness.Freshness.classify(
                            stamp.savedAt, az.qoshul.app.core.backend.HomeCache.CLOCK,
                        ) != az.qoshul.app.core.freshness.FreshnessState.EXPIRED
                    if (raw != null && cacheOk) {
                        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                            az.qoshul.app.core.backend.SupabaseReader.fromHomeJson(raw, now())
                        }?.let { applyServerData(it, fromCache = true) }
                    }
                }
                runCatching {
                    // Loop 18: JSON parse/kodlaşdırma (CPU) Default pool-da —
                    // əvvəl main thread-də 300KB+ payload parse olunurdu
                    val data = kotlinx.coroutines.withContext(
                        kotlinx.coroutines.Dispatchers.Default,
                    ) { az.qoshul.app.core.backend.SupabaseReader.loadAll(now()) }
                    applyServerData(data)
                    // 0046 (keş rejimi): taksonomiya YALNIZ versiya dəyişəndə
                    // çəkilir; badge və XP hərəkətləri server həqiqətindən
                    // oxunur — restartdan sonra da qalırlar.
                    val _r4 = runCatching { az.qoshul.app.core.backend.TaxonomyRemote.refreshIfChanged() }
                    // Loop 61 (0047): app məzmunu — QoshulApi vahid qatından
                    // (timeout + retry + typed xəta), eyni versiya keşi.
                    val _r5 = runCatching { az.qoshul.app.core.backend.AppContentRemote.refreshIfChanged() }
                    val _r6 = runCatching { syncServerBadges() }
                    val _r7 = runCatching { seedServerLedger() }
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
                g.chat.refreshConversations()
                // V2 (Addım 2): ekosistem datası (qeydlər/snaps/posts/turlar)
                g.ecosystem.refreshEcosystem()
                Analytics.flush()
            }
        }
    }

}
