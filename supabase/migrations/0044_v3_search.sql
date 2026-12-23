-- ════════════════════════════════════════════════════════════════════════
-- 0044_v3_search.sql — V3 AXIN AXTARIŞI (Faza 5; IG dili)
--
-- MƏQSƏD: Axın başlığındakı axtarış köhnə Kəşfə yönlənirdi (V0.99
-- qeydi: „axın axtarışı faza 2-də V3 search-inə çevriləcək“ — bu
-- miqrasiya həmin vədin server tərəfidir).
--   • feed_search    — POST axtarışı; sətir forması feed_page ilə
--                     BİRDİR (eyni aliaslar → app tərəfində EYNİ
--                     parser — parse yeri birdir qaydası, V0.99 dərsi)
--   • people_search_v3 — İSTİFADƏÇİ axtarışı; avatar, ad, username,
--                     şəhər; blok-filtri + onboarded (search_users
--                     predikatının pariteti, V3 forması)
--
-- QORUNMA: blocks (iki istiqamət), onboarded, map_visibility.
-- ════════════════════════════════════════════════════════════════════════

CREATE OR REPLACE FUNCTION public.feed_search(p_query text, p_limit integer)
RETURNS jsonb
LANGUAGE plpgsql
STABLE
SECURITY DEFINER
SET search_path TO 'public', 'api', 'extensions'
AS $function$
declare
  me uuid := auth.uid();
  q text := lower(btrim(coalesce(p_query, '')));
  lim int := least(greatest(coalesce(p_limit, 30), 1), 50);
begin
  if me is null then raise exception 'NOT_AUTHENTICATED'; end if;
  if length(q) < 2 then return '[]'::jsonb; end if;

  return coalesce((
    select jsonb_agg(to_jsonb(t))
    from (
      select p.id, p.author_id,
             (pr.first_name || ' ' || pr.last_name) as author_name,
             coalesce(pr.photo_urls, '[]'::jsonb) -> 0 ->> 0 as author_avatar,
             coalesce(pr.username, '') as author_username,
             coalesce(pr.personality ->> 'type', '') as author_mbti,
             p.content_text, p.media_urls, p.linked_event_id, p.linked_venue_id,
             p.likes_count, p.replies_count, p.reposts_count,
             (auth.uid() = any (p.liked_by)) as liked_by_me,
             exists (select 1 from public.community_post_bookmarks b
                      where b.post_id = p.id and b.profile_id = auth.uid()) as bookmarked_by_me,
             to_char(p.created_at at time zone 'UTC', 'YYYY-MM-DD"T"HH24:MI:SS"Z"') as created_at,
             to_char(p.created_at at time zone 'UTC', 'YYYY-MM-DD"T"HH24:MI:SS.US"Z"') as cur
        from public.community_posts p
        join public.profiles pr on pr.id = p.author_id
       where pr.onboarded
         and not exists (
           select 1 from public.blocks b
           where (b.blocker_id = p.author_id and b.blocked_id = me)
              or (b.blocked_id = p.author_id and b.blocker_id = me))
         and (lower(p.content_text) like '%' || q || '%'
              or lower(coalesce(pr.username, '')) like '%' || q || '%')
       order by p.created_at desc, p.id desc
       limit lim
    ) t
  ), '[]'::jsonb);
end;
$function$;
REVOKE ALL ON FUNCTION public.feed_search(text, integer) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.feed_search(text, integer) TO authenticated, service_role;

CREATE OR REPLACE FUNCTION public.people_search_v3(p_query text)
RETURNS jsonb
LANGUAGE plpgsql
STABLE
SECURITY DEFINER
SET search_path TO 'public', 'api', 'extensions'
AS $function$
declare
  me uuid := auth.uid();
  q text := btrim(coalesce(p_query, ''));
begin
  if me is null then raise exception 'NOT_AUTHENTICATED'; end if;
  if length(q) < 2 then return '[]'::jsonb; end if;

  return coalesce((
    select jsonb_agg(to_jsonb(t))
    from (
      select p.id,
             (p.first_name || ' ' || coalesce(p.last_name, ''))::text as full_name,
             coalesce(p.username, '') as username,
             coalesce(p.photo_urls, '[]'::jsonb) -> 0 ->> 0 as avatar,
             coalesce(p.city, '') as city
        from public.profiles p
       where p.id <> me
         and p.onboarded
         and p.map_visibility <> 'OFF'
         and not exists (
           select 1 from public.blocks b
           where (b.blocker_id = p.id and b.blocked_id = me)
              or (b.blocked_id = p.id and b.blocker_id = me))
         and (
           p.username like lower(q) || '%'
           or (p.first_name || ' ' || coalesce(p.last_name, '')) ilike '%' || q || '%'
         )
       order by (case when p.username like lower(q) || '%' then 0 else 1 end),
                p.username nulls last
       limit 15
    ) t
  ), '[]'::jsonb);
end;
$function$;
REVOKE ALL ON FUNCTION public.people_search_v3(text) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.people_search_v3(text) TO authenticated, service_role;
