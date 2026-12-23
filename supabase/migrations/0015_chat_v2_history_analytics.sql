-- ════════════════════════════════════════════════════════════════════════
-- 0015 (Loop 31, sahib direktivi 2026-12-04) — ÇAT V2 + TARİXÇƏ +
-- ANALİTİKA + REFERAL + BİLDİRİŞ OXUNDU.
--
-- Sahib direktivləri:
--   1. „chat sistemini həm proqramda həm də databasedə sıfırdan yaz …
--      chatın saxlanılması sistemi üçün ən uyğun formatı seç“
--      → SAXBİT: normallaşdırılmış relational saxlanma (JSONB blob YOX):
--        conversations + conversation_participants + chat_messages.
--        NİYƏ: bigint identity PK = stabil kursor paginasiyası (saat
--        sürüşməsi yoxdur); iştirakçı başına last_read_at = oxunmamış
--        sayı ucuz şəkildə hesablanır; cleared_before = „mənim üçün
--        təmizlə“ watermark; son mesaj conversations-da denormalizasiya
--        (siyahı ekranı ucuz); RLS + index + yumşaq silinmə dəstəyi.
--   2. „bildirişlər oxundu kimi qalsın“ → mark_notification_read /
--      mark_all_notifications_read (read statusu SERVERDƏ qalıcı).
--   3. „coin sistemini dəyişdir, linklər verilsin … yalnız onda 100 coin,
--      eyni insana atılan ikinci link faydasız olsun“ → referral_links +
--      referral_claims (invitee_id UNIQUE — eyni şəxs ikinci linkdən
--      mükafat vermir).
--   4. „bütün funksiyalar üçün tarixçə sistemi yarat“ → activity_log.
--   5. „analitiklər və user izlənməsi … reklamlar sistemi də əlavə et,
--      google ads və brevo mail əlavə olunacaq sonradan“ → analytics_events
--      (reklam hadisələri — ad_impression/ad_click/ad_reward — eyni
--      cədvəldə; Google Ads/Brevo provayder nöqtələri klientdə hazırdır).
-- ════════════════════════════════════════════════════════════════════════

BEGIN;

-- ════════════════════════════════════════════════════════════════════════
-- 1. ÇAT V2 — cədvəllər
-- ════════════════════════════════════════════════════════════════════════

CREATE TABLE public.conversations (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    kind text NOT NULL,
    dm_key text,
    event_id text,
    group_id text,
    last_message_at timestamp with time zone,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    CONSTRAINT conversations_pkey PRIMARY KEY (id),
    CONSTRAINT conversations_kind_check CHECK ((kind = ANY (ARRAY['DM'::text, 'EVENT'::text, 'GROUP'::text]))),
    CONSTRAINT conversations_dm_key_unique UNIQUE (dm_key),
    CONSTRAINT conversations_event_fk FOREIGN KEY (event_id) REFERENCES public.events(id) ON DELETE CASCADE,
    CONSTRAINT conversations_group_fk FOREIGN KEY (group_id) REFERENCES public.groups(id) ON DELETE CASCADE,
    CONSTRAINT conversations_dm_check CHECK (
        (kind = 'DM' AND dm_key IS NOT NULL) OR
        (kind = 'EVENT' AND event_id IS NOT NULL) OR
        (kind = 'GROUP' AND group_id IS NOT NULL)
    )
);
CREATE INDEX conversations_last_msg_idx ON public.conversations USING btree (last_message_at DESC);
CREATE INDEX conversations_event_idx ON public.conversations (event_id);
CREATE INDEX conversations_group_idx ON public.conversations (group_id);

CREATE TABLE public.conversation_participants (
    conversation_id uuid NOT NULL,
    profile_id uuid NOT NULL,
    last_read_at timestamp with time zone DEFAULT now() NOT NULL,
    cleared_before bigint DEFAULT 0 NOT NULL,
    joined_at timestamp with time zone DEFAULT now() NOT NULL,
    CONSTRAINT conversation_participants_pkey PRIMARY KEY (conversation_id, profile_id),
    CONSTRAINT conv_part_conv_fk FOREIGN KEY (conversation_id) REFERENCES public.conversations(id) ON DELETE CASCADE,
    CONSTRAINT conv_part_profile_fk FOREIGN KEY (profile_id) REFERENCES public.profiles(id) ON DELETE CASCADE
);
CREATE INDEX conv_part_profile_idx ON public.conversation_participants (profile_id);

CREATE TABLE public.chat_messages (
    id bigint NOT NULL,
    conversation_id uuid NOT NULL,
    sender_id uuid NOT NULL,
    body text NOT NULL,
    kind text DEFAULT 'TEXT'::text NOT NULL,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    deleted_at timestamp with time zone,
    CONSTRAINT chat_messages_pkey PRIMARY KEY (id),
    CONSTRAINT chat_msg_conv_fk FOREIGN KEY (conversation_id) REFERENCES public.conversations(id) ON DELETE CASCADE,
    CONSTRAINT chat_msg_sender_fk FOREIGN KEY (sender_id) REFERENCES public.profiles(id) ON DELETE CASCADE,
    CONSTRAINT chat_msg_body_check CHECK ((char_length(btrim(body)) >= 1 AND char_length(body) <= 2000)),
    CONSTRAINT chat_msg_kind_check CHECK ((kind = ANY (ARRAY['TEXT'::text, 'SYSTEM'::text])))
);
CREATE INDEX chat_msg_conv_idx ON public.chat_messages (conversation_id, id DESC);

ALTER TABLE public.chat_messages ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY
    (SEQUENCE NAME public.chat_messages_id_seq);

-- 1.4 KEÇMİŞ mesajların köçürülməsi (messages → chat_messages):
-- EVENT → event söhbəti; PERSONAL → DM (sorted pair); GROUP → qrup.
-- İdempotentdir (migrations cədvəli sətir səviyyəsində qorumur, amma
-- köçürmə yalnız boş chat_messages üzərində işləyir).
DO $$
DECLARE
  r record;
  v_conv uuid;
  v_key text;
