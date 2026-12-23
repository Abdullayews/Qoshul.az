package az.qoshul.app.core.model

/**
 * V2 EKOSİSTEM MODELLƏRİ — Addım 2 (docs/QOSHUL_V2_MASTER_SPEC.md).
 *
 * Strongly-typed interfeyslər (spec: „Export all interfaces from a central
 * types/ecosystem file“): Şip-Şak snaps, 24 saatlıq qeydlər, icma
 * paylaşımları, Coin əməliyyatları və server turları. SQL tərəfi:
 * 0035_v2_ecosystem.sql (RLS + RPC qaydaları ilə).
 *
 * Qayda: bütün siyahı sorğuları xətada BOŞ siyahı qaytarır — handle
 * olunmamış exception YOX (spec: „safe empty arrays on error“).
 */

/** 24 saatlıq status qeydi (user_notes) — zolaqdakı bulud balonu. */
data class UserNote(
    val userId: String,
    val userName: String,
    val userAvatar: String = "",
    val text: String,
    val audience: String = "friends",
    val expiresAtIso: String = "",
) {
    val isMine: Boolean get() = false // klient öz ID-si ilə müqayisə edir
}

/** Şip-Şak zolaq elementi (snaps_tray) — 1x halqa vəziyyəti ilə. */
data class SnapTrayItem(
    val id: String,
    val senderId: String,
    val senderName: String,
    val senderAvatar: String = "",
    val caption: String = "",
    val linkedEventId: String? = null,
    val linkedVenueId: String? = null,
    /** true = hələ baxılmayıb (canlı zümrüd-narıncı halqa); false = boz. */
    val unviewed: Boolean = false,
)

/** snaps_view cavabı — media yalnız BİR dəfə qayıdır (1x semantikası). */
data class SnapViewResult(
    val id: String,
    val senderId: String,
    val senderName: String,
    val mediaUrl: String,
    val caption: String = "",
    val linkedEventId: String? = null,
    val linkedVenueId: String? = null,
    val expiresAtIso: String = "",
)

/** İcma paylaşımı (community_posts) — „Paylaşımlar“ lenti. */
data class CommunityPost(
    val id: String,
    val authorId: String,
    val authorName: String = "",
    val authorAvatar: String = "",
    val authorUsername: String = "",
    /** 16Personalities tip etiketi (məs. „ENFJ“) — kart başlığında. */
    val authorMbti: String = "",
    val contentText: String,
    val mediaUrls: List<String> = emptyList(),
    val linkedEventId: String? = null,
    val linkedVenueId: String? = null,
    val likesCount: Int = 0,
    val repliesCount: Int = 0,
    val repostsCount: Int = 0,
    val likedByMe: Boolean = false,
    val bookmarkedByMe: Boolean = false,
    val createdAtIso: String = "",
) {
    /** Bağlı tədbir/məkan həbi üçün klient tərəfli lookup açarı. */
    val hasLink: Boolean get() = linkedEventId != null || linkedVenueId != null
}

/** Post cavabı (community_post_replies). */
data class PostReply(
    val id: String,
    val postId: String,
    val authorId: String,
    val authorName: String = "",
    val authorAvatar: String = "",
    val authorUsername: String = "",
    val body: String,
    val createdAtIso: String = "",
)

/** Coin əməliyyatı (coin_transactions view — xp_events üstündən). */
data class CoinTransaction(
    val id: String,
    val amount: Int,
    val actionType: String,
    val description: String = "",
    val createdAtIso: String = "",
)

/**
 * Server turu (tours + tour_participants) — V2 tur kartı üçün canlı
 * tutum + iştirakçı avatarları daşıyır (əsas Tour modelindən fərqli
 * olaraq real server mənbəsidir; Loop 30 klient modeli UI-da qalır).
 */
data class TourEco(
    val id: String,
    val organizerId: String,
    val organizerType: String = "community_user",
    val title: String,
    val category: String = "Tur",
    val company: String = "",
    val description: String = "",
    /** Marşrut etiketi üçün: „Bakı“ → „Şəki“ → „Qax“. */
    val routePoints: List<String> = emptyList(),
    val durationText: String = "",
    val startDatetimeIso: String = "",
    val priceAzn: Int = 0,
    val depositAzn: Int = 0,
    val includedServices: List<String> = emptyList(),
    val maxParticipants: Int = 10,
    val busType: String = "",
    val seatCount: Int = 0,
    val phone: String = "",
    val whatsapp: String = "",
    val startPoint: String = "",
    val lat: Double? = null,
    val lng: Double? = null,
    val chatRoomId: String = "",
    val cancelled: Boolean = false,
    val participants: Int = 0,
    /** İlk 5 iştirakçının ad+avatarı (kart avatar stack üçün). */
    val participantAvatars: List<TourParticipantAvatar> = emptyList(),
    val past: Boolean = false,
    val joined: Boolean = false,
) {
    val spotsLeft: Int get() = (maxParticipants - participants).coerceAtLeast(0)
    val isFull: Boolean get() = participants >= maxParticipants

    /** Spec: marşrut həbi — „Bakı → Şəki → Qax“. */
    val routePill: String get() = routePoints.joinToString(" → ")
}

/** Tur iştirakçısı avatarı (ad + avatar). */
data class TourParticipantAvatar(
    val id: String,
    val name: String,
    val avatar: String = "",
)
