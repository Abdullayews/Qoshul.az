-- ═══════════════════════════════════════════════════════════════════
-- 0106_functions_people.sql — kəşf / swipe / match / dostluq / blok.
-- ═══════════════════════════════════════════════════════════════════

create or replace function public.record_swipe(p_target_id uuid, p_interested boolean)
returns table (matched boolean, awarded_xp boolean)
language plpgsql security definer set search_path to public, extensions as $$
declare
  me uuid := auth.uid();
  v_awarded boolean := false;
  v_day date := public.az_today();
begin
  if me is null then raise exception 'NOT_AUTHENTICATED'; end if;
  if p_target_id is null or p_target_id = me then raise exception 'BAD_INPUT'; end if;
  if exists (select 1 from public.blocks
             where (blocker_id = me and blocked_id = p_target_id)
                or (blocker_id = p_target_id and blocked_id = me)) then
    raise exception 'BLOCKED';
  end if;

  insert into public.swipes (swiper_id, target_id, action, day)
  values (me, p_target_id, case when p_interested then 'LIKE' else 'PASS' end, v_day)
  on conflict (swiper_id, target_id, day) do nothing;

  if not p_interested then
    return query select false, false;
    return;
  end if;

  -- qarşılıqlı LIKE → match (hər cüt üçün bir dəfə)
  if exists (select 1 from public.swipes
             where swiper_id = p_target_id and target_id = me
               and action = 'LIKE') then
    insert into public.matches (a_id, b_id)
    values (least(me, p_target_id), greatest(me, p_target_id))
    on conflict (a_id, b_id) do nothing;

    perform public.push_notification(p_target_id, 'MATCH', 'Yeni match!',
      'Sən də bəyəndin — söhbəti başla!');
    perform public.push_notification(me, 'MATCH', 'Yeni match!',
      'Qarşılıqlı maraq var — söhbəti başla!');

    -- match XP: gündə maksimum 3 (idempotent açar = cüt)
    if (select count(*) from public.xp_events
        where profile_id = me and key like 'match_%' and at >= v_day) < 3 then
      v_awarded := public.award_xp(me, 'match_' || p_target_id, 3, 'Yeni match');
    end if;
    return query select true, v_awarded;
  else
    return query select false, false;
  end if;
end;
$$;

create or replace function public.read_swipes()
returns table (person_id uuid, interested boolean)
language sql stable security definer set search_path to public, extensions as $$
  select distinct on (s.target_id) s.target_id, s.action = 'LIKE'
  from public.swipes s
  where s.swiper_id = auth.uid()
    and (s.action = 'LIKE' or s.day >= current_date - 30)
  order by s.target_id, s.day desc, s.created_at desc
$$;

create or replace function public.read_pass_history() returns jsonb
language sql stable security definer set search_path to public, extensions as $$
  select coalesce(jsonb_agg(jsonb_build_object(
    'person_id', x.target_id,
    'name', x.name,
    'city', x.city,
    'photo_url', x.photo_url,
    'passed_at', to_char(x.created_at, 'YYYY-MM-DD"T"HH24:MI:SS')
  ) order by x.created_at desc), '[]'::jsonb)
  from (
    select distinct on (s.target_id) s.target_id, s.created_at,
           coalesce(nullif(p.username, ''),
                    trim(coalesce(p.first_name, '') || ' ' || coalesce(p.last_name, '')),
                    'İstifadəçi') as name,
           p.city, public.first_photo_url(p.photo_urls) as photo_url
    from public.swipes s
    join public.profiles p on p.id = s.target_id
    where s.swiper_id = auth.uid() and s.action = 'PASS'
    order by s.target_id, s.created_at desc
    limit 100
  ) x
$$;

-- ─────────────────────── people_for_you ───────────────────────
-- Skor: ortaq maraq ×20 (maks 40), şəhər 20, foto 12, dolu profil 8,
-- məsafə <5 km → 12 / <20 km → 6, baza 12; nəticə 5–99.

create or replace function public.people_for_you(p_limit int) returns jsonb
language plpgsql stable security definer set search_path to public, extensions as $$
declare
  me uuid := auth.uid();
