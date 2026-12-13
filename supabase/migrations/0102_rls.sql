-- ═══════════════════════════════════════════════════════════════════
-- 0102_rls.sql — RLS siyasətləri + least-privilege grant modeli.
--
-- Model (D-222/D-223/D-225): RLS hər cədvəldə AKTİV; app rolları
-- (anon/authenticated) yalnız OXUYUR; bütün yazmalar SECURITY DEFINER
-- RPC-lərlə. Siyasəti olmayan cədvəl = bağlı (default deny).
-- Fayl bütünlüklə TƏK əməliyyatda tətbiq olunur (rol keçidi buna görə).
-- ═══════════════════════════════════════════════════════════════════

begin;

-- ── Siyasətlərdə istifadə olunan köməkçilər ──

create or replace function public.is_staff() returns boolean
language sql stable security definer set search_path to public, extensions as $$
  select exists (
    select 1 from public.profiles
    where id = auth.uid() and app_role in ('MODERATOR', 'ADMIN')
  );
$$;

create or replace function public.my_username() returns text
language sql stable security definer set search_path to public, extensions as $$
  select username from public.profiles where id = auth.uid();
$$;

-- ───────────────────────── Profil ─────────────────────────

create policy profiles_select on public.profiles
  for select to authenticated
  using (
    id = auth.uid()
    or (
      restricted_until is null
      and not exists (
        select 1 from public.blocks b
        where (b.blocker_id = profiles.id and b.blocked_id = auth.uid())
           or (b.blocker_id = auth.uid() and b.blocked_id = profiles.id)
      )
    )
  );

create policy notification_settings_all on public.notification_settings
  for select to authenticated using (profile_id = auth.uid());

create policy push_tokens_own on public.push_tokens
  for select to authenticated using (profile_id = auth.uid());

create policy notifications_select on public.notifications
  for select to authenticated using (profile_id = auth.uid());
create policy notifications_update_read on public.notifications
  for update to authenticated using (profile_id = auth.uid());

-- ─────────────────────── Sosial qraf ───────────────────────

create policy friendships_select on public.friendships
  for select to authenticated
  using (requester_id = auth.uid() or addressee_id = auth.uid());

create policy blocks_select on public.blocks
  for select to authenticated using (blocker_id = auth.uid());

create policy matches_select on public.matches
  for select to authenticated using (a_id = auth.uid() or b_id = auth.uid());

-- ───────────────────────── Qruplar ────────────────────────

create policy groups_select on public.groups
  for select to authenticated using (true);
create policy groups_select_anon on public.groups
  for select to anon using (true);

create policy group_members_select on public.group_members
  for select to authenticated using (true);

-- ───────────────────────── Məkanlar ───────────────────────

create policy venues_select on public.venues
  for select to authenticated using (true);
create policy venues_select_anon on public.venues
  for select to anon using (true);

create policy venue_slots_select on public.venue_slots
  for select to authenticated using (true);
create policy venue_slots_select_anon on public.venue_slots
  for select to anon using (true);

create policy venue_reviews_access on public.venue_reviews
  for select to authenticated
  using (status = 'APPROVED' or author_id = auth.uid());

create policy venue_category_groups_select on public.venue_category_groups
  for select to authenticated using (true);
create policy venue_category_groups_anon on public.venue_category_groups
  for select to anon using (true);

-- ───────────────────────── Tədbirlər ──────────────────────

create policy events_select on public.events
  for select to authenticated using (true);

create policy event_participants_select on public.event_participants
  for select to authenticated using (true);

create policy saved_events_select on public.saved_events
  for select to authenticated using (profile_id = auth.uid());

create policy reviews_select on public.reviews
  for select to authenticated
  using (status = 'APPROVED' or author_id = auth.uid());

-- ───────────────────────── Turlar ─────────────────────────

create policy tours_select on public.tours
  for select to authenticated using (true);
create policy tours_select_anon on public.tours
  for select to anon using (true);
create policy tour_participants_select on public.tour_participants
  for select to authenticated using (true);

-- ───────────────────────── Çat ────────────────────────────

create policy conversations_select on public.conversations
  for select to authenticated
  using (exists (
    select 1 from public.conversation_participants cp
    where cp.conversation_id = conversations.id and cp.profile_id = auth.uid()
  ));

create policy conversation_participants_select on public.conversation_participants
  for select to authenticated using (profile_id = auth.uid());

create policy chat_messages_select on public.chat_messages
  for select to authenticated
  using (exists (
    select 1 from public.conversation_participants cp
    where cp.conversation_id = chat_messages.conversation_id
      and cp.profile_id = auth.uid()
  ));

-- ────────────────────── Kupon / rezervasiya ───────────────

create policy coupons_offers_active on public.coupons_offers
  for select to authenticated using (active = true);
create policy coupons_offers_active_anon on public.coupons_offers
  for select to anon using (active = true);

create policy user_coupons_select on public.user_coupons
  for select to authenticated using (profile_id = auth.uid());

create policy reservations_select on public.reservations
  for select to authenticated using (profile_id = auth.uid());

create policy share_claims_select on public.share_claims
  for select to authenticated using (claimed_by = auth.uid());

-- ────────────────────── Venue XP / XP ──────────────────────

create policy venue_xp_accounts_select on public.venue_xp_accounts
  for select to authenticated using (profile_id = auth.uid());

create policy xp_card_nonces_select on public.xp_card_nonces
  for select to authenticated using (profile_id = auth.uid());

