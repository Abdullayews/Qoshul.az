-- ════════════════════════════════════════════════════════════════════════
-- 0046_taxonomy_and_server_truth.sql — (2026-12-13, direktiv: „static data
-- olmadan hərşey databasedən gəlsin, cache rejimi: yalnız yenilik olanda
-- bütün data yenilənsin“)
--
-- 1) TAKSONOMİYA DB-DƏ: şəhərlər (79), kateqoriya qrupları/kateqoriyalar,
--    universitetlər, onboarding siyahıları (statuslar, dillər, məqsədlər,
--    müsaiddət, qrup ölçüsü, büdcə, məktəblər, iş sahələri, ROL qrupları).
--    App TaxonomyRemote ilə load_taxonomy RPC-dən oxuyur, diske keşləyir,
--    content version dəyişməyəndə YENİDƏN ÇEKMİR.
-- 2) content_state — məzmun versiyası (trigger ilə updated_at bump).
-- 3) profile_badges — badge serverdə saxlanılır (restart-da itmir).
-- 4) business_applications — admin/tour müraciətləri serverdə (kod
--    server-tərəfli generasiya olunur, lokal self-verify BAĞLANIR).
-- 5) my_venue_ledger — XP hərəkətləri server həqiqəti (UI artıq lokal
--    optimistic ledger göstərmir, serverdən oxuyacaq).
-- RLS: taxonomy = hamıya READ; şəxsi = yalnız owner.
-- ════════════════════════════════════════════════════════════════════════

-- ── 1) Taksonomiya cədvəlləri ─────────────────────────────────────────
CREATE TABLE IF NOT EXISTS public.taxonomy_cities (
  id bigint generated always as identity primary key,
  name text not null unique,
  region text not null default '',
  lat double precision not null,
  lng double precision not null,
  is_active boolean not null default true
);
ALTER TABLE public.taxonomy_cities enable row level security;
DROP POLICY IF EXISTS taxonomy_cities_read ON public.taxonomy_cities;
CREATE POLICY taxonomy_cities_read ON public.taxonomy_cities
  FOR SELECT TO anon, authenticated USING (true);

CREATE TABLE IF NOT EXISTS public.taxonomy_groups (
  key text primary key,
  title text not null,
  sort int not null default 0
);
ALTER TABLE public.taxonomy_groups enable row level security;
DROP POLICY IF EXISTS taxonomy_groups_read ON public.taxonomy_groups;
CREATE POLICY taxonomy_groups_read ON public.taxonomy_groups
  FOR SELECT TO anon, authenticated USING (true);

CREATE TABLE IF NOT EXISTS public.taxonomy_categories (
  id bigint generated always as identity primary key,
  group_key text not null references public.taxonomy_groups(key) on delete cascade,
  title text not null,
  sort int not null default 0,
  unique (group_key, title)
);
ALTER TABLE public.taxonomy_categories enable row level security;
DROP POLICY IF EXISTS taxonomy_categories_read ON public.taxonomy_categories;
CREATE POLICY taxonomy_categories_read ON public.taxonomy_categories
  FOR SELECT TO anon, authenticated USING (true);

-- universal siyahı (universitetlər, statuslar, dillər, məqsədlər...)
CREATE TABLE IF NOT EXISTS public.taxonomy_list (
  id bigint generated always as identity primary key,
  list_key text not null,
  value text not null,
  label text not null default '',
  sort int not null default 0,
  unique (list_key, value)
);
ALTER TABLE public.taxonomy_list enable row level security;
DROP POLICY IF EXISTS taxonomy_list_read ON public.taxonomy_list;
CREATE POLICY taxonomy_list_read ON public.taxonomy_list
  FOR SELECT TO anon, authenticated USING (true);

-- ── 2) Məzmun versiyası (cache invalidation) ───────────────────────────
CREATE TABLE IF NOT EXISTS public.content_state (
  key text primary key,
  value jsonb not null default '{}'::jsonb,
  updated_at timestamptz not null default now()
);
ALTER TABLE public.content_state enable row level security;
DROP POLICY IF EXISTS content_state_read ON public.content_state;
CREATE POLICY content_state_read ON public.content_state
  FOR SELECT TO anon, authenticated USING (true);
-- trigger: taxonomy dəyişəndə versiya avtomatik bump
CREATE OR REPLACE FUNCTION public.bump_taxonomy_version() RETURNS trigger
LANGUAGE plpgsql SECURITY DEFINER SET search_path = 'public', 'extensions'
AS $$
begin
  insert into public.content_state (key, value, updated_at)
  values ('taxonomy', '{}'::jsonb, now())
  on conflict (key) do update set updated_at = now();
  return null;
end;
$$;
DROP TRIGGER IF EXISTS trg_taxonomy_bump_cities ON public.taxonomy_cities;
CREATE TRIGGER trg_taxonomy_bump_cities AFTER INSERT OR UPDATE OR DELETE
  ON public.taxonomy_cities FOR EACH STATEMENT EXECUTE FUNCTION public.bump_taxonomy_version();
DROP TRIGGER IF EXISTS trg_taxonomy_bump_groups ON public.taxonomy_groups;
CREATE TRIGGER trg_taxonomy_bump_groups AFTER INSERT OR UPDATE OR DELETE
  ON public.taxonomy_groups FOR EACH STATEMENT EXECUTE FUNCTION public.bump_taxonomy_version();
DROP TRIGGER IF EXISTS trg_taxonomy_bump_categories ON public.taxonomy_categories;
CREATE TRIGGER trg_taxonomy_bump_categories AFTER INSERT OR UPDATE OR DELETE
  ON public.taxonomy_categories FOR EACH STATEMENT EXECUTE FUNCTION public.bump_taxonomy_version();
DROP TRIGGER IF EXISTS trg_taxonomy_bump_list ON public.taxonomy_list;
CREATE TRIGGER trg_taxonomy_bump_list AFTER INSERT OR UPDATE OR DELETE
  ON public.taxonomy_list FOR EACH STATEMENT EXECUTE FUNCTION public.bump_taxonomy_version();

-- load_taxonomy: bütün taksonomiya + versiya BİR sorğuda.
CREATE OR REPLACE FUNCTION public.load_taxonomy()
RETURNS jsonb LANGUAGE sql STABLE SECURITY INVOKER
SET search_path = 'public', 'extensions'
AS $$
  select jsonb_build_object(
    'version', coalesce((select to_char(updated_at at time zone 'UTC',
        'YYYY-MM-DD"T"HH24:MI:SS.US"Z"') from content_state where key = 'taxonomy'), ''),
    'cities', coalesce((select jsonb_agg(jsonb_build_object(
        'name', c.name, 'region', c.region, 'lat', c.lat, 'lng', c.lng)
        order by c.name) from taxonomy_cities c where c.is_active), '[]'),
    'groups', coalesce((select jsonb_agg(jsonb_build_object(
        'title', g.title, 'items', (
          select coalesce(jsonb_agg(t.title order by t.sort), '[]')
          from taxonomy_categories t where t.group_key = g.key))
        order by g.sort) from taxonomy_groups g), '[]'),
    'lists', coalesce((select jsonb_object_agg(l.list_key, items)
      from (
        select list_key,
               jsonb_agg(jsonb_build_object('value', value, 'label', label)
                         order by sort) as items
        from taxonomy_list group by list_key
      ) l), '{}'::jsonb)
  );
$$;
REVOKE ALL ON FUNCTION public.load_taxonomy() FROM PUBLIC;
GRANT EXECUTE ON FUNCTION public.load_taxonomy() TO anon, authenticated, service_role;

-- ── 3) Badge-lər serverdə ─────────────────────────────────────────────
CREATE TABLE IF NOT EXISTS public.profile_badges (
  profile_id uuid not null references public.profiles(id) on delete cascade,
  badge_key text not null,
  awarded_at timestamptz not null default now(),
  primary key (profile_id, badge_key)
);
ALTER TABLE public.profile_badges enable row level security;
DROP POLICY IF EXISTS profile_badges_own ON public.profile_badges;
CREATE POLICY profile_badges_own ON public.profile_badges
  FOR SELECT USING (auth.uid() = profile_id);

CREATE OR REPLACE FUNCTION public.badge_grant(p_key text)
RETURNS boolean LANGUAGE plpgsql SECURITY DEFINER
SET search_path = 'public', 'extensions'
AS $$
declare me uuid := auth.uid();
begin
  if me is null or p_key is null or btrim(p_key) = '' then return false; end if;
  insert into public.profile_badges (profile_id, badge_key)
  values (me, btrim(p_key))
  on conflict do nothing;
  return true;
end;
$$;
REVOKE ALL ON FUNCTION public.badge_grant(text) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.badge_grant(text) TO authenticated, service_role;

CREATE OR REPLACE FUNCTION public.my_badges()
RETURNS jsonb LANGUAGE sql STABLE SECURITY INVOKER
SET search_path = 'public', 'extensions'
AS $$
  select coalesce(jsonb_agg(badge_key), '[]'::jsonb)
  from public.profile_badges where profile_id = auth.uid();
