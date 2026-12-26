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
 * LOOP 63 (V3 Faza 6b/7): Sənə uyğun insanlar: swipe/match/dostluq — AppEngine-dən
 * ayrılıb; body-lər VERBATIM köçürülüb (davranış dəyişməz).
 */
class PeopleEngine internal constructor(c: QoshulCore) : EngineBase(c) {

    fun personById(id: String): Person? = dataSource.people.firstOrNull { it.id == id }


    // ═════════════════════════ Match (ROL D) ═════════════════════════

    /**
     * Match namizədləri: swipe edilməyib, bloklanıb YOX, məhdudlaşdırılıb YOX.
     * V2 (Addım 1, self-match bug): cari istifadəçinin ÖZ kartı da mütləq
     * süzülür (`candidate.id !== currentUser.id`) — people_for_you RPC bu
     * qayğıyı serverdə artıq edir; buradaki filter Feed karuseli və xəritə
     * pinlərinə (people siyahısı) ikinci qat kimi gəlir.
     */
    val matchCandidates: List<Person>
        get() = dataSource.people.filter { p ->
            p.id != myUserIdV &&
                !swipesV.containsKey(p.id) && !blockedV.contains(p.id) &&
                !restrictedUsersV.contains(p.id)
        }


    /**
     * ROL D: "Maraqlıyam"/"Keç". D-176 (ikinci dalğa): match qərarı SERVERDƏN
     * gəlir — record_swipe cavabındakı `matched` bayrağı. Köhnə klient
     * tərəfli `Person` proqnoz sahəsi SİLİNDİ (server avtoriteti, qayda 8).
     *
     * D-187 (sahib direktivi): „Keç“ → 30 GÜN bu insan görünmür (server
     * pəncərəsi — read_swipes/match_candidates 0016); „Maraqlanıram“
     * → kart TAM SİLİNİR (LIKE həmişə qalıcı) və söhbət açılır.
     *
     * Axın (maraq bildiriləndə): TƏK RPC — record_swipe birbaşa çağırılır
     * (ikili güzgü report() YOX — ikiqat yazma olmazdı). Cavab:
     *  • MATCHED     → optimistic match UI + XP (serverdə onsuz da hazır);
     *  • NOT_MATCHED → swipe serverdə qeyd olundu, match yoxdur — amma
     *                  kart yenə SİLİNİR və chat AÇILIR (D-187: maraq =
     *                  söhbət başlanğıcı, qarşılıqlılıq şərt deyil);
     *  • ERROR       → KART GERİ QAYIDIR (swipesV-dən silinir — istifadəçi
     *                  yenidən swipe edə bilər), xəta istifadəçiyə görünür;
     *  • OFFLINE     → server yoxdur (test engine / PLACEHOLDER) — güzgü
     *                  intent-i çıxır, match məlum deyil (false).
     */
    /** Loop 18: suspend — runBlocking(5s) main thread-i ANR həddinə qədər
     *  BLOKLAYIRDI (yavaş şəbəkədə toxunuş donması). UI scope.launch
     *  ilə çağırır; kart uçuş animasiyası + nəticə UX-u eyni qalır. */
    suspend fun swipe(personId: String, interested: Boolean): Boolean {
        if (swipesV.containsKey(personId) || blockedV.contains(personId)) return false
        // Loop 25: hər swipe başlanğıcında xəta bayrağı sıfırlanır (aşağıda)
        lastSwipeFailedV = false
        swipesV[personId] = interested
        if (!interested) {
            report(SyncEvent.SwipeIntent(personId, interested = false, matched = false))
            emit()
            return false
        }
        val p = personById(personId)
        if (p == null) {
            // D-176: naməlum ID — kartı keçmək olmaz, rollback (RPC getmir)
            swipesV.remove(personId)
            return false
        }
        when (swipeRpc(personId)) {
            SwipeOutcome.OFFLINE -> {
                // server yoxdur — yalnız güzgü intent-i (test/PLACEHOLDER)
                report(SyncEvent.SwipeIntent(personId, interested = true, matched = false))
                emit()
                return false
            }
            SwipeOutcome.ERROR -> {
                // D-176: RPC xətası — KART GERİ QAYIDIR + xəta görünür
                swipesV.remove(personId)
                lastSwipeFailedV = true
                syncErrorV = "Swipe göndərilə bilmədi — kart geri qayıtdı, yenidən cəhd et"
                emit()
                return false
            }
            SwipeOutcome.NOT_MATCHED -> {
                // D-187: maraq QEYDƏ ALINDI (kart silinir, chat açılır) —
                // qarşılıqlı match hələ yoxdur, amma söhbət açıqdır
                lastLikedPersonIdV = personId
                val _msgs = friendMessagesV.getOrPut(personId) { mutableListOf() }
                emit()
                return false
            }
            SwipeOutcome.MATCHED -> {
                // Match! → bildiriş + chat + XP (gündə max 3; serverdə də var)
                matchesV.add(personId)
                friendshipsV[personId] = "accepted"
                val _msgs = friendMessagesV.getOrPut(personId) { mutableListOf() }
                lastMatchedPersonIdV = personId
                lastLikedPersonIdV = personId
                notify(
                    NotifType.MATCH,
                    "Yeni match: ${p.fullName}",
                    "Qarşılıqlı maraq yarandı — söhbəti başlat!",
                )
                val today = now().toLocalDate()
                if (matchXpDay != today) {
                    matchXpDay = today
                    matchXpToday = 0
                }
                if (matchXpToday < XpRules.MATCH_XP_DAILY_CAP) {
                    matchXpToday++
                    award("match-$personId", XpRules.MATCH_XP)
                }
                emit()
                return true
            }
        }
    }


