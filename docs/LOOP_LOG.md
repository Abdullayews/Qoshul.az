# LOOP_LOG — İterasiya dövrlərinin jurnalı

Format: hər dövr məqsəd → dəyişikliklər → verifikasiya → nəticə. Növbəti dövr başlamazdan əvvəl bu fayl oxunur; bitmiş iş təkrarlanmır.

---

## Loop 1 — 2026-11-28

**Məqsəd**: Phase 0 (kəşf) tamamlansın; P0 kritik xətalar (GPS, Google giriş, login gecikməsi) düzəldilsin.

**Bazа**: fe7dba1 (v0.59.1, D-181 tamamdır — maraq FK xətası + onboarding qapısı).

### Phase 0 (kəşf) — TAMAMLANDI

- Repo struktur, build mühiti, asılılıqlar, manifest inventarı → `docs/PHASE0_REPORT.md` §1
- Xəritə: dual backend (Google ƏSAS D-108 direktivi / MapLibre Compose 0.20 fallback); user dot + accuracy dairəsi + bearing + stale artıq VAR (D-170/D-180)
- Lokasiya: `QoshulLocation` — LocationManager GPS+network, mock rədd, 50m accuracy qapısı (stream-də), 15m/4s throttle; `locateOnce`-də accuracy filtri YOX (P0.1-H1)
- Auth: Credential Manager (filter=false ✓, nonce ✓, GoTrue IDToken ✓); signOut-da clearCredentialState YOX (P0.2-H1); köhnə session təmizliyi YOX (P0.2-H2); timeout-lar YOX (P0.3-H1)
- Cache-silmə təhlükəsi YOXDUR (P0.4 bu hissəsi qarşılanıb); crash reporting yalnız lokal Safety hook
- Ekranlar: Create sheet rememberSaveable ✓; ProfileEdit-də e-poçt+şifrə var (6.3-ə görə Ayarlara köçürüləcək), dillər/qrup ölçüsü/büdcə/səviyyə YOX (6.4-də əlavə)
- Testlər: 37 JVM/Robolectric faylı; CI 3 job; emülator CI-də YOX

### Açıq suallar (sahibdən)

1. Offline xəritə lazımdırmı? (təklif: bu mərhələdə YOX)
2. Tile provayderi: OpenFreeMap (təklif) / MapTiler / self-host?
3. Xəritə light/dark variantı lazımdırmı? (təklif: tək sxem)
4. Google SİGN-İN testi üçün test Google hesabı + SHA-1 qeydiyyatı (bu mühitdə mümkün deyil)

### Verifikasiya statusu (Phase 0)

- Kompilyasiya: baz commit fe7dba1 CI yaşıl (3/3 job) — dəyişiklik yoxdur
- Emülator/real cihaz: YOX (mühit məhdudiyyəti — PHASE0_REPORT §5)

### Loop 1 davamı — P0 icrası (D-182, v0.59.2)

**Dəyişən fayllar**:
- `core/location/QoshulLocation.kt` — isUsableFix vahid filtri (mock+accuracy+10s köhnəlik), locateOnce filtrli, isLocationEnabled
- `core/backend/SupabaseBackend.kt` — signInWithGoogle: əvvəlki signOut + e-poçt müqayisəsi; signOut(context)+clearCredentialState; fetchGoogleConfig TTL cache
- `features/auth/AuthScreen.kt` — AUTH_TIMEOUT_MS 15s (GoTrue) / 60s (Google dialoq); vaxtaşımı mesajları
- `features/map/MapScreen.kt` — GPS status çipi (axtarış ±50m / söndürülüb → ayarlar)
- `features/settings/SettingsScreen.kt` — signOut(signOutCtx)
- `DirectivesAuditTest.kt` — 6 yeni D-182 audit testi (35 ümumi)
- `docs/PHASE0_REPORT.md`, `docs/decisions.md` (D-182), version 0.59.2 (69)

**Verifikasiya**: kompilyasiya + unit test → CI (bu push); emülator/real cihaz YOX (mühit məhdudiyyəti — PHASE0_REPORT §5; GPS xəritədə görünməsi real cihazda SAHİB tərəfindən yoxlanılmalıdır).

