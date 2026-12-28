-- ══════════════════════════════════════════════════════════════════════
-- 0056_contract_alignment.sql — APK↔SERVER KONTRAKT BƏRPASI (Loop 85)
--
-- SAHİB DİREKTİVİ: „proqramda olan bütün server xətalarını düzəlt; həm
-- server həm də apk eyni sahədə axtarışı dəstəkləsin və hər şey üçün
-- ayarlar doğru olsun“.
--
-- KÖK SƏBƏB (canlı DB-də sübutla — loop85_live_probe.py):
--   Canlı events.id = UUID (başqa xəttin dumpından), RPC gövdələri isə
--   repo xəttinin TEXT-id fərziyyəsi ilə yazılıb → `uuid = text` (42883):
--     join_event, save_event, check_in_event, add_review,
--     set_event_image, finish_activity, chat_open(EVENT),
--     chat_ensure_conversation(EVENT) — hamısı APP-də ÖLÜ.
--   create_event: üç köhnə overload (20/22/23-p) — APK 22 açar göndərir
--   (p_tags YOXDUR) → PGRST202; üstəlik 'evt'||hex TEXT-ini UUID id
--   sütununa yazır → runtime da çökərdi (events cədvəli 0 sətir!).
--   recommend_events: RETURNS TABLE(event_id text) vs events.id uuid →
--   42804. guide_bot_ensure: bot profili yoxdur → BOT_NOT_FOUND.
--
-- DÜZƏLİŞ MODELİ: parametr ADLARI dəyişməz (PostgREST overload
-- həlli açar dəsti ilə işləyir — APK çağırışları davam edə bilsin);
-- yalnız gövdələrdə events.id müqayisələrinə ::uuid kastı,
-- create_event üçün APK-nın dəqiq 22-parametrli imzası + UUID id.
--
-- İDEMPOTENTDİR — təkrar tətbiq xətasız keçir.
-- ══════════════════════════════════════════════════════════════════════

-- ── 1) create_event: köhnə 3 overload LƏĞV + APK 22-param imzası ──
-- (MapEvent.kt CreateEventIntent açar dəsti dəqiq: p_tags YOXDUR;
--  id artıq UUID — gen_random_uuid(); 'evt'||hex qalıqları silindi)
-- Loop 85: events_host_id_fkey → köhnə public.users cədvəlinə işarə edir
-- (app autentifikasiyası auth.users-dadır; signup public.users doldurmur → hər
-- create_event FK pozuntusu ilə çökürdü). Ölü cədvərə FK — ləğv.
alter table public.events drop constraint if exists events_host_id_fkey;
drop function if exists public.create_event(text, text, text, text, date, text, integer, text, integer, text, text, text, text, boolean, text, jsonb, double precision, double precision, text, text);
drop function if exists public.create_event(text, text, text, text, date, text, integer, text, integer, text, text, text, text, boolean, text, jsonb, double precision, double precision, text, text, jsonb, text);
drop function if exists public.create_event(text, text, text, text, date, text, integer, text, integer, text, text, text, text, boolean, text, jsonb, double precision, double precision, text, text, jsonb, text, integer);

create or replace function public.create_event(
    p_title text, p_category text, p_city text, p_location text,
    p_event_date date, p_event_time text, p_capacity integer,
    p_description text, p_price_azn integer, p_age_limit text,
    p_language text, p_level text, p_format text, p_approval boolean,
    p_recurring text, p_lat double precision, p_lng double precision,
    p_venue_id text, p_image text, p_media_urls jsonb,
    p_video_url text, p_duration_minutes integer)
returns text
language plpgsql
security definer
set search_path to 'public', 'api', 'extensions'
as $function$
declare
    me uuid := auth.uid();
    new_id uuid;
    v_media jsonb;
