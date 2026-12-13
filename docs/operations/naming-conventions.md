# Adlandırma Konvensiyaları (bu kodbazada — 2026-12-12)

> Spesifikasiya §2-nin REAL layihəyə tətbiqi. Mövcud konvensiyalar sənədləşdirilir; pozuntular auditdə aşkarlanmamışdır (yeniləri burada qeyd olunmalıdır).

## 1. Ümumi (§2.1)

- Kod/DB/API identifikatorları: **İngiliscə**. İstifadəçi mətni: **Azərbaycan dilində**.
- Daxili identifikator ≠ ekran başlığı: məs. funksiya `feed_page` ≠ UI-da „Axın“; `people_search_v3` ≠ „İnsanlar“.
- `data/info/item/manager/helper` kimi mümkünsüz adlar — auditdə YOX (məs. `FeedRepository`, `AppEngine` = konkret rol adları).

## 2. Kotlin (§2.2)

- Paket: `az.qoshul.app.{core|features}.<feature>` — lowercase.
- Composable: `UpperCamelCase` (`AxinScreen`, `PostCard`, `SearchBarField`, `PersonResultRow`).
- State/VM/Repo: `...UiState`/`...State`, `...ViewModel`/`...Controller` (V3-də FeedViewModel+FeedController), `...Repository`.
- Boolean: `is/has/can/should` prefiksi (`isMe`, `isRefreshing`, `hasNext`).
- Testlər: backtick AZ adları + audit faylları (layihə konvensiyası).

## 3. Rust (§2.3)

- Modullar: `snake_case` fayllar (`ai_chat.rs`, `admin.rs`); struct/enum `UpperCamelCase`.
- Xəta tipləri: adlar + safe kodlar (`AI_KEY_NOT_CONFIGURED` kimi cavab kodları).

## 4. SQL (§2.4)

- Cədvəllər: **cəm snake_case** (`profiles`, `community_posts`, `coin_transactions`, `push_tokens`, `venue_xp_ledger`) ✅.
- Kolonlar: tək snake_case (`user_id`, `created_at`, `expires_at`, `is_active` pattern) ✅.
- Zaman: `created_at`/`updated_at` (timestamptz, UTC) ✅; sona çatma: `expires_at` ✅.
- FK adları: `user_id`, `post_id`, `venue_id` (istinad edilən varlıq + `_id`) ✅.
- RPC adları: `fealət Sahibi_əməliyyat` (`feed_page`, `chat_send`, `notifications_mark_read`, `people_search_v3` — versiya suffixi geriyə-uyğunluq üçün).

## 5. JSON (§2.6)

- RPC JSONB sətirləri: `snake_case` açarlar (`author_name`, `likes_count`) — PostgREST identifikator konvensiyası (mövcud müqavilə, dəyişdirilmir; APK tərəfdə V3Json xəritəsi).
- M4 REST: serde `camelCase` (§4.2) — mövcud `/config` forması.

## 6. Env (§2.7)

`UPPER_SNAKE_CASE` (SUPABASE_URL, ADMIN_TOKEN, GOOGLE_ANDROID_CLIENT_ID...). Layihə prefiksi məcburi deyil — mövcud adlar sabit saxlanılır (kontrakt dəyişməzliyi).

## 7. Miqrasiyalar (§2.8)

`NNNN_təsvir.sql` (0000…0044) — sıralı, dəyişməz; tətbiq olunmuş fayl redaktə YOX.

## 8. Git (§8.3)

`feat(scope): AZ icmal` / `fix(...)` / `refactor(...)` / `db(...)` / `docs(...)` / `chore(release)` — scope: feature/layer adı. Yeni commitlər bu formada.

## Media yolları (v0.111+)

Storage obyekt yolları USERNAME əsaslıdır (`avatars/{username}/avatar-…`);
tədbir media-sı tədbir SLUG qovluğunda (`event-media/e/{slug}/foto-01.jpg`).
Username dəyişəndə `media_moves` növbəsi faylları köçürür. Tam konvensiya:
`docs/operations/media-management.md`.
