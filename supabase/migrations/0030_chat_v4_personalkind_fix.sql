-- ════════════════════════════════════════════════════════════════════════
-- Qoshul.az — 0030: ÇAT V4 + İNSANLARA YAZMA (SIFIRDAN — KÖK DÜZƏLİŞ)
-- (Loop 39, sahib direktivi 2026-12-05: „chat sistemi hələ işləmir, tam
--  sıfırdan yaz“ + „user hansı pəncərəni açsa anlıq olaraq ordakı
--  fielddən databaseyə info versin“)
--
-- PROD DİAQNOZU (canlı, 2026-12-05 — anon+xüsusi test hesabları ilə):
--   • chat_conversations / chat_history / chat_mark_read / recontact_person
--     MÖVCUDDUR (0015 tətbiq olunub) və işləyir;
--   • chat_open YOXDUR (PGRST202 — 0016+ tətbiq olunmayıb) → DM açılışı
--     heç vaxt REAL conversation_id qayıtmır;
--   • ✘ ƏSAS BUG: chat_send(p_kind='PERSONAL') → P0001 INVALID_KIND —
--     0015-in chat_send-i PERSONAL qapısından keçir, amma daxildə
--     chat_ensure_conversation(p_kind)-ə OLDUĞU KİMİ ötürür; ensure isə
--     YALNIZ 'DM' tanıyır → PERSONAL mesaj GÖNDƏRİLMİR (0016/0020-də də
--     eyni bug). BU MİQRASİYA KÖKDƏN DÜZƏLDİR.
--
-- NİYƏ 0030 (0020 artıq var idi?): migrations qeyd-əsaslıdır — tətbiq
-- olunmuş fayl redaktə olunmur; 0030 hər bir DB vəziyyətində (0015
-- tətbiqli / tətbiqsiz, 0016/0020 tətbiqli / tətbiqsiz) FƏRQETMƏZ,
-- hamısını İDEMPOTENT şəkildə düzgün son vəziyyətə gətirir.
--
-- DƏYİŞİKLİKLƏR (v4):
--   1. chat_ensure_conversation: p_kind NORMALİZASİYASI — 'PERSONAL' ≡ 'DM'
--      (klient hər ikisini göndərir; 0015 INVALID_KIND bug-ının kök həlli);
--   2. chat_send: PERSONAL/DM hər ikisi qəbul olunur, ensure-yə normallaşdırılmış
--      ötürülür; rate-limit saatda 60 (atomik upsert); 60s eyni-mətn spam qapısı;
--   3. chat_open: prod-a gətirilir (kontrat 0016/0020-dəkidir — jsonb
--      {ok, conversation_id, title, error}); giriş qapıları: DM blok/alıcı,
--      EVENT iştirakçı/təşkilatçı, GROUP üzv;
--   4. DM yaradış reysi: on conflict (dm_key) do nothing + fallback select;
--   5. EVENT/GROUP keçmiş reys artıqları birləşdirilir + partial UNIQUE;
--   6. read_pass_history: DISTINCT ON (target_id) — LazyColumn key dedup qatı;
--   7. recontact_person: jsonb {ok, conversation_id, title, error} —
--      klient placeholder-siz açılır (legacy boolean da qəbul olunur);
--   8. Hamısı CREATE OR REPLACE / IF NOT EXISTS — təkrar işləmə təhlükəsizdir.
-- ════════════════════════════════════════════════════════════════════════

BEGIN;

-- ════════════════════════════════════════════════════════════════════════
-- 0. STRUKTUR (idempotent — 0015 tətbiq olunmayıbsa cədvəlləri yaradır)
-- ════════════════════════════════════════════════════════════════════════

