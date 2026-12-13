-- ═══════════════════════════════════════════════════════════════════
-- 0111_functions_admin.sql — load_home aqreqatı, analytics, moderasiya,
-- media idarəetməsi (rewrite/orphan/retry).
-- ═══════════════════════════════════════════════════════════════════

-- ─────────────────────────── load_home ───────────────────────
-- VAHİD oxu endpoint-i (D-193): bütün ana ekran datası bir RPC-də.
-- Açar dəsti app-in parseHome parseri ilə SÖZ SÖZÜNƏ uyğundur.

create or replace function public.load_home() returns jsonb
language plpgsql stable security definer set search_path to public, extensions as $$
declare
  me uuid := auth.uid();
begin
  if me is null then raise exception 'NOT_AUTHENTICATED'; end if;

  return jsonb_build_object(
    -- adlar xəritəsi (mesaj göndərənləri + hostlar + dostlar + matchlar)
    'names', (
      select coalesce(jsonb_agg(distinct jsonb_build_object(
        'id', p.id, 'first_name', coalesce(p.first_name, ''),
        'last_name', p.last_name, 'username', p.username)), '[]'::jsonb)
      from public.profiles p
      where p.id = me
         or p.id in (select e.host_profile_id from public.events e
                     where e.id in (select ep.event_id from public.event_participants ep
                                    where ep.profile_id = me))
         or p.id in (select cp.profile_id from public.conversation_participants cp
                     where cp.conversation_id in (
                       select conversation_id from public.conversation_participants
                       where profile_id = me))
         or p.id in (select addressee_id from public.friendships where requester_id = me)
         or p.id in (select requester_id from public.friendships where addressee_id = me)
         or p.id in (select a_id from public.matches where b_id = me)
         or p.id in (select b_id from public.matches where a_id = me)
    ),
    'my_profile', (
      select jsonb_build_object(
        'id', p.id, 'first_name', coalesce(p.first_name, ''), 'last_name', p.last_name,
        'username', p.username, 'city', coalesce(p.city, ''), 'bio', p.bio,
        'xp', p.xp, 'onboarded', p.onboarded, 'photo_count', p.photo_count,
        'gender', p.gender, 'status', p.status, 'university', p.university,
        'work_field', p.work_field, 'languages', p.languages, 'goals', p.goals,
        'group_size', p.group_size, 'budget', p.budget,
        'availability', p.availability, 'photo_urls', p.photo_urls,
        'cover_image_key', p.cover_image_key, 'height_cm', p.height_cm,
        'weight_kg', p.weight_kg, 'intent_badge', p.intent_badge,
        'social_links', p.social_links)
      from public.profiles p where p.id = me
    ),
    'my_interests', (
      select coalesce(jsonb_agg(jsonb_build_object('category_slug', ui.category_slug)), '[]'::jsonb)
      from public.user_interests ui where ui.profile_id = me
    ),
    'events', (
      select coalesce(jsonb_agg(
        jsonb_build_object(
          'id', e.id, 'title', e.title, 'category', e.category, 'city', e.city,
          'location', e.location,
          'location_geo', extensions.st_asgeojson(e.location_geo)::jsonb,
          'epoch_day', e.epoch_day, 'event_time', e.event_time,
          'event_date', e.event_date, 'capacity', e.capacity,
          'description', e.description, 'price_azn', e.price_azn,
          'age_limit', e.age_limit, 'language', e.language, 'level', e.level,
          'format', e.format, 'approval', e.approval, 'recurring', e.recurring,
          'tags', e.tags, 'image', e.image, 'image_url', e.image_url,
          'media_urls', e.media_urls, 'video_url', e.video_url,
          'duration_minutes', e.duration_minutes,
          'participants', prev.cnt,
          'participant_avatars', prev.avatars,
          'host_profile_id', e.host_profile_id, 'venue_id', e.venue_id
        ) order by e.epoch_day), '[]'::jsonb)
      from public.events e
      left join lateral (
        select count(*)::int as cnt,
               coalesce((
                 select jsonb_agg(jsonb_build_object(
                   'id', a.id,
                   'name', coalesce(nullif(a.username, ''),
                         trim(coalesce(a.first_name, '') || ' ' || coalesce(a.last_name, ''))),
                   'avatar', public.first_photo_url(a.photo_urls))
                   order by ep2.joined_at nulls last)
                 from (
                   select profile_id, joined_at from public.event_participants
                   where event_id = e.id and status in ('JOINED', 'PENDING')
                   order by joined_at limit 5
                 ) ep2
                 join public.profiles a on a.id = ep2.profile_id
               ), '[]'::jsonb) as avatars
        from public.event_participants ep3
        where ep3.event_id = e.id and ep3.status in ('JOINED', 'PENDING')
      ) prev on true
      where e.epoch_day >= (public.az_today() - date '1970-01-01') - 1
        and not exists (select 1 from public.blocks b
                        where (b.blocker_id = me and b.blocked_id = e.host_profile_id)
                           or (b.blocker_id = e.host_profile_id and b.blocked_id = me))
    ),
    'partners', (
      select coalesce(jsonb_agg(jsonb_build_object(
        'id', v.id, 'name', v.name, 'category', v.category,
        'address', v.address, 'city', v.city, 'deal', v.deal, 'hours', v.hours,
        'image', v.image, 'image_url', v.image_url, 'photo_urls', v.photo_urls,
        'price_range', v.price_range, 'auto_accept', v.auto_accept,
        'rating', v.rating, 'reviews_count', v.reviews_count,
        'open_from', v.open_from, 'open_to', v.open_to,
        'discount_percent', v.discount_percent,
        'location', extensions.st_asgeojson(v.location)::jsonb,
        'xp_per_azn', v.xp_per_azn, 'max_discount_percent', v.max_discount_percent,
        'min_bill_azn', v.min_bill_azn, 'managed_by', v.managed_by
      )), '[]'::jsonb)
      from public.venues v
    ),
    'offers', (
      select coalesce(jsonb_agg(jsonb_build_object(
        'id', o.id, 'venue_id', o.venue_id, 'label', o.label,
        'percent', o.percent, 'fixed_azn', o.fixed_azn,
        'min_rank_index', o.min_rank_index, 'xp_price', o.xp_price,
        'validity_days', o.validity_days, 'auto_by_level', o.auto_by_level)
        order by o.id), '[]'::jsonb)
      from public.coupons_offers o where o.active
    ),
    'people', (
      select coalesce(jsonb_agg(jsonb_build_object(
        'id', p.id, 'first_name', coalesce(p.first_name, ''), 'last_name', p.last_name,
        'username', coalesce(p.username, ''), 'city', coalesce(p.city, ''),
        'status', p.status, 'university', p.university, 'work_field', p.work_field,
        'goals', p.goals, 'xp', p.xp, 'map_lat', p.map_lat, 'map_lng', p.map_lng,
        'cover_image_key', p.cover_image_key, 'intent_badge', p.intent_badge,
        'last_seen_min', case when p.last_seen_at is null then null
                             else floor(extract(epoch from (now() - p.last_seen_at)) / 60)::int end
      ) order by p.xp desc), '[]'::jsonb)
      from public.profiles p
      where p.id <> me and p.onboarded and p.restricted_until is null
        and p.map_visibility <> 'OFF'
        and not exists (select 1 from public.blocks b
                        where (b.blocker_id = me and b.blocked_id = p.id)
                           or (b.blocker_id = p.id and b.blocked_id = me))
    ),
    'participations', (
      select coalesce(jsonb_agg(jsonb_build_object(
        'event_id', ep.event_id, 'status', ep.status,
        'checked_in_at', case when ep.checked_in_at is null then null
                              else to_char(ep.checked_in_at, 'YYYY-MM-DD"T"HH24:MI:SS') end
      )), '[]'::jsonb)
      from public.event_participants ep where ep.profile_id = me
    ),
    'saved', (
      select coalesce(jsonb_agg(jsonb_build_object('event_id', se.event_id)), '[]'::jsonb)
      from public.saved_events se where se.profile_id = me
    ),
    'hosted', (
      select coalesce(jsonb_agg(jsonb_build_object('id', e.id)), '[]'::jsonb)
      from public.events e where e.host_profile_id = me
    ),
    'matches', (
      select coalesce(jsonb_agg(jsonb_build_object('a_id', m.a_id, 'b_id', m.b_id)), '[]'::jsonb)
      from public.matches m where m.a_id = me or m.b_id = me
    ),
    'blocks', (
      select coalesce(jsonb_agg(jsonb_build_object('blocked_id', b.blocked_id)), '[]'::jsonb)
      from public.blocks b where b.blocker_id = me
    ),
    'messages', (
      select coalesce(jsonb_agg(jsonb_build_object(
        'kind', m.kind, 'event_id', m.event_id, 'group_id', m.group_id,
        'sender_id', m.sender_id, 'recipient_id', m.recipient_id,
        'body', m.body, 'created_at', to_char(m.created_at, 'YYYY-MM-DD"T"HH24:MI:SS')
      ) order by m.created_at), '[]'::jsonb)
      from (
        select * from public.messages
        where conversation_id in (
          select conversation_id from public.conversation_participants where profile_id = me)
        order by created_at desc
        limit 100
      ) m
    ),
    'my_groups', (
      select coalesce(jsonb_agg(jsonb_build_object(
        'id', g.id, 'username', g.username, 'name', g.name,
        'bio', g.bio, 'member_count', g.member_count)), '[]'::jsonb)
      from public.groups g
      join public.group_members gm on gm.group_id = g.id
      where gm.profile_id = me
    ),
    'group_messages', (
      select coalesce(jsonb_agg(jsonb_build_object(
        'group_id', m.group_id, 'sender_id', m.sender_id, 'body', m.body
      ) order by m.created_at), '[]'::jsonb)
      from (
        select * from public.messages
        where group_id is not null
          and conversation_id in (
            select conversation_id from public.conversation_participants where profile_id = me)
        order by created_at desc
        limit 50
      ) m
    ),
    'friendships', (
      select coalesce(jsonb_agg(jsonb_build_object(
        'requester_id', f.requester_id, 'addressee_id', f.addressee_id,
        'status', f.status)), '[]'::jsonb)
      from public.friendships f
      where f.requester_id = me or f.addressee_id = me
    ),
    'notifications', (
      select coalesce(jsonb_agg(jsonb_build_object(
        'id', n.id, 'notif_type', n.notif_type, 'title', n.title, 'body', n.body,
        'read', n.read, 'created_at', to_char(n.created_at, 'YYYY-MM-DD"T"HH24:MI:SS')
      ) order by n.created_at desc), '[]'::jsonb)
      from (
        select * from public.notifications
        where profile_id = me order by created_at desc limit 50
      ) n
    ),
    'venue_xp', (
      select coalesce(jsonb_agg(jsonb_build_object(
        'venue_id', a.venue_id, 'balance', a.balance)
        order by a.venue_id), '[]'::jsonb)
      from public.venue_xp_accounts a where a.profile_id = me
    ),
    'coupons', (
      select coalesce(jsonb_agg(jsonb_build_object(
        'id', c.id, 'offer_id', c.offer_id, 'code', c.code,
        'venue_id', c.venue_id, 'venue_name', c.venue_name,
        'label', c.label, 'status', c.status,
        'expires_at', to_char(c.expires_at, 'YYYY-MM-DD"T"HH24:MI:SS'))), '[]'::jsonb)
      from public.user_coupons c where c.profile_id = me
    ),
    'reservations', (
      select coalesce(jsonb_agg(jsonb_build_object(
        'id', r.id, 'venue_id', r.venue_id, 'venue_name', r.venue_name,
        'venue_image', r.venue_image, 'resv_date', to_char(r.resv_date, 'YYYY-MM-DD'),
        'resv_time', r.resv_time, 'party', r.party, 'note', r.note,
        'qr_code', r.qr_code, 'status', r.status,
        'created_at', to_char(r.created_at, 'YYYY-MM-DD"T"HH24:MI:SS')
      ) order by r.created_at desc), '[]'::jsonb)
      from public.reservations r where r.profile_id = me
    ),
    'venue_reviews', (
      select coalesce(jsonb_agg(jsonb_build_object(
        'venue_id', vr.venue_id,
        'author_name', coalesce(nullif(p.username, ''),
             trim(coalesce(p.first_name, '') || ' ' || coalesce(p.last_name, ''))),
        'stars', vr.stars, 'body', vr.text, 'status', vr.status)), '[]'::jsonb)
      from public.venue_reviews vr
      join public.profiles p on p.id = vr.author_id
      where vr.status = 'APPROVED' or vr.author_id = me
    ),
    'venue_slots', (
      select coalesce(jsonb_agg(jsonb_build_object(
        'venue_id', vs.venue_id, 'slot_time', vs.slot_time)), '[]'::jsonb)
      from public.venue_slots vs
      where vs.slot_date >= public.az_today()
    ),
    'my_venue_reviews', (
      select coalesce(jsonb_agg(jsonb_build_object('venue_id', vr.venue_id)), '[]'::jsonb)
      from public.venue_reviews vr where vr.author_id = me
    ),
    'xp_card', (
      select jsonb_build_object(
        'nonce', n.nonce, 'fallback_code', n.fallback_code,
        'venue_id', n.venue_id,
        'expires_at', to_char(n.expires_at, 'YYYY-MM-DD"T"HH24:MI:SS'))
      from public.xp_card_nonces n
      where n.profile_id = me and n.used_at is null and n.expires_at > now()
      order by n.issued_at desc limit 1
    ),
    'swipes', (
      select coalesce(jsonb_agg(jsonb_build_object(
        'person_id', s.target_id, 'interested', s.action = 'LIKE')), '[]'::jsonb)
      from (
        select distinct on (target_id) target_id, action from public.swipes
        where swiper_id = me
          and (action = 'LIKE' or day >= current_date - 30)
        order by target_id, day desc, created_at desc
      ) s
    ),
    'ai_recommendations', (
      select coalesce(jsonb_agg(jsonb_build_object(
        'event_id', r.event_id, 'score', r.score)), '[]'::jsonb)
      from public.recommend_events() r
    )
  );
