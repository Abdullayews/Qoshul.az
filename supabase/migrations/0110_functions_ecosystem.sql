-- ═══════════════════════════════════════════════════════════════════
-- 0110_functions_ecosystem.sql — notes, Şip-Şak, community posts,
-- V3 feed (keyset cursor) və turlar. (təmiz yenidənqurma)
-- ═══════════════════════════════════════════════════════════════════

create or replace function public.notes_set(p_text text, p_audience text) returns boolean
language plpgsql security definer set search_path to public, extensions as $$
declare
  me uuid := auth.uid();
  v_name text;
  v_avatar text;
begin
  if me is null then raise exception 'NOT_AUTHENTICATED'; end if;
  if p_text is null or char_length(btrim(p_text)) not between 1 and 60 then
    raise exception 'BAD_INPUT';
  end if;
  if p_audience not in ('friends', 'close_friends') then raise exception 'BAD_INPUT'; end if;

  select coalesce(nullif(username, ''),
         trim(coalesce(first_name, '') || ' ' || coalesce(last_name, '')), 'İstifadəçi'),
         coalesce(public.first_photo_url(photo_urls), '')
    into v_name, v_avatar
    from public.profiles where id = me;

  delete from public.user_notes where user_id = me;
  insert into public.user_notes (user_id, user_name, user_avatar, text, audience)
  values (me, v_name, v_avatar, btrim(p_text), p_audience);
  return true;
end;
$$;

create or replace function public.notes_tray() returns jsonb
language sql stable security definer set search_path to public, extensions as $$
  select coalesce(jsonb_agg(jsonb_build_object(
    'user_id', n.user_id,
    'user_name', n.user_name,
    'user_avatar', n.user_avatar,
    'text', n.text,
    'audience', n.audience,
    'expires_at', to_char(n.expires_at, 'YYYY-MM-DD"T"HH24:MI:SS')
  ) order by n.created_at desc), '[]'::jsonb)
  from (
    select n2.* from public.user_notes n2
    where n2.expires_at > now()
      and n2.user_id <> auth.uid()
      and exists (
        select 1 from public.friendships f
        where f.status = 'ACCEPTED'
          and ((f.requester_id = auth.uid() and f.addressee_id = n2.user_id)
            or (f.requester_id = n2.user_id and f.addressee_id = auth.uid())))
      and not exists (select 1 from public.blocks b
                      where (b.blocker_id = auth.uid() and b.blocked_id = n2.user_id)
                         or (b.blocker_id = n2.user_id and b.blocked_id = auth.uid()))
    order by n2.created_at desc
    limit 20
  ) n
$$;

create or replace function public.snaps_send(
  p_media_url text, p_caption text, p_linked_event_id text,
  p_linked_venue_id text, p_allowed_viewer_ids uuid[])
returns text
language plpgsql security definer set search_path to public, extensions as $$
declare
  me uuid := auth.uid();
  v_id uuid;
  v_name text;
  v_avatar text;
begin
  if me is null then raise exception 'NOT_AUTHENTICATED'; end if;
  if p_media_url is null or p_media_url !~ '^https://' then raise exception 'BAD_INPUT'; end if;

  select coalesce(nullif(username, ''),
         trim(coalesce(first_name, '') || ' ' || coalesce(last_name, '')), 'İstifadəçi'),
         coalesce(public.first_photo_url(photo_urls), '')
    into v_name, v_avatar
    from public.profiles where id = me;

  insert into public.ship_shak_snaps
    (sender_id, sender_name, sender_avatar, media_url, caption,
     linked_event_id, linked_venue_id, allowed_viewer_ids)
  values (me, v_name, v_avatar, p_media_url,
          left(coalesce(p_caption, ''), 80),
          nullif(btrim(coalesce(p_linked_event_id, '')), ''),
          nullif(btrim(coalesce(p_linked_venue_id, '')), ''),
          coalesce(p_allowed_viewer_ids, '{}'))
  returning id into v_id;

  perform public.award_xp(me, 'snap_' || to_char(public.az_today(), 'YYYYMMDD'),
                         3, 'Şip-Şak göndərildi');
  return v_id;
end;
$$;