begin
  if me is null then raise exception 'NOT_AUTHENTICATED'; end if;
  return coalesce((
    select jsonb_agg(jsonb_build_object(
      'id', x.id,
      'username', coalesce(x.username, ''),
      'first_name', coalesce(x.first_name, ''),
      'last_name', coalesce(x.last_name, ''),
      'age', x.age,
      'city', coalesce(x.city, ''),
      'status', coalesce(x.status, ''),
      'bio', coalesce(x.bio, ''),
      'photo_url', x.photo_url,
      'interests', x.interests,
      'common_interests', x.common_interests,
      'distance_m', x.distance_m,
      'match_percent', x.score
    ) order by x.score desc)
    from (
      select c.id, c.username, c.first_name, c.last_name, c.city, c.status, c.bio,
             case when c.birth_date is null then null
                  else extract(year from age(public.az_today(), c.birth_date))::int end as age,
             public.first_photo_url(c.photo_urls) as photo_url,
             ints.interests,
             (select coalesce(jsonb_agg(i.slug), '[]'::jsonb)
              from jsonb_array_elements_text(ints.interests) i(slug)
              where i.slug in (select category_slug from public.user_interests
                               where profile_id = me)) as common_interests,
             case when c.last_location is null or my_loc.last_location is null then null
                  else extensions.st_distance(c.last_location, my_loc.last_location)::int end as distance_m,
             least(greatest(
               12
               + least((select count(*) from public.user_interests mine
                        join public.user_interests theirs
                          on theirs.category_slug = mine.category_slug
                        where mine.profile_id = me and theirs.profile_id = c.id) * 20, 40)
               + case when c.city = my_loc.city then 20 else 0 end
               + case when jsonb_array_length(c.photo_urls) > 0 then 12 else 0 end
               + case when c.profile_completed then 8 else 0 end
               + case when c.last_location is not null and my_loc.last_location is not null then
                   case when extensions.st_distance(c.last_location, my_loc.last_location) < 5000 then 12
                        when extensions.st_distance(c.last_location, my_loc.last_location) < 20000 then 6
                        else 0 end
                 else 0 end
             , 5), 99) as score
      from public.profiles c
      cross join (select city, last_location from public.profiles where id = me) my_loc
      left join lateral (
        select coalesce(jsonb_agg(ui.category_slug), '[]'::jsonb) as interests
        from public.user_interests ui where ui.profile_id = c.id
      ) ints on true
      where c.id <> me
        and c.onboarded
        and c.restricted_until is null
        and c.map_visibility <> 'OFF'
        and not exists (select 1 from public.blocks b
                        where (b.blocker_id = me and b.blocked_id = c.id)
                           or (b.blocker_id = c.id and b.blocked_id = me))
        and not exists (select 1 from public.friendships f
                        where (f.requester_id = me and f.addressee_id = c.id)
                           or (f.requester_id = c.id and f.addressee_id = me))
        and not exists (select 1 from public.swipes s
                        where s.swiper_id = me and s.target_id = c.id
                          and (s.action = 'LIKE' or s.day >= current_date - 30))
        and ints.interests <> '[]'::jsonb
      order by score desc
      limit least(greatest(coalesce(p_limit, 20), 1), 50)
    ) x
  ), '[]'::jsonb);
end;
$$;

-- ─────────────────── Axtarış (istifadəçi / qrup) ──────────────────

create or replace function public.search_users(p_query text)
returns table (person_id uuid, username text, display_name text, city text)
language sql stable security definer set search_path to public, extensions as $$
  select p.id as person_id,
         coalesce(p.username, '') as username,
         coalesce(nullif(trim(coalesce(p.first_name, '') || ' ' || coalesce(p.last_name, '')), ''),
                  'İstifadəçi') as display_name,
         coalesce(p.city, '') as city
  from public.profiles p
  where p.onboarded
    and p.restricted_until is null
    and p.id <> auth.uid()
    and not exists (select 1 from public.blocks b
                    where (b.blocker_id = auth.uid() and b.blocked_id = p.id)
                       or (b.blocker_id = p.id and b.blocked_id = auth.uid()))
    and (p.username ilike '%' || coalesce(p_query, '') || '%'
         or p.first_name ilike '%' || coalesce(p_query, '') || '%'
         or p.last_name ilike '%' || coalesce(p_query, '') || '%')
  order by p.username nulls last
  limit 15
$$;

create or replace function public.search_groups(p_query text)
returns table (group_id text, username text, name text, member_count int, is_member boolean)
language sql stable security definer set search_path to public, extensions as $$
  select g.id as group_id, g.username, g.name, g.member_count,
         exists (select 1 from public.group_members gm
                 where gm.group_id = g.id and gm.profile_id = auth.uid()) as is_member
  from public.groups g
  where g.username ilike '%' || coalesce(p_query, '') || '%'
     or g.name ilike '%' || coalesce(p_query, '') || '%'
  order by g.member_count desc
  limit 15
$$;

