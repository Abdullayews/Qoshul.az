# Əməliyyat: Env Konfiqurasiya Referansı (2026-12-12)

> Spesifikasiya §12. Bu sənəd YALNIZ açar ADLARINI saxlayır — dəyərlər heç vaxt burada YOXDUR (§12.3).

## 1. M4 servisi (`service/.env.m4` — yalnız SERVER-də; repo-da `.env.example` placeholder)

| Açar | Mənbə/Sahib | Təyinat |
|---|---|---|
| `SUPABASE_URL` | infra | daxili gateway URL (api-gw) |
| `SUPABASE_SERVICE_ROLE_KEY` | infra SİR | service-role əməliyyatları (jobs/admin) — YALNIZ serverdə |
| `ADMIN_TOKEN` | admin SİR | /jobs/*, /admin/* qoruması |
| `GOOGLE_ANDROID_CLIENT_ID` | auth | APK Credential Manager |
| `GOOGLE_WEB_CLIENT_ID` | auth | m4 /config çıxışı |
| `GOOGLE_CLIENT_IDS` | auth | /config massivi |

CI (GitHub Actions secrets): imzalama keystore+parollar, `SUPABASE_*`, `AI_KEY` (AI çat), `BREVO_API_KEY` (mail), push/FCM hesab məlumatları — workflow-da istinad olunur, log-lanmır.

## 2. Konfiq sahibliyi (§12.2)

| Dəyər | Növ | Sahib |
|---|---|---|
| appId/minSdk/targetSdk/versiya | build-time Android | `android-app/app/build.gradle.kts` |
| supabase-kt URL+anon key | runtime APK | `QoshulApplication`/CI (D-149: secret qoyulanda canlı, yoxsa PLACEHOLDER) |
| M4 env | runtime backend | server `.env.m4` (compose `--env-file`) |
| DB parollar/JWT | infra | supabase docker `.env` (serverdə) |
| İmzalama | APK release | CI secrets (keystore repo-da YOX) |

## 3. Qaydalar

- Sirlər commit/push/log/release qeydlərində YOXDUR (audit: `git log -p` grep + secrets skaneri CI-də).
- Aşkar olunan sir DƏRHAL rotate olunur (sonuncu dəfə: commit tarixçəsi təmiz saxlanılır).
- Debug APK prod-a yönlənmir: debug variant PLACEHOLDER rejimindədir (D-149), release yalnız CI imzası ilə prod-a çıxır.
- Dev/Staging/Prod ayrılığı: hazırda TEK prod mühiti var (dev = CI + lokal test mühiti); staging ayrı mühit YOXDUR — qeydə alınmış məhdudiyyət.