create or replace function public.snaps_view(p_snap_id uuid) returns jsonb
language plpgsql security definer set search_path to public, extensions as $$
declare
  me uuid := auth.uid();
  v_snap ship_shak_snaps%rowtype;
begin
  if me is null then raise exception 'NOT_AUTHENTICATED'; end if;
  select * into v_snap from public.ship_shak_snaps
  where id = p_snap_id and expires_at > now();
  if v_snap.id is null then return null; end if;
  if v_snap.sender_id <> me and not (me = any (v_snap.allowed_viewer_ids)) then
    return null;
  end if;

  if v_snap.viewed_by ? me::text then
    return jsonb_build_object('id', v_snap.id, 'already_viewed', true);
  end if;

  update public.ship_shak_snaps
    set viewed_by = coalesce(viewed_by, '[]'::jsonb) || jsonb_build_array(me::text)
  where id = p_snap_id;

  return jsonb_build_object(
    'id', v_snap.id,
    'sender_id', v_snap.sender_id,
    'sender_name', v_snap.sender_name,
    'media_url', v_snap.media_url,
    'caption', v_snap.caption,
    'linked_event_id', v_snap.linked_event_id,
    'linked_venue_id', v_snap.linked_venue_id,
    'expires_at', to_char(v_snap.expires_at, 'YYYY-MM-DD"T"HH24:MI:SS'));
end;
$$;

create or replace function public.snaps_tray() returns jsonb
language sql stable security definer set search_path to public, extensions as $$
  select coalesce(jsonb_agg(jsonb_build_object(
    'id', x.id, 'sender_id', x.sender_id, 'sender_name', x.sender_name,
    'caption', x.caption, 'linked_event_id', x.linked_event_id,
    'linked_venue_id', x.linked_venue_id,
    'unviewed', x.viewed_by is null or not (x.viewed_by ? auth.uid()::text)
  ) order by x.created_at desc), '[]'::jsonb)
  from (
    select s.* from public.ship_shak_snaps s
    where s.expires_at > now()
      and (s.sender_id = auth.uid() or auth.uid() = any (s.allowed_viewer_ids))
      and not exists (select 1 from public.blocks b
                      where (b.blocker_id = auth.uid() and b.blocked_id = s.sender_id)
                         or (b.blocker_id = s.sender_id and b.blocked_id = auth.uid()))
    order by s.created_at desc
    limit 50
  ) x
$$;

create or replace function public.snaps_bar() returns jsonb
language sql stable security definer set search_path to public, extensions as $$
  select coalesce(jsonb_agg(jsonb_build_object(
    'sender_id', g.sender_id,
    'sender_name', g.sender_name,
    'sender_avatar', g.sender_avatar,
    'is_me', g.sender_id = auth.uid(),
    'unviewed_count', g.unviewed_count,
    'items', g.items
  ) order by (g.sender_id = auth.uid()) desc, g.unviewed_count desc, g.last_at desc), '[]'::jsonb)
  from (
    select s.sender_id, max(s.sender_name) as sender_name,
           max(s.sender_avatar) as sender_avatar,
           count(*) filter (where not (s.viewed_by ? auth.uid()::text))::int as unviewed_count,
           max(s.created_at) as last_at,
           jsonb_agg(jsonb_build_object(
             'id', s.id, 'media_url', s.media_url, 'caption', s.caption,
             'viewed', s.viewed_by ? auth.uid()::text,
             'expires_at', to_char(s.expires_at, 'YYYY-MM-DD"T"HH24:MI:SS')
           ) order by s.created_at) as items
    from public.ship_shak_snaps s
    where s.expires_at > now()
      and (s.sender_id = auth.uid() or auth.uid() = any (s.allowed_viewer_ids))
      and not exists (select 1 from public.blocks b
                      where (b.blocker_id = auth.uid() and b.blocked_id = s.sender_id)
                         or (b.blocker_id = s.sender_id and b.blocked_id = auth.uid()))
    group by s.sender_id
  ) g
$$;