    /** Loop 25: son swipe RPC xətası (PeopleScreen/MatchScreen oxuyur). */
    val lastSwipeFailed: Boolean get() = lastSwipeFailedV


    /** D-187: son maraq bildirilən şəxs (match olsun-olmasın) — UI keçidi üçün. */
    fun consumeLastLiked(): String? {
        val v = lastLikedPersonIdV
        lastLikedPersonIdV = null
        return v
    }


    /**
     * D-176: swipe RPC — record_swipe birbaşa (sinxron, timeout qorumalı).
     * Match dialoqu kart uçuş animasiyası ilə birgə açılmalıdır (UX qərarı);
     * RPC xətası/timeout → ERROR (kart geri qayıdır). Test engine-lər
     * (scope=null / konfiqurasiyasız) → OFFLINE (güzgü report() gedir).
     * [swipeOutcomeOverride] — testlər nəticəni inyeksiya edir (SwipeServerTest).
     */
    internal var swipeOutcomeOverride: ((personId: String) -> SwipeOutcome)? = null


    internal suspend fun swipeRpc(personId: String): SwipeOutcome {
        swipeOutcomeOverride?.let { return it(personId) }
        if (scope == null) return SwipeOutcome.OFFLINE
        if (!az.qoshul.app.core.backend.BackendConfig.isConfigured) return SwipeOutcome.OFFLINE
        if (az.qoshul.app.core.backend.SupabaseBackend.client == null) return SwipeOutcome.OFFLINE
        val call = az.qoshul.app.core.backend.SupabaseSync.mapEvent(
            SyncEvent.SwipeIntent(personId, interested = true, matched = false),
        ) ?: return SwipeOutcome.ERROR
        // Loop 25 (Android offline-first sənədi — "retry with backoff"):
        // əvvəl TƏK cəhd idi — keçici şəbəkə flutter-i (QR/MTU/DNS) birbaşa
        // ERROR verib kartı geri qaytarırdı. İndi ERROR halında 1 retry
        // (300ms backoff); biznes cavabı (MATCHED/NOT_MATCHED) alınan kimi
        // dayanır (record_swipe idempotentdir — (swiper,target) unikal).
        var last: SwipeOutcome = SwipeOutcome.ERROR
        repeat(2) { attempt ->
            if (attempt == 1) kotlinx.coroutines.delay(300)
            last = kotlinx.coroutines.withTimeoutOrNull(SWIPE_RPC_TIMEOUT_MS) {
                val r = az.qoshul.app.core.backend.SupabaseBackend.rpcNow(call).getOrNull()
                // record_swipe → [{"matched": true, "awarded_xp": true}]
                val arr = r as? kotlinx.serialization.json.JsonArray
                val obj = arr?.firstOrNull() as? kotlinx.serialization.json.JsonObject
                val prim = obj?.get("matched") as? kotlinx.serialization.json.JsonPrimitive
                when (prim?.content) {
                    "true" -> SwipeOutcome.MATCHED
                    "false" -> SwipeOutcome.NOT_MATCHED
                    else -> SwipeOutcome.ERROR
                }
            } ?: SwipeOutcome.ERROR // timeout
            if (last != SwipeOutcome.ERROR) return last
        }
        return last
    }

