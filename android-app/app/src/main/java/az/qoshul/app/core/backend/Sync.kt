package az.qoshul.app.core.backend


/**
 * M1 (D-078): lokal mutasiya → server intent hadisələri.
 *
 * Semantika: hər hadisə AppEngine-də BAŞ VERMİŞ əməliyyatın güzgüsüdür;
 * [SupabaseSync] onu müvafiq RPC-yə çevirir. Server nəticəsi avtoritativdir
 * (qayda 8): məbləğ/xəta serverdə YENİDƏN hesablanır — klient rəqəmi etibar
 * edilmir. M1-də engine lokal vəziyyəti offline-cache kimi saxlayır;
 * tam server-avtoritet keçidi M2 (Rust nüvə) planındadır.
 */
sealed interface SyncEvent {

    /** award_xp tərəfindən idempotent qeyd alınan XP (lokal award uğurlu oldu). */
    data class XpAwarded(val key: String, val amount: Int, val note: String) : SyncEvent

    /** daily_login — D-073 seriya qaydası serverdə icra olunur. */
    data object DailyLoginIntent : SyncEvent

    /** record_swipe — D-074: hərəkət limitsiz; XP cap serverdə. */
    data class SwipeIntent(val targetId: String, val interested: Boolean, val matched: Boolean) : SyncEvent

    /** join_event — FULL/PAST/approval yoxlamaları serverdə. */
    data class JoinEventIntent(val eventId: String) : SyncEvent

    /** D-169: leave_event — tədbirdən çıxış serverdə (status LEFT). */
    data class LeaveEventIntent(val eventId: String) : SyncEvent

    /** D-169: save_event — saxla/sil toggle serverdə. */
    data class SaveEventIntent(val eventId: String) : SyncEvent

    /** check_in_event — B1: 200 m ST_DWithin serverdə; GPS koordinatı varsa. */
    data class CheckInIntent(val eventId: String, val lat: Double?, val lng: Double?) : SyncEvent

    /** create_event — N1: ID serverdə ULID ilə yaranır (lokalId yalnız log üçün). */
    data class CreateEventIntent(
        val localId: String, val title: String, val category: String, val city: String,
        val location: String, val dateIso: String, val time: String, val capacity: Int,
        val description: String, val priceAzn: Int?, val ageLimit: String,
        val language: String, val level: String, val format: String,
        val approval: Boolean, val recurring: String,
        val lat: Double?, val lng: Double?, val venueId: String?, val imageKey: String,
        /** V2 (Addım 1): media karusel fotoları (storage URL-ləri; maks. 6). */
        val mediaUrls: List<String> = emptyList(),
        /** V2 (Addım 1): karusel üçün qısa video URL (boş = video yoxdur). */
        val videoUrl: String = "",
        /** V2 (Addım 5): müddət (dəqiqə) — 3-lü info kartı. */
        val durationMinutes: Int = 60,
    ) : SyncEvent

    /** preview_spend — A1 typed xəta serverdə. */
    data class PreviewSpendIntent(val venueId: String, val xpAmount: Int, val billAzn: Double) : SyncEvent

    /** spend_venue_xp — B6 atomik; D-072 balans sərhədi serverdə. */
    data class SpendIntent(
        val venueId: String, val xpAmount: Int, val billAzn: Double, val note: String,
    ) : SyncEvent

    /** buy_coupon — D-072: yalnız balansda var olandan; REDD. */
    data class BuyCouponIntent(val offerId: String) : SyncEvent

    /**
     * finish_activity — L.3 təşkilatçı bitirmə axını (F2, audit 2026-11-14).
     * Köhnə grant_venue_xp self-grant idi; yeni server funksiyası host-
     * müəllifliyi, sabit məbləği (50/25) və idempotensiya açarını özü yoxlayır.
     */
    data class GrantVenueXpIntent(
        val venueId: String, val eventId: String, val taggedIds: List<String>,
    ) : SyncEvent

    /** issue_xp_card_nonce — B5: CSPRNG serverdə. */
    data class XpCardIssueIntent(val venueId: String) : SyncEvent

    /** consume_xp_card_nonce — təkistifadə serverdə. */
    data class XpCardConsumeIntent(val nonce: String) : SyncEvent

    /** create_reservation — QR/share_token serverdə yaranır (N1/N8). */
    data class CreateReservationIntent(
        val venueId: String, val dateIso: String, val time: String, val party: Int,
        val note: String, val couponCode: String?, val localId: String,
    ) : SyncEvent

    /** confirm_reservation — partnyor təsdiqi (PENDING→CONFIRMED). */
    data class ConfirmReservationIntent(val qrCode: String) : SyncEvent

    /** use_reservation — məkanda skan (CONFIRMED→USED +30 XP). */
    data class UseReservationIntent(val qrCode: String) : SyncEvent

    data class CancelReservationIntent(val reservationId: String) : SyncEvent

