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
 * LOOP 63 (V3 Faza 6b/7): AI köməkçi — AppEngine-dən
 * ayrılıb; body-lər VERBATIM köçürülüb (davranış dəyişməz).
 */
class AssistantEngine internal constructor(c: QoshulCore) : EngineBase(c) {


    /** Test köməkçisi: ləngimiş cavabların gözlənilməməsi üçün (keçidlilik). */
    fun deliverPendingReplies() {
        replyJobs.forEach { it.cancel() }
        replyJobs.clear()
    }


    // ═════════════════════════ Assistant (server axını, D-175) ═════════════════════════


    /**
     * Loop 77 (sahib direktivi: „qoşa ai ilk olaraq salam x şəxsi deməlidir“):
     * Qoşa birbaşa „Salam, X!“ ilə başlayır — ilk mesajı istifadəçi YAZMIR.
     * Yalnız bir dəfə (boş chatda) göndərilir; ad boşdursa „Salam!“.
     */
    fun greetQosha() {
        if (assistantMsgsV.isNotEmpty() || assistantBusyV) return
        val name = c.firstNameV.trim().replaceFirstChar { it.uppercase() }
        val hello = if (name.isBlank()) "Salam! Sənə necə kömək edə bilərəm?"
            else "Salam, $name! Nə kəşf edək bu gün?"
        assistantMsgsV.add(ChatMessage("Qoşa", hello))
        emit()
    }
    /**
     * D-175 (ikinci dalğa): „Qoşa“ köməkçisi — cavab SERVERDƏN gəlir.
     * D-187 (sahib direktivi: „sistemdə Gemini API məntiqi əlavə et“):
     * BİRİNCİL yol M4 `/ai/chat` Gemini PROKSİDİR (açar ai_api_keys
     * cədvəlində — klientə heç vaxt düşmür; Gemini API açarı M4-dən
     * istifadə olunur). M4 cavab verməsə (endpoint yoxdur / xəta),
     * KÖHNE assistant_reply RPC-yə qayıdış (fallback) — funksionallıq
     * heç vaxt tam sönük qalmır.
     *
     * Axın: sual → optimistic „Sən“ mesajı + busy → M4 POST /ai/chat
     * (Bearer = Supabase ANON; M4 JWT-ni doğrulayır) → cavab gələndə
     * mesaj əlavə olunur. Xətada: fallback RPC → o da alınmadısa xəta kartı.
     */
    fun sendAssistant(text: String) {
        if (text.isBlank() || assistantBusyV) return
        assistantMsgsV.add(ChatMessage("Sən", text.trim(), mine = true))
        assistantBusyV = true
        assistantErrorV = ""
        emit()

        val s = scope
        if (s == null ||
            !az.qoshul.app.core.backend.BackendConfig.isConfigured ||
            az.qoshul.app.core.backend.SupabaseBackend.client == null
        ) {
            // Server yoxdur — köməkçi xəta kartı (uydurma cavab YOX)
            assistantBusyV = false
            assistantErrorV = "Köməkçi serverə qoşula bilmədi — internet bağlantını yoxla"
            emit()
            return
        }
        assistantJob?.cancel()
        assistantJob = s.launch {
            // 1) Gemini (M4 /ai/chat) — D-187
            var reply = try {
                az.qoshul.app.core.backend.GeminiClient.chat(text.trim())
            } catch (t: Throwable) {
                az.qoshul.app.core.safety.Safety.onCaught?.invoke("assistant-gemini", t)
                ""
            }
            // 2) Fallback: köhnə server RPC (assistant_reply)
            if (reply.isBlank()) {
                reply = try {
                    val call = az.qoshul.app.core.backend.SupabaseSync.mapEvent(
                        SyncEvent.AssistantIntent(text.trim()),
                    )
                    if (call == null) "" else {
                        val r = az.qoshul.app.core.backend.SupabaseBackend.rpcNow(call).getOrNull()
                        // assistant_reply → "cavab mətni" (skalar string)
                        (r as? kotlinx.serialization.json.JsonPrimitive)?.content ?: ""
                    }
                } catch (t: Throwable) {
                    az.qoshul.app.core.safety.Safety.onCaught?.invoke("assistant-rpc", t)
                    ""
                }
            }
            if (reply.isBlank()) {
                assistantErrorV = "Cavab alınmadı — bir azdan yenidən yaz"
                az.qoshul.app.core.safety.Safety.onCaught?.invoke(
                    "assistant",
                    IllegalStateException("Gemini və fallback RPC boş cavab"),
                )
            } else {
                assistantMsgsV.add(ChatMessage("Qoşa", reply))
            }
            assistantBusyV = false
            emit()
        }
    }


    /**
     * „AI ilə seç“ (Sənin üçün) — D-179 (ikinci dalğa): skor SERVERDƏN
     * gəlir (recommend_events → aiScoresV; applyServerData yazır).
     * RPC yoxdursa / xəta verərsə aiScoresV=null → BOŞ siyahı qayıdır →
     * „AI seçimi“ zolağı GİZLƏDİLİR (klient tərəfli 2-bit skor SİLİNDİ).
     * Səbəb izahları server skoruna görə: 2 = maraq uyğunluğu, 1 = yer az.
     */
    fun aiRecommendations(): List<Pair<QoshulEvent, String>> {
        val scores = aiScoresV ?: return emptyList()
        return g.events.cityEvents
            .mapNotNull { e -> scores[e.id]?.let { e to it } }
            .sortedByDescending { it.second }
            .take(3)
            .map { (e, score) ->
                e to when {
                    score >= 2 -> "Profilindəki maraqlarına uyğundur."
                    score == 1 -> "Yerlər az qalıb — tez qoşul."
                    else -> "Yeni başlayanlar üçün uyğun səviyyə."
                }
            }
    }

}
