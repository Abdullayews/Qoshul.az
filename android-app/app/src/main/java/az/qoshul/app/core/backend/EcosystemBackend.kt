package az.qoshul.app.core.backend

import az.qoshul.app.core.model.CommunityPost
import az.qoshul.app.core.model.PostReply
import az.qoshul.app.core.model.SnapTrayItem
import az.qoshul.app.core.model.SnapViewResult
import az.qoshul.app.core.model.TourEco
import az.qoshul.app.core.model.TourParticipantAvatar
import az.qoshul.app.core.model.UserNote
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put

/**
 * ════════════════════════════════════════════════════════════════════
 * V2 (Addım 2) — EKOSİSTEM BACKENDİ: qeydlər, Şip-Şak, postlar, turlar
 *
 * Mənbə: docs/QOSHUL_V2_MASTER_SPEC.md (Addım 2/8) + 0035 miqrasiyası.
 * ChatBackend-in dördqatlı müdafiə dili burada da məcburidir:
 *  1. UUID QAPISI — snaps_view / posts_by_author kimi uuid parametrli
 *     RPC-lərə PLACEHOLDER id HEÇ VAXT göndərilmir (cast-xətası qapısı);
 *  2. TOTAL TRY — bütün funksiyalar runCatching; xəta kallerə çatmaz;
 *  3. HOSTILE-PARSE — hər sahə defaultlu, qeyri-string elementlər skip;
 *  4. BOŞ SIYAHI — bütün siyahı sorğuları xətada [] qaytarır (spec:
 *     „All list queries must return safe empty arrays on error“).
 * ════════════════════════════════════════════════════════════════════
 */
object EcosystemBackend {

    // ── RPC köməkçiləri (ChatBackend dili) ─────────────────────────

    private suspend fun rpc(
        fn: String,
        idempotent: Boolean = true,
        params: JsonObjectBuilder.() -> Unit = {},
    ): JsonElement? = QoshulApi.rpc(fn, buildJsonObject(params), idempotent).getOrNull()

    private suspend fun rpcArray(
        fn: String,
        idempotent: Boolean = true,
        params: JsonObjectBuilder.() -> Unit = {},
    ): List<JsonObject> =
        when (val el = rpc(fn, idempotent, params)) {
            is JsonArray -> el.mapNotNull { it as? JsonObject }
            is JsonObject -> (el["data"] as? JsonArray)?.mapNotNull { it as? JsonObject } ?: emptyList()
            else -> emptyList()
        }

    // ── Hostile-parse köməkçiləri ──────────────────────────────────

