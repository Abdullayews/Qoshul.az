-- ══════════════════════════════════════════════════════════════════════
-- 0058_chat_qr_uuid_casts.sql — EVENTS.ID UUID kastlarının tamamlanması (Loop 85)
--
-- 0056-da düzəldilməyən son 5 nöqtə (sistematik sweep: bütün public
-- funksiyaları `public.events` istinadları üzrə yoxlanıb):
--   1) chat_conversations: `left join events e on e.id = c.event_id`
--      (text event_id → uuid) → EVENT söhbəti olan HƏR istifadəçinin
--      ÇAT SIYAHISI 42883 ilə çökürdü;
--   2) chat_send: EVENT mesaj göndərmə qapısı (e.id = p_event_id);
--   3) qr_issue: ticket host yoxlaması (e.id = p_ref);
--   4) qr_verify: host + başlıq (id = r.ref, e.id = r.ref) ×2.
--
-- İDEMPOTENTDİR.
-- ══════════════════════════════════════════════════════════════════════

-- ── 1) chat_conversations: JOIN kastı ──
create or replace function public.chat_conversations()
returns jsonb
language plpgsql
stable security definer
set search_path to 'public', 'api', 'extensions'
as $function$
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
      left join public.events e on e.id = c.event_id::uuid
      left join public.groups g on g.id = c.group_id
      order by coalesce(c.last_message_at, c.created_at) desc
      limit 200
    ) t
  ), '[]'::jsonb);
end;
$function$;

-- ── 2) chat_send: EVENT qapısı kastı ──
create or replace function public.chat_send(p_kind text, p_body text, p_event_id text, p_recipient_id uuid, p_group_id text)
returns table(ok boolean, error text, message_id bigint, conversation_id uuid)
language plpgsql
security definer
set search_path to 'public', 'api', 'extensions'
as $function$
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
      select 1 from public.events e where e.id = p_event_id::uuid and e.host_profile_id = me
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

-- ── 3) qr_issue: ticket host yoxlaması kastı ──
create or replace function public.qr_issue(p_purpose text, p_ref text, p_ttl_s integer default 600)
returns jsonb
language plpgsql
security definer
set search_path to 'public', 'api', 'extensions'
as $function$
declare
  me uuid := auth.uid();
  v_ttl int := least(greatest(coalesce(p_ttl_s, 600), 60), 3600);
  v_secret text;
  v_id uuid;
  v_sig text;
  v_code text;
  v_num bigint;
  v_b bytea;
  v_exp timestamptz;
begin
  if me is null then
    return jsonb_build_object('ok', false, 'error', 'Giriş tələb olunur');
  end if;

  if p_purpose = 'ticket' then
    if not exists (
      select 1 from public.event_participants ep
      where ep.event_id = p_ref and ep.profile_id = me and ep.status = 'JOINED'
    ) and not exists (
      select 1 from public.events e where e.id = p_ref::uuid and e.host_profile_id = me
    ) then
      return jsonb_build_object('ok', false, 'error', 'Bu tədbirin iştirakçısı deyilsən');
    end if;
  elsif p_purpose = 'coupon' then
    if not exists (
      select 1 from public.user_coupons uc
      where uc.id = p_ref and uc.profile_id = me and uc.status = 'ACTIVE' and uc.expires_at > now()
    ) then
      return jsonb_build_object('ok', false, 'error', 'Aktiv kupon yoxdur');
    end if;
  else
    return jsonb_build_object('ok', false, 'error', 'Naməlum QR növü');
  end if;

  select secret into v_secret from public.qr_secrets where id = 1;
  if v_secret is null then
    return jsonb_build_object('ok', false, 'error', 'QR açarı konfiqurasiya edilməyib');
  end if;

  v_id := gen_random_uuid();
  v_exp := now() + make_interval(secs => v_ttl);
  v_sig := encode(extensions.hmac(
      convert_to(
        v_id::text || ':' || me::text || ':' || p_purpose || ':' || p_ref || ':' ||
          (extract(epoch from v_exp) * 1000)::bigint::text,
        'UTF8'),
      convert_to(v_secret, 'UTF8'),
      'sha256'),
    'hex');
  -- 6 rəqəmli nitq kodu — CSPRNG
  v_b := extensions.gen_random_bytes(4);
  v_num := ((get_byte(v_b, 0)::bigint << 24) | (get_byte(v_b, 1)::bigint << 16) |
            (get_byte(v_b, 2)::bigint << 8) | get_byte(v_b, 3)::bigint);
  v_code := lpad((abs(v_num) % 1000000)::text, 6, '0');
  begin
    insert into public.qr_tokens (id, profile_id, purpose, ref, code, expires_at, sig)
      values (v_id, me, p_purpose, p_ref, v_code, v_exp, v_sig);
  exception when unique_violation then
    -- nadir kod toqquşması — bir dəfə təkrar cəhd
    v_code := lpad((abs((v_num / 7) + 13) % 1000000)::text, 6, '0');
    insert into public.qr_tokens (id, profile_id, purpose, ref, code, expires_at, v_sig)
      values (v_id, me, p_purpose, p_ref, v_code, v_exp, v_sig);
  end;

  return jsonb_build_object(
    'ok', true,
    'token', v_id::text || '.' || v_sig,
    'code', v_code,
    'expires_at', v_exp,
    'purpose', p_purpose,
    'ref', p_ref);
