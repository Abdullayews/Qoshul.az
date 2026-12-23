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
 * LOOP 63 (V3 Faza 6b/7): obyektlər: rezerv/kupon/XP kartı/ends. XP — AppEngine-dən
 * ayrılıb; body-lər VERBATIM köçürülüb (davranış dəyişməz).
 */
class VenueEngine internal constructor(c: QoshulCore) : EngineBase(c) {

    val discountXpTotal: Int get() = venueXp.values.sumOf { it.balance }

    fun venueXpFor(venueId: String): VenueXpAccount? = venueXp[venueId]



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
        return g.admin.adminDepositFor(zoneId, hour, today())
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
        get() = offersV.filter { o -> if (o.autoByLevel) o.unlockedFor(g.xp.rankIndex) else true } +
            // Loop 29 (direktiv 5.2): admin təklifləri də eyni blokda
            g.admin.adminOffersActive().map { o ->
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
        if (!offer.unlockedFor(g.xp.rankIndex)) return CouponPurchase.Failure(SpendError.LEVEL_LOCKED)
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


    /** Şəkil/qrup köməkçiləri UI üçün (D-050: mənbəyə yönəldilmiş). */
    fun statusLabel(id: String): String = dataSource.statusLabel(id)


    /** Bütün məkanlar (server rejimində serverdən gələn siyahı). */
    val partners: List<Partner> get() = dataSource.partners + listOfNotNull(g.admin.adminPartnerOrNull())


    /** Məkan ID ilə (server rejimində server siyahısından). */
    fun venueById(id: String): Partner? = dataSource.partners.firstOrNull { it.id == id }


    /** Məkan rəyləri (D-178: readVenueReviews-dən — yalnız APPROVED). */
    fun venueReviews(venueId: String) = dataSource.venueReviewsSeed[venueId] ?: emptyList()


    /** D-178: bu məkana rəy yazıbmı? (serverdən — dialoq birdəfəlik). */
    fun venueReviewedByMe(venueId: String): Boolean = myVenueReviewsV[venueId] == true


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
