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
 * LOOP 63 (V3 Faza 6b/7): tur sistemi: operator + mərhələlər + gözləmə — AppEngine-dən
 * ayrılıb; body-lər VERBATIM köçürülüb (davranış dəyişməz).
 */
class TourEngine internal constructor(c: QoshulCore) : EngineBase(c) {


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
        g.events.createEvent(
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
            g.ecosystem.refreshEcosystem()
            g.chat.refreshConversations()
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
            g.ecosystem.refreshEcosystem()
            g.chat.refreshConversations()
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
            g.ecosystem.refreshEcosystem()
        }
    }

}
