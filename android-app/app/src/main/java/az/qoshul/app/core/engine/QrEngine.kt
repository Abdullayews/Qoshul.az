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
 * LOOP 63 (V3 Faza 6b/7): QR biletləri — AppEngine-dən
 * ayrılıb; body-lər VERBATIM köçürülüb (davranış dəyişməz).
 */
class QrEngine internal constructor(c: QoshulCore) : EngineBase(c) {


    /** Loop 33 (direktiv 4.2): tədbir bileti üçün imzalı QR token al. */
    fun qrIssueTicket(eventId: String, onResult: (token: String?, code: String?) -> Unit) {
        qrIssue("ticket", eventId, onResult)
    }


    /** Loop 33 (direktiv 4.2): aktiv kupon üçün imzalı QR token al. */
    fun qrIssueCoupon(couponId: String, onResult: (token: String?, code: String?) -> Unit) {
        qrIssue("coupon", couponId, onResult)
    }


    private fun qrIssue(purpose: String, ref: String, onResult: (String?, String?) -> Unit) {
        val s = scope ?: return
        s.launch {
            val el = runCatching {
                az.qoshul.app.core.backend.SupabaseBackend.rpcNow(
                    az.qoshul.app.core.backend.RpcCall(
                        "qr_issue",
                        kotlinx.serialization.json.buildJsonObject {
                            put("p_purpose", kotlinx.serialization.json.JsonPrimitive(purpose))
                            put("p_ref", kotlinx.serialization.json.JsonPrimitive(ref))
                        },
                    ),
                )
            }.getOrNull()?.getOrNull()
            val o = el as? kotlinx.serialization.json.JsonObject
            if (o?.get("ok")?.let { (it as? kotlinx.serialization.json.JsonPrimitive)?.content } == "true") {
                onResult(
                    o["token"]?.let { (it as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull },
                    o["code"]?.let { (it as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull },
                )
            } else {
                onResult(null, null)
            }
        }
    }


    /** Loop 33 (direktiv 4.2): təşkilatçı/partnyor skanı təsdiqlə (qr_verify). */
    fun qrVerify(
        token: String,
        purpose: String,
        ref: String?,
        onResult: (ok: Boolean, message: String) -> Unit,
    ) {
        val s = scope ?: return
        s.launch {
            val el = runCatching {
                az.qoshul.app.core.backend.SupabaseBackend.rpcNow(
                    az.qoshul.app.core.backend.RpcCall(
                        "qr_verify",
                        kotlinx.serialization.json.buildJsonObject {
                            put("p_token", kotlinx.serialization.json.JsonPrimitive(token.trim()))
                            put("p_purpose", kotlinx.serialization.json.JsonPrimitive(purpose))
                            put("p_ref", ref?.let { kotlinx.serialization.json.JsonPrimitive(it) }
                                ?: kotlinx.serialization.json.JsonNull)
                        },
                    ),
                )
            }.getOrNull()?.getOrNull()
            val o = el as? kotlinx.serialization.json.JsonObject
            if (o != null && o["ok"]?.let { (it as? kotlinx.serialization.json.JsonPrimitive)?.content } == "true") {
                val action = o["action"]?.let { (it as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull } ?: ""
                val name = o["profile_name"]?.let { (it as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull } ?: ""
                val extra = o["event_title"]?.let { (it as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull }
                    ?: o["coupon_label"]?.let { (it as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull } ?: ""
                onResult(
                    true,
                    if (action == "checkin") "$name — check-in təsdiqləndi ($extra)"
                    else "$name — endirim tətbiq olundu ($extra)",
                )
            } else {
                onResult(
                    false,
                    o?.get("error")?.let { (it as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull }
                        ?: "Kod təsdiqlənə bilmədi",
                )
            }
        }
    }

}