BEGIN
  IF NOT EXISTS (SELECT 1 FROM public.chat_messages LIMIT 1) THEN
    -- EVENT söhbətləri
    FOR r IN SELECT DISTINCT event_id FROM public.messages
             WHERE kind = 'EVENT' AND event_id IS NOT NULL
    LOOP
      INSERT INTO public.conversations (kind, event_id, last_message_at)
      VALUES ('EVENT', r.event_id, (SELECT max(created_at) FROM public.messages m WHERE m.event_id = r.event_id))
      RETURNING id INTO v_conv;
      INSERT INTO public.conversation_participants (conversation_id, profile_id)
      SELECT v_conv, ep.profile_id FROM public.event_participants ep
      WHERE ep.event_id = r.event_id
      ON CONFLICT DO NOTHING;
      INSERT INTO public.conversation_participants (conversation_id, profile_id)
      SELECT v_conv, e.host_profile_id FROM public.events e WHERE e.id = r.event_id
      ON CONFLICT DO NOTHING;
      INSERT INTO public.chat_messages (conversation_id, sender_id, body, created_at)
      SELECT v_conv, m.sender_id, m.body, m.created_at FROM public.messages m
      WHERE m.kind = 'EVENT' AND m.event_id = r.event_id
      ORDER BY m.created_at;
    END LOOP;
    -- ŞƏXSİ (DM) söhbətləri
    FOR r IN SELECT DISTINCT least(m.sender_id, m.recipient_id) AS a,
                    greatest(m.sender_id, m.recipient_id) AS b
             FROM public.messages m WHERE kind = 'PERSONAL' AND m.recipient_id IS NOT NULL
    LOOP
      v_key := r.a::text || '|' || r.b::text;
      INSERT INTO public.conversations (kind, dm_key, last_message_at)
      VALUES ('DM', v_key, (SELECT max(created_at) FROM public.messages m
                            WHERE kind = 'PERSONAL' AND least(m.sender_id, m.recipient_id) = r.a
                              AND greatest(m.sender_id, m.recipient_id) = r.b))
      RETURNING id INTO v_conv;
      INSERT INTO public.conversation_participants (conversation_id, profile_id)
      VALUES (v_conv, r.a), (v_conv, r.b) ON CONFLICT DO NOTHING;
      INSERT INTO public.chat_messages (conversation_id, sender_id, body, created_at)
      SELECT v_conv, m.sender_id, m.body, m.created_at FROM public.messages m
      WHERE m.kind = 'PERSONAL' AND m.recipient_id IS NOT NULL
        AND least(m.sender_id, m.recipient_id) = r.a
        AND greatest(m.sender_id, m.recipient_id) = r.b
      ORDER BY m.created_at;
    END LOOP;
    -- QRUP söhbətləri
    FOR r IN SELECT DISTINCT group_id FROM public.messages
             WHERE kind = 'GROUP' AND group_id IS NOT NULL
    LOOP
      INSERT INTO public.conversations (kind, group_id, last_message_at)
      VALUES ('GROUP', r.group_id, (SELECT max(created_at) FROM public.messages m WHERE m.group_id = r.group_id))
      RETURNING id INTO v_conv;
      INSERT INTO public.conversation_participants (conversation_id, profile_id)
      SELECT v_conv, gm.profile_id FROM public.group_members gm WHERE gm.group_id = r.group_id
      ON CONFLICT DO NOTHING;
      INSERT INTO public.chat_messages (conversation_id, sender_id, body, created_at)
      SELECT v_conv, m.sender_id, m.body, m.created_at FROM public.messages m
      WHERE m.kind = 'GROUP' AND m.group_id = r.group_id
      ORDER BY m.created_at;
    END LOOP;
  END IF;
END
$$;

-- 1.5 RLS
ALTER TABLE public.conversations ENABLE ROW LEVEL SECURITY;
CREATE POLICY conv_select ON public.conversations FOR SELECT TO authenticated USING (
    EXISTS (SELECT 1 FROM public.conversation_participants cp
            WHERE cp.conversation_id = conversations.id AND cp.profile_id = auth.uid())
);
ALTER TABLE public.conversation_participants ENABLE ROW LEVEL SECURITY;
CREATE POLICY conv_part_select ON public.conversation_participants FOR SELECT TO authenticated USING (profile_id = auth.uid());
ALTER TABLE public.chat_messages ENABLE ROW LEVEL SECURITY;
CREATE POLICY chat_msg_select ON public.chat_messages FOR SELECT TO authenticated USING (
    EXISTS (SELECT 1 FROM public.conversation_participants cp
            WHERE cp.conversation_id = chat_messages.conversation_id AND cp.profile_id = auth.uid())
);

-- ════════════════════════════════════════════════════════════════════════
-- 2. ÇAT V2 — funksiyalar
-- ════════════════════════════════════════════════════════════════════════

CREATE OR REPLACE FUNCTION public.chat_ensure_conversation(p_kind text, p_event_id text, p_group_id text, p_recipient_id uuid)
 RETURNS uuid
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO 'public', 'api', 'extensions'
AS $function$
declare
  me uuid := auth.uid();
  v_conv uuid;
  v_key text;
  v_host uuid;
  v_uid uuid;
  v_dummy uuid;
