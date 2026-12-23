# Əməliyyat: Rollback (REAL plan — 2026-12-12)

> Spesifikasiya §9.8. Prinsip: additiv sxem dəyişiklikləri sayəsində backend rollback-u mümkündür; data itirən avtomatik DB rollback QADAĞDIR.

## 1. APK rollback

- APK OTA yayılmır (GitHub Releases) → istifadəçi tərəfində rollback YOXDUR; əvəzinə **düzəldici yeni release** təqdim edilir.
- Kritik APK xətasında: təcili `vX.Y.Z+1` fix release (CI qapıları saxlanılır).

## 2. M4 rollback (container)

```bash
# son işlək imajı saxlanılır (docker images qoshul-m4):
docker images qoshul-m4 --format '{{.ID}} {{.CreatedSince}}'
cd ~/Qoshul.az && git checkout <öncəki-işlək-commit>
cd infra/selfhost
docker compose -f docker-compose.m4.yml --env-file ../../service/.env.m4 up -d --build
curl -s localhost:8080/health/live && curl -s localhost:8080/health/ready
```
Degrade-kontrakt (D-082): m4 tam sıradan çıxsa belə APK işləyir (push/mail/AI admin funksiyaları səssiz deqradasiya).

## 3. DB miqrasiya rollback

- İNKİŞAF ETİRİŞİ: **tətbiq olunmuş miqrasiya faylı redaktə olunmur**; rollback = **yeni düzəldici miqrasiya** (`00NN_rollback_*.sql`).
- Ən pis hal (sxem korlanması): `~/backups/qoshul-db-*.sql.gz` bərpası (backup-restore.md §2) — yalnız son çarə, istifadəçi məlumatı qurban edilə bilməz (§0.2).
- Additiv dəyişiklik siyasəti sayəsində adətən rollback = köhnə RPC-ni saxlamaq (silinmir).

## 4. Konfiq/proxy rollback

- `.env.m4` dəyişikliyi: fayl git-da YOX (yalnız serverdə) → əvvəlki dəyərlər admin qeydində saxlanılmalı; dəyişiklikdən əvvəl `cp .env.m4 .env.m4.bak-<tarix>`.
- Reverse proxy (supabase-caddy/envoy): toxunulmur — M4 deploy port/route dəyişməz.

## 5. Rollback qərar ağacı

1. APK-da xəta → fix-release (rollback YOX).
2. m4-də xəta → köhnə imaj/commit ilə yenidən qurulma + health verify.
3. DB-də xəta → düzəldici miqrasiya; mümkün deyilsə → backup bərpası (yalnız bu gecəki backup + istifadəçi xəbərdarlığı).
