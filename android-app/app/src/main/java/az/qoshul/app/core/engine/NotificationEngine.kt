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
 * LOOP 63 (V3 Faza 6b/7): bildirişlər + seçimlər — AppEngine-dən
 * ayrılıb; body-lər VERBATIM köçürülüb (davranış dəyişməz).
 */
class NotificationEngine internal constructor(c: QoshulCore) : EngineBase(c) {


    val unreadCount: Int get() = notificationsV.count { !it.read }


    fun markAllNotificationsRead() {
        // V0.98 (istifadəçi: „bildirişlər oxundu olmur“): optimistik yazı
        // RPC uğursuz olsa GERİ QAYTARILIR — əvvəl xəta udulurdu, refresh
        // isə read=false gətirirdi → „oxundu olmur“ təəssüratı yaranırdı.
        notificationsV.forEach { it.read = true }
        emit()
        // Loop 31 (sahib direktivi: „oxundu kimi qalması“): status
        // SERVERDƏ yazılır — refresh-dən sonra da oxundu qalır.
        val s = scope ?: return
        s.launch {
            val call = az.qoshul.app.core.backend.RpcCall(
                "mark_all_notifications_read",
                kotlinx.serialization.json.buildJsonObject { },
            )
            // dərhal + uğursuzsa 1.2s sonra bir təkrar (qısa şəbəkə kəsintisi)
            var ok = az.qoshul.app.core.backend.SupabaseBackend.rpcNow(call).isSuccess
            if (!ok) {
                kotlinx.coroutines.delay(1_200)
                ok = az.qoshul.app.core.backend.SupabaseBackend.rpcNow(call).isSuccess
            }
            if (!ok) {
                // server yazılmadı → lokal GERİ qaytar (doğru vəziyyət
                // göstərilir, istifadəçi yenidən cəhd edə bilər)
                notificationsV.forEach { it.read = false }
                emit()
            }
        }
    }


    /** Loop 31: tək bildiriş oxundu — serverdə qalıcı.
     *  V0.98: RPC uğursuz olsa lokal bayraq GERİ qaytarılır (1 təkrarla). */
    fun markNotificationRead(id: String) {
        val n = notificationsV.firstOrNull { it.id == id } ?: return
        if (!n.read) {
            n.read = true
            emit()
        }
        val s = scope ?: return
        s.launch {
            val call = az.qoshul.app.core.backend.RpcCall(
                "mark_notification_read",
                kotlinx.serialization.json.buildJsonObject {
                    put("p_notification_id", kotlinx.serialization.json.JsonPrimitive(id))
                },
            )
            var ok = az.qoshul.app.core.backend.SupabaseBackend.rpcNow(call).isSuccess
            if (!ok) {
                kotlinx.coroutines.delay(900)
                ok = az.qoshul.app.core.backend.SupabaseBackend.rpcNow(call).isSuccess
            }
            if (!ok) {
                notificationsV.firstOrNull { it.id == id }?.let {
                    it.read = false
                    emit()
                }
            }
        }
    }


    fun toggleNotifPref(t: NotifType, v: Boolean) {
        notifPrefs.setEnabled(t, v)
        emit()
        // 0.97: bildiriş seçimi ARTIQ SERVERƏ PERSIST olunur — əvvəl yalnız
        // lokal idi (restart-da itirdi; m4 push/xatırlatma tərcihləri
        // oxumurdu). notif_type DB tərəfi 0040-da uzlaşdırıldı (SYSTEM/TOUR).
        report(SyncEvent.NotifPrefIntent(notifType = t.name, enabled = v))
    }


    /** ROL H: tədbir xatırlatması (24s / 2s əvvəl) — m4 jobs cron tetikləyir. */
    fun eventReminder(e: QoshulEvent, whenText: String) {
        notify(
            NotifType.EVENT_REMINDER,
            "Tədbir $whenText",
            "${e.title} — ${e.date}, ${e.time} · ${e.location}",
        )
        emit()
    }

}