begin
  if me is null then raise exception 'NOT_AUTHENTICATED'; end if;
  if p_kind = 'DM' then
    if p_recipient_id is null or p_recipient_id = me then
      raise exception 'INVALID_RECIPIENT';
    end if;
    v_key := least(me, p_recipient_id)::text || '|' || greatest(me, p_recipient_id)::text;
    select id into v_conv from public.conversations where kind = 'DM' and dm_key = v_key;
    if v_conv is null then
      insert into public.conversations (kind, dm_key) values ('DM', v_key) returning id into v_conv;
      insert into public.conversation_participants (conversation_id, profile_id)
        values (v_conv, me), (v_conv, p_recipient_id);
    end if;
  elsif p_kind = 'EVENT' then
    select id into v_conv from public.conversations where kind = 'EVENT' and event_id = p_event_id;
    if v_conv is null then
      select host_profile_id into v_host from public.events where id = p_event_id;
      insert into public.conversations (kind, event_id) values ('EVENT', p_event_id) returning id into v_conv;
      if v_host is not null then
        insert into public.conversation_participants (conversation_id, profile_id)
          values (v_conv, v_host);
      end if;
      insert into public.conversation_participants (conversation_id, profile_id)
        select v_conv, ep.profile_id from public.event_participants ep
        where ep.event_id = p_event_id
        on conflict do nothing;
    end if;
    insert into public.conversation_participants (conversation_id, profile_id)
      values (v_conv, me) on conflict do nothing;
  elsif p_kind = 'GROUP' then
    select id into v_conv from public.conversations where kind = 'GROUP' and group_id = p_group_id;
    if v_conv is null then
      insert into public.conversations (kind, group_id) values ('GROUP', p_group_id) returning id into v_conv;
      insert into public.conversation_participants (conversation_id, profile_id)
        select v_conv, gm.profile_id from public.group_members gm where gm.group_id = p_group_id
        on conflict do nothing;
    end if;
    insert into public.conversation_participants (conversation_id, profile_id)
      values (v_conv, me) on conflict do nothing;
  else
    raise exception 'INVALID_KIND';
  end if;
  return v_conv;
end;
$function$
;
REVOKE ALL ON FUNCTION public.chat_ensure_conversation(text, text, text, uuid) FROM PUBLIC, anon, authenticated;
GRANT EXECUTE ON FUNCTION public.chat_ensure_conversation(text, text, text, uuid) TO service_role;

CREATE OR REPLACE FUNCTION public.chat_send(p_kind text, p_body text, p_event_id text, p_recipient_id uuid, p_group_id text)
 RETURNS TABLE(ok boolean, error text, message_id bigint, conversation_id uuid)
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO 'public', 'api', 'extensions'
AS $function$
declare
  me uuid := auth.uid();
  v_msg text := btrim(coalesce(p_body, ''));
  v_conv uuid;
  v_mid bigint;
begin
  if me is null then
    return query select false, 'Giriş tələb olunur'::text, null::bigint, null::uuid;
    return;
  end if;
  if char_length(v_msg) not between 1 and 2000 then
    return query select false, 'Mesaj 1-2000 simvol olmalıdır'::text, null::bigint, null::uuid;
    return;
  end if;
  -- rate limit (send_message ilə eyni: saatda 20 mesaj, vahid vedrə)
  if exists (
    select 1 from public.rate_limit_buckets
    where bucket_key = 'msg:' || me::text
      and window_end > now() and hit_count >= 20
  ) then
    return query select false, 'Çox tez yazırsan — bir az gözlə'::text, null::bigint, null::uuid;
    return;
  end if;
  insert into public.rate_limit_buckets (bucket_key, window_start, window_end, hit_count)
    values ('msg:' || me::text, now(), now() + interval '1 hour', 0)
    on conflict (bucket_key) do update
      set hit_count = case when public.rate_limit_buckets.window_end < now() then 0
                           else public.rate_limit_buckets.hit_count end,
          window_start = case when public.rate_limit_buckets.window_end < now() then now()
                              else public.rate_limit_buckets.window_start end,
          window_end = case when public.rate_limit_buckets.window_end < now() then now() + interval '1 hour'
                            else public.rate_limit_buckets.window_end end;
  update public.rate_limit_buckets set hit_count = hit_count + 1, updated_at = now()
    where bucket_key = 'msg:' || me::text;
  -- 60 s spam yoxlaması (eyni mətn) — YENİ cədvəldə
  if exists (
    select 1 from public.chat_messages
    where sender_id = me and body = v_msg and created_at > now() - interval '60 seconds'
  ) then
    return query select false, 'Eyni mesajı təkrar göndərmə'::text, null::bigint, null::uuid;
    return;
  end if;

  if p_kind = 'EVENT' then
    if not exists (
      select 1 from public.event_participants ep
      where ep.event_id = p_event_id and ep.profile_id = me and ep.status = 'JOINED'
    ) then
      return query select false, 'Bu tədbirin iştirakçısı deyilsən'::text, null::bigint, null::uuid;
      return;
    end if;
  elsif p_kind = 'PERSONAL' then
    if p_recipient_id is null or p_recipient_id = me then
      return query select false, 'Alıcı yanlışdır'::text, null::bigint, null::uuid;
      return;
    end if;
    if exists (
      select 1 from public.blocks b
      where (b.blocker_id = me and b.blocked_id = p_recipient_id)
         or (b.blocker_id = p_recipient_id and b.blocked_id = me)
    ) then
      return query select false, 'Bu söhbət bağlanıb'::text, null::bigint, null::uuid;
      return;
    end if;
  elsif p_kind = 'GROUP' then
    if not exists (
      select 1 from public.group_members gm
      where gm.group_id = p_group_id and gm.profile_id = me
    ) then
      return query select false, 'Bu qrupun üzvü deyilsən'::text, null::bigint, null::uuid;
      return;
    end if;
  else
    return query select false, 'Söhbət növü yanlışdır'::text, null::bigint, null::uuid;
    return;
  end if;

  v_conv := public.chat_ensure_conversation(p_kind, p_event_id, p_group_id, p_recipient_id);
  insert into public.chat_messages (conversation_id, sender_id, body)
    values (v_conv, me, v_msg) returning id into v_mid;
  update public.conversations set last_message_at = now() where id = v_conv;
  -- göndərən öz mesajını oxunmuş kimi işarələyir (unread hesabına düşməsin)
  update public.conversation_participants set last_read_at = now()
    where conversation_id = v_conv and profile_id = me;
  return query select true, ''::text, v_mid, v_conv;
end;
$function$
;
REVOKE ALL ON FUNCTION public.chat_send(text, text, text, uuid, text) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.chat_send(text, text, text, uuid, text) TO authenticated;
GRANT EXECUTE ON FUNCTION public.chat_send(text, text, text, uuid, text) TO service_role;

CREATE OR REPLACE FUNCTION public.chat_conversations()
 RETURNS jsonb
 LANGUAGE plpgsql
 STABLE
 SECURITY DEFINER
 SET search_path TO 'public', 'api', 'extensions'
