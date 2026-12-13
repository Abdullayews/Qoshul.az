-- ═══════════════════════════════════════════════════════════════════
-- 0112_storage.sql — media bucket-ləri + siyasətlər + realtime +
-- funksiya grant/lock siyahısı (son qala).
--
-- MEDIA QOVLUQ KONVENSİYASI (docs/operations/media-management.md):
--   avatars/{username}/avatar-{ts}.jpg | photo-{ts}.jpg
--   covers/{username}/cover-{ts}.jpg
--   snaps/{username}/snap-{ts}-{i}.jpg
--   posts/{username}/post-{ts}-{i}.jpg
--   event-media/{username}/staging-event-{ts}-{i}.jpg   (yükləmə)
--   event-media/e/{slug}/foto-01.jpg | video-01.mp4    (yekun)
-- İstifadəçi YALNIZ öz uid/username qovluğuna yaza bilər;
-- event-media/e/... yalnız M4 (service_role) yaradır.
-- Username dəyişəndə media_queue_user_moves köçürmə növbəsi yaradır.
-- ═══════════════════════════════════════════════════════════════════

insert into storage.buckets (id, name, public, file_size_limit, allowed_mime_types)
values
  ('avatars', 'avatars', true, 5242880,
    array['image/jpeg', 'image/png', 'image/webp']),
  ('covers', 'covers', true, 10485760,
    array['image/jpeg', 'image/png', 'image/webp']),
  ('event-media', 'event-media', true, 52428800,
    array['image/jpeg', 'image/png', 'image/webp', 'video/mp4']),
  ('snaps', 'snaps', true, 10485760,
    array['image/jpeg', 'image/png', 'image/webp']),
  ('posts', 'posts', true, 20971520,
    array['image/jpeg', 'image/png', 'image/webp'])
on conflict (id) do nothing;

-- ─────────── Own-folder siyasətləri (bütün bucketlər) ───────────

do $$
declare
  b text;
begin
  foreach b in array array['avatars', 'covers', 'event-media', 'snaps', 'posts'] loop
    execute format('drop policy if exists %I on storage.objects', b || '_select_own');
    execute format('drop policy if exists %I on storage.objects', b || '_insert_own');
    execute format('drop policy if exists %I on storage.objects', b || '_update_own');
    execute format('drop policy if exists %I on storage.objects', b || '_delete_own');

    execute format($f$
      create policy %I on storage.objects for select to authenticated
      using (bucket_id = %L and (
        (storage.foldername(name))[1] = auth.uid()::text
        or (storage.foldername(name))[1] = public.my_username()))
    $f$, b || '_select_own', b);

    execute format($f$
      create policy %I on storage.objects for insert to authenticated
      with check (bucket_id = %L and (
        (storage.foldername(name))[1] = auth.uid()::text
        or (storage.foldername(name))[1] = public.my_username()))
    $f$, b || '_insert_own', b);

    execute format($f$
      create policy %I on storage.objects for update to authenticated
      using (bucket_id = %L and (
        (storage.foldername(name))[1] = auth.uid()::text
        or (storage.foldername(name))[1] = public.my_username()))
    $f$, b || '_update_own', b);

    execute format($f$
      create policy %I on storage.objects for delete to authenticated
      using (bucket_id = %L and (
        (storage.foldername(name))[1] = auth.uid()::text
        or (storage.foldername(name))[1] = public.my_username()))
    $f$, b || '_delete_own', b);
  end loop;
end $$;

-- ─────────────────────── Realtime (typing) ───────────────────────

do $$
begin
  alter publication supabase_realtime add table public.chat_messages;
exception
  when undefined_object then null;  -- lokal testdə nəşr yoxdur
end $$;

-- ═══════════════ FUNKSİYA GRANT/LOCK SİYAHISI ═══════════════════
--
-- Model: anon → HİÇ BİR funksiya; authenticated → AŞAĞIDAKI icazəli
-- dəst (app kontraktı); qalanları yalnız service_role (M4 + daxili).

revoke execute on all functions in schema public from anon, authenticated;
grant execute on all functions in schema public to service_role;

