# QOSHUL V3 — DOMAIN SPEC (Köhnə məntiqin tam kataloqu)

> Məqsəd (istifadəçi direktivi, 2026-12-11): „funksiyaların məntiqini başa düşüb
> yadda saxla, amma hərşeyi sıfırdan yarat — Instagram/TikTok server və app
> məntiqi ilə“. BU SƏNƏD köhnə sistemin FUNKSİONAL BİLGİSİDİR — V3-də dəyişməyən
> DÖMEN QAYDALARI burada yaşayır. Implementasiya (RPC adları, sxemlər) dəyişə
> bilər, DÖMEN dəyişmir.

## 1. Kimlik və Profil
- **Giriş:** Google IDToken (Credential Manager) → GoTrue `signInWith(IDToken)`;
  e-poçt sessiya ilə UYĞUN OLMALIDIR (uyğunsuzluq → xəta). Sessiya SharedPreferences
  (SettingsSessionManager); REUSE_INTERVAL=60 (V0.98 update-logout fix).
- **Onboarding mərhələləri:** ad/soyad → şəhər/status(student/işçi/azad) → dil
  qrupu/peşə → maraqlar (user_interests) → niyyət nişanı (intentBadge).
  `onboarded=true` serverdə (D-152) — restart-da itmir.
- **Profil sahələri:** bio, şəkil sayı (≤6), avatar (`set_avatar`), cover
  (`set_cover`), boy/çəki, groupSize, büdcə, dillər, hədəflər, universitet,
  iş sahəsi, mövcudluq, xəritə görünürlüyü, məsafə göstər.
- **Səviyyə sistemi:** XP rankMax [100,300,700,1500,3000] → adlar
  [Yeni Başlayan, Kəşfiyyatçı, Səyyah, Mütəxəssis, Usta, Əfsanə];
  `pct==100 ⟺ toNext==0` (A4 invariantı). `daily_login` → streak + XP.
- **Hesab silmə:** `delete_account` → 14g DONDURMA (restricted_until +
  deletion_scheduled_at), hər giriş ləğv edir, sonra job qalıcı silir.
  `cancel_account_deletion` geri qaytarır.

## 2. Axın / Cəmiyyət (Feed) — IG/TikTok modeli ilə V3-də YENİDƏN
- **Post:** mətn + media (jsonb massiv, ≤6 şəkil, ilk şəkil cover) + linked
  event/venue. Müəllif: ad, avatar, username.
- **Əməliyyatlar:** like (toggle, idempotent), reply (şərh), repost, bookmark
  (toggle). `posts_by_author`, `replies_by_author`, `replies_list`.
- **Köhnə pagination:** OFFSET (V3-də → KEYSET CURSOR).
- **Reyting:** vaxt sıralı (yeni əvvəl); trend sonrası.

## 3. Şip-Şak (Snaps) — 24 saatlıq stories
- `snaps_send` → media_url + caption + linked event/venue + allowed_viewer_ids;
  **24 saat** sonra expire (job təmizləyir).
- `snaps_tray` → görə bildiyim snap-lar (sender + görünməmiş halqa).
- `snaps_view` → viewed_by jsonb-ə yazılır; göndərən kimin gördüyünü bilir.
- Şəkil: kəs (crop) → Storage → URL.

## 4. 24s Qeydlər (Notes) — status zolağı
- `notes_set` (user_id, user_name, user_avatar, text, audience: friends/close_friends)
  → `notes_tray` dostlardan gələn qeydlər; 24s expire. Görünüş: profil/baş sətir.

## 5. Tədbirlər
- **Həyat dövrü:** create (təşkilatçı) → PENDING moderasiya → APPROVED →
  keçmiş. FULL → gözləmə siyahısı (waitlist) → approval.
- **İştirak:** join/leave, save (bookmark), check-in (QR: təşkilatçı skaner
  edir `qr_verify`), rəy (1-5 ulduz, APPROVED olunca XP).
- **Tövsiyə:** `recommend_events` (AI/marafon maraqlar üzrə), `events_participants_preview`.
- **Moderasiya:** `report`, `moderation_queue`, `moderate_review`.

## 6. Məkanlar və Partnyorlar
- `venues_nearby` (lokal + radius), venue slots (saatlar), rəylər (1-5 ulduz),
  kateqoriyalar. Şirkət müraciəti (AdminApply) → kod → PIN → admin paneli.
