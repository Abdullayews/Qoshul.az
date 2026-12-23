# Funksiya Auditi — Qoshul.az (missiya izləyicisi)

> Bu sənəd „proqramın hər funksiyası işlək olana qədər inkişaf etdir“
> missiyasının (2026-12-17 direktivi) tək izləmə cədvəlidir — hər inkişaf
> sessiyasının sonunda yenilənir. Son yeniləmə: **2026-12-17, Loop 59**.
>
> Status şkalası:
> - ✅ **işlək + test örtüyü** — birbaşa davranış/render testi var və yaşıl;
> - 🟡 **işlək (dolayısı)** — build + JVM testləri + RPC müqaviləsi yaşıl,
>   amma birbaşa test yoxdur (növbəti dalğa namizədi);
> - ❌ **qırıq / bilinən qüsur** — defterdə açıq qeyd və ya sübut.
>
> Vacib məhdudiyyət (dürüstlük): sandboxda real cihaz/emulator YOXDUR —
> „işlək“ burada = Robolectric/JVM testləri + kompilyasiya + lint + CI +
> app↔server RPC müqaviləsi səviyyəsində sertifikatdır. Real-cihaz smoke
> testi üçün sahibə APK lazımdır (release asset CI-də imzalanır).
> Avtomatik çıxarım aləti: sandbox `scripts/audit_functions.py`.

## A. Server müqaviləsi — 63/63 ✓ (0 qırıq)

App-in çağırdığı bütün 63 RPC server miqrasiyalarında (0000–0046) define
olunub — audit skripti ilə mexaniki yoxlanıldı (2026-12-17):

| Qrup | RPC-lər |
|---|---|
| Axın (V3) | `feed_page`, `feed_search`, `people_search_v3`, `posts_create`, `posts_like`, `posts_bookmark`, `posts_reply`, `posts_repost`, `replies_list`, `snaps_bar`, `snaps_view`, `snaps_tray` |
| Çat | `chat_open`, `chat_send`, `chat_history`, `chat_conversations`, `chat_mark_read`, `chat_clear_for_me`, `recontact_person`, `search_users`, `search_groups` |
| Ev/oxu | `load_home`, `read_swipes`, `read_pass_history`, `list_activity`, `my_referral_links`, `recommend_events`, `notes_tray`, `tours_list`, `posts_feed`, `posts_by_author`, `replies_by_author`, `load_taxonomy` |
| Sosial | `request_friend`, `respond_friend`, `remove_friend`, `record_swipe`, `notes_set`, `community_chat_join`, `guide_bot_ensure`, `assistant_reply` |
| Tədbir/qrup/tur | `join_event`, `leave_event`, `save_event`, `set_event_image`, `join_group`, `leave_group`, `tours_join`, `tours_leave`, `create_invite`, `claim_share` |
| Məkan/kupon/rezervasiya | `confirm_reservation`, `cancel_reservation`, `use_reservation`, `mark_no_show`, `buy_coupon` |
| Profil/ümumi | `set_avatar`, `set_cover`, `set_notif_pref`, `add_profile_photo`, `update_location`, `daily_login`, `touch_presence` |
| XP/nişan/verilənlər | `issue_xp_card_nonce`, `consume_xp_card_nonce`, `badge_grant`, `my_badges`, `my_venue_ledger` |

Server tərəfdə struktur yoxlaması: `scripts/lint_sql.py` — OK
(38 miqrasiya faylı / 59 cədvəl / 281 funksiya, 0 xəbərdarlıq).

**Bilinən server qalıqları** (SSH açarı sandboxda yoxdur — sahib əlinə):
- 0038 (presence) və 0045 (fn_save_prefs) miqrasiyalarının produksiyada
  tətbiqi TƏSDİQSİZ qalır → sahib: `bash scripts/migrate_selfhost.sh`
  (idempotent, `_qoshul_migrations` reyestri saxlayır).
- SEC-001: Gemini açarı `ai_api_keys.key_encrypted`-də şifrələnməyib
  (ad „encrypted“-dir, heç bir kod şifrələmir) — server+service dəyişikliyi.
- DB-006: `profiles` birbaşa update → 500 ( Sonsuz rekursiya) 403 əvəzinə
  (app birbaşa update etmir — praktik təsiri yoxdur).

## A0. ⚠️ İKİ PARALEL XƏTT (sahib qərarı gözləyir — 2026-12-17 kəşfi)

Remote-da İKI ayrılan inkişaf xətti var (hər ikisi „Abdullayews“
identiteti, 2026-12-12-də ayrılıb):

