# Android Arxitekturası (REAL audit — 2026-12-12)

> Spesifikasiya §1.1 auditi + §3 arxitektura qaydalarının real kodbazaya tətbiqi.

## 1. Bölmə faktları

| Parametr | Dəyər |
|---|---|
| applicationId / namespace | `az.qoshul.app` |
| minSdk / targetSdk | 24 / 36 |
| Kotlin / AGP | 2.4.21 / 9.5.0 |
| UI | Jetpack Compose 1.12 (BOM 2026.09.00), Material3 dizayn tokenləri (`Q` token obyekti) |
| Naviqasiya | XÜSUSİ `NavState` push/pop steki (`core/ui/Nav.kt`) — navigation-compose YOX; ikifazalı animasiya (D-134), tab index bərpa olunur |
| Şəbəkə | supabase-kt 3.9.0 (auth-kt + postgrest + realtime + storage + functions) + Ktor CIO 3.6.1 |
| Xəritə | MapLibre Compose 0.20.0 (vektor, FFI nüvə 0.2026.0) |
| QR | zxing-android-embedded 4.3.0 |
| Build | R8 minify + resource shrink; release imzalama CI secret-ləri ilə |
| Testlər | 570 JVM testi (JUnit + Robolectric UI) — `android-app/app/src/test/` |
| R8/desugar | core library desugaring (java.time minSdk 24-də) |

## 2. Qatlar (§3-ə uyğun real struktur)

```
az.qoshul.app/
  MainActivity.kt            — tək activity, route switch
  core/
    ui/        (Nav, dizayn tokenləri Q, ortaq komponentlər — SearchBarField v.b.)
    engine/    (AppEngine — V1/V2 irsi state maşını; V3 mərhələli silinir)
    v3/        (V3Api/V3Source, V3Models+V3Json, FeedRepository — supabase RPC qatı)
    backend/   (SupabaseReader, Sync)
    model/     (domen modelləri)
  features/    (feed3, chats, map, events, profile, people, notifications, snaps,
                coupons, reservations, tours, venues, xp, qr, referrals, admin,
                assistant, auth, onboarding, safety, settings, shell, ...)
```

**State axını (§3.1 — V3 səthlərində):** UI (Compose) → ViewModel (state + callback) → Repository (Result) → V3Api (supabase-kt RPC) → StateFlow → UI. V3 qatında UI heç vaxt birbaşa RPC çağırmır.

**Köhnə qat (AppEngine):** V1/V2 səthləri (map, events, profile v.b.) hələ engine ilə işləyir; V3 mərhələli miqrasiya gedir (Loop 49-52: feed/stories/şərhlər/snaps/axtarış artıq V3). Engine-in silinməsi fazalıdır — işləyən komponent toxunmur (§IMPORTANT NOTICE).

## 3. Auth və token (§3.7, §6.8)

- Supabase auth-kt 3.9.0 — JWT sessiya, Google Credential Manager (m4 `/config`-dən client ID-lər).
- Sessiya davamlılığı: supabase-kt avto-refresh; logout → server-side signout + lokal state təmizliyi; lokal preferenslər qorunur (D-134).
- APK protected RPC-lərə token attach edir; RLS `auth.uid()` ilə identiklik SERVER-dən gəlir — body-dən userId QƏBUL OLUNMUR (§4.5 pariteti SQL-də).

## 4. Lokal keş (§6.3)

- V3 feed offline keşi (açılış anında köhnə səhifə + `offline` göstəricisi); pull-to-refresh (`ctrl.refresh()`).
- Keş **display-only**dir: coin/wallet/reward/coupon statusu üçün avtoritet YOXDUR (bax: sync-rules.md).

## 5. Nə VAXT nə edir (§3-ün real qiymətləndirməsi)

| Spesifikasiya tələbi | Vəziyyət |
|---|---|
| Unidirectional data flow | ✅ V3 qatında tam; engine qatında ViewModel-pariteti saxlanılır |
| Repository kontraktı (observe/refresh/getPaged) | ✅ V3: `V3Source` + `FeedRepository` (cursor keyset səhifələmə) |
| DTO ayrılığı | ✅ V3: `V3Models` (RPC sətri) ≠ UI model ≠ domen modeli |
| Nav saved-state + whitelist | ✅ `NavState` yalnız tanınmış `Route` obyektlərini saxlayır (sealed interface = whitelist) |
| SecureSessionStore | ✅ supabase-kt avto-keystore sessiya; düz mətn fayl YOX |
| Image upload | ✅ supabase storage (server tərəfli yoxlama: type/size RPC tərəfində) |
| Bioqrafiya 80-söz limiti | ✅ profil redaktəsində söz sayı validasiyası |
| UI komponent adları | ✅ mövcud ekvivalentlər (`SearchBarField`, `StoriesBar`, `PostCard`, `PersonResultRow`...) — duplikat YOX |

## 6. Konvensiyalar

- Kod dilimiz: identifikatorlar İngiliscə; istifadəçi mətni Azərbaycan dilində (sənədləşmə şərhləri AZ — layihə konvensiyası, dəyişdirilmir).
- Composable `UpperCamelCase`, state class `...State`, VM `...ViewModel`/`...Controller`, repo `...Repository`.
- Boolean `is/has/can/should` prefiksləri (məs. `isMe`, `hasCamera`).
- Ətraflı: `docs/operations/naming-conventions.md`.
