-- ════════════════════════════════════════════════════════════════════
-- QOSHUL V2.0 — 0037: ADDIM 5 — TƏDBİR VİTRİNİ DATA DƏSTƏYİ
-- (docs/QOSHUL_V2_MASTER_SPEC.md, Addım 5/8)
--
--   1) events.duration_minutes — tədbirin müddəti (3-lü məlumat
--      kartının „Müddət“ hüceyrəsi; default 60 dəqiqə).
--   2) create_event: +p_duration_minutes.
--   3) load_home: events siyahısına duration_minutes + iştirakçı
--      önizləməsi (ilk 3 avatar URL + ümumi say) — kartdakı canlı
--      „7/26 yer“ + „+3“ avatar stack üçün (əlavə RPC round-trip YOX).
--   4) events_participants_preview() — refresh zamanı tam xəritə
--      (event_id → {count, avatars[]}) üçün ayrıca RPC.
-- ════════════════════════════════════════════════════════════════════
BEGIN;

DO $$
BEGIN
    IF current_user <> 'supabase_admin' THEN
        IF pg_has_role('supabase_admin', 'MEMBER') THEN
            PERFORM set_config('role', 'supabase_admin', true);
        ELSE
            RAISE EXCEPTION '0037: the migration role "%" is not a member of supabase_admin', current_user;
        END IF;
    END IF;
END $$;

-- ── 1) events.duration_minutes ─────────────────────────────────────
ALTER TABLE public.events
    ADD COLUMN IF NOT EXISTS duration_minutes integer;

COMMENT ON COLUMN public.events.duration_minutes IS
    'V2 (Addım 5): tədbirin müddəti (dəqiqə); NULL = default 60';

-- ── 2) create_event: +p_duration_minutes ───────────────────────────
CREATE OR REPLACE FUNCTION public.create_event(p_title text, p_category text, p_city text, p_location text, p_event_date date, p_event_time text, p_capacity integer, p_description text, p_price_azn integer, p_age_limit text, p_language text, p_level text, p_format text, p_approval boolean, p_recurring text, p_tags jsonb, p_lat double precision, p_lng double precision, p_venue_id text, p_image text, p_media_urls jsonb, p_video_url text, p_duration_minutes integer)
 RETURNS text
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO 'public', 'api', 'extensions'
AS $function$
declare
    me uuid := auth.uid();
    new_id text;
    v_media jsonb;
begin
    if me is null then raise exception 'NOT_AUTHENTICATED'; end if;
    if p_capacity < 2 or p_capacity > 100 then
        raise exception 'INVALID_INPUT: capacity 2-100';
    end if;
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
    new_id := 'evt' || substr(replace(gen_random_uuid()::text, '-', ''), 1, 10);
    insert into events (
        id, title, category, city, location, location_geo,
        epoch_day, event_time, event_date, capacity, description,
        price_azn, age_limit, language, level, format, approval, recurring,
        image, host_profile_id, venue_id, media_urls, video_url, duration_minutes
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
        case when p_duration_minutes between 15 and 1440 then p_duration_minutes else null end
    );
    return new_id;
end;
$function$
;

-- ── 3) load_home: duration + iştirakçı önizləməsi events-də ──────────
CREATE OR REPLACE FUNCTION public.load_home()
 RETURNS jsonb
 LANGUAGE sql
 STABLE
 SET search_path TO 'public', 'api', 'extensions'