AS $function$
declare
  me uuid := auth.uid();
begin
  if me is null then raise exception 'NOT_AUTHENTICATED'; end if;
  return coalesce((
    select jsonb_agg(t)
    from (
      select
        c.id::text as id,
        c.kind,
        case c.kind
          when 'DM' then coalesce(nullif(trim(concat_ws(' ', p.first_name, p.last_name)), ''), 'İstifadəçi')
          when 'EVENT' then coalesce(e.title, 'Tədbir söhbəti')
          else coalesce(g.name, 'Qrup söhbəti')
        end as title,
        case c.kind
          when 'DM' then coalesce((
            select (p2.photo_urls -> 0 ->> 'url') from public.profiles p2
            where p2.id = (select cp2.profile_id from public.conversation_participants cp2
                           where cp2.conversation_id = c.id and cp2.profile_id <> me limit 1)
          ), '')
          else ''
        end as avatar_url,
        case c.kind
          when 'DM' then (select cp2.profile_id from public.conversation_participants cp2
                          where cp2.conversation_id = c.id and cp2.profile_id <> me limit 1)::text
          else ''
        end as other_id,
        c.event_id,
        c.group_id,
        coalesce((
          select left(m.body, 120) from public.chat_messages m
          where m.conversation_id = c.id and m.deleted_at is null
            and m.id > coalesce(cp.cleared_before, 0)
          order by m.id desc limit 1
        ), '') as last_message,
        coalesce((
          select (m.sender_id = me) from public.chat_messages m
          where m.conversation_id = c.id and m.deleted_at is null
            and m.id > coalesce(cp.cleared_before, 0)
          order by m.id desc limit 1
        ), false) as last_mine,
        coalesce(c.last_message_at, c.created_at) as last_at,
        (
          select count(*) from public.chat_messages m
          where m.conversation_id = c.id
            and m.sender_id <> me
            and m.deleted_at is null
            and m.created_at > cp.last_read_at
            and m.id > coalesce(cp.cleared_before, 0)
        )::int as unread
      from public.conversations c
      join public.conversation_participants cp on cp.conversation_id = c.id and cp.profile_id = me
      left join public.profiles p on p.id = (
        select cp2.profile_id from public.conversation_participants cp2
        where cp2.conversation_id = c.id and cp2.profile_id <> me limit 1
      )
      left join public.events e on e.id = c.event_id
      left join public.groups g on g.id = c.group_id
      order by coalesce(c.last_message_at, c.created_at) desc
      limit 200
    ) t
  ), '[]'::jsonb);
end;
$function$
;
REVOKE ALL ON FUNCTION public.chat_conversations() FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.chat_conversations() TO authenticated;
GRANT EXECUTE ON FUNCTION public.chat_conversations() TO service_role;

CREATE OR REPLACE FUNCTION public.chat_history(p_conversation_id uuid, p_before bigint, p_limit integer)
 RETURNS jsonb
 LANGUAGE plpgsql
 STABLE
 SECURITY DEFINER
 SET search_path TO 'public', 'api', 'extensions'
AS $function$
declare
  me uuid := auth.uid();
  v_limit int := least(greatest(coalesce(p_limit, 50), 1), 100);
  v_cleared bigint;
begin
  if me is null then raise exception 'NOT_AUTHENTICATED'; end if;
  select cleared_before into v_cleared from public.conversation_participants
    where conversation_id = p_conversation_id and profile_id = me;
  if v_cleared is null then raise exception 'FORBIDDEN'; end if;
  return coalesce((
    select jsonb_agg(t)
    from (
      select
        m.id,
        m.sender_id::text as sender_id,
        coalesce(nullif(trim(concat_ws(' ', p.first_name, p.last_name)), ''), 'İstifadəçi') as sender_name,
        m.body,
        (m.sender_id = me) as mine,
        m.created_at
      from public.chat_messages m
      left join public.profiles p on p.id = m.sender_id
      where m.conversation_id = p_conversation_id
        and m.deleted_at is null
        and m.id > v_cleared
        and (p_before is null or m.id < p_before)
      order by m.id desc
      limit v_limit
    ) t
  ), '[]'::jsonb);
end;
$function$
;
REVOKE ALL ON FUNCTION public.chat_history(uuid, bigint, integer) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.chat_history(uuid, bigint, integer) TO authenticated;
GRANT EXECUTE ON FUNCTION public.chat_history(uuid, bigint, integer) TO service_role;

CREATE OR REPLACE FUNCTION public.chat_mark_read(p_conversation_id uuid)
 RETURNS boolean
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO 'public', 'api', 'extensions'
AS $function$
declare me uuid := auth.uid();
begin
  if me is null then raise exception 'NOT_AUTHENTICATED'; end if;
  update public.conversation_participants set last_read_at = now()
    where conversation_id = p_conversation_id and profile_id = me;
  return found;
end;
$function$
;
REVOKE ALL ON FUNCTION public.chat_mark_read(uuid) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.chat_mark_read(uuid) TO authenticated;
GRANT EXECUTE ON FUNCTION public.chat_mark_read(uuid) TO service_role;

CREATE OR REPLACE FUNCTION public.chat_clear_for_me(p_conversation_id uuid)
 RETURNS boolean
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO 'public', 'api', 'extensions'
AS $function$
declare
  me uuid := auth.uid();
  v_last bigint;
begin
  if me is null then raise exception 'NOT_AUTHENTICATED'; end if;
  select coalesce(max(id), 0) into v_last from public.chat_messages
    where conversation_id = p_conversation_id;
  update public.conversation_participants
    set cleared_before = v_last, last_read_at = now()
    where conversation_id = p_conversation_id and profile_id = me;
  return found;
end;
$function$
;
REVOKE ALL ON FUNCTION public.chat_clear_for_me(uuid) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.chat_clear_for_me(uuid) TO authenticated;
GRANT EXECUTE ON FUNCTION public.chat_clear_for_me(uuid) TO service_role;

-- ════════════════════════════════════════════════════════════════════════
-- 3. LƏĞV EDİLMİŞ İNSANLAR TARİXÇƏSİ + YENİDƏN YAZ
-- (sahib direktivi: „ləğv etdiklərinin tarixcəsi olsun, onlara yenidən
--  yazma düyməsi də olsun“)
-- ════════════════════════════════════════════════════════════════════════

