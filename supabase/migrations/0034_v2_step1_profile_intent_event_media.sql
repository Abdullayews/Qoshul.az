-- ════════════════════════════════════════════════════════════════════
-- QOSHUL V2.0 — 0034: ADDIM 1 — Profil Məqsəd Nişanı, sosial linklər
-- və tədbir mediası (docs/QOSHUL_V2_MASTER_SPEC.md, Addım 1)
--
--   1) profiles.intent_badge — profil şəklinin üstündəki „Məqsəd Nişanı“
--      („Dostluq üçün buradayam“, „Tədbir axtarıram“, „Səyahət yoldaşı
--      axtarıram“); CHECK ilə 3 dəyərə bağlanır.
--   2) profiles.social_links — {instagram, tiktok, telegram} jsonb; profil
--      vitrinində Boy/Çəki əvəzinə kliklənə bilən sosial linklər.
--   3) events.media_urls / events.video_url — tədbir detal səhifəsinin
--      media karuseli (foto + qısa video) üçün saxlanc.
--   4) save_profile: +p_intent_badge / p_social_links.
--   5) create_event: +p_media_urls / p_video_url (karusel „Birlikdə yeni
--      plan quraq“ formasından dolur).
--   6) profile_cards görünüşü + yeni sütunlar; load_home yenilənir.
--   7) Storage bucket „event-media“ (tədbir foto/video, öz qovluğuna yazma).
--
-- Bütün fayl bir tranzaksiyada icra olunur və təkrar işlədilə bilər.
-- ════════════════════════════════════════════════════════════════════
BEGIN;

-- 0031/0033 ilə eyni rol keçidi: obyektlərin sahibi kimi işlə.
DO $$
BEGIN
    IF current_user <> 'supabase_admin' THEN
        IF pg_has_role('supabase_admin', 'MEMBER') THEN
            PERFORM set_config('role', 'supabase_admin', true);
        ELSE
            RAISE EXCEPTION '0034: the migration role "%" is not a member of supabase_admin; run this file as supabase_admin', current_user;
        END IF;
    END IF;
END $$;

-- ── 1) profiles: Məqsəd Nişanı + sosial linklər ────────────────────
ALTER TABLE public.profiles
    ADD COLUMN IF NOT EXISTS intent_badge text,
    ADD COLUMN IF NOT EXISTS social_links jsonb NOT NULL DEFAULT '{}'::jsonb;

ALTER TABLE public.profiles DROP CONSTRAINT IF EXISTS profiles_intent_badge_chk;
ALTER TABLE public.profiles
    ADD CONSTRAINT profiles_intent_badge_chk CHECK (
        intent_badge IS NULL OR intent_badge IN (
            'Dostluq üçün buradayam',
            'Tədbir axtarıram',
            'Səyahət yoldaşı axtarıram'
        )
    );

COMMENT ON COLUMN public.profiles.intent_badge IS
    'V2 Məqsəd Nişanı: profil şəklinin üstündəki niyyət etiketi; NULL = seçilməyib';
COMMENT ON COLUMN public.profiles.social_links IS
    'V2 sosial linklər {instagram, tiktok, telegram} — Boy/Çəki vitrin əvəzi';

-- ── 2) events: media karuseli (foto + qısa video) ──────────────────
ALTER TABLE public.events
    ADD COLUMN IF NOT EXISTS media_urls jsonb NOT NULL DEFAULT '[]'::jsonb,
    ADD COLUMN IF NOT EXISTS video_url text;

COMMENT ON COLUMN public.events.media_urls IS
    'V2 media karusel fotoları (storage public URL massivi; maks. 6)';
COMMENT ON COLUMN public.events.video_url IS
    'V2 karusel üçün qısa video (storage public URL); NULL = video yoxdur';

