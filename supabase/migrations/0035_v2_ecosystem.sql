-- ════════════════════════════════════════════════════════════════════
-- QOSHUL V2.0 — 0035: ADDIM 2 — TAM EKOSİSTEM DATA QATI
-- (docs/QOSHUL_V2_MASTER_SPEC.md, Addım 2/8 — BÖLMƏ 02/03)
--
--   1) user_notes — 24 saatlıq status qeydləri (maks. 60 simvol;
--      audience: friends | close_friends; created_at + 24h → auto-purge).
--   2) ship_shak_snaps — 1x tək səfərlik anlıq foto (media_url, caption
--      80, linked_event/venue, allowed_viewer_ids[], viewed_by jsonb,
--      24h). MƏXFİLİK: media yalnız snaps_view RPC-dən BİR DƏFƏ
--      qaytarılır — viewed_by-ya düşən istifadəçi bir daha aça bilməz.
--   3) community_posts + community_post_replies + bookmarks — icma
--      paylaşım lenti (mətn + maks. 4 şəkil + bağlı tədbir/məkan).
--   4) coin_transactions — VIEW (xp_events jurnalı üstündən V2
--      action_type xəritəsi; İKİNCİ KİTAB YOX — award_xp tək avtoritet).
--   5) tours + tour_participants — tur şirkəti və icma ekskursiyaları
--      (marşrut, müddət, daxil olan xidmətlər, canlı yer sayğacı,
--      chat_room_id — qoşulanda avtomatik qrup çatı).
--   6) conversations genişlənməsi: tour_id + community_key + title —
--      tur qrup çatları və „Şəhər İcması“ çatları GROUP növündə.
--   7) RPC-lər: notes_set/notes_tray · snaps_send/snaps_view/snaps_tray
--      · posts_create/feed/like/reply/repost/bookmark/by_author ·
--      replies_by_author · tours_create/join/leave/list ·
--      community_chat_join · purge_expired_ecosystem.
--   8) Storage: „snaps“ və „posts“ bucket-ləri (öz qovluğuna yazma).
--
-- PostgREST kontraktı (T2 dərsi): DEFAULT arqument YOX; klient TAM
-- açar dəstini göndərir (JsonNull daxil). Bütün fayl idempotentdir.
-- ════════════════════════════════════════════════════════════════════
BEGIN;

DO $$
BEGIN
    IF current_user <> 'supabase_admin' THEN
        IF pg_has_role('supabase_admin', 'MEMBER') THEN
            PERFORM set_config('role', 'supabase_admin', true);
        ELSE
            RAISE EXCEPTION '0035: the migration role "%" is not a member of supabase_admin; run this file as supabase_admin', current_user;
        END IF;
    END IF;
END $$;

-- ── 1) user_notes — 24 saatlıq status qeydləri ─────────────────────
CREATE TABLE IF NOT EXISTS public.user_notes (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    user_id uuid NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    user_name text NOT NULL DEFAULT '',
    user_avatar text NOT NULL DEFAULT '',
    text varchar(60) NOT NULL,
    audience text NOT NULL DEFAULT 'friends'
        CONSTRAINT user_notes_audience_chk CHECK (audience IN ('friends', 'close_friends')),
    created_at timestamptz DEFAULT now() NOT NULL,
    expires_at timestamptz NOT NULL,
    CONSTRAINT user_notes_pkey PRIMARY KEY (id)
);
-- Bir istifadəçinin YALNIZ bir aktiv qeydi — tək qeydi RPC səviyyəsində
-- qoruyuruq: notes_set əvvəl köhnə/qeyri-aktiv qeydləri silir, sonra
-- yazır. (Partial index `WHERE expires_at > now()` MÜMKÜN DEYİL — now()
-- STABLE-dır, index predikatında yalnız IMMUTABLE funksiyalara icazə
-- var; unikal index-in RPC tərəfindən saxlanması eyni qətiyyəti verir.)

-- ── 2) ship_shak_snaps — 1x tək səfərlik anlıq foto ────────────────
CREATE TABLE IF NOT EXISTS public.ship_shak_snaps (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    sender_id uuid NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    sender_name text NOT NULL DEFAULT '',
    sender_avatar text NOT NULL DEFAULT '',
    media_url text NOT NULL,
    caption varchar(80) NOT NULL DEFAULT '',
    linked_event_id text REFERENCES public.events(id) ON DELETE SET NULL,
    linked_venue_id text REFERENCES public.venues(id) ON DELETE SET NULL,
    allowed_viewer_ids uuid[] NOT NULL DEFAULT '{}',
    viewed_by jsonb NOT NULL DEFAULT '[]',
    created_at timestamptz DEFAULT now() NOT NULL,
    expires_at timestamptz NOT NULL,
    CONSTRAINT ship_shak_snaps_pkey PRIMARY KEY (id),
    CONSTRAINT snaps_media_https_chk CHECK (media_url ~ '^https?://'),
    CONSTRAINT snaps_expires_chk CHECK (expires_at <= created_at + interval '24 hours')
);
CREATE INDEX IF NOT EXISTS snaps_sender_idx ON public.ship_shak_snaps (sender_id, created_at DESC);
CREATE INDEX IF NOT EXISTS snaps_active_idx ON public.ship_shak_snaps (expires_at);

-- ── 3) community_posts + replies + bookmarks ──────────────────────
CREATE TABLE IF NOT EXISTS public.community_posts (
    id text DEFAULT public.ulid() NOT NULL,
    author_id uuid NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    content_text varchar(2000) NOT NULL,
    media_urls jsonb NOT NULL DEFAULT '[]',
    linked_event_id text REFERENCES public.events(id) ON DELETE SET NULL,
    linked_venue_id text REFERENCES public.venues(id) ON DELETE SET NULL,
    likes_count integer NOT NULL DEFAULT 0,
    liked_by uuid[] NOT NULL DEFAULT '{}',
    replies_count integer NOT NULL DEFAULT 0,
    reposts_count integer NOT NULL DEFAULT 0,
    created_at timestamptz DEFAULT now() NOT NULL,
    CONSTRAINT community_posts_pkey PRIMARY KEY (id),
    CONSTRAINT posts_text_chk CHECK (char_length(btrim(content_text)) >= 1),
    CONSTRAINT posts_media_chk CHECK (jsonb_array_length(media_urls) <= 4)
);
CREATE INDEX IF NOT EXISTS posts_feed_idx ON public.community_posts (created_at DESC);
CREATE INDEX IF NOT EXISTS posts_author_idx ON public.community_posts (author_id, created_at DESC);

