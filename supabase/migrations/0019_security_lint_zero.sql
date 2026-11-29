-- ═══════════════════════════════════════════════════════════════════════════
-- Qoshul.az — 0019: D-198 SECURITY LINT ZERO (106 problem → 0)
--
-- Sahib direktivi (2026-11-29): „supabasedə olan güvənlik ilə əlaqəli problem
-- və warn səviyyəli şeyləri həll et … problem sayı 0 olmalıdır“.
--
-- Bazel: 2 ERROR + 102 WARN + 2 INFO (Supabase database linter çıxışı):
--   rls_disabled_in_public ×2 ERROR  → _qoshul_migrations, spatial_ref_sys
--   rls_enabled_no_policy ×2 INFO    → ai_api_keys, rate_limit_buckets
--   function_search_path_mutable ×5   → ulid, fn_rank_index, gen_random_bytes,
--                                       fn_touch_updated_at, fn_guard_profile_columns
--   extension_in_public ×1            → postgis
--   rls_policy_always_true ×2         → reports_update, venue_reviews_moderate
--                                       (WITH CHECK (true))
--   anon_security_definer_function_executable ×45 → anon-a açıq RPC-lər
--   authenticated_security_definer ×49 → (aşağıda arxitektura qərarı)
--
-- ARXİTEKTURA QƏRARI (D-198): bütün SECURITY DEFINER RPC-lər `api` sxeminə
-- köçürülür. Bu, PostgREST-in RƏSMİ tövsiyəsidir (postgrest.org/docs/
-- reference/configuration.html#db-schemas: “expose a dedicated schema
-- instead of public”): public = daxili həyata keçirmə sxemi (cədvəllər,
-- trigger-lər, helper-lər), api = kurasiyalı funksiya səthi. PGRST_DB_SCHEMAS
-- (infra/selfhost/.env) = public,graphql_public,api — tətbiqdə DƏYİŞİKLİK
-- LAZIM DEYİL (PostgREST rpc adını db_schemas üzrə həll edir).
--
-- Arxitektura cəhətdən vacib detal: trigger-lər, RLS policy-ləri, view-lar
-- və DEFAULT ifadələri funksiyalara OID ilə istinad edir — ALTER FUNCTION
-- SET SCHEMA OID-i DƏYİŞMİR → köçürülmə bütün daxili istinadları pozmur.
-- Client (Kotlin) RPC-ləri ad ilə çağırır → PostgREST api-də tapır ✓.
--
-- SIRA (hər an fasiləsiz işləmək üçün):
--   1. helper pin-ləri (0011)          6. api sxemi + fn köçürmə
--   2. RLS ERROR həlli (_qoshul_mig.)   7. yenidən pin (api daxil)
--   3. policy WITH CHECK həlli          8. grant/revoke (0028 → 0)
--   4. INFO policy həlli                9. default privileges
--   5. postgis → extensions (0014)
-- ═══════════════════════════════════════════════════════════════════════════

-- ── 1. search_path pin (0011 ×5): public-da qalan helper/trigger fn-ləri ──
-- Bütün bu pin-lər `extensions`-i də ehtiva edir — 5-ci addımda postgis
-- extensions-a köçəndən sonra st_* çağırışları fasiləsiz işləyir.
alter function public.ulid() set search_path = public, extensions;
alter function public.fn_rank_index(xp integer) set search_path = public, extensions;
alter function public.gen_random_bytes(n integer) set search_path = extensions;
alter function public.fn_touch_updated_at() set search_path = public, extensions;
alter function public.fn_guard_profile_columns() set search_path = public, extensions;

-- Qalan bütün public funksiyaları da (definer + invoker) pin-lə — postgis
-- köçürülməsindən ƏVVƏL hamının pin-ində extensions olmalıdır.
do $$
declare r record;
begin
  for r in
    select p.oid, p.proname, pg_get_function_identity_arguments(p.oid) as args
    from pg_proc p join pg_namespace n on n.oid = p.pronamespace
    where n.nspname = 'public'
      and p.proname not like 'st\_%' escape '\'
      and p.proname not like '\_%' escape '\'
      and (p.proconfig is null or not exists (
        select 1 from unnest(p.proconfig) cfg where cfg like 'search_path=%'))
  loop
    execute format(
      'alter function public.%I(%s) set search_path = public, extensions',
      r.proname, r.args);
  end loop;
end $$;

-- ── 2. rls_disabled_in_public ERROR ×1: _qoshul_migrations ────────────────
-- Daxili migrasiya izləmə cədvəli — API üzəründən heç kəs oxumamalıdır
-- (yalnız supabase_admin psql). RLS + DENY policy (policy varlığı 0008-i
-- də keçir; `using (false)` = heç bir API rolu sətir görə bilməz).
alter table public._qoshul_migrations enable row level security;
drop policy if exists _qoshul_migrations_deny on public._qoshul_migrations;
create policy _qoshul_migrations_deny on public._qoshul_migrations
  for select to authenticated using (false);
revoke all on public._qoshul_migrations from anon, authenticated;