-- ── 3) save_profile: +p_intent_badge / p_social_links ─────────────
CREATE OR REPLACE FUNCTION public.save_profile(jsonb)
 RETURNS boolean
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO 'public', 'api', 'extensions'
AS $function$
declare
    p_payload jsonb := $1;
    me uuid := auth.uid();
    v_username text;
    v_base text;
    v_fn text;
    v_ln text;
    v_serial int := 0;
    p_first_name text := nullif(p_payload ->> 'p_first_name', '')::text;
    p_last_name text := nullif(p_payload ->> 'p_last_name', '')::text;
    p_birth_date date := nullif(p_payload ->> 'p_birth_date', '')::date;
    p_gender text := nullif(p_payload ->> 'p_gender', '')::text;
    p_bio text := nullif(p_payload ->> 'p_bio', '')::text;
    p_photo_count integer := nullif(p_payload ->> 'p_photo_count', '')::integer;
    p_city text := nullif(p_payload ->> 'p_city', '')::text;
    p_status text := nullif(p_payload ->> 'p_status', '')::text;
    p_university text := nullif(p_payload ->> 'p_university', '')::text;
    p_work_field text := nullif(p_payload ->> 'p_work_field', '')::text;
    p_languages jsonb := case when jsonb_typeof(p_payload -> 'p_languages') = 'array'
                     then p_payload -> 'p_languages' end;
    p_goals jsonb := case when jsonb_typeof(p_payload -> 'p_goals') = 'array'
                     then p_payload -> 'p_goals' end;
    p_personality jsonb := case when jsonb_typeof(p_payload -> 'p_personality') = 'object'
                     then p_payload -> 'p_personality' end;
    p_availability jsonb := case when jsonb_typeof(p_payload -> 'p_availability') = 'array'
                     then p_payload -> 'p_availability' end;
    p_group_size text := nullif(p_payload ->> 'p_group_size', '')::text;
    p_budget text := nullif(p_payload ->> 'p_budget', '')::text;
    p_onboarded boolean := nullif(p_payload ->> 'p_onboarded', '')::boolean;
    p_profile_completed boolean := nullif(p_payload ->> 'p_profile_completed', '')::boolean;
    p_interests jsonb := case when jsonb_typeof(p_payload -> 'p_interests') = 'array'
                     then p_payload -> 'p_interests' end;
    p_cover_image_key text := nullif(p_payload ->> 'p_cover_image_key', '')::text;
    p_username text := nullif(p_payload ->> 'p_username', '')::text;
    p_height_raw text := p_payload ->> 'p_height_cm';
    p_weight_raw text := p_payload ->> 'p_weight_kg';
    p_height_cm integer := case
        when p_height_raw ~ '^\d{1,3}$' then least(greatest(p_height_raw::integer, 120), 250)
        else null
    end;
    p_height_set boolean := p_height_raw ~ '^\d{1,3}$';
    p_weight_kg integer := case
        when p_weight_raw ~ '^\d{1,3}$' then least(greatest(p_weight_raw::integer, 30), 300)
        else null
    end;
    p_weight_set boolean := p_weight_raw ~ '^\d{1,3}$';
    -- V2: Məqsəd Nişanı — açar YOXDURSA (null) = dəyişməz; boş string =
    -- AÇIQ silmə; yalnız 3 icazəli dəyərdən biri qəbul olunur.
    p_intent_raw text := p_payload ->> 'p_intent_badge';
    p_intent_badge text := case
        when p_intent_raw is null then null
        when p_intent_raw in ('Dostluq üçün buradayam', 'Tədbir axtarıram',
                              'Səyahət yoldaşı axtarıram') then p_intent_raw
        else null
    end;
    -- V2: sosial linklər — yalnız 'object' keçir; hər dəyər 120 simvola
    -- kəsilir; icazəli açarlar: instagram, tiktok, telegram. Açar VARSA
    -- (JSON null deyil) həmişə yazılır — bütün dəyərlər boş olarsa bu
    -- „təmizlə“ deməkdir.
    p_social jsonb := case when jsonb_typeof(p_payload -> 'p_social_links') = 'object'
                     then p_payload -> 'p_social_links' end;
    v_social jsonb;
