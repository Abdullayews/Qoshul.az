# QOSHUL.AZ — PROQRAM İNVENTARI (APP_INVENTORY)

> Loop 61 (2026-12-17) — sahib direktivi: „Özün üçün proqramda nələr
> olduğu və hansı seçimlərlə ayarlarıb olduğunu qeyd et“. Bu sənəd
> növbəti loopların bələdçisidir: hər bölmədə nə VAR, hansı PARAMETRLƏ
> ayarlanıb, hansı SERVER əlaqəsi işləyir, hara YOL VAR (qalan iş).

## 1. TƏTBİQ QURULUŞU

| Qat | Texnologiya | Yer |
|---|---|---|
| App | Kotlin 2.4.21 + Jetpack Compose (BOM 2026.09.00), Material 3 | `android-app/app` |
| Domen nüvəsi | Kotlin Multiplatform (shared/commonMain — Android + iOS) | `android-app/shared` |
| Server DB | Self-hosted Supabase (PostgreSQL 17 + PostGIS, RLS hər cədvəldə) | `supabase/migrations` (0000–0048) |
| M4 servis | Rust + axum (AI köməkçi, mail, FCM, admin API) | `service/` |
| Rust nüvəsi | XP/QR/məsafə hesabları + JNI + şriftlər | `rust-core/` |
| İnfra | Docker Compose: Caddy TLS → Envoy → GoTrue/PostgREST/Storage | `infra/selfhost` |
| CI | GitHub Actions: main push = test+lint+build; `v*` tag = SIGNED APK release | `.github/workflows/native.yml` |

Min SDK 24, target 36. Versiya: **0.114.0 / versionCode 126**.

## 2. EKRANLAR (features/ — 27 modul)

| Ekran | Yolu | Status | Server əlaqəsi |
|---|---|---|---|
| Giriş/Qeydiyyat | `auth/AuthScreen` | ✅ Loop 60 Figma stili | GoTrue signIn/signUp + Google Credential Manager |
| E-poçt təsdiqi | `auth/EmailVerifyScreen` | ✅ OTP | verifyOtp(EMAIL) |
| Şifrə sıfırlama | `auth/PasswordResetScreen` | ✅ 4 mərhələ | resetPasswordForEmail → verifyOtpForRecovery → updatePassword |
| Onboarding (7 addım) | `onboarding/OnboardingScreen` | ✅ məcburi consent + crop | profile_upsert |
| Axın (ana lenti) | `feed3/AxinScreen` | ✅ V3 IG-model: stories + sonsuz cursor feed | feed_page/feed_like/feed_search |
| Ana qabıq | `shell/AppShell` | ✅ Loop 60 klassik alt bar (5 slot) | 45s tab-refresh + realtime poll 5s |
| Tədbirlər | `events/EventsScreen` + detail + create | ✅ | events + event_join |
| Xəritə | `map/MapScreen` (MapLibre) | ✅ tünd stil + kateqoriya overlay | map_events + venues_nearby |
| Tanış ol (swipe) | `match/MatchScreen` | ✅ | swipe RPC (server avtoriteti) |
| Sənə uyğun insanlar | `people/PeopleScreen` | ✅ Loop 61: sağa → BİRBİRA çat | people_for_you + swipe + recontact_person |
| Mesajlar | `chats/ChatsScreen` | ✅ Evenro dili; ŞipŞak tray | chat_conversations/chat_history/chat_send (5s poll + typing) |
| ŞipŞak snaps | `snaps/` (tray + kamera + viewer) | ✅ Loop 61 Instagram stili | snaps_send/snaps_view/snaps_tray |
| Profil | `profile/ProfileScreen` + edit | ✅ | profile read/upsert |
| Şəxsiyyət testi | `profile/PersonalityQuizScreen` | ✅ 60 sual — Loop 61-dən serverdən | app_content (0047) |
| Tərəfdaşlar | `partners/PartnersScreen` | ✅ | venues_nearby |
| Məkanlar | `venues/VenueDetailScreen` | ✅ rezervasiya + endirim | venue RPC |
| Kuponlar | `coupons/` | ✅ QR ilə istifadə | coupons RPC (Rust QR) |
| XP/kupon kartı | `xp/XpCardScreen` | ✅ | my_venue_ledger (server həqiqəti) |
| Turlar | `tours/` (şirkət paneli + detal) | ✅ | tours RPC |
| Tarixçə | `history/HistoryScreen` | ✅ | read_activity |
| Referal | `referrals/ReferralScreen` | ✅ | read_referral_links |
| Təhlükəsizlik | `safety/SafetyScreen` + block/report | ✅ məsləhətlər serverdən (0047) | report_user |
| AI köməkçi | `assistant/AssistantScreen` | ✅ FAB-dan | M4 servis (Gemini, cancellation-safe) |
| Bildirişlər | `notifications/` | ✅ oxundu serverdə qalıcı | mark_notification_read |
| Admin | `admin/` (müraciət + panel + analitika) | ✅ pin qapısı | admin RPC |
| Ayarlar | `settings/` | ✅ dizayn rəng/mod seçimi | ayar cədvəli |
| Snaps/şəkil redaktor | `media/ImageEditorScreen` | ✅ crop WYSIWYG | — (lokal) |