**Bağlanan bəndlər**: P0.1 (kod+UI), P0.2 (sessiya təmizliyi+müqayisə), P0.3 (timeout+cache).
**Açıq qalanlar**: P0.1 real cihaz verifikasiyası; P0.4 (düymə çökmələri — emülator tələb edir); P1 MapLibre əsas backend keçidi; P1-P2 UX (6.2-6.4); P3 Snapchat analizi; P4 optimizasiya.
**Yeni aşkarlananlar**: fetchGoogleConfig hər girişdə HTTP round-trip edirdi (TTL cache ilə həll); `GoogleIdTokenCredential.id` deprecated (yeni `email` propertisi yeni googleid versiyasında — hazırda 1.2.1-də `id` istifadə olunur).

---

## Loop 2 — 2026-11-28 (D-183, v0.60.0)

**Məqsəd**: P1 MapLibre miqrasiyası — əsas backend keçidi, style URL konfiqurasiyası, attribution, OpenGL ES 3.0.

**Dəyişən fayllar**:
- `app/build.gradle.kts` — MAP_BACKEND default „maplibre“; yeni MAP_STYLE_URL BuildConfig (local.properties → env → OpenFreeMap bright); versiya 0.60.0 (70)
- `MapPins.kt` — resolveMapBackend sənədlənməsi (maplibre əsas; məntiq dəyişməz)
- `MaplibreCanvas.kt` — MAP_ATTRIBUTION sabiti (© OpenStreetMap contributors · OpenFreeMap)
- `MapScreen.kt` — attribution çipi xəritədə (aşağı-sol; pin kartı açılınca gizlənir)
- `AndroidManifest.xml` — uses-feature glEsVersion 0x00030000 required
- `MapBackendTest.kt` — 2 yeni test (default maplibre; style URL OpenFreeMap)
- `DirectivesAuditTest.kt` — D-183 4 audit testi (39 ümumi)
- `docs/decisions.md` — D-183

**Verifikasiya**: kompilyasiya + unit test → CI (bu push); emülator vizual yoxlanılmadı (mühit məhdudiyyəti — xəritə renderi vizual olaraq real cihazda yoxlanılmalıdır).

**Bağlanan bəndlər**: P1 §5.1 (backend keçidi + minSdk/ES3 yoxlaması), §5.2 (style — OpenFreeMap bright konfiqurasiya olunan URL), §5.3 (tile mənbəyi konfiqurasiyası), attribution tələbi (§2).
**Açıq qalanlar**: P1 §5.5 cleanup (Google Maps SDK + maps-compose asılılığını silmək — D-183-də SAXLANILDI, geri qaytarıla bilən keçid üçün; silinməsi ayrıca qərar tələb edir); P1-P2 UX (6.2-6.4: dropdown komponenti, Ayarlar→Hesab, Profilə dillər/qrup/büdcə/səviyyə); P3 Snapchat analizi; P4 optimizasiya.
**Yeni aşkarlananlar**: D-117-də SDK attribution overlay tam söndürüldüyündən lisenziya krediti UI-da yox idi — D-183 bizim çiplə həll etdi.

### Loop 3 planı (növbəti)
P1-P2 UX: (1) vahid dropdown komponenti (Material3 ExposedDropdownMenuBox, ≥48dp); (2) Ayarlar → Hesab bölməsi (e-poçt + şifrə köçürməsi ProfileEdit-dən); (3) Profili redaktə-yə dillər/qrup ölçüsü/büdcə/səviyyə (6.4 tələbləri: „Heç nə“ default NULL, „Fərq etmir“, „Öz aralığım“ min≤max); (4) xəritə zoom 16-17 + jest izləməni dayandırır.

---

## Loop 3 — 2026-11-28 (D-184, v0.61.0)

**Məqsəd**: P1-P2 UX paketi — vahid dropdown, profil redaktə zənginləşdirməsi, Ayarlar→Hesab köçürməsi, xəritə izləmə rejimi.