-- V3: feed axtarışında istifadəçi sətirləri (V3Json.people parser).
create or replace function public.people_search_v3(p_query text) returns jsonb
language sql stable security definer set search_path to public, extensions as $$
  select coalesce(jsonb_agg(jsonb_build_object(
    'id', x.person_id,
    'full_name', x.display_name,
    'username', coalesce(x.username, ''),
    'avatar', x.photo_url,
    'city', x.city
  )), '[]'::jsonb)
  from (
    select p.id as person_id, p.username,
           coalesce(nullif(trim(coalesce(p.first_name, '') || ' ' || coalesce(p.last_name, '')), ''),
                    'İstifadəçi') as display_name,
           coalesce(p.city, '') as city,
           public.first_photo_url(p.photo_urls) as photo_url
    from public.profiles p
    where p.onboarded
      and p.restricted_until is null
      and p.id <> auth.uid()
      and not exists (select 1 from public.blocks b
                      where (b.blocker_id = auth.uid() and b.blocked_id = p.id)
                         or (b.blocker_id = p.id and b.blocked_id = auth.uid()))
      and (p.username ilike '%' || coalesce(p_query, '') || '%'
           or p.first_name ilike '%' || coalesce(p_query, '') || '%'
           or p.last_name ilike '%' || coalesce(p_query, '') || '%')
    order by p.username nulls last
    limit 15
  ) x
$$;

-- ─────────────────── Keçilənə yenidən yaz (D-187) ──────────────────

create or replace function public.recontact_person(p_target_id uuid) returns jsonb
language plpgsql security definer set search_path to public, extensions as $$
declare
  me uuid := auth.uid();
  v_conv uuid;
  v_title text;
begin
  if me is null then raise exception 'NOT_AUTHENTICATED'; end if;
  if p_target_id is null or p_target_id = me then raise exception 'BAD_INPUT'; end if;
  if exists (select 1 from public.blocks
             where (blocker_id = me and blocked_id = p_target_id)
                or (blocker_id = p_target_id and blocked_id = me)) then
    return jsonb_build_object('ok', false, 'conversation_id', null, 'title', '', 'error', 'BLOCKED');
  end if;

  insert into public.swipes (swiper_id, target_id, action, day)
  values (me, p_target_id, 'LIKE', public.az_today())
  on conflict (swiper_id, target_id, day) do nothing;

  insert into public.matches (a_id, b_id)
  values (least(me, p_target_id), greatest(me, p_target_id))
  on conflict (a_id, b_id) do nothing;

  v_conv := public.chat_ensure_conversation('DM', null, null, p_target_id);
  select coalesce(nullif(p.username, ''),
         trim(coalesce(p.first_name, '') || ' ' || coalesce(p.last_name, '')), 'Söhbət')
    into v_title from public.profiles p where p.id = p_target_id;

  return jsonb_build_object('ok', true, 'conversation_id', v_conv,
                            'title', v_title, 'error', '');
end;
$$;

-- ────────────────────────── Blok / dostluq ───────────────────────

create or replace function public.block_user(p_target_id uuid) returns boolean
language plpgsql security definer set search_path to public, extensions as $$
begin
  if auth.uid() is null then raise exception 'NOT_AUTHENTICATED'; end if;
  if p_target_id is null or p_target_id = auth.uid() then raise exception 'BAD_INPUT'; end if;
  insert into public.blocks (blocker_id, blocked_id) values (auth.uid(), p_target_id)
  on conflict do nothing;
  return true;
end;
$$;

create or replace function public.unblock_user(p_target_id uuid) returns boolean
language plpgsql security definer set search_path to public, extensions as $$
begin
  if auth.uid() is null then raise exception 'NOT_AUTHENTICATED'; end if;
  delete from public.blocks where blocker_id = auth.uid() and blocked_id = p_target_id;
  return true;
end;
$$;

create or replace function public.request_friend(p_target_id uuid) returns boolean
language plpgsql security definer set search_path to public, extensions as $$
declare
  me uuid := auth.uid();
  v_had_friend boolean;
begin
  if me is null then raise exception 'NOT_AUTHENTICATED'; end if;
  if p_target_id is null or p_target_id = me then raise exception 'BAD_INPUT'; end if;
  if exists (select 1 from public.blocks
             where (blocker_id = me and blocked_id = p_target_id)
                or (blocker_id = p_target_id and blocked_id = me)) then
    raise exception 'BLOCKED';
  end if;

  select not exists (select 1 from public.friendships
                     where (requester_id = me and addressee_id = p_target_id)
                        or (requester_id = p_target_id and addressee_id = me))
    into v_had_friend;

  insert into public.friendships (requester_id, addressee_id)
  values (me, p_target_id)
  on conflict (requester_id, addressee_id) do nothing;

  perform public.push_notification(p_target_id, 'SYSTEM', 'Dostluq sorğusu',
    'Sənə dostluq sorğusu göndərdi.');

  -- ilk dostluq: +3 (idempotent)
  if v_had_friend then
    perform public.award_xp(me, 'first_friend', 3, 'İlk dostluq');
  end if;
  return true;
