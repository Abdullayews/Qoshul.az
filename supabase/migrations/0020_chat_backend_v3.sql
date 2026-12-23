-- ════════════════════════════════════════════════════════════════════════
-- Qoshul.az — 0020: ÇAT + İNSANLARA YAZMA BACKEND (SIFIRDAN YAZILIŞ)
-- (Loop 38, sahib direktivi 2026-12-05:
--   „chatlar və insanlara yazma sisteminin bütün backendini sıfırdan yaz“
--   + „yenidən yaz dedikdə proqramın çökməsi problemini düzəlt“)
--
-- NƏ DƏYİŞİR (0015/0016 çərçivəsi saxlanılır — cədvəllər DƏYİŞMİZ; bütün
-- funksiyaların GÖVDƏLƏRİ sıfırdan yazılıb, kontraktlar uyğunlaşdırılıb):
--   1. recontact_person: BOOLEAN → JSONB {ok, conversation_id, title, error}
--      — LIKE yazır + DM söhbətini YARADIR + REAL conversation_id qaytarır.
--      Klient (ChatBackend.recontact) placeholder-siz aça bilir: „dm-{id}“
--      uuid-cast sinfi (Loop 31/33 çökmələrinin kökü) tam bağlanır.
--      LEGACY: köhnə boolean formatı klientdə qəbul olunur (roll-back safe).
--   2. read_pass_history: DISTINCT ON (target_id) — eyni insan neçə dəfə
--      keçilibsə bir sətir (klientdə LazyColumn key duplikat çökməsi üç
--      qatda qorunur: SQL DISTINCT ON → ChatBackend.distinctBy → UI dedup).
--   3. chat_ensure_conversation: DM yaradışında PARALEL REYSİ düzəldilir —
--      on conflict (dm_key) do nothing + fallback select (əvvəl iki paralel
--      açılış iki söhbət yaradıb mesajları bölürdü); iştirakçı yazımı da
--      on conflict do nothing (reys təhlükəsizdir).
--   4. EVENT/GROUP dublikat söhbətləri: keçmiş reyslərin artıqları BİR
--      DƏFƏ birləşdirilir (ən köhnə saxlanılır, mesajlar/iştirakçılar
--      köçürülür) + partial UNIQUE indekslər gələcək reysləri bağlayır.
--   5. chat_send: rate-limit pəncərəsi tək atomic upsert (əvvəlki
--      insert→update cütündə pəncərə yarışı vardı) + saatda 60 mesaj
--      (insan üçün rahat, spam üçün dar) + spam yoxlaması üçün indeks.
--   6. Bütün funksiyalarda: məcburi NOT_AUTHENTICATED qayıdışları İSTİSNA
--      YOX — chat_open/recontact contract-dili (ok=false + error) qədər
--      genişləndirilə bilməyənlər (chat_history/chat_conversations istisna
--      atır — klientdə runCatching total-try qoruyur; 0015-dən belədir).
-- ════════════════════════════════════════════════════════════════════════

BEGIN;

-- ════════════════════════════════════════════════════════════════════════
-- 0. STRUKTUR SƏRTLƏŞDİRMƏLƏRİ (idempotent)
-- ════════════════════════════════════════════════════════════════════════

-- 0.1 Spam yoxlaması üçün indeks (chat_send 60s eyni-mətn sorğusu):
--     əvvəl seq scan idi — aktiv istifadəçidə hər gonderiş bütün cədvəli yoxlayırdı.
CREATE INDEX IF NOT EXISTS chat_msg_sender_time_idx
    ON public.chat_messages USING btree (sender_id, created_at DESC);

-- 0.2 KEÇMİŞ reys artıqları: eyni EVENT/GROUP-a iki söhbət yaranıbsa —
--     ən köhnə SAXBİLİNİR, mesajlar və iştirakçılar oraya KÖÇÜRÜLÜR,
--     artıqlar SİLİNİR. Boşdurasa heç nə etmir (idempotentdir).
--     (növ AYRIDILIR: event_id ↔ group_id mətn-ləri nəzəri toqquşa
--     bildiyindən OR birləşdirməsi YOX — hər növ öz dövründə emal olunur)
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

-- 0.3 Gələcək reysləri bağlayan tək-təklik indeksləri (partial — DM-siz
--     sətirlərə toxunmur). 0.2-dən SONRA yaradılır (əks halda mövcud
--     artıqlar index yaratmağı çöküdərdi).
CREATE UNIQUE INDEX IF NOT EXISTS conversations_event_uidx
    ON public.conversations (event_id) WHERE event_id IS NOT NULL;