**Dəyişən fayllar**:
- `core/ui/Ui.kt` — QRDropDown (Material3 ExposedDropdownMenuBox, 56dp, allowEmpty)
- `ProfileEditScreen.kt` — rememberSaveable + Qrup ölçüsü/Büdcə(Öz aralığım)/Ana dil səviyyəsi/Dillər çipləri; e-poçt bölməsi çıxarıldı
- `SettingsScreen.kt` — Hesab bölməsinə E-poçt + Şifrə sətirləri + idarəetmə dialoqu (D-167-dən köçürmə)
- `MapScreen.kt` — followMe state; dəqiq fix → izləmə başlayır
- `MaplibreCanvas.kt` — followMe (zoom 16) + CameraMoveReason.Gesture jest ləğvi
- `GoogleMapCanvas.kt` — paritet (CameraMoveStartedReason.GESTURE)
- `AppEngine.kt` — setGroupSize/setBudget boş string ötürür (NULL clearing)
- `supabase/migrations/0015_profile_null_clearing.sql` — fn_save_profile üçvəziyyətli clearing
- `DirectivesAuditTest.kt` — D-184 6 audit testi
- `docs/decisions.md` — D-184

**Verifikasiya**: kompilyasiya + unit test → CI (bu push); emülator vizual yoxlanılmadı (mühit məhdudiyyəti).

**Bağlanan bəndlər**: 6.1 (rememberSaveable), 6.2 (QRDropDown ≥48dp), 6.3 (Ayarlar→Hesab), 6.4 (Profilə dillər/qrup/büdcə/səviyyə — „Heç nə“ NULL, „Fərq etmir“, „Öz aralığım“ min≤max), 6.5 (xəritə zoom 16 + jest izləməni dayandırır).
**Açıq qalanlar**: P1 §5.5 cleanup (Google Maps SDK silinməsi — ayrıca qərar); P3 Snapchat analizi (docs/feature_parity_snapchat.md); P4 optimizasiya; real cihaz vizual yoxlama.

### Loop 4 planı (növbəti)
P3: docs/feature_parity_snapchat.md — rəsmi Snapchat mənbələrindən (support.snapchat.com, business.snapchat.com) kateqoriyalar üzrə paritet analizi: Stories/Map/Chat/Snap/Discover qarşılıqları; mənbə linkli. Sonra P4 optimizasiya dövrü (başlanğıc sürəti, R8, keş).

---

## Loop 4 — 2026-11-28 (D-185, v0.62.0)

**Məqsəd**: P3 — Snapchat paritet analizi (rəsmi mənbələrdən) + P3.2 icrası.

**Dəyişən fayllar**:
- `docs/feature_parity_snapchat.md` — YENİ: 7 kateqoriya üzrə paritet analizi (mövqe məxfiliyi, streak, ephemeral çat, stories, kamera/Lens, kəşf, monetizasiya); 7 rəsmi help.snapchat.com mənbəsi açılıb təsdiqlənib; hər Qoshul.az faktı kod fayl:sətir ref ilə
- `ProfileScreen.kt` — P3.2: giriş seriyası göstəricisi (🔥 N gün) statistika sırasında
- `DirectivesAuditTest.kt` — D-185 audit testləri
- `docs/decisions.md` — D-185

**Verifikasiya**: kompilyasiya + unit test → CI (bu push).

**Bağlanan bəndlər**: P3 (Snapchat analizi — LOOP_LOG Loop 3 planındakı vəd); P3.2 (streak UI).
**Açıq qalanlar**: P3.1 (onboarding xəritə rejimi seçimi — D-176 dostluq sistemindən sonra); P3.3 (görüş sonu çat arxivi — opsiya); P4 optimizasiya dövrü (başlanğıc sürəti, R8, keş); real cihaz vizual yoxlama.

### Loop 5 planı (növbəti)
P4 optimizasiya: (1) başlanğıc sürəti ölçümü (baseline report); (2) R8/ProGuard qurğuları yoxlaması; (3) şəkil/keş strategiyası; (4) APK ölçüsü analizi (30 MB —成分 baxımı). Sonra sahib tərəfindən real cihaz testi dövrü.

---

## Loop 5 — 2026-11-28 (D-186, v0.63.0 → v0.64.0 revert)

**Məqsəd**: P4 optimizasiya — APK ölçüsü təhlili, başlanğıc baseline,
ən yüksək dəyərli risk-free optimizasiyanın icrası.

**Təhlil** (`docs/perf_baseline.md`):
- APK 30.5 MB: lib/ 25.1 MB (maplibre .so — strukturla bağlı), dex 9.3 MB
  (R8 açıqdır), maplibre 126 dil asseti ~1 MB
- Başlanğıc zənciri təmiz: Application.onCreate 3 əməliyyat, AppEngine.init
  O(1), profileinstaller var — başlanğıc optimizasiyası lazımsız