end;
$$;

create or replace function public.respond_friend(p_requester_id uuid, p_accept boolean)
returns boolean
language plpgsql security definer set search_path to public, extensions as $$
declare
  me uuid := auth.uid();
begin
  if me is null then raise exception 'NOT_AUTHENTICATED'; end if;
  update public.friendships
    set status = case when p_accept then 'ACCEPTED' else 'DECLINED' end
  where requester_id = p_requester_id and addressee_id = me and status = 'PENDING';
  if p_accept and found then
    perform public.push_notification(p_requester_id, 'SYSTEM', 'Dostluq qəbul edildi',
      'Dostluq sorğun qəbul edildi!');
  end if;
  return true;
end;
$$;

create or replace function public.remove_friend(p_target_id uuid) returns boolean
language plpgsql security definer set search_path to public, extensions as $$
begin
  if auth.uid() is null then raise exception 'NOT_AUTHENTICATED'; end if;
  delete from public.friendships
  where (requester_id = auth.uid() and addressee_id = p_target_id)
     or (requester_id = p_target_id and addressee_id = auth.uid());
  return true;
end;
$$;

-- Yaxınlıqdakı namizədlər — yalnız service_role (M4).
create or replace function public.match_candidates(p_radius_m int)
returns table (profile_id uuid, first_name text, city text, distance_m int)
language sql stable security definer set search_path to public, extensions as $$
  select p.id, p.first_name, p.city,
         extensions.st_distance(p.last_location, my_loc.last_location)::int as distance_m
  from public.profiles p
  cross join (select last_location from public.profiles
              where id = auth.uid() and last_location is not null) my_loc
  where p.id <> auth.uid()
    and p.onboarded and p.restricted_until is null
    and p.map_visibility = 'EVERYONE'
    and p.last_location is not null
    and extensions.st_dwithin(p.last_location, my_loc.last_location, coalesce(p_radius_m, 20000))
$$;

-- ─────────────────────── Qruplar ────────────────────────────

create or replace function public.create_group(p_username text, p_name text, p_bio text, p_city text)
returns table (ok boolean, error text, group_id text)
language plpgsql security definer set search_path to public, extensions as $$
declare
  me uuid := auth.uid();
  v_id text;
begin
  if me is null then raise exception 'NOT_AUTHENTICATED'; end if;
  if p_username is null or p_username !~ '^[A-Za-z0-9_-]{3,32}$' then
    return query select false, 'Yalnız hərf, rəqəm, _ və - (3-32 simvol)', '';
    return;
  end if;
  if p_name is null or char_length(btrim(p_name)) not between 3 and 60 then
    return query select false, 'Qrup adı 3-60 simvol olmalıdır', '';
    return;
  end if;
  if exists (select 1 from public.groups where lower(username) = lower(p_username)) then
    return query select false, 'Bu istifadəçi adı məşğuldur', '';
    return;
  end if;
  v_id := public.ulid();
  insert into public.groups (id, username, name, bio, city, created_by, member_count)
  values (v_id, p_username, btrim(p_name), left(coalesce(p_bio, ''), 500),
          coalesce(p_city, ''), me, 1);
  insert into public.group_members (group_id, profile_id, group_role)
  values (v_id, me, 'owner');
  return query select true, '', v_id;
end;
$$;

create or replace function public.join_group(p_group_username text)
returns table (ok boolean, error text)
language plpgsql security definer set search_path to public, extensions as $$
declare
  me uuid := auth.uid();
  v_id text;
begin
  if me is null then raise exception 'NOT_AUTHENTICATED'; end if;
  select id into v_id from public.groups
  where lower(username) = lower(coalesce(p_group_username, ''));
  if v_id is null then
    return query select false, 'Qrup tapılmadı';
    return;
  end if;
  if exists (select 1 from public.group_members gm
             where gm.group_id = v_id and gm.profile_id = me) then
    return query select false, 'Artıq üzvsən';
    return;
  end if;
  insert into public.group_members (group_id, profile_id) values (v_id, me);
  update public.groups set member_count = member_count + 1 where id = v_id;
  insert into public.conversation_participants (conversation_id, profile_id)
  select c.id, me from public.conversations c where c.group_id = v_id
  on conflict do nothing;
  return query select true, '';
end;
$$;

create or replace function public.leave_group(p_group_id text) returns boolean
language plpgsql security definer set search_path to public, extensions as $$
declare
  me uuid := auth.uid();
begin
  if me is null then raise exception 'NOT_AUTHENTICATED'; end if;
  delete from public.group_members where group_id = p_group_id and profile_id = me;
  if found then
    update public.groups set member_count = greatest(member_count - 1, 0)
    where id = p_group_id;
  end if;
  return true;
end;
$$;
