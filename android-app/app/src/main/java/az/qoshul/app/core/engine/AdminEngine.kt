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
 * LOOP 63 (V3 Faza 6b/7): şirkət/admin paneli — AppEngine-dən
 * ayrılıb; body-lər VERBATIM köçürülüb (davranış dəyişməz).
 */
class AdminEngine internal constructor(c: QoshulCore) : EngineBase(c) {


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


    // ═════════════════════════════════════════════════════════════════
    // Loop 29 (sahib direktivi 2026-12-03): ŞİRKƏT HESABI / ADMIN PANEL
    // ═════════════════════════════════════════════════════════════════

    /** Aktiv admin məkanının ID-si (müraciət aktivləşəndə yaranır). */
    internal fun adminOffersActive() = adminOffersV.filter { it.active }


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
    internal fun adminPartnerOrNull(): Partner? {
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

}