begin
    if me is null then raise exception 'NOT_AUTHENTICATED'; end if;
    if p_capacity < 2 or p_capacity > 100 then
        raise exception 'INVALID_INPUT: capacity 2-100';
    end if;
    -- V2: media karusel — maksimum 6 etibarlı https URL (uyğunsuz daxiləm
    -- səssizcə süzülür; hamısı uyğunsuzsa boş massiv).
    if jsonb_typeof(p_media_urls) = 'array' then
        select coalesce(jsonb_agg(url), '[]'::jsonb) into v_media
          from (
            select distinct url
              from jsonb_array_elements_text(p_media_urls) as t(url)
             where url ~ '^https?://'
             limit 6
          ) s;
    else
        v_media := '[]'::jsonb;
    end if;
    new_id := gen_random_uuid();
    -- Loop 85: canlı xəttin NOT NULL sütunları — starts_at (tarix+saat),
    -- latitude/longitude (coalesce 0: koordinatsız tədbir), host_id (auth.users
    -- FK — auth.uid() həm users.id, həm profiles.id-dir).
    insert into events (
        id, title, category, city, location, location_geo,
        epoch_day, event_time, event_date, capacity, description,
        price_azn, age_limit, language, level, format, approval, recurring,
        image, host_profile_id, venue_id, media_urls, video_url, duration_minutes,
        starts_at, latitude, longitude, host_id
    ) values (
        new_id, p_title, p_category, p_city, p_location,
        case when p_lat is not null and p_lng is not null
            then st_setsrid(st_makepoint(p_lng, p_lat), 4326)::geography end,
        (extract(epoch from p_event_date) / 86400)::integer,
        p_event_time, p_event_date, p_capacity, p_description,
        p_price_azn, coalesce(p_age_limit, 'Hamı üçün'), coalesce(p_language, 'Azərbaycan dili'),
        coalesce(p_level, 'Hamı üçün'), p_format, p_approval, p_recurring,
        p_image, me, p_venue_id, v_media,
        case when coalesce(p_video_url, '') ~ '^https?://' then p_video_url else null end,
        case when p_duration_minutes between 15 and 1440 then p_duration_minutes else null end,
        (p_event_date::timestamp + coalesce(p_event_time, '18:00')::time) at time zone 'Asia/Baku',
        coalesce(p_lat, 0.0), coalesce(p_lng, 0.0), me
    );
    return new_id::text;
end;
$function$;

-- ── 2) join_event: events.id müqayisəsinə ::uuid kastı ──
create or replace function public.join_event(p_event_id text)
returns table(ok boolean, error text, awarded_xp boolean)
language plpgsql
security definer
set search_path to 'public', 'api', 'extensions'
as $function$
declare
  me uuid := auth.uid(); e record; joined_count int;
begin
  if me is null then raise exception 'NOT_AUTHENTICATED'; end if;
  -- Loop 18: FOR UPDATE — eyni tədbirə paralel qoşulmalar seriyalaşır;
  -- aşağıdakı say→yoxla→insert artıq atomikdir (overbook mümkün deyil)
  select * into e from public.events where id = p_event_id::uuid for update;
  if e.id is null then
    return query select false, 'OFFER_NOT_FOUND'::text, false; return;
  end if;
  if e.epoch_day < (extract(epoch from current_date) / 86400)::bigint then
    return query select false, 'PAST'::text, false; return;
  end if;
  if exists (select 1 from public.event_participants
             where event_id = p_event_id and profile_id = me
               and status in ('JOINED','PENDING')) then
    return query select false, 'ALREADY_JOINED'::text, false; return;
  end if;
  select count(*) into joined_count from public.event_participants
    where event_id = p_event_id and status = 'JOINED';
  if joined_count >= e.capacity then
    return query select false, 'FULL'::text, false; return;
  end if;
  -- D-169: LEFT qalığı varsa sil (PK toqquşmasın)
  delete from public.event_participants
   where event_id = p_event_id and profile_id = me and status = 'LEFT';
  if e.approval then
    insert into public.event_participants (event_id, profile_id, status)
    values (p_event_id, me, 'PENDING');
    insert into public.notifications (profile_id, notif_type, title, body)
    values (e.host_profile_id, 'EVENT_JOIN', 'Tədbirə qoşulma sorğusu',
            e.title || ' — sorğu gözləyir');
    return query select true, 'OK'::text, false; return;
  end if;
  insert into public.event_participants (event_id, profile_id, status)
  values (p_event_id, me, 'JOINED');
  return query select true, 'OK'::text,
    public.award_xp(me, 'join-' || p_event_id, 10, 'Tədbirə qoşuldu');