create or replace function public.post_row(p_id text, p_me uuid) returns jsonb
language sql stable security definer set search_path to public, extensions as $$
  select jsonb_build_object(
    'id', cp.id,
    'author_id', cp.author_id,
    'author_name', coalesce(nullif(p.username, ''),
                     trim(coalesce(p.first_name, '') || ' ' || coalesce(p.last_name, '')),
                     'İstifadəçi'),
    'author_avatar', public.first_photo_url(p.photo_urls),
    'author_username', coalesce(p.username, ''),
    'author_mbti', coalesce(p.personality ->> 'type', ''),
    'content_text', cp.content_text,
    'media_urls', cp.media_urls,
    'linked_event_id', cp.linked_event_id,
    'linked_venue_id', cp.linked_venue_id,
    'likes_count', cp.likes_count,
    'replies_count', cp.replies_count,
    'reposts_count', cp.reposts_count,
    'liked_by_me', p_me = any (cp.liked_by),
    'bookmarked_by_me', exists (select 1 from public.community_post_bookmarks b
                                where b.post_id = cp.id and b.profile_id = p_me),
    'created_at', to_char(cp.created_at, 'YYYY-MM-DD"T"HH24:MI:SS'),
    'cur', to_char(cp.created_at, 'YYYYMMDDHH24MISSUS') || '-' || lpad(
      (select count(*) from public.community_posts c2
       where c2.created_at < cp.created_at)::text, 12, '0')
  )
  from public.community_posts cp
  join public.profiles p on p.id = cp.author_id
  where cp.id = p_id
    and not exists (select 1 from public.blocks b
                    where (b.blocker_id = p_me and b.blocked_id = cp.author_id)
                       or (b.blocker_id = cp.author_id and b.blocked_id = p_me))
$$;

create or replace function public.posts_create(
  p_content text, p_media_urls jsonb, p_linked_event_id text, p_linked_venue_id text)
returns text
language plpgsql security definer set search_path to public, extensions as $$
declare
  me uuid := auth.uid();
  v_id text;
begin
  if me is null then raise exception 'NOT_AUTHENTICATED'; end if;
  if p_content is null or char_length(btrim(p_content)) not between 1 and 2000 then
    raise exception 'BAD_INPUT';
  end if;

  v_id := 'pst' || substr(public.ulid(), 9, 10);
  insert into public.community_posts
    (id, author_id, content_text, media_urls, linked_event_id, linked_venue_id)
  values (v_id, me, btrim(p_content),
          case when jsonb_typeof(p_media_urls) = 'array'
               then (select coalesce(jsonb_agg(url), '[]'::jsonb)
                     from (select distinct url
                           from jsonb_array_elements_text(p_media_urls) t(url)
                           where url ~ '^https://' limit 4) u)
               else '[]'::jsonb end,
          nullif(btrim(coalesce(p_linked_event_id, '')), ''),
          nullif(btrim(coalesce(p_linked_venue_id, '')), ''));
  return v_id;
end;
$$;

create or replace function public.posts_like(p_post_id text) returns jsonb
language plpgsql security definer set search_path to public, extensions as $$
declare
  me uuid := auth.uid();
  v_liked boolean;
begin
  if me is null then raise exception 'NOT_AUTHENTICATED'; end if;
  if not exists (select 1 from public.community_posts where id = p_post_id) then
    raise exception 'NOT_FOUND';
  end if;
  update public.community_posts
    set liked_by = case when me = any (liked_by)
                        then array_remove(liked_by, me) else liked_by || me end,
        likes_count = case when me = any (liked_by)
                           then greatest(likes_count - 1, 0) else likes_count + 1 end
  where id = p_post_id
  returning me = any (liked_by) into v_liked;
  return jsonb_build_object('liked', v_liked);
end;
$$;

create or replace function public.posts_repost(p_post_id text) returns boolean
language plpgsql security definer set search_path to public, extensions as $$
begin
  if auth.uid() is null then raise exception 'NOT_AUTHENTICATED'; end if;
  update public.community_posts set reposts_count = reposts_count + 1
  where id = p_post_id;
  return found;
end;
$$;

create or replace function public.posts_bookmark(p_post_id text) returns jsonb
language plpgsql security definer set search_path to public, extensions as $$
declare
  me uuid := auth.uid();
