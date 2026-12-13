-- ═══════════════════════════════════════════════════════════════════
-- 0107_functions_events.sql — tədbirlər / rəylər / assistent.
--
-- MEDIA QOVLUQ MODELİ:
--   yükləmə:   event-media/{username}/staging-event-{ts}-{i}.jpg (app)
--   yekun:     event-media/e/{slug}/foto-01.jpg, video-01.mp4
--   slug:      {YYYYMMDD}-{başlıq-slug}-{id6}
-- create_event / set_event_image staging obyektlərini növbəyə salır;
-- M4 jobs/media köçürür və media_rewrite_refs istinadları yeniləyir.
-- ═══════════════════════════════════════════════════════════════════

-- Daxili: URL → bucket daxili yol (bucket adından SONRAKI hissə).
create or replace function public.media_path_from_url(p_url text, p_bucket text)
returns text
language sql immutable as $$
  select case
    when p_url is null then null
    else substring(p_url from position('/' || p_bucket || '/' in p_url) + length(p_bucket) + 2)
  end
$$;

-- Daxili: media köçürmənövbəsi sətri (təkrar əlavə olunmur).
create or replace function public.media_queue_move(
  p_bucket text, p_old_path text, p_new_path text) returns boolean
language plpgsql security definer set search_path to public, extensions as $$
begin
  if p_old_path is null or p_new_path is null or p_old_path = '' or p_new_path = '' then
    return false;
  end if;
  if not exists (
    select 1 from public.media_moves m
    where m.bucket = p_bucket and m.old_path = p_old_path and m.status in ('PENDING', 'RUNNING')) then
    insert into public.media_moves (bucket, kind, old_path, new_path)
    values (p_bucket, 'path', p_old_path, p_new_path);
  end if;
  return true;
end;
$$;

create or replace function public.create_event(
  p_title text, p_category text, p_city text, p_location text, p_event_date date,
  p_event_time text, p_capacity int, p_description text, p_price_azn int,
  p_age_limit text, p_language text, p_level text, p_format text, p_approval boolean,
  p_recurring text, p_tags jsonb, p_lat double precision, p_lng double precision,
  p_venue_id text, p_image text, p_media_urls jsonb, p_video_url text,
  p_duration_minutes int)
returns text
language plpgsql security definer set search_path to public, extensions as $$
declare
  me uuid := auth.uid();
  v_id text;
  v_slug text;
  v_media jsonb;
  v_video text;
  v_path text;
  v_user text;
begin
  if me is null then raise exception 'NOT_AUTHENTICATED'; end if;
  if p_title is null or btrim(p_title) = '' then raise exception 'BAD_INPUT'; end if;
  if p_capacity is null or p_capacity < 2 or p_capacity > 100 then
    raise exception 'INVALID_INPUT: capacity 2-100';
  end if;
  if exists (select 1 from public.profiles where id = me and restricted_until > now()) then
    raise exception 'RESTRICTED';
  end if;

  v_id := 'evt' || substr(public.ulid(), 9, 10);
  v_slug := to_char(p_event_date, 'YYYYMMDD') || '-' ||
            coalesce(public.az_slugify(p_title, 40), 'tedbir') || '-' || right(v_id, 6);

  -- media karusel: ≤6 etibarlı https URL (səssiz süzgəc)
  select coalesce(jsonb_agg(distinct url), '[]'::jsonb) into v_media
  from (
    select url from jsonb_array_elements_text(
      case when jsonb_typeof(p_media_urls) = 'array' then p_media_urls else '[]'::jsonb end) t(url)
    where url ~ '^https://'
    limit 6
  ) u;
  v_video := case when p_video_url ~ '^https://' then p_video_url end;

  insert into public.events (id, slug, title, category, city, location, location_geo,
    epoch_day, event_time, event_date, capacity, description, price_azn, age_limit,
    language, level, format, approval, recurring, tags, image, image_url, media_urls,
    video_url, duration_minutes, host_profile_id, venue_id)
  values (v_id, v_slug, btrim(p_title), p_category, p_city, coalesce(p_location, ''),
    case when p_lat is not null and p_lng is not null
         then st_setsrid(st_makepoint(p_lng, p_lat), 4326)::extensions.geography end,
    (p_event_date - date '1970-01-01'), p_event_time, p_event_date, p_capacity,
    coalesce(p_description, ''), p_price_azn, coalesce(p_age_limit, 'Hamı üçün'),
    coalesce(p_language, 'Azərbaycan dili'), coalesce(p_level, 'Hamı üçün'),
    coalesce(p_format, 'Oflayn'), coalesce(p_approval, false),
    coalesce(p_recurring, 'Bir dəfəlik'),
    case when jsonb_typeof(p_tags) = 'array' then p_tags else '[]'::jsonb end,
    coalesce(p_image, 'friends'), null, coalesce(v_media, '[]'::jsonb), v_video,
    coalesce(p_duration_minutes, 60), me, nullif(btrim(coalesce(p_venue_id, '')), ''));

  -- staging media → tədbir qovluğu (event-media/e/{slug}/)
  select coalesce(username, id::text) into v_user from public.profiles where id = me;
  with indexed as (
    select url, row_number() over (order by url) as rn
    from jsonb_array_elements_text(coalesce(v_media, '[]'::jsonb)) t(url)
  )
  insert into public.media_moves (bucket, kind, old_path, new_path)
  select 'event-media', 'path',
         public.media_path_from_url(i.url, 'event-media'),
         'e/' || v_slug || '/foto-' || lpad(i.rn::text, 2, '0') || '.jpg'
  from indexed i
  where public.media_path_from_url(i.url, 'event-media') like v_user || '/staging-%';
  if v_video is not null and
     public.media_path_from_url(v_video, 'event-media') like v_user || '/staging-%' then
    perform public.media_queue_move('event-media',
      public.media_path_from_url(v_video, 'event-media'),
      'e/' || v_slug || '/video-01.mp4');
  end if;

  perform public.push_notification(me, 'SYSTEM', 'Tədbir yaradıldı',
    '„' || btrim(p_title) || '“ tədbiri yaradıldı.');
  return v_id;
