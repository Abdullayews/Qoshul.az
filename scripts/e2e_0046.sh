#!/usr/bin/env bash
# e2e_0046.sh — 0046 RPC-lərinin CANLI uçurdan e2e testi.
# (Auth flow: admin user yarat → sign in → save_profile → RPC-lər)
# İstifadə: serverdə `bash scripts/e2e_0046.sh` (repo kökündən).
# Qeyd: test istifadəçisi yaradır — bitincə cleanup.sh ilə silinir.
set -u
ENV="${QOSHUL_ENV:-$HOME/Qoshul.az/infra/selfhost/.env}"
ANON=$(grep '^ANON_KEY=' $ENV | cut -d= -f2)
SROLE=$(grep '^SERVICE_ROLE_KEY=' $ENV | cut -d= -f2)
BASE="${QOSHUL_BASE:-https://supabase.qoshul.com}"
TS=$(date +%s)
EMAIL="e2etest${TS}@qoshul.az"

curl -s -X POST "$BASE/auth/v1/admin/users" \
  -H "apikey: $SROLE" -H "Authorization: Bearer $SROLE" -H "Content-Type: application/json" \
  -d "{\"email\":\"$EMAIL\",\"password\":\"Probetest123!\",\"email_confirm\":true}" > /dev/null

TOK=$(curl -s -X POST "$BASE/auth/v1/token?grant_type=password" \
  -H "apikey: $ANON" -H "Content-Type: application/json" \
  -d "{\"email\":\"$EMAIL\",\"password\":\"Probetest123!\"}" \
  | python3 -c 'import json,sys; print(json.load(sys.stdin)["access_token"])')

rpc() { # $1=fn $2=json $3=label
  R=$(curl -s -X POST "$BASE/rest/v1/rpc/$1" \
    -H "apikey: $ANON" -H "Authorization: Bearer $TOK" -H "Content-Type: application/json" \
    -d "$2")
  echo "── $3: $R"
}

echo "tok=${#TOK} chars"
echo "── save_profile (onboarded):"
curl -s -o /dev/null -w '%{http_code}\n' -X POST "$BASE/rest/v1/rpc/save_profile" \
  -H "apikey: $ANON" -H "Authorization: Bearer $TOK" -H "Content-Type: application/json" \
  -d '{"p_first_name":"E2e","p_last_name":"Test","p_city":"Bakı","p_status":"student","p_onboarded":true,"p_username":"e2e.test","p_photo_count":1}'

rpc badge_grant '{"p_key":"firstEvent"}' "badge_grant"
rpc my_badges '{}' "my_badges"
rpc my_venue_ledger '{"p_limit":20}' "my_venue_ledger"
rpc business_apply '{"p_kind":"TOUR","p_name":"E2e Tur","p_contact":"+994501234567"}' "business_apply"
rpc load_taxonomy '{}' "load_taxonomy (qısa)"