begin
  if me is null then raise exception 'NOT_AUTHENTICATED'; end if;
  delete from public.community_post_bookmarks
  where post_id = p_post_id and profile_id = me;
  if found then
    return jsonb_build_object('bookmarked', false);
  end if;
  insert into public.community_post_bookmarks (post_id, profile_id)
  values (p_post_id, me);
  return jsonb_build_object('bookmarked', true);
end;
$$;

create or replace function public.posts_reply(p_post_id text, p_body text) returns text
language plpgsql security definer set search_path to public, extensions as $$
declare
  me uuid := auth.uid();
  v_id text;
begin
  if me is null then raise exception 'NOT_AUTHENTICATED'; end if;
  if p_body is null or char_length(btrim(p_body)) not between 1 and 1000 then
    raise exception 'BAD_INPUT';
  end if;
  v_id := 'rpl' || substr(public.ulid(), 9, 10);
  insert into public.community_post_replies (id, post_id, author_id, body)
  values (v_id, p_post_id, me, btrim(p_body));
  update public.community_posts set replies_count = replies_count + 1 where id = p_post_id;
  return v_id;
end;
$$;

create or replace function public.posts_feed(p_limit int, p_offset int) returns jsonb
language sql stable security definer set search_path to public, extensions as $$
  select coalesce(jsonb_agg(public.post_row(x.id, auth.uid()) order by x.created_at desc), '[]'::jsonb)
  from (
    select cp.id, cp.created_at
    from public.community_posts cp
    where not exists (select 1 from public.blocks b
                      where (b.blocker_id = auth.uid() and b.blocked_id = cp.author_id)
                         or (b.blocker_id = cp.author_id and b.blocked_id = auth.uid()))
    order by cp.created_at desc
    offset greatest(coalesce(p_offset, 0), 0)
    limit least(greatest(coalesce(p_limit, 20), 1), 50)
  ) x
$$;

create or replace function public.posts_by_author(p_profile_id uuid) returns jsonb
language sql stable security definer set search_path to public, extensions as $$
  select coalesce(jsonb_agg(public.post_row(x.id, auth.uid()) order by x.created_at desc), '[]'::jsonb)
  from (
    select id, created_at from public.community_posts
    where author_id = p_profile_id
    order by created_at desc limit 50
  ) x
$$;

create or replace function public.replies_by_author(p_profile_id uuid) returns jsonb
language sql stable security definer set search_path to public, extensions as $$
  select coalesce(jsonb_agg(jsonb_build_object(
    'id', x.id, 'post_id', x.post_id, 'body', x.body,
    'created_at', to_char(x.created_at, 'YYYY-MM-DD"T"HH24:MI:SS')
  ) order by x.created_at desc), '[]'::jsonb)
  from (
    select id, post_id, body, created_at
    from public.community_post_replies
    where author_id = p_profile_id
    order by created_at desc
    limit 50
  ) x
$$;

create or replace function public.replies_list(p_post_id text) returns jsonb
language sql stable security definer set search_path to public, extensions as $$
  select coalesce(jsonb_agg(jsonb_build_object(
    'id', r.id,
    'author_id', r.author_id,
    'author_name', coalesce(nullif(p.username, ''),
                     trim(coalesce(p.first_name, '') || ' ' || coalesce(p.last_name, '')),
                     'İstifadəçi'),
    'author_avatar', public.first_photo_url(p.photo_urls),
    'author_username', coalesce(p.username, ''),
    'body', r.body,
    'created_at', to_char(r.created_at, 'YYYY-MM-DD"T"HH24:MI:SS')
  ) order by r.created_at), '[]'::jsonb)
  from public.community_post_replies r
  join public.profiles p on p.id = r.author_id
  where r.post_id = p_post_id
  limit 100
$$;

create or replace function public.feed_page(p_cursor text, p_limit int) returns jsonb
language plpgsql stable security definer set search_path to public, extensions as $$
declare
  me uuid := auth.uid();
  v_lim int := least(greatest(coalesce(p_limit, 12), 1), 50);
  v_us bigint;
  v_seq bigint;
  v_result jsonb;