end;
$$;

create or replace function public.set_event_image(p_event_id text, p_image_url text)
returns boolean
language plpgsql security definer set search_path to public, extensions as $$
declare
  me uuid := auth.uid();
  v_slug text;
  v_user text;
begin
  if me is null then raise exception 'NOT_AUTHENTICATED'; end if;
  select slug into v_slug from public.events
  where id = p_event_id and host_profile_id = me;
  if v_slug is null then raise exception 'NOT_HOST'; end if;
  if p_image_url is not null and p_image_url !~ '^https://' then raise exception 'BAD_INPUT'; end if;

  update public.events set image_url = nullif(btrim(coalesce(p_image_url, '')), '')
  where id = p_event_id;

  -- editor şəkli staging-dədirsə → tədbir qovluğu
  if p_image_url ~ '/event-media/' then
    select coalesce(username, id::text) into v_user from public.profiles where id = me;
    if public.media_path_from_url(p_image_url, 'event-media') like v_user || '/staging-%' then
      perform public.media_queue_move('event-media',
        public.media_path_from_url(p_image_url, 'event-media'),
        'e/' || v_slug || '/bashliq.jpg');
    end if;
  end if;
  return true;
end;
$$;

create or replace function public.join_event(p_event_id text)
returns table (ok boolean, error text, awarded_xp boolean)
language plpgsql security definer set search_path to public, extensions as $$
declare
  me uuid := auth.uid();
  v_cap int;
  v_count int;
  v_approval boolean;
begin
  if me is null then raise exception 'NOT_AUTHENTICATED'; end if;

  perform 1 from public.events where id = p_event_id for update;
  select capacity, approval into v_cap, v_approval
    from public.events where id = p_event_id;
  if v_cap is null then raise exception 'NOT_FOUND'; end if;

  select count(*) into v_count from public.event_participants
  where event_id = p_event_id and status in ('JOINED', 'PENDING');
  if v_count >= v_cap then
    return query select false, 'CAP_EXCEEDED'::text, false;
    return;
  end if;
  if exists (select 1 from public.event_participants
             where event_id = p_event_id and profile_id = me
               and status in ('JOINED', 'PENDING')) then
    return query select false, 'ALREADY_JOINED'::text, false;
    return;
  end if;

  insert into public.event_participants (event_id, profile_id, status)
  values (p_event_id, me, case when v_approval then 'PENDING' else 'JOINED' end)
  on conflict (event_id, profile_id)
  do update set status = case when v_approval then 'PENDING' else 'JOINED' end;

  -- tədbir söhbətinə üzv yaz (mövcuddursa)
  insert into public.conversation_participants (conversation_id, profile_id)
  select c.id, me from public.conversations c
  where c.event_id = p_event_id
  on conflict do nothing;

  perform public.push_notification(
    (select host_profile_id from public.events where id = p_event_id),
    'EVENT_JOIN', 'Yeni iştirakçı', 'Tədbirinə yeni iştirakçı qoşuldu.');

  -- +10 (idempotent); həftədə 2 tədbir → +20
  if public.award_xp(me, 'join_event_' || p_event_id, 10, 'Tədbirə qoşuldu') then
    if (select count(distinct ep.event_id) from public.event_participants ep
        join public.events e on e.id = ep.event_id
        where ep.profile_id = me and ep.status in ('JOINED', 'PENDING')
          and e.epoch_day >= (public.az_today() - date '1970-01-01')
                        - (extract(dow from public.az_today())::int - 1)) >= 2 then
      perform public.award_xp(me, 'two_events_week_' ||
        to_char(public.az_today() - (extract(dow from public.az_today())::int - 1), 'YYYYMMDD'),
        20, 'Həftədə iki tədbir');
    end if;
    return query select true, ''::text, true;
  else
    return query select true, ''::text, false;
  end if;