CREATE TABLE IF NOT EXISTS public.community_post_replies (
    id text DEFAULT public.ulid() NOT NULL,
    post_id text NOT NULL REFERENCES public.community_posts(id) ON DELETE CASCADE,
    author_id uuid NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    body varchar(1000) NOT NULL,
    created_at timestamptz DEFAULT now() NOT NULL,
    CONSTRAINT community_post_replies_pkey PRIMARY KEY (id),
    CONSTRAINT replies_body_chk CHECK (char_length(btrim(body)) >= 1)
);
CREATE INDEX IF NOT EXISTS replies_post_idx ON public.community_post_replies (post_id, created_at ASC);
CREATE INDEX IF NOT EXISTS replies_author_idx ON public.community_post_replies (author_id, created_at DESC);

CREATE TABLE IF NOT EXISTS public.community_post_bookmarks (
    post_id text NOT NULL REFERENCES public.community_posts(id) ON DELETE CASCADE,
    profile_id uuid NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    created_at timestamptz DEFAULT now() NOT NULL,
    CONSTRAINT community_post_bookmarks_pkey PRIMARY KEY (post_id, profile_id)
);

-- ── 4) coin_transactions — V2 action_type görünüşü (jurnal üstündə) ─
-- Spec: {id, user_id, amount, action_type, description, created_at}.
-- Ayrıca cədvəl IKİNCİ kitab yaradardı (qayda 8) — xp_events tək
-- həqiqətdir; bu VIEW açar prefikslərini V2 action_type-a çevirir.
CREATE OR REPLACE VIEW public.coin_transactions WITH (security_invoker = 'true') AS
SELECT e.id,
       e.profile_id AS user_id,
       e.amount,
       CASE
           WHEN e.key LIKE 'daily-login%' THEN 'daily_login'
           WHEN e.key LIKE 'onboarding%' OR e.key = 'profile' THEN 'onboarding_complete'
           WHEN e.key LIKE 'quiz%' OR e.key LIKE 'personality%' THEN 'mbti_test'
           WHEN e.key LIKE 'ship-shak%' THEN 'first_ship_shak'
           WHEN e.key LIKE 'create-event%' THEN 'create_event'
           WHEN e.key LIKE 'qr%' OR e.key LIKE 'xp-card%' THEN 'partner_qr_scan'
           WHEN e.key LIKE 'coupon%' THEN 'coupon_redeem'
           WHEN e.key LIKE 'boost%' OR e.key LIKE 'finish%' THEN 'event_boost'
           ELSE 'other'
       END AS action_type,
       e.note AS description,
       e.at AS created_at
  FROM public.xp_events e;

-- ── 5) tours + tour_participants ───────────────────────────────────
CREATE TABLE IF NOT EXISTS public.tours (
    id text DEFAULT ('tur' || substr(replace(gen_random_uuid()::text, '-', ''), 1, 10)) NOT NULL,
    organizer_id uuid NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    organizer_type text NOT NULL DEFAULT 'community_user'
        CONSTRAINT tours_organizer_type_chk CHECK (organizer_type IN ('tour_company', 'community_user')),
    title varchar(120) NOT NULL,
    category text NOT NULL DEFAULT 'Tur',
    company varchar(120) NOT NULL DEFAULT '',
    description varchar(2000) NOT NULL DEFAULT '',
    route_points jsonb NOT NULL DEFAULT '[]',
    duration_text varchar(60) NOT NULL DEFAULT '',
    start_datetime timestamptz NOT NULL,
    price_azn integer NOT NULL DEFAULT 0,
    deposit_azn integer NOT NULL DEFAULT 0,
    included_services jsonb NOT NULL DEFAULT '[]',
    max_participants integer NOT NULL DEFAULT 10
        CONSTRAINT tours_capacity_chk CHECK (max_participants BETWEEN 2 AND 100),
    bus_type varchar(60) NOT NULL DEFAULT '',
    seat_count integer NOT NULL DEFAULT 0,
    phone varchar(40) NOT NULL DEFAULT '',
    whatsapp varchar(40) NOT NULL DEFAULT '',
    start_point varchar(160) NOT NULL DEFAULT '',
    lat double precision,
    lng double precision,
    chat_room_id uuid,
    cancelled boolean NOT NULL DEFAULT false,
    created_at timestamptz DEFAULT now() NOT NULL,
    CONSTRAINT tours_pkey PRIMARY KEY (id),
    CONSTRAINT tours_price_chk CHECK (price_azn >= 0)
);
CREATE INDEX IF NOT EXISTS tours_start_idx ON public.tours (start_datetime);
CREATE INDEX IF NOT EXISTS tours_organizer_idx ON public.tours (organizer_id);

CREATE TABLE IF NOT EXISTS public.tour_participants (
    tour_id text NOT NULL REFERENCES public.tours(id) ON DELETE CASCADE,
    profile_id uuid NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    joined_at timestamptz DEFAULT now() NOT NULL,
    CONSTRAINT tour_participants_pkey PRIMARY KEY (tour_id, profile_id)
);

-- ── 6) conversations: tur/icma otaqları üçün genişlənmə ────────────
ALTER TABLE public.conversations
    ADD COLUMN IF NOT EXISTS tour_id text REFERENCES public.tours(id) ON DELETE CASCADE,
    ADD COLUMN IF NOT EXISTS community_key text,
    ADD COLUMN IF NOT EXISTS title text;
