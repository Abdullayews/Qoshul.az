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
 * LOOP 63 (V3 Faza 6b/7): Peşəkarlıq XP: günlük giriş/seriya/dəvət — AppEngine-dən
 * ayrılıb; body-lər VERBATIM köçürülüb (davranış dəyişməz).
 */
class XpEngine internal constructor(c: QoshulCore) : EngineBase(c) {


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

}
