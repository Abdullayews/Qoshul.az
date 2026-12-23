# Əməliyyat: Backup & Bərpa (REAL — 2026-12-12)

> Spesifikasiya §9.2, §9.4. Mövcud: avtomatik gündəlik cron + manual deploy-öncəsi backup.

## 1. Avtomatik (mövcud)

- **Cron:** `30 3 * * * /home/ubuntu/bin/backup-qoshul.sh >> ~/backups/backup.log 2>&1`
- **Nə saxlanır:** `~/backups/qoshul-db-YYYYMMDD-HHMMSS.sql.gz` (pg_dump, gzip) + `storage-YYYYMMDD-HHMMSS.tar.gz` (obyekt storage).
- **Son nümunələr:** 2026-12-11, 2026-12-12 (hər biri ~350KB DB / ~2.4MB storage — seed mərhələ).

## 2. Deploy-öncəsi əl backupı (MƏCBUR addım)

```bash
TS=$(date +%Y%m%d-%H%M%S)
docker exec supabase-db pg_dump -U postgres -d postgres | gzip > ~/backups/qoshul-db-pre-$TS.sql.gz
# TƏSDİQ (oxuna bilmə yoxlaması — §9.2 "backup readable olmalı"):
gunzip -t ~/backups/qoshul-db-pre-$TS.sql.gz && echo BACKUP_OK
zcat ~/backups/qoshul-db-pre-$TS.sql.gz | head -5          # məzmun başlanğıcı görünür
```

## 3. Bərpa (yalnız son çarə — §9.8)

```bash
# 1) xəbərdarlıq: bərpa cari DB-ni əvəz edir — istifadəçi məlumatı qurban verilə BİLMƏZ (§0.2)
# 2) əvvəl təzə backup al (cari vəziyyət də qeyd olunsun)
gunzip -c ~/backups/qoshul-db-<TIMESTAMP>.sql.gz | \
  docker exec -i supabase-db psql -U postgres -d postgres
# 3) post-restore yoxlama:
docker exec supabase-db psql -U postgres -d postgres -tAc \
  "select count(*) from information_schema.tables where table_schema='public'"   # 55 gözlənilir
curl -s localhost:8000/rest/v1/ -o /dev/null -w '%{http_code}'                    # 401 gözlənilir
```

## 4. Məlum məhdudiyyətlər (§14-də "limitations" üçün)

- Backup-lar **eyni diskdədir** (`~/backups`) — spesifikasiya §9.2 "eyni disk kifayət etmir" xəbərdarlığına görə **off-site kopya hazırda YOXDUR**. → Hər həftə `scp`/object storage kopyası tövsiyə olunur (BLOCKER deyil — qeydə alınmış məhdudiyyət).
- Storage backupı obyekt metadata + faylları əhatə edir; test bərpası hələ aparılmayıb (yalnız integrit yoxlaması).