end;
$function$;

-- ── 3) save_event: ::uuid kastı ──
create or replace function public.save_event(p_event_id text)
returns boolean
language plpgsql
security definer
set search_path to 'public', 'api', 'extensions'
as $function$
declare
  me uuid := auth.uid();
begin
  if me is null then raise exception 'NOT_AUTHENTICATED'; end if;
  if not exists (select 1 from public.events where id = p_event_id::uuid) then
    raise exception 'EVENT_NOT_FOUND';
  end if;
  delete from public.saved_events
   where profile_id = me and event_id = p_event_id;
  if found then return false; end if;
  insert into public.saved_events (profile_id, event_id) values (me, p_event_id);
  return true;
end;
$function$;

-- ── 4) check_in_event: events axtarışına ::uuid ──
create or replace function public.check_in_event(p_event_id text, p_lat double precision, p_lng double precision)
returns table(ok boolean, error text, distance_m numeric, hosting_awarded boolean, invite_awarded boolean)
language plpgsql
security definer
set search_path to 'public', 'api', 'extensions'
as $function$
declare
  me uuid := auth.uid();
  e record; my_geo geography; dist numeric := null;
  participants int; hosting_v boolean := false; invite_v boolean := false;
  inv record;
begin
  if me is null then raise exception 'NOT_AUTHENTICATED'; end if;
  select * into e from public.events where id = p_event_id::uuid;
  if e.id is null then
    return query select false, 'OFFER_NOT_FOUND'::text, null::numeric, false, false; return;
  end if;
  if not exists (select 1 from public.event_participants
                 where event_id = p_event_id and profile_id = me
                   and status = 'JOINED' and checked_in_at is null) then
    return query select false, 'ALREADY_JOINED'::text, null::numeric, false, false; return;
  end if;
  if e.location_geo is null then
    return query select false, 'NO_LOCATION'::text, null::numeric, false, false; return;
  end if;
  select last_location into my_geo from public.profiles where id = me;
  if my_geo is null and (p_lat is null or p_lng is null) then
    return query select false, 'NO_LOCATION'::text, null::numeric, false, false; return;
  end if;
  my_geo := coalesce(my_geo, st_setsrid(st_makepoint(p_lng, p_lat), 4326)::geography);

  -- B1: 200 m yaxınlıq (CHECK_IN_MAX_DISTANCE_M — artıq ölü sabit deyil)
  dist := st_distance(my_geo, e.location_geo);
  if not st_dwithin(my_geo, e.location_geo, 200) then
    return query select false, 'TOO_FAR'::text, dist, false, false; return;
  end if;

  update public.event_participants
    set checked_in_at = now(), checkin_xp_awarded = true
    where event_id = p_event_id and profile_id = me;
  perform public.award_xp(me, 'checkin-' || p_event_id, 40, 'Check-in');

  -- ROL F: öz tədbirimdə ≥3 iştirakçı → hosting XP
  select count(*) into participants from public.event_participants
    where event_id = p_event_id and status = 'JOINED';
  if e.host_profile_id = me and participants >= 3 then
    hosting_v := public.award_xp(me, 'hosting-' || p_event_id, 60, 'Təşkilatçı');
  end if;

  -- B3 düzəlişi: dəvət XP-i İLK CHECK-IN-dən sonra (köhnə: düyməyə basanda)
  select * into inv from public.invites
    where invitee_id = me and first_checkin_at is null limit 1;
  if inv.code is not null then
    update public.invites set first_checkin_at = now()
      where code = inv.code and first_checkin_at is null;
    invite_v := public.award_xp(
      inv.inviter_id, 'invite-' || inv.code, 100, 'Dəvətli ilk check-in etdi');
    if invite_v then
      update public.invites set xp_awarded = true where code = inv.code;
      insert into public.notifications (profile_id, notif_type, title, body)
      values (inv.inviter_id, 'LEVEL_UP', '+100 XP qazandın',
              'Dəvətli qeydiyyatı bitirib ilk tədbirə gəldi.');
    end if;
  end if;

  return query select true, 'OK'::text, dist, hosting_v, invite_v;
