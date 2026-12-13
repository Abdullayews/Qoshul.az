-- ═══════════════════════════════════════════════════════════════════
-- 0105_functions_chat.sql — çat (v4 kontraktı + v1 wrapper).
--
-- YALNIZ BİR çat sistemi var: conversations + chat_messages. Köhnə v1
-- „messages“ cədvəli VIEW-dur (0103) — app-in köhnə oxu yolu işləyir,
-- send_message RPC isə eyni yeni sistemə yazır (ikili yazma yoxdur).
-- ═══════════════════════════════════════════════════════════════════

-- Daxili: söhbəti tap/yarat (qapı yoxlaması YOXDUR — yalnız içəridən;
-- service_role və RPC-lər çağırır, app rollarına bağlıdır).
create or replace function public.chat_ensure_conversation(
  p_kind text, p_event_id text, p_group_id text, p_recipient_id uuid)
returns uuid
language plpgsql security definer set search_path to public, extensions as $$
declare
  me uuid := auth.uid();
  v_conv uuid;
  v_kind text := case when p_kind in ('DM', 'PERSONAL') then 'DM'
                      when p_kind = 'EVENT' then 'EVENT'
                      when p_kind = 'GROUP' then 'GROUP' end;
  v_dm_key text;
begin
  if me is null or v_kind is null then raise exception 'BAD_INPUT'; end if;

  if v_kind = 'DM' then
    if p_recipient_id is null or p_recipient_id = me then raise exception 'BAD_INPUT'; end if;
    v_dm_key := least(me, p_recipient_id) || ':' || greatest(me, p_recipient_id);
    select id into v_conv from public.conversations where dm_key = v_dm_key;
    if v_conv is null then
      insert into public.conversations (kind, dm_key)
      values ('DM', v_dm_key) returning id into v_conv;
      insert into public.conversation_participants (conversation_id, profile_id)
      values (v_conv, me), (v_conv, p_recipient_id)
      on conflict do nothing;
    end if;

  elsif v_kind = 'EVENT' then
    select id into v_conv from public.conversations where event_id = p_event_id;
    if v_conv is null then
      insert into public.conversations (kind, event_id)
      values ('EVENT', p_event_id) returning id into v_conv;
      insert into public.conversation_participants (conversation_id, profile_id)
      select v_conv, ep.profile_id
      from public.event_participants ep
      where ep.event_id = p_event_id
      union
      select v_conv, e.host_profile_id from public.events e where e.id = p_event_id
      on conflict do nothing;
    else
      insert into public.conversation_participants (conversation_id, profile_id)
      values (v_conv, me) on conflict do nothing;
    end if;

  else  -- GROUP
    select id into v_conv from public.conversations where group_id = p_group_id;
    if v_conv is null then
      insert into public.conversations (kind, group_id)
      values ('GROUP', p_group_id) returning id into v_conv;
      insert into public.conversation_participants (conversation_id, profile_id)
      select v_conv, gm.profile_id
      from public.group_members gm where gm.group_id = p_group_id
      on conflict do nothing;
    else
      insert into public.conversation_participants (conversation_id, profile_id)
      values (v_conv, me) on conflict do nothing;
    end if;
  end if;

  return v_conv;
end;
$$;

-- Daxili: qapı yoxlaması + söhbətin açılışı (chat_open/recontact üçün).
create or replace function public.chat_open_internal(
  p_kind text, p_event_id text, p_group_id text, p_recipient_id uuid)
returns jsonb
language plpgsql security definer set search_path to public, extensions as $$
declare
  me uuid := auth.uid();
  v_conv uuid;
  v_title text;
  v_kind text := case when p_kind in ('DM', 'PERSONAL') then 'DM'
                      when p_kind = 'EVENT' then 'EVENT'
                      else 'GROUP' end;