end;
$$;

-- ─────────────────── Activity log + analytics ───────────────────

create or replace function public.record_activities(p_events jsonb) returns int
language plpgsql security definer set search_path to public, extensions as $$
declare
  me uuid := auth.uid();
  v_count int := 0;
begin
  if me is null or jsonb_typeof(p_events) <> 'array' then return 0; end if;
  insert into public.activity_log (profile_id, category, action, entity_type, entity_id, meta)
  select me,
         e ->> 'category',
         e ->> 'action',
         coalesce(e ->> 'entityType', ''),
         coalesce(e ->> 'entityId', ''),
         coalesce(e -> 'props', '{}'::jsonb)
  from jsonb_array_elements(p_events) e
  where jsonb_typeof(e) = 'object';
  get diagnostics v_count = row_count;
  return v_count;
end;
$$;

create or replace function public.list_activity(
  p_limit int, p_before bigint, p_category text)
returns jsonb
language sql stable security definer set search_path to public, extensions as $$
  select coalesce((
    select jsonb_agg(jsonb_build_object(
      'id', x.id, 'category', x.category, 'action', x.action,
      'entityType', x.entity_type, 'entityId', x.entity_id,
      'created_at', to_char(x.created_at, 'YYYY-MM-DD"T"HH24:MI:SS')
    ) order by x.id desc)
    from (
      select * from public.activity_log
      where profile_id = auth.uid()
        and (p_category is null or btrim(p_category) = '' or category = p_category)
        and (p_before is null or id < p_before)
      order by id desc
      limit least(greatest(coalesce(p_limit, 50), 1), 100)
    ) x
  ), '[]'::jsonb)