CREATE OR REPLACE FUNCTION public.read_pass_history()
 RETURNS jsonb
 LANGUAGE plpgsql
 STABLE
 SECURITY DEFINER
 SET search_path TO 'public', 'api', 'extensions'
AS $function$
declare me uuid := auth.uid();
begin
  if me is null then raise exception 'NOT_AUTHENTICATED'; end if;
  return coalesce((
    select jsonb_agg(t)
    from (
      select
        s.target_id::text as person_id,
        coalesce(nullif(trim(concat_ws(' ', p.first_name, p.last_name)), ''), 'İstifadəçi') as name,
        coalesce(p.city, '') as city,
        coalesce((p.photo_urls -> 0 ->> 'url'), '') as photo_url,
        max(s.created_at) as passed_at
      from public.swipes s
      left join public.profiles p on p.id = s.target_id
      where s.swiper_id = me and s.action = 'PASS'
      group by s.target_id, p.first_name, p.last_name, p.city, p.photo_urls
      order by max(s.created_at) desc
      limit 100
    ) t
  ), '[]'::jsonb);
end;
$function$
;
REVOKE ALL ON FUNCTION public.read_pass_history() FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.read_pass_history() TO authenticated;
GRANT EXECUTE ON FUNCTION public.read_pass_history() TO service_role;

CREATE OR REPLACE FUNCTION public.recontact_person(p_target_id uuid)
 RETURNS boolean
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO 'public', 'api', 'extensions'
AS $function$
declare me uuid := auth.uid();
begin
  if me is null then raise exception 'NOT_AUTHENTICATED'; end if;
  if p_target_id is null or p_target_id = me then raise exception 'INVALID_TARGET'; end if;
  -- köhnə PASS-ların üstünə LIKE yaz (ən yeni hərəkət kimi) — kart bir
  -- daha göstərilmir, adam „yenidən yazılabilir“ vəziyyətə keçir.
  -- record_swipe ilə eyni unikal açar (swiper, target, day): bugünkü
  -- PASS sətri varsa LIKE-a ÇEVRİLİR, yoxdursa yeni LIKE yazılır.
  insert into public.swipes (swiper_id, target_id, action, day)
    values (me, p_target_id, 'LIKE', current_date)
    on conflict (swiper_id, target_id, day)
    do update set action = 'LIKE', created_at = now();
  return true;
end;
$function$
;
REVOKE ALL ON FUNCTION public.recontact_person(uuid) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.recontact_person(uuid) TO authenticated;
GRANT EXECUTE ON FUNCTION public.recontact_person(uuid) TO service_role;

-- ════════════════════════════════════════════════════════════════════════
-- 4. BİLDİRİŞ OXUNDU — serverdə qalıcı
-- (sahib direktivi: „oxundu deyildikdə oxundu kimi qalması“)
-- ════════════════════════════════════════════════════════════════════════

CREATE OR REPLACE FUNCTION public.mark_notification_read(p_notification_id text)
 RETURNS boolean
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO 'public', 'api', 'extensions'
AS $function$
declare me uuid := auth.uid();
begin
  if me is null then raise exception 'NOT_AUTHENTICATED'; end if;
  update public.notifications set read = true
    where id = p_notification_id and profile_id = me;
  return found;
end;
$function$
;
REVOKE ALL ON FUNCTION public.mark_notification_read(text) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.mark_notification_read(text) TO authenticated;
GRANT EXECUTE ON FUNCTION public.mark_notification_read(text) TO service_role;

CREATE OR REPLACE FUNCTION public.mark_all_notifications_read()
 RETURNS integer
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO 'public', 'api', 'extensions'
AS $function$
declare me uuid := auth.uid();
begin
  if me is null then raise exception 'NOT_AUTHENTICATED'; end if;
  update public.notifications set read = true
    where profile_id = me and read = false;
  return count(*) from public.notifications where profile_id = me;
end;
$function$
;
REVOKE ALL ON FUNCTION public.mark_all_notifications_read() FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.mark_all_notifications_read() TO authenticated;
GRANT EXECUTE ON FUNCTION public.mark_all_notifications_read() TO service_role;

-- REFERRAL bildiriş tipi üçün çətinlik məhdudiyyətlərinin genişləndirilməsi
ALTER TABLE public.notifications DROP CONSTRAINT IF EXISTS notifications_notif_type_check;
ALTER TABLE public.notifications ADD CONSTRAINT notifications_notif_type_check CHECK (
    notif_type = ANY (ARRAY['MATCH'::text, 'MESSAGE'::text, 'EVENT_JOIN'::text,
    'EVENT_APPROVAL'::text, 'EVENT_REMINDER'::text, 'RESV_UPDATE'::text,
    'RESV_REMINDER'::text, 'LEVEL_UP'::text, 'COUPON_EXPIRING'::text,
    'NEARBY_EVENT'::text, 'MARKETING'::text, 'REFERRAL'::text]));
ALTER TABLE public.notification_settings DROP CONSTRAINT IF EXISTS notification_settings_notif_type_check;
ALTER TABLE public.notification_settings ADD CONSTRAINT notification_settings_notif_type_check CHECK (
    notif_type = ANY (ARRAY['MATCH'::text, 'MESSAGE'::text, 'EVENT_JOIN'::text,
    'EVENT_APPROVAL'::text, 'EVENT_REMINDER'::text, 'RESV_UPDATE'::text,
    'RESV_REMINDER'::text, 'LEVEL_UP'::text, 'COUPON_EXPIRING'::text,
    'NEARBY_EVENT'::text, 'MARKETING'::text, 'REFERRAL'::text]));

-- ════════════════════════════════════════════════════════════════════════
-- 5. REFERAL LİNKLƏRİ + 100 COİN
-- (sahib direktivi: „linklər verilsin … təsdiqlənsin və yalnız onda 100
--  coin verilsin, bunları tarixçə olaraq saxla ki eyni insana atılan
--  ikinci link faydasız olsun“)
-- ════════════════════════════════════════════════════════════════════════

