# Əməliyyat: Monitorinq və Loglar (REAL — 2026-12-12)

> Spesifikasiya §13. Mövcud avtomatika + manual izləmə nöqtələri.

## 1. Avtomatik health (mövcud)

**Cron (hər 6 saat):** `~/bin/health-check.sh` → `~/backups/health.log`
- Ölmüş konteynerləri avtomatik start edir (`docker start`)
- Yoxlayır: REST `/rest/v1/` (401 gözlənilir), M4 `/health/live`, disk %, RAM
- ⚠️ 2026-12-12 düzəliş: M4 yoxlaması əvvəl `localhost:8080` ilə ÇATILMAZ idi (portlar hosta yayınlanmır — health.log-da tarixi `CURL_FAIL`-lər); indi docker şəbəkəsindən yoxlanır (`docker run --network supabase_default curlimages/curl → http://qoshul-m4:8080/health/live`)
- Xəbərdarlıq sətirləri: `!! XƏBƏRDARLIQ: ...` — log-da axtarılır

## 2. Health endpointləri

| Endpoint | Nə yoxlayır | Kanal |
|---|---|---|
| `GET /health` | m4 prosesi yaşayır (köhnə, uyğunluq üçün qalır) | m4 |
| `GET /health/live` | liveness — proses cavab verir | m4 (yeni) |
| `GET /health/ready` | readiness — konfiq + asılılıqlar qəbul edilir | m4 (yeni) |

Sirlər/daxili detallar cavabda YOXDUR (§9.6) — status + adlar.

## 3. Manual yoxlama nöqtələri (insident vaxtı)

```bash
docker ps --format '{{.Names}}: {{.Status}}'          # hamısı Up/healthy
docker logs qoshul-m4 --tail 100                        # xəta axtarışı
docker logs supabase-db --tail 50                      # DB log
df -h / && free -m                                     # resurslar
tail -50 ~/backups/health.log                          # trend
tail -20 ~/backups/backup.log                          # backup uğuru
```

## 4. Log qaydaları (§13.1)

- m4 logları: strukturlaşdırılmış sətir (modul + status); TOKEN/PAROL/QR-payload loglanmır (§13.1 qadağası — kod auditində təsdiq).
- DB: `activity_log` + `analytics_events` cədvəlləri — təhlükəsiz istinadlar (user id, əməliyyat növü), xam məzmun YOX.

## 5. Reconciliation sorğuları (§5.3)

```sql
-- coin balansı vs ledger (0 sətir gözlənilir):
SELECT t.user_id FROM coin_transactions t
GROUP BY t.user_id HAVING SUM(t.amount) < 0;
```

## 6. Alert hədəfləri (§13.3 — hazırda health.log + insan icmalı)

Tövsiyə (gələcək): disk >85%, REST ≠401, m4 cavabsız, wallet mismatch >0, anormal reward həcmi — cron skriptinə email/FCM bildirişi əlavə oluna bilər; hazırda 6-saatlıq health cron + gündəlik backup log icmalı ilə əvəz olunur (məhdudiyyət kimi qeydə alınıb).
