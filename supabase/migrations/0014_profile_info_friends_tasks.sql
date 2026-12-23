-- ════════════════════════════════════════════════════════════════════
-- 0014_profile_info_friends_tasks — Loop 27 (sahib direktivi 2026-12-03:
-- profil başlığı/baner, Sugo teqləri, 16 tip test, Information bloku,
-- alt panel, Dostlar, Tapşırıqlar Mərkəzi genişləndirməsi)
--
--   1) profiles: height_cm / weight_kg (Information bloku — boy, çəki)
--   2) save_profile: +p_height_cm/p_weight_kg + „body-info“ award (+15,
--      idempotent — xp_events unikal açarı)
--   3) set_cover: „cover-set“ award (+15, ilk cover yükləmə)
--   4) request_friend: „first-friend“ award (+20, ilk dostluq sorğusu)
--   5) remove_friend: YENİ RPC — Dostlar idarəetməsi (dostu sil)
--   6) load_home: my_profile + height_cm, weight_kg
--
-- XP açarları klient XpRules ilə sinxrondur (AppEngine award mirror):
--   BODY_INFO_XP=15, COVER_XP=15, FIRST_FRIEND_XP=20
-- award_xp idempotentdir (unique_violation → false) — təkrar çağırış
-- ikinci dəfə XP vermir; klient tərəfdə xpEventIds eyni qorumağı edir.
-- ════════════════════════════════════════════════════════════════════

BEGIN;

-- ── 1) Boy / çəki sütunları ─────────────────────────────────────────
ALTER TABLE public.profiles
    ADD COLUMN IF NOT EXISTS height_cm integer,
    ADD COLUMN IF NOT EXISTS weight_kg integer;

COMMENT ON COLUMN public.profiles.height_cm IS 'Boy (sm) — Information bloku; NULL = doldurulmayıb';
COMMENT ON COLUMN public.profiles.weight_kg IS 'Çəki (kq) — Information bloku; NULL = doldurulmayıb';

-- ── 2) save_profile: boy/çəki + body-info award ─────────────────────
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
    -- PostgREST „single unnamed json parameter“ kontraktı (0007):
    -- gələn body TAM bu parametrə düşür. Açar YOXDURSA NULL — yəni
    -- „dəyişmə“ semantikası (coalesce ilə mövcud saxlanılır). Nəticə:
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
    -- 0008: typeof qoruma — yalnız 'array' keçir; jsonb-null/skalyar
    -- (JSON null = „dəyişmə“, köhnə klient qəribəliyi = təhlükəsiz keç)
    -- SQL NULL → coalesce saxlayır, jsonb_array_elements_text təhlükəsizdir
    p_languages jsonb := case when jsonb_typeof(p_payload -> 'p_languages') = 'array'
                     then p_payload -> 'p_languages' end;
    -- 0008: typeof qoruma — yalnız 'array' keçir; jsonb-null/skalyar
    -- (JSON null = „dəyişmə“, köhnə klient qəribəliyi = təhlükəsiz keç)
    -- SQL NULL → coalesce saxlayır, jsonb_array_elements_text təhlükəsizdir
    p_goals jsonb := case when jsonb_typeof(p_payload -> 'p_goals') = 'array'
                     then p_payload -> 'p_goals' end;
    -- 0008: typeof qoruma — yalnız 'object' keçir; jsonb-null/skalyar
    -- (JSON null = „dəyişmə“, köhnə klient qəribəliyi = təhlükəsiz keç)
    -- SQL NULL → coalesce saxlayır, jsonb_array_elements_text təhlükəsizdir
    p_personality jsonb := case when jsonb_typeof(p_payload -> 'p_personality') = 'object'
                     then p_payload -> 'p_personality' end;
    -- 0008: typeof qoruma — yalnız 'array' keçir; jsonb-null/skalyar
    -- (JSON null = „dəyişmə“, köhnə klient qəribəliyi = təhlükəsiz keç)
    -- SQL NULL → coalesce saxlayır, jsonb_array_elements_text təhlükəsizdir
    p_availability jsonb := case when jsonb_typeof(p_payload -> 'p_availability') = 'array'
                     then p_payload -> 'p_availability' end;
    p_group_size text := nullif(p_payload ->> 'p_group_size', '')::text;
    p_budget text := nullif(p_payload ->> 'p_budget', '')::text;
    p_onboarded boolean := nullif(p_payload ->> 'p_onboarded', '')::boolean;
    p_profile_completed boolean := nullif(p_payload ->> 'p_profile_completed', '')::boolean;
    -- 0008: typeof qoruma — yalnız 'array' keçir; jsonb-null/skalyar
    -- (JSON null = „dəyişmə“, köhnə klient qəribəliyi = təhlükəsiz keç)
    -- SQL NULL → coalesce saxlayır, jsonb_array_elements_text təhlükəsizdir
    p_interests jsonb := case when jsonb_typeof(p_payload -> 'p_interests') = 'array'
                     then p_payload -> 'p_interests' end;
    p_cover_image_key text := nullif(p_payload ->> 'p_cover_image_key', '')::text;
    p_username text := nullif(p_payload ->> 'p_username', '')::text;
    -- 0014 (Loop 27): boy/çəki — açar YOXDURSA (null) = dəyişməz;
    -- boş string = AÇIQ silmə (DB NULL); əks halda 120-250 / 30-300
    -- aralığına clamp (xəta yox — köhnə/uyğunsuz klient səssiz keçir;
    -- qeyri-rəqəm dəyər də səssizcə NULL sayılır — ::integer EXCEPTION YOX)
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
        height_cm     = case
                            when p_height_raw is null then height_cm
                            else p_height_cm
                        end,
        weight_kg     = case
                            when p_weight_raw is null then weight_kg
                            else p_weight_kg
                        end,
        updated_at    = now()
    where id = me;

    -- 0014 (Loop 27): İlk dəfə hər iki sahə dolu olanda bir dəfəlik +15 XP
    -- (award_xp idempotent — 'body-info' açarı bir dəfə verilir)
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
end $function$
;