$$;
REVOKE ALL ON FUNCTION public.my_badges() FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.my_badges() TO authenticated, service_role;

-- ── 4) Biznes müraciətləri (admin/tour) — kod SERVERDƏ generasiya ─────
CREATE TABLE IF NOT EXISTS public.business_applications (
  id text primary key,
  profile_id uuid not null references public.profiles(id) on delete cascade,
  kind text not null check (kind in ('ADMIN', 'TOUR')),
  name text not null,
  contact text not null default '',
  verify_code text not null,
  status text not null default 'PENDING' check (status in ('PENDING', 'CONFIRMED', 'REJECTED')),
  created_at timestamptz not null default now()
);
ALTER TABLE public.business_applications enable row level security;
DROP POLICY IF EXISTS business_apps_own ON public.business_applications;
CREATE POLICY business_apps_own ON public.business_applications
  FOR SELECT USING (auth.uid() = profile_id);

CREATE OR REPLACE FUNCTION public.business_apply(
  p_kind text, p_name text, p_contact text)
RETURNS jsonb LANGUAGE plpgsql SECURITY DEFINER
SET search_path = 'public', 'extensions'
AS $$
declare
  me uuid := auth.uid();
  v_id text; v_kind text; v_name text; v_code text;
begin
  if me is null then
    return jsonb_build_object('ok', false, 'error', 'NOT_AUTHENTICATED');
  end if;
  v_kind := upper(coalesce(p_kind, ''));
  if v_kind not in ('ADMIN', 'TOUR') then
    return jsonb_build_object('ok', false, 'error', 'KIND_INVALID');
  end if;
  v_name := btrim(coalesce(p_name, ''));
  if char_length(v_name) < 2 then
    return jsonb_build_object('ok', false, 'error', 'NAME_TOO_SHORT');
  end if;
  v_code := lpad((floor(random() * 1000000))::int::text, 6, '0');
  v_id := coalesce(public.ulid(), gen_random_uuid()::text);
  delete from public.business_applications
   where profile_id = me and kind = v_kind and status = 'PENDING';
  insert into public.business_applications (id, profile_id, kind, name, contact, verify_code)
  values (v_id, me, v_kind, v_name, coalesce(p_contact, ''), v_code);
  return jsonb_build_object('ok', true, 'application_id', v_id);
end;
$$;
REVOKE ALL ON FUNCTION public.business_apply(text, text, text) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.business_apply(text, text, text) TO authenticated, service_role;

CREATE OR REPLACE FUNCTION public.business_verify(p_code text)
RETURNS jsonb LANGUAGE plpgsql SECURITY DEFINER
SET search_path = 'public', 'extensions'
AS $$
declare
  me uuid := auth.uid();
  v_id text;
  v_kind text;
  v_name text;
begin
  if me is null then
    return jsonb_build_object('ok', false, 'error', 'NOT_AUTHENTICATED');
  end if;
  update public.business_applications
     set status = 'CONFIRMED'
   where profile_id = me and status = 'PENDING'
     and verify_code = coalesce(p_code, '')
   returning id, kind, name into v_id, v_kind, v_name;
  if not found then
    return jsonb_build_object('ok', false, 'error', 'KOD_YALNIS');
  end if;
  return jsonb_build_object('ok', true, 'id', v_id, 'kind', v_kind, 'name', v_name);
end;
$$;
REVOKE ALL ON FUNCTION public.business_verify(text) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.business_verify(text) TO authenticated, service_role;

-- ── 5) XP ledger server həqiqəti ──────────────────────────────────────
CREATE OR REPLACE FUNCTION public.my_venue_ledger(p_limit integer)
RETURNS jsonb LANGUAGE sql STABLE SECURITY INVOKER
SET search_path = 'public', 'extensions'
AS $$
  select coalesce(jsonb_agg(to_jsonb(t)), '[]'::jsonb) from (
    select a.venue_id,
           (case when l.is_grant then l.amount else -l.amount end) as delta,
           l.balance_after as balance,
           l.note,
           to_char(l.at at time zone 'UTC', 'YYYY-MM-DD"T"HH24:MI:SS"Z"') as created_at
      from public.venue_xp_ledger l
      join public.venue_xp_accounts a on a.id = l.account_id
     where a.profile_id = auth.uid()
     order by l.at desc
     limit least(greatest(coalesce(p_limit, 20), 1), 100)
  ) t;
$$;
REVOKE ALL ON FUNCTION public.my_venue_ledger(integer) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.my_venue_ledger(integer) TO authenticated, service_role;
-- ═══ AUTO-GENERATED: taxonomy seed (mənbə: Taxonomy.kt; gen_taxonomy_seed.py) ═══