$$;

create or replace function public.track_events(p_events jsonb) returns int
language plpgsql security definer set search_path to public, extensions as $$
declare
  me uuid := auth.uid();
  v_count int := 0;
begin
  if jsonb_typeof(p_events) <> 'array' then return 0; end if;
  insert into public.analytics_events
    (profile_id, session_id, event_name, screen, props, app_version)
  select coalesce(me, nullif(e ->> 'profileId', '')::uuid),
         coalesce(e ->> 'sessionId', ''),
         coalesce(e ->> 'eventName', 'unknown'),
         coalesce(e ->> 'screen', ''),
         coalesce(e -> 'props', '{}'::jsonb),
         coalesce(e ->> 'appVersion', '')
  from jsonb_array_elements(p_events) e
  where jsonb_typeof(e) = 'object' and coalesce(e ->> 'eventName', '') <> '';
  get diagnostics v_count = row_count;
  return v_count;
end;
$$;

create or replace function public.analytics_dashboard(p_days int) returns jsonb
language sql stable security definer set search_path to public, extensions as $$
  select jsonb_build_object(
    'dau', (
      select coalesce(jsonb_agg(jsonb_build_object(
        'day', to_char(d.day, 'YYYY-MM-DD'),
        'users', d.users, 'events', d.events)
        order by d.day), '[]'::jsonb)
      from (
        select date_trunc('day', created_at)::date as day,
               count(distinct profile_id)::int as users,
               count(*)::int as events
        from public.analytics_events
        where created_at > now() - (least(greatest(coalesce(p_days, 14), 1), 90) || ' days')::interval
        group by 1 order by 1
      ) d
    ),
    'top_events', (
      select coalesce(jsonb_agg(jsonb_build_object(
        'event_name', t.event_name, 'count', t.c)
        order by t.c desc), '[]'::jsonb)
      from (
        select event_name, count(*)::int as c
        from public.analytics_events
        where created_at > now() - interval '14 days'
        group by 1 order by 2 desc limit 10
      ) t
    ),
    'top_screens', (
      select coalesce(jsonb_agg(jsonb_build_object(
        'screen', t.screen, 'count', t.c)
        order by t.c desc), '[]'::jsonb)
      from (
        select screen, count(*)::int as c
        from public.analytics_events
        where created_at > now() - interval '14 days' and screen <> ''
        group by 1 order by 2 desc limit 10
      ) t
    ),
    'totals', jsonb_build_object(
      'events', (select count(*)::int from public.analytics_events
                 where created_at > now() - interval '14 days'),
      'active_users', (select count(distinct profile_id)::int from public.analytics_events
                       where created_at > now() - interval '14 days'),
      'today_users', (select count(distinct profile_id)::int from public.analytics_events
                      where created_at >= current_date),
      'ads_impressions', (select count(*)::int from public.analytics_events
                          where event_name = 'ad_impression'),
      'ads_clicks', (select count(*)::int from public.analytics_events
                     where event_name = 'ad_click'),
      'ads_rewards', (select count(*)::int from public.analytics_events
                      where event_name = 'ad_reward')
    )
  )