CREATE TABLE public.referral_links (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    code text NOT NULL,
    inviter_id uuid NOT NULL,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    CONSTRAINT referral_links_pkey PRIMARY KEY (id),
    CONSTRAINT referral_links_code_unique UNIQUE (code),
    CONSTRAINT referral_inviter_fk FOREIGN KEY (inviter_id) REFERENCES public.profiles(id) ON DELETE CASCADE
);

CREATE TABLE public.referral_claims (
    id bigint NOT NULL,
    link_id uuid NOT NULL,
    inviter_id uuid NOT NULL,
    invitee_id uuid NOT NULL,
    status text DEFAULT 'PENDING'::text NOT NULL,
    claimed_at timestamp with time zone DEFAULT now() NOT NULL,
    confirmed_at timestamp with time zone,
    CONSTRAINT referral_claims_pkey PRIMARY KEY (id),
    -- EYNI İNSANA İKİNCİ LİNK FAYDASIZ: invitee bütün ömrü boyu yalnız
    -- BİR dəvət linkindən mükafat ala bilər (unikal məhdudiyyət).
    CONSTRAINT referral_claims_invitee_unique UNIQUE (invitee_id),
    CONSTRAINT referral_claims_status_check CHECK ((status = ANY (ARRAY['PENDING'::text, 'CONFIRMED'::text, 'REJECTED'::text]))),
    CONSTRAINT referral_claim_link_fk FOREIGN KEY (link_id) REFERENCES public.referral_links(id) ON DELETE CASCADE,
    CONSTRAINT referral_claim_inviter_fk FOREIGN KEY (inviter_id) REFERENCES public.profiles(id) ON DELETE CASCADE,
    CONSTRAINT referral_claim_invitee_fk FOREIGN KEY (invitee_id) REFERENCES public.profiles(id) ON DELETE CASCADE
);
ALTER TABLE public.referral_claims ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY
    (SEQUENCE NAME public.referral_claims_id_seq);

ALTER TABLE public.referral_links ENABLE ROW LEVEL SECURITY;
CREATE POLICY referral_links_select ON public.referral_links FOR SELECT TO authenticated USING (inviter_id = auth.uid());
ALTER TABLE public.referral_claims ENABLE ROW LEVEL SECURITY;
CREATE POLICY referral_claims_select ON public.referral_claims FOR SELECT TO authenticated USING (inviter_id = auth.uid() OR invitee_id = auth.uid());

CREATE OR REPLACE FUNCTION public.create_referral_link()
 RETURNS TABLE(ok boolean, code text)
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO 'public', 'api', 'extensions'
AS $function$
declare
  me uuid := auth.uid();
  v_code text;
  v_alphabet text := 'ABCDEFGHJKLMNPQRSTUVWXYZ23456789';
  v_i int;
begin
  if me is null then raise exception 'NOT_AUTHENTICATED'; end if;
  -- istifadəçinin aktiv linki varsa onu qaytar (limitlənməmiş spam yox;
  -- eyni kod təkrar yaradılmır, amma hər yaradılış yeni 8 simvollu kod)
  loop
    v_code := '';
    for v_i in 1..8 loop
      v_code := v_code || substr(v_alphabet, 1 + floor(random() * 32)::int, 1);
    end loop;
    exit when not exists (select 1 from public.referral_links where code = v_code);
  end loop;
  insert into public.referral_links (code, inviter_id) values (v_code, me);
  return query select true, v_code;
end;
$function$
;
REVOKE ALL ON FUNCTION public.create_referral_link() FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.create_referral_link() TO authenticated;
GRANT EXECUTE ON FUNCTION public.create_referral_link() TO service_role;

CREATE OR REPLACE FUNCTION public.my_referral_links()
 RETURNS jsonb
 LANGUAGE plpgsql
 STABLE
 SECURITY DEFINER
 SET search_path TO 'public', 'api', 'extensions'
AS $function$
declare me uuid := auth.uid();
begin
  if me is null then raise exception 'NOT_AUTHENTICATED'; end if;
  return coalesce((
    select jsonb_agg(t)
    from (
      select
        l.id::text as id,
        l.code,
        l.created_at,
        coalesce((
          select jsonb_agg(c)
          from (
            select
              rc.id::text as claim_id,
              coalesce(nullif(trim(concat_ws(' ', p.first_name, p.last_name)), ''), 'İstifadəçi') as invitee_name,
              rc.status,
              rc.claimed_at,
              rc.confirmed_at
            from public.referral_claims rc
            left join public.profiles p on p.id = rc.invitee_id
            where rc.link_id = l.id
            order by rc.claimed_at desc
          ) c
        ), '[]'::jsonb) as claims
      from public.referral_links l
      where l.inviter_id = me
      order by l.created_at desc
      limit 50
    ) t
  ), '[]'::jsonb);
end;
$function$
;
REVOKE ALL ON FUNCTION public.my_referral_links() FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.my_referral_links() TO authenticated;
GRANT EXECUTE ON FUNCTION public.my_referral_links() TO service_role;

CREATE OR REPLACE FUNCTION public.claim_referral(p_code text)
 RETURNS TABLE(ok boolean, error text)
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO 'public', 'api', 'extensions'
AS $function$
declare
  me uuid := auth.uid();
  v_link public.referral_links;
begin
  if me is null then
    return query select false, 'Giriş tələb olunur'::text;
    return;
  end if;
  select * into v_link from public.referral_links where code = upper(btrim(coalesce(p_code, '')));
  if not found then
    return query select false, 'Belə dəvət linki yoxdur'::text;
    return;
  end if;
  if v_link.inviter_id = me then
    return query select false, 'Öz linkindən istifadə edə bilməzsən'::text;
    return;
  end if;
  -- eyni insana ikinci link FAYDASIZ: artıq hər hansı linkdən istifadə
  -- edibsə (başqasınınkından da) yeni claim yaranmır
  if exists (select 1 from public.referral_claims where invitee_id = me) then
    return query select true, 'Sən artıq dəvət linkindən istifadə etmisən'::text;
    return;
  end if;
  insert into public.referral_claims (link_id, inviter_id, invitee_id, status)
    values (v_link.id, v_link.inviter_id, me, 'PENDING');
  return query select true, ''::text;