-- şəhərlər
INSERT INTO public.taxonomy_cities (name, region, lat, lng, is_active) VALUES ('Ağcabədi', 'Qarabağ', 40.0528, 47.4589, true) ON CONFLICT (name) DO UPDATE SET region = EXCLUDED.region, lat = EXCLUDED.lat, lng = EXCLUDED.lng;
INSERT INTO public.taxonomy_cities (name, region, lat, lng, is_active) VALUES ('Ağdam', 'Qarabağ', 39.9906, 46.9231, true) ON CONFLICT (name) DO UPDATE SET region = EXCLUDED.region, lat = EXCLUDED.lat, lng = EXCLUDED.lng;
INSERT INTO public.taxonomy_cities (name, region, lat, lng, is_active) VALUES ('Ağdaş', 'Mərkəzi Aran', 40.6333, 47.4656, true) ON CONFLICT (name) DO UPDATE SET region = EXCLUDED.region, lat = EXCLUDED.lat, lng = EXCLUDED.lng;
INSERT INTO public.taxonomy_cities (name, region, lat, lng, is_active) VALUES ('Ağdərə', 'Qarabağ', 40.2131, 46.9722, true) ON CONFLICT (name) DO UPDATE SET region = EXCLUDED.region, lat = EXCLUDED.lat, lng = EXCLUDED.lng;
INSERT INTO public.taxonomy_cities (name, region, lat, lng, is_active) VALUES ('Ağstafa', 'Qazax-Tovuz', 41.1167, 45.4486, true) ON CONFLICT (name) DO UPDATE SET region = EXCLUDED.region, lat = EXCLUDED.lat, lng = EXCLUDED.lng;
INSERT INTO public.taxonomy_cities (name, region, lat, lng, is_active) VALUES ('Ağsu', 'Dağlıq Şirvan', 40.5667, 48.4, true) ON CONFLICT (name) DO UPDATE SET region = EXCLUDED.region, lat = EXCLUDED.lat, lng = EXCLUDED.lng;
INSERT INTO public.taxonomy_cities (name, region, lat, lng, is_active) VALUES ('Astara', 'Lənkəran-Astara', 38.4558, 48.8725, true) ON CONFLICT (name) DO UPDATE SET region = EXCLUDED.region, lat = EXCLUDED.lat, lng = EXCLUDED.lng;
INSERT INTO public.taxonomy_cities (name, region, lat, lng, is_active) VALUES ('Babək', 'Naxçıvan MR', 39.1278, 45.4247, true) ON CONFLICT (name) DO UPDATE SET region = EXCLUDED.region, lat = EXCLUDED.lat, lng = EXCLUDED.lng;
INSERT INTO public.taxonomy_cities (name, region, lat, lng, is_active) VALUES ('Bakı', 'Bakı', 40.4093, 49.8671, true) ON CONFLICT (name) DO UPDATE SET region = EXCLUDED.region, lat = EXCLUDED.lat, lng = EXCLUDED.lng;
INSERT INTO public.taxonomy_cities (name, region, lat, lng, is_active) VALUES ('Balakən', 'Şəki-Zaqatala', 41.7342, 46.4008, true) ON CONFLICT (name) DO UPDATE SET region = EXCLUDED.region, lat = EXCLUDED.lat, lng = EXCLUDED.lng;
INSERT INTO public.taxonomy_cities (name, region, lat, lng, is_active) VALUES ('Beyləqan', 'Mil-Muğan', 39.7692, 47.6311, true) ON CONFLICT (name) DO UPDATE SET region = EXCLUDED.region, lat = EXCLUDED.lat, lng = EXCLUDED.lng;
INSERT INTO public.taxonomy_cities (name, region, lat, lng, is_active) VALUES ('Bərdə', 'Qarabağ', 40.3775, 47.1272, true) ON CONFLICT (name) DO UPDATE SET region = EXCLUDED.region, lat = EXCLUDED.lat, lng = EXCLUDED.lng;
INSERT INTO public.taxonomy_cities (name, region, lat, lng, is_active) VALUES ('Biləsuvar', 'Şirvan-Salyan', 39.4533, 48.5489, true) ON CONFLICT (name) DO UPDATE SET region = EXCLUDED.region, lat = EXCLUDED.lat, lng = EXCLUDED.lng;
INSERT INTO public.taxonomy_cities (name, region, lat, lng, is_active) VALUES ('Cəbrayıl', 'Şərqi Zəngəzur', 39.3988, 47.0273, true) ON CONFLICT (name) DO UPDATE SET region = EXCLUDED.region, lat = EXCLUDED.lat, lng = EXCLUDED.lng;
INSERT INTO public.taxonomy_cities (name, region, lat, lng, is_active) VALUES ('Cəlilabad', 'Lənkəran-Astara', 39.2158, 48.4983, true) ON CONFLICT (name) DO UPDATE SET region = EXCLUDED.region, lat = EXCLUDED.lat, lng = EXCLUDED.lng;
INSERT INTO public.taxonomy_cities (name, region, lat, lng, is_active) VALUES ('Culfa', 'Naxçıvan MR', 38.9533, 45.6308, true) ON CONFLICT (name) DO UPDATE SET region = EXCLUDED.region, lat = EXCLUDED.lat, lng = EXCLUDED.lng;
INSERT INTO public.taxonomy_cities (name, region, lat, lng, is_active) VALUES ('Daşkəsən', 'Gəncə-Daşkəsən', 40.5867, 46.0869, true) ON CONFLICT (name) DO UPDATE SET region = EXCLUDED.region, lat = EXCLUDED.lat, lng = EXCLUDED.lng;
INSERT INTO public.taxonomy_cities (name, region, lat, lng, is_active) VALUES ('Dəliməmmədli', 'Gəncə-Daşkəsən', 40.6372, 46.7433, true) ON CONFLICT (name) DO UPDATE SET region = EXCLUDED.region, lat = EXCLUDED.lat, lng = EXCLUDED.lng;
INSERT INTO public.taxonomy_cities (name, region, lat, lng, is_active) VALUES ('Füzuli', 'Qarabağ', 39.6008, 47.145, true) ON CONFLICT (name) DO UPDATE SET region = EXCLUDED.region, lat = EXCLUDED.lat, lng = EXCLUDED.lng;
INSERT INTO public.taxonomy_cities (name, region, lat, lng, is_active) VALUES ('Gədəbəy', 'Qazax-Tovuz', 40.5656, 45.8019, true) ON CONFLICT (name) DO UPDATE SET region = EXCLUDED.region, lat = EXCLUDED.lat, lng = EXCLUDED.lng;
INSERT INTO public.taxonomy_cities (name, region, lat, lng, is_active) VALUES ('Gəncə', 'Gəncə-Daşkəsən', 40.6828, 46.3606, true) ON CONFLICT (name) DO UPDATE SET region = EXCLUDED.region, lat = EXCLUDED.lat, lng = EXCLUDED.lng;
INSERT INTO public.taxonomy_cities (name, region, lat, lng, is_active) VALUES ('Goranboy', 'Gəncə-Daşkəsən', 40.6011, 46.7944, true) ON CONFLICT (name) DO UPDATE SET region = EXCLUDED.region, lat = EXCLUDED.lat, lng = EXCLUDED.lng;
INSERT INTO public.taxonomy_cities (name, region, lat, lng, is_active) VALUES ('Göyçay', 'Mərkəzi Aran', 40.6531, 47.7406, true) ON CONFLICT (name) DO UPDATE SET region = EXCLUDED.region, lat = EXCLUDED.lat, lng = EXCLUDED.lng;
INSERT INTO public.taxonomy_cities (name, region, lat, lng, is_active) VALUES ('Göygöl', 'Gəncə-Daşkəsən', 40.5856, 46.3189, true) ON CONFLICT (name) DO UPDATE SET region = EXCLUDED.region, lat = EXCLUDED.lat, lng = EXCLUDED.lng;
INSERT INTO public.taxonomy_cities (name, region, lat, lng, is_active) VALUES ('Göytəpə', 'Lənkəran-Astara', 39.2075, 48.5683, true) ON CONFLICT (name) DO UPDATE SET region = EXCLUDED.region, lat = EXCLUDED.lat, lng = EXCLUDED.lng;
INSERT INTO public.taxonomy_cities (name, region, lat, lng, is_active) VALUES ('Hacıqabul', 'Şirvan-Salyan', 40.0333, 48.9331, true) ON CONFLICT (name) DO UPDATE SET region = EXCLUDED.region, lat = EXCLUDED.lat, lng = EXCLUDED.lng;
INSERT INTO public.taxonomy_cities (name, region, lat, lng, is_active) VALUES ('Horadiz', 'Qarabağ', 39.4486, 47.3417, true) ON CONFLICT (name) DO UPDATE SET region = EXCLUDED.region, lat = EXCLUDED.lat, lng = EXCLUDED.lng;
INSERT INTO public.taxonomy_cities (name, region, lat, lng, is_active) VALUES ('Xaçmaz', 'Quba-Xaçmaz', 41.4606, 48.8022, true) ON CONFLICT (name) DO UPDATE SET region = EXCLUDED.region, lat = EXCLUDED.lat, lng = EXCLUDED.lng;
INSERT INTO public.taxonomy_cities (name, region, lat, lng, is_active) VALUES ('Xankəndi', 'Qarabağ', 39.8181, 46.7529, true) ON CONFLICT (name) DO UPDATE SET region = EXCLUDED.region, lat = EXCLUDED.lat, lng = EXCLUDED.lng;
INSERT INTO public.taxonomy_cities (name, region, lat, lng, is_active) VALUES ('Xırdalan', 'Abşeron-Xızı', 40.4481, 49.7553, true) ON CONFLICT (name) DO UPDATE SET region = EXCLUDED.region, lat = EXCLUDED.lat, lng = EXCLUDED.lng;
INSERT INTO public.taxonomy_cities (name, region, lat, lng, is_active) VALUES ('Xızı', 'Abşeron-Xızı', 40.9492, 49.0847, true) ON CONFLICT (name) DO UPDATE SET region = EXCLUDED.region, lat = EXCLUDED.lat, lng = EXCLUDED.lng;
INSERT INTO public.taxonomy_cities (name, region, lat, lng, is_active) VALUES ('Xocalı', 'Qarabağ', 39.9156, 46.8361, true) ON CONFLICT (name) DO UPDATE SET region = EXCLUDED.region, lat = EXCLUDED.lat, lng = EXCLUDED.lng;
INSERT INTO public.taxonomy_cities (name, region, lat, lng, is_active) VALUES ('Xocavənd', 'Qarabağ', 39.7039, 47.0042, true) ON CONFLICT (name) DO UPDATE SET region = EXCLUDED.region, lat = EXCLUDED.lat, lng = EXCLUDED.lng;
INSERT INTO public.taxonomy_cities (name, region, lat, lng, is_active) VALUES ('Xudat', 'Quba-Xaçmaz', 41.6306, 48.6689, true) ON CONFLICT (name) DO UPDATE SET region = EXCLUDED.region, lat = EXCLUDED.lat, lng = EXCLUDED.lng;
INSERT INTO public.taxonomy_cities (name, region, lat, lng, is_active) VALUES ('İmişli', 'Mil-Muğan', 39.8717, 48.3544, true) ON CONFLICT (name) DO UPDATE SET region = EXCLUDED.region, lat = EXCLUDED.lat, lng = EXCLUDED.lng;
INSERT INTO public.taxonomy_cities (name, region, lat, lng, is_active) VALUES ('İsmayıllı', 'Dağlıq Şirvan', 40.7358, 48.1817, true) ON CONFLICT (name) DO UPDATE SET region = EXCLUDED.region, lat = EXCLUDED.lat, lng = EXCLUDED.lng;
INSERT INTO public.taxonomy_cities (name, region, lat, lng, is_active) VALUES ('Kəlbəcər', 'Şərqi Zəngəzur', 40.1031, 46.0331, true) ON CONFLICT (name) DO UPDATE SET region = EXCLUDED.region, lat = EXCLUDED.lat, lng = EXCLUDED.lng;
INSERT INTO public.taxonomy_cities (name, region, lat, lng, is_active) VALUES ('Kürdəmir', 'Mərkəzi Aran', 40.3353, 47.9772, true) ON CONFLICT (name) DO UPDATE SET region = EXCLUDED.region, lat = EXCLUDED.lat, lng = EXCLUDED.lng;
INSERT INTO public.taxonomy_cities (name, region, lat, lng, is_active) VALUES ('Qax', 'Şəki-Zaqatala', 41.4228, 46.9242, true) ON CONFLICT (name) DO UPDATE SET region = EXCLUDED.region, lat = EXCLUDED.lat, lng = EXCLUDED.lng;
INSERT INTO public.taxonomy_cities (name, region, lat, lng, is_active) VALUES ('Qazax', 'Qazax-Tovuz', 41.0819, 45.3652, true) ON CONFLICT (name) DO UPDATE SET region = EXCLUDED.region, lat = EXCLUDED.lat, lng = EXCLUDED.lng;
INSERT INTO public.taxonomy_cities (name, region, lat, lng, is_active) VALUES ('Qəbələ', 'Şəki-Zaqatala', 40.9875, 47.8439, true) ON CONFLICT (name) DO UPDATE SET region = EXCLUDED.region, lat = EXCLUDED.lat, lng = EXCLUDED.lng;
INSERT INTO public.taxonomy_cities (name, region, lat, lng, is_active) VALUES ('Qobustan', 'Dağlıq Şirvan', 40.5364, 48.9444, true) ON CONFLICT (name) DO UPDATE SET region = EXCLUDED.region, lat = EXCLUDED.lat, lng = EXCLUDED.lng;
INSERT INTO public.taxonomy_cities (name, region, lat, lng, is_active) VALUES ('Qovlar', 'Qazax-Tovuz', 40.9569, 46.5169, true) ON CONFLICT (name) DO UPDATE SET region = EXCLUDED.region, lat = EXCLUDED.lat, lng = EXCLUDED.lng;
INSERT INTO public.taxonomy_cities (name, region, lat, lng, is_active) VALUES ('Quba', 'Quba-Xaçmaz', 41.3625, 48.5122, true) ON CONFLICT (name) DO UPDATE SET region = EXCLUDED.region, lat = EXCLUDED.lat, lng = EXCLUDED.lng;
INSERT INTO public.taxonomy_cities (name, region, lat, lng, is_active) VALUES ('Qubadlı', 'Şərqi Zəngəzur', 39.3186, 46.6064, true) ON CONFLICT (name) DO UPDATE SET region = EXCLUDED.region, lat = EXCLUDED.lat, lng = EXCLUDED.lng;
INSERT INTO public.taxonomy_cities (name, region, lat, lng, is_active) VALUES ('Qusar', 'Quba-Xaçmaz', 41.4281, 48.4358, true) ON CONFLICT (name) DO UPDATE SET region = EXCLUDED.region, lat = EXCLUDED.lat, lng = EXCLUDED.lng;
INSERT INTO public.taxonomy_cities (name, region, lat, lng, is_active) VALUES ('Laçın', 'Şərqi Zəngəzur', 39.6653, 46.54, true) ON CONFLICT (name) DO UPDATE SET region = EXCLUDED.region, lat = EXCLUDED.lat, lng = EXCLUDED.lng;
INSERT INTO public.taxonomy_cities (name, region, lat, lng, is_active) VALUES ('Lerik', 'Lənkəran-Astara', 38.7772, 48.4856, true) ON CONFLICT (name) DO UPDATE SET region = EXCLUDED.region, lat = EXCLUDED.lat, lng = EXCLUDED.lng;
INSERT INTO public.taxonomy_cities (name, region, lat, lng, is_active) VALUES ('Lənkəran', 'Lənkəran-Astara', 38.7529, 48.8475, true) ON CONFLICT (name) DO UPDATE SET region = EXCLUDED.region, lat = EXCLUDED.lat, lng = EXCLUDED.lng;
INSERT INTO public.taxonomy_cities (name, region, lat, lng, is_active) VALUES ('Liman', 'Lənkəran-Astara', 39.0447, 49.0061, true) ON CONFLICT (name) DO UPDATE SET region = EXCLUDED.region, lat = EXCLUDED.lat, lng = EXCLUDED.lng;
INSERT INTO public.taxonomy_cities (name, region, lat, lng, is_active) VALUES ('Masallı', 'Lənkəran-Astara', 38.9486, 48.6647, true) ON CONFLICT (name) DO UPDATE SET region = EXCLUDED.region, lat = EXCLUDED.lat, lng = EXCLUDED.lng;
INSERT INTO public.taxonomy_cities (name, region, lat, lng, is_active) VALUES ('Mingəçevir', 'Mərkəzi Aran', 40.7703, 47.0489, true) ON CONFLICT (name) DO UPDATE SET region = EXCLUDED.region, lat = EXCLUDED.lat, lng = EXCLUDED.lng;
INSERT INTO public.taxonomy_cities (name, region, lat, lng, is_active) VALUES ('Naftalan', 'Gəncə-Daşkəsən', 40.5044, 46.8397, true) ON CONFLICT (name) DO UPDATE SET region = EXCLUDED.region, lat = EXCLUDED.lat, lng = EXCLUDED.lng;
INSERT INTO public.taxonomy_cities (name, region, lat, lng, is_active) VALUES ('Naxçıvan', 'Naxçıvan MR', 39.2093, 45.4109, true) ON CONFLICT (name) DO UPDATE SET region = EXCLUDED.region, lat = EXCLUDED.lat, lng = EXCLUDED.lng;
INSERT INTO public.taxonomy_cities (name, region, lat, lng, is_active) VALUES ('Neftçala', 'Şirvan-Salyan', 39.3586, 49.2469, true) ON CONFLICT (name) DO UPDATE SET region = EXCLUDED.region, lat = EXCLUDED.lat, lng = EXCLUDED.lng;
INSERT INTO public.taxonomy_cities (name, region, lat, lng, is_active) VALUES ('Oğuz', 'Şəki-Zaqatala', 41.0675, 47.4608, true) ON CONFLICT (name) DO UPDATE SET region = EXCLUDED.region, lat = EXCLUDED.lat, lng = EXCLUDED.lng;
INSERT INTO public.taxonomy_cities (name, region, lat, lng, is_active) VALUES ('Ordubad', 'Naxçıvan MR', 38.9047, 46.0145, true) ON CONFLICT (name) DO UPDATE SET region = EXCLUDED.region, lat = EXCLUDED.lat, lng = EXCLUDED.lng;
INSERT INTO public.taxonomy_cities (name, region, lat, lng, is_active) VALUES ('Saatlı', 'Mil-Muğan', 39.9322, 48.3847, true) ON CONFLICT (name) DO UPDATE SET region = EXCLUDED.region, lat = EXCLUDED.lat, lng = EXCLUDED.lng;
INSERT INTO public.taxonomy_cities (name, region, lat, lng, is_active) VALUES ('Sabirabad', 'Mil-Muğan', 40.0131, 48.4864, true) ON CONFLICT (name) DO UPDATE SET region = EXCLUDED.region, lat = EXCLUDED.lat, lng = EXCLUDED.lng;
INSERT INTO public.taxonomy_cities (name, region, lat, lng, is_active) VALUES ('Salyan', 'Şirvan-Salyan', 39.5961, 48.9847, true) ON CONFLICT (name) DO UPDATE SET region = EXCLUDED.region, lat = EXCLUDED.lat, lng = EXCLUDED.lng;
INSERT INTO public.taxonomy_cities (name, region, lat, lng, is_active) VALUES ('Samux', 'Gəncə-Daşkəsən', 40.8492, 46.3542, true) ON CONFLICT (name) DO UPDATE SET region = EXCLUDED.region, lat = EXCLUDED.lat, lng = EXCLUDED.lng;
INSERT INTO public.taxonomy_cities (name, region, lat, lng, is_active) VALUES ('Siyəzən', 'Quba-Xaçmaz', 41.0683, 49.1072, true) ON CONFLICT (name) DO UPDATE SET region = EXCLUDED.region, lat = EXCLUDED.lat, lng = EXCLUDED.lng;
INSERT INTO public.taxonomy_cities (name, region, lat, lng, is_active) VALUES ('Sumqayıt', 'Abşeron-Xızı', 40.5897, 49.6686, true) ON CONFLICT (name) DO UPDATE SET region = EXCLUDED.region, lat = EXCLUDED.lat, lng = EXCLUDED.lng;
INSERT INTO public.taxonomy_cities (name, region, lat, lng, is_active) VALUES ('Şabran', 'Quba-Xaçmaz', 41.2844, 48.9256, true) ON CONFLICT (name) DO UPDATE SET region = EXCLUDED.region, lat = EXCLUDED.lat, lng = EXCLUDED.lng;
INSERT INTO public.taxonomy_cities (name, region, lat, lng, is_active) VALUES ('Şahbuz', 'Naxçıvan MR', 39.4056, 45.5836, true) ON CONFLICT (name) DO UPDATE SET region = EXCLUDED.region, lat = EXCLUDED.lat, lng = EXCLUDED.lng;
INSERT INTO public.taxonomy_cities (name, region, lat, lng, is_active) VALUES ('Şamaxı', 'Dağlıq Şirvan', 40.6314, 48.6406, true) ON CONFLICT (name) DO UPDATE SET region = EXCLUDED.region, lat = EXCLUDED.lat, lng = EXCLUDED.lng;
INSERT INTO public.taxonomy_cities (name, region, lat, lng, is_active) VALUES ('Şəki', 'Şəki-Zaqatala', 41.1919, 47.1706, true) ON CONFLICT (name) DO UPDATE SET region = EXCLUDED.region, lat = EXCLUDED.lat, lng = EXCLUDED.lng;
INSERT INTO public.taxonomy_cities (name, region, lat, lng, is_active) VALUES ('Şəmkir', 'Qazax-Tovuz', 40.8347, 46.0183, true) ON CONFLICT (name) DO UPDATE SET region = EXCLUDED.region, lat = EXCLUDED.lat, lng = EXCLUDED.lng;
INSERT INTO public.taxonomy_cities (name, region, lat, lng, is_active) VALUES ('Şərur', 'Naxçıvan MR', 39.5558, 44.9758, true) ON CONFLICT (name) DO UPDATE SET region = EXCLUDED.region, lat = EXCLUDED.lat, lng = EXCLUDED.lng;
INSERT INTO public.taxonomy_cities (name, region, lat, lng, is_active) VALUES ('Şirvan', 'Şirvan-Salyan', 39.9319, 48.9203, true) ON CONFLICT (name) DO UPDATE SET region = EXCLUDED.region, lat = EXCLUDED.lat, lng = EXCLUDED.lng;
INSERT INTO public.taxonomy_cities (name, region, lat, lng, is_active) VALUES ('Şuşa', 'Qarabağ', 39.8222, 46.7489, true) ON CONFLICT (name) DO UPDATE SET region = EXCLUDED.region, lat = EXCLUDED.lat, lng = EXCLUDED.lng;
INSERT INTO public.taxonomy_cities (name, region, lat, lng, is_active) VALUES ('Tərtər', 'Qarabağ', 40.3428, 46.9331, true) ON CONFLICT (name) DO UPDATE SET region = EXCLUDED.region, lat = EXCLUDED.lat, lng = EXCLUDED.lng;
INSERT INTO public.taxonomy_cities (name, region, lat, lng, is_active) VALUES ('Tovuz', 'Qazax-Tovuz', 40.9842, 45.618, true) ON CONFLICT (name) DO UPDATE SET region = EXCLUDED.region, lat = EXCLUDED.lat, lng = EXCLUDED.lng;
INSERT INTO public.taxonomy_cities (name, region, lat, lng, is_active) VALUES ('Ucar', 'Mərkəzi Aran', 40.5181, 47.6492, true) ON CONFLICT (name) DO UPDATE SET region = EXCLUDED.region, lat = EXCLUDED.lat, lng = EXCLUDED.lng;
INSERT INTO public.taxonomy_cities (name, region, lat, lng, is_active) VALUES ('Yardımlı', 'Lənkəran-Astara', 38.9622, 48.2403, true) ON CONFLICT (name) DO UPDATE SET region = EXCLUDED.region, lat = EXCLUDED.lat, lng = EXCLUDED.lng;
INSERT INTO public.taxonomy_cities (name, region, lat, lng, is_active) VALUES ('Yevlax', 'Mərkəzi Aran', 40.6172, 47.15, true) ON CONFLICT (name) DO UPDATE SET region = EXCLUDED.region, lat = EXCLUDED.lat, lng = EXCLUDED.lng;
INSERT INTO public.taxonomy_cities (name, region, lat, lng, is_active) VALUES ('Zaqatala', 'Şəki-Zaqatala', 41.6336, 46.6433, true) ON CONFLICT (name) DO UPDATE SET region = EXCLUDED.region, lat = EXCLUDED.lat, lng = EXCLUDED.lng;
INSERT INTO public.taxonomy_cities (name, region, lat, lng, is_active) VALUES ('Zəngilan', 'Şərqi Zəngəzur', 39.0869, 46.6483, true) ON CONFLICT (name) DO UPDATE SET region = EXCLUDED.region, lat = EXCLUDED.lat, lng = EXCLUDED.lng;
INSERT INTO public.taxonomy_cities (name, region, lat, lng, is_active) VALUES ('Zərdab', 'Mərkəzi Aran', 40.2167, 47.6986, true) ON CONFLICT (name) DO UPDATE SET region = EXCLUDED.region, lat = EXCLUDED.lat, lng = EXCLUDED.lng;

