-- ══════════════════════════════════════════════════════════════════
-- Qoshul.az — RLS + SİYASƏTLƏR + GRANTLAR (2026-11-29, sıfırdan yenidənqurma)
-- Qaydalar: hər şey `public` sxemində; hər cədvəldə PK + RLS;
-- FK-lar auth.users (Supabase) + daxili cədvəllərə.
-- ══════════════════════════════════════════════════════════════════
-- Hər cədvəldə RLS; siyasətlər əvvəlki audit-dən (dəyişməz)
CREATE OR REPLACE FUNCTION public.is_staff() RETURNS boolean
    LANGUAGE sql STABLE SECURITY DEFINER
    SET search_path TO 'public', 'api', 'extensions'
    AS $$
  select coalesce(
    (select p.role in ('MODERATOR','ADMIN') from public.profiles p where p.id = auth.uid()),
    false);
$$;
ALTER TABLE public._qoshul_migrations ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.admin_actions ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.ai_api_keys ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.blocks ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.categories ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.coupons_offers ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.event_participants ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.events ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.friendships ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.group_members ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.groups ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.invites ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.levels ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.matches ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.messages ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.notification_settings ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.notifications ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.profiles ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.push_tokens ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.rate_limit_buckets ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.reports ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.reservations ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.reviews ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.saved_events ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.share_claims ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.swipes ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.user_coupons ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.user_interests ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.venue_reviews ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.venue_slots ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.venue_xp_accounts ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.venue_xp_ledger ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.venues ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.xp_card_nonces ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.xp_events ENABLE ROW LEVEL SECURITY;

-- Siyasətlər
CREATE POLICY admin_actions_select ON public.admin_actions FOR SELECT TO authenticated USING (public.is_staff());
CREATE POLICY ai_api_keys_deny ON public.ai_api_keys FOR SELECT TO authenticated USING (false);
CREATE POLICY blocks_delete ON public.blocks FOR DELETE TO authenticated USING ((blocker_id = auth.uid()));
CREATE POLICY blocks_insert ON public.blocks FOR INSERT TO authenticated WITH CHECK ((blocker_id = auth.uid()));
CREATE POLICY blocks_select ON public.blocks FOR SELECT TO authenticated USING (((blocker_id = auth.uid()) OR (blocked_id = auth.uid())));
CREATE POLICY categories_select ON public.categories FOR SELECT TO authenticated USING (true);
CREATE POLICY coupons_offers_select ON public.coupons_offers FOR SELECT TO authenticated USING ((active = true));
CREATE POLICY event_participants_insert ON public.event_participants FOR INSERT TO authenticated WITH CHECK ((profile_id = auth.uid()));
CREATE POLICY event_participants_select ON public.event_participants FOR SELECT TO authenticated USING (((profile_id = auth.uid()) OR (EXISTS ( SELECT 1
   FROM public.events e
  WHERE ((e.id = event_participants.event_id) AND (e.host_profile_id = auth.uid()))))));
CREATE POLICY events_insert ON public.events FOR INSERT TO authenticated WITH CHECK ((host_profile_id = auth.uid()));
CREATE POLICY events_select ON public.events FOR SELECT TO authenticated USING (true);
CREATE POLICY events_write ON public.events TO authenticated USING (((host_profile_id = auth.uid()) OR public.is_staff())) WITH CHECK (((host_profile_id = auth.uid()) OR public.is_staff()));
CREATE POLICY friendships_select ON public.friendships FOR SELECT TO authenticated USING (((requester_id = auth.uid()) OR (addressee_id = auth.uid())));
CREATE POLICY group_members_select ON public.group_members FOR SELECT TO authenticated USING (true);
CREATE POLICY groups_select ON public.groups FOR SELECT TO authenticated USING (true);
CREATE POLICY invites_select ON public.invites FOR SELECT TO authenticated USING (((inviter_id = auth.uid()) OR (invitee_id = auth.uid())));
CREATE POLICY levels_select ON public.levels FOR SELECT TO authenticated USING (true);
CREATE POLICY matches_select ON public.matches FOR SELECT TO authenticated USING (((a_id = auth.uid()) OR (b_id = auth.uid())));
CREATE POLICY messages_select ON public.messages FOR SELECT TO authenticated USING (((sender_id = auth.uid()) OR (recipient_id = auth.uid()) OR ((kind = 'EVENT'::text) AND (event_id IN ( SELECT event_participants.event_id
   FROM public.event_participants
  WHERE ((event_participants.profile_id = auth.uid()) AND (event_participants.status = 'JOINED'::text))))) OR ((kind = 'GROUP'::text) AND (group_id IN ( SELECT group_members.group_id
   FROM public.group_members
  WHERE (group_members.profile_id = auth.uid()))))));