end;
$$;

create or replace function public.leave_event(p_event_id text) returns boolean
language plpgsql security definer set search_path to public, extensions as $$
begin
  if auth.uid() is null then raise exception 'NOT_AUTHENTICATED'; end if;
  update public.event_participants set status = 'LEFT'
  where event_id = p_event_id and profile_id = auth.uid()
    and status in ('JOINED', 'PENDING');
  return true;
end;
$$;

create or replace function public.save_event(p_event_id text) returns boolean
language plpgsql security definer set search_path to public, extensions as $$
declare
  me uuid := auth.uid();
begin
  if me is null then raise exception 'NOT_AUTHENTICATED'; end if;
  delete from public.saved_events where profile_id = me and event_id = p_event_id;
  if not found then
    insert into public.saved_events (profile_id, event_id) values (me, p_event_id);
  end if;
  return true;
end;
$$;

create or replace function public.approve_participant(p_event_id text, p_profile_id uuid)
returns boolean
language plpgsql security definer set search_path to public, extensions as $$
begin
  if auth.uid() is null then raise exception 'NOT_AUTHENTICATED'; end if;
  update public.event_participants ep
    set status = 'JOINED'
  from public.events e
  where ep.event_id = p_event_id and ep.profile_id = p_profile_id
    and ep.status = 'PENDING'
    and e.id = p_event_id
    and (e.host_profile_id = auth.uid() or public.is_staff());
  if found then
    perform public.push_notification(p_profile_id, 'EVENT_APPROVAL',
      'İştirak təsdiqləndi', 'Tədbirə iştirakın təsdiqləndi!');
    insert into public.conversation_participants (conversation_id, profile_id)
    select c.id, p_profile_id from public.conversations c
    where c.event_id = p_event_id
    on conflict do nothing;
  end if;
  return found;
end;
$$;

-- ─────────────────────── Check-in (200 m) ────────────────────────

create or replace function public.check_in_event(
  p_event_id text, p_lat double precision, p_lng double precision)
returns table (ok boolean, error text, distance_m int, hosting_awarded boolean, invite_awarded boolean)
language plpgsql security definer set search_path to public, extensions as $$
declare
  me uuid := auth.uid();
  v_geo extensions.geography;
  v_host uuid;
  v_dist int;
  v_inviter uuid;