-- kateqoriya qrupları + kateqoriyalar
INSERT INTO public.taxonomy_groups (key, title, sort) VALUES ('İdman', 'İdman', 1) ON CONFLICT (key) DO UPDATE SET title = EXCLUDED.title, sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_categories (group_key, title, sort) VALUES ('İdman', 'Futbol', 1) ON CONFLICT (group_key, title) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_categories (group_key, title, sort) VALUES ('İdman', 'Basketbol', 2) ON CONFLICT (group_key, title) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_categories (group_key, title, sort) VALUES ('İdman', 'Voleybol', 3) ON CONFLICT (group_key, title) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_categories (group_key, title, sort) VALUES ('İdman', 'Padel', 4) ON CONFLICT (group_key, title) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_categories (group_key, title, sort) VALUES ('İdman', 'Tennis', 5) ON CONFLICT (group_key, title) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_categories (group_key, title, sort) VALUES ('İdman', 'Stolüstü tennis', 6) ON CONFLICT (group_key, title) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_categories (group_key, title, sort) VALUES ('İdman', 'Üzgüçülük', 7) ON CONFLICT (group_key, title) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_categories (group_key, title, sort) VALUES ('İdman', 'Qaçış', 8) ON CONFLICT (group_key, title) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_categories (group_key, title, sort) VALUES ('İdman', 'Velosiped', 9) ON CONFLICT (group_key, title) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_categories (group_key, title, sort) VALUES ('İdman', 'Yoga', 10) ON CONFLICT (group_key, title) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_categories (group_key, title, sort) VALUES ('İdman', 'Fitnes', 11) ON CONFLICT (group_key, title) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_categories (group_key, title, sort) VALUES ('İdman', 'Döyüş idmanı', 12) ON CONFLICT (group_key, title) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_categories (group_key, title, sort) VALUES ('İdman', 'Güləş', 13) ON CONFLICT (group_key, title) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_categories (group_key, title, sort) VALUES ('İdman', 'Şahmat', 14) ON CONFLICT (group_key, title) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_categories (group_key, title, sort) VALUES ('İdman', 'Boulinq', 15) ON CONFLICT (group_key, title) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_groups (key, title, sort) VALUES ('Təbiət', 'Təbiət', 2) ON CONFLICT (key) DO UPDATE SET title = EXCLUDED.title, sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_categories (group_key, title, sort) VALUES ('Təbiət', 'Yürüş', 1) ON CONFLICT (group_key, title) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_categories (group_key, title, sort) VALUES ('Təbiət', 'Kemping', 2) ON CONFLICT (group_key, title) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_categories (group_key, title, sort) VALUES ('Təbiət', 'Alpinizm', 3) ON CONFLICT (group_key, title) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_categories (group_key, title, sort) VALUES ('Təbiət', 'Balıqçılıq', 4) ON CONFLICT (group_key, title) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_categories (group_key, title, sort) VALUES ('Təbiət', 'Piknik', 5) ON CONFLICT (group_key, title) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_categories (group_key, title, sort) VALUES ('Təbiət', 'At sürmə', 6) ON CONFLICT (group_key, title) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_categories (group_key, title, sort) VALUES ('Təbiət', 'Quş müşahidəsi', 7) ON CONFLICT (group_key, title) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_groups (key, title, sort) VALUES ('Mədəniyyət', 'Mədəniyyət', 3) ON CONFLICT (key) DO UPDATE SET title = EXCLUDED.title, sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_categories (group_key, title, sort) VALUES ('Mədəniyyət', 'Muzey', 1) ON CONFLICT (group_key, title) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_categories (group_key, title, sort) VALUES ('Mədəniyyət', 'Teatr', 2) ON CONFLICT (group_key, title) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_categories (group_key, title, sort) VALUES ('Mədəniyyət', 'Kino', 3) ON CONFLICT (group_key, title) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_categories (group_key, title, sort) VALUES ('Mədəniyyət', 'Sərgi', 4) ON CONFLICT (group_key, title) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_categories (group_key, title, sort) VALUES ('Mədəniyyət', 'Kitab klubu', 5) ON CONFLICT (group_key, title) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_categories (group_key, title, sort) VALUES ('Mədəniyyət', 'Poeziya gecəsi', 6) ON CONFLICT (group_key, title) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_categories (group_key, title, sort) VALUES ('Mədəniyyət', 'Tarix turu', 7) ON CONFLICT (group_key, title) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_groups (key, title, sort) VALUES ('Musiqi', 'Musiqi', 4) ON CONFLICT (key) DO UPDATE SET title = EXCLUDED.title, sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_categories (group_key, title, sort) VALUES ('Musiqi', 'Konsert', 1) ON CONFLICT (group_key, title) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_categories (group_key, title, sort) VALUES ('Musiqi', 'Cem-sessiya', 2) ON CONFLICT (group_key, title) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_categories (group_key, title, sort) VALUES ('Musiqi', 'Karaoke', 3) ON CONFLICT (group_key, title) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_categories (group_key, title, sort) VALUES ('Musiqi', 'Muğam', 4) ON CONFLICT (group_key, title) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_categories (group_key, title, sort) VALUES ('Musiqi', 'Caz', 5) ON CONFLICT (group_key, title) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_categories (group_key, title, sort) VALUES ('Musiqi', 'DJ gecəsi', 6) ON CONFLICT (group_key, title) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_categories (group_key, title, sort) VALUES ('Musiqi', 'Musiqi aləti dərsi', 7) ON CONFLICT (group_key, title) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_groups (key, title, sort) VALUES ('Yemək və içki', 'Yemək və içki', 5) ON CONFLICT (key) DO UPDATE SET title = EXCLUDED.title, sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_categories (group_key, title, sort) VALUES ('Yemək və içki', 'Qəhvə', 1) ON CONFLICT (group_key, title) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_categories (group_key, title, sort) VALUES ('Yemək və içki', 'Çay söhbəti', 2) ON CONFLICT (group_key, title) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_categories (group_key, title, sort) VALUES ('Yemək və içki', 'Şam yeməyi', 3) ON CONFLICT (group_key, title) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_categories (group_key, title, sort) VALUES ('Yemək və içki', 'Səhər yeməyi', 4) ON CONFLICT (group_key, title) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_categories (group_key, title, sort) VALUES ('Yemək və içki', 'Kulinariya dərsi', 5) ON CONFLICT (group_key, title) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_categories (group_key, title, sort) VALUES ('Yemək və içki', 'Dequstasiya', 6) ON CONFLICT (group_key, title) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_categories (group_key, title, sort) VALUES ('Yemək və içki', 'Küçə yeməkləri', 7) ON CONFLICT (group_key, title) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_groups (key, title, sort) VALUES ('Təhsil', 'Təhsil', 6) ON CONFLICT (key) DO UPDATE SET title = EXCLUDED.title, sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_categories (group_key, title, sort) VALUES ('Təhsil', 'Dil mübadiləsi', 1) ON CONFLICT (group_key, title) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_categories (group_key, title, sort) VALUES ('Təhsil', 'Seminar', 2) ON CONFLICT (group_key, title) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_categories (group_key, title, sort) VALUES ('Təhsil', 'Mühazirə', 3) ON CONFLICT (group_key, title) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_categories (group_key, title, sort) VALUES ('Təhsil', 'İmtahana hazırlıq', 4) ON CONFLICT (group_key, title) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_categories (group_key, title, sort) VALUES ('Təhsil', 'Birlikdə dərs', 5) ON CONFLICT (group_key, title) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_categories (group_key, title, sort) VALUES ('Təhsil', 'Elm söhbəti', 6) ON CONFLICT (group_key, title) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_groups (key, title, sort) VALUES ('Texnologiya', 'Texnologiya', 7) ON CONFLICT (key) DO UPDATE SET title = EXCLUDED.title, sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_categories (group_key, title, sort) VALUES ('Texnologiya', 'Hakaton', 1) ON CONFLICT (group_key, title) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_categories (group_key, title, sort) VALUES ('Texnologiya', 'Proqramlaşdırma', 2) ON CONFLICT (group_key, title) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_categories (group_key, title, sort) VALUES ('Texnologiya', 'Süni intellekt', 3) ON CONFLICT (group_key, title) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_categories (group_key, title, sort) VALUES ('Texnologiya', 'Startap', 4) ON CONFLICT (group_key, title) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_categories (group_key, title, sort) VALUES ('Texnologiya', 'Oyun hazırlama', 5) ON CONFLICT (group_key, title) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_categories (group_key, title, sort) VALUES ('Texnologiya', 'Dizayn', 6) ON CONFLICT (group_key, title) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_categories (group_key, title, sort) VALUES ('Texnologiya', 'Robototexnika', 7) ON CONFLICT (group_key, title) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_groups (key, title, sort) VALUES ('Biznes və karyera', 'Biznes və karyera', 8) ON CONFLICT (key) DO UPDATE SET title = EXCLUDED.title, sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_categories (group_key, title, sort) VALUES ('Biznes və karyera', 'Networking', 1) ON CONFLICT (group_key, title) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_categories (group_key, title, sort) VALUES ('Biznes və karyera', 'Karyera', 2) ON CONFLICT (group_key, title) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_categories (group_key, title, sort) VALUES ('Biznes və karyera', 'Sahibkarlıq', 3) ON CONFLICT (group_key, title) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_categories (group_key, title, sort) VALUES ('Biznes və karyera', 'Marketinq', 4) ON CONFLICT (group_key, title) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_categories (group_key, title, sort) VALUES ('Biznes və karyera', 'Maliyyə savadlılığı', 5) ON CONFLICT (group_key, title) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_categories (group_key, title, sort) VALUES ('Biznes və karyera', 'Müsahibəyə hazırlıq', 6) ON CONFLICT (group_key, title) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_groups (key, title, sort) VALUES ('Oyunlar', 'Oyunlar', 9) ON CONFLICT (key) DO UPDATE SET title = EXCLUDED.title, sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_categories (group_key, title, sort) VALUES ('Oyunlar', 'Stolüstü oyunlar', 1) ON CONFLICT (group_key, title) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_categories (group_key, title, sort) VALUES ('Oyunlar', 'Kibersport', 2) ON CONFLICT (group_key, title) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_categories (group_key, title, sort) VALUES ('Oyunlar', 'Kviz', 3) ON CONFLICT (group_key, title) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_categories (group_key, title, sort) VALUES ('Oyunlar', 'Mafiya', 4) ON CONFLICT (group_key, title) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_categories (group_key, title, sort) VALUES ('Oyunlar', 'Nərd', 5) ON CONFLICT (group_key, title) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_categories (group_key, title, sort) VALUES ('Oyunlar', 'Video oyunlar', 6) ON CONFLICT (group_key, title) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_categories (group_key, title, sort) VALUES ('Oyunlar', 'Escape room', 7) ON CONFLICT (group_key, title) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_groups (key, title, sort) VALUES ('İncəsənət', 'İncəsənət', 10) ON CONFLICT (key) DO UPDATE SET title = EXCLUDED.title, sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_categories (group_key, title, sort) VALUES ('İncəsənət', 'Rəsm', 1) ON CONFLICT (group_key, title) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_categories (group_key, title, sort) VALUES ('İncəsənət', 'Foto-gəzinti', 2) ON CONFLICT (group_key, title) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_categories (group_key, title, sort) VALUES ('İncəsənət', 'Əl işləri', 3) ON CONFLICT (group_key, title) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_categories (group_key, title, sort) VALUES ('İncəsənət', 'Rəqs', 4) ON CONFLICT (group_key, title) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_categories (group_key, title, sort) VALUES ('İncəsənət', 'Xalçaçılıq', 5) ON CONFLICT (group_key, title) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_categories (group_key, title, sort) VALUES ('İncəsənət', 'Keramika', 6) ON CONFLICT (group_key, title) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_categories (group_key, title, sort) VALUES ('İncəsənət', 'Yazı emalatxanası', 7) ON CONFLICT (group_key, title) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_groups (key, title, sort) VALUES ('Könüllülük', 'Könüllülük', 11) ON CONFLICT (key) DO UPDATE SET title = EXCLUDED.title, sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_categories (group_key, title, sort) VALUES ('Könüllülük', 'Təmizlik aksiyası', 1) ON CONFLICT (group_key, title) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_categories (group_key, title, sort) VALUES ('Könüllülük', 'Xeyriyyə', 2) ON CONFLICT (group_key, title) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_categories (group_key, title, sort) VALUES ('Könüllülük', 'Heyvanlara yardım', 3) ON CONFLICT (group_key, title) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_categories (group_key, title, sort) VALUES ('Könüllülük', 'Ağac əkmə', 4) ON CONFLICT (group_key, title) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_categories (group_key, title, sort) VALUES ('Könüllülük', 'Qan donorluğu', 5) ON CONFLICT (group_key, title) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_groups (key, title, sort) VALUES ('Səyahət və digər', 'Səyahət və digər', 12) ON CONFLICT (key) DO UPDATE SET title = EXCLUDED.title, sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_categories (group_key, title, sort) VALUES ('Səyahət və digər', 'Şəhər turu', 1) ON CONFLICT (group_key, title) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_categories (group_key, title, sort) VALUES ('Səyahət və digər', 'Səfər', 2) ON CONFLICT (group_key, title) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_categories (group_key, title, sort) VALUES ('Səyahət və digər', 'Ailə', 3) ON CONFLICT (group_key, title) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_categories (group_key, title, sort) VALUES ('Səyahət və digər', 'Sağlamlıq', 4) ON CONFLICT (group_key, title) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_categories (group_key, title, sort) VALUES ('Səyahət və digər', 'Mənəvi inkişaf', 5) ON CONFLICT (group_key, title) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_categories (group_key, title, sort) VALUES ('Səyahət və digər', 'Valideynlər', 6) ON CONFLICT (group_key, title) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_categories (group_key, title, sort) VALUES ('Səyahət və digər', 'Tələbələr', 7) ON CONFLICT (group_key, title) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_categories (group_key, title, sort) VALUES ('Səyahət və digər', 'Digər', 8) ON CONFLICT (group_key, title) DO UPDATE SET sort = EXCLUDED.sort;