CREATE INDEX IF NOT EXISTS conversations_community_idx
    ON public.conversations (community_key)
    WHERE community_key IS NOT NULL;
-- GROUP artıq: groups qrupu, tur otağı və ya icma otağı
ALTER TABLE public.conversations DROP CONSTRAINT IF EXISTS conversations_dm_check;
ALTER TABLE public.conversations
    ADD CONSTRAINT conversations_dm_check CHECK (
        (kind = 'DM' AND dm_key IS NOT NULL) OR
        (kind = 'EVENT' AND event_id IS NOT NULL) OR
        (kind = 'GROUP' AND (group_id IS NOT NULL OR tour_id IS NOT NULL
                             OR community_key IS NOT NULL))
    );

-- ═══════════════════════ RLS SİYASƏTLƏRİ ═══════════════════════════

ALTER TABLE public.user_notes ENABLE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS user_notes_self ON public.user_notes;
CREATE POLICY user_notes_self ON public.user_notes
    FOR SELECT TO authenticated
    USING (
        user_id = auth.uid()
        -- dostların aktiv qeydləri (ACCEPTED dostluq hər iki istiqamət)
        OR exists (
            select 1 from public.friendships f
            where f.status = 'ACCEPTED'
              and ((f.requester_id = auth.uid() and f.addressee_id = user_notes.user_id)
                or (f.addressee_id = auth.uid() and f.requester_id = user_notes.user_id))
        )
    );
DROP POLICY IF EXISTS user_notes_write ON public.user_notes;
CREATE POLICY user_notes_write ON public.user_notes
    FOR ALL TO authenticated
    USING (user_id = auth.uid()) WITH CHECK (user_id = auth.uid());

ALTER TABLE public.ship_shak_snaps ENABLE ROW LEVEL SECURITY;
-- SİKRİT MƏXFİLİK QAYDASI (spec): media görüntüsü YALNIZ snaps_view RPC
-- (SECURITY DEFINER) tərəfindən, BİR DƏFƏ; cədvər sətri: göndərən +
-- auditoriya üzvləri oxuya bilər (tray üçün), expires_at > now() olmalı:
DROP POLICY IF EXISTS snaps_read ON public.ship_shak_snaps;
CREATE POLICY snaps_read ON public.ship_shak_snaps
    FOR SELECT TO authenticated
    USING (
        sender_id = auth.uid()
        OR (expires_at > now() AND auth.uid() = ANY (allowed_viewer_ids))
    );
DROP POLICY IF EXISTS snaps_write ON public.ship_shak_snaps;
CREATE POLICY snaps_write ON public.ship_shak_snaps
    FOR ALL TO authenticated
    USING (sender_id = auth.uid()) WITH CHECK (sender_id = auth.uid());

ALTER TABLE public.community_posts ENABLE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS posts_read ON public.community_posts;
CREATE POLICY posts_read ON public.community_posts FOR SELECT TO authenticated USING (true);
DROP POLICY IF EXISTS posts_write ON public.community_posts;
CREATE POLICY posts_write ON public.community_posts
    FOR ALL TO authenticated
    USING (author_id = auth.uid()) WITH CHECK (author_id = auth.uid());

ALTER TABLE public.community_post_replies ENABLE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS replies_read ON public.community_post_replies;
CREATE POLICY replies_read ON public.community_post_replies FOR SELECT TO authenticated USING (true);
DROP POLICY IF EXISTS replies_write ON public.community_post_replies;
CREATE POLICY replies_write ON public.community_post_replies
    FOR ALL TO authenticated
    USING (author_id = auth.uid()) WITH CHECK (author_id = auth.uid());

ALTER TABLE public.community_post_bookmarks ENABLE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS bookmarks_rw ON public.community_post_bookmarks;
CREATE POLICY bookmarks_rw ON public.community_post_bookmarks
    FOR ALL TO authenticated
    USING (profile_id = auth.uid()) WITH CHECK (profile_id = auth.uid());

ALTER TABLE public.tours ENABLE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS tours_read ON public.tours;
CREATE POLICY tours_read ON public.tours FOR SELECT TO authenticated USING (true);
DROP POLICY IF EXISTS tours_write ON public.tours;
CREATE POLICY tours_write ON public.tours
    FOR ALL TO authenticated
    USING (organizer_id = auth.uid()) WITH CHECK (organizer_id = auth.uid());

ALTER TABLE public.tour_participants ENABLE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS tour_parts_read ON public.tour_participants;
CREATE POLICY tour_parts_read ON public.tour_participants FOR SELECT TO authenticated USING (true);
DROP POLICY IF EXISTS tour_parts_write ON public.tour_participants;
CREATE POLICY tour_parts_write ON public.tour_participants
    FOR ALL TO authenticated
    USING (profile_id = auth.uid()) WITH CHECK (profile_id = auth.uid());

-- Yeni cədvəllər üçün oxuma hüququ (0033 qrant dili)
GRANT SELECT ON public.user_notes, public.ship_shak_snaps,
    public.community_posts, public.community_post_replies,
    public.community_post_bookmarks, public.tours, public.tour_participants
    TO authenticated;

-- ═══════════════════════ RPC: QEYDLƏR (24h) ═══════════════════════

-- Qeydi yaz/yenilə (aktiv pəncərədə tək qeyd; boş mətn = sil).
CREATE OR REPLACE FUNCTION public.notes_set(p_text text, p_audience text)
 RETURNS boolean
 LANGUAGE plpgsql SECURITY DEFINER
 SET search_path TO 'public', 'api', 'extensions'
