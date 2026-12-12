# Release Tarixçəsi (APK — GitHub Releases)

> Spesifikasiya §8.8/§13.4. Hər release: tag + APK + qeydlər. Repo: github.com/Abdullayews/Qoshul.az/releases

| Tag | versionCode | Tarix | Əsas dəyişiklik | DB miqrasiya |
|---|---|---|---|---|
| **v0.106.0** | **117** | **2026-12-12** | **Green Campus spec: Home bərpası (Git 90ac12c^), ankerli seçimlər, real Haversine məsafə, tam-ay tarix zolağı, yeni mükafat cədvəli, kupon UX (QR 220dp, kod gizli, expand), Dil seçici (AZ/RU/EN + L10n + Kiril font subset), Qoşa AI, tab-back tarixçəsi; 641 test yaşıl** | **0045** |
| **v0.105.0** | **116** | **2026-12-12** | **Delivery-spec uyğunluq: arxitektura sənədləri (12 fayl), m4 health/live+ready, m4 0.21.0** | — |
| v0.104.0 | 115 | 2026-12-11 | Faza 6-a: köhnə Kəşf silindi (1398 sətir ölü kod); Axın yeganə ana səth | — |
| v0.103.0 | 114 | 2026-12-11 | Faza 5: V3 Axın axtarışı (Axın daxili nəticələr; insan→söhbət) | 0044 |
| v0.102.0 | 113 | 2026-12-10 | Faza 4: canlı kamera stories (SnapCameraSheet Axından) | 0043* |
| v0.101.0 | 112 | 2026-12-10 | Faza 3: şərh CommentsSheet (axın daxili), repost | — |
| v0.100.0 | 111 | 2026-12-10 | Faza 1-2: V3 axın (cursor feed + stories bar + offline keş) | 0040-0042* |
| v0.99.0 | 110 | 2026-12-09 | V3 infrastruktur (V3Api/repo), axtarış keçidi qeydi | — |
| v0.98.0 – v0.96.0 | 107-109 | 2026-12 | Turlar/Tərəfdaşlar/Tədbirlər mərhələləri | — |
| v0.104.1-beta / v0.104.2-beta | — | 2026-12 | V2 master-spec mərhələsi | — |
| v0.95.0-beta … | — | 2026-11 | V1 loops (1-50): engine, xəritə, söhbət, kupon, QR, XP | 0000-0039 |

(*dəqiq miqrasiya nömrələri `supabase/migrations/` tarixçəsi ilə uzlaşdırılır — `_qoshul_migrations` qeydi serverdə avtoritetdir.)

## Versiya əlaqəsi

- **APK**: semver-a bənzər `0.MINOR.PATCH` + monoton `versionCode`.
- **DB**: miqrasiya № (avtoritet: `_qoshul_migrations`).
- **M4**: `service/Cargo.toml` versiyası (hazırda 0.20.0) — APK-dan müstəqil.
- Yeni release qaydası: DB additiv → m4 → APK (bax: deployment.md §1).


## v0.106.0 — SERVER RUNBOOK (operator üçün, 2026-12-12)

CI 4/4 yaşıl, Release yayımlandı (Qoshul.az-v0.106.0.apk, 18 MB).
Serverdə icra edilməli (sıra — deployment.md §1):

```bash
# 0. Pre-deploy (§9.1)
docker ps --format '{{.Names}}: {{.Status}}'   # hamısı healthy
ls -la ~/backups/ | tail -3                     # gecəlik backup VAR

# 1. Backup (ad-hoc, bax backup-restore.md)
cd ~/Qoshul.az && git pull origin main && git log --oneline -1   # a89262d olmalı

# 2. Miqrasiya 0045 (yalnız ADDİTİV — backup-dan sonra):
docker cp supabase/migrations/0045_green_campus_spec.sql supabase-db:/tmp/
docker exec supabase-db psql -U postgres -d postgres -v ON_ERROR_STOP=1   -f /tmp/0045_green_campus_spec.sql

# 0045 daxilində: groups CHECK regex (A-Za-z0-9_- 3-32) + create_group RPC
# + groups_username_lc_uniq; profiles.ui_lang; on_email_verified_award
# trigger (auth.users, +5 bir dəfə); user_coupons venue_name/label backfill;
# user_coupons_used_retention_idx + purge_used_coupons_30d().

# 3. M4 deploy — LAZIM DEYİL (service/ bu release-də DƏYİŞMƏYİB; 0.21.0 qalır)

# 4. Verify (§9.7)
docker exec supabase-db psql -U postgres -d postgres -c   "select constraint_definition from information_schema.check_constraints where constraint_name='groups_username_format';"
# → '^[A-Za-z0-9_-]{3,32}$' gözlənilir
docker exec supabase-db psql -U postgres -d postgres -c   "select count(*) from information_schema.triggers where trigger_name='trg_email_verified_award';"
docker exec supabase-db psql -U postgres -d postgres -c \
  "select proname from pg_proc where proname='fn_save_prefs';"
# → fn_save_prefs gözlənilir (p_ui_lang DEFAULT NULL ilə — v0.106.0 pariteti)
# → 1 gözlənilir
```
