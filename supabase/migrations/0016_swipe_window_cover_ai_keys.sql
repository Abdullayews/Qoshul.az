-- ═══════════════════════════════════════════════════════════════════════════
-- Qoshul.az — 0016: D-187 (Loop 6, sahib direktivi 2026-11-28)
--
-- Sahib tələbləri:
--   1. „Kec“ dedikde 1 ay (30 gun) mudetinde user bu insani gormemelidir
--      → fn_read_swipes PASS-lari 30 gunluk pəncərə ilə qaytarır; eski
--        PASS-lar (30+ gun) kart dəstinə GERİ qayıdır.
--   2. „Maraglaniram“ → chat acilmalidir, kart siyahisindan tam silinmeli
--      → LIKE hərəkətləri məcburi şəkildə qalıcıdır (10 il) və funksional
--        olaraq “chat açıldı” kimi oxunur — client Chats ekranında
--        LIKE edilmiş insanları göstərir (chat hələ açılmasa belə).
--   3. İstifadəçi öz seçdiyi UZUN ŞƏKİL (cover) → profiles.cover_image_key.
--   4. ai_api_keys cədvəli — Gemini API açarı DB-də saxlanılır
--      (client-ə heç vaxt düşmür; M4 SECURITY-si ilə oxunur).
-- ═══════════════════════════════════════════════════════════════════════════

-- ── 1. fn_read_swipes: 30 günlük PASS pəncərəsi ────────────────────────────
-- Semantika:
--   LIKE  → HƏMİŞƏ qayıdır (kart bir daha görünmür; chat mövcuddur).
--   PASS  → yalnız son 30 gün içindəkilər qayıdır; 30+ günlük PASS
--           tarixçəsi saxlanılır (swipes cədvəri dəyişilmir), amma
--           namizəd siyahısında YENİDƏN görünür (müddət bitib).
create or replace function public.fn_read_swipes()
returns table(person_id uuid, interested boolean)
language plpgsql stable security definer set search_path = public as $$
declare
  me uuid := auth.uid();
begin
  if me is null then raise exception 'NOT_AUTHENTICATED'; end if;
  -- D-187: LIKE həmişə + PASS yalnız 30 günlük pəncərədə.
  -- Həmin (target, day) cütündən birdən çox sətir ola bilər (on conflict
  -- do nothing idempotensiyası) — distinct target səviyyəsində birləşdir.
  return query
    select distinct on (s.target_id)
      s.target_id,
      (s.action = 'LIKE')
    from public.swipes s
    where s.swiper_id = me
      and (
        s.action = 'LIKE'
        or s.created_at >= now() - interval '30 days'
      )
    order by s.target_id, s.created_at desc;
end;
$$;

-- ── 2. fn_match_candidates: eyni 30 günlük PASS pəncərəsi ──────────────────
-- D-187: namizədlər yalnız „yaxınlıqda keçilmiş“ insanları çıxarır —
-- 30+ gün öncə keçilmiş insan YENİDƏN dəstə qayıdır.
create or replace function public.fn_match_candidates(
  p_radius_m int default 5000
) returns table(profile_id uuid, first_name text, city text, distance_m numeric)
language plpgsql stable security definer set search_path = public as $$
declare
  me uuid := auth.uid(); my_geo geography;
begin
  if me is null then raise exception 'NOT_AUTHENTICATED'; end if;
  select last_location into my_geo from public.profiles where id = me;
  if my_geo is null then return; end if;
  return query
    select p.id, p.first_name, p.city,
           st_distance(my_geo, p.last_location)::numeric
    from public.profiles p
    where p.id <> me
      and p.last_location is not null
      and (p.restricted_until is null or p.restricted_until <= now())
      and p.map_visibility <> 'OFF'
      and (p.map_visibility = 'EVERYONE' or exists (
            select 1 from public.matches m
            where (m.a_id = p.id and m.b_id = me) or (m.b_id = p.id and m.a_id = me)))
      and not exists (select 1 from public.blocks b
            where (b.blocker_id = p.id and b.blocked_id = me)
               or (b.blocked_id = p.id and b.blocker_id = me))
      and not exists (select 1 from public.swipes s
            where s.swiper_id = me and s.target_id = p.id
              and (s.action = 'LIKE'
                   or s.created_at >= now() - interval '30 days'))
      and st_dwithin(my_geo, p.last_location, p_radius_m)
    order by st_distance(my_geo, p.last_location);