$$;

-- ──────────────────── Bildirişlər / report ────────────────────

create or replace function public.mark_notification_read(p_notification_id text)
returns boolean
language plpgsql security definer set search_path to public, extensions as $$
begin
  if auth.uid() is null then raise exception 'NOT_AUTHENTICATED'; end if;
  update public.notifications
    set read = true
  where id = p_notification_id and profile_id = auth.uid();
  return true;
end;
$$;

create or replace function public.mark_all_notifications_read() returns int
language plpgsql security definer set search_path to public, extensions as $$
declare
  v_count int;
begin
  if auth.uid() is null then raise exception 'NOT_AUTHENTICATED'; end if;
  update public.notifications set read = true
  where profile_id = auth.uid() and read = false;
  get diagnostics v_count = row_count;
  return v_count;
end;
$$;

create or replace function public.report(
  p_target_type text, p_target_profile_id uuid, p_reason text, p_note text)
returns table (ok boolean, error text)
language plpgsql security definer set search_path to public, extensions as $$
declare
  me uuid := auth.uid();
  v_type text := upper(coalesce(p_target_type, ''));
begin
  if me is null then raise exception 'NOT_AUTHENTICATED'; end if;
  if v_type not in ('USER', 'EVENT', 'VENUE') or p_reason is null or btrim(p_reason) = '' then
    return query select false, 'BAD_INPUT'::text;
    return;
  end if;

  insert into public.reports
    (reporter_id, target_type, target_profile_id, reason, note)
  values (me, v_type, nullif(p_target_profile_id, me::uuid), btrim(p_reason),
          left(coalesce(p_note, ''), 500));

  -- 3+ fərqli şikayətçi → avtomatik müvəqqəti məhdudiyyət (N9)
  if v_type = 'USER' and p_target_profile_id is not null then
    if (select count(distinct reporter_id) from public.reports
        where target_type = 'USER' and target_profile_id = p_target_profile_id
          and status = 'OPEN') >= 3 then
      update public.profiles
        set restricted_until = now() + interval '7 days',
            restriction_reason = 'auto-report'
      where id = p_target_profile_id and restricted_until is null;
    end if;
  end if;
  return query select true, ''::text;
