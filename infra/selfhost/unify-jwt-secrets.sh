#!/bin/sh
# ══════════════════════════════════════════════════════════════════════
# unify-jwt-secrets.sh — VAHİD JWT SİRRİNİN BƏRPASI (Loop 85, v2)
#
# PROBLEM (canlı VPS-də sübutla): 2026-12-28 Loop-84 bərpasından sonra
# sirrlər ÜÇ yerə parçalandı; ilk Loop-85 skripti KANON sirri işlək
# supabase-auth konteynerindən götürdü — həmin sirr 28 simvol idi.
# PostgREST-in dəyişməz tələbi: JWT secret ≥ 32 simvol
# ("The JWT secret must be at least 32 characters long.") → rest
# konteyneri CRASH-LOOP-da qaldı → BÜTÜN /rest/v1 RPC-lər öldü.
#
# HƏLL (v2): YENİ TƏSADÜFİ sirr — openssl rand -hex 22 → 44 simvol
# (≥32 zəmanətli; hex → sed/shell üçün təhlükəsiz). ANON/SERVICE
# key-lər bu sirrlə imzalanır, .env + service/.env.m4 yenilənir,
# bağlı xidmətlər recreate olunur, sağlamlıq yoxlaması aparılır.
#
# QEYD: sirr dəyişəndə KÖHNƏ istifadəçi sessiyaları etibarsız olur
# (JWT-lər yeni sirrlə imzalanır) — istifadəçilər yenidən daxil olmalı
# (Loop-84-də də belə idi; parollar DƏYİŞMİR).
#
# SKRİPTDƏN SONRA (mütləq!): çap olunan YENİ ANON_KEY GitHub CI
# secret-inə yazılmalı (scripts/gh_secret.py SUPABASE_ANON_KEY …) —
# yoxsa APK köhnə açar ilə qurulur və app 401 düşür (v0.129.0 dərsi).
#
# İstifadə (VPS-də, repo kökündən):
#   cd Qoshul.az/infra/selfhost && sh unify-jwt-secrets.sh
# ══════════════════════════════════════════════════════════════════════
set -eu

cd "$(dirname "$0")"

# ── 0) YENİ sirr: 44 hex simvol (PostgREST ≥32 tələbi, həmişə ödənilir) ──
JWT_SECRET="$(openssl rand -hex 22)"
LEN="$(printf %s "$JWT_SECRET" | wc -c | tr -d ' ')"
if [ "$LEN" -lt 32 ]; then
  echo "XƏTA: generasiya sirri $LEN simvol (<32) — PostgREST başlamaz."; exit 1
fi
echo "── 1) yeni JWT_SECRET ($LEN simvol — PostgREST ≥32 tələbi ödənilir)"

# ── 2) yeni ANON/SERVICE key-lər (generate-keys.sh semantikası) ──
b64u() { openssl enc -base64 -A | tr '+/' '-_' | tr -d '='; }
gen_token() {
  payload="$1"
  ph="$(printf %s "$payload" | b64u)"
  hh="$(printf %s '{"alg":"HS256","typ":"JWT"}' | b64u)"
  sig="$(printf '%s.%s' "$hh" "$ph" | openssl dgst -binary -sha256 -hmac "$JWT_SECRET" | b64u)"
  printf '%s.%s.%s' "$hh" "$ph" "$sig"
}
iat="$(date +%s)"
exp="$((iat + 5 * 3600 * 24 * 365))"
ANON_KEY="$(gen_token "{\"role\":\"anon\",\"iss\":\"supabase\",\"iat\":$iat,\"exp\":$exp}")"
SERVICE_ROLE_KEY="$(gen_token "{\"role\":\"service_role\",\"iss\":\"supabase\",\"iat\":$iat,\"exp\":$exp}")"

# ── 3) .env yenilənir + DUBlikat sətirlər təmizlənir (ilk dəyər qalır) ──
cp .env .env.bak.loop85v2
sed -i \
  -e "s|^JWT_SECRET=.*|JWT_SECRET=${JWT_SECRET}|" \
  -e "s|^ANON_KEY=.*|ANON_KEY=${ANON_KEY}|" \
  -e "s|^SERVICE_ROLE_KEY=.*|SERVICE_ROLE_KEY=${SERVICE_ROLE_KEY}|" \
  .env
awk -F= '!seen[$1]++' .env > .env.dedup && mv .env.dedup .env

# ── 4) m4 .env.m4 yenilənir (service key + sirrin sinonimliyi) ──
if [ -f ../../service/.env.m4 ]; then
  cp ../../service/.env.m4 ../../service/.env.m4.bak.loop85v2
  sed -i \
    -e "s|^SUPABASE_SERVICE_ROLE_KEY=.*|SUPABASE_SERVICE_ROLE_KEY=${SERVICE_ROLE_KEY}|" \
    ../../service/.env.m4
fi

# ── 5) bağlı xidmətlər recreate (db/AVASI!) ──
echo "── 5) auth/rest/api-gw/storage/realtime recreate…"
docker compose up -d --force-recreate auth rest api-gw storage realtime

# ── 6) m4 recreate (yeni service key ilə) ──
if [ -f ../../service/.env.m4 ]; then
  echo "── 6) qoshul-m4 recreate…"
  docker compose -f docker-compose.m4.yml --env-file ../../service/.env.m4 up -d
fi

# ── 7) PostgREST schema cache reload ──
echo "── 7) PostgREST schema cache reload…"
docker exec supabase-db psql -U postgres -d postgres -c "notify pgrst, 'reload schema';" || true

# ── 8) sağlamlıq yoxlaması: rest başlamalı (≥32 sirr) ──
echo "── 8) rest sağlamlıq yoxlaması (30 s gözlə)…"
ok=0
i=0
while [ $i -lt 15 ]; do
  st="$(docker inspect supabase-rest --format '{{.State.Health.Status}}' 2>/dev/null || echo starting)"
  run="$(docker inspect supabase-rest --format '{{.State.Status}}' 2>/dev/null || echo unknown)"
  if [ "$run" = "running" ] && [ "$st" = "healthy" ]; then ok=1; break; fi
  sleep 2; i=$((i+1))
done
if [ "$ok" != "1" ]; then
  echo "XƏTA: supabase-rest 30 s-də healthy olmadı — docker logs supabase-rest bax."
  docker logs supabase-rest --tail 10 2>&1 || true
  exit 1
fi
echo "   supabase-rest: healthy ✓"

echo ""
echo "✔ YENİ ANON_KEY (GitHub CI secret-inə yazılmalı: SUPABASE_ANON_KEY):"
echo "$ANON_KEY"
echo ""
echo "✔ YENİ SERVICE_ROLE_KEY (yalnız server — CI-yə YAZMA):"
echo "${SERVICE_ROLE_KEY}"
echo ""
echo "QEYD: .env və .env.m4 üçün .bak.loop85v2 ehtiyat nüsxəsi qoyuldu."