begin
  if me is null then raise exception 'NOT_AUTHENTICATED'; end if;

  select location_geo, host_profile_id into v_geo, v_host
    from public.events where id = p_event_id;
  if v_host is null then raise exception 'NOT_FOUND'; end if;

  if not exists (select 1 from public.event_participants
                 where event_id = p_event_id and profile_id = me
                   and status = 'JOINED') then
    return query select false, 'NOT_PARTICIPANT'::text, null::int, false, false;
    return;
  end if;

  if v_geo is not null and p_lat is not null and p_lng is not null then
    v_dist := extensions.st_distance(v_geo,
      st_setsrid(st_makepoint(p_lng, p_lat), 4326)::extensions.geography)::int;
    if v_dist > 200 then
      return query select false, 'TOO_FAR'::text, v_dist, false, false;
      return;
    end if;
  end if;

  update public.event_participants
    set checked_in_at = now()
  where event_id = p_event_id and profile_id = me and checked_in_at is null;

  -- +5 iştirak (idempotent)
  perform public.award_xp(me, 'checkin_' || p_event_id, 5, 'Tədbirdə iştirak təsdiqi');

  -- həftədə 2 təsdiqli iştirak → +20
  if (select count(distinct ep.event_id) from public.event_participants ep
      where ep.profile_id = me and ep.checked_in_at is not null
        and ep.checked_in_at >= date_trunc('week', now() at time zone 'utc' + interval '4 hours')) >= 2 then
    perform public.award_xp(me, 'two_events_week_' ||
      to_char((date_trunc('week', now() at time zone 'utc' + interval '4 hours'))::date, 'YYYYMMDD'),
      20, 'Həftədə iki tədbir');
  end if;

  -- təşkilatçı bonusu: ≥3 təsdiqli iştirakçı → +20 (idempotent)
  if me = v_host
     and (select count(*) from public.event_participants
          where event_id = p_event_id and checked_in_at is not null) >= 3 then
    perform public.award_xp(me, 'hosting_' || p_event_id, 20, 'Tədbir təşkilatı');
    return query select true, ''::text, v_dist, true, false;
    return;
  end if;

  -- dəvət edən şəxs: dəvətli İLK dəfə check-in edəndə → +30
  select inviter_id into v_inviter from public.invites
  where invitee_id = me and xp_awarded = false
  order by created_at limit 1;
  if v_inviter is not null then
    update public.invites set xp_awarded = true, first_checkin_at = now()
    where inviter_id = v_inviter and invitee_id = me;
    perform public.award_xp(v_inviter, 'invite_' || me, 30, 'Dəvətli ilk dəfə iştirak etdi');
    perform public.push_notification(v_inviter, 'SYSTEM', 'Dəvət qəbul edildi',
      'Dəvət etdiyin dostun ilk tədbirinə qatıldı — +30 coin!');
    return query select true, ''::text, v_dist, false, true;
    return;
  end if;

  return query select true, ''::text, v_dist, false, false;
end;
$$;

-- ─────────────── Fəaliyyəti bitir (venue XP) ────────────────────

create or replace function public.finish_activity(p_event_id text, p_tagged_ids uuid[])
returns table (ok boolean, organizer_xp int, tagged_xp int)
language plpgsql security definer set search_path to public, extensions as $$
declare
  me uuid := auth.uid();
  v_venue text;
  v_org int := 0;
  v_tag int := 0;
begin
  if me is null then raise exception 'NOT_AUTHENTICATED'; end if;
  select venue_id into v_venue from public.events
  where id = p_event_id and host_profile_id = me;
  if v_venue is null then
    return query select false, 0, 0;
    return;
  end if;

  perform public.grant_venue_xp_internal(me, v_venue, 50, 'finish_activity', 'finish-org-' || p_event_id);
  v_org := 50;

  if p_tagged_ids is not null then
    perform public.grant_venue_xp_internal(t, v_venue, 25, 'finish_activity',
                                            'finish-tag-' || p_event_id || '-' || t)
    from unnest(p_tagged_ids) t;
    v_tag := 25 * coalesce(array_length(p_tagged_ids, 1), 0);
  end if;

  return query select true, v_org, v_tag;
end;
$$;

create or replace function public.recommend_events()
returns table (event_id text, score int)
language sql stable security definer set search_path to public, extensions as $$
  select e.id as event_id,
         (2 * (select count(distinct c.group_title)
               from public.user_interests ui
               join public.categories c on c.slug = ui.category_slug
               where ui.profile_id = auth.uid() and c.group_title = e.category)
          + case when (select count(*) from public.event_participants ep
                       where ep.event_id = e.id and ep.status = 'JOINED')
                  < e.capacity then 1 else 0 end)::int as score
  from public.events e
  where e.epoch_day >= (public.az_today() - date '1970-01-01')
    and e.host_profile_id <> auth.uid()
    and not exists (select 1 from public.event_participants ep
                    where ep.event_id = e.id and ep.profile_id = auth.uid()
                      and ep.status in ('JOINED', 'PENDING'))
    and not exists (select 1 from public.blocks b
                    where (b.blocker_id = auth.uid() and b.blocked_id = e.host_profile_id)
                       or (b.blocker_id = e.host_profile_id and b.blocked_id = auth.uid()))
  order by score desc, e.epoch_day
  limit 3
$$;

create or replace function public.add_review(p_event_id text, p_rating int, p_body text)
returns table (ok boolean, error text, review_id text)
language plpgsql security definer set search_path to public, extensions as $$
declare
  me uuid := auth.uid();
  v_id text;