CREATE UNIQUE INDEX IF NOT EXISTS conversations_group_uidx
    ON public.conversations (group_id) WHERE group_id IS NOT NULL;

-- ════════════════════════════════════════════════════════════════════════
-- 1. ÇAT ÇEKİRDEYİ — chat_ensure_conversation (REYS-TƏHLÜKƏSİZ)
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
begin
  if me is null then raise exception 'NOT_AUTHENTICATED'; end if;

  if p_kind = 'DM' then
    if p_recipient_id is null or p_recipient_id = me then
      raise exception 'INVALID_RECIPIENT';
    end if;
    v_key := least(me, p_recipient_id)::text || '|' || greatest(me, p_recipient_id)::text;
    -- 0020 reys düzəlişi: on conflict + fallback — iki paralel açılış
    -- əvvəl ikinci inserti unique pozuntusundan ÇÖKDÜRÜRDÜ; indi conflict
    -- səssiz udulur və mövcud söhbət götürülür.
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

  elsif p_kind = 'EVENT' then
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

  elsif p_kind = 'GROUP' then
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
-- 2. AÇILIŞ — chat_open (giriş qapıları + REAL id; kontrakt 0016-dəkidir)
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
-- 3. GÖNDƏRMƏ — chat_send (atomic rate-limit + qapılar + spam yoxlaması)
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

  -- 0020: rate limit TƏK ATOMİK upsert — pəncərə keçibsə SIFIRLANIR və 1
  -- yazılır, yoxsa +1 (əvvəlki insert→update cütü iki paralel mesajda
  -- itkili sayırdı). Saatda 60 mesaj: insan axını üçün rahat, spam üçün dar.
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

  -- 60 s spam yoxlaması (eyni mətn) — 0.1-dəki indeksləndi
  if exists (
    select 1 from public.chat_messages
    where sender_id = me and body = v_msg and created_at > now() - interval '60 seconds'
  ) then
    return query select false, 'Eyni mesajı təkrar göndərmə'::text, null::bigint, null::uuid;
    return;
  end if;

  -- giriş qapıları (növlər üzrə)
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
$function$;
REVOKE ALL ON FUNCTION public.chat_send(text, text, text, uuid, text) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.chat_send(text, text, text, uuid, text) TO authenticated;
GRANT EXECUTE ON FUNCTION public.chat_send(text, text, text, uuid, text) TO service_role;

-- ════════════════════════════════════════════════════════════════════════
-- 4. SİYAHILAR — chat_conversations + chat_history (kontratlar dəyişməz)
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
-- 5. OXUNDU / TƏMİZLƏ (watermark) — kontratlar dəyişməz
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
-- 6. YENİDƏN YAZ — recontact_person (YENİ JSONB KONTRAT:
--    LIKE yaz + DM YARAT + REAL conversation_id qaytar)
-- ════════════════════════════════════════════════════════════════════════

-- 0015 boolean variant yaradıb; qayıdış tipini CREATE OR REPLACE ilə
-- dəyişmək olmur → əvvəlcə köhnə imza silinir (0030-da eyni qayda).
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

  -- 1) serverdə ən yeni hərəkət LIKE yazılır (kart bir daha göstərilmir;
  --    bugünkü PASS sətri varsa LIKE-a ÇEVRİLİR, yoxdursa yeni LIKE yazılır)
  insert into public.swipes (swiper_id, target_id, action, day)
    values (me, p_target_id, 'LIKE', current_date)
    on conflict (swiper_id, target_id, day)
    do update set action = 'LIKE', created_at = now();

  -- 2) DM söhbəti tapılır/yaradılır (reys-təhlükəsiz chat_ensure_conversation)
  v_conv := public.chat_ensure_conversation('DM', null, null, p_target_id);
  select coalesce(nullif(trim(concat_ws(' ', p.first_name, p.last_name)), ''), 'İstifadəçi')
    into v_title from public.profiles p where p.id = p_target_id;

  -- 3) REAL id qaytarılır → klient (ChatBackend.recontact) placeholder
  --    „dm-{id}“ YARATMIR, uuid-cast xətası sinfi mövcud olmur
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
-- 7. LƏĞV EDİLMİŞLƏR TARİXÇƏSİ — read_pass_history
--    (DISTINCT ON: eyni insan iki dəfə keçilibsə BİR sətir — son tarixlə)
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
        person_id, name, city, photo_url, passed_at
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