-- universitetlər
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('universities', 'Azərbaycan Dillər Universiteti', 1) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('universities', 'Azərbaycan Dövlət İqtisad Universiteti (UNEC)', 2) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('universities', 'Azərbaycan Dövlət Mədəniyyət və İncəsənət Universiteti', 3) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('universities', 'Azərbaycan Dövlət Neft və Sənaye Universiteti', 4) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('universities', 'Azərbaycan Dövlət Pedaqoji Universiteti', 5) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('universities', 'Azərbaycan Dövlət Rəssamlıq Akademiyası', 6) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('universities', 'Azərbaycan Memarlıq və İnşaat Universiteti', 7) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('universities', 'Azərbaycan Milli Konservatoriyası', 8) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('universities', 'Azərbaycan Texniki Universiteti', 9) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('universities', 'Azərbaycan Texnologiya Universiteti', 10) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('universities', 'Bakı Dövlət Universiteti', 11) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('universities', 'Bakı Mühəndislik Universiteti', 12) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('universities', 'Bakı Slavyan Universiteti', 13) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('universities', 'Gəncə Dövlət Universiteti', 14) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('universities', 'Lənkəran Dövlət Universiteti', 15) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('universities', 'Mingəçevir Dövlət Universiteti', 16) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('universities', 'Naxçıvan Dövlət Universiteti', 17) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('universities', 'Qarabağ Universiteti', 18) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('universities', 'Sumqayıt Dövlət Universiteti', 19) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('universities', 'Türkiyə-Azərbaycan Universiteti', 20) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('universities', 'Üzeyir Hacıbəyli adına Bakı Musiqi Akademiyası', 21) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('universities', 'ADA Universiteti', 22) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('universities', 'Azərbaycan Dövlət Aqrar Universiteti', 23) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('universities', 'Azərbaycan Dövlət Bədən Tərbiyəsi və İdman Akademiyası', 24) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('universities', 'Azərbaycan Dövlət Dəniz Akademiyası', 25) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('universities', 'Azərbaycan İlahiyyat İnstitutu', 26) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('universities', 'Azərbaycan Respublikasının Prezidenti yanında Dövlət İdarəçilik Akademiyası', 27) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('universities', 'Azərbaycan Tibb Universiteti', 28) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('universities', 'Azərbaycan Turizm və Menecment Universiteti', 29) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('universities', 'Azərbaycan-Fransız Universiteti (UFAZ)', 30) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('universities', 'Bakı Ali Neft Məktəbi', 31) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('universities', 'Bakı Xoreoqrafiya Akademiyası', 32) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('universities', 'İ.M.Seçenov adına Birinci Moskva Dövlət Tibb Universitetinin Bakı filialı', 33) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('universities', 'M.V.Lomonosov adına Moskva Dövlət Universitetinin Bakı filialı', 34) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('universities', 'Milli Aviasiya Akademiyası', 35) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('universities', 'Daxili İşlər Nazirliyinin Polis Akademiyası', 36) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('universities', 'Dövlət Gömrük Komitəsinin Akademiyası', 37) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('universities', 'Dövlət Təhlükəsizliyi Xidmətinin Heydər Əliyev adına Akademiyası', 38) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('universities', 'Ədliyyə Akademiyası', 39) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('universities', 'Fövqəladə Hallar Nazirliyinin Akademiyası', 40) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('universities', 'Milli Müdafiə Universiteti', 41) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('universities', 'Azərbaycan Əmək və Sosial Münasibətlər Akademiyası', 42) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('universities', 'Azərbaycan Kooperasiya Universiteti', 43) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('universities', 'Azərbaycan Universiteti', 44) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('universities', 'Bakı Avrasiya Universiteti', 45) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('universities', 'Bakı Biznes Universiteti', 46) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('universities', 'Odlar Yurdu Universiteti', 47) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('universities', 'Qərbi Kaspi Universiteti', 48) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('universities', 'Xəzər Universiteti', 49) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('universities', 'Digər', 50) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;