end;
$function$;

-- ── 4) qr_verify: host + başlıq kastları ──
create or replace function public.qr_verify(p_token text, p_purpose text, p_ref text default null, p_consume boolean default true)
returns jsonb
language plpgsql
security definer
set search_path to 'public', 'api', 'extensions'
as $function$
declare
  me uuid := auth.uid();
  v_secret text;
  v_token text := coalesce(btrim(p_token), '');
  v_id text;
  v_sig text;
  v_dot int;
  r public.qr_tokens%rowtype;
  v_expect text;
  v_host uuid;
  v_title text;
  v_name text;
  v_participants int;
  v_venue text;
  v_label text;
begin
  if me is null then
    return jsonb_build_object('ok', false, 'error', 'Giriş tələb olunur');
  end if;
  select secret into v_secret from public.qr_secrets where id = 1;
  if v_secret is null then
    return jsonb_build_object('ok', false, 'error', 'QR açarı konfiqurasiya edilməyib');
  end if;

  if v_token ~ '^[0-9]{6}$' then
    select * into r from public.qr_tokens
      where code = v_token and purpose = p_purpose and used_at is null and expires_at > now()
      order by issued_at desc limit 1;
    if r.id is null then
      return jsonb_build_object('ok', false, 'error', 'Kod tapılmadı və ya vaxtı bitib');
    end if;
  elsif v_token ~ '^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\.[0-9a-f]+$' then
    v_dot := position('.' in v_token);
    v_id := substr(v_token, 1, v_dot - 1);
    v_sig := lower(substr(v_token, v_dot + 1));
    select * into r from public.qr_tokens where id = v_id::uuid;
    if r.id is null then
      return jsonb_build_object('ok', false, 'error', 'Kod tapılmadı');
    end if;
    if r.used_at is not null then
      return jsonb_build_object('ok', false, 'error', 'Bu kod artıq istifadə olunub');
    end if;
    v_expect := encode(extensions.hmac(
        convert_to(
          r.id::text || ':' || r.profile_id::text || ':' || r.purpose || ':' || r.ref || ':' ||
            (extract(epoch from r.expires_at) * 1000)::bigint::text,
          'UTF8'),
        convert_to(v_secret, 'UTF8'),
        'sha256'),
      'hex');
    if v_sig <> lower(v_expect) then
      return jsonb_build_object('ok', false, 'error', 'QR imzası yanlışdır');
    end if;
  else
    return jsonb_build_object('ok', false, 'error', 'QR formatı yanlışdır');
  end if;

  if r.expires_at <= now() then
    return jsonb_build_object('ok', false, 'error', 'Kodun vaxtı bitib');
  end if;
  if r.purpose <> p_purpose then
    return jsonb_build_object('ok', false, 'error', 'QR növü uyğun gəlmir');
  end if;
  if p_ref is not null and r.ref <> p_ref then
    return jsonb_build_object('ok', false, 'error', 'QR başqa kontekst üçündür');
  end if;

  -- skaner edənin səlahiyyəti
  if r.purpose = 'ticket' then
    select host_profile_id into v_host from public.events where id = r.ref::uuid;
    if (v_host is distinct from me) and not exists (
      select 1 from public.profiles p where p.id = me and p.role in ('MODERATOR', 'ADMIN')
    ) then
      return jsonb_build_object('ok', false, 'error', 'Yalnız tədbirin təşkilatçısı təsdiqləyə bilər');
    end if;
  else
    if not exists (
      select 1
        from public.user_coupons uc
        join public.coupons_offers o on o.id = uc.offer_id
        join public.venues v on v.id = o.venue_id
       where uc.id = r.ref and v.managed_by = me
    ) and not exists (
      select 1 from public.profiles p where p.id = me and p.role in ('MODERATOR', 'ADMIN')
    ) then
      return jsonb_build_object('ok', false, 'error', 'Yalnız məkanın partnyoru təsdiqləyə bilər');
    end if;
  end if;

  -- bir dəfəlik istehlak (atomik)
  if p_consume then
    update public.qr_tokens set used_at = now() where id = r.id and used_at is null;
    if not found then
      return jsonb_build_object('ok', false, 'error', 'Bu kod artıq istifadə olunub');
    end if;
  end if;

  select coalesce(nullif(trim(concat_ws(' ', p.first_name, p.last_name)), ''), 'İstifadəçi')
    into v_name from public.profiles p where p.id = r.profile_id;

  if r.purpose = 'ticket' then
    select coalesce(e.title, '') into v_title from public.events e where e.id = r.ref::uuid;
    update public.event_participants
       set checked_in_at = coalesce(checked_in_at, now()), checkin_xp_awarded = true
     where event_id = r.ref and profile_id = r.profile_id and status = 'JOINED';
    -- XP idempotent (award_xp ilə eyni açarlar — paritet)
    insert into public.xp_events (profile_id, key, amount, note)
      values (r.profile_id, 'checkin-' || r.ref, 40, 'Check-in (QR)')
      on conflict do nothing;
    if found then
      update public.profiles set xp = xp + 40 where id = r.profile_id;
    end if;
    select count(*) into v_participants
      from public.event_participants where event_id = r.ref and status = 'JOINED';
    if v_host is not null and v_participants >= 3 then
      insert into public.xp_events (profile_id, key, amount, note)
        values (v_host, 'hosting-' || r.ref, 60, 'Təşkilatçı (QR)')
        on conflict do nothing;
      if found then
        update public.profiles set xp = xp + 60 where id = v_host;
      end if;
    end if;
    insert into public.notifications (profile_id, notif_type, title, body)
      values (r.profile_id, 'QR_CHECKIN', 'Check-in təsdiqləndi',
              'Təşkilatçı QR kodunu oxudu — "' || coalesce(nullif(v_title, ''), 'tədbir') || '" tədbirindəsən.');
    return jsonb_build_object(
      'ok', true, 'action', 'checkin',
      'profile_name', v_name, 'event_title', coalesce(v_title, ''), 'ref', r.ref);
  else
    update public.user_coupons set status = 'USED', used_at = now()
      where id = r.ref and profile_id = r.profile_id and status = 'ACTIVE';
    if not found then
      return jsonb_build_object('ok', false, 'error', 'Kupon artıq istifadə olunub');
    end if;
    select coalesce(uc.venue_name, ''), coalesce(uc.label, '') into v_venue, v_label
      from public.user_coupons uc where uc.id = r.ref;
    insert into public.notifications (profile_id, notif_type, title, body)
      values (r.profile_id, 'COUPON_USED', 'Kupon istifadə olundu',
              '"' || coalesce(nullif(v_label, ''), 'Kupon') || '" kassada təsdiqləndi.');
    return jsonb_build_object(
      'ok', true, 'action', 'discount',
      'profile_name', v_name, 'coupon_label', v_label, 'venue_name', v_venue, 'ref', r.ref);
  end if;
end;
$function$;

-- ── ledger ──
insert into _qoshul_migrations (filename, applied_at)
select '0058_chat_qr_uuid_casts.sql', now()
where not exists (select 1 from _qoshul_migrations where filename = '0058_chat_qr_uuid_casts.sql');
