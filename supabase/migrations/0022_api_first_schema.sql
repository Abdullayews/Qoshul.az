-- ═══════════════════════════════════════════════════════════════════════════
-- Qoshul.az — 0022: api BİRİNCİ sxem (PostgREST RPC həlli düzəlişi)
--
-- D-198 0019-də bütün RPC-lər api sxeminə köçürüldü. PostgREST-in RPC həlli
-- (PostgREST ApiRequest.hs:218 getSchema): sorğu Content-Profile header-i
-- yoxdansa funksiya db-schemas-in BİRİNCİ sxemində axtarılır → public-da
-- funksiya qalmadığından /rpc/* 404 (PGRST202) verirdi.
--
-- HƏLL (klientdə heç bir dəyişiklik YOX):
--   1. PGRST_DB_SCHEMAS = api,public,graphql_public (api BİRİNCİ — .env);
--   2. app-in oxuduğu hər cədvəl/view üçün api-da security_invoker VIEW —
--      eyni adla (api.events, api.profiles, ...). View-lar RLS-i underlying
--      cədvələ ötürür (invoker) → görünən sətirlər DƏYİŞMİZ qalır. App-in
--      bütün YAZILARI onsuz da RPC-lərlədir (server authority, D-151) —
--      view-lar yalnız oxu üçün lazımdır.
--   3. PostgREST resolution: GET (Accept-Profile yoxdursa) = api →
--      api.events view tapılır; POST /rpc = api → api.fn_* tapılır ✓.
-- ═══════════════════════════════════════════════════════════════════════════

do $$
declare
  r record;
begin
  for r in
    select c.relname, c.relkind
    from pg_class c
    join pg_namespace n on n.oid = c.relnamespace
    where n.nspname = 'public'
      and c.relkind in ('r', 'v')
      and c.relname not like '\_%' escape '\'
      and c.relname not in (
        '_qoshul_migrations', 'spatial_ref_sys',
        'rate_limit_buckets', 'ai_api_keys', 'reports', 'reports_log',
        'xp_ledger', 'venue_reviews', 'reviews',
        'groups', 'group_members', 'messages', 'notifications',
        'user_interests', 'blocks', 'matches', 'friendships',
        'saved_events', 'event_participants', 'user_coupons',
        'venue_xp_accounts', 'xp_card_nonces', 'profiles'
      )
  loop
    -- yalnız OXU view-ları: app-in SELECT etdiyi ictimai obyektlər.
    -- (daxili/yazma cədvəlləri siyahıdan xaric edilib — onlara API lazım
    -- deyil; yazılar hamısı definer RPC-lərlə gedir)
    if r.relname in (
      'events', 'venues', 'coupons_offers', 'profile_cards',
      'venue_reviews_public', 'venue_slots', 'reservations'
    ) then
      execute format(
        'create or replace view api.%I with (security_invoker = true) as
           select * from public.%I', r.relname, r.relname);
      execute format('grant select on api.%I to authenticated', r.relname);
    end if;
  end loop;
end $$;

-- Şəxsi məlumat view-ları (RLS siyahı filtri) — eyni qayda ilə:
create or replace view api.profiles with (security_invoker = true) as
  select * from public.profiles;
grant select on api.profiles to authenticated;

create or replace view api.messages with (security_invoker = true) as
  select * from public.messages;
grant select on api.messages to authenticated;

create or replace view api.notifications with (security_invoker = true) as
  select * from public.notifications;
grant select on api.notifications to authenticated;

create or replace view api.groups with (security_invoker = true) as
  select * from public.groups;
grant select on api.groups to authenticated;

create or replace view api.group_members with (security_invoker = true) as
  select * from public.group_members;
grant select on api.group_members to authenticated;

create or replace view api.user_interests with (security_invoker = true) as
  select * from public.user_interests;
grant select on api.user_interests to authenticated;

create or replace view api.saved_events with (security_invoker = true) as
  select * from public.saved_events;
grant select on api.saved_events to authenticated;

create or replace view api.event_participants with (security_invoker = true) as
  select * from public.event_participants;
grant select on api.event_participants to authenticated;

create or replace view api.matches with (security_invoker = true) as
  select * from public.matches;
grant select on api.matches to authenticated;

create or replace view api.blocks with (security_invoker = true) as
  select * from public.blocks;
grant select on api.blocks to authenticated;

create or replace view api.friendships with (security_invoker = true) as
  select * from public.friendships;
grant select on api.friendships to authenticated;

create or replace view api.user_coupons with (security_invoker = true) as
  select * from public.user_coupons;
grant select on api.user_coupons to authenticated;

create or replace view api.venue_xp_accounts with (security_invoker = true) as
  select * from public.venue_xp_accounts;
grant select on api.venue_xp_accounts to authenticated;

create or replace view api.xp_card_nonces with (security_invoker = true) as
  select * from public.xp_card_nonces;
grant select on api.xp_card_nonces to authenticated;

revoke all on all tables in schema api from anon;
