#!/usr/bin/env bash
# rpc_audit.sh — app-in çağırdığı BÜTÜN RPC-lərin serverdə mövcudluğu.
set -u
docker exec supabase-db psql -U postgres -d postgres -tAc \
  "SELECT proname FROM pg_proc p JOIN pg_namespace n ON n.oid=p.pronamespace WHERE n.nspname='public' AND p.prokind='f'" \
  | sort -u > /tmp/server_funcs.txt
echo "server funksiyaları: $(wc -l < /tmp/server_funcs.txt)"

MISS=0
while read -r fn; do
  [ -z "$fn" ] && continue
  if ! grep -qx "$fn" /tmp/server_funcs.txt; then
    echo "YOXDUR: $fn"; MISS=$((MISS+1))
  fi
done < /tmp/rpc_audit_list.txt
echo "audited: $(grep -c . /tmp/rpc_audit_list.txt), yoxdur: $MISS"