end;
$$;

-- ── 3. Cover (uzun profil şəkli) açarı ─────────────────────────────────────
-- profile_cards görünüşünə də düşür (kəşf kartında öz cover-ı göstərmək
-- üçün gələcək istifadə; photo_urls[2] ilə eyni semantika).
alter table public.profiles
  add column if not exists cover_image_key text;

comment on column public.profiles.cover_image_key is
  'D-187: istifadəçinin seçdiyi uzun (cover) şəkil açarı — brend açarları (coffee/padel/tech/friends_baku/night_city). NULL = default.';

-- recreate: sütun sırası dəyişmir (drop-first — create or replace view
-- mövcud view-da YENİ sütunun mövcud sütun adını dəyişməsinə icazə vermir)
drop view if exists public.profile_cards;
create view public.profile_cards
  with (security_invoker = true) as
select
  p.id, p.first_name, p.last_name, p.city, p.status, p.university,
  p.work_field, p.languages, p.goals, p.personality, p.availability,
  p.group_size, p.budget, p.bio, p.photo_count, p.map_visibility,
  p.show_distance, p.xp, p.role, p.onboarded, p.created_at,
  p.cover_image_key,
  case
    when p.map_visibility = 'OFF' or p.last_location is null then null
    else round(st_y(p.last_location::geometry)::numeric, 2)
  end as map_lat,
  case
    when p.map_visibility = 'OFF' or p.last_location is null then null
    else round(st_x(p.last_location::geometry)::numeric, 2)
  end as map_lng
from public.profiles p;

-- ── 4. fn_set_cover — cover seçimi ─────────────────────────────────────────
create or replace function public.fn_set_cover(
  p_image_key text
) returns boolean
language plpgsql security definer set search_path = public as $$
declare
  me uuid := auth.uid();
begin
  if me is null then raise exception 'NOT_AUTHENTICATED'; end if;
  if p_image_key is null or btrim(p_image_key) = '' then
    update public.profiles set cover_image_key = null where id = me;
  else
    update public.profiles set cover_image_key = p_image_key where id = me;
  end if;
  return true;
end;
$$;

revoke execute on function public.fn_set_cover(text) from public, anon;
grant execute on function public.fn_set_cover(text) to authenticated;

-- ── 5. ai_api_keys — AI açarlarının mərkəzi saxlanışı ──────────────────────
-- M4 mikroservisi (yalnız o) oxuyur; RLS: heç bir klient roluna select YOX.
-- Gemini açarı burada, service tərəfində istifadə olunur.
create table if not exists public.ai_api_keys (
  id text primary key default public.ulid(),
  provider text not null check (provider in ('GEMINI', 'OPENAI', 'ANTHROPIC')),
  key_encrypted text not null,
  is_active boolean not null default true,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  unique (provider)
);

comment on table public.ai_api_keys is
  'D-187: AI provayder açarları — yalnız M4 (postgres superuser konteksti) oxuyur. Klient RLS ilə GÖRÜNMEZ.';

alter table public.ai_api_keys enable row level security;
-- heç bir policy YOX → anon/authenticated üçün tam bağlı.
-- (grant usage onsuz da 0001-də verilib — təkrar lazım deyil)
-- M4 (service_role) READ haqqı — PostgREST RLS bypass edir, amma GRANT
-- lazımdır (canlı testdə 42501 „permission denied“ idi — 2026-11-28):
grant select on public.ai_api_keys to service_role;