AS $function$
declare me uuid := auth.uid(); v_text text;
begin
    if me is null then raise exception 'NOT_AUTHENTICATED'; end if;
    v_text := btrim(coalesce(p_text, ''));
    -- köhnəlmiş qeydləri təmizlə (aktiv-unique konfliktinin qarşısı)
    delete from public.user_notes
      where user_id = me and (expires_at <= now() or btrim(text) = '');
    if v_text = '' or char_length(v_text) > 60 then
        raise exception 'INVALID_INPUT: note 1-60 simvol';
    end if;
    delete from public.user_notes where user_id = me;
    insert into public.user_notes (user_id, text, audience)
    values (me, v_text,
            case when p_audience = 'close_friends' then 'close_friends' else 'friends' end);
    return true;
end $function$;

-- Zolaq üçün: mənim qeydim + dostların aktiv qeydləri (adlar/adlar).
CREATE OR REPLACE FUNCTION public.notes_tray()
 RETURNS jsonb
 LANGUAGE sql STABLE SECURITY DEFINER
 SET search_path TO 'public', 'api', 'extensions'
AS $function$
  select coalesce(jsonb_agg(to_jsonb(t)), '[]'::jsonb) from (
    select n.user_id, coalesce(nullif(n.user_name, ''), (p.first_name || ' ' || p.last_name)) as user_name,
           coalesce(nullif(n.user_avatar, ''), p.photo_urls -> 0 ->> 0, '') as user_avatar,
           n.text, n.audience,
           to_char(n.expires_at at time zone 'UTC', 'YYYY-MM-DD"T"HH24:MI:SS"Z"') as expires_at
      from public.user_notes n
      join public.profiles p on p.id = n.user_id
     where n.expires_at > now()
       and (n.user_id = auth.uid() or exists (
            select 1 from public.friendships f
            where f.status = 'ACCEPTED'
              and ((f.requester_id = auth.uid() and f.addressee_id = n.user_id)
                or (f.addressee_id = auth.uid() and f.requester_id = n.user_id))))
     order by n.user_id = auth.uid() desc, n.created_at desc
  ) t
$function$;

-- ═══════════════════════ RPC: ŞİP-ŞAK (1x) ════════════════════════

-- Snap göndər (+15 Coin: günün İLK paylaşımı — idempotent açar
-- 'ship-shak-<tarix>'; award_xp unikal pozuntunu udur).
CREATE OR REPLACE FUNCTION public.snaps_send(p_media_url text, p_caption text,
    p_linked_event_id text, p_linked_venue_id text, p_allowed_viewer_ids uuid[])
 RETURNS text
 LANGUAGE plpgsql SECURITY DEFINER
 SET search_path TO 'public', 'api', 'extensions'
AS $function$
declare me uuid := auth.uid(); v_id uuid; v_name text; v_avatar text;
begin
    if me is null then raise exception 'NOT_AUTHENTICATED'; end if;
    if coalesce(p_media_url, '') !~ '^https?://' then
        raise exception 'INVALID_INPUT: media_url https olmalıdır';
    end if;
    if array_length(coalesce(p_allowed_viewer_ids, '{}'), 1) is null then
        raise exception 'INVALID_INPUT: auditoriya boş ola bilməz';
    end if;
    select (first_name || ' ' || last_name),
           coalesce(photo_urls, '[]'::jsonb) -> 0 ->> 0
      into v_name, v_avatar
      from public.profiles where id = me;
    insert into public.ship_shak_snaps
        (sender_id, sender_name, sender_avatar, media_url, caption,
         linked_event_id, linked_venue_id, allowed_viewer_ids)
    values (me, coalesce(v_name, ''), coalesce(v_avatar, ''),
            p_media_url, left(btrim(coalesce(p_caption, '')), 80),
            p_linked_event_id, p_linked_venue_id, p_allowed_viewer_ids)
    returning id into v_id;
    -- +15 Qoshul Coin (günün ilk paylaşımı; təkrar = ikinci mükafat YOX)
    perform public.award_xp(me,
        'ship-shak-' || to_char(now(), 'YYYY-MM-DD'), 15,
        'Şip-Şak paylaşımı (günün ilki)');
    return v_id::text;
end $function$;

-- 1x BAXIŞ: media yalnız BİR dəfə qayıdır; baxış viewed_by-ya yazılır
-- (təkrar çağırış 'ALREADY_VIEWED' xətası verir — klient boz halqa çəkir).
CREATE OR REPLACE FUNCTION public.snaps_view(p_snap_id uuid)
 RETURNS jsonb
 LANGUAGE plpgsql SECURITY DEFINER
 SET search_path TO 'public', 'api', 'extensions'
AS $function$
declare me uuid := auth.uid(); v record;
begin
    if me is null then raise exception 'NOT_AUTHENTICATED'; end if;
    select * into v from public.ship_shak_snaps
     where id = p_snap_id and expires_at > now()
       and (sender_id = me or me = any (allowed_viewer_ids));
    if not found then raise exception 'NOT_FOUND'; end if;
    if v.viewed_by::text like '%"' || me::text || '"%' then
        raise exception 'ALREADY_VIEWED';
    end if;
    update public.ship_shak_snaps
       set viewed_by = coalesce(viewed_by, '[]'::jsonb)
                    || jsonb_build_array(jsonb_build_object(
                           'user_id', me, 'viewed_at', now()))
     where id = p_snap_id;
    return jsonb_build_object(
        'id', v.id, 'sender_id', v.sender_id, 'sender_name', v.sender_name,
        'media_url', v.media_url, 'caption', v.caption,
        'linked_event_id', v.linked_event_id, 'linked_venue_id', v.linked_venue_id,
        'expires_at', to_char(v.expires_at at time zone 'UTC', 'YYYY-MM-DD"T"HH24:MI:SS"Z"'));
end $function$;

-- Zolaq: mənə görünən aktiv snaplər + baxılbaxılmama bayrağı (1x halqa).
CREATE OR REPLACE FUNCTION public.snaps_tray()
 RETURNS jsonb
 LANGUAGE sql STABLE SECURITY DEFINER
 SET search_path TO 'public', 'api', 'extensions'
