-- ══════════════════════════════════════════════════════════════════
-- 0007: Tək-jsonb RPC + username birinci dərəcəli ad (2026-11-29)
--
-- PROBLEM: köhnə APK (≤0.71) fn_save_profile-ə QISMEN açar dəsti göndərir
-- (null açarları atır). Yeni təməldə DEFAULT arqument olmadığından
-- PostgREST həmin alt dəsti heç bir funksiya imzasına uyğunlaşdıra
-- bilmir → PGRST202 (xəta mesajında açarları ƏLİFBA ilə göstərir —
-- „fn_save_profile(p_availability, p_bio, p_birth_date…)“).
--
-- HƏLL (PostgREST „single unnamed json parameter“ qaydası): funksiya
-- YALNIZ bir jsonb parametr qəbul edir — body TAM olaraq həmin parametrə
-- düşür, istənilən açar alt dəsti işləyir. Açar yoxdursa NULL = saxla.
--
-- KÖHNƏ APK UYUMLULUĞU: tək jsonb → həm qismən, həm tam payload OK.
-- ══════════════════════════════════════════════════════════════════

-- ── 1. fn_save_profile: tək jsonb (ADSIZ parametr — PostgREST fallback qaydası) ──
DROP FUNCTION IF EXISTS public.fn_save_profile(p_first_name text, p_last_name text, p_birth_date date, p_gender text, p_bio text, p_photo_count integer, p_city text, p_status text, p_university text, p_work_field text, p_languages jsonb, p_goals jsonb, p_personality jsonb, p_availability jsonb, p_group_size text, p_budget text, p_onboarded boolean, p_profile_completed boolean, p_interests jsonb, p_cover_image_key text, p_username text);
DROP FUNCTION IF EXISTS public.fn_save_profile(jsonb);

CREATE OR REPLACE FUNCTION public.fn_save_profile(jsonb) RETURNS boolean
    LANGUAGE plpgsql SECURITY DEFINER
    SET search_path TO 'public', 'api', 'extensions'
    AS $_$
declare
    p_payload jsonb := $1;
    me uuid := auth.uid();
    v_username text;
    v_base text;
    v_fn text;
    v_ln text;
    v_serial int := 0;
    -- PostgREST „single unnamed json parameter“ kontraktı (0007):
    -- gələn body TAM bu parametrə düşür. Açar YOXDURSA NULL — yəni
    -- „dəyişmə“ semantikası (coalesce ilə mövcud saxlanılır). NƏticə:
    -- köhnə APK (qismən açar) və yeni APK (tam açar) HƏR İKİSİ işləyir.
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
    p_languages jsonb := p_payload -> 'p_languages';
    p_goals jsonb := p_payload -> 'p_goals';
    p_personality jsonb := p_payload -> 'p_personality';
    p_availability jsonb := p_payload -> 'p_availability';
    p_group_size text := nullif(p_payload ->> 'p_group_size', '')::text;
    p_budget text := nullif(p_payload ->> 'p_budget', '')::text;
    p_onboarded boolean := nullif(p_payload ->> 'p_onboarded', '')::boolean;
    p_profile_completed boolean := nullif(p_payload ->> 'p_profile_completed', '')::boolean;
    p_interests jsonb := p_payload -> 'p_interests';
    p_cover_image_key text := nullif(p_payload ->> 'p_cover_image_key', '')::text;
    p_username text := nullif(p_payload ->> 'p_username', '')::text;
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
        updated_at    = now()
    where id = me;

    if p_interests is not null then
        delete from public.user_interests where profile_id = me;
        insert into public.user_interests (profile_id, category_slug)
        select me, slug
        from jsonb_array_elements_text(p_interests) as t(slug)
        on conflict do nothing;
    end if;

    -- D-196: avto-generasiya (transliterasiya tam KİÇİK hərflə — 0024 düzəlişi)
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
end $_$;

REVOKE ALL ON FUNCTION public.fn_save_profile(jsonb) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.fn_save_profile(jsonb) TO service_role;
GRANT EXECUTE ON FUNCTION public.fn_save_profile(jsonb) TO authenticated;

-- ── 2. profile_cards görünüşünə username ──
DROP VIEW IF EXISTS public.profile_cards;
CREATE OR REPLACE VIEW public.profile_cards WITH (security_invoker='true') AS
 SELECT id,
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
    CASE
        WHEN ((map_visibility = 'OFF'::text) OR (last_location IS NULL)) THEN NULL::numeric
        ELSE round((extensions.st_y((last_location)::extensions.geometry))::numeric, 2)
    END AS map_lat,
    CASE
        WHEN ((map_visibility = 'OFF'::text) OR (last_location IS NULL)) THEN NULL::numeric
        ELSE round((extensions.st_x((last_location)::extensions.geometry))::numeric, 2)
    END AS map_lng
   FROM public.profiles p;
GRANT SELECT ON public.profile_cards TO authenticated;

-- ── 3. fn_load_home: names (id, ad, username) + people → username ──
CREATE OR REPLACE FUNCTION public.fn_load_home() RETURNS jsonb
    LANGUAGE sql STABLE
    SET search_path TO 'public', 'api', 'extensions'
    AS $$
  select jsonb_build_object(
    -- tədbirlər: keçmiş 30 gün + bütün gələcək (payload azalır, tarixçə qalır)
    'events', (
      select coalesce(jsonb_agg(t), '[]'::jsonb) from (
        select id, title, category, city, location,
               extensions.st_asgeojson(location_geo)::jsonb as location_geo,
               epoch_day, event_time, event_date, capacity, description,
               price_azn, age_limit, language, level, format, approval,
               recurring, tags, image, host_profile_id, venue_id
        from public.events
        where epoch_day >= ((extract(epoch from now()) / 86400)::bigint - 30)
      ) t
    ),
    -- sender/host adları xəritəsi
    'names', (
      select coalesce(jsonb_agg(t), '[]'::jsonb) from (
        select id, first_name, last_name, coalesce(username, '') as username
          from public.profiles
      ) t
    ),
    -- mənim profilim (RLS: yalnız öz sətrim)
    'my_profile', (
      select to_jsonb(t) from (
        select id, first_name, last_name, username, city, bio, xp, onboarded,
               photo_count, gender, status, university, work_field,
               languages, goals, group_size, budget, availability,
               photo_urls, cover_image_key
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
    -- təşkil etdiyim tədbirlər (D-193: me() literal bug-ı düzəlişi)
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
    -- mesajlar: son 400 (əvvəl LIMITSİZ hamısı oxunurdu)
    'messages', (
      select coalesce(jsonb_agg(to_jsonb(t)), '[]'::jsonb) from (
        select id, kind, event_id, sender_id, recipient_id, body, created_at
        from (
          select * from public.messages
          order by created_at desc limit 400
        ) recent order by created_at asc
      ) t
    ),
    -- qrup mesajları (D-195): son 400, qrup üzrə gruplaşdırma klientdə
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
    -- mənim qruplarım (D-195)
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
    -- bildirişlər: son 50 (əvvəlki kimi)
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
        select person_id, interested from public.fn_read_swipes()
      ) t
    ),
    'ai_recommendations', (
      select coalesce(jsonb_agg(t), '[]'::jsonb) from (
        select event_id, score from public.fn_recommend_events()
      ) t
    )
  );
$$;

REVOKE ALL ON FUNCTION public.fn_load_home() FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.fn_load_home() TO service_role;
GRANT EXECUTE ON FUNCTION public.fn_load_home() TO authenticated;

NOTIFY pgrst, 'reload schema';