AS $function$
  select jsonb_build_object(
    'events', (
      select coalesce(jsonb_agg(t), '[]'::jsonb) from (
        select e.id, e.title, e.category, e.city, e.location,
               extensions.st_asgeojson(e.location_geo)::jsonb as location_geo,
               e.epoch_day, e.event_time, e.event_date, e.capacity, e.description,
               e.price_azn, e.age_limit, e.language, e.level, e.format, e.approval,
               e.recurring, e.tags, e.image, e.image_url, e.media_urls, e.video_url,
               e.duration_minutes,
               (select count(*)::int from public.event_participants ep
                 where ep.event_id = e.id and ep.status = 'JOINED') as participants,
               coalesce((
                 select jsonb_agg(x) from (
                   select p.id, (p.first_name || ' ' || p.last_name) as name,
                          coalesce(p.photo_urls, '[]'::jsonb) -> 0 ->> 0 as avatar
                     from public.event_participants ep2
                     join public.profiles p on p.id = ep2.profile_id
                    where ep2.event_id = e.id and ep2.status = 'JOINED'
                    order by ep2.joined_at asc limit 3
                 ) x
               ), '[]'::jsonb) as participant_avatars,
               e.host_profile_id, e.venue_id
        from public.events e
        where e.epoch_day >= ((extract(epoch from now()) / 86400)::bigint - 30)
      ) t
    ),
    -- qalan bütün bloklar 0035/0018-in son yükləməsindən DƏYİŞMƏZ --
    'names', (
      select coalesce(jsonb_agg(t), '[]'::jsonb) from (
        select p.id, p.first_name, p.last_name, coalesce(p.username, '') as username
          from public.profiles p
         where p.id = auth.uid()
            or p.id in (
              select e.host_profile_id from public.events e
               where e.epoch_day >= ((extract(epoch from now()) / 86400)::bigint - 30)
            )
            or p.id in (
              select m.sender_id from public.messages m
               where m.sender_id = auth.uid()
                  or m.recipient_id = auth.uid()
                  or (m.kind = 'EVENT' and m.event_id in (
                        select ep.event_id from public.event_participants ep
                         where ep.profile_id = auth.uid()
                           and ep.status = 'JOINED'))
                  or (m.kind = 'GROUP' and m.group_id in (
                        select gm.group_id from public.group_members gm
                         where gm.profile_id = auth.uid()))
            )
      ) t
    ),
    'my_profile', (
      select to_jsonb(t) from (
        select id, first_name, last_name, username, city, bio, xp, onboarded,
               photo_count, gender, status, university, work_field,
               languages, goals, group_size, budget, availability,
               photo_urls, cover_image_key,
               height_cm, weight_kg,
               intent_badge, social_links,
               deletion_scheduled_at
        from public.profiles where id = auth.uid()
      ) t
    ),
    'my_interests', (
      select coalesce(jsonb_agg(t), '[]'::jsonb) from (
        select category_slug from public.user_interests
      ) t
    ),
    'partners', (
      select coalesce(jsonb_agg(t), '[]'::jsonb) from (
        select id, name, category, address, city, deal, hours, image,
               image_url, price_range, auto_accept, rating, reviews_count,
               open_from, open_to, discount_percent,
               extensions.st_asgeojson(location)::jsonb as location,
               xp_per_azn, max_discount_percent, min_bill_azn
        from public.venues
      ) t
    ),
    'offers', (
      select coalesce(jsonb_agg(t), '[]'::jsonb) from (
        select id, venue_id, label, percent, fixed_azn, min_rank_index,
               xp_price, validity_days, auto_by_level
        from public.coupons_offers
      ) t
    ),
    'people', (
      select coalesce(jsonb_agg(t), '[]'::jsonb) from (
        select id, first_name, last_name, city, status, university,
               work_field, goals, xp, map_lat, map_lng, cover_image_key,
               intent_badge,
               coalesce(username, '') as username
        from public.profile_cards
      ) t
    ),
    'participations', (
      select coalesce(jsonb_agg(t), '[]'::jsonb) from (
        select event_id, status, checked_in_at from public.event_participants
      ) t
    ),
    'saved', (
      select coalesce(jsonb_agg(t), '[]'::jsonb) from (
        select event_id from public.saved_events
      ) t
    ),
    'hosted', (
      select coalesce(jsonb_agg(t), '[]'::jsonb) from (
        select id from public.events where host_profile_id = auth.uid()
      ) t
    ),
    'matches', (
      select coalesce(jsonb_agg(t), '[]'::jsonb) from (
        select a_id, b_id from public.matches
      ) t
    ),
    'blocks', (
      select coalesce(jsonb_agg(t), '[]'::jsonb) from (
        select blocked_id from public.blocks
      ) t
    ),
    'messages', (
      select coalesce(jsonb_agg(to_jsonb(t)), '[]'::jsonb) from (
        select id, kind, event_id, sender_id, recipient_id, body, created_at
        from (
          select * from public.messages
          order by created_at desc limit 400
        ) recent order by created_at asc
      ) t
    ),
    'group_messages', (
      select coalesce(jsonb_agg(to_jsonb(t)), '[]'::jsonb) from (
        select id, group_id, sender_id, body, created_at
        from (
          select * from public.messages
          where kind = 'GROUP'
          order by created_at desc limit 400
        ) recent order by created_at asc
      ) t
    ),
    'my_groups', (
      select coalesce(jsonb_agg(t), '[]'::jsonb) from (
        select g.id, g.username, g.name, g.bio, g.member_count, g.city
        from public.groups g
        where exists (
          select 1 from public.group_members gm
          where gm.group_id = g.id and gm.profile_id = auth.uid()
        )
        order by g.created_at asc
      ) t
    ),
    'friendships', (
      select coalesce(jsonb_agg(t), '[]'::jsonb) from (
        select requester_id, addressee_id, status from public.friendships
      ) t
    ),
    'notifications', (
      select coalesce(jsonb_agg(t), '[]'::jsonb) from (
        select id, notif_type, title, body, read, created_at
        from (
          select * from public.notifications
          order by created_at desc limit 50
        ) recent order by created_at desc
      ) t
    ),
    'venue_xp', (
      select coalesce(jsonb_agg(t), '[]'::jsonb) from (
        select venue_id, balance from public.venue_xp_accounts
      ) t
    ),
    'coupons', (
      select coalesce(jsonb_agg(t), '[]'::jsonb) from (
        select id, offer_id, code, venue_id, venue_name, label, status,
               expires_at, purchased_at, used_at
        from public.user_coupons
      ) t
    ),
    'reservations', (
      select coalesce(jsonb_agg(t), '[]'::jsonb) from (
        select id, venue_id, venue_name, venue_image, resv_date, resv_time,
               party, note, qr_code, status, created_at
        from (
          select * from public.reservations
          order by created_at desc limit 50
        ) recent order by created_at desc
      ) t
    ),
    'venue_reviews', (
      select coalesce(jsonb_agg(t), '[]'::jsonb) from (
        select venue_id, author_name, stars, body, status
        from public.venue_reviews_public
      ) t
    ),
    'venue_slots', (
      select coalesce(jsonb_agg(t), '[]'::jsonb) from (
        select venue_id, slot_time, capacity from public.venue_slots
      ) t
    ),
    'my_venue_reviews', (
      select coalesce(jsonb_agg(t), '[]'::jsonb) from (
        select venue_id from public.venue_reviews
      ) t
    ),
    'xp_card', (
      select to_jsonb(t) from (
        select nonce, fallback_code, venue_id, expires_at
        from public.xp_card_nonces
        where used_at is null and expires_at > now()
        order by issued_at desc limit 1
      ) t
    ),
    'swipes', (
      select coalesce(jsonb_agg(t), '[]'::jsonb) from (
        select person_id, interested from public.read_swipes()
      ) t
    ),
    'ai_recommendations', (
      select coalesce(jsonb_agg(t), '[]'::jsonb) from (
        select event_id, score from public.recommend_events()
      ) t
    )
  );
