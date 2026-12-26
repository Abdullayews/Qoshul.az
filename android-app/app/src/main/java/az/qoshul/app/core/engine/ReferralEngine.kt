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
 * LOOP 63 (V3 Faza 6b/7): referal linkləri — AppEngine-dən
 * ayrılıb; body-lər VERBATIM köçürülüb (davranış dəyişməz).
 */
class ReferralEngine internal constructor(c: QoshulCore) : EngineBase(c) {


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


    /** Deep-link girişində dəvət kodunu tələb et (girişdən sonra). */
    fun claimReferralCode(code: String) {
        val s = scope ?: return
        s.launch {
            val _r1 = runCatching {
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

}