grant execute on function public.load_home() to authenticated;
grant execute on function public.daily_login() to authenticated;
grant execute on function public.record_swipe(uuid, boolean) to authenticated;
grant execute on function public.join_event(text) to authenticated;
grant execute on function public.leave_event(text) to authenticated;
grant execute on function public.save_event(text) to authenticated;
grant execute on function public.save_prefs(text, boolean, text) to authenticated;
grant execute on function public.check_in_event(text, double precision, double precision) to authenticated;
grant execute on function public.create_event(text, text, text, text, date, text, int, text, int, text, text, text, text, boolean, text, jsonb, double precision, double precision, text, text, jsonb, text, int) to authenticated;
grant execute on function public.set_event_image(text, text) to authenticated;
grant execute on function public.preview_spend(text, int, int) to authenticated;
grant execute on function public.spend_venue_xp(text, int, int, text, text) to authenticated;
grant execute on function public.buy_coupon(text) to authenticated;
grant execute on function public.finish_activity(text, uuid[]) to authenticated;
grant execute on function public.issue_xp_card_nonce(text) to authenticated;
grant execute on function public.consume_xp_card_nonce(text) to authenticated;
grant execute on function public.create_reservation(text, date, text, int, text, text, text, text) to authenticated;
grant execute on function public.confirm_reservation(text) to authenticated;
grant execute on function public.use_reservation(text) to authenticated;
grant execute on function public.cancel_reservation(text) to authenticated;
grant execute on function public.mark_no_show(text) to authenticated;
grant execute on function public.claim_share(text) to authenticated;
grant execute on function public.add_review(text, int, text) to authenticated;
grant execute on function public.report(text, uuid, text, text) to authenticated;
grant execute on function public.block_user(uuid) to authenticated;
grant execute on function public.unblock_user(uuid) to authenticated;
grant execute on function public.send_message(text, text, text, uuid, text) to authenticated;
grant execute on function public.chat_open(text, text, text, uuid) to authenticated;
grant execute on function public.chat_send(text, text, text, uuid, text) to authenticated;
grant execute on function public.chat_history(uuid, bigint, int) to authenticated;
grant execute on function public.chat_conversations() to authenticated;
grant execute on function public.chat_mark_read(uuid) to authenticated;
grant execute on function public.chat_clear_for_me(uuid) to authenticated;
grant execute on function public.recontact_person(uuid) to authenticated;
grant execute on function public.community_chat_join(text) to authenticated;
grant execute on function public.guide_bot_ensure() to authenticated;
grant execute on function public.save_profile(jsonb) to authenticated;
grant execute on function public.set_avatar(text) to authenticated;
grant execute on function public.add_profile_photo(text) to authenticated;
grant execute on function public.set_cover(text) to authenticated;
grant execute on function public.set_photo_count() to authenticated;
grant execute on function public.update_location(double precision, double precision) to authenticated;
grant execute on function public.touch_presence() to authenticated;
grant execute on function public.delete_account() to authenticated;
grant execute on function public.cancel_account_deletion() to authenticated;
grant execute on function public.people_for_you(int) to authenticated;
grant execute on function public.search_users(text) to authenticated;
grant execute on function public.search_groups(text) to authenticated;
grant execute on function public.people_search_v3(text) to authenticated;
grant execute on function public.read_swipes() to authenticated;
grant execute on function public.read_pass_history() to authenticated;
grant execute on function public.request_friend(uuid) to authenticated;
grant execute on function public.respond_friend(uuid, boolean) to authenticated;
grant execute on function public.remove_friend(uuid) to authenticated;
grant execute on function public.create_group(text, text, text, text) to authenticated;
grant execute on function public.join_group(text) to authenticated;
grant execute on function public.leave_group(text) to authenticated;
grant execute on function public.venues_nearby(double precision, double precision, text, int) to authenticated;
grant execute on function public.add_venue_review(text, int, text) to authenticated;
grant execute on function public.create_invite() to authenticated;
grant execute on function public.create_referral_link() to authenticated;
grant execute on function public.my_referral_links() to authenticated;
grant execute on function public.claim_referral(text) to authenticated;
grant execute on function public.confirm_referral() to authenticated;
grant execute on function public.qr_issue(text, text, int) to authenticated;
grant execute on function public.qr_verify(text, text, text, boolean) to authenticated;
grant execute on function public.notes_set(text, text) to authenticated;
grant execute on function public.notes_tray() to authenticated;
grant execute on function public.snaps_send(text, text, text, text, uuid[]) to authenticated;
grant execute on function public.snaps_tray() to authenticated;
grant execute on function public.snaps_view(uuid) to authenticated;
grant execute on function public.snaps_bar() to authenticated;
grant execute on function public.posts_create(text, jsonb, text, text) to authenticated;
grant execute on function public.posts_like(text) to authenticated;
grant execute on function public.posts_reply(text, text) to authenticated;
grant execute on function public.posts_repost(text) to authenticated;
grant execute on function public.posts_bookmark(text) to authenticated;
grant execute on function public.posts_feed(int, int) to authenticated;
grant execute on function public.posts_by_author(uuid) to authenticated;
grant execute on function public.replies_by_author(uuid) to authenticated;
grant execute on function public.replies_list(text) to authenticated;
grant execute on function public.feed_page(text, int) to authenticated;
grant execute on function public.feed_search(text, int) to authenticated;
grant execute on function public.tours_create(text, text, text, text, jsonb, text, timestamptz, int, int, jsonb, int, text, int, text, text, text, double precision, double precision) to authenticated;
grant execute on function public.tours_join(text) to authenticated;
grant execute on function public.tours_leave(text) to authenticated;
grant execute on function public.tours_list(boolean) to authenticated;
grant execute on function public.assistant_reply(text) to authenticated;
grant execute on function public.recommend_events() to authenticated;
grant execute on function public.approve_participant(text, uuid) to authenticated;
grant execute on function public.record_activities(jsonb) to authenticated;
grant execute on function public.list_activity(int, bigint, text) to authenticated;
grant execute on function public.track_events(jsonb) to authenticated;
grant execute on function public.analytics_dashboard(int) to authenticated;
grant execute on function public.mark_notification_read(text) to authenticated;
grant execute on function public.mark_all_notifications_read() to authenticated;
grant execute on function public.set_notif_pref(text, boolean) to authenticated;

-- service-only (M4): award_xp, push_notification, moderate_review,
-- moderation_queue, expire_coupons, purge_used_coupons_30d,
-- purge_scheduled_accounts, purge_expired_ecosystem, grant_venue_xp,
-- grant_venue_xp_internal, match_candidates, register_invite,
-- media_queue_user_moves, media_queue_move, media_rewrite_refs,
-- media_orphans_scan, media_retry_move, media_move_status,
-- chat_ensure_conversation, chat_open_internal, post_row,
-- first_photo_url + trigger köməkçiləri.