AS $function$
  select coalesce(jsonb_agg(to_jsonb(t)), '[]'::jsonb) from (
    select x.id, x.sender_id, x.sender_name, x.sender_avatar, x.caption,
           x.linked_event_id, x.linked_venue_id, x.unviewed
      from (
        select s.id, s.sender_id, s.sender_name, s.sender_avatar,
               s.caption, s.linked_event_id, s.linked_venue_id,
               (not s.viewed_by::text like '%"' || auth.uid()::text || '"%') as unviewed,
               s.created_at
          from public.ship_shak_snaps s
         where s.expires_at > now()
           and (s.sender_id = auth.uid() or auth.uid() = any (s.allowed_viewer_ids))
         limit 30
      ) x
     order by x.unviewed desc, x.created_at desc
  ) t
$function$;

-- ═══════════════════════ RPC: POSTS (Feed) ════════════════════════

CREATE OR REPLACE FUNCTION public.posts_create(p_content text, p_media_urls jsonb,
    p_linked_event_id text, p_linked_venue_id text)
 RETURNS text
 LANGUAGE plpgsql SECURITY DEFINER
 SET search_path TO 'public', 'api', 'extensions'
AS $function$
declare me uuid := auth.uid(); v_id text; v_media jsonb;
begin
    if me is null then raise exception 'NOT_AUTHENTICATED'; end if;
    if nullif(btrim(coalesce(p_content, '')), '') is null
       and coalesce(p_media_urls, '[]'::jsonb) = '[]'::jsonb then
        raise exception 'INVALID_INPUT: boş paylaşımda bilməz';
    end if;
    if jsonb_typeof(p_media_urls) = 'array' then
        select coalesce(jsonb_agg(url), '[]'::jsonb) into v_media
          from (select distinct url from jsonb_array_elements_text(p_media_urls) as x(url)
                where url ~ '^https?://' limit 4) s;
    else
        v_media := '[]'::jsonb;
    end if;
    v_id := 'pst' || substr(replace(gen_random_uuid()::text, '-', ''), 1, 10);
    insert into public.community_posts
        (id, author_id, content_text, media_urls, linked_event_id, linked_venue_id)
    values (v_id, me, left(btrim(p_content), 2000), v_media,
            p_linked_event_id, p_linked_venue_id);
    return v_id;
end $function$;

CREATE OR REPLACE FUNCTION public.posts_like(p_post_id text)
 RETURNS jsonb
 LANGUAGE plpgsql SECURITY DEFINER
 SET search_path TO 'public', 'api', 'extensions'
AS $function$
declare me uuid := auth.uid(); v_liked boolean;
begin
    if me is null then raise exception 'NOT_AUTHENTICATED'; end if;
    update public.community_posts p
       set liked_by = case when me = any (liked_by)
                           then array_remove(liked_by, me) else liked_by || me end,
           likes_count = case when me = any (liked_by)
                              then greatest(likes_count - 1, 0)
                              else likes_count + 1 end
     where p.id = p_post_id
     -- RETURNING YENİ sətri verir: v_liked = indi bəyənilib?
     returning (me = any (liked_by)) into v_liked;
    if not found then raise exception 'NOT_FOUND'; end if;
    return jsonb_build_object('liked', v_liked);
end $function$;

CREATE OR REPLACE FUNCTION public.posts_repost(p_post_id text)
 RETURNS boolean
 LANGUAGE plpgsql SECURITY DEFINER
 SET search_path TO 'public', 'api', 'extensions'
AS $function$
declare me uuid := auth.uid();
begin
    if me is null then raise exception 'NOT_AUTHENTICATED'; end if;
    update public.community_posts set reposts_count = reposts_count + 1
     where id = p_post_id;
    if not found then raise exception 'NOT_FOUND'; end if;
    return true;
end $function$;

CREATE OR REPLACE FUNCTION public.posts_bookmark(p_post_id text)
 RETURNS jsonb
 LANGUAGE plpgsql SECURITY DEFINER
 SET search_path TO 'public', 'api', 'extensions'
AS $function$
declare me uuid := auth.uid(); v_bookmarked boolean;
begin
    if me is null then raise exception 'NOT_AUTHENTICATED'; end if;
    insert into public.community_post_bookmarks (post_id, profile_id)
    values (p_post_id, me)
    on conflict (post_id, profile_id) do nothing;
    if found then
        return jsonb_build_object('bookmarked', true);
    end if;
    delete from public.community_post_bookmarks
     where post_id = p_post_id and profile_id = me;
    return jsonb_build_object('bookmarked', false);
end $function$;

CREATE OR REPLACE FUNCTION public.posts_reply(p_post_id text, p_body text)
 RETURNS text
 LANGUAGE plpgsql SECURITY DEFINER
 SET search_path TO 'public', 'api', 'extensions'
AS $function$
declare me uuid := auth.uid(); v_id text;
begin
    if me is null then raise exception 'NOT_AUTHENTICATED'; end if;
    if nullif(btrim(coalesce(p_body, '')), '') is null then
        raise exception 'INVALID_INPUT: boş cavab';
    end if;
    if not exists (select 1 from public.community_posts where id = p_post_id) then
        raise exception 'NOT_FOUND';
    end if;
    v_id := 'rpl' || substr(replace(gen_random_uuid()::text, '-', ''), 1, 10);
    insert into public.community_post_replies (id, post_id, author_id, body)
    values (v_id, p_post_id, me, left(btrim(p_body), 1000));
    update public.community_posts set replies_count = replies_count + 1
     where id = p_post_id;
    return v_id;
end $function$;

-- Feed: son postlar (müəllif adı + MBTI + bəyənmə/cavab vəziyyətim).
CREATE OR REPLACE FUNCTION public.posts_feed(p_limit integer, p_offset integer)
 RETURNS jsonb
 LANGUAGE sql STABLE SECURITY DEFINER
 SET search_path TO 'public', 'api', 'extensions'
