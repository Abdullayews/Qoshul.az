# API Kontraktı — REAL səth (2026-12-12)

> Spesifikasiya §7. Bu layihədə API səthi İKİ kanaldır: (1) **PostgREST RPC** (APK ↔ Supabase, JWT + RLS), (2) **M4 REST** (APK/joblar ↔ axum, ADMIN_TOKEN/JWT). Kontrakt mərkəzləşdirilməsi BU sənəddədir.

## 1. Kanal 1 — PostgREST RPC (APK-nın əsas API-si)

Çağırış forması: `POST /rest/v1/rpc/<fn>` (supabase-kt `rpc()`), JWT məcburi, identiklik `auth.uid()`-dən — **body-dən userId QƏBUL OLUNMUR** (§4.5).

### 1.1. Səth qrupları (173 funksiya — məqsəd üzrə)

| Qrup | Nümunə funksiyalar | Qeyd |
|---|---|---|
| Axın (V3) | `feed_page`, `feed_search`, `snaps_*` (bar/stories/view/upload), `community_post_*` (like/bookmark/reply) | cursor keyset (mikrosaniya — V3 FIX) |
| Axtarış | `people_search_v3`, `search_users`, `search_groups`, `fn_search_*`, `people_for_you` | blok filtri serverdə |
| Söhbət | `chat_open`, `chat_send`, `chat_messages`, `conversations_*` | read-state + sonuncu mesaj |
| Profil | `profile_me`, `profile_update`, `profile_*`, onboarding RPC-ləri | 80-söz bioqrafiya limiti |
| Sosial | `follow/*`, `swipe`, `match_*`, `block`, `friendship_*` | |
| Tədbir/Məkan | `events_*`, `venue_*`, `rsvp`, `reservation_*` | |
| Kupon/QR | `coupon_*`, `user_coupon_*`, `qr_*`, redeem RPC | atomik, replay-qorunmuş |
| Maliyyə | `coin_*`, `xp_*`, `wallet_*`, `reward_*` | idempotent, FOR UPDATE |
| Bildiriş | `notifications_*`, `mark_*_read`, push token upsert | |
| Təhlükəsizlik | `report_*`, `admin_*`, `rate_limit` daxili | service-role/m4 istifadəsi |

### 1.2. Cavab konvensiyası

- Siyahı RPC-ləri **JSONB massiv** qaytarır (`jsonb_agg`), sətir açarları stabil (məs. `feed_page` ≡ `feed_search` — EYNİ açar dəsti; „parse yeri birdir“ qaydası).
- Səhifələmə: **keyset cursor** (`cur` sahəsi, `'ts|id'` formatı), limit+1 sərhəd pattern-i.
- Xəta: SQL exception → PostgREST `PGRST` kodu + HTTP status. RPC-lər mənalı xəta mesajı qaldırır (`NOT_AUTHENTICATED`, `RATE_LIMITED` v.b.).

## 2. Kanal 2 — M4 REST (axum)

Bax: `docs/architecture/backend.md` §3 (public: /health, /config, /ai/chat; protected: /jobs/*, /admin/*).

## 3. Standart xəta kodları (§7.3 — APK xəritəsi)

| Kod | Məna | HTTP/kanal |
|---|---|---|
| `NOT_AUTHENTICATED` | JWT yoxdur/etibarsız | RPC 401 |
| `AUTH_FORBIDDEN` | rol/icazə yoxdur | m4 401/403 |
| `PROFILE_VALIDATION_FAILED` | profil forması (o c. bioqrafiya >80 söz) | RPC |
| `PROFILE_IMAGE_TOO_LARGE` | avatar/cover ölçüsü həddindən artıq | RPC |
| `REWARD_COOLDOWN_ACTIVE` | reklam mükafatı cooldown-da | RPC |
| `REWARD_ALREADY_CLAIMED` | idempotent təkrar | RPC (eyni nəticə) |
| `QUEST_NOT_ELIGIBLE` | tapşırıq şərti ödənilməyib | RPC |
| `COUPON_EXPIRED` | kupon vaxtı bitib | RPC |
| `COUPON_ALREADY_REDEEMED` | təkrar redeem | RPC |
| `QR_TOKEN_INVALID` | token tapılmadı/imza yanlış | RPC |
| `QR_TOKEN_EXPIRED` | token vaxtı bitib | RPC |
| `RATE_LIMIT_EXCEEDED` | `rate_limit_buckets` həddi | RPC 429 |
| `AI_KEY_NOT_CONFIGURED` | m4 AI deqradasiyası | m4 503 |
| `API_VERSION_UNSUPPORTED` | (gelecek) min-APK versiya qapısı | m4 |

APK bu kodları istifadəçi dilinə çevirir (AZ ilkin mesajlar).

## 4. Uyğunlaşdırma siyasəti (§6.9 ✅)

- **Additiv dəyişikliklər birinci**: yeni funksiya/yeni sahə əlavə olunur; mövcud sahə adları dəyişməz qalır (V3 FIX dərsi: cursor dəqiqliyi artırıldı, amma sahə ADI `cur` qaldı).
- Köhnə APK-ların işlədiyi RPC-lər **silinmir** — yalnız yeni RPC əlavə olunur (məs. `people_search_v3` köhnə `search_users`-ı silmədi).
- M4 **degrade-kontraktlıdır**: yeni m4 buraxılışı köhnə APK-nı sındırmır (D-082).

## 5. Kontrakt testləri (§7.4 ✅ — harada)

- RPC sətir açarları: `V3AuditTest` (feed_page ≡ feed_search açar dəsti testi), `DirectivesAuditTest` (D-126/193...).
- Imza/şəkil kontraktları: `audit_v3_contract.py`, `db_sigs.txt`.
- M4: `service/tests/service_test.rs`.
- Canlı audit skriptləri: `scripts/audit_*.sh|sql` (blok filtri, JWT simulyasiyası, boş sorğu).
