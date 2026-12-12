-- ══════════════════════════════════════════════════════════════════
-- Qoshul.az — 0046 — LOAD_HOME GİZLİLİK BƏRPASI (KRİTİK)
-- 2026-12-12 · vətəndaş hesabatı: „bildirişlər oxundu moduna keçmir"
--
-- KÖK SƏBƏB (istehsalatda E2E ilə təsdiq edildi):
--   • 0039 `load_home()`-u SECURITY DEFINER etdi (authenticated-ın
--     0031 least-privilege GRANT-ları səbəbindən 403 almasın deyə).
--   • Amma 0037 funksiya gövdəsində per-user bloklarda (notifications,
--     messages, group_messages, friendships, matches, blocks,
--     venue_xp, coupons, reservations, my_venue_reviews, xp_card,
--     participations, saved) auth.uid() filtri YOX İDİ.
--   • SECURITY DEFINER RLS-i bypass edir → hər istifadəçi bütün
--     istifadəçilərin son bildirişlərini (50), mesajlarını (400),
--     dostluqlarını, match-lərini, kuponlarını, rezervasiyalarını
--     görürdü (YENİ istifadəçiyə 48 yad RESV_REMINDER gəlirdi).
--   • „Oxundu olmur“: mark_all YALNIZ öz sətirlərini oxundu edir,
--     refresh-də isə yad oxunmamış sətirlər yenidən gəlirdi.
--
-- HƏLL: hər per-user bloka AÇIQ auth.uid() filtri. Funksiya
-- SECURITY DEFINER QALIR (GRANT arxitekturasına uyğun), amma artıq
-- yalnız ÖZ datanı oxuyur. İctimai datalar (events, partners,
-- offers, people, venue_reviews_public, venue_slots) filtrlənmir.
-- ══════════════════════════════════════════════════════════════════

-- Not: gövdə 0037-dən gəlir (lokal DB-də pg_get_functiondef ilə
-- çıxarılmış aktual vəziyyət) + 13 filtr.
CREATE OR REPLACE FUNCTION public.load_home()
 RETURNS jsonb
 LANGUAGE sql
 STABLE SECURITY DEFINER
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
         where profile_id = auth.uid()
      ) t
    ),
    'saved', (
      select coalesce(jsonb_agg(t), '[]'::jsonb) from (
        select event_id from public.saved_events
         where profile_id = auth.uid()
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
         where a_id = auth.uid() or b_id = auth.uid()
      ) t
    ),
    'blocks', (
      select coalesce(jsonb_agg(t), '[]'::jsonb) from (
        select blocked_id from public.blocks
         where blocker_id = auth.uid()
      ) t
    ),
    'messages', (
      select coalesce(jsonb_agg(to_jsonb(t)), '[]'::jsonb) from (
        select id, kind, event_id, sender_id, recipient_id, body, created_at
        from (
          select * from public.messages
           where (kind <> 'GROUP' and (sender_id = auth.uid()
                   or recipient_id = auth.uid()))
              or (kind = 'GROUP' and group_id in (
                   select gm.group_id from public.group_members gm
                    where gm.profile_id = auth.uid()))
          order by created_at desc limit 400
        ) recent order by created_at asc
      ) t
    ),
    'group_messages', (
      select coalesce(jsonb_agg(to_jsonb(t)), '[]'::jsonb) from (
        select id, group_id, sender_id, body, created_at
        from (
          select * from public.messages
          where kind = 'GROUP' and group_id in (
            select gm.group_id from public.group_members gm
             where gm.profile_id = auth.uid())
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
         where requester_id = auth.uid() or addressee_id = auth.uid()
      ) t
    ),
    'notifications', (
      select coalesce(jsonb_agg(t), '[]'::jsonb) from (
        select id, notif_type, title, body, read, created_at
        from (
          select * from public.notifications
          where profile_id = auth.uid()
          order by created_at desc limit 50
        ) recent order by created_at desc
      ) t
    ),
    'venue_xp', (
      select coalesce(jsonb_agg(t), '[]'::jsonb) from (
        select venue_id, balance from public.venue_xp_accounts
         where profile_id = auth.uid()
      ) t
    ),
    'coupons', (
      select coalesce(jsonb_agg(t), '[]'::jsonb) from (
        select id, offer_id, code, venue_id, venue_name, label, status,
               expires_at, purchased_at, used_at
        from public.user_coupons
        where profile_id = auth.uid()
      ) t
    ),
    'reservations', (
      select coalesce(jsonb_agg(t), '[]'::jsonb) from (
        select id, venue_id, venue_name, venue_image, resv_date, resv_time,
               party, note, qr_code, status, created_at
        from (
          select * from public.reservations
          where profile_id = auth.uid()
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
         where author_id = auth.uid()
      ) t
    ),
    'xp_card', (
      select to_jsonb(t) from (
        select nonce, fallback_code, venue_id, expires_at
        from public.xp_card_nonces
        where profile_id = auth.uid() and used_at is null and expires_at > now()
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
$function$;

REVOKE ALL ON FUNCTION public.load_home() FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.load_home() TO service_role, authenticated;

-- ═══ 2) BİLDİRİŞ TƏMİZLİYİ: oxundu saxlanılan yad sətirlərin izi ═══
-- (0041-dəki FK bug düzəlişi ilə birlikdə təzə bazalar bərpa olunur;
--  istehsalatda user_coupons seed-ləri zədələnməyib — yalnız təzə qurğular)
