package az.qoshul.app.core.backend

import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.add

/**
 * SyncEvent → RPC xəritəsi (D-078-dən D-151-yə köçürülüb — xalis funksiya,
 * JVM-də test olunur; şəbəkə/client YOXDUR).
 *
 * Qayda 8 (product-spec): məbləğ/xəta serverdə YENİDƏN hesablanır — klient
 * rəqəmi güzgüdə yalnız identifikator kimi gedir (offerId, eventId...).
 * Serverin qəbulu avtoritativdir.
 */
internal fun mapEventImpl(e: SyncEvent): BackendCall? = when (e) {
    // lokal nəticələr güzgü getmir — server öz intent RPC-si daxilində
    // eyni qaydanı icra edir (double-authority OLMAZ, qayda 8)
    is SyncEvent.XpAwarded -> null
    is SyncEvent.DailyLoginIntent ->
        rpcCall("daily_login")
    is SyncEvent.SwipeIntent ->
        rpcCall("record_swipe", "p_target_id" to e.targetId, "p_interested" to e.interested)
    is SyncEvent.JoinEventIntent ->
        rpcCall("join_event", "p_event_id" to e.eventId)
    is SyncEvent.LeaveEventIntent ->
        rpcCall("leave_event", "p_event_id" to e.eventId)
    is SyncEvent.SaveEventIntent ->
        rpcCall("save_event", "p_event_id" to e.eventId)
    is SyncEvent.PrefsIntent ->
        rpcCall(
            "save_prefs",
            "p_map_visibility" to e.mapVisibility,
            "p_show_distance" to e.showDistance,
            // §9.5: UI dili (az/ru/en) — 0045-də RPC-yə əlavə olundu.
            "p_ui_lang" to e.uiLang,
        )
    is SyncEvent.CheckInIntent ->
        rpcCall(
            "check_in_event", "p_event_id" to e.eventId,
            "p_lat" to e.lat, "p_lng" to e.lng,
        )
    is SyncEvent.CreateEventIntent ->
        rpcCall(
            "create_event",
            "p_title" to e.title, "p_category" to e.category, "p_city" to e.city,
            "p_location" to e.location, "p_event_date" to e.dateIso,
            "p_event_time" to e.time, "p_capacity" to e.capacity,
            "p_description" to e.description, "p_price_azn" to e.priceAzn,
            "p_age_limit" to e.ageLimit, "p_language" to e.language,
            "p_level" to e.level, "p_format" to e.format,
            "p_approval" to e.approval, "p_recurring" to e.recurring,
            "p_lat" to e.lat, "p_lng" to e.lng, "p_venue_id" to e.venueId,
            "p_image" to e.imageKey,
            // V2 (Addım 1): media karusel — server 6 https URL-dən çoxunu süzür
            "p_media_urls" to e.mediaUrls,
            "p_video_url" to e.videoUrl.ifBlank { null },
            "p_duration_minutes" to e.durationMinutes,
        )
    is SyncEvent.PreviewSpendIntent ->
        rpcCall(
            "preview_spend", "p_venue_id" to e.venueId,
            "p_xp_amount" to e.xpAmount, "p_bill_azn" to e.billAzn,
        )
    is SyncEvent.SpendIntent ->
        rpcCall(
            "spend_venue_xp", "p_venue_id" to e.venueId,
            "p_xp_amount" to e.xpAmount, "p_bill_azn" to e.billAzn, "p_note" to e.note,
        )
    is SyncEvent.BuyCouponIntent ->
        rpcCall("buy_coupon", "p_offer_id" to e.offerId)
    is SyncEvent.GrantVenueXpIntent ->
        // F2 (audit 2026-11-14): grant_venue_xp self-grant idi →
        // finish_activity host-müəlliflik + sabit məbləğ (50/25) + idempotensiya.
        rpcCall(
            "finish_activity", "p_event_id" to e.eventId,
            "p_tagged_ids" to e.taggedIds,
        )
    is SyncEvent.XpCardIssueIntent ->
        rpcCall("issue_xp_card_nonce", "p_venue_id" to e.venueId)
    is SyncEvent.XpCardConsumeIntent ->
        rpcCall("consume_xp_card_nonce", "p_nonce" to e.nonce)
    is SyncEvent.CreateReservationIntent ->
        rpcCall(
            "create_reservation", "p_venue_id" to e.venueId,
            "p_resv_date" to e.dateIso, "p_resv_time" to e.time,
            "p_party" to e.party, "p_note" to e.note,
            // F6 (audit): M1 kupon KODU, M2 server-ID; 0004 hər ikisini qəbul edir.
            "p_coupon_code" to e.couponCode,
        )
    is SyncEvent.ConfirmReservationIntent ->
        rpcCall("confirm_reservation", "p_qr_code" to e.qrCode)
    is SyncEvent.UseReservationIntent ->
        rpcCall("use_reservation", "p_qr_code" to e.qrCode)
    is SyncEvent.CancelReservationIntent ->
        rpcCall("cancel_reservation", "p_id" to e.reservationId)
    is SyncEvent.NoShowIntent ->
        rpcCall("mark_no_show", "p_id" to e.reservationId)
    is SyncEvent.ClaimShareIntent ->
        rpcCall("claim_share", "p_share_token" to e.shareToken)
    is SyncEvent.AddReviewIntent ->
        rpcCall(
            "add_review", "p_event_id" to e.eventId,
            "p_rating" to e.rating, "p_body" to e.body,
        )
    is SyncEvent.ReportIntent ->
        rpcCall(
            "report", "p_target_type" to e.targetType,
            "p_target_profile_id" to e.targetId, "p_reason" to e.reason, "p_note" to e.note,
        )
    is SyncEvent.BlockIntent ->
        rpcCall(
            if (e.blocked) "block_user" else "unblock_user",
            "p_target_id" to e.targetId,
        )
    is SyncEvent.MessageIntent ->
        rpcCall(
            "send_message", "p_kind" to e.kind,
            "p_event_id" to e.eventId,
            "p_recipient_id" to e.personId, // UUID string; null EVENT mesajlarında JsonNull gedir
            "p_body" to e.body,
            // D-195: GROUP söhbətləri (0020 yeni qol)
            "p_group_id" to e.groupId,
        )
    is SyncEvent.InviteIntent -> rpcCall("create_invite")
    is SyncEvent.LocationUpdateIntent ->
        rpcCall("update_location", "p_lat" to e.lat, "p_lng" to e.lng)
    is SyncEvent.NotifPrefIntent ->
        rpcCall("set_notif_pref", "p_notif_type" to e.notifType, "p_enabled" to e.enabled)
    is SyncEvent.SaveProfileIntent -> rpcCall(
        "save_profile",
        "p_first_name" to e.firstName,
        "p_last_name" to e.lastName,
        "p_birth_date" to e.birthDateIso,
        "p_gender" to e.gender,
        "p_bio" to e.bio,
        "p_photo_count" to e.photoCount,
        "p_city" to e.city,
        "p_status" to e.status,
        "p_university" to e.university,
        "p_work_field" to e.workField,
        "p_languages" to e.languages,
        "p_goals" to e.goals,
        "p_personality" to e.personality?.let { p ->
            kotlinx.serialization.json.buildJsonObject { p.forEach { (k, v) -> put(k, v) } }
        },
        "p_availability" to e.availability,
        "p_group_size" to e.groupSize,
        "p_budget" to e.budget,
        "p_onboarded" to e.onboarded,
        "p_profile_completed" to e.profileCompleted,
        "p_interests" to e.interests,
        // D-196: username (nöqtə formatı: ad.soyad)
        "p_username" to e.username,
        // 0014 (Loop 27): boy/çəki (xam string: null = dəyişməz, "" = sil)
        "p_height_cm" to e.heightCm,
        "p_weight_kg" to e.weightKg,
        // V2 (Addım 1): Məqsəd Nişanı + sosial linklər (3 icazəli açar)
        "p_intent_badge" to e.intentBadge,
        "p_social_links" to e.socialLinks?.let { s ->
            kotlinx.serialization.json.buildJsonObject {
                put("instagram", s.instagram)
                put("tiktok", s.tiktok)
                put("telegram", s.telegram)
            }
        },
    )
    is SyncEvent.SetAvatarIntent -> rpcCall("set_avatar", "p_image_key" to e.imageKey)
    is SyncEvent.AddProfilePhotoIntent ->
        rpcCall("add_profile_photo", "p_image_url" to e.imageUrl)
    is SyncEvent.SetEventImageIntent ->
        rpcCall("set_event_image", "p_event_id" to e.eventId,
                "p_image_url" to e.imageUrl)
    // D-187: cover (uzun şəkil) açarı — 0016 set_cover
    is SyncEvent.SetCoverIntent -> rpcCall("set_cover", "p_image_key" to e.imageKey)
    // D-175: „Qoşa“ cavabı serverdə qurulur (assistant_reply)
    is SyncEvent.AssistantIntent ->
        rpcCall("assistant_reply", "p_query" to e.query)
    // D-179: AI seçimi skorları serverdə (recommend_events)
    is SyncEvent.RecommendEventsIntent -> rpcCall("recommend_events")
    // D-176: dostluq sorğu/cavabı serverdə
    is SyncEvent.RequestFriendIntent ->
        rpcCall("request_friend", "p_target_id" to e.personId)
    is SyncEvent.RespondFriendIntent ->
        rpcCall("respond_friend", "p_requester_id" to e.requesterId, "p_accept" to e.accept)
    // 0014 (Loop 27): dostu sil (remove_friend — hər iki istiqamət)
    is SyncEvent.RemoveFriendIntent ->
        rpcCall("remove_friend", "p_target_id" to e.personId)
    // D-178: məkan rəyi serverdə (PENDING; moderasiyadan sonra görünür)
    is SyncEvent.AddVenueReviewIntent ->
        rpcCall(
            "add_venue_review", "p_venue_id" to e.venueId,
            "p_stars" to e.stars, "p_body" to e.body,
        )
    // ═══ D-195: qrup RPC-ləri ═══
    is SyncEvent.CreateGroupIntent ->
        rpcCall(
            "create_group",
            "p_username" to e.username, "p_name" to e.name,
            "p_bio" to e.bio, "p_city" to e.city,
        )
    is SyncEvent.JoinGroupIntent ->
        rpcCall("join_group", "p_group_username" to e.groupUsername)
    is SyncEvent.LeaveGroupIntent ->
        rpcCall("leave_group", "p_group_id" to e.groupId)
    // ═══ V2 (Addım 2): ekosistem RPC-ləri ═══
    is SyncEvent.NoteSetIntent ->
        rpcCall("notes_set", "p_text" to e.text, "p_audience" to e.audience)
    is SyncEvent.SnapSendIntent ->
        rpcCall(
            "snaps_send",
            "p_media_url" to e.mediaUrl, "p_caption" to e.caption,
            "p_linked_event_id" to e.linkedEventId,
            "p_linked_venue_id" to e.linkedVenueId,
            "p_allowed_viewer_ids" to e.allowedViewerIds,
        )
    is SyncEvent.PostCreateIntent ->
        rpcCall(
            "posts_create",
            "p_content" to e.content, "p_media_urls" to e.mediaUrls,
            "p_linked_event_id" to e.linkedEventId,
            "p_linked_venue_id" to e.linkedVenueId,
        )
    is SyncEvent.PostLikeIntent ->
        rpcCall("posts_like", "p_post_id" to e.postId)
    is SyncEvent.PostReplyIntent ->
        rpcCall("posts_reply", "p_post_id" to e.postId, "p_body" to e.body)
    is SyncEvent.PostRepostIntent ->
        rpcCall("posts_repost", "p_post_id" to e.postId)
    is SyncEvent.PostBookmarkIntent ->
        rpcCall("posts_bookmark", "p_post_id" to e.postId)
    is SyncEvent.TourCreateIntent ->
        rpcCall(
            "tours_create",
            "p_title" to e.title, "p_category" to e.category,
            "p_company" to e.company, "p_description" to e.description,
            "p_route_points" to e.routePoints, "p_duration_text" to e.durationText,
            "p_start_datetime" to e.startIso,
            "p_price_azn" to e.priceAzn, "p_deposit_azn" to e.depositAzn,
            "p_included_services" to e.includedServices,
            "p_max_participants" to e.maxParticipants,
            "p_bus_type" to e.busType, "p_seat_count" to e.seatCount,
            "p_phone" to e.phone, "p_whatsapp" to e.whatsapp,
            "p_start_point" to e.startPoint,
            "p_lat" to e.lat, "p_lng" to e.lng,
        )
    is SyncEvent.TourJoinIntent ->
        rpcCall("tours_join", "p_tour_id" to e.tourId)
    is SyncEvent.TourLeaveIntent ->
        rpcCall("tours_leave", "p_tour_id" to e.tourId)
    is SyncEvent.CommunityChatJoinIntent ->
        rpcCall("community_chat_join", "p_city" to e.city)
    // V2: bələdçi salamı — parametrsiz RPC (auth.uid serverdə)
    is SyncEvent.GuideBotIntent ->
        rpcCall("guide_bot_ensure")
}

internal data class RpcCall(
    override val fn: String,
    override val params: JsonObject,
) : BackendCall

private fun rpcCall(fn: String, vararg pairs: Pair<String, Any?>): RpcCall {
    // TƏMƏL QAYDA (2026-11-29 yenidənqurma): serverdəki RPC-lərdə DEFAULT
    // arqument YOXDUR — PostgREST overload qərarını göndərilən İLK açarla
    // verir; az-açarlı çağırış tanınmayan overload axtarır və PGRST202
    // ("save_profile(p_interests)") verirdi. Buna görə null açarlar
    // ATMIR — JsonNull kimi göndərilir; body HƏMİŞƏ tam açar dəstidir.
    val obj = buildJsonObject {
        for ((k, v) in pairs) {
            when (v) {
                null -> put(k, JsonNull)
                is Number -> put(k, v)
                is Boolean -> put(k, v)
                is String -> put(k, v)
                is List<*> -> putJsonArray(k) { v.forEach { add(it.toString()) } }
                else -> put(k, v.toString())
            }
        }
    }
    return RpcCall(fn, obj)
}