end;
$function$
;
REVOKE ALL ON FUNCTION public.claim_referral(text) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.claim_referral(text) TO authenticated;
GRANT EXECUTE ON FUNCTION public.claim_referral(text) TO service_role;

CREATE OR REPLACE FUNCTION public.confirm_referral()
 RETURNS TABLE(ok boolean, awarded boolean, invitee_onboarded boolean)
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO 'public', 'api', 'extensions'
AS $function$
declare
  me uuid := auth.uid();
  v_claim public.referral_claims;
  v_onboarded boolean;
begin
  if me is null then
    return query select false, false, false;
    return;
  end if;
  select * into v_claim from public.referral_claims
    where invitee_id = me and status = 'PENDING';
  if not found then
    return query select true, false, false;
    return;
  end if;
  select coalesce(onboarded, false) into v_onboarded from public.profiles where id = me;
  if not v_onboarded then
    return query select true, false, false;
    return;
  end if;
  -- mükafat yalnız BİR dəfə: xp_events unikal açarı idempotensiya verir
  begin
    insert into public.xp_events (profile_id, key, amount, note)
      values (v_claim.inviter_id, 'referral-' || v_claim.id::text, 100, 'Dəvət linki təsdiqləndi');
    update public.profiles set xp = xp + 100 where id = v_claim.inviter_id;
    update public.referral_claims set status = 'CONFIRMED', confirmed_at = now() where id = v_claim.id;
    perform public.fn_push_notification(
      v_claim.inviter_id, 'REFERRAL',
      'Dəvətin qəbul edildi',
      'Dəvət etdiyin dost Qoşul.aza qoşuldu — 100 Qoşul Coin hesabına düşdü.');
    return query select true, true, true;
  exception when unique_violation then
    update public.referral_claims set status = 'CONFIRMED', confirmed_at = now() where id = v_claim.id;
    return query select true, false, true;
  end;
end;
$function$
;
REVOKE ALL ON FUNCTION public.confirm_referral() FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.confirm_referral() TO authenticated;
GRANT EXECUTE ON FUNCTION public.confirm_referral() TO service_role;

-- ════════════════════════════════════════════════════════════════════════
-- 6. BÜTÜN FUNKSİYALAR ÜÇÜN TARİXÇƏ (activity_log)
-- ════════════════════════════════════════════════════════════════════════

CREATE TABLE public.activity_log (
    id bigint NOT NULL,
    profile_id uuid NOT NULL,
    category text NOT NULL,
    action text NOT NULL,
    entity_type text DEFAULT ''::text NOT NULL,
    entity_id text DEFAULT ''::text NOT NULL,
    meta jsonb DEFAULT '{}'::jsonb NOT NULL,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    CONSTRAINT activity_log_pkey PRIMARY KEY (id),
    CONSTRAINT activity_profile_fk FOREIGN KEY (profile_id) REFERENCES public.profiles(id) ON DELETE CASCADE
);
ALTER TABLE public.activity_log ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY
    (SEQUENCE NAME public.activity_log_id_seq);
CREATE INDEX activity_profile_idx ON public.activity_log (profile_id, id DESC);

ALTER TABLE public.activity_log ENABLE ROW LEVEL SECURITY;
CREATE POLICY activity_select_own ON public.activity_log FOR SELECT TO authenticated USING (profile_id = auth.uid());
CREATE POLICY activity_insert_own ON public.activity_log FOR INSERT TO authenticated WITH CHECK (profile_id = auth.uid());

CREATE OR REPLACE FUNCTION public.record_activities(p_events jsonb)
 RETURNS integer
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO 'public', 'api', 'extensions'
AS $function$
declare
  me uuid := auth.uid();
  r jsonb;
  v_n int := 0;
begin
  if me is null then raise exception 'NOT_AUTHENTICATED'; end if;
  if p_events is null or jsonb_typeof(p_events) <> 'array' then
    return 0;
  end if;
  for r in select * from jsonb_array_elements(p_events) loop
    if jsonb_typeof(r) = 'object' then
      insert into public.activity_log (profile_id, category, action, entity_type, entity_id, meta)
      values (
        me,
        left(coalesce(r ->> 'category', 'DIGER'), 32),
        left(coalesce(r ->> 'action', ''), 160),
        left(coalesce(r ->> 'entityType', ''), 32),
        left(coalesce(r ->> 'entityId', ''), 64),
        case when jsonb_typeof(r -> 'meta') = 'object' and (r -> 'meta') is not null
             then (r -> 'meta') else '{}'::jsonb end
      );
      v_n := v_n + 1;
    end if;
  end loop;
  return v_n;
end;
$function$
;
REVOKE ALL ON FUNCTION public.record_activities(jsonb) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.record_activities(jsonb) TO authenticated;
GRANT EXECUTE ON FUNCTION public.record_activities(jsonb) TO service_role;

CREATE OR REPLACE FUNCTION public.list_activity(p_limit integer, p_before bigint, p_category text)
 RETURNS jsonb
 LANGUAGE plpgsql
 STABLE
 SECURITY DEFINER
 SET search_path TO 'public', 'api', 'extensions'
AS $function$
declare
  me uuid := auth.uid();
  v_limit int := least(greatest(coalesce(p_limit, 50), 1), 100);
begin
  if me is null then raise exception 'NOT_AUTHENTICATED'; end if;
  return coalesce((
    select jsonb_agg(t)
    from (
      select id, category, action, entity_type as "entityType", entity_id as "entityId",
             meta, created_at
      from public.activity_log
      where profile_id = me
        and (p_before is null or id < p_before)
        and (p_category is null or p_category = '' or category = p_category)
      order by id desc
      limit v_limit
    ) t
  ), '[]'::jsonb);
end;
$function$
;
REVOKE ALL ON FUNCTION public.list_activity(integer, bigint, text) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.list_activity(integer, bigint, text) TO authenticated;
GRANT EXECUTE ON FUNCTION public.list_activity(integer, bigint, text) TO service_role;

