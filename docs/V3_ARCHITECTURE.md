# QOSHUL V3 — ARXİTEKTURA (Instagram/TikTok modeli)

> İstifadəçi direktivi: „hərşeyi sıfırdan yarat, Instagram və ya TikTok kimi
> proqramlarda istifadə olunan server və app məntiqindən istifadə et“.
> Bu sənəd V3 yenidənqurmanın texniki layihəsidir. Domen qaydaları:
> docs/V3_DOMAIN_SPEC.md (dəyişmir).

## Niyə sıfırdan? (köhnə sistemin struktur xəstəlikləri)

| Xəstəlik (V2) | Nəticə | V3 həlli |
|---|---|---|
| `AppEngine` monoliti (bütün state RAM-da) | restart-da hər şey sıfırdan yüklənir, boş ekranlar | ViewModel + Room cache: ekrana ANINDA keşdən, arxada sync |
| OFFSET pagination / hamısını yüklə | yavaş ilk açılış, limit qırılmaları | KEYSET CURSOR pagination ( sonsuz scroll ) |
| UI-dan birbaşa engine çağırışı | yarış vəziyyətləri, „işləmir“ hissi | ViewModel (StateFlow) — unidirectional data flow |
| RPC xətalarının udulması | „oxundu olmur“ sinifi buglar | Result tipli məcburi xəta emalı + revert |
| Hamısı bir `/rpc/load_home` çağırışı | bir sahə xətası = bütün ev boş | Parçalı endpointlər + müstəqil cache |
| Şəkillər eyni ölçüdə, keşsiz | yavaş scroll, titrəmə | Coil + təbəqəli keş + progressive |

## A. App tərəfi (Android) — @Layered MVVM

```
feature/feed/FeedScreen.kt          ← Compose UI (yalnız state oxuyur, event göndərir)
feature/feed/FeedViewModel.kt       ← StateFlow<FeedUiState>; pagination; optimistik like
core/v3/domain/FeedRepository.kt    ← single source of truth; coroutine; Result
core/v3/data/FeedApi.kt            ← Ktor/Supabase çağırışları (cursor RPC)
core/v3/data/V3Database.kt         ← Room: feed_posts, feed_authors, feed_keys
```

**Qaydalar:**
1. **Offline-first:** hər list əvvəl Room-dan oxunur (ekran heç vaxt boş
   gözləmir), arxadan network → Room → Flow avtomatik UI-a yayılır.
2. **Cursor pagination:** `feed_page(p_cursor, p_limit)` → `{items, next_cursor}`;
   scroll sonuna yaxınlaşanda nextPage() — TikTok/IG modeli.
3. **Optimistik mutasiya:** like → anında UI (heart animasiya), serverə fire-and-
   forget + uğursuzsa revert (IG „instant like“ dili). Like idempotent RPC.
4. **Məcburi Result:** xəta yolları TIPLİ — `ApiResult.Ok/Err(retryable)`;
   udulan xəta YOX (V0.98-in əvvəlki dərsi).
5. **StateFlow:** UI heç bir suspend çağırı etmir; `stateIn(viewModelScope)`.
6. **Coil:** thumbnail→fullscreen təbəqəli yükləmə, crossfade, memory+disk keş.

## B. Server tərəfi — IG üslublu endpoint qatı

Supabase Postgres + RLS qalır (source of truth), ÜSTÜNƏ:

1. **0042 feed_page:** keyset cursor `(created_at, id) < (cursor)` — səhifə
   həmişə sabit sıra, offset tərəzməsi YOX. Bir RPC-də post + müəllif +
   like_count + liked_by_me + reply_count (JOIN, N+1 yox).
2. **snaps_bar:** tray üçün optimallaşdırılmış (halqa + görünməmiş).
3. **posts_like:** idempotent toggle (ON CONFLICT) — ikiqat toxunma təhlükəsiz.
4. **RLS saxlanılır:** authenticated öz sətirini görür; service_role yox.
5. Media: Supabase Storage (public bucket, CDN URL) — app birbaşa yükləyir.
6. Push: M4 (axum) FCM; realtime: Supabase Realtime (yazır göstəricisi).

## C. Keçid planı (riski sıfıra endirən sıra)

- **Faza 1 (bu buraxılış, v0.99.0):** core/v3 qatı + AXIN tabı (stories bar +
  sonsuz feed + like/şərh optimistik). Köhnə tablar işləyir (AppEngine körpüsü).
- **Faza 2:** Çat + Snaps viewer V3-ə; profil V3 repository.
- **Faza 3:** Events/Map/Match V3; AppEngine tam silinir.
- Hər fazada: kompilyasiya + testlər + CI yaşıl; istifadəçi heç vaxt bozulmuş
  build almır.

## D. Test qapıları (əvvəlki kimi sərt)

- Unit: FeedRepository (fake api + in-memory Room), cursor idempotentliyi,
  optimistic like revert ssenarisi.
- Audit testləri: 0042 imzaları, FeedViewModel state machine, V3 qatı qaydaları.
- CI: 4 job (Service, Self-host, Native, Release) — 0.99.0.
