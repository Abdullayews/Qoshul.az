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
 * LOOP 63 (V3 Faza 6b/7): reklam limitləri — AppEngine-dən
 * ayrılıb; body-lər VERBATIM köçürülüb (davranış dəyişməz).
 */
class AdsEngine internal constructor(c: QoshulCore) : EngineBase(c) {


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

}