-- ───────────────────────── QR / referral ──────────────────

create policy qr_tokens_select on public.qr_tokens
  for select to authenticated using (profile_id = auth.uid());

create policy referral_links_select on public.referral_links
  for select to authenticated using (inviter_id = auth.uid());

create policy referral_claims_select on public.referral_claims
  for select to authenticated
  using (inviter_id = auth.uid() or invitee_id = auth.uid());

-- ─────────────────── Təhlükəsizlik / moderasiya ───────────

create policy reports_insert on public.reports
  for insert to authenticated with check (reporter_id = auth.uid());
create policy reports_staff_select on public.reports
  for select to authenticated using (public.is_staff());
create policy reports_staff_update on public.reports
  for update to authenticated using (public.is_staff());

create policy admin_actions_staff on public.admin_actions
  for select to authenticated using (public.is_staff());

create policy activity_log_own on public.activity_log
  for select to authenticated using (profile_id = auth.uid());

-- ───────────────────────── V2 ekosistem ───────────────────

create policy community_posts_select on public.community_posts
  for select to authenticated using (true);

create policy community_post_replies_select on public.community_post_replies
  for select to authenticated using (true);

create policy community_post_bookmarks_select on public.community_post_bookmarks
  for select to authenticated using (profile_id = auth.uid());

-- ═══════════════════ GRANT MODELİ ══════════════════════════

-- Migration runner `postgres` rolundadır (serverdə supabase_admin üzvüdür);
-- rol keçidi bu əməliyyatın sonunadək davam edir. Üzv deyilsə — aydın
-- xəta ilə dayan (yarı-iş qalmır).
do $$
begin
  if current_user <> 'supabase_admin' then
    if pg_has_role('supabase_admin', 'member') then
      perform set_config('role', 'supabase_admin', true);
    else
      raise exception '0102: migration rolu "%" supabase_admin üzvü deyil', current_user;
    end if;
  end if;
end $$;

-- 1) Əvvəlcə hər şeyi al, sonra dəqiq ver.
revoke all on all tables in schema public from anon, authenticated;

-- 2) Referens cədvəllər + ictimai oxunuşlar — hər iki rol.
grant select on public.categories, public.levels,
  public.venue_category_groups, public.venues, public.venue_slots,
  public.coupons_offers
to anon, authenticated;

-- 3) authenticated üçün oxunuşlar (yuxarıdakılar daxil).
grant select on public.profiles, public.user_interests,
  public.friendships, public.blocks, public.matches,
  public.notification_settings, public.push_tokens, public.notifications,
  public.groups, public.group_members,
  public.events, public.event_participants, public.saved_events, public.reviews,
  public.tours, public.tour_participants,
  public.conversations, public.conversation_participants, public.chat_messages,
  public.user_coupons, public.reservations, public.share_claims,
  public.venue_xp_accounts, public.xp_card_nonces,
  public.qr_tokens, public.referral_links, public.referral_claims,
  public.activity_log, public.community_posts, public.community_post_replies,
  public.community_post_bookmarks
to authenticated;

-- 4) profiles: SÜTUN səviyyəli grant (D-225) — private sütunlar API-yə
--    çıxmır: birth_date, login_streak, last_login_day, restricted_until,
--    restriction_reason, no_show_count, last_location, location_updated_at.
grant select (
  id, app_role, first_name, last_name, gender, bio, photo_count, photo_urls,
  city, status, university, work_field, languages, goals, personality,
  availability, group_size, budget, map_visibility, show_distance, xp,
  onboarded, profile_completed, created_at, updated_at, cover_image_key,
  username, height_cm, weight_kg, deletion_scheduled_at, map_lat, map_lng,
  intent_badge, social_links, last_seen_at, ui_lang
) on public.profiles to authenticated;

-- 5) XP-yazma cədvəlləri: app rollarına DML yoxdur (lint qayda 8).
revoke insert, update, delete on public.xp_events from authenticated;
revoke insert, update, delete on public.venue_xp_accounts from authenticated;
revoke insert, update, delete on public.venue_xp_ledger from authenticated;
revoke insert, update, delete on public.xp_card_nonces from authenticated;
revoke insert, update, delete on public.rate_limit_buckets from authenticated;

-- 6) Bağlı cədvəllər (grant YOXDUR — yalnız RPC/service_role):
--    swipes, invites, venue_xp_ledger, xp_events, rate_limit_buckets,
--    qr_secrets, analytics_events, user_notes, ship_shak_snaps,
--    media_moves, _qoshul_migrations.

-- 7) service_role (M4 servisi, RLS-i bypass edir): tam giriş.
grant all on all tables in schema public to service_role;
grant all on all sequences in schema public to service_role;

-- 8) Gələcək obyektlər üçün default (yeni cədvəl → authenticated oxuyur,
--    service_role tam; yeni funksiya → hər ikisi icra edir; anon — heç nə).
alter default privileges in schema public
  revoke all on tables from anon, authenticated, service_role;
alter default privileges in schema public
  grant select on tables to authenticated;
alter default privileges in schema public
  grant all on tables to service_role;
alter default privileges in schema public
  revoke all on sequences from anon, authenticated, service_role;
alter default privileges in schema public
  revoke all on functions from anon, authenticated, service_role;
alter default privileges in schema public
  grant execute on functions to authenticated;
alter default privileges in schema public
  grant execute on functions to service_role;

commit;