    /** mark_no_show — ×3 → 7 gün restrict (serverdə). */
    data class NoShowIntent(val reservationId: String) : SyncEvent

    /** claim_share — N8 "Qoşul" iddiası. */
    data class ClaimShareIntent(val shareToken: String) : SyncEvent

    /** add_review — B4: PENDING; XP yalnız moderasiyadan sonra. */
    data class AddReviewIntent(val eventId: String, val rating: Int, val body: String) : SyncEvent

    /** report — N9: 3+ müxtəlif reporter → avto-restrict. */
    data class ReportIntent(
        val targetType: String, val targetId: String, val reason: String, val note: String,
    ) : SyncEvent

    data class BlockIntent(val targetId: String, val blocked: Boolean) : SyncEvent

    /**
     * send_message — N6 rate limit + spam serverdə.
     * D-195: groupId — GROUP söhbətləri üçün (0020-də yeni qol).
     */
    data class MessageIntent(
        val kind: String, val eventId: String?, val personId: String?, val body: String,
        val groupId: String? = null,
    ) : SyncEvent

    /** create_invite — B3: XP birinci check-in-dən sonra (serverdə). */
    data object InviteIntent : SyncEvent

    /** update_location — B7 görünüş filtri bunun üzərindən. */
    data class LocationUpdateIntent(val lat: Double, val lng: Double) : SyncEvent

    /** set_notif_pref. */
    data class NotifPrefIntent(val notifType: String, val enabled: Boolean) : SyncEvent

    /**
     * save_profile (D-152) — onboarding + profil redaktə persistensiyası.
     * Bütün sahələr optional-dır: yalnız DƏYİŞƏN sahələr göndərilir;
     * null = serverdə dəyişməz. [interests] — kateqoriya SLUG-ları
     * (Taxonomy-dən: "Futbol" → "futbol"). onboarded serverdə yalnız
     * irəliləyir (geri düşməz).
     */
    data class SaveProfileIntent(
        val firstName: String? = null,
        val lastName: String? = null,
        val birthDateIso: String? = null,
        val gender: String? = null,
        val bio: String? = null,
        val photoCount: Int? = null,
        val city: String? = null,
        val status: String? = null,
        val university: String? = null,
        val workField: String? = null,
        val languages: List<String>? = null,
        val goals: List<String>? = null,
        val personality: Map<String, Int>? = null,
        val availability: List<String>? = null,
        val groupSize: String? = null,
        val budget: String? = null,
        val onboarded: Boolean? = null,
        val profileCompleted: Boolean? = null,
        val interests: List<String>? = null,
        /** D-196: username (ad.soyad nöqtə formatı; null = dəyişməz). */
        val username: String? = null,
        /**
         * 0014 (Loop 27): boy (sm) — XAM STRING kimi ötürülür: null =
         * dəyişməz, "" = açiq silmə (DB NULL), "175" = dəyər. Server
         * 120-250 aralığına clamp edir (yalnış giriş səssiz düzəlir).
         */
        val heightCm: String? = null,
        /** 0014 (Loop 27): çəki (kq) — heightCm ilə eyni semantika (30-300). */
        val weightKg: String? = null,
        /** V2 (Addım 1): Məqsəd Nişanı (3 dəyərdən biri; null = dəyişməz, "" = sil). */
        val intentBadge: String? = null,
        /** V2 (Addım 1): sosial linklər (null = dəyişməz). */
        val socialLinks: az.qoshul.app.core.model.SocialLinks? = null,
    ) : SyncEvent

    /**
     * H.1 (D-170): save_prefs — məxfilik seçimləri (map_visibility
     * EVERYONE/FRIENDS/OFF, show_distance) serverdə saxlanılır; server
     * RLS xəritə sorğularında tətbiq edir (klient süzgəci ikinci qat).
     */
    data class PrefsIntent(
        val mapVisibility: String? = null,
        val showDistance: Boolean? = null,
        /** §9.5 (Green Campus spec): UI dili (az/ru/en) — hesabda saxlanır. */
        val uiLang: String? = null,
    ) : SyncEvent

    /** set_avatar (D-152) — profil şəkli açarı. */
    data class SetAvatarIntent(val imageKey: String) : SyncEvent

    /** D-203: qalereya şəkli — add_profile_photo RPC (0010). */
    data class AddProfilePhotoIntent(val imageUrl: String) : SyncEvent

    /** D-202: tədbir şəkli — set_event_image RPC (0010). */
    data class SetEventImageIntent(val eventId: String, val imageUrl: String) : SyncEvent

    /**
     * D-187: set_cover — cover (uzun şəkil) açarı. Boş string NULL
     * yazır (0016 üçvəziyyətli clearing).
     */
    data class SetCoverIntent(val imageKey: String) : SyncEvent