end;
$function$;

-- ── 5) add_review: ::uuid kastı ──
create or replace function public.add_review(p_event_id text, p_rating integer, p_body text)
returns table(ok boolean, error text, review_id text)
language plpgsql
security definer
set search_path to 'public', 'api', 'extensions'
as $function$
declare me uuid := auth.uid(); r_id text;
begin
  if me is null then raise exception 'NOT_AUTHENTICATED'; end if;
  if p_rating not between 1 and 5 then raise exception 'INVALID_INPUT'; end if;
  if not exists (select 1 from public.events where id = p_event_id::uuid) then
    return query select false, 'OFFER_NOT_FOUND'::text, null; return; -- N3: naməlum eventId rədd
  end if;
  if not exists (select 1 from public.event_participants
                 where event_id = p_event_id and profile_id = me
                   and status = 'JOINED' and checked_in_at is not null) then
    return query select false, 'NOT_PARTICIPANT'::text, null; return;
  end if;
  r_id := public.ulid();
  insert into public.reviews (id, event_id, author_id, rating, body)
  values (r_id, p_event_id, me, p_rating, p_body);
  return query select true, 'OK'::text, r_id;   -- XP yalnız moderasiyadan sonra
end;
$function$;

-- ── 6) set_event_image: ::uid kastı (select + update) ──
create or replace function public.set_event_image(p_event_id text, p_image_url text)
returns boolean
language plpgsql
security definer
set search_path to 'public', 'api', 'extensions'
as $function$
declare
  me uuid := auth.uid();
  ev public.events;
begin
  if me is null then return false; end if;
  if coalesce(p_image_url, '') !~ '^https?://' then return false; end if;

  select * into ev from public.events where id = p_event_id::uuid;
  if ev.id is null then return false; end if;
  if ev.host_profile_id <> me and not public.is_staff() then
    raise exception 'FORBIDDEN';
  end if;

  update public.events set image_url = p_image_url, updated_at = now()
    where id = p_event_id::uuid;
  return true;
end
$function$;

-- ── 7) finish_activity: ::uuid kastı ──
create or replace function public.finish_activity(p_event_id text, p_tagged_ids uuid[])
returns table(ok boolean, organizer_xp integer, tagged_xp integer)
language plpgsql
security definer
set search_path to 'public', 'api', 'extensions'
as $function$
declare
  me uuid := auth.uid(); e record; acct record;
  granted boolean := false;