begin
  if me is null then raise exception 'NOT_AUTHENTICATED'; end if;
  if p_cursor is not null and btrim(p_cursor) <> '' then
    v_us := split_part(p_cursor, '-', 1)::bigint;
    v_seq := split_part(p_cursor, '-', 2)::bigint;
  end if;

  with cand as (
    select cp.id, cp.created_at,
           (extract(epoch from cp.created_at) * 1000000)::bigint as us,
           (select count(*) from public.community_posts c2
            where c2.created_at < cp.created_at)::bigint as seq
    from public.community_posts cp
    where not exists (select 1 from public.blocks b
                      where (b.blocker_id = me and b.blocked_id = cp.author_id)
                         or (b.blocker_id = cp.author_id and b.blocked_id = me))
  ), page as (
    select cand.* from cand
    where v_us is null or (cand.us < v_us or (cand.us = v_us and cand.seq < v_seq))
    order by cand.created_at desc
    limit v_lim + 1
  )
  select jsonb_build_object(
    'items', coalesce((
      select jsonb_agg(public.post_row(p.id, me) order by p.created_at desc)
      from (select id, created_at from page limit v_lim) p
    ), '[]'::jsonb),
    'next_cursor', case when (select count(*) from page) > v_lim then
      lr.us || '-' || lpad(lr.seq::text, 12, '0') end,
    'has_more', (select count(*) from page) > v_lim
  )
  into v_result
  from (select 1) dummy
  left join lateral (
    select us, seq from (
      select us, seq, row_number() over (order by created_at desc) as rn
      from page
    ) r where r.rn = v_lim
  ) lr on true;

  return v_result;
end;
$$;

create or replace function public.feed_search(p_query text, p_limit int) returns jsonb
language sql stable security definer set search_path to public, extensions as $$
  select coalesce(jsonb_agg(public.post_row(x.id, auth.uid()) order by x.created_at desc), '[]'::jsonb)
  from (
    select cp.id, cp.created_at
    from public.community_posts cp
    where cp.content_text ilike '%' || coalesce(p_query, '') || '%'
      and not exists (select 1 from public.blocks b
                      where (b.blocker_id = auth.uid() and b.blocked_id = cp.author_id)
                         or (b.blocker_id = cp.author_id and b.blocked_id = auth.uid()))
    order by cp.created_at desc
    limit least(greatest(coalesce(p_limit, 20), 1), 50)
  ) x
$$;

create or replace function public.tours_create(
  p_title text, p_category text, p_company text, p_description text,
  p_route_points jsonb, p_duration_text text, p_start_datetime timestamptz,
  p_price_azn int, p_deposit_azn int, p_included_services jsonb,
  p_max_participants int, p_bus_type text, p_seat_count int, p_phone text,
  p_whatsapp text, p_start_point text, p_lat double precision, p_lng double precision)
returns jsonb
language plpgsql security definer set search_path to public, extensions as $$
declare
  me uuid := auth.uid();
  v_id text;
  v_conv uuid;
begin
  if me is null then raise exception 'NOT_AUTHENTICATED'; end if;
  if p_title is null or btrim(p_title) = '' then raise exception 'BAD_INPUT'; end if;

  v_id := 'tur' || substr(public.ulid(), 9, 10);
  insert into public.tours (id, organizer_id, organizer_type, title, category,
    company, description, route_points, duration_text, start_datetime, price_azn,
    deposit_azn, included_services, max_participants, bus_type, seat_count,
    phone, whatsapp, start_point, lat, lng)
  values (v_id, me,
    case when exists (select 1 from public.profiles where id = me and app_role = 'PARTNER')
         then 'tour_company' else 'community_user' end,
    left(btrim(p_title), 120), coalesce(p_category, 'Tur'),
    left(coalesce(p_company, ''), 120), left(coalesce(p_description, ''), 2000),
    case when jsonb_typeof(p_route_points) = 'array' then p_route_points else '[]'::jsonb end,
    left(coalesce(p_duration_text, ''), 60), p_start_datetime,
    coalesce(p_price_azn, 0), coalesce(p_deposit_azn, 0),
    case when jsonb_typeof(p_included_services) = 'array' then p_included_services else '[]'::jsonb end,
    least(greatest(coalesce(p_max_participants, 10), 2), 100),
    left(coalesce(p_bus_type, ''), 60), coalesce(p_seat_count, 0),
    left(coalesce(p_phone, ''), 40), left(coalesce(p_whatsapp, ''), 40),
    left(coalesce(p_start_point, ''), 160), p_lat, p_lng);

  insert into public.conversations (kind, tour_id, title)
  values ('GROUP', v_id, btrim(p_title))
  returning id into v_conv;
  update public.tours set chat_room_id = v_conv where id = v_id;
  insert into public.conversation_participants (conversation_id, profile_id)
  values (v_conv, me);

  return jsonb_build_object('id', v_id, 'chat_room_id', v_conv);