-- statuslar
INSERT INTO public.taxonomy_list (list_key, value, label, sort) VALUES ('statuses', 'school', 'Məktəbli', 1) ON CONFLICT (list_key, value) DO UPDATE SET label = EXCLUDED.label, sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, label, sort) VALUES ('statuses', 'student', 'Tələbə', 2) ON CONFLICT (list_key, value) DO UPDATE SET label = EXCLUDED.label, sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, label, sort) VALUES ('statuses', 'working', 'İşləyirəm', 3) ON CONFLICT (list_key, value) DO UPDATE SET label = EXCLUDED.label, sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, label, sort) VALUES ('statuses', 'job_seeking', 'İş axtarıram', 4) ON CONFLICT (list_key, value) DO UPDATE SET label = EXCLUDED.label, sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, label, sort) VALUES ('statuses', 'entrepreneur', 'Sahibkaram', 5) ON CONFLICT (list_key, value) DO UPDATE SET label = EXCLUDED.label, sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, label, sort) VALUES ('statuses', 'freelancer', 'Frilanserəm', 6) ON CONFLICT (list_key, value) DO UPDATE SET label = EXCLUDED.label, sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, label, sort) VALUES ('statuses', 'other', 'Digər', 7) ON CONFLICT (list_key, value) DO UPDATE SET label = EXCLUDED.label, sort = EXCLUDED.sort;