end;
$$;

-- ─────────────────── Moderasiya (service-only) ───────────────────

create or replace function public.moderation_queue()
returns table (review_id text, event_id text, author_id uuid, rating int, body text,
               created_at timestamptz, status text)
language sql stable security definer set search_path to public, extensions as $$
  select r.id, r.event_id, r.author_id, r.rating, r.body, r.created_at, r.status
  from public.reviews r
  where r.status = 'PENDING'
  order by r.created_at
  limit 100
$$;

create or replace function public.moderate_review(p_review_id text, p_approve boolean)
returns jsonb
language plpgsql security definer set search_path to public, extensions as $$
declare
  v_review reviews%rowtype;
begin
  select * into v_review from public.reviews where id = p_review_id and status = 'PENDING';
  if v_review.id is null then
    return jsonb_build_object('moderated', false, 'approved', false);
  end if;

  update public.reviews
    set status = case when p_approve then 'APPROVED' else 'REJECTED' end,
        moderated_at = now()
  where id = p_review_id;

  if p_approve then
    -- təsdiqlənmiş rəylər üçün tədbir reytinqi yenilənir
    update public.events e
      set updated_at = now()
    where e.id = v_review.event_id;
    perform public.push_notification(v_review.author_id, 'SYSTEM', 'Rəy təsdiqləndi',
      'Rəyin təsdiqləndi — təşəkkürlər!');
  end if;
  return jsonb_build_object('moderated', true, 'approved', p_approve);
