-- ══════════════════════════════════════════════════════════════════════
-- 0038_v2_presence.sql — V0.104.2: ONLAYN-PRESENCE
--
-- Məqsəd: xəritədə real „Yalnız onlayn“ filtri (V2 master-spec Addım 8-in
-- açıq qalan hissəsi — 0.104.1-da backenddə presence olmadığından
-- „Yalnız dostlarım“ ilə əvəz edilmişdi).
--
-- Dizayn:
--   1) profiles.last_seen_at (timestamptz) — app hər aktivlik
--      dövründə touch_presence ilə yeniləyir (fire-and-forget);
--      fn_update_location da üstəlik bump edir.
--   2) profile_cards görünüşünə last_seen_min (INT) — dəqiqə
--      qrAnuliyası; OFF-görünürlükdə NULL (məxfilik: gizli istifadəçinin
--      onlaynlığı görünmür; dəqiq timestamp YOX — yalnız dəqiqə fərqi).
--   3) Onlayn tərifi (klient): last_seen_min <= 15.
-- ══════════════════════════════════════════════════════════════════════

-- ── 1) sütun ──
alter table public.profiles
    add column if not exists last_seen_at timestamptz;

-- ── 2) touch_presence — aktivlik „nəfəsi“ ──
create or replace function public.touch_presence() returns boolean
    language plpgsql security definer
    set search_path = 'public', 'api', 'extensions'
    as $$
declare me uuid := auth.uid();
begin
    if me is null then raise exception 'NOT_AUTHENTICATED'; end if;
    update public.profiles
       set last_seen_at = now()
     where id = me;
    return true;
end;
$$;
revoke all on function public.touch_presence() from public, anon;
grant execute on function public.touch_presence() to service_role, authenticated;

-- QEYD: tarixi fn_update_location (0004) YENİDƏN TƏRİF OLUNMUR — D-200
-- (yeni fayllarda fn_ prefiksi qadağadır; müqavilə sabit qalır). Presence
-- yalnız touch_presence ilə yazılır; app aktivlik dövrlərində onu çağırır.

-- ── 3) profile_cards görünüşü: last_seen_min ──
--      (0007-nin bərabər portu + yeni sütun; OFF/gizli → NULL)
drop view if exists public.profile_cards;
create or replace view public.profile_cards with (security_invoker='true') as
 select id,
    coalesce(username, '') as username,
    first_name,
    last_name,
    city,
    status,
    university,
    work_field,
    languages,
    goals,
    personality,
    availability,
    group_size,
    budget,
    photo_count,
    map_visibility,
    show_distance,
    xp,
    role,
    onboarded,
    created_at,
    cover_image_key,
    case
        when ((map_visibility = 'OFF'::text) or (last_location is null)) then null::numeric
        else round(extensions.st_y((last_location)::extensions.geometry)::numeric, 2)
    end as map_lat,
    case
        when ((map_visibility = 'OFF'::text) or (last_location is null)) then null::numeric
        else round(extensions.st_x((last_location)::extensions.geometry)::numeric, 2)
    end as map_lng,
    -- V0.104.2: onlaynlıq — dəqiqə qranulyası (dəqiq timestamp YOX; OFF → NULL)
    case
        when ((map_visibility = 'OFF'::text) or (last_seen_at is null)) then null::int
        else (extract(epoch from (now() - last_seen_at))::int / 60)
    end as last_seen_min
   from public.profiles p;
grant select on public.profile_cards to authenticated;