    /**
     * D-175: assistant_reply — „Qoşa“ köməkçisinin sualı SERVERƏ gedir;
     * cavab (şablon mətn + [TƏDBİR] JSON) RPC-nin özündən gəlir.
     * Klient tərəfli cavab generatoru silindi.
     */
    data class AssistantIntent(val query: String) : SyncEvent

    /** D-179: recommend_events — „AI seçimi“ skorları serverdə. */
    data object RecommendEventsIntent : SyncEvent

    /** D-176: request_friend — dostluq sorğusu serverdə. */
    data class RequestFriendIntent(val personId: String) : SyncEvent

    /** D-176: respond_friend — sorğuya cavab (qəbul/rədd) serverdə. */
    data class RespondFriendIntent(val requesterId: String, val accept: Boolean) : SyncEvent

    /** 0014 (Loop 27): remove_friend — dostu sil (hər iki istiqamət). */
    data class RemoveFriendIntent(val personId: String) : SyncEvent

    /**
     * D-178: add_venue_review — məkan rəyi serverə (PENDING status,
     * moderasiyadan sonra hamıya görünür).
     */
    data class AddVenueReviewIntent(
        val venueId: String, val stars: Int, val body: String,
    ) : SyncEvent

    // ═══ D-195: QRUPLAR (eventlərdən AYRI qrup sistemi) ═══

    /** create_group — yeni qrup yarat (username alt-xətt formatı). */
    data class CreateGroupIntent(
        val username: String, val name: String, val bio: String = "", val city: String = "",
    ) : SyncEvent

    /** join_group — username ilə qrupa qoşul. */
    data class JoinGroupIntent(val groupUsername: String) : SyncEvent

    /** leave_group — qrupdan çıx. */
    data class LeaveGroupIntent(val groupId: String) : SyncEvent

    // ═══ V2 (Addım 2): TAM EKOSİSTEM — qeydlər, snaps, posts, turlar ═══

    /** V2: 24 saatlıq status qeydi yaz/yenilə (boş mətn = sil). */
    data class NoteSetIntent(val text: String, val audience: String) : SyncEvent

    /** V2: Şip-Şak foto paylaş (media URL artıq storage-dadır). */
    data class SnapSendIntent(
        val mediaUrl: String, val caption: String,
        val linkedEventId: String?, val linkedVenueId: String?,
        val allowedViewerIds: List<String>,
    ) : SyncEvent

    /** V2: İcma paylaşımı yarat (mətn + maks. 4 foto URL + bağlı obyekt). */
    data class PostCreateIntent(
        val content: String, val mediaUrls: List<String>,
        val linkedEventId: String?, val linkedVenueId: String?,
    ) : SyncEvent

    /** V2: Post bəyənməsi (toggle). */
    data class PostLikeIntent(val postId: String) : SyncEvent

    /** V2: Post cavabı (reply). */
    data class PostReplyIntent(val postId: String, val body: String) : SyncEvent

    /** V2: Repost sayğacı. */
    data class PostRepostIntent(val postId: String) : SyncEvent

    /** V2: Əlfəcin (toggle). */
    data class PostBookmarkIntent(val postId: String) : SyncEvent

    /** V2: Tur yarat (şirkət / icma) — avtomatik qrup çatı serverdə. */
    data class TourCreateIntent(
        val title: String, val category: String, val company: String,
        val description: String, val routePoints: List<String>,
        val durationText: String, val startIso: String,
        val priceAzn: Int, val depositAzn: Int,
        val includedServices: List<String>, val maxParticipants: Int,
        val busType: String, val seatCount: Int,
        val phone: String, val whatsapp: String, val startPoint: String,
        val lat: Double?, val lng: Double?,
    ) : SyncEvent

    /** V2: Tura qoşul → avtomatik „Səyahət Qrup Çatı“ üzvlüyü. */
    data class TourJoinIntent(val tourId: String) : SyncEvent

    /** V2: Turdan çıx. */
    data class TourLeaveIntent(val tourId: String) : SyncEvent

    /** V2: Şəhər icma çatına qoşul (onboarding + icma bölməsi). */
    data class CommunityChatJoinIntent(val city: String) : SyncEvent

    /** V2: „Qoshul Bələdçi“ pinli salamlama dialoqu (ilk girişdə yaranır). */
    data object GuideBotIntent : SyncEvent
}

/** Güzgü çıxışı — implementasiyalar bloklamamalı, heç vaxt atılmamalıdır. */
fun interface SyncSink {
    fun report(event: SyncEvent)
}

/**
 * D-151: SyncEvent → RPC xəritəsinin çıxış kontraktı — top-level (həm
 * [SupabaseBackend], həm MapEvent, həm JVM testləri eyni tipi görür).
 */
sealed interface BackendCall {
    val fn: String
    val params: kotlinx.serialization.json.JsonObject
}

/**
 * D-151: MOCK rejimi silindi — NoopSync yoxdur. Konfiqurasiya tam
 * olmadıqda [BackendSync.create] boş sink qaytarır (xəta describe()-da).
 */
