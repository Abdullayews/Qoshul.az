# Qoshul.az — Sistem İcmalı (System Overview)

> Bu sənəd REAL implementasiyanı təsvir edir (audit: 2026-12-12). Mənbə: repo + canlı server auditi (STAGE A, spesifikasiya §1.4).
> Spesifikasiyanın özü: `docs/specs/2026-12-11_qoshul_delivery_specification.md` (verbatim, 1650 sətir).

## 1. Nədir

**Qoshul.az** — Azərbaycan üçün sosial tətbiq (Instagram/Snapchat dili: axın, stories, söhbət, xəritə, tədbirlər, turlar, kuponlar, XP/coin). Monorepo, üç komponent:

| Komponent | Texnologiya | Yer | Rolu |
|---|---|---|---|
| Android APK | Kotlin 2.4.21 + Compose 1.12 (BOM 2026.09.00), AGP 9.5.0 | `android-app/` | İstifadəçi təcrübəsi, lokal təqdimat state-i |
| M4 servisi | Rust 1.85 + axum 0.8.9 (tokio) | `service/` | Etibarlı server məntiqi: FCM push, idempotent joblar, admin panel API, AI çat, mail |
| Verilənlər bazası | PostgreSQL 17.6 (Supabase self-host) | `supabase/` (miqrasiyalar) + serverdə docker stack | Davamlı ortaq qeydlər, tranzaksiya bütövlüyü — **system of record** |

## 2. İnfrastruktur (canlı, 89.168.117.146 — Oracle A1, Ubuntu, Docker)

- **Supabase stack** (docker): `supabase-db` (PostgreSQL 17.6, aarch64), `supabase-auth` (GoTrue), `supabase-rest` (PostgREST), `supabase-storage`, `supabase-realtime`, `supabase-envoy` (API gateway), `supabase-caddy` (TLS), `supabase-imgproxy`, `supabase-studio` — hamısı `healthy`.
- **qoshul-m4** — axum servisi: `infra/selfhost/docker-compose.m4.yml` + `service/.env.m4` ilə; `supabase_default` şəbəkəsində (host portu AÇIQ DEYİL — yalnız gateway daxilindən çatılır). Restart policy: `unless-stopped`.
- **Backup**: cron `30 3 * * *` → `~/bin/backup-qoshul.sh` → `~/backups/qoshul-db-*.sql.gz` (pg_dump) + `storage-*.tar.gz`. Son təsdiqlənmiş: 2026-12-12 03:30.
- **Health cron**: hər 6 saat `~/bin/health-check.sh` — ölmüş konteynerləri start edir, REST (`/rest/v1/` → 401 gözlənilir), M4 `/health`, disk %, RAM yoxlayır, `~/backups/health.log`-a yazır.

## 3. Məlumat axını (spesifikasiya §6.2-yə uyğun real axın)

**Oxu:** APK → HTTPS (PostgREST RPC / m4 via envoy) → RLS + `auth.uid()` → SQL funksiyası → JSONB → APK repository (Result) → ViewModel StateFlow → Compose UI.

**Yazı:** İstifadəçi hərəkəti → ViewModel → Repository → RPC (`SECURITY DEFINER` + RLS + blok filtri) → DB tranzaksiya → commit → JSONB cavab → lokal keş → UI.

Həssas əməliyyat (coin, reward, QR redeem, attendance) **yalnız server tərəfdə** həll olunur — APK heç vaxt balans/ödəniş/QR statusunu müəyyən edə bilməz (bax: `docs/operations/sync-rules.md`).

## 4. Kim nəyə sahibdir (§15)

- **Kotlin/APK** — klient təcrübəsi, lokal təqdimat state-i, offline keş (display-only).
- **Rust (m4)** — etibarlı server məntiqi: push, joblar (reminder/moderation/deletion), admin API, AI çat.
- **PostgreSQL** — davamlı ortaq qeydlər, tranzaksiya bütövlüyü, RLS. 55 cədvəl, 173 RPC, 36 miqrasiya (`0000`–`0044`).
- **API kontraktı** — `docs/architecture/api-contracts.md`.

## 5. CI/CD

`.github/workflows/native.yml` — 4 job (hər push/tag):
1. **Service (axum)** — `cargo fmt --check` + `clippy` + `test` + `build --release` (§10.1).
2. **Self-host Supabase** — miqrasiya lint + sıra yoxlaması + sxem konsistensiyası.
3. **Native (Kotlin + Compose)** — test suite (570 test) + imzalı release APK.
4. **Release** — tag push → APK GitHub Releases-ə (yalnız hamısı yaşıl olanda).

## 6. Versiya əlaqəsi (§8.7)

- APK: `versionName 0.104.0` / `versionCode 115` ( növbəti: 0.105.0/116)
- m4 servisi: `service/Cargo.toml` → `0.20.0` (APK-dan müstəqil buraxılır)
- DB sxemi: miqrasiya № `0044` (son tətbiq olunan)
- Bu üçü eyni deyil və olmamalıdır — lakin deploy sırası: əvvəl DB (additiv), sonra m4, sonra APK (§6.10 expand-and-contract).