-- language_options
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('language_options', 'Azərbaycan dili', 1) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('language_options', 'İngilis dili', 2) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('language_options', 'Rus dili', 3) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('language_options', 'Türk dili', 4) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('language_options', 'Alman dili', 5) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('language_options', 'Fransız dili', 6) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('language_options', 'Ərəb dili', 7) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('language_options', 'Fars dili', 8) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('language_options', 'Çin dili', 9) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('language_options', 'İspan dili', 10) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('language_options', 'Gürcü dili', 11) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('language_options', 'Koreya dili', 12) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('language_options', 'Yapon dili', 13) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('language_options', 'İtalyan dili', 14) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;

-- language_levels
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('language_levels', 'Başlanğıc', 1) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('language_levels', 'Orta', 2) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('language_levels', 'Yaxşı', 3) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('language_levels', 'Ana dili', 4) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('language_levels', 'Yeni dostlar tapmaq', 5) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('language_levels', 'İdman yoldaşı', 6) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('language_levels', 'Networking və karyera', 7) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('language_levels', 'Dil mübadiləsi', 8) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('language_levels', 'Hobbi qrupu', 9) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('language_levels', 'Birlikdə öyrənmək', 10) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('language_levels', 'Səyahət yoldaşı', 11) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('language_levels', 'Könüllülük', 12) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('language_levels', 'Şəhəri kəşf etmək', 13) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('language_levels', 'Startap komandası', 14) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;

-- goals
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('goals', 'Yeni dostlar tapmaq', 1) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('goals', 'İdman yoldaşı', 2) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('goals', 'Networking və karyera', 3) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('goals', 'Dil mübadiləsi', 4) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('goals', 'Hobbi qrupu', 5) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('goals', 'Birlikdə öyrənmək', 6) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('goals', 'Səyahət yoldaşı', 7) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('goals', 'Könüllülük', 8) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('goals', 'Şəhəri kəşf etmək', 9) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('goals', 'Startap komandası', 10) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;

-- availability_options
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('availability_options', 'Bazar ertəsi — səhər (08:00–12:00)', 1) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('availability_options', 'Bazar ertəsi — gündüz (12:00–17:00)', 2) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('availability_options', 'Bazar ertəsi — axşam (17:00–22:00)', 3) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('availability_options', 'Bazar ertəsi — gecə (22:00-dən sonra)', 4) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('availability_options', 'Çərşənbə axşamı — səhər (08:00–12:00)', 5) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('availability_options', 'Çərşənbə axşamı — gündüz (12:00–17:00)', 6) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('availability_options', 'Çərşənbə axşamı — axşam (17:00–22:00)', 7) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('availability_options', 'Çərşənbə axşamı — gecə (22:00-dən sonra)', 8) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('availability_options', 'Çərşənbə — səhər (08:00–12:00)', 9) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('availability_options', 'Çərşənbə — gündüz (12:00–17:00)', 10) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('availability_options', 'Çərşənbə — axşam (17:00–22:00)', 11) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('availability_options', 'Çərşənbə — gecə (22:00-dən sonra)', 12) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('availability_options', 'Cümə axşamı — səhər (08:00–12:00)', 13) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('availability_options', 'Cümə axşamı — gündüz (12:00–17:00)', 14) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('availability_options', 'Cümə axşamı — axşam (17:00–22:00)', 15) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('availability_options', 'Cümə axşamı — gecə (22:00-dən sonra)', 16) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('availability_options', 'Cümə — səhər (08:00–12:00)', 17) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('availability_options', 'Cümə — gündüz (12:00–17:00)', 18) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('availability_options', 'Cümə — axşam (17:00–22:00)', 19) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('availability_options', 'Cümə — gecə (22:00-dən sonra)', 20) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('availability_options', 'Şənbə — səhər (08:00–12:00)', 21) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('availability_options', 'Şənbə — gündüz (12:00–17:00)', 22) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('availability_options', 'Şənbə — axşam (17:00–22:00)', 23) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('availability_options', 'Şənbə — gecə (22:00-dən sonra)', 24) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('availability_options', 'Bazar — səhər (08:00–12:00)', 25) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('availability_options', 'Bazar — gündüz (12:00–17:00)', 26) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('availability_options', 'Bazar — axşam (17:00–22:00)', 27) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('availability_options', 'Bazar — gecə (22:00-dən sonra)', 28) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;