$function$
;

-- ── 4) events_participants_preview() — ayrıca xəritə RPC ──────────
CREATE OR REPLACE FUNCTION public.events_participants_preview()
 RETURNS jsonb
 LANGUAGE sql
 STABLE SECURITY DEFINER
 SET search_path TO 'public', 'api', 'extensions'
AS $function$
  select coalesce(jsonb_agg(to_jsonb(t)), '[]'::jsonb) from (
    select e.id as event_id,
           (select count(*)::int from public.event_participants ep
             where ep.event_id = e.id and ep.status = 'JOINED') as participants,
           coalesce((
             select jsonb_agg(x) from (
               select p.id, (p.first_name || ' ' || p.last_name) as name,
                      coalesce(p.photo_urls, '[]'::jsonb) -> 0 ->> 0 as avatar
                 from public.event_participants ep2
                 join public.profiles p on p.id = ep2.profile_id
                where ep2.event_id = e.id and ep2.status = 'JOINED'
                order by ep2.joined_at asc limit 5
             ) x
           ), '[]'::jsonb) as avatars
      from public.events e
     where e.epoch_day >= ((extract(epoch from now()) / 86400)::bigint - 30)
       and exists (
         select 1 from public.event_participants ep3
          where ep3.event_id = e.id and ep3.status = 'JOINED'
       )
  ) t
$function$;

REVOKE ALL ON FUNCTION public.events_participants_preview() FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.events_participants_preview() TO authenticated;

COMMIT;

NOTIFY pgrst, 'reload schema';
