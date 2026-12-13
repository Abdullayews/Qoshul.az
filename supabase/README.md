# Qoshul.az — backend (Supabase) sxemi

v0.111-dən etibarən **sıfırdan yazılmış vahid zəncir** (0100-0115) —
köhnə 46 fayllıq yamaq seriyası (0000-0049) tam əvəz olunub.

## Fayllar

| Fayl | Məzmun |
|---|---|
| `0100_extensions.sql` | PostGIS + pgcrypto (extensions sxeması), `ulid()`, `az_slugify()`, `az_today()` |
| `0101_schema.sql` | BÜTÜN 60+ cədvəl — PK/FK/CHECK/indexlər + inline RLS enable |
| `0102_rls.sql` | Siyasətlər + least-privilege grant modeli (XP cədvəllərində DML revoke) |
| `0103_views.sql` | `profile_cards`, `venue_reviews_public`, `coin_transactions`, `messages` (v1-kompatibilik view-u) |
| `0104_functions_profiles.sql` | save_profile (tək adsız jsonb), avatar/cover, hesab silmə, daily_login, media_queue_user_moves |
| `0105_functions_chat.sql` | chat_open/send/history/conversations + v1 `send_message` wrapper + guide bot |
| `0106_functions_people.sql` | swipe/match, people_for_you, axtarış, dostluq, blok, qruplar |
| `0107_functions_events.sql` | tədbirlər (media staging→slug növbəsi), check-in, rəylər, assistent |
| `0108_functions_venues.sql` | məkanlar, venue XP (idempotent ledger), XP kartı |
| `0109_functions_commerce.sql` | kupon, rezervasiya, QR, referral |
| `0110_functions_ecosystem.sql` | notes, snaps, posts, V3 feed (keyset cursor), turlar |
| `0111_functions_admin.sql` | `load_home` (GeoJSON + participants), analytics, moderasiya, media idarəetmə RPC-ləri |
| `0112_storage.sql` | 5 bucket + own-folder siyasətləri + funksiya grant/lock siyahısı |
| `0113_reference_seed.sql` | 88 kateqoriya, 6 səviyyə, məkan qrupları |
| `0114_demo_seed.sql` | Demo kontent (12 məkan, 8 tur, 10 tədbir, 15 paylaşım, söhbətlər) |
| `0115_taxonomy_ai.sql` | Taksonomiya serverdə (ref_* cədvəllər + `taxonomy()`) + AI söhbət yaddaşı |

## Əsas qaydalar

- **App rolları yalnız OXUYUR** — bütün yazmalar `SECURITY DEFINER`
  RPC-lərlə; anon-a heç bir funksiya açıq deyil (0112 allowlist).
- **Yalnız bir çat sistemi** var: `conversations`/`chat_messages`;
  köhnə v1 `messages` oxunuşu VIEW üzərindən işləyir.
- **XP**: Green Campus §8.2 dəyərləri, hamısı `xp_events(profile_id, key)`
  unikal açarı ilə exactly-once.
- **Media qovluqları USERNAME əsaslıdır** — bax
  `docs/operations/media-management.md`.
- Tətbiq: **mövcud serverdə** `scripts/reset_selfhost.sh` (tam sıfırlama),
  yeni qurulmada `scripts/migrate_selfhost.sh`.
- Struktur lint: `python3 scripts/lint_sql.py`.

## Kontrakt (app)

App-in çağırdığı bütün RPC adları/parametrləri/cavab formaları saxlanılıb
(bax `docs/architecture/api-contracts.md`). Yeni RPC-lər: `taxonomy()`,
`media_move_status` (service), `media_rewrite_refs/orphans_scan/retry_move`
(service-only).