AS $function$
  select coalesce(jsonb_agg(to_jsonb(t)), '[]'::jsonb) from (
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
           to_char(p.created_at at time zone 'UTC', 'YYYY-MM-DD"T"HH24:MI:SS"Z"') as created_at
      from public.community_posts p
      join public.profiles pr on pr.id = p.author_id
     order by p.created_at desc
     limit least(greatest(coalesce(p_limit, 20), 1), 50)
     offset greatest(coalesce(p_offset, 0), 0)
  ) t
$function$;

-- Profil tabları üçün: müəllifin postları / cavabları.
CREATE OR REPLACE FUNCTION public.posts_by_author(p_profile_id uuid)
 RETURNS jsonb
 LANGUAGE sql STABLE SECURITY DEFINER
 SET search_path TO 'public', 'api', 'extensions'
AS $function$
  select coalesce(jsonb_agg(to_jsonb(t)), '[]'::jsonb) from (
    select p.id, p.content_text, p.media_urls, p.linked_event_id, p.linked_venue_id,
           p.likes_count, p.replies_count, p.reposts_count,
           to_char(p.created_at at time zone 'UTC', 'YYYY-MM-DD"T"HH24:MI:SS"Z"') as created_at
      from public.community_posts p
     where p.author_id = p_profile_id
     order by p.created_at desc limit 100
  ) t
$function$;

CREATE OR REPLACE FUNCTION public.replies_by_author(p_profile_id uuid)
 RETURNS jsonb
 LANGUAGE sql STABLE SECURITY DEFINER
 SET search_path TO 'public', 'api', 'extensions'
AS $function$
  select coalesce(jsonb_agg(to_jsonb(t)), '[]'::jsonb) from (
    select r.id, r.post_id, r.body,
           to_char(r.created_at at time zone 'UTC', 'YYYY-MM-DD"T"HH24:MI:SS"Z"') as created_at
      from public.community_post_replies r
     where r.author_id = p_profile_id
     order by r.created_at desc limit 100
  ) t
$function$;

CREATE OR REPLACE FUNCTION public.replies_list(p_post_id text)
 RETURNS jsonb
 LANGUAGE sql STABLE SECURITY DEFINER
 SET search_path TO 'public', 'api', 'extensions'
AS $function$
  select coalesce(jsonb_agg(to_jsonb(t)), '[]'::jsonb) from (
    select r.id, r.author_id, (pr.first_name || ' ' || pr.last_name) as author_name,
           coalesce(pr.photo_urls, '[]'::jsonb) -> 0 ->> 0 as author_avatar,
           coalesce(pr.username, '') as author_username,
           r.body, to_char(r.created_at at time zone 'UTC',
                           'YYYY-MM-DD"T"HH24:MI:SS"Z"') as created_at
      from public.community_post_replies r
      join public.profiles pr on pr.id = r.author_id
     where r.post_id = p_post_id
     order by r.created_at asc limit 200
  ) t
$function$;

-- ═══════════════════════ RPC: TURLAR ══════════════════════════════

-- Tur yarat (şirkət və ya icma istifadəçisi) + avtomatik qrup çatı.
CREATE OR REPLACE FUNCTION public.tours_create(p_title text, p_category text,
    p_company text, p_description text, p_route_points jsonb, p_duration_text text,
    p_start_datetime timestamptz, p_price_azn integer, p_deposit_azn integer,
    p_included_services jsonb, p_max_participants integer, p_bus_type text,
    p_seat_count integer, p_phone text, p_whatsapp text, p_start_point text,
    p_lat double precision, p_lng double precision)
 RETURNS jsonb
 LANGUAGE plpgsql SECURITY DEFINER
 SET search_path TO 'public', 'api', 'extensions'
AS $function$
declare me uuid := auth.uid(); v_id text; v_conv uuid;
        v_route jsonb; v_services jsonb; v_is_company boolean;
begin
    if me is null then raise exception 'NOT_AUTHENTICATED'; end if;
    if nullif(btrim(coalesce(p_title, '')), '') is null then
        raise exception 'INVALID_INPUT: başlıq məcburidir';
    end if;
    if p_max_participants < 2 or p_max_participants > 100 then
        raise exception 'INVALID_INPUT: iştirakçı 2-100';
    end if;
    if p_start_datetime <= now() then
        raise exception 'INVALID_INPUT: başlama vaxtı gələcəkdə olmalıdır';
    end if;
    -- Loop 30 PARTNER rolu = tur şirkəti paneli; adi istifadəçi = icma
    v_is_company := exists (select 1 from public.profiles
                              where id = me and app_role = 'PARTNER');
    if jsonb_typeof(p_route_points) = 'array' then
        select coalesce(jsonb_agg(v), '[]'::jsonb) into v_route
          from (select distinct v from jsonb_array_elements_text(p_route_points) as x(v)
                where btrim(v) <> '' limit 12) s;
    else
        v_route := '[]'::jsonb;
    end if;
    if jsonb_typeof(p_included_services) = 'array' then
        select coalesce(jsonb_agg(v), '[]'::jsonb) into v_services
          from (select distinct v from jsonb_array_elements_text(p_included_services) as x(v)
                where btrim(v) <> '' limit 8) s;
    else
        v_services := '[]'::jsonb;
    end if;
    insert into public.tours (organizer_id, organizer_type, title, category, company,
        description, route_points, duration_text, start_datetime, price_azn, deposit_azn,
        included_services, max_participants, bus_type, seat_count, phone, whatsapp,
        start_point, lat, lng)
    values (me, case when v_is_company then 'tour_company' else 'community_user' end,
        left(btrim(p_title), 120), coalesce(nullif(btrim(p_category), ''), 'Tur'),
        left(btrim(coalesce(p_company, '')), 120), left(btrim(coalesce(p_description, '')), 2000),
        v_route, left(btrim(coalesce(p_duration_text, '')), 60), p_start_datetime,
        greatest(coalesce(p_price_azn, 0), 0), greatest(coalesce(p_deposit_azn, 0), 0),
        v_services, p_max_participants, left(btrim(coalesce(p_bus_type, '')), 60),
        greatest(coalesce(p_seat_count, 0), 0), left(btrim(coalesce(p_phone, '')), 40),
        left(btrim(coalesce(p_whatsapp, '')), 40),
        left(btrim(coalesce(p_start_point, '')), 160), p_lat, p_lng)
    returning id into v_id;
    -- avtomatik „Səyahət Qrup Çatı“
    insert into public.conversations (kind, tour_id, title)
    values ('GROUP', v_id, left(btrim(p_title), 120)) returning id into v_conv;
    update public.tours set chat_room_id = v_conv where id = v_id;
    insert into public.conversation_participants (conversation_id, profile_id)
    values (v_conv, me) on conflict do nothing;
    return jsonb_build_object('id', v_id, 'chat_room_id', v_conv);