- R8 keep azaltma və ABI buraxma RƏDD (runtime risk / cihaz payı)

**İcra (D-186)**:
- `build.gradle.kts` packaging: maplibre 122 lokal qovluq regex exclude
  (values + az/en/tr/ru qalır) — gözlənilən −0.9 MB
- `docs/perf_baseline.md` — ölçülü baseline + təkrarölçüm komandası

**Verifikasiya**: CI build + audit testi (D-186) + release APK ölçüsü
müqayisəsi (perf_baseline.md §4).

**REVERT (Loop 5 davamı, v0.64.0)**: v0.63.0 APK ölçüsü dəyişməz
qaldı (32,023,089 bayt) — exclude AAR assetlərinə tətbiq olunmur.
Kritik ölçüm: ZIP entry-lərin real sıxılmış ölçüsü 7.3 KB (0.02%) —
`du` blok yuvarlaqlaşdırması (8 KB × 126 fayl) „1 MB" yalanını
göstərirdi. Exclude tam revert edildi; 7 KB üçün Variant API
MERGED_ASSETS transformu yazmaq mənasızdır. Sənəd düzgün metodla
(zipfile compress_size) yenidən yazıldı; dərs: çoxsaylı kiçik
fayllarda du YOX, ZIP ölçüsü.

### Loop 6 planı (növbəti)
Sahib gözləməsi: real cihaz testi (**v0.64.0 APK** — ən son) — xəritə
çat oxuma, çat realtime, swipe axını, streak göstəricisi profildə
(D-185), başlanğıc sürəti subyektiv qiymət. Kod tərəfindən seçimlər:
(a) P3.1 — onboarding-də xəritə rejimi seçimi (default FRIENDS,
Snapchat paritet təklifi); (b) Play app bundle hazırlığı (per-device
.so, −10-13 MB — perf_baseline F2); (c) sahibin başqa prioriteti.
P4 nəticəsi: APK struktur etibarlı ilə optimaldır, kod optimizasiyası
lazım deyil — bu loopun dəyəri mənfi nəticənin sənədləşməsidir
(locale exclude qiymətsizdir, təkrar cəhd olmayacaq).

---

## Avtomatik metrikalar (loop_metrics.sh qeydləri)
### Metrik qeydi — 2026-11-28 14:51 (avtomatik)

- Release: v0.64.0 · APK 32023089 bayt (30.5 MB)
- CI (main, 818a1e1): success
- Testlər: 360 unit (o cümlədən 49 audit)
- Soyuq başlanğıc / login vaxtı: ölçülmədi — real cihaz tələb olunur


## Loop 6 — 2026-11-28 (D-187, v0.65.0)

**Məqsəd**: Sahib direktiv paketi — profil sürəti, kəşf/çat məntiqi, cover
şəkli, sessiya bərpası, xəritə (OSM teması + attribution), DB save, Gemini AI,
demo seed, ripple, animasiya.

**Server (0012-0017 miqrasiyaları + deploy)**:
- 0012-0015 TƏTBİQ OLUNDU (bunlar repo-da idi, amma serverdə YOXDU —
  „userin etdikləri save olunmur“ şikayətinin KÖK SƏBƏBİ)
- 0016: fn_read_swipes 30 günlük PASS pəncərəsi (LIKE həmişə qalıcı);
  fn_match_candidates eyni pəncərə; profiles.cover_image_key + fn_set_cover;
  ai_api_keys cədvəli (RLS, yalnız service_role SELECT)
- 0017: demo seed — 8 restoran, 10 endirim, 8 demo profil (auth.users FK),
  5 tədbir, 280 rezerv slotu, 7 APPROVED rəy; venue_reviews_public görünüşü
  (klient rəy oxu BUG-ı düzəldildi — author_name/body sütunları yox idi)
- Gemini açar ai_api_keys-də saxlanılır (klientə düşmür)

**M4 (Rust)**:
- YENİ: /ai/chat Gemini proksi — JWT qorumalı (GoTrue /user), açar DB-dən,
  model fallback zənciri (gemini-flash-lite-latest → flash-latest → gemma),
  Qoşa sistem promptu + [TƏDBİR] JSON kontraktı. Canlı test: uğurlu cavab.
- GoTrueAdmin.get_user (D-187), M4 supabase_default şəbəkəsinə qoşuldu
- Deploy: docker build + force-recreate + network connect

