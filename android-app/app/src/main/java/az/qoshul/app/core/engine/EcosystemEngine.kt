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
 * LOOP 63 (V3 Faza 6b/7): ekosistem: qeydlər/snaps/paylaşımlar/icma turları — AppEngine-dən
 * ayrılıb; body-lər VERBATIM köçürülüb (davranış dəyişməz).
 */
class EcosystemEngine internal constructor(c: QoshulCore) : EngineBase(c) {


    // ═══════════════ V2 (Addım 2): EKOSİSTEM AXINLARI ═══════════════

    /**
     * V2: qeydlər + Şip-Şak zolağı + icma postları + server turları —
     * hər refresh-də paralel yüklənir. Hər blok ayrıca runCatching:
     * biri xəta verəndə digərləri gəlir (qayda: boş siyahı = xəta yox).
     */
    fun refreshEcosystem() {
        val s = scope ?: return
        if (!az.qoshul.app.core.backend.BackendConfig.isConfigured) return
        s.launch {
            kotlinx.coroutines.coroutineScope {
                // V0.104.2 (0038): aktivlik „nəfəsi“ — bu yeniləmənin ÖZÜ də
                // presence yazır (onlaynlıq = son 15 dəqiqədə aktivlik)
                launch {
                    val _r1 = runCatching {
                        az.qoshul.app.core.backend.EcosystemBackend.touchPresence()
                    }
                }
                val notesD = async {
                    runCatching {
                        az.qoshul.app.core.backend.EcosystemBackend.notesTray()
                    }.getOrDefault(emptyList())
                }
                val snapsD = async {
                    runCatching {
                        az.qoshul.app.core.backend.EcosystemBackend.snapsTray()
                    }.getOrDefault(emptyList())
                }
                val postsD = async {
                    runCatching {
                        az.qoshul.app.core.backend.EcosystemBackend.postsFeed(20)
                    }.getOrDefault(emptyList())
                }
                val toursD = async {
                    runCatching {
                        az.qoshul.app.core.backend.EcosystemBackend.tours()
                    }.getOrDefault(emptyList())
                }
                val notes = notesD.await()
                myNoteV = notes.firstOrNull { it.userId == myUserIdV }
                snapTrayV.clear()
                snapTrayV.addAll(snapsD.await())
                communityPostsV.clear()
                communityPostsV.addAll(postsD.await())
                toursEcoV.clear()
                toursEcoV.addAll(toursD.await())
                emit()
            }
        }
    }


    /** V2: 24 saatlıq qeyd yaz/yenilə (boş = sil) + zolağı yenilə. */
    fun setNote(text: String, audience: String = "friends") {
        val v = text.trim().take(60)
        myNoteV = if (v.isBlank()) null else az.qoshul.app.core.model.UserNote(
            userId = myUserIdV, userName = profileNameV, text = v, audience = audience,
        )
        emit()
        report(SyncEvent.NoteSetIntent(text = v, audience = audience))
        scope?.launch {
            kotlinx.coroutines.delay(400)
            refreshEcosystem()
        }
    }


    /**
     * V2: Şip-Şak paylaş (media URL storage-də hazır — UI öncə yükləyir).
     * +15 Coin serverdə (günün ilki — snaps_send daxilində idempotent).
     */
    fun sendSnap(mediaUrl: String, caption: String, linkedEventId: String?,
                  linkedVenueId: String?, allowedViewerIds: List<String>) {
        if (mediaUrl.isBlank() || allowedViewerIds.isEmpty()) return
        report(
            SyncEvent.SnapSendIntent(
                mediaUrl = mediaUrl, caption = caption.trim().take(80),
                linkedEventId = linkedEventId, linkedVenueId = linkedVenueId,
                allowedViewerIds = allowedViewerIds,
            ),
        )
        scope?.launch {
            kotlinx.coroutines.delay(500)
            refreshEcosystem()
        }
    }


    /**
     * V2: 1x baxış — media yalnız ilk çağırışda qayıdır (server
     * viewed_by yazır); sonra həmişə null. UI zolağı dərhal bozaldır.
     */
    suspend fun viewSnap(snapId: String): az.qoshul.app.core.model.SnapViewResult? {
        val res = az.qoshul.app.core.backend.EcosystemBackend.viewSnap(snapId)
        if (res != null) {
            snapTrayV.replaceAll { t ->
                if (t.id == snapId) t.copy(unviewed = false) else t
            }
            emit()
        }
        return res
    }


    /** V2: icma paylaşımı yarat (mətn + maks. 4 foto + bağlı obyekt). */
    fun createPost(content: String, mediaUrls: List<String>,
                   linkedEventId: String? = null, linkedVenueId: String? = null) {
        val text = content.trim().take(2000)
        if (text.isBlank() && mediaUrls.isEmpty()) return
        report(
            SyncEvent.PostCreateIntent(
                content = text, mediaUrls = mediaUrls.take(4),
                linkedEventId = linkedEventId, linkedVenueId = linkedVenueId,
            ),
        )
        scope?.launch {
            kotlinx.coroutines.delay(500)
            refreshEcosystem()
        }
    }


    /** V2: bəyən toggle — optimistic, sonra server. */
    fun likePost(postId: String) {
        communityPostsV.replaceAll { p ->
            if (p.id == postId) p.copy(
                likedByMe = !p.likedByMe,
                likesCount = (p.likesCount + if (p.likedByMe) -1 else 1).coerceAtLeast(0),
            ) else p
        }
        emit()
        report(SyncEvent.PostLikeIntent(postId))
    }


    /** V2: cavab yaz (optimistic say + server). */
    fun replyPost(postId: String, body: String) {
        val v = body.trim().take(1000)
        if (v.isBlank()) return
        communityPostsV.replaceAll { p ->
            if (p.id == postId) p.copy(repliesCount = p.repliesCount + 1) else p
        }
        emit()
        report(SyncEvent.PostReplyIntent(postId, v))
    }


    /** V2: repost sayğacı. */
    fun repostPost(postId: String) {
        communityPostsV.replaceAll { p ->
            if (p.id == postId) p.copy(repostsCount = p.repostsCount + 1) else p
        }
        emit()
        report(SyncEvent.PostRepostIntent(postId))
    }


    /** V2: əlfəcin toggle — optimistic, sonra server. */
    fun bookmarkPost(postId: String) {
        communityPostsV.replaceAll { p ->
            if (p.id == postId) p.copy(bookmarkedByMe = !p.bookmarkedByMe) else p
        }
        emit()
        report(SyncEvent.PostBookmarkIntent(postId))
    }


    /** V2: şəhər icma çatına qoşul (onboarding tamamlananda çağırılır). */
    fun communityChatJoin(city: String) {
        if (city.isBlank()) return
        report(SyncEvent.CommunityChatJoinIntent(city))
        scope?.launch {
            kotlinx.coroutines.delay(500)
            g.chat.refreshConversations()
        }
    }

}