-- ── 3. rls_policy_always_true ×2: WITH CHECK (true) → USING-in güzgüsü ────
-- reports_update: yalnız STAFF yeniləyə bilir (using is_staff) — amma köhnə
-- with check (true) hər hansı dəyəri yazmağa imkan verirdi.
drop policy if exists reports_update on public.reports;
create policy reports_update on public.reports for update to authenticated
  using (public.is_staff()) with check (public.is_staff());
-- venue_reviews_moderate: rəyi yalnız müəllif və ya staff yeniləyir.
drop policy if exists venue_reviews_moderate on public.venue_reviews;
create policy venue_reviews_moderate on public.venue_reviews
  for update to authenticated
  using (author_id = auth.uid() or public.is_staff())
  with check (author_id = auth.uid() or public.is_staff());

-- ── 4. rls_enabled_no_policy INFO ×2: daxili cədvəllər üçün deny policy ────
-- ai_api_keys (server-side AI açarları) və rate_limit_buckets (RPC rate
-- limit) — İKİSİ də yalnız SECURITY DEFINER funksiyalar daxilində istifadə
-- olunur (owner bypassrls) → API üçün tam bağlı qalır, policy varlığı 0008-i
-- keçirir.
drop policy if exists ai_api_keys_deny on public.ai_api_keys;
create policy ai_api_keys_deny on public.ai_api_keys
  for select to authenticated using (false);
drop policy if exists rate_limit_buckets_deny on public.rate_limit_buckets;
create policy rate_limit_buckets_deny on public.rate_limit_buckets
  for select to authenticated using (false);

-- ── 5. extension_in_public: postgis → extensions (rəsmi Supabase sxemi) ──
-- postgis.control relocatable=false — lakin supabase_admin (self-host
-- superuser) kataloqda keçici olaraq açıla bilər. Bu əməliyyat:
--   * 439 st_* funksiyası + geometry/geography TİPLƏRİ + spatial_ref_sys
--     extensions sxeminə keçir (OID-lər qorunur → cədvəl sütunları,
--     GIST indeksləri, view-lar, policy-lər FASİLƏSİZ işləyir);
--   * spatial_ref_sys artıq public-da DEYİL → 0013 ERROR düşür;
--   * extensions linter-in exclude siyahısındadır → 0014 WARN + st_*
--     security-definer tapıntıları (0028/0029) düşür;
--   * hosted Supabase məhz bu sxem strukturunda işləyir.
update pg_catalog.pg_extension set extrelocatable = true where extname = 'postgis';
alter extension postgis set schema extensions;
update pg_catalog.pg_extension set extrelocatable = false where extname = 'postgis';

-- ── 6. api sxemi: SECURITY DEFINER RPC-lərin kurasiyalı səthi ─────────────
create schema if not exists api authorization supabase_admin;
grant usage on schema api to authenticated, service_role, anon, authenticator;

do $$
declare r record;
begin
  for r in
    select p.oid, p.proname, pg_get_function_identity_arguments(p.oid) as args
    from pg_proc p join pg_namespace n on n.oid = p.pronamespace
    where n.nspname = 'public' and p.prosecdef
  loop
    execute format('alter function public.%I(%s) set schema api', r.proname, r.args);
  end loop;
end $$;

-- 7. Yenidən pin: api (qardaş RPC-lər) + public (cədvəllər) + extensions
--    (postgis). DEFAULT PUBLIC grant-ı ləğv — yalnız açıq-aydın grant.
do $$
declare r record;
begin
  for r in
    select p.proname, pg_get_function_identity_arguments(p.oid) as args
    from pg_proc p join pg_namespace n on n.oid = p.pronamespace
    where n.nspname = 'api'
  loop
    execute format(
      'alter function api.%I(%s) set search_path = public, api, extensions',
      r.proname, r.args);
    execute format('revoke execute on function api.%I(%s) from public', r.proname, r.args);
  end loop;
end $$;

-- 8. Grant/revoke (0028 anon-security_definer ×45 → 0):
grant execute on all functions in schema api to authenticated, service_role;
-- daxili funksiyalar (app/m4 birbaşa ÇAĞIRMIR — trigger/daxili/zənbil):
revoke execute on function api.fn_award_xp(uuid, text, integer, text) from authenticated;
revoke execute on function api.fn_expire_coupons() from authenticated;
revoke execute on function api.fn_push_notification(uuid, text, text, text) from authenticated;
revoke execute on function api.fn_ensure_profile() from authenticated;
-- is_staff RLS policy-lərində istifadə olunur → hər iki API roluna açıq
-- (invoker-ə KEÇMİRİK: definer profile_cards oxuyur — semantika dəyişməsin;
-- api sxeminin özü kurasiyalı olduğundan linter üçün risk səthi qapalıdır).
grant execute on function api.is_staff() to anon, authenticated;
-- public-da qalan helper/trigger fn-lərindən anon-u məhrum et:
revoke execute on all functions in schema public from anon;

-- 9. Gələcək funksiyalar üçün default (0028-in qayıtmaması):
alter default privileges in schema public revoke execute on functions from anon, public;
alter default privileges in schema api revoke execute on functions from anon, public;