| Xətt | Son nöqtə | Məzmun | Yoxdur |
|---|---|---|---|
| **main** (bu audit) | `c40a848` (12-17), v0.110.0/121, miqrasiya 0000–0046 | Loop 53–58: V3 çat/keyset+offline, lint 95→21, maps-compose 10, core-ktx 1.20, P0 lokasiya behavior-testləri, 650 test | Aşağıdakı sahib xətti işləri |
| **v0.111.0 tag** (sahib interaktiv sessiyası, 12-12→12-13, main-a MERGE OLUNMAYIB) | `756c711`, v0.111.0/123, miqrasiya 0100–0115 | „Sistem Dili“ (iOS HIG) TAM dizayn yenidənqurması, profil redesign (sahib skrinşotları), VLM, backend+server SIFIRDAN yenidənqurma (0000–0049 → təmiz 0100–0114 + 0115 taxonomy/AI-yaddaş), media job, operator bir-komandalıq deploy, release keystore repoda | main-ın Loop 54–58 işləri (P0 testlər, lint 21, maps-compose 10, core-ktx 1.20) |

Birləşdirmə (merge) mümkündür amma böyük konflikt layihəsidir (supabase
55 fayl ±16k sətir; app 80 fayl; miqrasiya nömrələməsi tam dəyişib).
**Sahib qərarı lazımdır:** (a) v0.111.0 main-a birləşdirilsin, (b) main
tək həqiqətdir, (c) v0.111.0 xətti yeni baza olsun. Bu qərar gələnə qədər
looplar main-da davam edir (58 loopun konvensiyası).


## B. Ekran inventarı (41 səth) — status + test örtüyü

Arxitektura: **V3** = ViewModel+Repository+offline keş (core/v3); **AE** =
AppEngine state monoliti (V3 Faza 7-nin silinəcək hissəsi).

### B1. ✅ İşlək + birbaşa test örtüyü

| Ekran | Arx. | Test örtüyü |
|---|---|---|
| AuthScreen | AE | AuthFlowAuditTest, GoogleAuthAuditTest, UiSmokeTest, ScreenshotTest, TokenAuditTest |
| AxinScreen (Axın) | **V3** | V3AuditTest |
| CommentsSheet (şərhlər) | **V3** | V3AuditTest |
| StoryViewer (snaps baxışı) | **V3** | V3AuditTest |
| ChatsScreen | AE | ScreenshotTest, ChatsBackHandlerTest, ListKeyTest, V3ChatAuditTest, Loop38ChatBackendTest, BackendSyncTest |
| MatchScreen | AE | ScreenshotTest, PeopleTinderTest, PeopleHostileParseTest, SwipeServerTest |
| PeopleScreen | AE | ScreenshotTest, PeopleTinderTest, PeopleHostileParseTest |
| ProfileScreen | AE | AppShell render (UiSmokeTest, AdaptiveShellTest); OwnProfileReadTest (data) |
| SettingsScreen | AE | ScreenshotTest, SettingsBackTabTest, DesignSettingsTest |
| EventsScreen | AE | CreateEventFlowTest, CreateSheetDirectTest, AiFabVisibilityTest, DirectivesAuditTest (AppShell) |
| MapScreen | AE | MapBackendTest, MapLayersMultiSelectTest, Loop38MapDarkTest, Loop39ChatAndMapTest, QoshulLocationFilterTest (lokasiya qatı) |
| OnboardingScreen | AE | OnboardingGateTest, CollectLifecycleTest |
| VenueDetailScreen | AE | ScreenshotTest, VenuesNearbyParseTest, VenueImageTest |
| XpCardScreen | AE | ScreenshotTest, XpEngineTest |
| PersonalityQuizScreen | AE | ScreenshotTest |
| AdminPanelScreen | AE | UiSmokeTest |
| AdminApplyScreen | AE | UiSmokeTest |
| TourDetailScreen | AE | UiSmokeTest, TourEngineTest |
| TourCompanyPanelScreen | AE | UiSmokeTest |
| PartnersScreen | AE | ScreenshotTest, PartnersBiznesRemovedTest |
| ReservationsScreen | AE | ReserveNoShowConfirmTest |
| CreateFinishSheets (yaratma) | AE | CreateEventFlowTest, CreateSheetDirectTest |
| AssistantScreen | AE | AssistantServerTest (server fallback), AiFabVisibilityTest |
| CityPickerSheet | AE | AzCitiesTest, CityPickerFontScaleTest, PickerOverlayTest |

### B2. ✅ İşlək + render örtüyü (Loop 59 — ScreenCoverageWave1Test, 11 test)

> Loop 59-də bu 11 ekran Robolectric render-smoke örtüyü aldı
> (`ScreenCoverageWave1Test`); əvvəl dolayısı-örtüksüz idilər. Ayrıntılı
> davranış testləri (məlumat qatı / qarşılıqlı əməliyyat) növbəti
> dalğalarda dərinləşəcək — render sübutu ilə „işlək“ iddiasının əsasıdır.