    /** D-176: swipe RPC gözləmə həddi (kart animasiyası ~300ms; ANR qoruması). */
    private companion object {
        const val SWIPE_RPC_TIMEOUT_MS = 5000L
    }


    /** D-176: son server-təsdiqli match ID-si (MatchScreen dialoqu açır). */
    fun consumeLastMatch(): String? {
        val v = lastMatchedPersonIdV
        lastMatchedPersonIdV = null
        return v
    }


    // ═════════════════════════ Moderasiya (ROL I) ═════════════════════════

    /** ROL I: blok — qarşılıqlı görünməzlik, chat bağlanır. */
    fun blockUser(personId: String) {
        report(SyncEvent.BlockIntent(personId, blocked = true))
        blockedV.add(personId)
        friendshipsV.remove(personId)
        friendMessagesV.remove(personId)
        matchesV.remove(personId)
        emit()
    }


    /**
     * D-151 (master-spec bölmə 3): unmatch — uyğunluğu ləğv edir. Profil
     * aktiv matçlar və təkliflər siyahısından dərhal silinir (StateFlow
     * real-vaxt yenilənmə), blok siyahısına DÜŞMÜR (yumşaq ləğv).
     */
    fun unmatch(personId: String) {
        matchesV.remove(personId)
        friendshipsV.remove(personId)
        friendMessagesV.remove(personId)
        swipesV[personId] = false
        emit()
    }


    fun unblockUser(personId: String) {
        report(SyncEvent.BlockIntent(personId, blocked = false))
        blockedV.remove(personId)
        emit()
    }


    /** ROL I: report — eyni istifadəçiyə 3+ → avtomatik məhdudlaşdırma. */
    fun reportUser(personId: String, reason: String, note: String = "") {
        report(SyncEvent.ReportIntent("USER", personId, reason, note))
        reportsV.add(
            ReportEntry(
                targetType = "user", targetId = personId,
                reason = reason, note = note, at = now(),
            )
        )
        val count = (reportCountsV[personId] ?: 0) + 1
        reportCountsV[personId] = count
        if (count >= 3 && !restrictedUsersV.contains(personId)) {
            restrictedUsersV.add(personId)
        }
        emit()
    }


    // ═════════════ D-187: maraq bildirilən insanlar (chat siyahısı) ═════════════

    /**
     * D-187 (sahib direktivi: „maraqlanıram dedikdə onunla chat açılmalıdır
     * (chat açıldıqda tam o siyahıdan sil ki chatı olan insanı yenidən
     * görməsin)“): MARAQ BİLDİRİLMİŞ insanlar — kəşf dəstindən silinmiş,
     * Söhbətlər tabında göstərilir. Match olsun-olmasın: maraq = açıq
     * söhbət kanalı (LIKE serverdə qalıcıdır — read_swipes həmişə
     * qaytarır, kart bir daha geri gəlmir).
     */
    val likedPeople: List<Person>
        get() = dataSource.people.filter { p ->
            swipesV[p.id] == true && !blockedV.contains(p.id)
        }


    // ═══════════ Loop 31: LƏĞV EDİLMİŞLƏR TARİXÇƏSİ + YENİDƏN YAZ ═══════════