end $function$;

-- Tura qoşul → avtomatik qrup çatına üzvlük (spec: auto-chat enrollment).
CREATE OR REPLACE FUNCTION public.tours_join(p_tour_id text)
 RETURNS jsonb
 LANGUAGE plpgsql SECURITY DEFINER
 SET search_path TO 'public', 'api', 'extensions'
AS $function$
declare me uuid := auth.uid(); v record;
begin
    if me is null then raise exception 'NOT_AUTHENTICATED'; end if;
    select * into v from public.tours where id = p_tour_id and not cancelled;
    if not found then raise exception 'NOT_FOUND'; end if;
    if v.start_datetime <= now() then raise exception 'TOUR_PAST'; end if;
    if (select count(*) from public.tour_participants where tour_id = p_tour_id)
       >= v.max_participants then
        raise exception 'TOUR_FULL';
    end if;
    insert into public.tour_participants (tour_id, profile_id)
    values (p_tour_id, me) on conflict do nothing;
    if v.chat_room_id is not null then
        insert into public.conversation_participants (conversation_id, profile_id)
        values (v.chat_room_id, me) on conflict do nothing;
    end if;
    return jsonb_build_object('ok', true, 'chat_room_id', v.chat_room_id);
end $function$;

CREATE OR REPLACE FUNCTION public.tours_leave(p_tour_id text)
 RETURNS boolean
 LANGUAGE plpgsql SECURITY DEFINER
 SET search_path TO 'public', 'api', 'extensions'
AS $function$
declare me uuid := auth.uid();
begin
    if me is null then raise exception 'NOT_AUTHENTICATED'; end if;
    delete from public.tour_participants
     where tour_id = p_tour_id and profile_id = me;
    if not found then raise exception 'NOT_MEMBER'; end if;
    return true;
end $function$;

-- Tur siyahısı: gələcək + keçmiş; iştirakçı sayı/avatarları canlı.
CREATE OR REPLACE FUNCTION public.tours_list(p_include_past boolean)
 RETURNS jsonb
 LANGUAGE sql STABLE SECURITY DEFINER
 SET search_path TO 'public', 'api', 'extensions'
AS $function$
  select coalesce(jsonb_agg(to_jsonb(t)), '[]'::jsonb) from (
    select t.id, t.organizer_id, t.organizer_type, t.title, t.category, t.company,
           t.description, t.route_points, t.duration_text,
           to_char(t.start_datetime at time zone 'UTC',
                   'YYYY-MM-DD"T"HH24:MI:SS"Z"') as start_datetime,
           t.price_azn, t.deposit_azn, t.included_services, t.max_participants,
           t.bus_type, t.seat_count, t.phone, t.whatsapp, t.start_point,
           t.lat, t.lng, t.chat_room_id, t.cancelled,
           (select count(*) from public.tour_participants tp
             where tp.tour_id = t.id)::int as participants,
           coalesce((
             select jsonb_agg(jsonb_build_object('id', pr.id, 'name',
                      pr.first_name || ' ' || pr.last_name, 'avatar',
                      coalesce(pr.photo_urls, '[]'::jsonb) -> 0 ->> 0))
               from (select tp2.profile_id from public.tour_participants tp2
                      where tp2.tour_id = t.id limit 5) x
                    join public.profiles pr on pr.id = x.profile_id
           ), '[]'::jsonb) as participant_avatars,
           (t.start_datetime <= now()) as past,
           exists (select 1 from public.tour_participants tp3
                    where tp3.tour_id = t.id and tp3.profile_id = auth.uid()) as joined
      from public.tours t
     where (coalesce(p_include_past, false) or t.start_datetime > now())
       and not t.cancelled
     order by t.start_datetime asc limit 60
  ) t
$function$;

-- ══════════ RPC: ŞƏHƏR İCMASI ÇATI (Addım 3/8 infrastruktur) ═══════

-- İstifadəçini öz şəhərinin icma çatına qoşur (yoxdursa yaradır).
CREATE OR REPLACE FUNCTION public.community_chat_join(p_city text)
 RETURNS uuid
 LANGUAGE plpgsql SECURITY DEFINER
 SET search_path TO 'public', 'api', 'extensions'
AS $function$
declare me uuid := auth.uid(); v_city text; v_conv uuid; v_welcomed boolean;
begin
    if me is null then raise exception 'NOT_AUTHENTICATED'; end if;
    v_city := btrim(coalesce(p_city, ''));
    if v_city = '' then raise exception 'INVALID_INPUT: şəhər boşdur'; end if;
    select id into v_conv from public.conversations
     where kind = 'GROUP' and community_key = 'city:' || v_city;
    if v_conv is null then
        insert into public.conversations (kind, community_key, title)
        values ('GROUP', 'city:' || v_city, v_city || ' İcması')
        returning id into v_conv;
        insert into chat_messages (conversation_id, sender_id, body, kind)
        values (v_conv, me,
                v_city || ' İcmasına xoş gəldin! 📍 Burada şəhərinin planlarını, '
                'tədbirlərini və yeni tanışlarını tapa bilərsən.', 'SYSTEM');
    end if;
    insert into public.conversation_participants (conversation_id, profile_id)
    values (v_conv, me) on conflict do nothing;
    return v_conv;