begin
  if me is null then raise exception 'NOT_AUTHENTICATED'; end if;
  if p_rating not between 1 and 5 then raise exception 'BAD_INPUT'; end if;
  if not exists (select 1 from public.event_participants
                 where event_id = p_event_id and profile_id = me
                   and checked_in_at is not null) then
    return query select false, 'NOT_CHECKED_IN'::text, ''::text;
    return;
  end if;

  insert into public.reviews (event_id, author_id, rating, body)
  values (p_event_id, me, p_rating, coalesce(p_body, ''))
  on conflict (event_id, author_id) do nothing
  returning id into v_id;

  if v_id is null then
    return query select false, 'ALREADY_REVIEWED'::text, ''::text;
    return;
  end if;

  -- rəy: +3, həftədə maks 3 (idempotent açar = tədbir)
  if (select count(*) from public.xp_events
      where profile_id = me and key like 'review_%'
        and at >= date_trunc('week', now() at time zone 'utc' + interval '4 hours')) < 3 then
    perform public.award_xp(me, 'review_' || p_event_id, 3, 'Tədbir rəyi');
  end if;

  return query select true, ''::text, v_id;
end;
$$;

-- Daxili: tədbir → iştirakçı önizləməsi (load_home üçün).
create or replace function public.events_participants_preview() returns jsonb
language sql stable security definer set search_path to public, extensions as $$
  select coalesce(jsonb_object_agg(p.event_id, jsonb_build_object(
    'count', p.cnt,
    'avatars', p.avatars
  )), '{}'::jsonb)
  from (
    select e.id as event_id,
           count(ep.profile_id) as cnt,
           (select coalesce(jsonb_agg(jsonb_build_object(
                     'id', a.id,
                     'name', coalesce(nullif(a.username, ''),
                              trim(coalesce(a.first_name, '') || ' ' || coalesce(a.last_name, ''))),
                     'avatar', public.first_photo_url(a.photo_urls))
                   order by ep2.joined_at), '[]'::jsonb)
            from (
              select profile_id, joined_at from public.event_participants
              where event_id = e.id and status in ('JOINED', 'PENDING')
              order by joined_at limit 5
            ) ep2
            join public.profiles a on a.id = ep2.profile_id) as avatars
    from public.events e
    left join public.event_participants ep on ep.event_id = e.id
      and ep.status in ('JOINED', 'PENDING')
    where e.epoch_day >= (public.az_today() - date '1970-01-01')
    group by e.id
  ) p
$$;

-- ────────────────── Assistент (scripted fallback) ─────────────────

create or replace function public.assistant_reply(p_query text) returns text
language plpgsql stable security definer set search_path to public, extensions as $$
declare
  me uuid := auth.uid();
  v_q text := lower(coalesce(p_query, ''));
  v_event record;
  v_group text;
  v_proposal jsonb;
begin
  if me is null then raise exception 'NOT_AUTHENTICATED'; end if;

  -- istifadəçinin maraq qrupları
  select coalesce(string_agg(distinct c.group_title, '|')) into v_group
  from public.user_interests ui
  join public.categories c on c.slug = ui.category_slug
  where ui.profile_id = me;

  -- gələcək tədbirlərdə açar uyğunluğu (başlıq/kateqoriya/məkan/təsvir)
  select e.* into v_event
  from public.events e
  where e.epoch_day >= (public.az_today() - date '1970-01-01')
    and e.host_profile_id <> me
    and (
      (v_group is not null and position(lower(e.category) in v_group) > 0)
      or v_q <> '' and (lower(e.title) like '%' || v_q || '%'
                        or lower(e.category) like '%' || v_q || '%'
                        or lower(coalesce(e.location, '')) like '%' || v_q || '%'
                        or lower(e.description) like '%' || v_q || '%')
    )
  order by e.epoch_day, e.event_time
  limit 1;

  if v_event.id is not null then
    select jsonb_build_object(
      'title', v_event.title,
      'category', v_event.category,
      'date', to_char(v_event.event_date, 'DD.MM.YYYY'),
      'time', v_event.event_time,
      'capacity', v_event.capacity::text,
      'location', coalesce(v_event.location, v_event.city),
      'description', left(coalesce(v_event.description, ''), 200),
      'partner', coalesce((select v.name from public.venues v where v.id = v_event.venue_id), '')
    ) into v_proposal;
    return 'Sənin üçün uyğun bir tədbir tapdım! Aşağıdakı təklifi nəzərdən keçir:'
      || chr(10) || '[TƏDBİR]' || v_proposal::text;
  end if;

  return 'Hal-hazırda bu sorğuya uyğun tədbir tapa bilmədim. '
      || '„Tədbirlər“ bölməsindən yaxınlığındakı bütün tədbirlərə baxa bilərsən, '
      || 'və ya öz tədbirini yarada bilərsən!';
end;
$$;