CREATE POLICY notif_settings_rw ON public.notification_settings TO authenticated USING ((profile_id = auth.uid())) WITH CHECK ((profile_id = auth.uid()));
CREATE POLICY notifications_select ON public.notifications FOR SELECT TO authenticated USING ((profile_id = auth.uid()));
CREATE POLICY notifications_select_self ON public.notifications FOR SELECT TO authenticated USING ((profile_id = auth.uid()));
CREATE POLICY notifications_update ON public.notifications FOR UPDATE TO authenticated USING ((profile_id = auth.uid())) WITH CHECK ((profile_id = auth.uid()));
CREATE POLICY offers_select ON public.coupons_offers FOR SELECT USING (true);
CREATE POLICY offers_write ON public.coupons_offers TO authenticated USING ((EXISTS ( SELECT 1
   FROM public.venues v
  WHERE ((v.id = coupons_offers.venue_id) AND ((v.managed_by = auth.uid()) OR public.is_staff()))))) WITH CHECK ((EXISTS ( SELECT 1
   FROM public.venues v
  WHERE ((v.id = coupons_offers.venue_id) AND ((v.managed_by = auth.uid()) OR public.is_staff())))));
CREATE POLICY profiles_select ON public.profiles FOR SELECT TO authenticated USING (((id = auth.uid()) OR (((restricted_until IS NULL) OR (restricted_until <= now())) AND (map_visibility <> 'OFF'::text) AND ((map_visibility = 'EVERYONE'::text) OR (EXISTS ( SELECT 1
   FROM public.matches m
  WHERE (((m.a_id = profiles.id) AND (m.b_id = auth.uid())) OR ((m.b_id = profiles.id) AND (m.a_id = auth.uid())))))) AND (NOT (EXISTS ( SELECT 1
   FROM public.blocks b
  WHERE (((b.blocker_id = profiles.id) AND (b.blocked_id = auth.uid())) OR ((b.blocked_id = profiles.id) AND (b.blocker_id = auth.uid())))))))));
CREATE POLICY profiles_update_self ON public.profiles FOR UPDATE TO authenticated USING ((id = auth.uid())) WITH CHECK (((id = auth.uid()) AND (xp = ( SELECT p.xp
   FROM public.profiles p
  WHERE (p.id = auth.uid()))) AND (NOT (restricted_until IS DISTINCT FROM ( SELECT p.restricted_until
   FROM public.profiles p
  WHERE (p.id = auth.uid())))) AND (no_show_count = ( SELECT p.no_show_count
   FROM public.profiles p
  WHERE (p.id = auth.uid()))) AND (NOT (phone_verified IS DISTINCT FROM ( SELECT p.phone_verified
   FROM public.profiles p
  WHERE (p.id = auth.uid())))) AND (login_streak = ( SELECT p.login_streak
   FROM public.profiles p
  WHERE (p.id = auth.uid()))) AND (role = ( SELECT p.role
   FROM public.profiles p
  WHERE (p.id = auth.uid())))));
CREATE POLICY push_tokens_all ON public.push_tokens TO authenticated USING ((profile_id = auth.uid())) WITH CHECK ((profile_id = auth.uid()));
CREATE POLICY rate_limit_buckets_deny ON public.rate_limit_buckets FOR SELECT TO authenticated USING (false);
CREATE POLICY reports_insert ON public.reports FOR INSERT TO authenticated WITH CHECK ((reporter_id = auth.uid()));
CREATE POLICY reports_select ON public.reports FOR SELECT TO authenticated USING (public.is_staff());
CREATE POLICY reports_update ON public.reports FOR UPDATE TO authenticated USING (public.is_staff()) WITH CHECK (public.is_staff());
CREATE POLICY reservations_select ON public.reservations FOR SELECT TO authenticated USING (((profile_id = auth.uid()) OR (EXISTS ( SELECT 1
   FROM public.venues v
  WHERE ((v.id = reservations.venue_id) AND ((v.managed_by = auth.uid()) OR public.is_staff()))))));
CREATE POLICY reviews_insert ON public.reviews FOR INSERT TO authenticated WITH CHECK ((author_id = auth.uid()));
CREATE POLICY reviews_select ON public.reviews FOR SELECT TO authenticated USING (((author_id = auth.uid()) OR public.is_staff() OR (EXISTS ( SELECT 1
   FROM public.event_participants ep
  WHERE ((ep.event_id = reviews.event_id) AND (ep.profile_id = auth.uid()) AND (ep.status = 'JOINED'::text) AND (ep.checked_in_at IS NOT NULL))))));
CREATE POLICY saved_events_owner ON public.saved_events TO authenticated USING ((auth.uid() = profile_id)) WITH CHECK ((auth.uid() = profile_id));
CREATE POLICY share_claims_select ON public.share_claims FOR SELECT TO authenticated USING (((claimed_by = auth.uid()) OR (EXISTS ( SELECT 1
   FROM (public.reservations r
     JOIN public.venues v ON ((v.id = r.venue_id)))
  WHERE ((r.id = share_claims.reservation_id) AND ((v.managed_by = auth.uid()) OR public.is_staff()))))));