CREATE TABLE IF NOT EXISTS public.conversations (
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
CREATE INDEX IF NOT EXISTS conversations_last_msg_idx ON public.conversations USING btree (last_message_at DESC);
CREATE INDEX IF NOT EXISTS conversations_event_idx ON public.conversations (event_id);
CREATE INDEX IF NOT EXISTS conversations_group_idx ON public.conversations (group_id);

CREATE TABLE IF NOT EXISTS public.conversation_participants (
    conversation_id uuid NOT NULL,
    profile_id uuid NOT NULL,
    last_read_at timestamp with time zone DEFAULT now() NOT NULL,
    cleared_before bigint DEFAULT 0 NOT NULL,
    joined_at timestamp with time zone DEFAULT now() NOT NULL,
    CONSTRAINT conversation_participants_pkey PRIMARY KEY (conversation_id, profile_id),
    CONSTRAINT conv_part_conv_fk FOREIGN KEY (conversation_id) REFERENCES public.conversations(id) ON DELETE CASCADE,
    CONSTRAINT conv_part_profile_fk FOREIGN KEY (profile_id) REFERENCES public.profiles(id) ON DELETE CASCADE
);
CREATE INDEX IF NOT EXISTS conv_part_profile_idx ON public.conversation_participants (profile_id);

CREATE TABLE IF NOT EXISTS public.chat_messages (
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
CREATE INDEX IF NOT EXISTS chat_msg_conv_idx ON public.chat_messages (conversation_id, id DESC);
CREATE INDEX IF NOT EXISTS chat_msg_sender_time_idx ON public.chat_messages USING btree (sender_id, created_at DESC);

-- chat_messages.id identity (0015-də ADD GENERATED idi — idempotent qol)
DO $$
BEGIN
  IF NOT EXISTS (
    SELECT 1 FROM information_schema.columns
    WHERE table_schema = 'public' AND table_name = 'chat_messages'
      AND column_name = 'id' AND is_identity = 'YES'
  ) THEN
    ALTER TABLE public.chat_messages ALTER COLUMN id
      ADD GENERATED ALWAYS AS IDENTITY (SEQUENCE NAME public.chat_messages_id_seq);
  END IF;
END
$$;

-- ════════════════════════════════════════════════════════════════════════
-- 1. KEÇMİŞ EVENT/GROUP reys artıqlarının birləşdirilməsi (idempotent)
-- ════════════════════════════════════════════════════════════════════════

DO $$
DECLARE
  dup record;
  keep uuid;
BEGIN
  FOR dup IN
    SELECT 'EVENT'::text AS kind, event_id AS ref FROM public.conversations
      WHERE event_id IS NOT NULL GROUP BY event_id HAVING count(*) > 1
    UNION ALL
    SELECT 'GROUP'::text AS kind, group_id AS ref FROM public.conversations
      WHERE group_id IS NOT NULL GROUP BY group_id HAVING count(*) > 1
  LOOP
    FOR keep IN
      SELECT id FROM public.conversations
        WHERE (dup.kind = 'EVENT' AND event_id = dup.ref)
           OR (dup.kind = 'GROUP' AND group_id = dup.ref)
        ORDER BY created_at ASC LIMIT 1
    LOOP
      UPDATE public.chat_messages SET conversation_id = keep
        WHERE conversation_id IN (
          SELECT id FROM public.conversations
          WHERE ((dup.kind = 'EVENT' AND event_id = dup.ref)
              OR (dup.kind = 'GROUP' AND group_id = dup.ref)) AND id <> keep);
      INSERT INTO public.conversation_participants (conversation_id, profile_id)
        SELECT keep, profile_id FROM public.conversation_participants
        WHERE conversation_id IN (
          SELECT id FROM public.conversations
          WHERE ((dup.kind = 'EVENT' AND event_id = dup.ref)
              OR (dup.kind = 'GROUP' AND group_id = dup.ref)) AND id <> keep)
        ON CONFLICT DO NOTHING;
      DELETE FROM public.conversation_participants
        WHERE conversation_id IN (
          SELECT id FROM public.conversations
          WHERE ((dup.kind = 'EVENT' AND event_id = dup.ref)
              OR (dup.kind = 'GROUP' AND group_id = dup.ref)) AND id <> keep);
      DELETE FROM public.conversations
        WHERE ((dup.kind = 'EVENT' AND event_id = dup.ref)
            OR (dup.kind = 'GROUP' AND group_id = dup.ref)) AND id <> keep;
    END LOOP;
  END LOOP;
END
$$;

CREATE UNIQUE INDEX IF NOT EXISTS conversations_event_uidx
    ON public.conversations (event_id) WHERE event_id IS NOT NULL;
CREATE UNIQUE INDEX IF NOT EXISTS conversations_group_uidx
    ON public.conversations (group_id) WHERE group_id IS NOT NULL;

-- ════════════════════════════════════════════════════════════════════════
-- 2. ÇAT ÇEKİRDEYİ — chat_ensure_conversation (V4: PERSONAL ≡ DM)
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
  v_kind text;
begin
  if me is null then raise exception 'NOT_AUTHENTICATED'; end if;

  -- ✘→✓ V4 KÖK DÜZƏLİŞİ: 'PERSONAL' ≡ 'DM' — klient hər ikisini göndərir;
  -- 0015-in chat_send-i buraya 'PERSONAL' ötürüb INVALID_KIND ilə çökürdü.
  v_kind := case p_kind when 'PERSONAL' then 'DM' else p_kind end;

  if v_kind = 'DM' then
    if p_recipient_id is null or p_recipient_id = me then
      raise exception 'INVALID_RECIPIENT';
    end if;
    v_key := least(me, p_recipient_id)::text || '|' || greatest(me, p_recipient_id)::text;
    -- reys-təhlükəsiz yaradış: paralel açılışda ikinci insert unique
    -- pozuntusundan ÇÖKMÜRDÜ; indi conflict səssiz udulub mövcud götürülür
    insert into public.conversations (kind, dm_key)
      values ('DM', v_key)
      on conflict (dm_key) do nothing
      returning id into v_conv;
    if v_conv is null then
      select id into v_conv from public.conversations
        where kind = 'DM' and dm_key = v_key;
    end if;
    insert into public.conversation_participants (conversation_id, profile_id)
      values (v_conv, me), (v_conv, p_recipient_id)
      on conflict do nothing;

  elsif v_kind = 'EVENT' then
    select id into v_conv from public.conversations
      where kind = 'EVENT' and event_id = p_event_id;
    if v_conv is null then
      select host_profile_id into v_host from public.events where id = p_event_id;
      insert into public.conversations (kind, event_id)
        values ('EVENT', p_event_id) returning id into v_conv;
      if v_host is not null then
        insert into public.conversation_participants (conversation_id, profile_id)
          values (v_conv, v_host) on conflict do nothing;
      end if;
      insert into public.conversation_participants (conversation_id, profile_id)
        select v_conv, ep.profile_id from public.event_participants ep
        where ep.event_id = p_event_id
        on conflict do nothing;
    end if;
    insert into public.conversation_participants (conversation_id, profile_id)
      values (v_conv, me) on conflict do nothing;

  elsif v_kind = 'GROUP' then
    select id into v_conv from public.conversations
      where kind = 'GROUP' and group_id = p_group_id;
    if v_conv is null then
      insert into public.conversations (kind, group_id)
        values ('GROUP', p_group_id) returning id into v_conv;
      insert into public.conversation_participants (conversation_id, profile_id)
        select v_conv, gm.profile_id from public.group_members gm
        where gm.group_id = p_group_id
        on conflict do nothing;
    end if;
    insert into public.conversation_participants (conversation_id, profile_id)
      values (v_conv, me) on conflict do nothing;

  else
    raise exception 'INVALID_KIND';
  end if;

  return v_conv;
end;
$function$;
REVOKE ALL ON FUNCTION public.chat_ensure_conversation(text, text, text, uuid) FROM PUBLIC, anon, authenticated;
GRANT EXECUTE ON FUNCTION public.chat_ensure_conversation(text, text, text, uuid) TO service_role;

-- ════════════════════════════════════════════════════════════════════════
-- 3. AÇILIŞ — chat_open (prod-da YOX idi; kontrat 0016/0020-dəkidir)
-- ════════════════════════════════════════════════════════════════════════

CREATE OR REPLACE FUNCTION public.chat_open(p_kind text, p_event_id text, p_group_id text, p_recipient_id uuid)
 RETURNS jsonb
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO 'public', 'api', 'extensions'
AS $function$
declare
  me uuid := auth.uid();
  v_conv uuid;
  v_title text;
  v_other text := '';
begin
  if me is null then
    return jsonb_build_object('ok', false, 'error', 'Giriş tələb olunur');
  end if;

  if p_kind = 'PERSONAL' or p_kind = 'DM' then
    if p_recipient_id is null or p_recipient_id = me then
      return jsonb_build_object('ok', false, 'error', 'Alıcı yanlışdır');
    end if;
    if not exists (select 1 from public.profiles where id = p_recipient_id) then
      return jsonb_build_object('ok', false, 'error', 'İstifadəçi tapılmadı');
    end if;
    if exists (
      select 1 from public.blocks b
      where (b.blocker_id = me and b.blocked_id = p_recipient_id)
         or (b.blocker_id = p_recipient_id and b.blocked_id = me)
    ) then
      return jsonb_build_object('ok', false, 'error', 'Bu söhbət bağlanıb');
    end if;
    v_conv := public.chat_ensure_conversation('DM', null, null, p_recipient_id);
    select coalesce(nullif(trim(concat_ws(' ', p.first_name, p.last_name)), ''), 'İstifadəçi')
      into v_title from public.profiles p where p.id = p_recipient_id;
    v_other := p_recipient_id::text;

  elsif p_kind = 'EVENT' then
    if not exists (select 1 from public.events where id = p_event_id) then
      return jsonb_build_object('ok', false, 'error', 'Tədbir tapılmadı');
    end if;
    if not exists (
      select 1 from public.event_participants ep
      where ep.event_id = p_event_id and ep.profile_id = me and ep.status = 'JOINED'
    ) and not exists (
      select 1 from public.events e where e.id = p_event_id and e.host_profile_id = me
    ) then
      return jsonb_build_object('ok', false, 'error', 'Bu tədbirin iştirakçısı deyilsən');
    end if;
    v_conv := public.chat_ensure_conversation('EVENT', p_event_id, null, null);
    select coalesce(e.title, 'Tədbir söhbəti') into v_title
      from public.events e where e.id = p_event_id;

  elsif p_kind = 'GROUP' then
    if not exists (select 1 from public.groups where id = p_group_id) then
      return jsonb_build_object('ok', false, 'error', 'Qrup tapılmadı');
    end if;
    if not exists (
      select 1 from public.group_members gm
      where gm.group_id = p_group_id and gm.profile_id = me
    ) then
      return jsonb_build_object('ok', false, 'error', 'Bu qrupun üzvü deyilsən');
    end if;
    v_conv := public.chat_ensure_conversation('GROUP', null, p_group_id, null);
    select coalesce(g.name, 'Qrup söhbəti') into v_title
      from public.groups g where g.id = p_group_id;

  else
    return jsonb_build_object('ok', false, 'error', 'Söhbət növü yanlışdır');
  end if;

  return jsonb_build_object(
    'ok', true,
    'error', '',
    'conversation_id', coalesce(v_conv::text, ''),
    'title', coalesce(v_title, 'Söhbət'),
    'other_id', v_other
  );
end;
$function$;
REVOKE ALL ON FUNCTION public.chat_open(text, text, text, uuid) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.chat_open(text, text, text, uuid) TO authenticated;
GRANT EXECUTE ON FUNCTION public.chat_open(text, text, text, uuid) TO service_role;

-- ════════════════════════════════════════════════════════════════════════
-- 4. GÖNDƏRMƏ — chat_send (V4: PERSONAL işləyir, atomik rate-limit)
-- ════════════════════════════════════════════════════════════════════════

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
  v_hits int;
begin
  if me is null then
    return query select false, 'Giriş tələb olunur'::text, null::bigint, null::uuid;
    return;
  end if;
  if char_length(v_msg) not between 1 and 2000 then
    return query select false, 'Mesaj 1-2000 simvol olmalıdır'::text, null::bigint, null::uuid;
    return;
  end if;
  if p_kind not in ('EVENT', 'DM', 'PERSONAL', 'GROUP') then
    return query select false, 'Söhbət növü yanlışdır'::text, null::bigint, null::uuid;
    return;
  end if;

  -- rate limit: TƏK atomik upsert (pəncərə keçibsə sıfırlanır; saatda 60)
  insert into public.rate_limit_buckets (bucket_key, window_start, window_end, hit_count)
    values ('msg:' || me::text, now(), now() + interval '1 hour', 1)
    on conflict (bucket_key) do update set
      hit_count = case when public.rate_limit_buckets.window_end <= now() then 1
                       else public.rate_limit_buckets.hit_count + 1 end,
      window_start = case when public.rate_limit_buckets.window_end <= now() then now()
                          else public.rate_limit_buckets.window_start end,
      window_end = case when public.rate_limit_buckets.window_end <= now() then now() + interval '1 hour'
                        else public.rate_limit_buckets.window_end end,
      updated_at = now()
    returning hit_count into v_hits;
  if v_hits > 60 then
    return query select false, 'Çox tez yazırsan — bir az gözlə'::text, null::bigint, null::uuid;
    return;
  end if;

  -- 60 s spam yoxlaması (eyni mətn)
  if exists (
    select 1 from public.chat_messages
    where sender_id = me and body = v_msg and created_at > now() - interval '60 seconds'
  ) then
    return query select false, 'Eyni mesajı təkrar göndərmə'::text, null::bigint, null::uuid;
    return;
  end if;

  -- giriş qapıları
  if p_kind = 'EVENT' then
    if not exists (
      select 1 from public.event_participants ep
      where ep.event_id = p_event_id and ep.profile_id = me and ep.status = 'JOINED'
    ) and not exists (
      select 1 from public.events e where e.id = p_event_id and e.host_profile_id = me
    ) then
      return query select false, 'Bu tədbirin iştirakçısı deyilsən'::text, null::bigint, null::uuid;
      return;
    end if;
  elsif p_kind = 'PERSONAL' or p_kind = 'DM' then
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
  end if;

  -- ✘→✓ V4: ensure artıq PERSONAL-ı DM kimi normallaşdırır — INVALID_KIND YOX
  v_conv := public.chat_ensure_conversation(p_kind, p_event_id, p_group_id, p_recipient_id);
  insert into public.chat_messages (conversation_id, sender_id, body)
    values (v_conv, me, v_msg) returning id into v_mid;
  update public.conversations set last_message_at = now() where id = v_conv;
  -- göndərən öz mesajını oxunmuş kimi işarələyir.
  -- PROD REYSİ KƏŞFİ: RETURNS TABLE-in OUT parametri „conversation_id“
  -- WHERE-dəki eyniadlı sütunla 42702 „ambiguous“ verirdi → alias ilə
  -- dəqiqləşdirilir (cp.) — bu, 0015/0020-də də latent idi, amma
  -- INVALID_KIND daha tez qırdığı üçün heç vaxt çatılmırdı.
  update public.conversation_participants as cp set last_read_at = now()
    where cp.conversation_id = v_conv and cp.profile_id = me;
  return query select true, ''::text, v_mid, v_conv;
end;
$function$;
REVOKE ALL ON FUNCTION public.chat_send(text, text, text, uuid, text) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.chat_send(text, text, text, uuid, text) TO authenticated;
GRANT EXECUTE ON FUNCTION public.chat_send(text, text, text, uuid, text) TO service_role;

-- ════════════════════════════════════════════════════════════════════════
-- 5. SİYAHILAR — chat_conversations + chat_history (kontrat dəyişməz)
-- ════════════════════════════════════════════════════════════════════════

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
$function$;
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
$function$;
REVOKE ALL ON FUNCTION public.chat_history(uuid, bigint, integer) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.chat_history(uuid, bigint, integer) TO authenticated;
GRANT EXECUTE ON FUNCTION public.chat_history(uuid, bigint, integer) TO service_role;

-- ════════════════════════════════════════════════════════════════════════
-- 6. OXUNDU / TƏMİZLƏ (watermark)
-- ════════════════════════════════════════════════════════════════════════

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
$function$;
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
$function$;
REVOKE ALL ON FUNCTION public.chat_clear_for_me(uuid) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.chat_clear_for_me(uuid) TO authenticated;
GRANT EXECUTE ON FUNCTION public.chat_clear_for_me(uuid) TO service_role;

-- ════════════════════════════════════════════════════════════════════════
-- 7. YENİDƏN YAZ — recontact_person (jsonb: LIKE + DM + REAL id)
-- PROD-SPECİFİK: 0015-in boolean variantı qayıdış TİPİNİ dəyişməyə imkan
-- vermir (PGRST "cannot change return type") → əvvəlcədən təhlükəsiz
-- DROP (yalnız köhnə/köhnə imzalar; yeni jsonb dərhal yaradılır).
-- ════════════════════════════════════════════════════════════════════════

DROP FUNCTION IF EXISTS public.recontact_person(uuid);

CREATE OR REPLACE FUNCTION public.recontact_person(p_target_id uuid)
 RETURNS jsonb
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO 'public', 'api', 'extensions'
AS $function$
declare
  me uuid := auth.uid();
  v_conv uuid;
  v_title text;
begin
  if me is null then
    return jsonb_build_object('ok', false, 'error', 'Giriş tələb olunur');
  end if;
  if p_target_id is null or p_target_id = me then
    return jsonb_build_object('ok', false, 'error', 'Alıcı yanlışdır');
  end if;
  if not exists (select 1 from public.profiles where id = p_target_id) then
    return jsonb_build_object('ok', false, 'error', 'İstifadəçi tapılmadı');
  end if;
  if exists (
    select 1 from public.blocks b
    where (b.blocker_id = me and b.blocked_id = p_target_id)
       or (b.blocker_id = p_target_id and b.blocked_id = me)
  ) then
    return jsonb_build_object('ok', false, 'error', 'Bu söhbət bağlanıb');
  end if;

  -- ən yeni hərəkət LIKE yazılır (kart geri gəlmir)
  insert into public.swipes (swiper_id, target_id, action, day)
    values (me, p_target_id, 'LIKE', current_date)
    on conflict (swiper_id, target_id, day)
    do update set action = 'LIKE', created_at = now();

  v_conv := public.chat_ensure_conversation('DM', null, null, p_target_id);
  select coalesce(nullif(trim(concat_ws(' ', p.first_name, p.last_name)), ''), 'İstifadəçi')
    into v_title from public.profiles p where p.id = p_target_id;

  return jsonb_build_object(
    'ok', true,
    'error', '',
    'conversation_id', coalesce(v_conv::text, ''),
    'title', coalesce(v_title, 'Söhbət')
  );
end;
$function$;
REVOKE ALL ON FUNCTION public.recontact_person(uuid) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.recontact_person(uuid) TO authenticated;
GRANT EXECUTE ON FUNCTION public.recontact_person(uuid) TO service_role;

-- ════════════════════════════════════════════════════════════════════════
-- 8. LƏĞV EDİLMİŞLƏR TARİXÇƏSİ — DISTINCT ON (dedup üç qatından biri)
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
      select person_id, name, city, photo_url, passed_at
      from (
        select distinct on (s.target_id)
          s.target_id::text as person_id,
          coalesce(nullif(trim(concat_ws(' ', p.first_name, p.last_name)), ''), 'İstifadəçi') as name,
          coalesce(p.city, '') as city,
          coalesce((p.photo_urls -> 0 ->> 'url'), '') as photo_url,
          s.created_at as passed_at
        from public.swipes s
        left join public.profiles p on p.id = s.target_id
        where s.swiper_id = me and s.action = 'PASS'
        order by s.target_id, s.created_at desc
      ) d
      order by d.passed_at desc
      limit 100
    ) t
  ), '[]'::jsonb);
end;
$function$;
REVOKE ALL ON FUNCTION public.read_pass_history() FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.read_pass_history() TO authenticated;
GRANT EXECUTE ON FUNCTION public.read_pass_history() TO service_role;

COMMIT;

NOTIFY pgrst, 'reload schema';
