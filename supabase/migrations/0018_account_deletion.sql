-- ════════════════════════════════════════════════════════════════════════
-- Qoshul.az — 0018: HESABIN SILINMƏSİ — 14 günlük gözləmə (soft → hard)
-- (Loop 33, sahib direktivi 2026-12-04: „Hazırda Hesabı silmək düyməsi
--  sadəcə Çıxış et funksiyasını icra edir. Bu xətanı düzəlt“)
--
-- Məntiq (direktiv 1:1):
--   1. delete_account() — hesab DƏRHAL dondurulur (restricted_until +
--      restriction_reason='delete-request' → RLS profili gizlədir) və
--      deletion_scheduled_at = now() + 14 gün qeyd olunur; klient
--      özünü sistemdən çıxarır (signOut).
--   2. load_home → my_profile.deletion_scheduled_at — hər açılışda
--      klient görür: giriş varsa cancel_account_deletion() çağırır →
--      silinmə LƏĞV + hesab BƏRPA (14 gün ərzində hər hansı giriş,
--      o cümlədən mövcud sessiya ilə açılış).
--   3. purge_scheduled_accounts() — yalnız service_role: 14 gün keçibsə
--      storage obyektləri + auth.users sətri TAM silinir (profiles →
--      bütün ictimai cədvəllər FK ON DELETE CASCADE ilə qalıcı silinir).
--      Rust servisinin job dövrü (60s) çağırır — cron job.
-- ════════════════════════════════════════════════════════════════════════
BEGIN;

-- ── 1) Sütun + indeks ──
ALTER TABLE public.profiles ADD COLUMN IF NOT EXISTS deletion_scheduled_at timestamp with time zone;
CREATE INDEX IF NOT EXISTS profiles_deletion_due_idx ON public.profiles (deletion_scheduled_at)
    WHERE deletion_scheduled_at IS NOT NULL;

-- ── 2) delete_account — cədvələ vur + dondur ──
CREATE OR REPLACE FUNCTION public.delete_account()
 RETURNS jsonb
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO 'public', 'api', 'extensions'
AS $function$
declare
  me uuid := auth.uid();
  v_due timestamptz;
begin
  if me is null then
    return jsonb_build_object('ok', false, 'error', 'Giriş tələb olunur');
  end if;
  select deletion_scheduled_at into v_due from public.profiles where id = me;
  if v_due is not null and v_due <= now() then
    return jsonb_build_object('ok', false, 'error', 'Silinmə vaxtı keçib — dəstək xidməti ilə əlaqə saxla');
  end if;
  if v_due is not null then
    return jsonb_build_object('ok', true, 'already_scheduled', true, 'deletion_scheduled_at', v_due);
  end if;
  v_due := now() + interval '14 days';
  update public.profiles
     set deletion_scheduled_at = v_due,
         restricted_until = v_due,
         restriction_reason = 'delete-request'
   where id = me;
  insert into public.notifications (profile_id, notif_type, title, body)
    values (me, 'ACCOUNT', 'Hesabın silinməsi planlaşdırıldı',
            'Hesabın donduruldu. 14 gün ərzində yenidən daxil olsan hər şey bərpa olunacaq; daxil olmasan, bütün məlumatların tamamilə və qalıcı silinəcək.');
  return jsonb_build_object('ok', true, 'already_scheduled', false, 'deletion_scheduled_at', v_due);
end;
$function$;
REVOKE ALL ON FUNCTION public.delete_account() FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.delete_account() TO authenticated;
GRANT EXECUTE ON FUNCTION public.delete_account() TO service_role;

-- ── 3) cancel_account_deletion — girişdə ləğv + bərpa ──
CREATE OR REPLACE FUNCTION public.cancel_account_deletion()
 RETURNS jsonb
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO 'public', 'api', 'extensions'
AS $function$
declare me uuid := auth.uid();
begin
  if me is null then
    return jsonb_build_object('ok', false, 'canceled', false, 'error', 'Giriş tələb olunur');
  end if;
  -- yalnız ÖZ silinmə istəyinin qoyduğu məhdudiyyəti götürürük;
  -- admin qoyduğu restriction (moderasiya) toxunulmaz saxlanılır
  update public.profiles
     set deletion_scheduled_at = null,
         restricted_until = case when restriction_reason = 'delete-request' then null else restricted_until end,
         restriction_reason = case when restriction_reason = 'delete-request' then null else restriction_reason end
   where id = me
     and deletion_scheduled_at is not null
     and deletion_scheduled_at > now();
  if found then
    insert into public.notifications (profile_id, notif_type, title, body)
      values (me, 'ACCOUNT', 'Hesabın bərpa olundu',
              'Silinmə istəyi ləğv edildi — hesabın yenidən tam aktivdir.');
    return jsonb_build_object('ok', true, 'canceled', true);
  end if;
  return jsonb_build_object('ok', true, 'canceled', false);