begin
  if me is null then raise exception 'NOT_AUTHENTICATED'; end if;

  -- ikitərəfli blok + məhdudiyyət yoxlaması (bütün növlər üçün)
  if exists (select 1 from public.profiles where id = me and restricted_until > now()) then
    return jsonb_build_object('ok', false, 'conversation_id', null, 'title', '', 'error', 'RESTRICTED');
  end if;

  if v_kind = 'DM' then
    if p_recipient_id is null then
      return jsonb_build_object('ok', false, 'conversation_id', null, 'title', '', 'error', 'BAD_INPUT');
    end if;
    if exists (select 1 from public.blocks
               where (blocker_id = me and blocked_id = p_recipient_id)
                  or (blocker_id = p_recipient_id and blocked_id = me)) then
      return jsonb_build_object('ok', false, 'conversation_id', null, 'title', '', 'error', 'BLOCKED');
    end if;
    -- DB-004 qapısı: DM yalnız MATCH və ya ORTAQ TƏDBİR iştirakı ilə
    -- (mövcud söhbət açıqdır — davam etmək azaddır).
    if not exists (select 1 from public.conversations c
                   join public.conversation_participants cp on cp.conversation_id = c.id
                   where c.kind = 'DM' and cp.profile_id in (me, p_recipient_id)
                   group by c.id, c.dm_key
                   having count(distinct cp.profile_id) = 2
                      and bool_or(cp.profile_id = me) and bool_or(cp.profile_id = p_recipient_id))
       and not exists (select 1 from public.matches
                       where (a_id = me and b_id = p_recipient_id)
                          or (a_id = p_recipient_id and b_id = me))
       and not exists (
             select 1 from public.event_participants mine
             join public.event_participants theirs
               on theirs.event_id = mine.event_id
             where mine.profile_id = me and theirs.profile_id = p_recipient_id) then
      return jsonb_build_object('ok', false, 'conversation_id', null, 'title', '', 'error', 'NO_MATCH');
    end if;
    select coalesce(nullif(p.username, ''),
                    trim(coalesce(p.first_name, '') || ' ' || coalesce(p.last_name, '')))
      into v_title
      from public.profiles p where p.id = p_recipient_id;
    v_conv := public.chat_ensure_conversation('DM', null, null, p_recipient_id);

  elsif v_kind = 'EVENT' then
    if not exists (select 1 from public.events e
                   where e.id = p_event_id
                     and (e.host_profile_id = me
                          or exists (select 1 from public.event_participants ep
                                     where ep.event_id = p_event_id and ep.profile_id = me))) then
      return jsonb_build_object('ok', false, 'conversation_id', null, 'title', '', 'error', 'NOT_PARTICIPANT');
    end if;
    select title into v_title from public.events where id = p_event_id;
    v_conv := public.chat_ensure_conversation('EVENT', p_event_id, null, null);

  else
    if not exists (select 1 from public.group_members gm
                   where gm.group_id = p_group_id and gm.profile_id = me) then
      return jsonb_build_object('ok', false, 'conversation_id', null, 'title', '', 'error', 'NOT_MEMBER');
    end if;
    select name into v_title from public.groups where id = p_group_id;
    v_conv := public.chat_ensure_conversation('GROUP', null, p_group_id, null);
  end if;

  return jsonb_build_object('ok', true, 'conversation_id', v_conv,
                            'title', coalesce(v_title, 'Söhbət'), 'error', '');
end;
$$;

create or replace function public.chat_open(
  p_kind text, p_event_id text, p_group_id text, p_recipient_id uuid)
returns jsonb
language plpgsql security definer set search_path to public, extensions as $$
begin
  return public.chat_open_internal(p_kind, p_event_id, p_group_id, p_recipient_id);
end;
$$;

-- ──────────────────────── Göndərmə ────────────────────────

create or replace function public.chat_send(
  p_kind text, p_body text, p_event_id text, p_recipient_id uuid, p_group_id text)
returns table (ok boolean, error text, message_id bigint, conversation_id uuid)
language plpgsql security definer set search_path to public, extensions as $$
declare
  me uuid := auth.uid();
  v_open jsonb;
  v_conv uuid;
  v_body text := btrim(coalesce(p_body, ''));
  v_hits int;
  v_msg_id bigint;