begin
  if me is null then raise exception 'NOT_AUTHENTICATED'; end if;
  select * into e from public.events where id = p_event_id::uuid;
  if e.id is null or e.host_profile_id <> me then
    return query select false, 0, 0; return;          -- yalnız ÖZ tədbiri
  end if;
  if e.venue_id is null then
    return query select false, 0, 0; return;          -- obyekt bağlı deyil
  end if;
  -- tədbir keçməlidir (A6 epoch_day; AZ karqünlüyü üçün -1 günlük tolerans)
  if e.epoch_day >= (extract(epoch from current_date) / 86400)::bigint - 1 then
    return query select false, 0, 0; return;
  end if;

  -- idempotent grant: açar = grant-<event_id>
  -- Loop 18: on conflict do nothing — ikinci çağırış 500 YOX, ok=false
  -- (əvvəl unique_violation istisnası klientə 500 gedirdi)
  insert into public.venue_xp_accounts (profile_id, venue_id, balance)
    values (me, e.venue_id, 0)
    on conflict (profile_id, venue_id) do nothing;
  select * into acct from public.venue_xp_accounts
    where profile_id = me and venue_id = e.venue_id;
  insert into public.venue_xp_ledger
    (account_id, is_grant, amount, balance_after, note, idempotency_key)
  values (acct.id, true, 50, acct.balance + 50, 'Təşkilatçı bitirdi',
          'grant-' || p_event_id)
  on conflict (idempotency_key) do nothing;
  if found then
    update public.venue_xp_accounts set balance = balance + 50
      where profile_id = me and venue_id = e.venue_id;
    granted := true;
  else
    return query select false, 0, 0; return;   -- artıq bitirilib (idempotent)
  end if;

  -- taq edilmiş iştirakçılara +25 (L.3 pariteti; onların hesabına)
  if p_tagged_ids is not null and array_length(p_tagged_ids, 1) > 0 then
    foreach me in array p_tagged_ids loop
      continue when me = e.host_profile_id;
      insert into public.venue_xp_accounts (profile_id, venue_id, balance)
        values (me, e.venue_id, 0)
        on conflict (profile_id, venue_id) do nothing;
      select * into acct from public.venue_xp_accounts
        where profile_id = me and venue_id = e.venue_id;
      -- Loop 18: eyni idempotensiya qoruması hər taq üçün
      insert into public.venue_xp_ledger
        (account_id, is_grant, amount, balance_after, note, idempotency_key)
      values (acct.id, true, 25, acct.balance + 25, 'Tədbirdə iştirak etdi',
              'tagged-' || p_event_id || '-' || me::text)
      on conflict (idempotency_key) do nothing;
      if found then
        update public.venue_xp_accounts set balance = balance + 25
          where profile_id = me and venue_id = e.venue_id;
      end if;
    end loop;
  end if;

  return query select granted, 50,
    coalesce(array_length(p_tagged_ids, 1), 0) * 25;
end;
$function$;

-- ── 8) recommend_events: RETURN tipli uuid (events.id uuid) ──
-- (RETURNS TABLE tipi dəyişir → CREATE OR REPLACE imkansız: əvvəlcə DROP)
drop function if exists public.recommend_events();
create or replace function public.recommend_events()
returns table(event_id uuid, score integer)
language plpgsql
stable security definer
set search_path to 'public', 'api', 'extensions'
as $function$
declare
  me uuid := auth.uid();
begin
  if me is null then raise exception 'NOT_AUTHENTICATED'; end if;

  return query
  with my_groups as (
    select distinct c.group_title
    from public.user_interests ui
    join public.categories c on c.slug = ui.category_slug
    where ui.profile_id = me
  ),
  scored as (
    select e.id as eid,
           (case when exists (
              select 1 from public.categories c2
              where c2.title = e.category
                and c2.group_title in (select group_title from my_groups)
            ) then 2 else 0 end
            + case when (select count(*) from public.event_participants ep
                         where ep.event_id = e.id::text and ep.status = 'JOINED')
                   < e.capacity then 1 else 0 end) as sc
    from public.events e
    where e.epoch_day >= (extract(epoch from current_date)/86400)::bigint
  )
  select eid, sc
  from scored
  where sc > 0
  order by sc desc, eid
  limit 3;
end;
$function$;

-- ── 9) chat_open: EVENT qolunda 3 events.id müqayisəsinə ::uuid ──
create or replace function public.chat_open(p_kind text, p_event_id text, p_group_id text, p_recipient_id uuid)
returns jsonb
language plpgsql
security definer
set search_path to 'public', 'api', 'extensions'
as $function$
declare
  me uuid := auth.uid();
  v_conv uuid;
  v_title text;
  v_other text := '';