-- ── 6. fn_save_profile-ə p_cover_image_key parametri ──────────────────────
-- (cover redaktə ekranından birbaşa save axınına düşsün)
-- Gövdə 0015 semantikasını BİRBİR saxlayır (üçvəziyyətli clearing,
-- onboarded yalnız irəliləyir, maraqlar atomik əvəzetmə) + cover sütunu.
create or replace function public.fn_save_profile(
    p_first_name     text default null,
    p_last_name      text default null,
    p_birth_date     date default null,
    p_gender         text default null,
    p_bio            text default null,
    p_photo_count    integer default null,
    p_city           text default null,
    p_status         text default null,
    p_university     text default null,
    p_work_field     text default null,
    p_languages      jsonb default null,
    p_goals          jsonb default null,
    p_personality    jsonb default null,
    p_availability   jsonb default null,
    p_group_size     text default null,
    p_budget         text default null,
    p_onboarded      boolean default null,
    p_profile_completed boolean default null,
    p_interests      jsonb default null,
    p_cover_image_key text default null
) returns boolean
language plpgsql
security definer
set search_path = 'public'
as $function$
declare
    me uuid := auth.uid();
begin
    if me is null then
        raise exception 'NOT_AUTHENTICATED';
    end if;

    insert into public.profiles (id) values (me) on conflict (id) do nothing;

    update public.profiles set
        first_name    = coalesce(p_first_name, first_name),
        last_name     = coalesce(p_last_name, last_name),
        birth_date    = coalesce(p_birth_date, birth_date),
        gender        = coalesce(p_gender, gender),
        bio           = coalesce(p_bio, bio),
        photo_count   = coalesce(p_photo_count, photo_count),
        city          = coalesce(p_city, city),
        status        = coalesce(p_status, status),
        university    = coalesce(p_university, university),
        work_field    = coalesce(p_work_field, work_field),
        languages     = coalesce(p_languages, languages),
        goals         = coalesce(p_goals, goals),
        personality   = coalesce(p_personality, personality),
        availability  = coalesce(p_availability, availability),
        -- D-184: üçvəziyyətli clearing — '' → NULL yaz (seçim geri alınıb);
        -- NULL → toxunma. trim: yalnız boşluq göndərilsə də təmizlə.
        group_size    = case
                            when p_group_size is null then group_size
                            when btrim(p_group_size) = '' then null
                            else p_group_size
                        end,
        budget        = case
                            when p_budget is null then budget
                            when btrim(p_budget) = '' then null
                            else p_budget
                        end,
        -- onboarded yalnız İRƏLİYİR (true) — heç vaxt geri düşmür
        onboarded     = onboarded or coalesce(p_onboarded, false),
        profile_completed = profile_completed or coalesce(p_profile_completed, false),
        -- D-187: cover — eyni üçvəziyyətli clearing (boş → NULL)
        cover_image_key = case
                            when p_cover_image_key is null then cover_image_key
                            when btrim(p_cover_image_key) = '' then null
                            else btrim(p_cover_image_key)
                        end,
        updated_at    = now()
    where id = me;

    -- Maraqlar — atomik əvəzetmə (p_interests null-dursa toxunmur)
    if p_interests is not null then
        delete from public.user_interests where profile_id = me;
        insert into public.user_interests (profile_id, category_slug)
        select me, slug
        from jsonb_array_elements_text(p_interests) as t(slug)
        on conflict do nothing;
    end if;

    return true;
end;
$function$;

-- Yeni parametr əlavə olunduğu üçün imza DƏYİŞDİ — 0007-dəki grantlar
-- düşdü, yenidən verilir:
revoke execute on function public.fn_save_profile(
  text, text, date, text, text, integer, text, text, text, text,
  jsonb, jsonb, jsonb, jsonb, text, text, boolean, boolean, jsonb, text
) from public, anon;
grant execute on function public.fn_save_profile(
  text, text, date, text, text, integer, text, text, text, text,
  jsonb, jsonb, jsonb, jsonb, text, text, boolean, boolean, jsonb, text
) to authenticated;