-- group_sizes
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('group_sizes', 'Təkbətək', 1) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('group_sizes', '2–3 nəfər', 2) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('group_sizes', 'Kiçik qrup (3–6)', 3) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('group_sizes', 'Orta qrup (7–15)', 4) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('group_sizes', 'Böyük qrup (15+)', 5) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('group_sizes', 'Nə qədər çox, o qədər yaxşı (30+)', 6) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;

-- budgets
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('budgets', 'Yalnız pulsuz', 1) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('budgets', '5 AZN-ə qədər', 2) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('budgets', '10 AZN-ə qədər', 3) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('budgets', '20 AZN-ə qədər', 4) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('budgets', '30 AZN-ə qədər', 5) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('budgets', '50 AZN-ə qədər', 6) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('budgets', '100 AZN-ə qədər', 7) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('budgets', '150 AZN-ə qədər', 8) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('budgets', 'Fərq etmir', 9) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;

-- schools
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('schools', 'Fizika, riyaziyyat və informatika təmayüllü Respublika liseyi (Bakı)', 1) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('schools', 'S.C.Pişəvəri adına humanitar fənlər gimnaziyası (Bakı)', 2) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('schools', 'A.S.Makarenko adına humanitar fənlər təmayüllü gimnaziya (Bakı)', 3) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('schools', 'Səttar Bəhlulzadə adına xarici dillər təmayüllü gimnaziya (Bakı)', 4) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('schools', '2 nömrəli texniki-humanitar lisey (Bakı)', 5) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('schools', '16 nömrəli texniki-humanitar lisey (Bakı)', 6) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('schools', '147 nömrəli texniki-humanitar lisey (Bakı)', 7) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('schools', '20 saylı məktəb-lisey (Bakı)', 8) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('schools', '53 saylı tam orta məktəb (Bakı)', 9) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('schools', '245 saylı tam orta məktəb (Bakı)', 10) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('schools', 'Heydər Əliyev adına lisey (Bakı)', 11) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('schools', 'Beynəlxalq məktəb (Bakı)', 12) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('schools', 'Texniki, humanitar və təbiət təmayüllü lisey (Şamaxı)', 13) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('schools', 'Fizika-riyaziyyat və humanitar təmayüllü lisey (Şirvan)', 14) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('schools', 'Digər', 15) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;

-- work_fields
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('work_fields', 'IT və Proqramlaşdırma', 1) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('work_fields', 'Maliyyə və Uçot', 2) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('work_fields', 'Marketinq və PR', 3) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('work_fields', 'Satış', 4) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('work_fields', 'İnsan Resursları', 5) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('work_fields', 'Təhsil', 6) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('work_fields', 'Səhiyyə', 7) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('work_fields', 'Hüquq', 8) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('work_fields', 'Memarlıq və İnşaat', 9) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('work_fields', 'Mühəndislik', 10) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('work_fields', 'Logistika və Nəqliyyat', 11) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('work_fields', 'İstehsalat', 12) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('work_fields', 'Pərakəndə Satış (Retail)', 13) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('work_fields', 'Turizm və Qonaqpərvərlik', 14) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('work_fields', 'Media və Dizayn', 15) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('work_fields', 'Kənd Təsərrüfatı', 16) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('work_fields', 'Dövlət Qulluğu', 17) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('work_fields', 'Elmi Tədqiqat', 18) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('work_fields', 'İdman və Fitness', 19) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('work_fields', 'Gözəllik və Kosmetologiya', 20) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('work_fields', 'Avtomobil Xidməti', 21) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('work_fields', 'Mədəniyyət və İncəsənət', 22) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('work_fields', 'Digər', 23) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;

-- rol_categories
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('rol_categories', 'Əyləncə və Gecə həyatı', 1) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('rol_categories', 'Kafe və Yemək', 2) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('rol_categories', 'İdman və Aktivlik', 3) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('rol_categories', 'Təbiət və Səyahət', 4) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('rol_categories', 'Mədəniyyət və İncəsənət', 5) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('rol_categories', 'Oyun və Hobbi', 6) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('rol_categories', 'Musiqi', 7) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;
INSERT INTO public.taxonomy_list (list_key, value, sort) VALUES ('rol_categories', 'Könüllülük və Sosial', 8) ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;

-- rolCategoryHints / traitLabels
INSERT INTO public.taxonomy_list (list_key, value, label, sort) VALUES ('rol_category_hints', 'Əyləncə və Gecə həyatı', 'klub, bar, karaoke', 1) ON CONFLICT (list_key, value) DO UPDATE SET label = EXCLUDED.label;
INSERT INTO public.taxonomy_list (list_key, value, label, sort) VALUES ('rol_category_hints', 'Kafe və Yemək', 'kafe, restoran, kofe görüşləri', 2) ON CONFLICT (list_key, value) DO UPDATE SET label = EXCLUDED.label;
INSERT INTO public.taxonomy_list (list_key, value, label, sort) VALUES ('rol_category_hints', 'İdman və Aktivlik', 'futbol, tennis, qaçış, velosiped, fitnes', 3) ON CONFLICT (list_key, value) DO UPDATE SET label = EXCLUDED.label;
INSERT INTO public.taxonomy_list (list_key, value, label, sort) VALUES ('rol_category_hints', 'Təbiət və Səyahət', 'hiking, kamp, Qəbələ, Şahdağ', 4) ON CONFLICT (list_key, value) DO UPDATE SET label = EXCLUDED.label;
INSERT INTO public.taxonomy_list (list_key, value, label, sort) VALUES ('rol_category_hints', 'Mədəniyyət və İncəsənət', 'teatr, muzey, konsert, sərgi', 5) ON CONFLICT (list_key, value) DO UPDATE SET label = EXCLUDED.label;
INSERT INTO public.taxonomy_list (list_key, value, label, sort) VALUES ('rol_category_hints', 'Oyun və Hobbi', 'stolüstü oyunlar, PlayStation, kitab klubu, foto', 6) ON CONFLICT (list_key, value) DO UPDATE SET label = EXCLUDED.label;
INSERT INTO public.taxonomy_list (list_key, value, label, sort) VALUES ('rol_category_hints', 'Musiqi', 'canlı musiqi, jam session', 7) ON CONFLICT (list_key, value) DO UPDATE SET label = EXCLUDED.label;
INSERT INTO public.taxonomy_list (list_key, value, label, sort) VALUES ('rol_category_hints', 'Könüllülük və Sosial', 'xeyriyyə, təmizlik aksiyaları', 8) ON CONFLICT (list_key, value) DO UPDATE SET label = EXCLUDED.label;
INSERT INTO public.taxonomy_list (list_key, value, label, sort) VALUES ('trait_labels', 'openness', 'Açıqlıq', 1) ON CONFLICT (list_key, value) DO UPDATE SET label = EXCLUDED.label;
INSERT INTO public.taxonomy_list (list_key, value, label, sort) VALUES ('trait_labels', 'conscientiousness', 'Məsuliyyətlilik', 2) ON CONFLICT (list_key, value) DO UPDATE SET label = EXCLUDED.label;
INSERT INTO public.taxonomy_list (list_key, value, label, sort) VALUES ('trait_labels', 'extraversion', 'Ekstroversiya', 3) ON CONFLICT (list_key, value) DO UPDATE SET label = EXCLUDED.label;
INSERT INTO public.taxonomy_list (list_key, value, label, sort) VALUES ('trait_labels', 'agreeableness', 'Xoş münasibət', 4) ON CONFLICT (list_key, value) DO UPDATE SET label = EXCLUDED.label;
INSERT INTO public.taxonomy_list (list_key, value, label, sort) VALUES ('trait_labels', 'stability', 'Emosional sabitlik', 5) ON CONFLICT (list_key, value) DO UPDATE SET label = EXCLUDED.label;

-- ── 6) PostgREST girişləri (self-host: yeni cədvəllərə anon GRANT lazımdır) ──
GRANT SELECT ON public.taxonomy_cities, public.taxonomy_groups,
  public.taxonomy_categories, public.taxonomy_list, public.content_state
  TO anon, authenticated;