begin
  if me is null then
    return jsonb_build_object('ok', false, 'error', 'Giriş tələb olunur');
  end if;

  if p_kind = 'PERSONAL' or p_kind = 'DM' then
    if p_recipient_id is null or p_recipient_id = me then
      return jsonb_build_object('ok', false, 'error', 'Alıcı yanlışdır');
    end if;
    if not exists (select 1 from public.profiles where id = p_recipient_id) then
      return jsonb_build_object('ok', false, 'error', 'İstifadəçi tapılmadı');
    end if;
    if exists (
      select 1 from public.blocks b
      where (b.blocker_id = me and b.blocked_id = p_recipient_id)
         or (b.blocker_id = p_recipient_id and b.blocked_id = me)
    ) then
      return jsonb_build_object('ok', false, 'error', 'Bu söhbət bağlanıb');
    end if;
    v_conv := public.chat_ensure_conversation('DM', null, null, p_recipient_id);
    select coalesce(nullif(trim(concat_ws(' ', p.first_name, p.last_name)), ''), 'İstifadəçi')
      into v_title from public.profiles p where p.id = p_recipient_id;
    v_other := p_recipient_id::text;

  elsif p_kind = 'EVENT' then
    if not exists (select 1 from public.events where id = p_event_id::uuid) then
      return jsonb_build_object('ok', false, 'error', 'Tədbir tapılmadı');
    end if;
    if not exists (
      select 1 from public.event_participants ep
      where ep.event_id = p_event_id and ep.profile_id = me and ep.status = 'JOINED'
    ) and not exists (
      select 1 from public.events e where e.id = p_event_id::uuid and e.host_profile_id = me
    ) then
      return jsonb_build_object('ok', false, 'error', 'Bu tədbirin iştirakçısı deyilsən');
    end if;
    v_conv := public.chat_ensure_conversation('EVENT', p_event_id, null, null);
    select coalesce(e.title, 'Tədbir söhbəti') into v_title
      from public.events e where e.id = p_event_id::uuid;

  elsif p_kind = 'GROUP' then
    if not exists (select 1 from public.groups where id = p_group_id) then
      return jsonb_build_object('ok', false, 'error', 'Qrup tapılmadı');
    end if;
    if not exists (
      select 1 from public.group_members gm
      where gm.group_id = p_group_id and gm.profile_id = me
    ) then
      return jsonb_build_object('ok', false, 'error', 'Bu qrupun üzvü deyilsən');
    end if;
    v_conv := public.chat_ensure_conversation('GROUP', null, p_group_id, null);
    select coalesce(g.name, 'Qrup söhbəti') into v_title
      from public.groups g where g.id = p_group_id;

  else
    return jsonb_build_object('ok', false, 'error', 'Söhbət növü yanlışdır');
  end if;

  return jsonb_build_object(
    'ok', true,
    'error', '',
    'conversation_id', coalesce(v_conv::text, ''),
    'title', coalesce(v_title, 'Söhbət'),
    'other_id', v_other
  );
end;
$function$;

-- ── 10) chat_ensure_conversation: EVENT qolunda events axtarışına ::uuid ──
create or replace function public.chat_ensure_conversation(p_kind text, p_event_id text, p_group_id text, p_recipient_id uuid)
returns uuid
language plpgsql
security definer
set search_path to 'public', 'api', 'extensions'
as $function$
declare
  me uuid := auth.uid();
  v_conv uuid;
  v_key text;
  v_host uuid;
  v_kind text;