begin
  if me is null then raise exception 'NOT_AUTHENTICATED'; end if;
  if char_length(v_body) not between 1 and 2000 then
    return query select false, 'BAD_LENGTH'::text, null::bigint, null::uuid;
    return;
  end if;

  -- qapılar
  v_open := public.chat_open_internal(p_kind, p_event_id, p_group_id, p_recipient_id);
  if not coalesce((v_open ->> 'ok')::boolean, false) then
    return query select false, coalesce(v_open ->> 'error', 'BLOCKED'), null::bigint, null::uuid;
    return;
  end if;
  v_conv := (v_open ->> 'conversation_id')::uuid;

  -- sürət həddi: saatda 60 mesaj (atomik bucket upsert)
  insert into public.rate_limit_buckets (bucket_key, window_start, window_end, hit_count)
  values ('msg:' || me, now(), now() + interval '1 hour', 1)
  on conflict (bucket_key) do update set
    hit_count = case when public.rate_limit_buckets.window_end < now()
                     then 1 else public.rate_limit_buckets.hit_count + 1 end,
    window_start = case when public.rate_limit_buckets.window_end < now()
                        then now() else public.rate_limit_buckets.window_start end,
    window_end = case when public.rate_limit_buckets.window_end < now()
                      then now() + interval '1 hour'
                      else public.rate_limit_buckets.window_end end,
    updated_at = now()
  returning hit_count into v_hits;

  if v_hits > 60 then
    return query select false, 'RATE_LIMIT'::text, null::bigint, null::uuid;
    return;
  end if;

  -- 60 s eyni-mətn spam qapısı
  if exists (select 1 from public.chat_messages
             where conversation_id = v_conv and sender_id = me
               and body = v_body and created_at > now() - interval '60 seconds') then
    return query select false, 'DUPLICATE'::text, null::bigint, null::uuid;
    return;
  end if;

  insert into public.chat_messages (conversation_id, sender_id, body)
  values (v_conv, me, v_body)
  returning id into v_msg_id;

  update public.conversations set last_message_at = now() where id = v_conv;

  -- DM-də tərəfa bildiriş (MESSAGE)
  if (select kind from public.conversations where id = v_conv) = 'DM' then
    perform public.push_notification(p_recipient_id, 'MESSAGE', 'Yeni mesaj',
      left(v_body, 80));
  end if;

  return query select true, ''::text, v_msg_id, v_conv;
end;
$$;

-- v1 KOMPATİBİLLİK wrapper-i: köhnə APK axını (kind EVENT/PERSONAL/GROUP;
-- PERSONAL daha yumşaq qapı ilə — blok olunmamış hər kəsə yazıla bilər).
create or replace function public.send_message(
  p_kind text, p_body text, p_event_id text, p_recipient_id uuid, p_group_id text)
returns table (ok boolean, error text, message_id bigint)
language plpgsql security definer set search_path to public, extensions as $$
declare
  me uuid := auth.uid();
  v_conv uuid;
  v_body text := btrim(coalesce(p_body, ''));
  v_hits int;
  v_msg_id bigint;
begin
  if me is null then raise exception 'NOT_AUTHENTICATED'; end if;
  if char_length(v_body) not between 1 and 2000 then
    return query select false, 'BAD_LENGTH'::text, null::bigint;
    return;
  end if;
  if exists (select 1 from public.profiles where id = me and restricted_until > now()) then
    return query select false, 'RESTRICTED'::text, null::bigint;
    return;
  end if;

  if p_kind = 'PERSONAL' then
    if p_recipient_id is null then
      return query select false, 'BAD_INPUT'::text, null::bigint; return;
    end if;
    if exists (select 1 from public.blocks
               where (blocker_id = me and blocked_id = p_recipient_id)
                  or (blocker_id = p_recipient_id and blocked_id = me)) then
      return query select false, 'BLOCKED'::text, null::bigint; return;
    end if;
    v_conv := public.chat_ensure_conversation('DM', null, null, p_recipient_id);
  elsif p_kind = 'EVENT' then
    if not exists (select 1 from public.events e
                   where e.id = p_event_id
                     and (e.host_profile_id = me
                          or exists (select 1 from public.event_participants ep
                                     where ep.event_id = p_event_id and ep.profile_id = me))) then
      return query select false, 'NOT_PARTICIPANT'::text, null::bigint; return;
    end if;
    v_conv := public.chat_ensure_conversation('EVENT', p_event_id, null, null);
  else
    if not exists (select 1 from public.group_members gm
                   where gm.group_id = p_group_id and gm.profile_id = me) then
      return query select false, 'NOT_MEMBER'::text, null::bigint; return;
    end if;
    v_conv := public.chat_ensure_conversation('GROUP', null, p_group_id, null);
  end if;

  -- v1 sürət həddi: saatda 20
  insert into public.rate_limit_buckets (bucket_key, window_start, window_end, hit_count)
  values ('msg:' || me, now(), now() + interval '1 hour', 1)
  on conflict (bucket_key) do update set
    hit_count = case when public.rate_limit_buckets.window_end < now()
                     then 1 else public.rate_limit_buckets.hit_count + 1 end,
    window_start = case when public.rate_limit_buckets.window_end < now()
                        then now() else public.rate_limit_buckets.window_start end,
    window_end = case when public.rate_limit_buckets.window_end < now()
                      then now() + interval '1 hour'
                      else public.rate_limit_buckets.window_end end,
    updated_at = now()
  returning hit_count into v_hits;

  if v_hits > 20 then
    return query select false, 'RATE_LIMIT'::text, null::bigint; return;
  end if;

  insert into public.chat_messages (conversation_id, sender_id, body)
  values (v_conv, me, v_body)
  returning id into v_msg_id;
  update public.conversations set last_message_at = now() where id = v_conv;

  return query select true, ''::text, v_msg_id;