end $function$;

-- ════════ PURGE: 24 saat dolduqda avtomatik təmizləmə ══════════════

-- Not: müntəzəm çağırış M4 service işi tərəfindən edilir (jobs.rs);
-- storage-dəki snap faylları cədvər sırası ilə birlikdə təmizlənmir —
-- silinən media_url-lər sonrakı təmizlik üçün jurnala yazılır (audit).
CREATE OR REPLACE FUNCTION public.purge_expired_ecosystem()
 RETURNS jsonb
 LANGUAGE plpgsql SECURITY DEFINER
 SET search_path TO 'public', 'api', 'extensions'
AS $function$
declare v_notes int; v_snaps int;
begin
    delete from public.user_notes where expires_at <= now();
    get diagnostics v_notes = row_count;
    delete from public.ship_shak_snaps where expires_at <= now();
    get diagnostics v_snaps = row_count;
    return jsonb_build_object('notes_purged', v_notes, 'snaps_purged', v_snaps);
end $function$;

-- anon-a heç bir yeni RPC açılmır; authenticated üçün icazələr:
REVOKE ALL ON FUNCTION public.notes_set(text, text) FROM PUBLIC, anon;
REVOKE ALL ON FUNCTION public.notes_tray() FROM PUBLIC, anon;
REVOKE ALL ON FUNCTION public.snaps_send(text, text, text, text, uuid[]) FROM PUBLIC, anon;
REVOKE ALL ON FUNCTION public.snaps_view(uuid) FROM PUBLIC, anon;
REVOKE ALL ON FUNCTION public.snaps_tray() FROM PUBLIC, anon;
REVOKE ALL ON FUNCTION public.posts_create(text, jsonb, text, text) FROM PUBLIC, anon;
REVOKE ALL ON FUNCTION public.posts_like(text) FROM PUBLIC, anon;
REVOKE ALL ON FUNCTION public.posts_repost(text) FROM PUBLIC, anon;
REVOKE ALL ON FUNCTION public.posts_bookmark(text) FROM PUBLIC, anon;
REVOKE ALL ON FUNCTION public.posts_reply(text, text) FROM PUBLIC, anon;
REVOKE ALL ON FUNCTION public.posts_feed(integer, integer) FROM PUBLIC, anon;
REVOKE ALL ON FUNCTION public.posts_by_author(uuid) FROM PUBLIC, anon;
REVOKE ALL ON FUNCTION public.replies_by_author(uuid) FROM PUBLIC, anon;
REVOKE ALL ON FUNCTION public.replies_list(text) FROM PUBLIC, anon;
REVOKE ALL ON FUNCTION public.tours_create(text, text, text, text, jsonb, text,
    timestamptz, integer, integer, jsonb, integer, text, integer, text, text,
    text, double precision, double precision) FROM PUBLIC, anon;
REVOKE ALL ON FUNCTION public.tours_join(text) FROM PUBLIC, anon;
REVOKE ALL ON FUNCTION public.tours_leave(text) FROM PUBLIC, anon;
REVOKE ALL ON FUNCTION public.tours_list(boolean) FROM PUBLIC, anon;
REVOKE ALL ON FUNCTION public.community_chat_join(text) FROM PUBLIC, anon;
REVOKE ALL ON FUNCTION public.purge_expired_ecosystem() FROM PUBLIC, anon;

GRANT EXECUTE ON FUNCTION public.notes_set(text, text),
    public.notes_tray(), public.snaps_send(text, text, text, text, uuid[]),
    public.snaps_view(uuid), public.snaps_tray(),
    public.posts_create(text, jsonb, text, text), public.posts_like(text),
    public.posts_repost(text), public.posts_bookmark(text),
    public.posts_reply(text, text), public.posts_feed(integer, integer),
    public.posts_by_author(uuid), public.replies_by_author(uuid),
    public.replies_list(text), public.tours_join(text), public.tours_leave(text),
    public.tours_list(boolean), public.community_chat_join(text)
    TO authenticated;
GRANT EXECUTE ON FUNCTION public.tours_create(text, text, text, text, jsonb, text,
    timestamptz, integer, integer, jsonb, integer, text, integer, text, text,
    text, double precision, double precision) TO authenticated;
GRANT EXECUTE ON FUNCTION public.purge_expired_ecosystem() TO service_role;

-- coin_transactions görünüşü oxunabilsin:
GRANT SELECT ON public.coin_transactions TO authenticated;

-- ══════ Storage: snaps + posts bucket-ləri ═════════════════════════
INSERT INTO storage.buckets (id, name, public, file_size_limit, allowed_mime_types)
VALUES ('snaps', 'snaps', true, 10485760, '{"image/jpeg","image/png","image/webp"}')
ON CONFLICT (id) DO UPDATE
    SET public = true, file_size_limit = 10485760,
        allowed_mime_types = '{"image/jpeg","image/png","image/webp"}';

INSERT INTO storage.buckets (id, name, public, file_size_limit, allowed_mime_types)
VALUES ('posts', 'posts', true, 20971520, '{"image/jpeg","image/png","image/webp"}')
ON CONFLICT (id) DO UPDATE
    SET public = true, file_size_limit = 20971520,
        allowed_mime_types = '{"image/jpeg","image/png","image/webp"}';

DROP POLICY IF EXISTS snaps_own_folder ON storage.objects;
CREATE POLICY snaps_own_folder ON storage.objects
    FOR INSERT TO authenticated
    WITH CHECK (
        bucket_id = 'snaps'
        and (storage.foldername(name))[1] = auth.uid()::text
    );

DROP POLICY IF EXISTS posts_own_folder ON storage.objects;
CREATE POLICY posts_own_folder ON storage.objects
    FOR INSERT TO authenticated
    WITH CHECK (
        bucket_id = 'posts'
        and (storage.foldername(name))[1] = auth.uid()::text
    );

COMMIT;

NOTIFY pgrst, 'reload schema';