## 3. SERVER ƏLAQƏSİ (Loop 61 yenidənqurma)

**QoshulApi** (`core/backend/QoshulApi.kt`) — vahid qat: hər RPC
çağırışı 15 s timeout + idempotent-lərdə 1 retry + TYPED xəta
(QoshulApiError: Network/Timeout/Auth/Server/RateLimited/Parse/Empty)
+ istifadəçiyə hazır AZ mesajı (`messageOf`). İstehlakçılar:
AppContentRemote (məzmun), TaxonomyRemote (taksonomiya); Reader/Chat
növbəti looplarda keçir.

**Keş modeli:** hər məzmun (taxonomy 0046 + app_content 0047) diskdə
versiya ilə; server versiyası dəyişməyibsə payload çəkilmir.
Offline = SON SERVER payload-u (APK builtin yalnız ilk quraşdırma seed-i).

**Canlı yeniləmə:** tab açılışı 45 s keş + çat 5 s poll + typing
Realtime broadcast + `pull-to-refresh` hər siyahıda.

## 4. MƏLUMAT MƏNBƏLƏRİ — hamısı SERVERDƏN (Loop 61)

| Data | Mənbə | Miqrasiya |
|---|---|---|
| Şəhərlər/kateqoriyalar/universitetlər/statuslar/dillər/məqsədlər/büdcələr | `taxonomy_*` + `load_taxonomy` | 0046 |
| Report səbəbləri (5) | `app_content` | **0047** |
| Təhlükəsizlik məsləhətləri (5) | `app_content` | **0047** |
| Şəxsiyyət sualları (60) | `app_content` | **0047** |
| İnsanlar/dest | `people_for_you` | 0010 |
| Söhbətlər | `chat_*` (vahid conversations) | 0015/0030/0043 |
| ŞipŞak | `ship_shak_snaps` + `snaps_*` | 0035 |
| Taksonomiya əvəzinə APK builtin QALIR: yalnız offline son-çarə seed (server payload-u gələn kimi üstün yazılır). |

## 5. DEMO HESABLAR (DB-də real)

- **0006 (əvvəlki):** testuser001–100@qoshul.com — 100 hesab.
- **0048 (Loop 61):** demo101–112@qoshul.com — 12 hesab (Bakı 8,
  Sumqayıt 2, Gəncə 2), real lokasiyalar, maraqlar (Taxonomy slügları),
  11 qarşılıqlı dostluq, 6 aktiv 24s qeyd, 3 aktiv snap, 4 LIKE swipe.
- **Parol hamısı:** `QoshulTest!2026` · İDEMPOTENT: təkrar tətbiq
  mövcud hesablara toxunmur.

## 6. AYARLAR / SEÇİMLƏR (settings/ + Q tokenləri)

- **Dizayn rəngi:** Yaşıl (#008B2D) / Qızılı (#EAC66C) — `Q.primary`
  dinamik token; **Mod:** Ağ / Qara / AMOLED (WCAG auditi CI-də).
- **Görünüş:** məsafə göstər (showDistance), xəritə görünürlüyü
  (EVERYONE/FRIENDS), qeyd auditoriyası (Dostlarım/Yaxın dostlar).
- **Bildirişlər:** növ-növ açıq/bağlı (NotificationPrefs).
- **Söhbətlər:** Hamısı/Şəxsi/Qruplar/İstəklər tabları + unread badge.
- Bütün seçimlər serverdə profiles/ayar cədvəllərində saxlanılır.

## 7. QALAN İŞ (növbəti looplar)

1. **V3 Faza 6b/7:** Profil/Events/Map/Match Repository+ViewModel;
   AppEngine (4,3k sətir) tam silinməsi.
2. **QoshulApi keçidi:** SupabaseReader/ChatBackend/SupabaseBackend
   çağırışlarının hamısı vahid qata (indi 2/14 backend istehlakçısı).
3. **Server miqrasiyaları:** 0047+0048 SAHİB tərəfindən tətbiq
   olunmalı (SSH açarı sandboxda yoxdur):
   `supabase db push` və ya miqrasiya fayllarını ardıcıllıqla işə salmaq.
4. Real cihazda vizual yoxlama (Loop 60/61 dizayn dəyişiklikləri).
5. Funksiya auditi izləyicisi: `docs/FUNCTION_AUDIT.md` (63 RPC ✓).