end;
$$;

-- ─────────────────── Söhbət siyahısı / tarixçə ───────────────────

create or replace function public.chat_conversations() returns jsonb
language sql stable security definer set search_path to public, extensions as $$
  select coalesce(jsonb_agg(rows.row order by (rows.row ->> 'last_at') desc nulls last), '[]'::jsonb)
  from (
    select jsonb_build_object(
      'id', c.id,
      'kind', c.kind,
      'title', coalesce(nullif(c.title, ''),
                 case c.kind
                   when 'DM' then coalesce(nullif(other_p.username, ''),
                          trim(coalesce(other_p.first_name, '') || ' ' || coalesce(other_p.last_name, '')),
                          'Söhbət')
                   when 'EVENT' then coalesce(e.title, 'Tədbir söhbəti')
                   else coalesce(g.name, t.title,
                          coalesce(nullif(c.community_key, ''), 'Qrup söhbəti')) end),
      'avatar_url', case when c.kind = 'DM'
                         then public.first_photo_url(other_p.photo_urls) else null end,
      'other_id', case when c.kind = 'DM' then other_p.id end,
      'event_id', c.event_id,
      'group_id', c.group_id,
      'last_message', last_msg.body,
      'last_mine', last_msg.sender_id = auth.uid(),
      'last_at', last_msg.created_at,
      'unread', unread.cnt
    ) as row
    from public.conversations c
    join public.conversation_participants me_cp
      on me_cp.conversation_id = c.id and me_cp.profile_id = auth.uid()
    left join lateral (
      select other.profile_id
      from public.conversation_participants other
      where other.conversation_id = c.id and other.profile_id <> auth.uid()
      limit 1
    ) other on c.kind = 'DM'
    left join public.profiles other_p on other_p.id = other.profile_id
    left join public.events e on e.id = c.event_id
    left join public.groups g on g.id = c.group_id
    left join public.tours t on t.id = c.tour_id
    left join lateral (
      select m.body, m.sender_id, m.created_at
      from public.chat_messages m
      where m.conversation_id = c.id and m.deleted_at is null
      order by m.id desc limit 1
    ) last_msg on true
    left join lateral (
      select count(*)::int as cnt
      from public.chat_messages m
      where m.conversation_id = c.id
        and m.sender_id <> auth.uid()
        and m.id > me_cp.cleared_before
        and m.created_at > me_cp.last_read_at
    ) unread on true
    order by last_msg.created_at desc nulls last
    limit 200
  ) rows
$$;

create or replace function public.chat_history(
  p_conversation_id uuid, p_before bigint, p_limit int)
returns jsonb
language plpgsql stable security definer set search_path to public, extensions as $$
declare
  me uuid := auth.uid();
