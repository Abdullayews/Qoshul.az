-- ════════════════════════════════════════════════════════════════════════
-- 0042_v3_feed_cursor.sql — V3 AXIN: Instagram/TikTok pagination modeli
-- (istifadəçi direktivi: „hərşeyi sıfırdan yarat, IG/TikTok server+app
-- məntiqi ilə“; docs/V3_ARCHITECTURE.md §B)
--
-- 1) feed_page — OFFSET yox, KEYSET CURSOR: (created_at, id) cütü üzrə
--    sabit sıra (scroll zamanı tərəzmə YOX — TikTok dili). İkiqat çağırış
--    idempotentdir (eyni cursor → eyni səhifə). next_cursor null → son.
-- 2) snaps_bar — stories bar (IG dili): öz snap-larım BİRİNCİ, sonra
--    görünməmiş göndərənlər; göndərənə görə qruplanmış elementlər +
--    halqa vəziyyəti (unviewed_count) + media_url (köhnə tray-da yox idi!).
-- RLS: security invoker — authenticated öz görmə haqqı ilə (auth.uid()).
-- ════════════════════════════════════════════════════════════════════════

-- ── 1) AXIN SƏHİFƏSİ (keyset cursor) ──────────────────────────────────
create or replace function public.feed_page(p_cursor text, p_limit integer)
returns jsonb
language plpgsql
stable
security invoker
set search_path = public
as $$
declare
  c_ts timestamptz;
  c_id text;
  lim int := least(greatest(coalesce(p_limit, 12), 1), 30);
  rows jsonb;
  n int;
  last_kept jsonb;
  next_cursor text;
begin
  -- cursor: 'created_at|id'; null/boş → ilk səhifə
  if p_cursor is not null and p_cursor <> '' then
    c_ts := split_part(p_cursor, '|', 1)::timestamptz;
    c_id  := split_part(p_cursor, '|', 2);
  end if;

  select coalesce(jsonb_agg(to_jsonb(t)), '[]'::jsonb) into rows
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
           -- V3 FIX: cursor MİKROSONİYA dəqiqliyi daşımalı (to_char saniyə
           -- kəsəndə eyni saniyədəki postlar cursor-dən gələcək sayılıb
           -- səhifə 2 boş qayıdırdı — keyset pozulurdu)
           to_char(p.created_at at time zone 'UTC', 'YYYY-MM-DD"T"HH24:MI:SS.US"Z"') as cur
      from public.community_posts p
      join public.profiles pr on pr.id = p.author_id
     where c_ts is null or (p.created_at, p.id) < (c_ts, c_id)
     order by p.created_at desc, p.id desc
     limit lim + 1
  ) t;

  n := jsonb_array_length(coalesce(rows, '[]'::jsonb));
  if n > lim then
    -- limit+1 gəldi → daha var; son saxlanılan element cursor olur,
    -- artıq (lim+1)-inci element atılır
    last_kept := rows -> (n - 2);
    next_cursor := (last_kept ->> 'cur') || '|' || (last_kept ->> 'id');
    rows := rows - (n - 1);
    return jsonb_build_object('items', rows, 'next_cursor', next_cursor,
                              'has_more', true);
  else
    return jsonb_build_object('items', rows, 'next_cursor', null,
                              'has_more', false);
  end if;
end
$$;

-- ── 2) STORIES BAR (snaps_bar) ─────────────────────────────────────────
create or replace function public.snaps_bar()
returns jsonb
language sql
stable
security invoker
as $$
  select coalesce(jsonb_agg(to_jsonb(t)), '[]'::jsonb) from (
    -- öz snap-larım birinci (IG „sənin hekayən“), sonra görünməmiş göndərənlər
    select s.sender_id, s.sender_name, s.sender_avatar,
           bool_or(s.sender_id = auth.uid()) as is_me,
           count(*) filter (where not s.viewed_by::text
             like '%"' || auth.uid()::text || '"%') as unviewed_count,
           jsonb_agg(jsonb_build_object(
             'id', s.id, 'media_url', s.media_url, 'caption', s.caption,
             'viewed', s.viewed_by::text like '%"' || auth.uid()::text || '"%',
             'expires_at', to_char(s.expires_at at time zone 'UTC',
                                    'YYYY-MM-DD"T"HH24:MI:SS"Z"')
           ) order by s.created_at) as items
      from public.ship_shak_snaps s
     where s.expires_at > now()
       and (s.sender_id = auth.uid()
            or auth.uid() = any (s.allowed_viewer_ids))
     group by s.sender_id, s.sender_name, s.sender_avatar
     order by is_me desc, unviewed_count desc, max(s.created_at) desc
     limit 20
  ) t
$$;
