#!/usr/bin/env bash
# ══════════════════════════════════════════════════════════════════
# Qoshul.az v0.107 SERVER DEPLOY — BİR KOMANDA (operator)
# 2026-12-12 · miqrasiyalar 0045-0048 + m4 0.22.0
#
# İstifadə (serverdə, repo kökündə):
#   bash infra/selfhost/apply_v0107.sh
#
# Nə edir:
#   0) pre-check: konteynerlər sağlam + disk yeri
#   1) əl backup (MƏCBUR — backup-restore.md §2)
#   2) git pull (e9f84f7+ olmalı)
#   3) miqrasiyalar 0045+0046+0047+0048 (ON_ERROR_STOP=1 — birində xəta
#      olsa DAVAM ETMİR, rollback lazımsız: DDL-lər idempotentdir)
#   4) m4 0.22.0 rebuild + restart (AI yaddaşı)
#   5) verify: health + taxonomy() + save_prefs imzası
# ══════════════════════════════════════════════════════════════════
set -euo pipefail
cd "$(dirname "$0")/../.."   # repo kökü

C_D="\033[1;32m"; C_R="\033[1;31m"; C_N="\033[0m"
step() { echo -e "\n${C_D}══ $1 ══${C_N}"; }
die()  { echo -e "${C_R}XƏTA: $1${C_N}"; exit 1; }

step "0) Pre-check"
docker ps --format '{{.Names}}: {{.Status}}' | grep -E "supabase-db|qoshul-m4" || die "supabase konteynerləri yoxdur"
df -h / | tail -1 | awk '{print "disk boş: "$4}'
[ -d ~/backups ] || mkdir -p ~/backups

step "1) Əl backup (pre-deploy)"
TS=$(date +%Y%m%d-%H%M%S)
docker exec supabase-db pg_dump -U postgres -d postgres | gzip > ~/backups/qoshul-db-pre-$TS.sql.gz
gzip -t ~/backups/qoshul-db-pre-$TS.sql.gz && echo "backup OK: ~/backups/qoshul-db-pre-$TS.sql.gz ($(du -h ~/backups/qoshul-db-pre-$TS.sql.gz | cut -f1))"

step "2) Kod"
git fetch origin main
git status --short | grep -q . && die "lokal dəyişikliklər var — əvvəl stash/commit et"
git pull origin main
echo "HEAD: $(git rev-parse --short HEAD)"
[ "$(git rev-list --count HEAD -- supabase/migrations/0048_taxonomy_server.sql)" -ge 1 ] || die "0048 commit-də yoxdur — pull alınmadı?"

step "3) Miqrasiyalar (0045-0048)"
for m in 0045_green_campus_spec 0046_load_home_privacy 0047_ai_chat_memory 0048_taxonomy_server; do
  f="supabase/migrations/$m.sql"
  [ -f "$f" ] || die "$f yoxdur"
  # 0046 gizlilik: təkrar tətbiqdən öncə xatırlat
  [ "$m" = "0046_load_home_privacy" ] && echo "  → GİZLİLİK BƏRPASI (istifadəçilər artıq yalnız ÖZ datalarını görəcək)"
  docker cp "$f" supabase-db:/tmp/ > /dev/null
  if docker exec supabase-db psql -U postgres -d postgres -v ON_ERROR_STOP=1 -f "/tmp/$m.sql" > /tmp/$m.out 2>&1; then
    echo "  ✓ $m"
  else
    echo "  ✗ $m — /tmp/$m.out:"; tail -5 /tmp/$m.out | sed 's/^/     /'
    die "miqrasiya dayandı — backup: ~/backups/qoshul-db-pre-$TS.sql.gz"
  fi
done

step "4) m4 0.22.0 (AI yaddaşı)"
cd infra/selfhost
docker compose -f docker-compose.m4.yml --env-file ../../service/.env.m4 up -d --build 2>&1 | tail -2
cd ../..

step "5) Verify"
sleep 4
docker run --rm --network supabase_default curlimages/curl -s http://qoshul-m4:8080/health \
  && echo " ← m4 health" || die "m4 health alınmadı"
docker exec supabase-db psql -U postgres -d postgres -t -A -c \
  "select 'taxonomy şəhər: ' || count(*) from public.ref_cities" | grep -q "taxonomy" \
  && docker exec supabase-db psql -U postgres -d postgres -t -A -c \
  "select count(*) from public.ref_cities" \
  && echo "  ← ref_cities (79 gözlənilir)"
docker exec supabase-db psql -U postgres -d postgres -t -A -c \
  "select count(*) from pg_proc p join pg_namespace n on n.oid=p.pronamespace \
   where n.nspname='public' and p.proname='save_prefs' and pg_get_function_identity_arguments(p.oid) like '%p_ui_lang%'" \
  | { read n; [ "$n" -ge 1 ] && echo "  save_prefs 3-param ✓" || die "save_prefs(p_ui_lang) yoxdur!"; }

echo -e "\n${C_D}══ BITDI — v0.107 serverdədir. APK: github.com/Abdullayews/Qoshul.az/releases/tag/v0.107.0${C_N}"
