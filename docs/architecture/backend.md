# Backend Arxitekturası — M4 (Rust/axum) — REAL audit (2026-12-12)

> Spesifikasiya §1.2 auditi + §4-ün real kodbazaya tətbiqi. Qeyd: mərkəzi "Rust backend" = **M4 mikroservisi** (`service/`, crate `qoshul-service` v0.20.0). Əsas business logic isə PostgreSQL RPC-lərindədir (bax: database.md) — M4 onu əvəz etmir, tamamlayır.

## 1. Bölmə faktları

| Parametr | Dəyər |
|---|---|
| Rust versiyası | 1.85 (edition 2021) |
| Framework | axum =0.8.9, tokio =1.54.1 (full) |
| HTTP klient | reqwest 0.13.5 (Supabase REST/FCM/Brevo/OpenAI çağırışları) |
| Auth | jsonwebtoken =11.1.0 (Supabase JWT verify) |
| Serde | serde/serde_json — typed modellər |
| Testlər | `service/tests/service_test.rs` + fixtures (tower util) |
| Deploy | docker compose (`infra/selfhost/docker-compose.m4.yml`), `supabase_default` şəbəkəsi |
| Konfiq | `service/src/config.rs` — **yalnız env-dən** (.env.m4; hardkod YOX — §4.10 ✅) |

## 2. Modullar (§2.3 uyğun)

```
service/src/
  main.rs     — binary (Axum server up + graceful degrade)
  lib.rs      — router: public/protected qrupları, /health
  config.rs   — env konfiq (SUPABASE_URL, SERVICE_ROLE_KEY, ADMIN_TOKEN, GOOGLE_* — dəyərlər YALNIZ env-də)
  auth.rs     — JWT doğrulama + ADMIN_TOKEN qoruması (/config public)
  admin.rs    — admin panel API (reports, profiles, reviews, actions)
  jobs.rs     — idempotent joblar: reminders / moderation / deletion
  fcm.rs      — FCM HTTP v1 push (device tokenları)
  mail.rs     — Brevo mail inteqrasiya nöqtəsi
  ai_chat.rs  — AI çat (AI key konfiqsiz → 503 AI_KEY_NOT_CONFIGURED)
  supabase.rs — Supabase REST klienti (service-role)
```

## 3. Marşrutlar (REAL)

**Public:** `GET /health`, `GET /config` (Google client ID-lər), `POST /ai/chat`
**Protected (ADMIN_TOKEN/JWT):** `POST /jobs/{reminders,moderation,deletion}/run`, `GET /admin/reports`, `POST /admin/reports/{id}`, `POST /admin/profiles/{id}`, `POST /admin/reviews/{id}`, `GET /admin/actions`

**Health (§9.6):** `GET /health` — liveness (proses yaşayır). `GET /health/live` + `GET /health/ready` — bu buraxılışda əlavə olunur (readiness = konfiq + asılılıqlar yoxlaması).

## 4. §4 tələblərinin real qiymətləndirməsi

| Tələb | Vəziyyət |
|---|---|
| Qat ayrılığı (handler→auth→validasiya→service→DB) | ✅ handler-lər incə; işçilik modullarda |
| Typed modellər (serde) | ✅ bütün cavablar typed struct |
| Typed xətalar, iç detal YOX | ✅ xəta cavabları safe kodlarla (məs. `AI_KEY_NOT_CONFIGURED`); SQL/stack YOX |
| AuthenticatedUser middleware-dən | ✅ identiklik JWT-dən verify olunur; body userId etibarsızdır. Admin hərəkətlərində ADMIN_TOKEN qoruması var |
| Atomik coin tranzaksiyaları + idempotency | ✅ (SQL-də: RPC-lər `SECURITY DEFINER` + FOR UPDATE + idempotent insert) — m4 jobları idempotent dizaynlı (jobs.rs) |
| QR token crypto-random + hash | ✅ DB tərəfində (bax: database.md §QR) — m4 QR-yə toxunmur |
| Konfiq env-dən | ✅ config.rs; .env.m4 yalnız serverdə, repo-da YALNIZ .env.example (placeholder) |

## 5. Degrade kontraktı (D-082)

M4 yeridilməsə də APK işləyir: push/mail/AI/admin features səssiz deqradasiya edir; `/health` açıq qalır. Bu, §6.9 APK-kompatibilitə siyasətinin real nümunəsidir — yeni M4 buraxılışı köhnə APK-ları sındırmır.

## 6. Deploy (qısa — tam: operations/deployment.md)

```bash
cd ~/Qoshul.az && git pull origin main          # repo sinxron
cd infra/selfhost
docker compose -f docker-compose.m4.yml --env-file ../../service/.env.m4 up -d --build
docker run --rm --network supabase_default curlimages/curl:latest -s http://qoshul-m4:8080/health  # + /health/live, /health/ready
```
⚠️ Loop 31 dərsi: `--env-file` SİZ `up` çağırışında da olmalıdır — əks halda konteyner boş SERVICE_ROLE_KEY ilə qalxır.