    /** „Sənə uyğun insanlar“ — ləğv etdiklərinin tarixçəsi (serverdən).
     *  Loop 38: ChatBackend.passHistory — uuid/dekup/hostile qorumalı. */
    fun refreshPassedHistory() {
        val s = scope ?: return
        s.launch {
            val list = az.qoshul.app.core.backend.ChatBackend.passHistory()
            passedHistoryV.clear()
            passedHistoryV.addAll(list)
            emit()
        }
    }


    /**
     * „Yenidən yaz“ — ləğv edilmiş insana yenidən yazma.
     *
     * Loop 38 (crash fix — sahib direktivi: „yenidən yaz dedikdə proqramın
     * çökməsi problemini düzəlt“): gövdə TOTAL-TRY; server axını (0020
     * recontact_person) LIKE yazır + DM söhbətini YARADIR və REAL
     * conversation_id qaytarır — placeholder „dm-{id}“ heç bir uuid-RPC-yə
     * düşmür (Loop 31/33 çökmə siniflərinin kök səbəbi). Yeni axın:
     *   1) lokal güzgülər (swipe LIKE, tarixçə, analitika) — runCatching;
     *   2) placeholder-siz mövcud söhbət açılır (yoxdursa placeholder);
     *   3) recontact RPC → REAL id → placeholder dərhal əvəz olunur.
     */
    fun recontactPerson(personId: String, name: String = "Söhbət") {
        val _r1 = runCatching {
            swipesV[personId] = true
            logActivity(ActivityCategory.MATCH, "Yenidən yazıldı", "person", personId)
            Analytics.track("recontact")
        }
        emit()
        g.chat.openDmWith(personId, name)
        val s = scope ?: return
        s.launch {
            val _r2 = runCatching {
                val r = az.qoshul.app.core.backend.ChatBackend.recontact(personId)
                if (r.ok && r.conversationId.isNotBlank()) {
                    g.chat.swapConversationId("dm-$personId", r.conversationId, r.title.ifBlank { name })
                }
            }
        }
    }


    // — insanlar —
    /**
     * D-176: dostluq sorğusu SERVERƏ gedir (request_friend). Optimistic
     * „sent“ statusu — RPC xətasında reportFailure rollback edir və
     * refreshFromServer server həqiqətini qaytarır.
     */
    fun requestFriend(personId: String) {
        friendshipsV[personId] = "sent"
        // 0014 (Loop 27): ilk dostluq sorğusu +20 — server request_friend
        // RPC-də eyni açarla verir; award() idempotent optimistic güzgüdür.
        award("first-friend", XpRules.FIRST_FRIEND_XP)
        emit()
        report(SyncEvent.RequestFriendIntent(personId))
    }


    /**
     * D-176: gələn sorğuya cavab SERVERƏ gedir (respond_friend).
     * [accept]=true → „accepted“, əks halda sorğu silinir.
     */
    fun acceptFriend(personId: String, accept: Boolean = true) {
        if (accept) {
            friendshipsV[personId] = "accepted"
        } else {
            friendshipsV.remove(personId)
        }
        emit()
        report(SyncEvent.RespondFriendIntent(personId, accept))
    }


    /**
     * 0014 (Loop 27): dostu sil (remove_friend RPC). Hər iki istiqamətdə
     * ləğv olunur — istər mən sorğu göndərmişəm, istərsə mənə gəlib.
     * Optimistic silmə — RPC xətasında refreshFromServer bərpa edir.
     */
    fun removeFriend(personId: String) {
        friendshipsV.remove(personId)
        emit()
        report(SyncEvent.RemoveFriendIntent(personId))
    }


    val acceptedFriends: List<Person>
        get() = dataSource.people.filter { p ->
            friendshipsV[p.id] == "accepted" && !blockedV.contains(p.id) &&
                !restrictedUsersV.contains(p.id)
        }


    /** D-176: record_swipe RPC nəticəsi. */
    enum class SwipeOutcome { MATCHED, NOT_MATCHED, ERROR, OFFLINE }

}
