# Verilənlər Bazası Arxitekturası — REAL audit (2026-12-12)

> Spesifikasiya §1.3 + §5-in real sxemə tətbiqi. Mənbə: canlı `supabase-db` (PostgreSQL 17.6, aarch64) auditi.

## 1. Bölmə faktları

| Parametr | Dəyər |
|---|---|
| Engine | PostgreSQL 17.6 (Supabase self-host, docker `supabase-db`) |
| Cədvəllər (public) | 55 |
| Funksiyalar (RPC) | 173 |
| Miqrasiyalar | 36 fayl: `0000_extensions` … `0044_v3_search` (`supabase/migrations/`) — sıralı, dəyişməz (§2.8 ✅) |
| RLS | hər cədvərdə policy-lər (`0002_rls.sql`-dan) + `SECURITY DEFINER` RPC-lər pin-lənmiş `search_path` ilə |
| Miqrasiya qeydi | `_qoshul_migrations` cədvəli (tətbiq olunanların qeydi) |

## 2. Kanonik identiklik (§5.1 ✅)

`auth.users.id` (uuid) — tək kanonik identiklik. Bütün istifadəçi cədvəlləri `profiles.id`/`user_id` FK ilə bağlanır:

```
auth.users.id ← profiles.id (PK=FK, kanonik profil)
             ← coin_transactions.user_id     ← xp_events.user_id
             ← user_coupons.user_id          ← referral_links.user_id
             ← qr_tokens.user_id             ← referral_claims.user_id
             ← friendship/swipes/blocks      ← push_tokens.user_id
             ← conversation_participants     ← notifications.user_id
             ← user_interests/user_notes     ← event_participants.user_id
             ← tour_participants / reservations / reviews ...
```

Heç bir funksiya üçün ayrıca users cədvəli YOXDUR (§2.4 qaydası).

## 3. Əsas cədvəl qrupları (55)

- **Sosial:** profiles, friendships, blocks, swipes, matches, profile_cards, user_notes, user_interests, invites
- **Axın/V3:** community_posts, community_post_replies, community_post_bookmarks, share_claims, ship_shak_snaps
- **Söhbət:** conversations, conversation_participants, messages, chat_messages
- **Tədbir/məkan:** events, event_participants, saved_events, venues, venue_slots, venue_reviews(+public), venue_category_groups, categories
- **Turlar:** tours, tour_participants
- **Maliyyə/XP:** coin_transactions, xp_events, levels, venue_xp_accounts, venue_xp_ledger, xp_card_nonces
- **Kupon/QR:** coupons_offers, user_coupons, qr_tokens, qr_secrets
- **Təhlükəsizlik/moderasiya:** reports, admin_actions, rate_limit_buckets, activity_log, analytics_events
- **İnfra:** push_tokens, notifications, notification_settings, ai_api_keys, referral_links, referral_claims, group_members, groups

## 4. Balans konsistensiyası (§5.3)

- **Müəllif model:** `coin_transactions` = **immutable ledger** (source of truth); cari balans tranzaksiyalardan törədilir (`SECURITY DEFINER` RPC içində atomik insert + FOR UPDATE). Klientdən birbaşa balans yazımı YOXDUR — APK-nın balans yazma yolu mövcud deyil.
- **XP pariteti:** `xp_events` (ledger) + `venue_xp_ledger` (məkan XP), `levels` hesablama əsası.
- **Reconciliation:** `SELECT ... GROUP BY user_id` cari balans vs. ledger cəmi — audit sorğusu asanlıqla yazıla bilir (ops/monitoring.md).

## 5. Mühafizə təbəqələri (real)

1. **RLS** (`auth.uid()` əsaslı) — hər cədvərdə.
2. **Blok filtri** — bütün sosial RPC-lərdə ikiistiqamətli `blocks` yoxlaması (məs. `feed_search`, `people_search_v3` — 0044).
3. **Rate limit** — `rate_limit_buckets` cədvəli (RPC səviyyəsində).
4. **QR** — `qr_tokens` (istifadəçi tərəfli token) + `qr_secrets` (imza açarları); expire `expires_at`; redeem atomik RPC-də.
5. **SECURITY DEFINER + pin-lənmiş search_path** — bütün public funksiyalarda (SQL lint məcburi qayda).

## 6. Miqrasiya intizamı (§6.10, §9.4)

- Yeni dəyişiklik = **yalnız yeni nömrəli fayl** (0000-0044 mövcuddur, tətbiq olunmuş fayl REDAKTİR EDİLMİR).
- Tətbiq: `docker exec supabase-db psql -U postgres -d postgres -v ON_ERROR_STOP=1 -f /tmp/NNNN.sql` (ON_ERROR_STOP məcburi).
- Sıra: backup → additiv sxem → backend → APK → monitor → (yalnız sonra) köhnənin silinməsi (expand-and-contract).
- Ətraflı prosedur: `docs/operations/deployment.md`.

## 7. Retention (§5.4)

- Silinmə jobu (M4 `jobs/deletion`) + soft-delete yanaşması analitik cədvəllərdə.
- Finans-xarakterli qeydlər (`coin_transactions`, `xp_events`, `admin_actions`, `activity_log`) — **anonymizasiya/saxlama** siyasəti, silinmir (audit izi).