-- ── 3) set_cover: ilk cover yükləmə +15 (cover-set) ──────────────────
CREATE OR REPLACE FUNCTION public.set_cover(p_image_key text)
 RETURNS boolean
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO 'public', 'api', 'extensions'
AS $function$
declare
  me uuid := auth.uid();
begin
  if me is null then raise exception 'NOT_AUTHENTICATED'; end if;
  if p_image_key is null or btrim(p_image_key) = '' then
    update public.profiles set cover_image_key = null where id = me;
  else
    update public.profiles set cover_image_key = p_image_key where id = me;
    -- 0014 (Loop 27): ilk cover yükləmə +15 (award_xp idempotent)
    perform public.award_xp(me, 'cover-set', 15, 'Cover şəkli yükləndi');
  end if;
  return true;
end;
$function$
;

-- ── 4) request_friend: ilk dostluq sorğusu +20 (first-friend) ─────────
CREATE OR REPLACE FUNCTION public.request_friend(p_target_id uuid)
 RETURNS TABLE(ok boolean, error text)
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO 'public', 'api', 'extensions'
AS $function$
declare
  me uuid := auth.uid();
begin
  if me is null then raise exception 'NOT_AUTHENTICATED'; end if;
  if p_target_id = me then
    return query select false, 'SELF_REQUEST'::text; return;
  end if;
  if exists (select 1 from public.blocks b
             where (b.blocker_id = p_target_id and b.blocked_id = me)
                or (b.blocker_id = me and b.blocked_id = p_target_id)) then
    return query select false, 'BLOCKED'::text; return;
  end if;
  if exists (select 1 from public.friendships f
             where (f.requester_id = me and f.addressee_id = p_target_id)
                or (f.requester_id = p_target_id and f.addressee_id = me)) then
    return query select false, 'ALREADY_EXISTS'::text; return;
  end if;
  insert into public.friendships (requester_id, addressee_id, status)
  values (me, p_target_id, 'PENDING');
  insert into public.notifications (profile_id, notif_type, title, body)
  values (p_target_id, 'MATCH', 'Dostluq sorğusu',
          'Yeni dostluq sorğusu aldıq — cavab ver!');
  -- 0014 (Loop 27): ilk dostluq sorğusu +20 (award_xp idempotent)
  perform public.award_xp(me, 'first-friend', 20, 'İlk dostluq sorğusu');
  return query select true, 'OK'::text;
end;
$function$
;

-- ── 5) remove_friend: dostu sil (Dostlar idarəetməsi) ────────────────
CREATE OR REPLACE FUNCTION public.remove_friend(p_target_id uuid)
 RETURNS TABLE(ok boolean, error text)
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO 'public', 'api', 'extensions'
AS $function$
declare
  me uuid := auth.uid();
begin
  if me is null then raise exception 'NOT_AUTHENTICATED'; end if;
  if p_target_id is null or p_target_id = me then
    return query select false, 'INVALID_INPUT'::text; return;
  end if;
  -- hər iki istiqamətdə (sorğu + qəbul) silinir — istər mən sorğu
  -- göndərmişəm, istərsə mənə gəlib; qarşılıqlı dostluq tam ləğv olunur
  delete from public.friendships
   where (requester_id = me and addressee_id = p_target_id)
      or (requester_id = p_target_id and addressee_id = me);
  return query select true, 'OK'::text;
end;
$function$
;

REVOKE ALL ON FUNCTION public.remove_friend(uuid) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION public.remove_friend(uuid) TO authenticated;
GRANT EXECUTE ON FUNCTION public.remove_friend(uuid) TO service_role;

-- ── 6) load_home: my_profile + height_cm, weight_kg ──────────────────
-- (0012 tam mətni + iki yeni sütun; qalan hissələr DƏYİŞMƏZDIR)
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
               recurring, tags, image, host_profile_id, venue_id
        from public.events
        where epoch_day >= ((extract(epoch from now()) / 86400)::bigint - 30)
      ) t
    ),
    -- sender/host adları xəritəsi
    -- Loop 17: əvvəl BÜTÜN görünən profillər (RLS altında olsa da O(users)
    -- payload) — indi yalnız payload-da istifadə olunan adlar: görünən
    -- tədbirlərin hostları + mesajlarımdakı göndərənlər. Klient fallback-i
    -- eynidir (ad yoxdur → „İstifadəçi“).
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
               height_cm, weight_kg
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


COMMIT;

NOTIFY pgrst, 'reload schema';