| Ekran | Arx. | Mövcud dolayısı | Dalğa 1 test |
|---|---|---|---|
| CouponsScreen | AE | build+CI, buy_coupon RPC ✓ | render smoke |
| MyCouponsScreen | AE | build+CI | render smoke |
| HistoryScreen | AE | list_activity RPC ✓ | render smoke |
| NotificationsScreen | AE | set_notif_pref RPC ✓ | render smoke |
| ReferralScreen | AE | my_referral_links RPC ✓ | render smoke |
| SafetyScreen | AE | ReportClassificationTest (data), WhatIfSafetyTest | render smoke |
| TaskCenterScreen | AE | ServerTruth (my_badges) ✓ | render smoke |
| AnalyticsScreen (admin) | AE | analytics_dashboard RPC ✓ | render smoke |
| EmailVerifyScreen | AE | AuthFlowAuditTest (axın) | render smoke |
| PasswordResetScreen | AE | AuthFlowAuditTest (axın) | render smoke |
| ProfileEditScreen | AE | build+CI; OnboardingScreen meydançası qismən | render smoke |

### B3. 🟡 İşlək (dolayısı) — xüsusi qurğular tələb edir (dalğa 2+)

| Ekran | Arx. | Səbəb |
|---|---|---|
| ImageEditorScreen + ProfilePhotoCropDialog | AE | bitmap redaktəsi — Robolectric NATIVE qrafikası zəruridi, dalğa 2 |
| SnapCameraSheet | AE | CameraX — real kamera API-si, Robolectric-də yoxdur (device tələbi) |
| QrScannerScreen | AE | kamera + ZXing bərpası (Rust QR core test olunub) |
| EventDetailSheet | AE | AppShell daxilində events axınından açılır; ayrıca render dalğa 2 |
| CommunityTourForm | AE | AI doldurma + tours_create; CreateSheet örtüyü qismən |
| SnapViewerOverlay | AE | snaps RPC-ləri test olunub (V3AuditTest); overlay render dalğa 2 |

## C. Açıq qüsurlar (defterdən aktual — AGENT_STATE.md)

| ID | Əhəmiyyət | Qısa | Bu loopda |
|---|---|---|---|
| AND-003 | S4 | GeminiClient `CancellationException`-i xəta kimi udur | **FIX (Loop 59)** |
| AND-005 | S4 | sessiya tokenləri plain SharedPreferences | plan |
| AND-006 | S4 | optimistik sync retry queue yoxdur (rollback natamam ola bilər) | plan |
| AND-004 | S4 | UI mətnləri Kotlin içində (strings.xml boş) | böyük mexaniki iş |
| AND-008 | S5 | AppEngine monoliti 4,363 sətir | V3 Faza 6b/7 |
| AND-009 | S5 | link handler autoVerify=false | plan |
| CI-002 | S4 | 13 Rust-parity test skip (relative path; NDK sandboxda yoxdur) | NDK lazımdır |
| SEC-001 | S3 | Gemini açarı şifrələnməyib | sahib + server |
| SEC-002 | S3 | e-poçt autoconfirm (məhsul qərarı) | sahib |
| SEC-003/009 | S4 | rol imtiyazları / platforma default grants | server |
| INF-002 | S3 | backup off-site deyil (R2 — sahib hesabı) | sahib |
| INF-003 | S3 | FCM push konfiqurasiyasız | sahib (Firebase) |
| INF-006 | S5 | server cron skriptləri repoda deyil | sahib |
| AND-002 | S4 | lokal release debug-imza ilə | CI imzalaır (qəbul) |
| HYI-001..004 | S5 | repo gigiyeni (JWT/passw/pem/empty fayl) | kiçik təmizlik |
| DOC-002/003 | S5 | decisions.md natamam | docs |

Kəşf (Loop 59, yeni): core/backend-də 128 `runCatching`/`catch(Throwable)`
yeri var — suspend kontekstdə `runCatching` `CancellationException`-i də
udur. Tam sığortalama süpürgəsi ayrıca dalğa (hər yeri əl ilə audit tələb
edir — kütləvi dəyişiklik riskli); AND-003 (GeminiClient) bu loopda düzəldilir.

## D. Missiya qalıqları (növbəti dalğalar)

| # | İş | Nə vaxt |
|---|---|---|
| 1 | Dalğa 1 render-test paketi (B2-dəki 11 ekran) | ✅ Bitdi (Loop 59) |
| 2 | V3 Faza 6b — Profil repository+ViewModel (offline-first) | Loop 60+ |
| 3 | V3 Faza 7 — Events/Map/Match V3 + AppEngine silinməsi | Loop 60+ |
| 4 | Dalğa 2 render testləri (B3) + ImageEditor | Loop 61+ |
| 5 | AND-005 (şifrələnmiş sessiya), AND-006 (retry queue) | plan |
| 6 | AND-004 (strings.xml çıxarışı — böyük mexaniki) | plan |
| 7 | SEC-001 (açar şifrələnməsi — sahib SSH) | sahib asılı |
| 8 | 0038/0045 tətbiq təsdiqi (sahib SSH) | sahib asılı |
| 9 | Real-cihaz smoke testi (release APK CI asset) | sahib asılı |

**Tamamlanma meyarı:** B cədvəlində ❌ qalmır, bütün ekranlar ✅-dir,
C-də yalnız „sahib asılı“ qalır, V3 6b/7 bitib AppEngine silinib, tam
zəncir + CI yaşılıdır.