CREATE POLICY swipes_select ON public.swipes FOR SELECT TO authenticated USING ((swiper_id = auth.uid()));
CREATE POLICY user_coupons_select ON public.user_coupons FOR SELECT TO authenticated USING ((profile_id = auth.uid()));
CREATE POLICY user_interests_rw ON public.user_interests TO authenticated USING ((profile_id = auth.uid())) WITH CHECK ((profile_id = auth.uid()));
CREATE POLICY user_interests_select ON public.user_interests FOR SELECT TO authenticated USING ((profile_id = auth.uid()));
CREATE POLICY venue_reviews_insert ON public.venue_reviews FOR INSERT TO authenticated WITH CHECK ((author_id = auth.uid()));
CREATE POLICY venue_reviews_moderate ON public.venue_reviews FOR UPDATE TO authenticated USING (((author_id = auth.uid()) OR public.is_staff())) WITH CHECK (((author_id = auth.uid()) OR public.is_staff()));
CREATE POLICY venue_reviews_select ON public.venue_reviews FOR SELECT TO authenticated USING (((status = 'APPROVED'::text) OR (author_id = auth.uid())));
CREATE POLICY venue_slots_select ON public.venue_slots FOR SELECT USING (true);
CREATE POLICY venue_slots_write ON public.venue_slots TO authenticated USING ((EXISTS ( SELECT 1
   FROM public.venues v
  WHERE ((v.id = venue_slots.venue_id) AND ((v.managed_by = auth.uid()) OR public.is_staff()))))) WITH CHECK ((EXISTS ( SELECT 1
   FROM public.venues v
  WHERE ((v.id = venue_slots.venue_id) AND ((v.managed_by = auth.uid()) OR public.is_staff())))));
CREATE POLICY venue_xp_accounts_select ON public.venue_xp_accounts FOR SELECT TO authenticated USING ((profile_id = auth.uid()));
CREATE POLICY venue_xp_ledger_select ON public.venue_xp_ledger FOR SELECT TO authenticated USING ((EXISTS ( SELECT 1
   FROM public.venue_xp_accounts a
  WHERE ((a.id = venue_xp_ledger.account_id) AND (a.profile_id = auth.uid())))));
CREATE POLICY venues_select ON public.venues FOR SELECT USING (true);
CREATE POLICY venues_write ON public.venues TO authenticated USING (((managed_by = auth.uid()) OR public.is_staff())) WITH CHECK (((managed_by = auth.uid()) OR public.is_staff()));
CREATE POLICY xp_card_nonces_select ON public.xp_card_nonces FOR SELECT TO authenticated USING ((profile_id = auth.uid()));
CREATE POLICY xp_events_select ON public.xp_events FOR SELECT TO authenticated USING ((profile_id = auth.uid()));

-- ─── Qrantlar (Supabase modeli: RLS qoruyur, cədvəl səviyyəsi açıq) ───
GRANT USAGE ON SCHEMA public TO anon, authenticated, service_role;
GRANT SELECT ON ALL TABLES IN SCHEMA public TO anon, authenticated;
GRANT SELECT, INSERT, UPDATE, DELETE ON ALL TABLES IN SCHEMA public TO authenticated;
GRANT ALL ON ALL TABLES IN SCHEMA public TO service_role;
GRANT EXECUTE ON ALL FUNCTIONS IN SCHEMA public TO anon, authenticated, service_role;
ALTER DEFAULT PRIVILEGES IN SCHEMA public
    GRANT EXECUTE ON FUNCTIONS TO anon, authenticated, service_role;
ALTER DEFAULT PRIVILEGES IN SCHEMA public
    GRANT SELECT, INSERT, UPDATE, DELETE ON TABLES TO authenticated;

-- XP yazı cədvəlləri — yalnız funksiyalar yazır (qayda 8)
REVOKE INSERT, UPDATE, DELETE ON public.xp_events FROM authenticated;
REVOKE INSERT, UPDATE, DELETE ON public.venue_xp_accounts FROM authenticated;
REVOKE INSERT, UPDATE, DELETE ON public.venue_xp_ledger FROM authenticated;
REVOKE INSERT, UPDATE, DELETE ON public.xp_card_nonces FROM authenticated;
REVOKE INSERT, UPDATE, DELETE ON public.rate_limit_buckets FROM authenticated;
REVOKE INSERT, UPDATE, DELETE ON public.xp_events FROM anon;
REVOKE INSERT, UPDATE, DELETE ON public.venue_xp_accounts FROM anon;
REVOKE INSERT, UPDATE, DELETE ON public.venue_xp_ledger FROM anon;
REVOKE INSERT, UPDATE, DELETE ON public.xp_card_nonces FROM anon;
REVOKE INSERT, UPDATE, DELETE ON public.rate_limit_buckets FROM anon;
