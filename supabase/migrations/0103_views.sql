-- ═══════════════════════════════════════════════════════════════════
-- 0103_views.sql — oxu view-ları.
--
--  * profile_cards — xəritə/insanlar siyahısı üçün təhlükəsiz oxu
--    (dəqiq koordinat YOXDUR — yuvarlaqlaşdırılmış generated sütunlar).
--  * venue_reviews_public — təsdiqlənmiş məkan rəyləri + müəllif adı.
--  * coin_transactions — xp_events üzərində istifadəçi oxu modeli.
--  * messages — v1 chat KOMPATİBİLLİK view-u: app-in köhnə oxu yolu
--    (load_home.messages + fallback select) yeni çat cədvəlləri üzərindən
--    oxuyur; yazma yalnız send_message RPC (daxildən chat sistemə yönlənir).
-- ═══════════════════════════════════════════════════════════════════

create view public.profile_cards with (security_invoker = true) as
select id, first_name, last_name, coalesce(username, '') as username,
       city, status, university, work_field, goals, xp,
       map_lat, map_lng, cover_image_key, intent_badge,
       case when last_seen_at is null then null
            else floor(extract(epoch from (now() - last_seen_at)) / 60)::int
       end as last_seen_min
from public.profiles
where map_visibility <> 'OFF'
  and restricted_until is null
  and onboarded;

grant select on public.profile_cards to authenticated;

create view public.venue_reviews_public with (security_invoker = true) as
select vr.venue_id,
       coalesce(nullif(p.username, ''), trim(
         coalesce(p.first_name, '') || ' ' || coalesce(p.last_name, '')), 'İstifadəçi'
       ) as author_name,
       vr.stars, vr.text as body, vr.status, vr.created_at
from public.venue_reviews vr
join public.profiles p on p.id = vr.author_id
where vr.status = 'APPROVED' or vr.author_id = auth.uid();

grant select on public.venue_reviews_public to anon, authenticated;

create view public.coin_transactions with (security_invoker = true) as
select e.id, e.profile_id, e.amount, e.note, e.at,
       case
         when e.key like 'onboarding%' then 'onboarding_complete'
         when e.key like 'daily_login%' then 'daily_login'
         when e.key like 'streak%' then 'streak_bonus'
         when e.key = 'mbti_test' then 'mbti_test'
         when e.key = 'first_photo' then 'first_photo'
         when e.key = 'body_info' then 'body_info'
         when e.key = 'email_verify' then 'email_verify'
         when e.key = 'cover_set' then 'cover_set'
         when e.key like 'first_friend' then 'first_friend'
         when e.key like 'snap%' then 'first_ship_shak'
         when e.key like 'match%' then 'new_match'
         when e.key like 'join_event%' then 'event_join'
         when e.key like 'two_events_week%' then 'two_events_week'
         when e.key like 'checkin%' then 'event_checkin'
         when e.key like 'review%' then 'review_written'
         when e.key like 'invite%' then 'invite_friend'
         when e.key like 'referral%' then 'referral_confirmed'
         when e.key like 'reservation_use%' then 'reservation_used'
         else 'other'
       end as action_type
from public.xp_events e
where e.profile_id = auth.uid();

grant select on public.coin_transactions to authenticated;

-- xp_events üzərində İSTİFADƏÇİ oxunuşu yalnız bu view vasitəsilə —
-- sütun səviyyəsində məhdud, öz sətirləri (policy aşağıda).
grant select on public.xp_events to authenticated;
create policy xp_events_select_own on public.xp_events
  for select to authenticated using (profile_id = auth.uid());

-- v1 messages kompatibilliyi — YENİ çat sistemi üzərindən:
create view public.messages with (security_invoker = true) as
select m.id::text as id,
       case c.kind when 'DM' then 'PERSONAL' else c.kind::text end as kind,
       c.event_id,
       m.sender_id,
       (
         select other.profile_id
         from public.conversation_participants other
         where other.conversation_id = c.id
           and other.profile_id <> m.sender_id
         limit 1
       ) as recipient_id,
       m.body,
       m.created_at,
       c.group_id,
       c.id as conversation_id
from public.chat_messages m
join public.conversations c on c.id = m.conversation_id
where m.deleted_at is null;

grant select on public.messages to authenticated;