begin
  if me is null then raise exception 'NOT_AUTHENTICATED'; end if;

  -- ✘→✓ V4 KÖK DÜZƏLİŞİ: 'PERSONAL' ≡ 'DM' — klient hər ikisini göndərir;
  -- 0015-in chat_send-i buraya 'PERSONAL' ötürüb INVALID_KIND ilə çökürdü.
  v_kind := case p_kind when 'PERSONAL' then 'DM' else p_kind end;

  if v_kind = 'DM' then
    if p_recipient_id is null or p_recipient_id = me then
      raise exception 'INVALID_RECIPIENT';
    end if;
    v_key := least(me, p_recipient_id)::text || '|' || greatest(me, p_recipient_id)::text;
    -- reys-təhlükəsiz yaradış: paralel açılışda ikinci insert unique
    -- pozuntusundan ÇÖKMÜRDÜ; indi conflict səssiz udulub mövcud götürülür
    insert into public.conversations (kind, dm_key)
      values ('DM', v_key)
      on conflict (dm_key) do nothing
      returning id into v_conv;
    if v_conv is null then
      select id into v_conv from public.conversations
        where kind = 'DM' and dm_key = v_key;
    end if;
    insert into public.conversation_participants (conversation_id, profile_id)
      values (v_conv, me), (v_conv, p_recipient_id)
      on conflict do nothing;

  elsif v_kind = 'EVENT' then
    select id into v_conv from public.conversations
      where kind = 'EVENT' and event_id = p_event_id;
    if v_conv is null then
      select host_profile_id into v_host from public.events where id = p_event_id::uuid;
      insert into public.conversations (kind, event_id)
        values ('EVENT', p_event_id) returning id into v_conv;
      if v_host is not null then
        insert into public.conversation_participants (conversation_id, profile_id)
          values (v_conv, v_host) on conflict do nothing;
      end if;
      insert into public.conversation_participants (conversation_id, profile_id)
        select v_conv, ep.profile_id from public.event_participants ep
        where ep.event_id = p_event_id
        on conflict do nothing;
    end if;
    insert into public.conversation_participants (conversation_id, profile_id)
      values (v_conv, me) on conflict do nothing;

  elsif v_kind = 'GROUP' then
    select id into v_conv from public.conversations
      where kind = 'GROUP' and group_id = p_group_id;
    if v_conv is null then
      insert into public.conversations (kind, group_id)
        values ('GROUP', p_group_id) returning id into v_conv;
      insert into public.conversation_participants (conversation_id, profile_id)
        select v_conv, gm.profile_id from public.group_members gm
        where gm.group_id = p_group_id
        on conflict do nothing;
    end if;
    insert into public.conversation_participants (conversation_id, profile_id)
      values (v_conv, me) on conflict do nothing;

  else
    raise exception 'INVALID_KIND';
  end if;

  return v_conv;
end;
$function$;

-- ── 11) Bələdçi bot profili (guide_bot_ensure BOT_NOT_FOUND kökü) ──
-- profiles.id FK → auth.users (0048_demo_accounts modeli: əvvəlcə auth.users
-- insert — 0008 triggeri profili avtomatik yaradır), sonra profili doldur.
insert into auth.users (id, instance_id, aud, role, email, encrypted_password,
    email_confirmed_at, last_sign_in_at, raw_app_meta_data, raw_user_meta_data,
    created_at, updated_at, confirmation_token, recovery_token,
    email_change, email_change_token_new)
values ('00000000-1111-4000-8000-000000000001',
    '00000000-0000-0000-0000-000000000000', 'authenticated', 'authenticated',
    'guide@qoshul.com', '$2b$10$SVF5i8cLEBxkauDlAlXo3efbBJdo5LBkHMa59PB2lc.OUXHr8NN6C',
    now(), now(), '{"provider":"email","providers":["email"]}',
    '{"first_name":"Qoshul","last_name":"Bələdçi"}',
    now(), now(), '', '', '', '')
on conflict (id) do nothing;
update public.profiles
   set username = 'qoshul.guide', first_name = 'Qoshul', last_name = 'Bələdçi',
       city = 'Bakı', onboarded = true, map_visibility = 'EVERYONE'
 where id = '00000000-1111-4000-8000-000000000001';

-- ── 12) grant + ledger ──
revoke all on function public.create_event(text, text, text, text, date, text, integer, text, integer, text, text, text, text, boolean, text, double precision, double precision, text, text, jsonb, text, integer) from public;
grant execute on function public.create_event(text, text, text, text, date, text, integer, text, integer, text, text, text, text, boolean, text, double precision, double precision, text, text, jsonb, text, integer) to anon, authenticated, service_role;
revoke all on function public.recommend_events() from public;
grant execute on function public.recommend_events() to anon, authenticated, service_role;

insert into _qoshul_migrations (filename, applied_at)
select '0056_contract_alignment.sql', now()
where not exists (select 1 from _qoshul_migrations where filename = '0056_contract_alignment.sql');
