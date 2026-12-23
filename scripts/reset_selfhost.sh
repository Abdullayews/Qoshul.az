#!/usr/bin/env bash
# ═══════════════════════════════════════════════════════════════════════
# reset_selfhost.sh — DB-ni TAM sıfırlayıb supabase/migrations/*.sql fayllarını
# SIRA ilə tətbiq edərək yenidən qurur (D-167 playbook — serverdə bir dəfə
# əl ilə edilən addımların avtomatlaşdırması).
#
# Nə edir:
#   0. pg_dump backup (BACKUP_DIR/pre_reset_<vaxt>.sql.gz)
#   1. drop schema public cascade + graphql_public; truncate auth.users
#   2. create schema public + graphql_public + istifadə hüquqları
#   3. BÜTÜN migration-lar SIRA ilə (0000_extensions-dan sonuncuya qədər),
#      ON_ERROR_STOP=1. Hər fayl öz grant-larını özü verir:
#      0000 extensions-u `extensions` sxemində yaradır (istehsaldakı yeri),
#      0031 API rollarına ən az hüquq verir. Skript ayrıca grant əlavə etMİR:
#      əvvəlki 4-cü addım anon/authenticated-ə geniş cədvəl, funksiya və
#      sequence hüquqları verirdi və 0031-in nəticəsini geri alırdı.
#   4. registry (_qoshul_migrations) — hər faylın adı (on conflict do nothing)
#   5. PostgREST schema cache reload
#
# İstifadə (repo kökündən, db konteyneri işlərkən):
#   bash scripts/reset_selfhost.sh
#   DB_CONTAINER=<konteyner> BACKUP_DIR=<qovluq> bash scripts/reset_selfhost.sh
#     — başqa konteyner (məsələn test bazası). Default: supabase-db, ~/backups.
#
# DİQQƏT: public sxemasındakı bütün cədvəlləri və bütün istifadəçı hesablarını
# silir. İstehsalda yalnız sahibin yazılı icazəsi ilə.
# ═══════════════════════════════════════════════════════════════════════
set -euo pipefail

REPO_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
ENV_FILE="${REPO_ROOT}/infra/selfhost/.env"
MIG_DIR="${REPO_ROOT}/supabase/migrations"
DB_CONTAINER="${DB_CONTAINER:-supabase-db}"
BACKUP_DIR="${BACKUP_DIR:-$HOME/backups}"

[ -f "$ENV_FILE" ] || { echo "XƏTA: $ENV_FILE yoxdur"; exit 1; }

PSQL="docker exec -i $DB_CONTAINER psql -U supabase_admin -d postgres"

echo "── 0. BACKUP"
mkdir -p "$BACKUP_DIR"
BK="$BACKUP_DIR/pre_reset_$(date +%Y%m%d_%H%M).sql.gz"
docker exec "$DB_CONTAINER" pg_dump -U supabase_admin -d postgres --clean --if-exists 2>/dev/null | gzip > "$BK"
echo "   $BK"

echo "── 1. WIPE (public + graphql_public + auth.users)"
# auth cədvəllərinin bir hissəsini (refresh_tokens, flow_state) auth xidməti
# ilk işə düşəndə yaradır; təzə konteynerdə, xidmət işə düşməmiş onlar yoxdur.
$PSQL -q -v ON_ERROR_STOP=1 <<'SQL'
drop schema if exists public cascade;
drop schema if exists graphql_public cascade;
do $$
begin
  if to_regclass('auth.users') is not null then
    truncate auth.users cascade;
  end if;
  if to_regclass('auth.refresh_tokens') is not null then
    delete from auth.refresh_tokens;
  end if;
  if to_regclass('auth.flow_state') is not null then
    delete from auth.flow_state;
  end if;
end $$;
SQL
# istifadə olunmuş bazada 0006/0019-in storage siyasətləri artıq var —
# migrate yenidən yaradacağı üçün köhnələri sil (CREATE POLICY idempotent deyil)
$PSQL -q -v ON_ERROR_STOP=1 <<'SQL'
do $$
declare r record;
begin
  if exists (select 1 from pg_namespace where nspname = 'storage') then
    for r in select schemaname, tablename, policyname from pg_policies where schemaname = 'storage'
    loop
      execute format('drop policy if exists %I on %I.%I', r.policyname, r.schemaname, r.tablename);
    end loop;
  end if;
end $$;
SQL

echo "── 2. SXEMLƏR (API rollarına yalnız USAGE — istehsaldakı vəziyyət;
       extensions sxemini və extension-ları 0000_extensions.sql yaradır)"
$PSQL -q <<'SQL'
-- istehsaldakı kimi: sxemanın sahibi postgres, obyektlərin sahibi isə migration-ları
-- işə salan roldur (supabase_admin)
create schema public authorization postgres;
create schema graphql_public;
grant usage on schema public to postgres, supabase_admin, supabase_auth_admin,
  supabase_storage_admin, authenticator, authenticated, anon, service_role;
grant all on schema public to postgres, supabase_admin;
grant usage on schema graphql_public to postgres, supabase_admin, supabase_auth_admin,
  supabase_storage_admin, authenticator, authenticated, anon, service_role;
comment on schema graphql_public is 'Supabase GraphQL schema reference';
SQL

echo "── 3. MİQRASİYALAR (0000-dan sonuncuya, SIRA ilə)"
for f in "${MIG_DIR}"/*.sql; do
  echo "   $(basename "$f")"
  $PSQL -v ON_ERROR_STOP=1 -q < "$f" > /dev/null
done

echo "── 4. REGISTRY (_qoshul_migrations)"
for f in "${MIG_DIR}"/*.sql; do
  $PSQL -q -v ON_ERROR_STOP=1 -c \
    "insert into public._qoshul_migrations (filename) values ('$(basename "$f")') on conflict do nothing;"
done

echo "── 5. POSTGREST SCHEMA CACHE"
$PSQL -q <<'SQL'
notify pgrst, 'reload schema';
SQL

echo "── STATUS"
$PSQL -tAc "select 'migrasiyalar: ' || count(*) from public._qoshul_migrations"
$PSQL -tAc "select 'cədvəllər: ' || count(*) from pg_tables where schemaname='public'"
$PSQL -tAc "select 'cədvəl hüquqları (anon/authenticated yalnız SELECT olmalıdır): ' || count(*) from pg_class c join pg_namespace n on n.oid = c.relnamespace where n.nspname = 'public' and c.relkind in ('r', 'v') and c.relacl::text like '%anon=r/%' and c.relacl::text like '%authenticated=r/%'"
$PSQL -tAc "select 'kateqoriyalar: ' || count(*) from public.categories"
$PSQL -tAc "select 'məkanlar: ' || count(*) from public.venues"
$PSQL -tAc "select 'istifadəçilər: ' || count(*) from auth.users"

echo "✅ RESET TAMAM — rest/v1 siyahıları dərhal cavab vermirsə:"
echo "   docker compose -f infra/selfhost/docker-compose.yml restart rest"