end;
$$;

create or replace function public.tours_join(p_tour_id text) returns jsonb
language plpgsql security definer set search_path to public, extensions as $$
declare
  me uuid := auth.uid();
  v_max int;
  v_count int;
  v_room uuid;
begin
  if me is null then raise exception 'NOT_AUTHENTICATED'; end if;

  select max_participants, chat_room_id into v_max, v_room
    from public.tours where id = p_tour_id and not cancelled;
  if v_max is null then raise exception 'NOT_FOUND'; end if;

  select count(*) into v_count from public.tour_participants
  where tour_id = p_tour_id;
  if v_count >= v_max then
    return jsonb_build_object('ok', false, 'error', 'CAP_EXCEEDED');
  end if;

  insert into public.tour_participants (tour_id, profile_id) values (p_tour_id, me)
  on conflict do nothing;

  if v_room is not null then
    insert into public.conversation_participants (conversation_id, profile_id)
    values (v_room, me) on conflict do nothing;
  end if;
  return jsonb_build_object('ok', true, 'error', '');
end;
$$;

create or replace function public.tours_leave(p_tour_id text) returns boolean
language plpgsql security definer set search_path to public, extensions as $$
begin
  if auth.uid() is null then raise exception 'NOT_AUTHENTICATED'; end if;
  delete from public.tour_participants
  where tour_id = p_tour_id and profile_id = auth.uid();
  return true;
end;
$$;

create or replace function public.tours_list(p_include_past boolean) returns jsonb
language sql stable security definer set search_path to public, extensions as $$
  select coalesce(jsonb_agg(jsonb_build_object(
    'id', t.id, 'organizer_id', t.organizer_id, 'organizer_type', t.organizer_type,
    'title', t.title, 'category', t.category, 'company', t.company,
    'description', t.description, 'route_points', t.route_points,
    'duration_text', t.duration_text,
    'start_datetime', to_char(t.start_datetime, 'YYYY-MM-DD"T"HH24:MI:SS'),
    'price_azn', t.price_azn, 'deposit_azn', t.deposit_azn,
    'included_services', t.included_services,
    'max_participants', t.max_participants, 'bus_type', t.bus_type,
    'seat_count', t.seat_count, 'phone', t.phone, 'whatsapp', t.whatsapp,
    'start_point', t.start_point, 'lat', t.lat, 'lng', t.lng,
    'chat_room_id', t.chat_room_id, 'cancelled', t.cancelled,
    'participants', x.cnt,
    'participant_avatars', x.avatars,
    'past', t.start_datetime < now(),
    'joined', exists (select 1 from public.tour_participants tp
                      where tp.tour_id = t.id and tp.profile_id = auth.uid())
  ) order by t.start_datetime), '[]'::jsonb)
  from public.tours t
  left join lateral (
    select count(tp.profile_id)::int as cnt,
           coalesce((
             select jsonb_agg(jsonb_build_object(
               'id', a.id,
               'name', coalesce(nullif(a.username, ''),
                       trim(coalesce(a.first_name, '') || ' ' || coalesce(a.last_name, ''))),
               'avatar', public.first_photo_url(a.photo_urls)))
             from (
               select profile_id from public.tour_participants
               where tour_id = t.id order by joined_at limit 5
             ) f
             join public.profiles a on a.id = f.profile_id
           ), '[]'::jsonb) as avatars
    from public.tour_participants tp
    where tp.tour_id = t.id
  ) x on true
  where coalesce(p_include_past, false) or t.start_datetime >= now() - interval '1 day'
$$;