begin
    if me is null then
        raise exception 'NOT_AUTHENTICATED';
    end if;

    if p_username is not null then
        v_username := lower(btrim(p_username));
        if v_username !~ '^[a-z0-9]([a-z0-9.]{0,28}[a-z0-9])?$' then
            raise exception 'USERNAME_FORMAT';
        end if;
        if exists (
            select 1 from public.profiles
            where username = v_username and id <> me
        ) then
            raise exception 'USERNAME_MESGUL';
        end if;
    end if;

    -- V2: sosial linklər — icazəli açarlar + uzunluq kəsiyi (səssiz).
    if p_social is not null then
        select jsonb_strip_nulls(jsonb_build_object(
            'instagram', nullif(left(btrim(coalesce(p_social ->> 'instagram', '')), 120), ''),
            'tiktok',    nullif(left(btrim(coalesce(p_social ->> 'tiktok', '')), 120), ''),
            'telegram',  nullif(left(btrim(coalesce(p_social ->> 'telegram', '')), 120), '')
        )) into v_social;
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
        onboarded     = onboarded or coalesce(p_onboarded, false),
        profile_completed = profile_completed or coalesce(p_profile_completed, false),
        cover_image_key = case
                            when p_cover_image_key is null then cover_image_key
                            when btrim(p_cover_image_key) = '' then null
                            else btrim(p_cover_image_key)
                        end,
        username      = coalesce(v_username, username),
        height_cm     = case
                            when p_height_raw is null then height_cm
                            else p_height_cm
                        end,
        weight_kg     = case
                            when p_weight_raw is null then weight_kg
                            else p_weight_kg
                        end,
        intent_badge  = case
                            when p_intent_raw is null then intent_badge
                            else p_intent_badge
                        end,
        social_links  = coalesce(v_social, social_links),
        updated_at    = now()
    where id = me;

    if p_height_set and p_weight_set then
        perform public.award_xp(me, 'body-info', 15, 'Şəxsi məlumatlar dolduruldu');
    end if;

    if p_interests is not null then
        delete from public.user_interests where profile_id = me;
        insert into public.user_interests (profile_id, category_slug)
        select me, slug
        from jsonb_array_elements_text(p_interests) as t(slug)
        on conflict do nothing;
    end if;

    if not exists (select 1 from public.profiles where id = me and username is not null) then
        select first_name, last_name into v_fn, v_ln
          from public.profiles where id = me;
        v_base := btrim(regexp_replace(translate(
            lower(coalesce(v_fn, '') || '.' || coalesce(v_ln, '')),
            'ƏəÖöÜüÇçŞşĞğ', 'eeoouuccssgg'), '[^a-z0-9.]', '', 'g'), '.');
        if char_length(v_base) >= 3 and char_length(v_base) <= 30 then
            loop
                begin
                    update public.profiles
                      set username = case
                          when v_serial = 0 then v_base
                          else left(v_base, 29 - length(v_serial::text)) || v_serial::text
                      end
                      where id = me and username is null;
                    exit;
                exception when unique_violation then
                    v_serial := v_serial + 1;
                    if v_serial > 50 then exit; end if;
                end;
            end loop;
        end if;
    end if;

    return true;
end $function$
;

-- ── 4) create_event: +p_media_urls / p_video_url ───────────────────
CREATE OR REPLACE FUNCTION public.create_event(p_title text, p_category text, p_city text, p_location text, p_event_date date, p_event_time text, p_capacity integer, p_description text, p_price_azn integer, p_age_limit text, p_language text, p_level text, p_format text, p_approval boolean, p_recurring text, p_tags jsonb, p_lat double precision, p_lng double precision, p_venue_id text, p_image text, p_media_urls jsonb, p_video_url text)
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
    new_id := 'evt' || substr(replace(gen_random_uuid()::text, '-', ''), 1, 10);
    insert into events (
        id, title, category, city, location, location_geo,
        epoch_day, event_time, event_date, capacity, description,
        price_azn, age_limit, language, level, format, approval, recurring,
        image, host_profile_id, venue_id, media_urls, video_url
    ) values (
        new_id, p_title, p_category, p_city, p_location,
        case when p_lat is not null and p_lng is not null
            then st_setsrid(st_makepoint(p_lng, p_lat), 4326)::geography end,
        (extract(epoch from p_event_date) / 86400)::integer,
        p_event_time, p_event_date, p_capacity, p_description,
        p_price_azn, coalesce(p_age_limit, 'Hamı üçün'), coalesce(p_language, 'Azərbaycan dili'),
        coalesce(p_level, 'Hamı üçün'), p_format, p_approval, p_recurring,
        p_image, me, p_venue_id, v_media,
        case when coalesce(p_video_url, '') ~ '^https?://' then p_video_url else null end
    );
    return new_id;
