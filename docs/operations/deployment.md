# Əməliyyat: Deployment (REAL prosedur — 2026-12-12)

> Spesifikasiya §9. Bu, REAL deployment üsulunu təsvir edir (systemd YOX — Docker; service adları real).

## 0. Pre-deploy yoxlamaları (§9.1)

```bash
# serverdə:
docker ps --format '{{.Names}}: {{.Status}}'          # hamısı healthy olmalı
df -h / | awk 'NR==2{print $5}'                        # <80% olmalı
free -m | awk 'NR==2{print $7}'                        # RAM available
ls -la ~/backups/ | tail -3                            # bu gecəki backup VAR olmalı
curl -s localhost:8080/health                          # m4 alive
```

## 1. Sıra (§6.10 expand-and-contract — MƏCBURİ)

1. **Backup** (bax: backup-restore.md — ad-hoc backup + verify).
2. **DB miqrasiya** (yalnız additiv): `docker cp 00NN.sql supabase-db:/tmp/ && docker exec supabase-db psql -U postgres -d postgres -v ON_ERROR_STOP=1 -f /tmp/00NN.sql` → canlı audit skripti ilə təsdiq (`scripts/audit_*.sh`).
3. **M4 deploy** (aşağıda).
4. **APK release** (CI tag → GitHub Releases).
5. **Monitorinq**: health log + docker stats 24 saat.

## 2. M4 deploy (§9.3)

```bash
cd ~/Qoshul.az
git pull origin main                    # deploy olunacaq commit-i YAZ
git log --oneline -1
cd infra/selfhost
docker compose -f docker-compose.m4.yml --env-file ../../service/.env.m4 up -d --build
```

⚠️ **Loop-31 dərsi:** `--env-file` `up` çağırışında MÜTLƏQ (yoxsa boş SERVICE_ROLE_KEY → jobs 401, /ai/chat AI_KEY_NOT_CONFIGURED).

**Post-deploy verify (§9.7):**
```bash
docker run --rm --network supabase_default curlimages/curl:latest \
  -s http://qoshul-m4:8080/health       # alive
docker run --rm --network supabase_default curlimages/curl:latest \
  -s http://qoshul-m4:8080/health/live  # liveness (m4 portları hostda YAYINLANMIR — şəbəkə daxilindən yoxla)
docker run --rm --network supabase_default curlimages/curl:latest \
  -s http://qoshul-m4:8080/health/ready # readiness
curl -s localhost:8000/rest/v1/ -o /dev/null -w '%{http_code}'   # 401 gözlənilir
docker logs qoshul-m4 --tail 50      # yeni kritik xəta YOX olmalı
docker ps --format '{{.Names}}: {{.Status}}' | grep -c healthy    # 10/10
```

## 3. APK release (CI vasitəsilə)

1. Lokal: testlər yaşıl → commit → push → `git tag -a vX.Y.Z -m "..."` → push tag.
2. CI 4 job: Service(axum) → Self-host Supabase(miqrasiya lint) → Native(test+APK) → Release(APK → GitHub Releases).
3. Yalnız hamısı yaşıl olanda release yayımlanır (release gate — §10.2, §11.5).

## 4. Versiya qeydləri (§10.3 artefakt integritliyi)

Hər deploy-da YAZ: tarix, git SHA, tag, APK versionName/versionCode, m4 imaj tarixi, miqrasiya №. Yer: `docs/operations/release-history.md` + bu hesabatların `docs/decisions.md`/`LOOP_LOG.md` qeydləri.

## 5. Miqrasiya intizamı (§9.4)

- Tətbiq olunmuş miqrasiya faylı REDAKTİR EDİLMİR (yeni fayl yazılır).
- `ON_ERROR_STOP=1` məcburidir; uğursuzluqda pəncərənin vəziyyəti gizlədilmir — tam rollback/fix planı yazılır.
- Hər miqrasiyadan sonra: sətir sayı + constraint yoxlaması + RPC canlı audit.