    private fun str(o: JsonObject?, k: String): String =
        (o?.get(k) as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull ?: ""

    private fun optStr(o: JsonObject?, k: String): String? =
        str(o, k).takeIf { it.isNotBlank() }

    private fun int(o: JsonObject?, k: String, dflt: Int = 0): Int =
        (o?.get(k) as? JsonPrimitive)?.intOrNull ?: dflt

    private fun bool(o: JsonObject?, k: String): Boolean =
        (o?.get(k) as? JsonPrimitive)?.booleanOrNull ?: false

    private fun strArr(o: JsonObject?, k: String): List<String> = runCatching {
        (o?.get(k) as? JsonArray)?.mapNotNull { e ->
            (e as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull?.takeIf { it.isNotBlank() }
        } ?: emptyList()
    }.getOrDefault(emptyList())

    private fun dbl(o: JsonObject?, k: String): Double? =
        (o?.get(k) as? JsonPrimitive)?.contentOrNull?.toDoubleOrNull()

    /** Server UUID formatı (placeholder id-lər üçün qapı). */
    private fun isUuid(id: String): Boolean = id.matches(Regex("^[0-9a-fA-F-]{32,36}$"))

    // ═══ QEYDLƏR (24 saatlıq status) ═══

    /** notes_tray — mənim + dostların aktiv qeydləri. */
    /**
     * V0.104.2 (0038): onlayn-presence „nəfəsi“ — app aktivlik dövründə
     * (refreshEcosystem) fire-and-forget çağırılır; profiles.last_seen_at
     * yazılır, profile_cards.last_seen_min oxunur (xəritə filtri).
     */
    suspend fun touchPresence(): Result<Unit> = runCatching {
        // Loop 62: QoshulApi qatı — presence YAZI RPC (retry YOX);
        // getOrThrow xətanı Result.failure kimi saxlayır (fire-and-forget
        // çağırış: uğursuzluq sukutla keçir, çökmə YOX).
        val _presence = QoshulApi.rpc("touch_presence", buildJsonObject { }, idempotent = false).getOrThrow()
    }

    suspend fun notesTray(): List<UserNote> = runCatching {
        rpcArray("notes_tray").map { o ->
            UserNote(
                userId = str(o, "user_id"),
                userName = str(o, "user_name"),
                userAvatar = str(o, "user_avatar"),
                text = str(o, "text"),
                audience = str(o, "audience").ifBlank { "friends" },
                expiresAtIso = str(o, "expires_at"),
            )
        }.filter { it.userId.isNotBlank() && it.text.isNotBlank() }
            .distinctBy { it.userId }
    }.getOrDefault(emptyList())

    // ═══ ŞİP-ŞAK (1x tək səfərlik foto) ═══

    /** snaps_tray — zolaq elementləri (unviewed bayrağı ilə). */
    suspend fun snapsTray(): List<SnapTrayItem> = runCatching {
        rpcArray("snaps_tray").map { o ->
            SnapTrayItem(
                id = str(o, "id"),
                senderId = str(o, "sender_id"),
                senderName = str(o, "sender_name"),
                senderAvatar = str(o, "sender_avatar"),
                caption = str(o, "caption"),
                linkedEventId = optStr(o, "linked_event_id"),
                linkedVenueId = optStr(o, "linked_venue_id"),
                unviewed = bool(o, "unviewed"),
            )
        }.filter { it.id.isNotBlank() }.distinctBy { it.id }
    }.getOrDefault(emptyList())

    /**
     * snaps_view — 1x baxış: media BİR DƏFƏ qayıdır; ikinci çağırış
     * null (ALREADY_VIEWED) — klient halqanı boz göstərir.
     */
    suspend fun viewSnap(snapId: String): SnapViewResult? = runCatching {
        if (!isUuid(snapId)) return null
        val o = rpc("snaps_view") { put("p_snap_id", snapId) } as? JsonObject
            ?: return null
        SnapViewResult(
            id = str(o, "id"),
            senderId = str(o, "sender_id"),
            senderName = str(o, "sender_name"),
            mediaUrl = str(o, "media_url"),
            caption = str(o, "caption"),
            linkedEventId = optStr(o, "linked_event_id"),
            linkedVenueId = optStr(o, "linked_venue_id"),
            expiresAtIso = str(o, "expires_at"),
        ).takeIf { it.mediaUrl.isNotBlank() }
    }.getOrNull()

    // ═══ POSTLAR (icma lenti) ═══

    /** posts_feed — son paylaşımlar (müəllif adı + MBTI + vəziyyətlərim). */
    suspend fun postsFeed(limit: Int = 20, offset: Int = 0): List<CommunityPost> = runCatching {
        rpcArray("posts_feed") {
            put("p_limit", limit)
            put("p_offset", offset)
        }.map { o ->
            CommunityPost(
                id = str(o, "id"),
                authorId = str(o, "author_id"),
                authorName = str(o, "author_name"),
                authorAvatar = str(o, "author_avatar"),
                authorUsername = str(o, "author_username"),
                authorMbti = str(o, "author_mbti"),
                contentText = str(o, "content_text"),
                mediaUrls = strArr(o, "media_urls"),
                linkedEventId = optStr(o, "linked_event_id"),
                linkedVenueId = optStr(o, "linked_venue_id"),
                likesCount = int(o, "likes_count"),
                repliesCount = int(o, "replies_count"),
                repostsCount = int(o, "reposts_count"),
                likedByMe = bool(o, "liked_by_me"),
                bookmarkedByMe = bool(o, "bookmarked_by_me"),
                createdAtIso = str(o, "created_at"),
            )
        }.filter { it.id.isNotBlank() && (it.contentText.isNotBlank() || it.mediaUrls.isNotEmpty()) }
            .distinctBy { it.id }
    }.getOrDefault(emptyList())

    /** posts_by_author — profilin „Paylaşımlar“ tabı. */
    suspend fun postsByAuthor(profileId: String): List<CommunityPost> = runCatching {
        if (!isUuid(profileId)) return emptyList()
        rpcArray("posts_by_author") { put("p_profile_id", profileId) }.map { o ->
            CommunityPost(
                id = str(o, "id"),
                authorId = profileId,
                contentText = str(o, "content_text"),
                mediaUrls = strArr(o, "media_urls"),
                linkedEventId = optStr(o, "linked_event_id"),
                linkedVenueId = optStr(o, "linked_venue_id"),
                likesCount = int(o, "likes_count"),
                repliesCount = int(o, "replies_count"),
                repostsCount = int(o, "reposts_count"),
                createdAtIso = str(o, "created_at"),
            )
        }.filter { it.id.isNotBlank() }.distinctBy { it.id }
    }.getOrDefault(emptyList())

    /** replies_by_author — profilin „Cavablar“ tabı. */
    suspend fun repliesByAuthor(profileId: String): List<PostReply> = runCatching {
        if (!isUuid(profileId)) return emptyList()
        rpcArray("replies_by_author") { put("p_profile_id", profileId) }.map { o ->
            PostReply(
                id = str(o, "id"),
                postId = str(o, "post_id"),
                authorId = profileId,
                body = str(o, "body"),
                createdAtIso = str(o, "created_at"),
            )
        }.filter { it.id.isNotBlank() }.distinctBy { it.id }
    }.getOrDefault(emptyList())

    /** replies_list — postun cavabları (reply drawer). */
    suspend fun repliesList(postId: String): List<PostReply> = runCatching {
        if (postId.isBlank()) return emptyList()
        rpcArray("replies_list") { put("p_post_id", postId) }.map { o ->
            PostReply(
                id = str(o, "id"),
                postId = postId,
                authorId = str(o, "author_id"),
                authorName = str(o, "author_name"),
                authorAvatar = str(o, "author_avatar"),
                authorUsername = str(o, "author_username"),
                body = str(o, "body"),
                createdAtIso = str(o, "created_at"),
            )
        }.filter { it.id.isNotBlank() }.distinctBy { it.id }
    }.getOrDefault(emptyList())

    // ═══ TURLAR (server ekosistemi) ═══

    /** tours_list — gələcək (+keçmiş) turlar; canlı tutum + avatarlar. */
    suspend fun tours(includePast: Boolean = false): List<TourEco> = runCatching {
        rpcArray("tours_list") { put("p_include_past", includePast) }.mapNotNull { o ->
            val id = str(o, "id")
            if (id.isBlank()) return@mapNotNull null
            TourEco(
                id = id,
                organizerId = str(o, "organizer_id"),
                organizerType = str(o, "organizer_type").ifBlank { "community_user" },
                title = str(o, "title"),
                category = str(o, "category").ifBlank { "Tur" },
                company = str(o, "company"),
                description = str(o, "description"),
                routePoints = strArr(o, "route_points"),
                durationText = str(o, "duration_text"),
                startDatetimeIso = str(o, "start_datetime"),
                priceAzn = int(o, "price_azn"),
                depositAzn = int(o, "deposit_azn"),
                includedServices = strArr(o, "included_services"),
                maxParticipants = int(o, "max_participants", 10).coerceAtLeast(2),
                busType = str(o, "bus_type"),
                seatCount = int(o, "seat_count"),
                phone = str(o, "phone"),
                whatsapp = str(o, "whatsapp"),
                startPoint = str(o, "start_point"),
                lat = dbl(o, "lat"),
                lng = dbl(o, "lng"),
                chatRoomId = str(o, "chat_room_id"),
                cancelled = bool(o, "cancelled"),
                participants = int(o, "participants"),
                participantAvatars = runCatching {
                    (o["participant_avatars"] as? JsonArray)?.mapNotNull { e ->
                        val p = e as? JsonObject ?: return@mapNotNull null
                        TourParticipantAvatar(
                            id = str(p, "id"),
                            name = str(p, "name"),
                            avatar = str(p, "avatar"),
                        )
                    } ?: emptyList()
                }.getOrDefault(emptyList()),
                past = bool(o, "past"),
                joined = bool(o, "joined"),
            )
        }
    }.getOrDefault(emptyList())
}
