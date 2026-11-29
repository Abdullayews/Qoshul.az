-- ═══════════════════════════════════════════════════════════════════════════
-- Qoshul.az — 0021: D-193 fn_load_home (VAHİD RPC) + SÜRƏT İNDEKSLƏRİ
--
-- Sahib direktivi (2026-11-29): „supabase isə çoxxxx çox gec cavab gəlir,
-- kodu araşdır, sürəti … kəskin şəkildə azaldılmalıdır“.
--
-- TƏHLİL (pg_stat_statements + klient kodu): RPC-lərin ÖZÜ sürətlidir
-- (orta 0.3-0.4 ms). Gecikmənin mənbəyi ŞƏBƏKƏ AXINI: açılışda ~22 AYRI
-- HTTP round-trip (18 PostgREST SELECT + 2 RPC + asılılıq zəncirləri:
-- messages → profil+interests → mesajlar = 3 ardıcıl RTT). Hər sorğu
-- TLS + PostgREST introspeksiyası + RLS qiymətləndirməsi daşıyır.
--
-- HƏLL: fn_load_home — BÜTÜN ana ekran datasını BİR cavabda qaytarır
-- (22 RTT → 1 RTT). SECURITY INVOKER → hər daxili sorğu EYNİ RLS
-- ilə qiymətləndirilir (görünən sətirlər klientin birbaşa sorğularından
-- FƏRQLİNMİR — səlahiyyət artımı MÜMKÜN DEYİL). Klient tərəfdə nəticə
-- disk keşinə yazılır (D-193) → ikinci açılış 0 RTT.
--
-- Sahələr SupabaseReader.loadAll-in bugünkü SELECT sütunları ilə BİR
-- NÜSXƏ (kolon adları, GeoJSON forması, sıralar) — parser dəyişmir.
-- Əlavə: my_groups + group_messages (D-195) + hosted (me() bug-ı düzəlişi —
-- əvvəl host_profile_id = 'me()' literal filtr HEÇ VAXT işləmirdi).
-- ═══════════════════════════════════════════════════════════════════════════

-- ── Sürət indeksləri (mesaj/labeled oxumalar üçün) ─────────────────────────
create index if not exists messages_created_idx on public.messages (created_at);
create index if not exists notifications_created_idx on public.notifications (created_at desc);

-- ── fn_load_home — bir dəvət, bütün data ───────────────────────────────────
create or replace function api.fn_load_home()
returns jsonb
language sql stable security invoker
set search_path = public, api, extensions
as $$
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
        select id, first_name, last_name from public.profiles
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
               work_field, goals, xp, map_lat, map_lng, cover_image_key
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
        select person_id, interested from api.fn_read_swipes()
      ) t
    ),
    'ai_recommendations', (
      select coalesce(jsonb_agg(t), '[]'::jsonb) from (
        select event_id, score from api.fn_recommend_events()
      ) t
    )
  );
$$;

grant execute on function api.fn_load_home() to authenticated;
revoke execute on function api.fn_load_home() from anon, public;