end;
$$;

create or replace function public.purge_expired_ecosystem() returns jsonb
language plpgsql security definer set search_path to public, extensions as $$
declare
  v_notes int;
  v_snaps int;
begin
  delete from public.user_notes where expires_at <= now();
  get diagnostics v_notes = row_count;
  delete from public.ship_shak_snaps where expires_at <= now();
  get diagnostics v_snaps = row_count;
  return jsonb_build_object('notes_purged', v_notes, 'snaps_purged', v_snaps);
end;
$$;

-- ───────────── MEDIA İDARƏETMƏSİ (service-only) ─────────────
--
-- media_rewrite_refs: köçürmədən SONRA bütün DB istinadlarını yenilə
-- (URL-lər və key-lər: {bucket}/{köhnə}/... → {bucket}/{yeni}/...).
create or replace function public.media_rewrite_refs(p_old text, p_new text)
returns int
language plpgsql security definer set search_path to public, extensions as $$
declare
  v_total int := 0;
  v int;
begin
  if p_old is null or p_new is null or p_old = '' or p_new = '' then
    raise exception 'BAD_INPUT';
  end if;

  update public.profiles
    set photo_urls = (select coalesce(jsonb_agg(
            case when jsonb_typeof(e) = 'string'
                 then to_jsonb(replace(e #>> '{}', p_old, p_new)) else e end)
          , '[]'::jsonb)
        from jsonb_array_elements(photo_urls) e)
  where photo_urls::text like '%' || p_old || '%';
  get diagnostics v = row_count; v_total := v_total + v;

  update public.profiles
    set cover_image_key = replace(cover_image_key, p_old, p_new)
  where cover_image_key like '%' || p_old || '%';
  get diagnostics v = row_count; v_total := v_total + v;

  update public.events set image_url = replace(image_url, p_old, p_new)
  where image_url like '%' || p_old || '%';
  get diagnostics v = row_count; v_total := v_total + v;

  update public.events set video_url = replace(video_url, p_old, p_new)
  where video_url like '%' || p_old || '%';
  get diagnostics v = row_count; v_total := v_total + v;

  update public.events
    set media_urls = (select coalesce(jsonb_agg(
            case when jsonb_typeof(e) = 'string'
                 then to_jsonb(replace(e #>> '{}', p_old, p_new)) else e end)
          , '[]'::jsonb)
        from jsonb_array_elements(media_urls) e)
  where media_urls::text like '%' || p_old || '%';
  get diagnostics v = row_count; v_total := v_total + v;

  update public.ship_shak_snaps
    set media_url = replace(media_url, p_old, p_new)
  where media_url like '%' || p_old || '%';
  get diagnostics v = row_count; v_total := v_total + v;

  update public.ship_shak_snaps
    set sender_avatar = replace(sender_avatar, p_old, p_new)
  where sender_avatar like '%' || p_old || '%';
  get diagnostics v = row_count; v_total := v_total + v;

  update public.user_notes
    set user_avatar = replace(user_avatar, p_old, p_new)
  where user_avatar like '%' || p_old || '%';
  get diagnostics v = row_count; v_total := v_total + v;

  update public.community_posts
    set media_urls = (select coalesce(jsonb_agg(
            case when jsonb_typeof(e) = 'string'
                 then to_jsonb(replace(e #>> '{}', p_old, p_new)) else e end)
          , '[]'::jsonb)
        from jsonb_array_elements(media_urls) e)
  where media_urls::text like '%' || p_old || '%';
  get diagnostics v = row_count; v_total := v_total + v;

  return v_total;
end;
$$;

-- Orphan scan: storage obyektləri ki, heç bir DB istinadında yoxdur.
-- (Yalnız SİYAHI — silmə ayrıca, seçici şəkildə admin tərəfindən.)
create or replace function public.media_orphans_scan() returns jsonb
language sql stable security definer set search_path to public, extensions as $$
  select coalesce(jsonb_agg(jsonb_build_object(
    'bucket', o.bucket_id, 'name', o.name, 'created_at',
    to_char(o.created_at, 'YYYY-MM-DD"T"HH24:MI:SS')
  ) order by o.created_at desc), '[]'::jsonb)
  from (
    select so.bucket_id, so.name, so.created_at
    from storage.objects so
    where so.bucket_id in ('avatars', 'covers', 'event-media', 'snaps', 'posts')
      and so.created_at < now() - interval '7 days'
      and not exists (
        select 1 from public.profiles p
        where so.name like '%' || p.id::text || '/%'
           or (p.username is not null and so.name like '%' || p.username || '/%'))
      and not exists (
        select 1 from public.events e
        where so.name like '%e/' || e.slug || '/%')
    order by so.created_at desc
    limit 500
  ) o
$$;

create or replace function public.media_retry_move(p_id bigint) returns boolean
language plpgsql security definer set search_path to public, extensions as $$
begin
  update public.media_moves
    set status = 'PENDING', last_error = '', attempts = 0
  where id = p_id and status = 'FAILED';
  return found;
end;
$$;

create or replace function public.media_move_status() returns jsonb
language sql stable security definer set search_path to public, extensions as $$
  select jsonb_build_object(
    'pending', (select count(*) from public.media_moves where status = 'PENDING'),
    'running', (select count(*) from public.media_moves where status = 'RUNNING'),
    'done', (select count(*) from public.media_moves where status = 'DONE'),
    'failed', (select count(*) from public.media_moves where status = 'FAILED'),
    'recent', (
      select coalesce(jsonb_agg(jsonb_build_object(
        'id', m.id, 'bucket', m.bucket, 'kind', m.kind,
        'old_path', m.old_path, 'new_path', m.new_path,
        'status', m.status, 'attempts', m.attempts,
        'last_error', m.last_error
      ) order by m.id desc), '[]'::jsonb)
      from (select * from public.media_moves order by id desc limit 50) m
    )
  )
$$;
