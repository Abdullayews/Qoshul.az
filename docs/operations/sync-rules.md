# Sinxronizasiya Qaydaları (REAL — 2026-12-12)

> Spesifikasiya §6-nın bu sistemdə real tətbiqi — APK ↔ M4 ↔ DB koordinasiyasının tək sənədi.

## 1. System of record (§6.1 — MÜTLƏQ)

**DB + server məntiqi avtoritetdir.** APK bunların heç birinin avtoriteti DEYİL və ola bilməz:

- istifadəçi identikliyi (JWT → `auth.uid()`), rollar, admin statusu
- coin balansı, XP, reward uyğunluğu, reklam cooldown
- tapşırıq (quest) tamamlanması, tədbir iştirakı
- kupon claim statusu, QR redeem statusu, email/telefon təsdiqi

## 2. Oxu/yazı axını (§6.2)

- Oxu: RPC (RLS + blok filtri) → JSONB → repo → StateFlow → UI.
- Yazı: UI → VM → repo → RPC (SECURITY DEFINER, tranzaksiya daxilində) → commit → cavab → keş → UI.
- **UI həssas əməliyyatı server təsdiqindən əvvəl „uğurlu“ göstərmir.**

## 3. Lokal keş (§6.3)

- V3 feed offline keşi — display-only; onlayn olanda pull-to-refresh ilə serverlə uzlaşır.
- Preferenslər (tema v.b.) — lokal; geri sinxron tələb etmir.
- Wallet/coin görünüşü — yalnız server cavabından göstərilir; lokal balans „birləşdirilmir“ (§6.5: coin — server həmişə qazanır).

## 4. Konflikt qaydaları (§6.5)

| Varlıq | Qayda |
|---|---|
| Profil | server-qəbul edilmiş son cavab canonical; köhnə keş üstə yazılmır |
| Preferens | optimistic + last-write (lokal) |
| Coin/wallet/XP | **server qeyd-şərtsiz qazanır**; heç vaxt merge YOX |
| Tapşırıq/reward | idempotent — təkrar eyni nəticə/qəbul rəddı |
| Kupon/QR | server tranzaksiyası avtoritetdir; APK-da QR göstərilməsi = redeem DEYİL |
| Feed | cursor keyset + `seen` dedup (client); server sıralaması canonical |

## 5. Offline (§6.7 — konservativ)

**İcazəli:** keşlənmiş profil/axın baxışı, tema, offline feed göstərilməsi.
**Qadağan (uğursuz sayılır):** offline coin, iştirak təsdiqi, reklam mükafatı, kupon redeem, QR „redeemed“ işarəsi, admin rol dəyişikliyi.
Bütün yazılar RPC-yə çatana qədər təsdiqsizdir — offline yazı növbəsi (queue) yalnız mətn qaralamaları üçün ola bilər (hal-hazırda yoxdur; ehtiyac yarananda operation-ID + idempotency ilə).

## 6. Auth sessiya (§6.8)

Token attach (supabase-kt) → expiry-də refresh → təhlükəli olmayan çağırışları təkrarla → refresh alınmadıqda lokal sessiyanı təmizlə → auth ekranına qaytar (lokal preferenslər qalır). Logout: server-side signout (sessiya ləğv) + lokal state təmizliyi.

## 7. API kompatibiliteti (§6.9)

- Additiv dəyişikliklər (`people_search_v3` əlavə olundu, köhnə `search_users` saxlanıldı).
- Mövcud APK-ları sındıran backend dəyişikliyi YAYIMLANMIR (M4 degrade-kontrakt D-082).
- Yeni məcburi sahə əvvəlcə optional olur, köhnə APK keçidindən sonra mandatory.

## 8. Deploy sırası (§6.10)

Backup → additiv sxem → backend (m4) → APK → monitor → backfill → (yalnız doğrulamadan sonra) köhnənin silinməsi.
APK, tətbiq olunmamış miqrasiyadan asılı BURAXILMIR (release gate: miqrasiya jobu Native-dən əvvəl yaşıl olmalıdır).

## 9. Realtime (§6.11)

Supabase realtime kanalı — söhbət/profil yenilənmələri (var, lazımlı yerlərdə). Hər sahəyə ekstra realtime YOX.

## 10. Observability (§6.12)

RPC adı + status + müddət: supabase log/m4 log-da; xəta kodları §7 cədvəli üzrə; token/parol/QR loglanmır.
