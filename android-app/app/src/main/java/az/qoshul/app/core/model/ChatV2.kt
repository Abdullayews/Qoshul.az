package az.qoshul.app.core.model

/*
 * ════════════════════════════════════════════════════════════════════
 * Loop 31 (sahib direktivi 2026-12-04) — ÇAT V2 + TARİXÇƏ + REFERAL +
 * REKLAM + ANALİTİKA modelləri.
 *
 * Çatın saxlanma formatı (DB tərəfdə 0015 migrasiyası):
 * normallaşdırılmış relational strukturdur — conversations +
 * conversation_participants + chat_messages (bigint identity kursoru).
 * Klient tərəfində eyni struktur güzgü verilir: söhbət siyahısı bir
 * dəfə çəkilir, mesajlar kursorla (beforeId) səhifələnir, oxunmamış
 * sayı serverdə hesablanır (last_read_at müqayisəsi).
 * ════════════════════════════════════════════════════════════════════
 */

/** Çat v2 — bir söhbət sətri (siyahı ekranı). */
data class ChatConversation(
    val id: String,
    /** DM / EVENT / GROUP. */
    val kind: String,
    /** Başlıq: DM-də qarşı tərəfin adı, EVENT-də tədbir, GROUP-da qrup. */
    val title: String,
    /** DM-də qarşı tərəfin profil fotosu URL-i (boş → baş hərf avatarı). */
    val avatarUrl: String = "",
    /** DM-də qarşı tərəfin profil ID-si (yenidən yaz / profil üçün). */
    val otherId: String = "",
    val eventId: String? = null,
    val groupId: String? = null,
    val lastMessage: String = "",
    val lastMine: Boolean = false,
    /** ISO tarix (serverdən) — siyahıda „Bu gün 14:32“ kimi göstərilir. */
    val lastAt: String = "",
    val unread: Int = 0,
) {
    val isDm: Boolean get() = kind == "DM"
    val isEvent: Boolean get() = kind == "EVENT"
    val isGroup: Boolean get() = kind == "GROUP"
}

/** Çat mesajının göndərilmə vəziyyəti (optimistic göndəriş axını). */
enum class MsgState { SENT, PENDING, FAILED }

/** Çat v2 — bir mesaj (tarixçə səhifələməsi + optimistic göndəriş). */
data class ChatMsg(
    /** Serverdəki bigint ID; optimistic mesajlarda mənfi lokaldır. */
    val id: Long,
    val senderId: String,
    val senderName: String,
    val body: String,
    val mine: Boolean,
    /** ISO tarix. */
    val createdAt: String,
    val state: MsgState = MsgState.SENT,
) {
    val pending: Boolean get() = state == MsgState.PENDING
    val failed: Boolean get() = state == MsgState.FAILED
}

/** Ləğv edilmiş (PASS) insan — „Sənə uyğun insanlar“ tarixçəsi sətri. */
data class PassedPerson(
    val personId: String,
    val name: String,
    val city: String = "",
    val photoUrl: String = "",
    /** ISO tarix — nə vaxt ləğv edilib. */
    val passedAt: String = "",
)

/** Tarixçə kateqoriyası — bütün funksiyalar üçün vahid jurnal. */
enum class ActivityCategory(val label: String) {
    CHAT("Söhbət"),
    MATCH("İnsanlar"),
    EVENT("Tədbir"),
    COIN("Qoşul Coin"),
    RESERVATION("Rezerv"),
    COUPON("Kupon"),
    REFERRAL("Dəvət"),
    AUTH("Hesab"),
    MODERATION("Moderasiya"),
    ADS("Reklam"),
    OTHER("Digər");

    companion object {
        fun from(raw: String?): ActivityCategory =
            entries.firstOrNull { it.name == raw } ?: OTHER
    }
}

/** Tarixçə sətri — activity_log cədvəlinin klient güzgüsü. */
data class ActivityEntry(
    val id: Long,
    val category: ActivityCategory,
    val action: String,
    val entityType: String = "",
    val entityId: String = "",
    val createdAt: String = "",
)

/** Referal linki + onun iddiaları (tarixçə: kim, nə vaxt, status). */
data class ReferralLink(
    val id: String,
    val code: String,
    val createdAt: String = "",
    val claims: List<ReferralClaim> = emptyList(),
) {
    val confirmedCount: Int get() = claims.count { it.status == "CONFIRMED" }
    val pendingCount: Int get() = claims.count { it.status == "PENDING" }
    val inviteeAlreadyUsed: Boolean get() = claims.isNotEmpty()
}

/** Bir dəvət iddiası — eyni şəxs yalnız BİR dəfə linkdən istifadə edir. */
data class ReferralClaim(
    val claimId: String,
    val inviteeName: String,
    val status: String,
    val claimedAt: String = "",
    val confirmedAt: String = "",
)

/** Reklam yerləşdirmə nöqtəsi. */
enum class AdPlacement { FEED_CARD, XP_BANNER, REWARDED }

/** Ev reklamları üçün məzmun mənbəyi (partnyor təklifi / yaxınlaşan tədbir). */
data class AdItem(
    val id: String,
    val title: String,
    val subtitle: String,
    val imageUrl: String = "",
    /** Klik gedişatı: venueId / eventId (boş → klik analitikası only). */
    val targetId: String = "",
    val isVenue: Boolean = false,
)

/**
 * Reklam konfiqurasiyası — tezlik limitləri və mükafat.
 * Google Ads SONRADAN əlavə olunacaq: AdsManager-də provayder interfeysi
 * hazırdır (AdProvider), GoogleAdsProvider isə inteqrasiya nöqtəsidir.
 */
object AdsConfig {
    /** Feed-də hər neçə elementdən bir reklam kartı (minimum 6). */
    const val FEED_INTERVAL = 6
    /** Gündə maksimum feed reklam impressiyası. */
    const val FEED_DAILY_CAP = 3
    /** Baxılan reklama görə mükafat (Qoşul Coin). */
    const val REWARDED_XP = 5
    /** Gündə maksimum mükafatlı reklam. */
    const val REWARDED_DAILY_CAP = 2
}
