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
 * LOOP 63 (V3 Faza 6b/7): tdbirlər: join/leave/create/finish/moderasiya — AppEngine-dən
 * ayrılıb; body-lər VERBATIM köçürülüb (davranış dəyişməz).
 */
class EventsEngine internal constructor(c: QoshulCore) : EngineBase(c) {


    // ═════════════════════════ Köməkçi getterlər ═════════════════════════

    val upcoming: List<QoshulEvent> get() = eventsV.filter { !it.past }

    // A.1 (D-170): şəhər seçilməyib (onboarding öncəsi / server boş) →
    // filtr YOXDUR: bütün şəhərlərin tədbirləri görünür (boş ekran əvəzinə)
    val cityEvents: List<QoshulEvent>
        get() = if (cityV.isBlank()) upcoming else upcoming.filter { it.city == cityV }

    /** D-054: bugünkü tədbirlər — ana ekranda "Aktiv tədbirlər" zolağı üçün. */
    val activeEvents: List<QoshulEvent>
        get() = cityEvents.filter { it.epochDay == today().toEpochDay().toInt() }


    fun eventById(id: String): QoshulEvent? = eventsV.firstOrNull { it.id == id }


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


    /**
     * D-202 (Loop 15): tədbir şəkli — yalnız tədbir sahibi
     * (set_event_image RPC, 0010; events.image_url).
     */
    fun setEventImage(eventId: String, url: String) {
        report(SyncEvent.SetEventImageIntent(eventId, url))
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
        // Nişanlar (ROL F) — 0046: serverdə saxlanır (restart-da itmir)
        if (!earnedBadgesV.contains("firstEvent")) {
            g.xp.grantBadge("firstEvent")
        } else if (checkedInV.size >= 10) {
            g.xp.grantBadge("tenEvents")
        }
        if (e.city != cityV) g.xp.grantBadge("traveler")
        if (at.hour >= 20) g.xp.grantBadge("nightOwl")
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


    /** Loop 30 (direktiv 1.1b): eventin gözləmə sırası. */
    fun waitlistFor(id: String): List<String> = waitlistV[id] ?: emptyList()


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

}