- **Rezervasiya:** create (tarix/saat/party/note) → PENDING → CONFIRMED (partnyor)
  → USED/NO_SHOW/CANCELLED/REJECTED; 24s/2s əvvəl xatırlatma (M4 push);
  QR ilə təsdiq; „mənim üçün təmizlə“ watermark.
- **Venue XP:** iştirak → XP balans (grant_venue_xp); `preview_spend` →
  `spend_venue_xp` (kupon endirimi kimi xərclə); XP kartı: nonce issue/consume
  (offline təsdiqləmə).

## 7. Kuponlar və Təkliflər
- `buy_coupon` (offer_id) → kod yaranır (ACTIVE); `claim_share` (dost payı);
  expire job; partnyor `adminMarkCouponUsed`. Qoşul Coin balansı + endirimlər.

## 8. Çat
- DM + event çatı + community çatı (`community_chat_join`).
- `chat_ensure_conversation` (dm-{id} lokal placeholder → server uuid),
  `chat_conversations` (unread sayı serverdə: last_read_at müqayisə),
  `chat_history`, `chat_send`, `chat_mark_read`, `chat_clear_for_me`.
- **Guide Bot:** `guide_bot_ensure` → ilk söhbət (onboarding köməkçisi).
- Yazır göstəricisi: Realtime kanallar.

## 9. Tanışlıq (Match) — swip modeli
- `match_candidates` (marafon/uyğunluq) → `record_swipe` (LIKE/PASS) →
  qarşılıqlı LIKE → matches cədvəli → MATCH bildirişi.
- `block_user`/`unblock_user`, `recontact_person` (gizli bərpa).

## 10. Dostluq
- `request_friend` → PENDING → `respond_friend` (ACCEPT/REJECT) → ACCEPTED.
  `remove_friend`. `people_for_you` (uyğun insanlar). Snaps/notlar yalnız
  dostlara görünür.

## 11. Qruplar
- `create_group`, `search_groups`, `join_group`, `leave_group`; qrup çatı.

## 12. Turlar
- `tours_create` (şirkət) + mərhələlər (stage-eventlər); `tours_list`,
  `tour detail` (marşrut); `tours_join`/`tours_leave`; şirkət paneli:
  apply → kod təsdiqi → PIN.

## 13. Bildirişlər
- TiPLƏR: MATCH/MESSAGE/EVENT_REMINDER/LEVEL_UP/COUPON_EXPIRING/
  RESV_REMINDER/EVENT_APPROVAL/NEARBY_EVENT/MARKETING/SYSTEM/TOUR.
- `push_notification` (service), oxundu: mark_notification_read +
  mark_all (V0.98: avto-mark + revert); tercih: set_notif_pref (persist).

## 14. QR
- `qr_issue` (iştirakçı endirim/kupon QR) → `qr_verify` (partnyor/təşkilatçı
  skaner edir → istifadə olundu).

## 15. Dəvət/Referral (coin)
- `create_referral_link` → qeydiyyat `register_invite`/`claim_referral` →
  `confirm_referral` → hər iki tərəfə Qoşul Coin.

## 16. Admin/Moderasiya
- Venue adminlər: rezerv idarəsi, təklif CRUD, zona/depozit, profil redaktəsi.
- Super admin: moderasiya növbəsi, analitika dashboard (`analytics_dashboard`).

## 17. Köməkçi və Axtarış
- `assistant_reply` (AI chat); `search_users`, `search_groups`.
- `touch_presence` (onlayn status), `update_location` (xəritə üçün,
  görünürlük pref-inə hörmət).

## 18. Keçmiş/Telemetriya
- `list_activity`, `read_pass_history` (History ekranı), `track_events`
  (analitika). `load_home` (aqlomeral yükləmə — V3-də parçalanır).

## 19. Mövcud cədvəl kataloqu (source of truth — dəyişmir)
profiles, events, venues, tours, groups, community_posts/replies,
ship_shak_snaps, user_notes, conversations/chat_messages, friendships,
matches, swipes, blocks, notifications + settings, reservations, coupons_offers,
user_coupons, venue_reviews/slots/xp_accounts/xp_ledger, event_reviews,
saved_events, event_participants, tour_participants, group_members,
referral_links/claims, invites, qr_secrets/tokens, xp_card_nonces,
reports, admin_actions, activity_log, analytics_events, levels,
user_interests, categories, venue_category_groups, rate_limit_buckets,
ai_api_keys, push_tokens.
