-- ══════════════════════════════════════════════════════════════════
-- 0012: KOD YOXLAMASI DÜZƏLİŞLƏRİ — SERVER YÜKÜ (Loop 17, 2026-12-01)
--
-- Sahib direktivi: „funksiyalarda big O çalış ki n səviyyəsində yada
-- daha aşağı olsun ki həm cihazı həm də serveri yormasın“.
--
-- Tapıntılar (tam audit: 71 main-source Kotlin faylı sətir-sətir,
-- 21 Rust faylı, 11 SQL miqrasiyası):
--   1) load_home 'names' bölməsi BÜTÜN görünən profillərin adlarını
--      qaytarırdı — istifadəçi bazası böyüdükcə payload O(users)
--      böyüyürdü (hər açılış/refresh-də). Düzəliş: yalnız payload-da
--      istifadə olunan adlar (tədbir hostları + mesaj göndərənləri).
--   2) people_for_you hər namizəd üçün 3-4 ƏLAVƏ sorğu icra edirdi
--      (N+1: lim*3=60 namizəd × ~4 = ~240 sorğu/çağırış). Düzəliş:
--      kəsən hesablar ƏSAS sorğunun SELECT-inə köçürüldü — bir sorğu.
--   3) profiles üçün people_for_you skanını dəstəkləyən indeks:
--      (onboarded, updated_at DESC) — ORDER BY p.updated_at desc
--      filtri seq-scan + sort əvəzinə index scan.
-- Miqrasiya ADDİTİVDİR (CREATE OR REPLACE + CREATE INDEX) — heç bir
-- mövcud miqrasiya faylı dəyişmir (ledger qaydası).
-- ══════════════════════════════════════════════════════════════════

BEGIN;

-- ── 1) load_home: 'names' artıq yalnız lazımlı adlar ───────────────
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

-- ── 2) people_for_you: N+1 → bir sorğu ─────────────────────────────
CREATE OR REPLACE FUNCTION public.people_for_you(p_limit integer)
RETURNS jsonb
    LANGUAGE plpgsql STABLE SECURITY DEFINER
    SET search_path TO 'public', 'api', 'extensions'
    AS $$
declare
  me uuid := auth.uid();
  my_city text;
  my_loc extensions.geography;
  my_interests text[];
  rec record;
  out_items jsonb := '[]'::jsonb;
  item jsonb;
  dist_m double precision;
  score int;
  n int := 0;
  lim int := coalesce(nullif(p_limit, 0), 20);
begin
  if me is null then
    return '[]'::jsonb;  -- anonim: BOŞ siyahı — crash/fire deyil
  end if;

  select city, last_location into my_city, my_loc
    from public.profiles where id = me;
  my_city := coalesce(my_city, '');
  my_loc := coalesce(my_loc, null);

  select coalesce(array_agg(category_slug), '{}') into my_interests
    from public.user_interests where profile_id = me;

  for rec in
    -- Loop 17 (server yükü): ortaq maraqların sayı ('shared') və interests/
    -- common_interests JSON-ləri ƏSAS sorğuya köçürüldü — əvvəl hər
    -- namizəd üçün dövr içində 3-4 əlavə sorğu (N+1; lim*3=60 namizəd ×
    -- ~4 = ~240 sorğu/çağırış). Skor düsturu/davranış EYNİDİR.
    select p.id, p.username, p.first_name, p.last_name, p.birth_date,
           p.city, p.status, p.bio, p.photo_urls, p.map_visibility,
           p.show_distance, p.last_location, p.updated_at,
           (select count(*) from public.user_interests ui
             where ui.profile_id = p.id
               and ui.category_slug = any(my_interests)) as shared,
           coalesce((
             select coalesce(jsonb_agg(category_slug), '[]'::jsonb)
               from (select category_slug from public.user_interests
                      where profile_id = p.id order by category_slug limit 6) t),
             '[]'::jsonb) as interests_json,
           coalesce((
             select coalesce(jsonb_agg(c.slug), '[]'::jsonb) from (
               select t.slug from (select unnest(my_interests) as slug) t
                where t.slug in (select category_slug from public.user_interests
                                 where profile_id = p.id)
                limit 3
             ) c), '[]'::jsonb) as common_json
      from public.profiles p
     where p.id <> me
       and p.onboarded
       -- bloklar (hər iki istiqamət)
       and not exists (select 1 from public.blocks b
                        where (b.blocker_id = me and b.blocked_id = p.id)
                           or (b.blocker_id = p.id and b.blocked_id = me))
       -- mövcud dostluqlar (hər iki istiqamət, PENDING daxil)
       and not exists (select 1 from public.friendships f
                        where (f.requester_id = me and f.addressee_id = p.id)
                           or (f.requester_id = p.id and f.addressee_id = me))
       -- artıq swipe edilənlər (LIKE və PASS hər ikisi — təkrar göstərmə)
       and not exists (select 1 from public.swipes s
                        where s.swiper_id = me and s.target_id = p.id)
     order by p.updated_at desc
     limit lim * 3
  loop
    -- məsafə: yalnız hər ikisi görünüş icazəsi verirsə (G.2 ROL D)
    dist_m := null;
    if my_loc is not null and rec.last_location is not null
       and rec.map_visibility <> 'OFF' then
      dist_m := round(st_distance(my_loc, rec.last_location)::numeric)::double precision;
    end if;

    -- uyğunluq skoru (0-99): ortaq maraq ağırlıqlı (D-202 düsturu)
    score := least(20 * rec.shared, 40)
           + (case when rec.city = my_city and my_city <> '' then 20 else 0 end)
           + (case when public.first_photo_url(rec.photo_urls) is not null then 12 else 0 end)
           + (case when coalesce(rec.status, '') <> '' or coalesce(rec.bio, '') <> ''
                   then 8 else 0 end)
           + (case when dist_m is not null and dist_m < 5000 then 12
                   when dist_m is not null and dist_m < 20000 then 6 else 0 end)
           + 12;  -- baza: yeni aktiv profillər
    score := greatest(5, least(score, 99));

    -- HƏR sahə null-qorumalı (22023 dərsi: jsonb-null/skalyar client-i öldürmür)
    item := jsonb_build_object(
      'id', rec.id,
      'username', coalesce(rec.username, ''),
      'first_name', coalesce(rec.first_name, ''),
      'last_name', coalesce(rec.last_name, ''),
      'age', case when rec.birth_date is null then null
                  else date_part('year', age(rec.birth_date))::int end,
      'city', coalesce(rec.city, ''),
      'status', coalesce(rec.status, ''),
      'bio', left(coalesce(rec.bio, ''), 120),
      'photo_url', public.first_photo_url(rec.photo_urls),
      'interests', rec.interests_json,
      'common_interests', rec.common_json,
      'distance_m', case when rec.show_distance then dist_m else null end,
      'match_percent', score
    );

    out_items := out_items || item;
    n := n + 1;
    exit when n >= lim;
  end loop;

  return out_items;
end $$;

REVOKE ALL ON FUNCTION public.people_for_you(integer) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.people_for_you(integer) TO service_role;
GRANT EXECUTE ON FUNCTION public.people_for_you(integer) TO authenticated;

-- ── 3) İndeks: people_for_you namizəd skanını dəstəkləyir ─────────
-- (onboarded filtri + ORDER BY updated_at DESC — 0010-dakı sorğu üçün)
CREATE INDEX IF NOT EXISTS profiles_onboarded_updated_idx
    ON public.profiles (onboarded, updated_at DESC);

COMMIT;

NOTIFY pgrst, 'reload schema';