**Klient (Android)**:
- SupabaseReader.loadAll PARALEL (async/Deferred; 20+ serial sorğu → paralel;
  readMyProfile 3→1, readPartners 2→1) — profil yüklənmə sürəti
- MainActivity: sessionStatus axını ilə sessiya bərpası (restart-da yalançı
  çıxış bug-ı — storage asinxron yüklənirdi)
- AppEngine: likedPeople, setCover, consumeLastLiked; swipe NOT_MATCHED-də
  də chat açılır (maraq = söhbət başlanğıcı, qarşılıqlılıq şərt deyil)
- MatchScreen: LIKE → kart animasiyası bitəndə (260ms) birbaşa chatə keç
- ChatsScreen: „Maraq bildirdiyin“ bölməsi
- ProfileEdit: cover (uzun şəkil) seçimi — 5 brend şəkli, yumru künc önizləmə;
  ProfileScreen: cover başlıq fonu RoundedCornerShape(20.dp)
- night_city.webp — yeni brend cover şəkli (gecə şəhər silueti)
- MaplibreCanvas: bright → liberty (OSM Carto klassik görünüş)
- MapScreen: attribution çipi SİLİNDİ (kredit Ayarlar→Haqqında-da qalır)
- MapPalette: OSM rəngləri (torpaq #F2EFE9, su #AAD3DF, park #C8FACC,
  magistral #E892A2); PaletteContrastTest yeniləndi (kontur 3:1)
- Theme: LocalRippleConfiguration=null — Material düymələrində ripple SÖNDÜ
- GeminiClient: M4 /ai/chat klient; sendAssistant Gemini → fallback RPC

**Verifikasiya**: CI (build + 56 audit testi), serverdə canlı Gemini testi.
**Açıq qalan**: real cihaz vizual yoxlama (sahib).
### Metrik qeydi — 2026-11-28 17:56 (avtomatik)

- Release: v0.65.0 · APK 32079726 bayt (30.6 MB)
- CI (main, 57168b2): success
- Testlər: 368 unit (o cümlədən 56 audit)
- Soyuq başlanğıc / login vaxtı: ölçülmədi — real cihaz tələb olunur


### Loop 6 yekun tamamlama — 2026-11-28 (CI yaşıl + release)

**CI qırmızıdan yaşıla (5 cəhd, dərslər)**:
1. `firstOrNull` K2 tip çıxarışı → collect+cancel → sonda `firstOrNull` import
   ilə düzgün həll; əsl problem: supabase `auth` EXTENSION idi (FQN işləmir)
2. `kotlinx.coroutines.async` top-level deprecated funksiyaya resolve olunur —
   extension FQN çağırıla BİLMƏZ; import + `coroutineScope { async {} }`
3. JVM test adlarında `/` qadağan → `kontur/label` → `kontur label`
4. Audit testlərdə path: repoDir = android-app/ → `../supabase/`, `../service/`
5. Köhnə D-183/MapBackend testləri yeni semantikaya uyğunlaşdırıldı
   (attribution→Ayarlar; bright→liberty)

**Sessiya bərpası (2.0 həll — UI qapısı)**: `sessionRestoring` state +
`SessionRestoreLoader` — restart-da AuthScreen FLAŞI yox, „Giriş yoxlanılır…"
loader; qərar gələndə düzgün ekran. MainActivity LaunchedEffect 10s
təhlükəsizlik həddi ilə sessionStatus gözləyir.

**Davamlılıq**: 0016-ya GRANT SELECT service_role (canlı 42501 dərsi);
serverdə docker-compose.m4.yml repo versiyası ilə əvəz olundu (supabase_default
external şəbəkə — M4 yenidən qalxanda da auth DNS işləyir).

**Nəticə**: main 57168b2 CI success → tag v0.65.0 → release
(Qoshul.az-v0.65.0.apk, 30.6 MB, 368 unit test yaşıl).

## Loop 7 — 2026-11-29 (D-188, v0.66.0)

**Məqsəd**: Sahib direktivi — „giriş yoxlanılır / profil yüklənir“
hissələrini TAM sil; Google girişində ana menyu DİREKT gəlsin; giriş
sistemi tam sıfırdan; mövcud istifadəçi onboarding suallarını yenidən
GÖRMƏSİN. Xəta: „Sinxronizasiya xətası — dəyişikliklər geri alındı
(Could not choose the best candidate function between:
public.fn_save_profile(p_f…)“.

**Araşdırma (web, rəsmi mənbələr)**:
- PGRST203 „Could not choose the best candidate“: PostgREST overload-lı
  funksiyaları adla çağırışda seçə bilmir. `create or replace` fərqli
  signature olanda KÖHNƏNİ ƏVƏZ ETMİR — yeni overload yaradır
  (guardlayer.io PGRST203, supabase discussion #4172). Həll: DROP +
  `notify pgrst, 'reload schema'` + grant bərpası.
- Google login pariteti təsdiqləndi (supabase.com/docs auth-google,
  Kotlin bölməsi + docs/reference/kotlin auth-signinwithidtoken):
  Credential Manager + `signInWith(IDToken)`, raw nonce UUID → SHA-256
  hex → Google-a hashed, Supabase-a raw, WEB client ID. Mövcud kod bu
  paritetdə idi — bug klientdə deyil, DB-də idi.

**Kök səbəb (canlı DB-də sübut)**:
- fn_save_profile: 19-param (0015) + 20-param p_cover_image_key (0016)
  İKİ overload — 0016 „create or replace“ etdi, amma fərqli signature
  olduğundan köhnə qaldı → Google girişi sonrası ilk SaveProfileIntent
  PGRST203 → rollback → „Sinxronizasiya xətası“.
- Əlavə 2 gizli overload: fn_create_reservation (0002+0004),
  fn_send_message (0002+0007) — rezerv/mesaj da partlayacaqdı.

**Server (0017 miqrasiyası — canlı DB-yə TƏTBİQ OLUNDU)**:
- 3 köhnə overload DROP (19-param fn_save_profile, 7-param
  fn_create_reservation, 0002-sıra fn_send_message)
- GRANT/REVOKE bərpası (DROP permission-ları atır — guardlayer.io təlimatı)
- `notify pgrst, 'reload schema'` + DO assert: public-da fn_* overload
  QALMAMALIDIR (regression qoruyucusu)
- Canlı test: anon RPC → 42501 permission denied (PGRST203 YOX — funksiya
  TAPILIR, anon-a icazə yoxdur = gözlənilən) ✓

**Klient (Android) — giriş sistemi SIFIRDAN**:
- YENİ az.qoshul.app.core.auth.AuthManager — vahid qərar mərkəzi:
  Phase.SignedOut / SignedIn(onboarded: Boolean?); onboarded keşi
  (SharedPreferences, restart-da ana menyu ANİ); LAZY init (JVM test
  təmizliyi). Google/email/OTP/restart — hamısı bu bir axından keçir.
- MainActivity: SessionRestoreLoader + ProfileLoadingScreen TAM SİLİNDİ;
  qərar: SignedOut→AuthScreen, SignedIn(true)→MainShell (AppShell+
  GlassNavHost birləşdi), SignedIn(false)→onboarding (yalnız yeni hesab),
  null→tematik fon (<1 s, loader YOX).
- AppEngine: sessionRestoringV/profileLoaded keçidləri silindi;
  applyServerData→AuthManager.onProfileLoaded(server onboarded);
  finishOnboarding→onProfileLoaded(true) (ana menyu ANİ);
  signOut→resetToSignedOut; refresh onFailure→onProfileLoadFailed
  (keş varsa ana menyu qalır — xəta Snackbar-da görünür).
- AuthScreen: Google düyməsi → AuthManager.signInWithGoogle (vahid axın);
  email/OTP/signup → onEmailSignedIn.

**Testlər**: GoogleAuthAuditTest D-188 arxitekturasına uyğunlaşdırıldı;
YENİ AuthFlowAuditTest (loading silinməsi, AuthManager qərarı, keş,
0017 overload DROP, PGRST203 kökü). 3 CI iterasiyası: Settings() no-arg
JVM partlayışı → LAZY+runCatching; Dispatchers.Main statik init → LAZY
scope; Kotlin regex escape → sadə contains.

**Nəticə**: main 65f0d09 CI success (368+ test yaşıl) → tag v0.66.0 →
release (Qoshul.az-v0.66.0.apk, 30 MB). Sandbox recycle oldu, repo
yenidən klonlandı — kod GitHub-da idi, itən yoxdur.