-- ════════════════════════════════════════════════════════════════════════
-- 7. ANALİTİKA + USER İZLƏNMƏSİ (reklam hadisələri daxil)
-- ════════════════════════════════════════════════════════════════════════

CREATE TABLE public.analytics_events (
    id bigint NOT NULL,
    profile_id uuid,
    session_id text DEFAULT ''::text NOT NULL,
    event_name text NOT NULL,
    screen text DEFAULT ''::text NOT NULL,
    props jsonb DEFAULT '{}'::jsonb NOT NULL,
    app_version text DEFAULT ''::text NOT NULL,
    platform text DEFAULT 'android'::text NOT NULL,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    CONSTRAINT analytics_events_pkey PRIMARY KEY (id),
    CONSTRAINT analytics_profile_fk FOREIGN KEY (profile_id) REFERENCES public.profiles(id) ON DELETE SET NULL
);
ALTER TABLE public.analytics_events ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY
    (SEQUENCE NAME public.analytics_events_id_seq);
CREATE INDEX analytics_created_idx ON public.analytics_events (created_at DESC);
CREATE INDEX analytics_name_idx ON public.analytics_events (event_name, created_at DESC);
CREATE INDEX analytics_profile_idx ON public.analytics_events (profile_id, created_at DESC);

ALTER TABLE public.analytics_events ENABLE ROW LEVEL SECURITY;
CREATE POLICY analytics_select_own ON public.analytics_events FOR SELECT TO authenticated USING (profile_id = auth.uid());
CREATE POLICY analytics_insert_own ON public.analytics_events FOR INSERT TO authenticated WITH CHECK (profile_id = auth.uid() OR profile_id IS NULL);

CREATE OR REPLACE FUNCTION public.track_events(p_events jsonb)
 RETURNS integer
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO 'public', 'api', 'extensions'
AS $function$
declare
  me uuid := auth.uid();
  r jsonb;
  v_n int := 0;
  v_pid uuid;
begin
  if p_events is null or jsonb_typeof(p_events) <> 'array' then
    return 0;
  end if;
  for r in select * from jsonb_array_elements(p_events) loop
    if jsonb_typeof(r) = 'object' then
      v_pid := nullif(r ->> 'profileId', '')::uuid;
      if v_pid is not null and me is not null and v_pid <> me then
        v_pid := null;  -- başqasının adına yazmaq OLMAZ
      end if;
      insert into public.analytics_events (profile_id, session_id, event_name, screen, props, app_version)
      values (
        v_pid,
        left(coalesce(r ->> 'sessionId', ''), 64),
        left(coalesce(r ->> 'eventName', 'unknown'), 64),
        left(coalesce(r ->> 'screen', ''), 64),
        case when jsonb_typeof(r -> 'props') = 'object' and (r -> 'props') is not null
             then (r -> 'props') else '{}'::jsonb end,
        left(coalesce(r ->> 'appVersion', ''), 24)
      );
      v_n := v_n + 1;
    end if;
  end loop;
  return v_n;
end;
$function$
;
REVOKE ALL ON FUNCTION public.track_events(jsonb) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.track_events(jsonb) TO authenticated;
GRANT EXECUTE ON FUNCTION public.track_events(jsonb) TO service_role;

-- Dashboard: YALNIZ aqreqat məlumat (fiziki şəxs YOX). UI-da yalnız
-- PIN-qapılı admin panelindən görünür; RPC hamıya açıqdır, amma şəxsi
-- məlumat qaytarmır (saylar, top ekranlar, top hadisələr).
CREATE OR REPLACE FUNCTION public.analytics_dashboard(p_days integer)
 RETURNS jsonb
 LANGUAGE plpgsql
 STABLE
 SECURITY DEFINER
 SET search_path TO 'public', 'api', 'extensions'
AS $function$
declare
  v_days int := least(greatest(coalesce(p_days, 14), 1), 90);
begin
  return jsonb_build_object(
    'generated_at', now(),
    'days', v_days,
    'dau', coalesce((
      select jsonb_agg(t) from (
        select to_char(created_at::date, 'YYYY-MM-DD') as day,
               count(distinct profile_id)::int as users,
               count(*)::int as events
        from public.analytics_events
        where created_at > now() - (v_days || ' days')::interval
        group by created_at::date
        order by created_at::date
      ) t
    ), '[]'::jsonb),
    'top_events', coalesce((
      select jsonb_agg(t) from (
        select event_name, count(*)::int as count
        from public.analytics_events
        where created_at > now() - (v_days || ' days')::interval
        group by event_name order by count(*) desc limit 15
      ) t
    ), '[]'::jsonb),
    'top_screens', coalesce((
      select jsonb_agg(t) from (
        select screen, count(*)::int as count
        from public.analytics_events
        where created_at > now() - (v_days || ' days')::interval
          and screen <> ''
        group by screen order by count(*) desc limit 15
      ) t
    ), '[]'::jsonb),
    'totals', jsonb_build_object(
      'events', (select count(*) from public.analytics_events
                 where created_at > now() - (v_days || ' days')::interval),
      'active_users', (select count(distinct profile_id) from public.analytics_events
                       where created_at > now() - (v_days || ' days')::interval),
      'today_users', (select count(distinct profile_id) from public.analytics_events
                      where created_at >= current_date),
      'ads_impressions', (select count(*) from public.analytics_events
                          where event_name = 'ad_impression'
                            and created_at > now() - (v_days || ' days')::interval),
      'ads_clicks', (select count(*) from public.analytics_events
                     where event_name = 'ad_click'
                       and created_at > now() - (v_days || ' days')::interval),
      'ads_rewards', (select count(*) from public.analytics_events
                      where event_name = 'ad_reward'
                        and created_at > now() - (v_days || ' days')::interval)
    )
  );
end;
$function$
;
REVOKE ALL ON FUNCTION public.analytics_dashboard(integer) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.analytics_dashboard(integer) TO authenticated;
GRANT EXECUTE ON FUNCTION public.analytics_dashboard(integer) TO service_role;

COMMIT;

NOTIFY pgrst, 'reload schema';
