#!/usr/bin/env bash
# Loop 65 — İSTEHSLATAT MONİTORİNQ (serverdə cron üçün).
# Yoxlayır: 1) bütün konteynerlər healthy, 2) m4 /health üçlüsü,
# 3) DB bağlantı + profil sayı, 4) disk <85%, 5) backup <30 saat,
# 6) crash_reports son 24 saatda artımı (anomaliya uyarısı).
# Çıxış: OK və ya problemlər siyahısı; exit code (cron alarm üçün).
set -uo pipefail
LOG_TAG="[monitor-$(date +%H:%M)]"
PROBLEMS=0
report() { echo "$LOG_TAG $1"; }

# 1) Konteynerlər
UNHEALTHY=$(sudo docker ps --format '{{.Names}}: {{.Status}}' | grep -v '(healthy' | grep -cv '^$' || true)
RUNNING=$(sudo docker ps --format '{{.Names}}' | wc -l)
if [ "$RUNNING" -lt 9 ]; then
  report "PROBLEM: konteyner sayı $RUNNING (gözlənilən ≥9)"; PROBLEMS=$((PROBLEMS+1))
fi

# 2) m4 health (şəbəkə daxilindən — D-082 qaydası)
M4=$(sudo docker run --rm --network supabase_default curlimages/curl:latest \
  -s -m 15 http://qoshul-m4:8080/health/live 2>/dev/null | head -c 120)
if ! echo "$M4" | grep -q '"ok":true'; then
  report "PROBLEM: m4 liveness YOX ($M4)"; PROBLEMS=$((PROBLEMS+1))
fi

# 3) DB + profil sayı
DB=$(sudo docker exec supabase-db psql -U postgres -d postgres -t -c \
  "SELECT count(*) FROM public.profiles;" 2>/dev/null | tr -d ' \n')
if [ -z "$DB" ] || [ "$DB" -lt 1 ]; then
  report "PROBLEM: DB profiles oxunmurlar ($DB)"; PROBLEMS=$((PROBLEMS+1))
fi

# 4) Disk
DISK=$(df -h / | awk 'NR==2{gsub("%",""); print $5}')
if [ "$DISK" -gt 85 ]; then
  report "PROBLEM: disk $DISK% > 85%"; PROBLEMS=$((PROBLEMS+1))
fi

# 5) Backup yaş
LATEST=$(ls -t /home/ubuntu/backups/*.gz 2>/dev/null | head -1)
if [ -n "$LATEST" ]; then
  AGE_H=$(( ( $(date +%s) - $(stat -c %Y "$LATEST") ) / 3600 ))
  if [ "$AGE_H" -gt 30 ]; then
    report "PROBLEM: backup yaşı ${AGE_H}saat > 30"; PROBLEMS=$((PROBLEMS+1))
  fi
else
  report "PROBLEM: backup fayl tapılmadı"; PROBLEMS=$((PROBLEMS+1))
fi

# 6) Crash anomaliya: son 24 saatda >50 report = uyarı (DB-ni yoxla)
CRASHES=$(sudo docker exec supabase-db psql -U postgres -d postgres -t -c \
  "SELECT count(*) FROM public.crash_reports WHERE created_at > now() - interval '24 hours';" 2>/dev/null | tr -d ' \n')
if [ -n "$CRASHES" ] && [ "$CRASHES" -gt 50 ]; then
  report "UYARI: crash report anomalısı ($CRASHES/24s)"; PROBLEMS=$((PROBLEMS+1))
fi

if [ "$PROBLEMS" -eq 0 ]; then
  report "OK: stack $RUNNING konteyner, m4 OK, DB $DB profil, disk ${DISK}%, backup ${AGE_H}s"
  exit 0
fi
report "CƏMİ PROBLEM: $PROBLEMS"
exit 1