end;
$function$;
REVOKE ALL ON FUNCTION public.cancel_account_deletion() FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.cancel_account_deletion() TO authenticated;
GRANT EXECUTE ON FUNCTION public.cancel_account_deletion() TO service_role;

-- ── 4) purge_scheduled_accounts — service_role cron (14 gün keçənləri QALICI silir) ──
CREATE OR REPLACE FUNCTION public.purge_scheduled_accounts()
 RETURNS integer
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO 'public', 'api', 'extensions'
AS $function$
declare
  r record;
  n int := 0;
begin
  for r in select id from public.profiles
            where deletion_scheduled_at is not null
              and deletion_scheduled_at <= now()
            order by deletion_scheduled_at
            limit 200
  loop
    begin
      -- şəkillər (avatars/covers storage) — ən yaxşı halda təmizlənir
      begin
        delete from storage.objects where owner::text = r.id::text;
      exception when others then
        begin
          delete from storage.objects where owner_id::text = r.id::text;
        exception when others then
          raise notice 'storage təmizliyi alınmadı (%): %', r.id, sqlerrm;
        end;
      end;
      -- auth.users → profiles → bütün ictimai cədvəllər (FK CASCADE)
      delete from auth.users where id = r.id;
      n := n + 1;
    exception when others then
      raise notice 'purge xətası (%): %', r.id, sqlerrm;
    end;
  end loop;
  return n;
end;
$function$;
REVOKE ALL ON FUNCTION public.purge_scheduled_accounts() FROM PUBLIC, anon, authenticated;
GRANT EXECUTE ON FUNCTION public.purge_scheduled_accounts() TO service_role;

-- ── 5) Yeni bildiriş növü (ACCOUNT) ──
ALTER TABLE public.notifications DROP CONSTRAINT IF EXISTS notifications_notif_type_check;
ALTER TABLE public.notifications ADD CONSTRAINT notifications_notif_type_check CHECK (
    notif_type = ANY (ARRAY['MATCH'::text, 'MESSAGE'::text, 'EVENT_JOIN'::text,
    'EVENT_APPROVAL'::text, 'EVENT_REMINDER'::text, 'RESV_UPDATE'::text,
    'RESV_REMINDER'::text, 'LEVEL_UP'::text, 'COUPON_EXPIRING'::text,
    'NEARBY_EVENT'::text, 'MARKETING'::text, 'REFERRAL'::text,
    'QR_CHECKIN'::text, 'COUPON_USED'::text, 'ACCOUNT'::text]));
ALTER TABLE public.notification_settings DROP CONSTRAINT IF EXISTS notification_settings_notif_type_check;
ALTER TABLE public.notification_settings ADD CONSTRAINT notification_settings_notif_type_check CHECK (
    notif_type = ANY (ARRAY['MATCH'::text, 'MESSAGE'::text, 'EVENT_JOIN'::text,
    'EVENT_APPROVAL'::text, 'EVENT_REMINDER'::text, 'RESV_UPDATE'::text,
    'RESV_REMINDER'::text, 'LEVEL_UP'::text, 'COUPON_EXPIRING'::text,
    'NEARBY_EVENT'::text, 'MARKETING'::text, 'REFERRAL'::text,
    'QR_CHECKIN'::text, 'COUPON_USED'::text, 'ACCOUNT'::text]));

-- ── 6) load_home — my_profile-ə deletion_scheduled_at əlavəsi ──
-- (klient hər açılışda bunu görür → 14 gün içindədirsə girişi silinməni
--  LƏĞV edir və hesabı BƏRPA edir — direktivin 3-cü bəndi)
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
               height_cm, weight_kg,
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