end;
$function$
;

-- ── 5) profile_cards görünüşü: yeni sütunlar ───────────────────────
CREATE OR REPLACE VIEW public.profile_cards WITH (security_invoker = 'true') AS
SELECT id,
    coalesce(username, ''::text) AS username,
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
    app_role,
    onboarded,
    created_at,
    cover_image_key,
    map_lat,
    map_lng,
    intent_badge,
    social_links
   FROM public.profiles p;

-- Yeni sütunlar API rolları üçün açılır (0033 sütun-səviyyəli qrantı).
GRANT SELECT (intent_badge, social_links) ON public.profiles TO authenticated;

-- ── 6) load_home: media karuseli + profil yeni sahələri ────────────
CREATE OR REPLACE FUNCTION public.load_home()
 RETURNS jsonb
 LANGUAGE sql
 STABLE
 SET search_path TO 'public', 'api', 'extensions'
AS $function$
  select jsonb_build_object(
    -- tədbirlər: keçmiş 30 gün + bütün gələcək (payload azalır, tarixçə qalır)
    'events', (
      select coalesce(jsonb_agg(t), '[]'::jsonb) from (
        select id, title, category, city, location,
               extensions.st_asgeojson(location_geo)::jsonb as location_geo,
               epoch_day, event_time, event_date, capacity, description,
               price_azn, age_limit, language, level, format, approval,
               recurring, tags, image, image_url, media_urls, video_url,
               host_profile_id, venue_id
        from public.events
        where epoch_day >= ((extract(epoch from now()) / 86400)::bigint - 30)
      ) t
    ),
    -- sender/host adları xəritəsi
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
    -- mənim profilim (RLS: yalnız öz sətrim)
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
    -- məkanlar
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
    -- təkliflər
    'offers', (
      select coalesce(jsonb_agg(t), '[]'::jsonb) from (
        select id, venue_id, label, percent, fixed_azn, min_rank_index,
               xp_price, validity_days, auto_by_level
        from public.coupons_offers
      ) t
    ),
    -- kəşf kartları
    'people', (
      select coalesce(jsonb_agg(t), '[]'::jsonb) from (
        select id, first_name, last_name, city, status, university,
               work_field, goals, xp, map_lat, map_lng, cover_image_key,
               intent_badge,
               coalesce(username, '') as username
        from public.profile_cards
      ) t
    ),
    -- iştiraklarım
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
    -- təşkil etdiyim tədbirlər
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
    -- mesajlar: son 400
    'messages', (
      select coalesce(jsonb_agg(to_jsonb(t)), '[]'::jsonb) from (
        select id, kind, event_id, sender_id, recipient_id, body, created_at
        from (
          select * from public.messages
          order by created_at desc limit 400
        ) recent order by created_at asc
      ) t
    ),
    -- qrup mesajları: son 400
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
    -- mənim qruplarım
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
    -- dostluqlar
    'friendships', (
      select coalesce(jsonb_agg(t), '[]'::jsonb) from (
        select requester_id, addressee_id, status from public.friendships
      ) t
    ),
    -- bildirişlər: son 50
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

-- ── 7) Storage bucket „event-media“ — tədbir foto/video yükləmə ────
INSERT INTO storage.buckets (id, name, public, file_size_limit, allowed_mime_types)
VALUES ('event-media', 'event-media', true, 52428800,
        '{"image/jpeg","image/png","image/webp","video/mp4"}')
ON CONFLICT (id) DO UPDATE
    SET public = true,
        file_size_limit = 52428800,
        allowed_mime_types = '{"image/jpeg","image/png","image/webp","video/mp4"}';

DROP POLICY IF EXISTS event_media_own_folder ON storage.objects;
CREATE POLICY event_media_own_folder ON storage.objects
    FOR INSERT TO authenticated
    WITH CHECK (
        bucket_id = 'event-media'
        and (storage.foldername(name))[1] = auth.uid()::text
    );

COMMIT;

NOTIFY pgrst, 'reload schema';