begin
  if me is null then raise exception 'NOT_AUTHENTICATED'; end if;
  if not exists (select 1 from public.conversation_participants
                 where conversation_id = p_conversation_id and profile_id = me) then
    return '[]'::jsonb;
  end if;
  return coalesce((
    select jsonb_agg(jsonb_build_object(
      'id', x.id,
      'sender_id', x.sender_id,
      'sender_name', coalesce(nullif(x.username, ''),
                              trim(coalesce(x.first_name, '') || ' ' || coalesce(x.last_name, '')),
                              'İstifadəçi'),
      'body', x.body,
      'mine', x.sender_id = me,
      'created_at', to_char(x.created_at, 'YYYY-MM-DD"T"HH24:MI:SS')
    ) order by x.id desc)
    from (
      select m.id, m.sender_id, m.body, m.created_at, p.username, p.first_name, p.last_name
      from public.chat_messages m
      join public.profiles p on p.id = m.sender_id
      where m.conversation_id = p_conversation_id
        and m.deleted_at is null
        and m.id > coalesce((select cleared_before from public.conversation_participants
                              where conversation_id = p_conversation_id and profile_id = me), 0)
        and (p_before is null or m.id < p_before)
      order by m.id desc
      limit least(greatest(coalesce(p_limit, 50), 1), 100)
    ) x
  ), '[]'::jsonb);
end;
$$;

create or replace function public.chat_mark_read(p_conversation_id uuid) returns boolean
language plpgsql security definer set search_path to public, extensions as $$
begin
  if auth.uid() is null then raise exception 'NOT_AUTHENTICATED'; end if;
  update public.conversation_participants
    set last_read_at = now()
    where conversation_id = p_conversation_id and profile_id = auth.uid();
  return true;
end;
$$;

create or replace function public.chat_clear_for_me(p_conversation_id uuid) returns boolean
language plpgsql security definer set search_path to public, extensions as $$
begin
  if auth.uid() is null then raise exception 'NOT_AUTHENTICATED'; end if;
  update public.conversation_participants cp
    set cleared_before = coalesce((
          select max(m.id) from public.chat_messages m
          where m.conversation_id = cp.conversation_id
        ), 0)
    where cp.conversation_id = p_conversation_id and cp.profile_id = auth.uid();
  return true;
end;
$$;

-- ────────────────── Şəhər söhbəti + bələdçi botu ──────────────────

create or replace function public.community_chat_join(p_city text) returns uuid
language plpgsql security definer set search_path to public, extensions as $$
declare
  me uuid := auth.uid();
  v_key text := 'city:' || lower(btrim(coalesce(p_city, '')));
  v_conv uuid;
begin
  if me is null then raise exception 'NOT_AUTHENTICATED'; end if;
  if v_key = 'city:' then raise exception 'BAD_INPUT'; end if;

  select id into v_conv from public.conversations where community_key = v_key;
  if v_conv is null then
    insert into public.conversations (kind, community_key, title)
    values ('GROUP', v_key, btrim(p_city) || ' şəhər söhbəti')
    returning id into v_conv;
    insert into public.chat_messages (conversation_id, sender_id, body, kind)
    values (v_conv, me, 'Şəhər söhbətinə xoş gəldin! Yaxınlığındakı insanlarla tanış ol.', 'SYSTEM');
  end if;

  insert into public.conversation_participants (conversation_id, profile_id)
  values (v_conv, me) on conflict do nothing;

  update public.conversations set last_message_at = now()
  where id = v_conv and last_message_at is null;
  return v_conv;
end;
$$;

create or replace function public.guide_bot_ensure() returns uuid
language plpgsql security definer set search_path to public, extensions as $$
declare
  me uuid := auth.uid();
  v_bot constant uuid := '00000000-1111-4000-8000-000000000001';
  v_conv uuid;
begin
  if me is null then raise exception 'NOT_AUTHENTICATED'; end if;

  select id into v_conv from public.conversations
  where dm_key = least(me, v_bot) || ':' || greatest(me, v_bot);
  if v_conv is null then
    insert into public.conversations (kind, dm_key)
    values ('DM', least(me, v_bot) || ':' || greatest(me, v_bot))
    returning id into v_conv;
    insert into public.conversation_participants (conversation_id, profile_id)
    values (v_conv, me), (v_conv, v_bot) on conflict do nothing;
    insert into public.chat_messages (conversation_id, sender_id, body, kind)
    values (v_conv, v_bot,
      'Salam! Mən Qoshul Bələdçiyəm. Maraqlarına uyğun tədbir tapmaqda kömək edirəm — mənə yaz!',
      'SYSTEM');
  end if;
  return v_conv;
end;
$$;
