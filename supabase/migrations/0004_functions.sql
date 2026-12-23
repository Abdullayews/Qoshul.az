-- ══════════════════════════════════════════════════════════════════
-- Qoshul.az — RPC FUNKSİYALARI — public, DEFAULT YOX (2026-11-29, sıfırdan yenidənqurma)
-- Qaydalar: hər şey `public` sxemində; hər cədvəldə PK + RLS;
-- FK-lar auth.users (Supabase) + daxili cədvəllərə.
-- ══════════════════════════════════════════════════════════════════
-- PostgREST qaydası: default arqument = overload axtarışı ilk açarla.
-- Buna görə bütün p_* parametrləri NULL-abilendir, amma default-suz;
-- app HƏMİŞƏ bütün açarları göndərir (JsonNull daxil).

CREATE OR REPLACE FUNCTION public.fn_add_review(p_event_id text, p_rating integer, p_body text) RETURNS TABLE(ok boolean, error text, review_id text)
    LANGUAGE plpgsql SECURITY DEFINER
    SET search_path TO 'public', 'api', 'extensions'
    AS $$
declare me uuid := auth.uid(); r_id text;
begin
  if me is null then raise exception 'NOT_AUTHENTICATED'; end if;
  if p_rating not between 1 and 5 then raise exception 'INVALID_INPUT'; end if;
  if not exists (select 1 from public.events where id = p_event_id) then
    return query select false, 'OFFER_NOT_FOUND'::text, null; return; -- N3: naməlum eventId rədd
  end if;
  if not exists (select 1 from public.event_participants
                 where event_id = p_event_id and profile_id = me
                   and status = 'JOINED' and checked_in_at is not null) then
    return query select false, 'NOT_PARTICIPANT'::text, null; return;
  end if;
  r_id := public.ulid();
  insert into public.reviews (id, event_id, author_id, rating, body)
  values (r_id, p_event_id, me, p_rating, p_body);
  return query select true, 'OK'::text, r_id;   -- XP yalnız moderasiyadan sonra
end;
$$;
REVOKE ALL ON FUNCTION public.fn_add_review(text, integer, text) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.fn_add_review(text, integer, text) TO service_role;
GRANT EXECUTE ON FUNCTION public.fn_add_review(text, integer, text) TO authenticated;
CREATE OR REPLACE FUNCTION public.fn_add_venue_review(p_venue_id text, p_stars integer, p_body text) RETURNS TABLE(ok boolean, error text, review_id text)
    LANGUAGE plpgsql SECURITY DEFINER
    SET search_path TO 'public', 'api', 'extensions'
    AS $$
declare
  me uuid := auth.uid();
  v_id text;
begin
  if me is null then raise exception 'NOT_AUTHENTICATED'; end if;
  select id into v_id from public.venues where id = p_venue_id;
  if v_id is null then
    return query select false, 'VENUE_NOT_FOUND'::text, null::text; return;
  end if;
  if p_stars is null or p_stars not between 1 and 5 then
    return query select false, 'INVALID_STARS'::text, null::text; return;
  end if;
  if exists (select 1 from public.venue_reviews
             where venue_id = p_venue_id and author_id = me) then
    return query select false, 'ALREADY_REVIEWED'::text, null::text; return;
  end if;
  insert into public.venue_reviews (venue_id, author_id, stars, text, status)
  values (p_venue_id, me, p_stars, coalesce(p_body, ''), 'PENDING')
  returning id into v_id;
  return query select true, 'OK'::text, v_id;
end;
$$;
REVOKE ALL ON FUNCTION public.fn_add_venue_review(text, integer, text) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.fn_add_venue_review(text, integer, text) TO service_role;
GRANT EXECUTE ON FUNCTION public.fn_add_venue_review(text, integer, text) TO authenticated;
CREATE OR REPLACE FUNCTION public.fn_assistant_reply(p_query text) RETURNS text
    LANGUAGE plpgsql STABLE SECURITY DEFINER
    SET search_path TO 'public', 'api', 'extensions'
    AS $$
declare
  me uuid := auth.uid();
  my_city text;
  q text := lower(coalesce(p_query, ''));
  wants_proposal boolean;
  free_rows record;
  sport_rows record;
  rec_rows record;
  parts text;
  proposal jsonb;
  next_saturday date;
  d date;
begin
  if me is null then raise exception 'NOT_AUTHENTICATED'; end if;

  select city into my_city from public.profiles where id = me;

  wants_proposal := q ~* '(fikri|fikir|təklif|teklif|plan|şənbə|senbe|bazar|təşkil|teskil)';

  if wants_proposal then
    -- gələcək şənbə (bugündən sonra ilk şənbə; məhdud dövr qoruması)
    d := current_date;
    for i in 1..8 loop
      exit when extract(dow from d) = 6 and d > current_date;
      d := d + 1;
    end loop;
    if not (extract(dow from d) = 6 and d > current_date) then
      d := current_date + 7;  -- məntiq xətası halında təhlükəsiz fallback
    end if;
    next_saturday := d;
    proposal := jsonb_build_object(
      'title', 'Şənbə səhəri Qala yürüşü',
      'category', 'Yürüş',
      'date', to_char(next_saturday, 'YYYY-MM-DD'),
      'time', '09:00',
      'capacity', 10,
      'location', 'Qala qalası, Bakı',
      'description', 'Qala qalası ətrafında 5 km asan yürüş + qala divarlarında fotopauza. Sonrasında yaxınlıqdakı kafedə çay.',
      'partner', ''
    );
    return 'Şənbə üçün hazırladığım plan: səhər yürüş, sonra birlikdə çay. ' ||
           'Təklifimi bir düymə ilə tədbirə çevirə bilərsən.' || chr(10) ||
           '[TƏDBİR]' || proposal::text;
  end if;

  if q ~* '(pulsuz|ödənişsiz|odenisiz)' then
    parts := '';
    for free_rows in
      select title, date_label, event_time, location
      from (
        select e.title,
               to_char(e.event_date, 'DD.MM.YYYY') as date_label,
               e.event_time, e.location
        from public.events e
        where e.price_azn is null
          and e.epoch_day >= (extract(epoch from current_date)/86400)::bigint
          and (my_city is null or my_city = '' or e.city = my_city)
        order by e.epoch_day asc
        limit 3
      ) t
    loop
      parts := parts || '• ' || free_rows.title || ' — ' || free_rows.date_label ||
               ', ' || free_rows.event_time || ' (' || free_rows.location || ')' || chr(10);
    end loop;
    if parts = '' then
      return 'Bu şəhərdə pulsuz tədbir yoxdur — sənin üçün birini təşkil edim! ' ||
             'Məsələn, parkda səhər qaçışı və ya bulvarda yürüş planlaya bilərəm. ' ||
             '"Fikir al" yaz, hazırlayım.';
    end if;
    return 'Pulsuz tədbirlər bunlardır:' || chr(10) || chr(10) ||
           rtrim(parts, chr(10)) || chr(10) || chr(10) ||
           'Hansını seçsən, dərhal qoşulmağını təşkil edirəm.';
  end if;

  if q ~* '(idman|spor)' then
    parts := '';
    for sport_rows in
      select title, date_label, event_time, participants, capacity
      from (
        select e.title,
               to_char(e.event_date, 'DD.MM.YYYY') as date_label,
               e.event_time, e.capacity,
               (select count(*)::int from public.event_participants ep
                 where ep.event_id = e.id and ep.status = 'JOINED') as participants
        from public.events e
        join public.categories c on c.title = e.category
        where c.group_title in ('İdman', 'Təbiət')
          and e.epoch_day >= (extract(epoch from current_date)/86400)::bigint
        order by e.epoch_day asc
        limit 3
      ) t
    loop
      parts := parts || '• ' || sport_rows.title || ' — ' || sport_rows.date_label ||
               ' ' || sport_rows.event_time || ', ' || sport_rows.participants ||
               '/' || sport_rows.capacity || ' nəfər' || chr(10);
    end loop;
    if parts = '' then
      return 'Aktiv idman tədbiri tapmadım — sənin üçün idman görüşü quraşdırım! ' ||
             'Padel, qaçış və ya velosiped — hansı maraqlıdır? Dey, dəvətnaməni hazırlayım.';
    end if;
    return 'Aktiv idman tədbirləri:' || chr(10) || chr(10) || rtrim(parts, chr(10));
  end if;

  -- default: şəhər tövsiyələri (max 2)
  parts := '';
  for rec_rows in
    select title, category, date_label, event_time
    from (
      select e.title, e.category,
             to_char(e.event_date, 'DD.MM.YYYY') as date_label,
             e.event_time
      from public.events e
      where e.epoch_day >= (extract(epoch from current_date)/86400)::bigint
        and (my_city is null or my_city = '' or e.city = my_city)
      order by e.epoch_day asc
      limit 2
    ) t
  loop
    parts := parts || '• ' || rec_rows.title || ' (' || rec_rows.category || ') — ' ||
             rec_rows.date_label || ' ' || rec_rows.event_time || chr(10);
  end loop;
  if parts = '' then
    return 'Bu şəhərdə hələ tədbir yoxdur — birlikdə ilkini təşkil edək! ' ||
           'Maraqlarını yaz (məs. "futbol, qəhvə"), mən də tədbiri qurub dəvətnamə göndərim.';
  end if;
  return 'Sənin üçün tövsiyələrim:' || chr(10) || chr(10) ||
         rtrim(parts, chr(10)) || chr(10) || chr(10) ||
         'Hər hansı birini seçsən, qoşulmanı dərhal edərəm. "Sənin üçün" bölməsindəki AI seçimlərinə də bax.';
end;
$$;
REVOKE ALL ON FUNCTION public.fn_assistant_reply(text) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.fn_assistant_reply(text) TO service_role;
GRANT EXECUTE ON FUNCTION public.fn_assistant_reply(text) TO authenticated;
CREATE OR REPLACE FUNCTION public.fn_award_xp(p_profile_id uuid, p_key text, p_amount integer, p_note text) RETURNS boolean
    LANGUAGE plpgsql SECURITY DEFINER
    SET search_path TO 'public', 'api', 'extensions'
    AS $$
declare
    me uuid := auth.uid();
begin
    if me is null then
        raise exception 'NOT_AUTHENTICATED';
    end if;
    -- C1: self-award yalnız ÖZ profilinə; service_role (jwt claim) isə sərbəst
    if p_profile_id <> me and coalesce(
        current_setting('request.jwt.claims', true)::jsonb ->> 'role', '') <> 'service_role'
    then
        raise exception 'FORBIDDEN: yalnız öz profilinə XP yaza bilərsən';
    end if;

    insert into xp_events (profile_id, key, amount, note)
    values (p_profile_id, p_key, p_amount, coalesce(p_note, p_key));
    update public.profiles set xp = xp + p_amount where id = p_profile_id;
    return true;
exception when unique_violation then
    return false;   -- idempotensiya: eyni açar ikinci dəfə sayılmır
end;
$$;
REVOKE ALL ON FUNCTION public.fn_award_xp(uuid, text, integer, text) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.fn_award_xp(uuid, text, integer, text) TO service_role;
CREATE OR REPLACE FUNCTION public.fn_block_user(p_target_id uuid) RETURNS boolean
    LANGUAGE plpgsql SECURITY DEFINER
    SET search_path TO 'public', 'api', 'extensions'
    AS $$
declare me uuid := auth.uid();
begin
  if me is null then raise exception 'NOT_AUTHENTICATED'; end if;
  insert into public.blocks (blocker_id, blocked_id) values (me, p_target_id)
    on conflict do nothing;
  return true;
end;
$$;
REVOKE ALL ON FUNCTION public.fn_block_user(uuid) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.fn_block_user(uuid) TO service_role;
GRANT EXECUTE ON FUNCTION public.fn_block_user(uuid) TO authenticated;
CREATE OR REPLACE FUNCTION public.fn_cancel_reservation(p_id text) RETURNS boolean
    LANGUAGE plpgsql SECURITY DEFINER
    SET search_path TO 'public', 'api', 'extensions'
    AS $$
declare me uuid := auth.uid(); r record;
begin
  if me is null then raise exception 'NOT_AUTHENTICATED'; end if;
  select * into r from public.reservations where id = p_id and profile_id = me;
  if r.id is null then return false; end if;
  if r.status not in ('PENDING','CONFIRMED') then return false; end if;
  update public.reservations set status = 'CANCELLED' where id = p_id;
  insert into public.notifications (profile_id, notif_type, title, body)
  values (me, 'RESV_UPDATE', 'Rezerv ləğv edildi', 'Rezerv ləğv olundu.');
  return true;
end;
$$;
REVOKE ALL ON FUNCTION public.fn_cancel_reservation(text) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.fn_cancel_reservation(text) TO service_role;
GRANT EXECUTE ON FUNCTION public.fn_cancel_reservation(text) TO authenticated;
CREATE OR REPLACE FUNCTION public.fn_check_in_event(p_event_id text, p_lat double precision, p_lng double precision) RETURNS TABLE(ok boolean, error text, distance_m numeric, hosting_awarded boolean, invite_awarded boolean)
    LANGUAGE plpgsql SECURITY DEFINER
    SET search_path TO 'public', 'api', 'extensions'
    AS $$
declare
  me uuid := auth.uid();
  e record; my_geo geography; dist numeric := null;
  participants int; hosting_v boolean := false; invite_v boolean := false;
  inv record;
begin
  if me is null then raise exception 'NOT_AUTHENTICATED'; end if;
  select * into e from public.events where id = p_event_id;
  if e.id is null then
    return query select false, 'OFFER_NOT_FOUND'::text, null::numeric, false, false; return;
  end if;
  if not exists (select 1 from public.event_participants
                 where event_id = p_event_id and profile_id = me
                   and status = 'JOINED' and checked_in_at is null) then
    return query select false, 'ALREADY_JOINED'::text, null::numeric, false, false; return;
  end if;
  if e.location_geo is null then
    return query select false, 'NO_LOCATION'::text, null::numeric, false, false; return;
  end if;
  select last_location into my_geo from public.profiles where id = me;
  if my_geo is null and (p_lat is null or p_lng is null) then
    return query select false, 'NO_LOCATION'::text, null::numeric, false, false; return;
  end if;
  my_geo := coalesce(my_geo, st_setsrid(st_makepoint(p_lng, p_lat), 4326)::geography);

  -- B1: 200 m yaxınlıq (CHECK_IN_MAX_DISTANCE_M — artıq ölü sabit deyil)
  dist := st_distance(my_geo, e.location_geo);
  if not st_dwithin(my_geo, e.location_geo, 200) then
    return query select false, 'TOO_FAR'::text, dist, false, false; return;
  end if;

  update public.event_participants
    set checked_in_at = now(), checkin_xp_awarded = true
    where event_id = p_event_id and profile_id = me;
  perform public.fn_award_xp(me, 'checkin-' || p_event_id, 40, 'Check-in');

  -- ROL F: öz tədbirimdə ≥3 iştirakçı → hosting XP
  select count(*) into participants from public.event_participants
    where event_id = p_event_id and status = 'JOINED';
  if e.host_profile_id = me and participants >= 3 then
    hosting_v := public.fn_award_xp(me, 'hosting-' || p_event_id, 60, 'Təşkilatçı');
  end if;

  -- B3 düzəlişi: dəvət XP-i İLK CHECK-IN-dən sonra (köhnə: düyməyə basanda)
  select * into inv from public.invites
    where invitee_id = me and first_checkin_at is null limit 1;
  if inv.code is not null then
    update public.invites set first_checkin_at = now()
      where code = inv.code and first_checkin_at is null;
    invite_v := public.fn_award_xp(
      inv.inviter_id, 'invite-' || inv.code, 100, 'Dəvətli ilk check-in etdi');
    if invite_v then
      update public.invites set xp_awarded = true where code = inv.code;
      insert into public.notifications (profile_id, notif_type, title, body)
      values (inv.inviter_id, 'LEVEL_UP', '+100 XP qazandın',
              'Dəvətli qeydiyyatı bitirib ilk tədbirə gəldi.');
    end if;
  end if;

  return query select true, 'OK'::text, dist, hosting_v, invite_v;
end;
$$;
REVOKE ALL ON FUNCTION public.fn_check_in_event(text, double precision, double precision) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.fn_check_in_event(text, double precision, double precision) TO service_role;
GRANT EXECUTE ON FUNCTION public.fn_check_in_event(text, double precision, double precision) TO authenticated;
CREATE OR REPLACE FUNCTION public.fn_claim_share(p_share_token text) RETURNS TABLE(ok boolean, error text, joined_event_id text)
    LANGUAGE plpgsql SECURITY DEFINER
    SET search_path TO 'public', 'api', 'extensions'
    AS $$
declare
  me uuid := auth.uid(); r record;
begin
  if me is null then raise exception 'NOT_AUTHENTICATED'; end if;
  select * into r from public.reservations where share_token = p_share_token;
  if r.id is null then
    return query select false, 'OFFER_NOT_FOUND'::text, null; return;
  end if;
  if r.status not in ('PENDING','CONFIRMED') then
    return query select false, 'INVALID_INPUT'::text, null; return;
  end if;
  insert into public.share_claims (reservation_id, claimed_by)
  values (r.id, me) on conflict do nothing;
  if r.event_id is not null then
    insert into public.event_participants (event_id, profile_id, status)
    values (r.event_id, me, 'JOINED') on conflict do nothing;
  end if;
  insert into public.notifications (profile_id, notif_type, title, body)
  values (r.profile_id, 'RESV_UPDATE', 'Qrupla rezerv',
          'Dostun rezervinə qoşuldu — QR kodu birlikdə istifadə edin.');
  return query select true, 'OK'::text, r.event_id;
end;
$$;
REVOKE ALL ON FUNCTION public.fn_claim_share(text) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.fn_claim_share(text) TO service_role;
GRANT EXECUTE ON FUNCTION public.fn_claim_share(text) TO authenticated;
CREATE OR REPLACE FUNCTION public.fn_confirm_reservation(p_qr_code text) RETURNS TABLE(ok boolean, error text, new_status text)
    LANGUAGE plpgsql SECURITY DEFINER
    SET search_path TO 'public', 'api', 'extensions'
    AS $$
declare
  me uuid := auth.uid(); r record;
begin
  if me is null then raise exception 'NOT_AUTHENTICATED'; end if;
  select * into r from public.reservations where qr_code = p_qr_code;
  if r.id is null then
    return query select false, 'OFFER_NOT_FOUND'::text, null; return;
  end if;
  if not exists (select 1 from public.venues v
                 where v.id = r.venue_id and (v.managed_by = me or public.is_staff())) then
    raise exception 'FORBIDDEN';
  end if;
  if r.status <> 'PENDING' then
    return query select false, 'INVALID_INPUT'::text, r.status; return;
  end if;
  update public.reservations set status = 'CONFIRMED' where id = r.id;
  insert into public.notifications (profile_id, notif_type, title, body)
  values (r.profile_id, 'RESV_UPDATE', 'Rezerv təsdiqləndi',
          'Partnyor rezervini təsdiqlədi.');
  return query select true, 'OK'::text, 'CONFIRMED'::text;
end;
$$;
REVOKE ALL ON FUNCTION public.fn_confirm_reservation(text) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.fn_confirm_reservation(text) TO service_role;
GRANT EXECUTE ON FUNCTION public.fn_confirm_reservation(text) TO authenticated;
CREATE OR REPLACE FUNCTION public.fn_consume_xp_card_nonce(p_nonce text) RETURNS boolean
    LANGUAGE plpgsql SECURITY DEFINER
    SET search_path TO 'public', 'api', 'extensions'
    AS $$
declare me uuid := auth.uid(); consumed boolean;
begin
  if me is null then raise exception 'NOT_AUTHENTICATED'; end if;
  update public.xp_card_nonces
    set used_at = now()
    where nonce = p_nonce and profile_id = me and used_at is null
      and now() < expires_at
    returning true into consumed;
  return coalesce(consumed, false);   -- təkistifadə (L.4)
end;
$$;
REVOKE ALL ON FUNCTION public.fn_consume_xp_card_nonce(text) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.fn_consume_xp_card_nonce(text) TO service_role;
GRANT EXECUTE ON FUNCTION public.fn_consume_xp_card_nonce(text) TO authenticated;
CREATE OR REPLACE FUNCTION public.fn_create_event(p_title text, p_category text, p_city text, p_location text, p_event_date date, p_event_time text, p_capacity integer, p_description text, p_price_azn integer, p_age_limit text, p_language text, p_level text, p_format text, p_approval boolean, p_recurring text, p_tags jsonb, p_lat double precision, p_lng double precision, p_venue_id text, p_image text) RETURNS text
    LANGUAGE plpgsql SECURITY DEFINER
    SET search_path TO 'public', 'api', 'extensions'
    AS $$
declare
    me uuid := auth.uid();
    new_id text;
begin
    if me is null then raise exception 'NOT_AUTHENTICATED'; end if;
    if p_capacity < 2 or p_capacity > 100 then
        raise exception 'INVALID_INPUT: capacity 2-100';
    end if;
    new_id := 'evt' || substr(replace(gen_random_uuid()::text, '-', ''), 1, 10);
    insert into events (
        id, title, category, city, location, location_geo,
        epoch_day, event_time, event_date, capacity, description,
        price_azn, age_limit, language, level, format, approval, recurring,
        image, host_profile_id, venue_id
    ) values (
        new_id, p_title, p_category, p_city, p_location,
        case when p_lat is not null and p_lng is not null
            then st_setsrid(st_makepoint(p_lng, p_lat), 4326)::geography end,
        (extract(epoch from p_event_date) / 86400)::integer,
        p_event_time, p_event_date, p_capacity, p_description,
        p_price_azn, coalesce(p_age_limit, 'Hamı üçün'), coalesce(p_language, 'Azərbaycan dili'),
        coalesce(p_level, 'Hamı üçün'), p_format, p_approval, p_recurring,
        p_image, me, p_venue_id
    );
    return new_id;
end;
$$;
REVOKE ALL ON FUNCTION public.fn_create_event(text, text, text, text, date, text, integer, text, integer, text, text, text, text, boolean, text, jsonb, double precision, double precision, text, text) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.fn_create_event(text, text, text, text, date, text, integer, text, integer, text, text, text, text, boolean, text, jsonb, double precision, double precision, text, text) TO service_role;
GRANT EXECUTE ON FUNCTION public.fn_create_event(text, text, text, text, date, text, integer, text, integer, text, text, text, text, boolean, text, jsonb, double precision, double precision, text, text) TO authenticated;
CREATE OR REPLACE FUNCTION public.fn_create_group(p_username text, p_name text, p_bio text, p_city text) RETURNS TABLE(ok boolean, error text, group_id text)
    LANGUAGE plpgsql SECURITY DEFINER
    SET search_path TO 'public', 'api', 'extensions'
    AS $_$
declare
  v_uid uuid := auth.uid();
  v_username text;
  v_id text;
begin
  if v_uid is null then return; end if;
  v_username := lower(btrim(coalesce(p_username, '')));
  if v_username !~ '^[a-z0-9][a-z0-9_]{2,29}$' then
    return query select false,
      'Qrup adı 3-30 simvol, yalnız kiçik hərf/rəqəm/_ olmalıdır'::text, null::text;
    return;
  end if;
  if exists (select 1 from public.groups where username = v_username) then
    return query select false, 'Bu qrup adı artıq məşğuldur'::text, null::text;
    return;
  end if;
  if not exists (select 1 from public.profiles where id = v_uid and onboarded) then
    return query select false, 'Əvvəlcə profilini tamamla'::text, null::text;
    return;
  end if;
  insert into public.groups (username, name, bio, city, created_by, member_count)
    values (v_username, btrim(p_name), coalesce(p_bio, ''), coalesce(p_city, ''), v_uid, 1)
    returning id into v_id;
  insert into public.group_members (group_id, profile_id, role)
    values (v_id, v_uid, 'owner');
  return query select true, ''::text, v_id;
end $_$;
REVOKE ALL ON FUNCTION public.fn_create_group(text, text, text, text) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.fn_create_group(text, text, text, text) TO service_role;
GRANT EXECUTE ON FUNCTION public.fn_create_group(text, text, text, text) TO authenticated;
CREATE OR REPLACE FUNCTION public.fn_create_invite() RETURNS text
    LANGUAGE plpgsql SECURITY DEFINER
    SET search_path TO 'public', 'api', 'extensions'
    AS $$
declare me uuid := auth.uid(); code_v text;
begin
  if me is null then raise exception 'NOT_AUTHENTICATED'; end if;
  code_v := 'QSH-INV-' || substr(public.ulid(), 1, 12);
  insert into public.invites (code, inviter_id) values (code_v, me);
  return code_v;   -- XP YOX — birinci check-in-dən sonra (B3 düzəlişi)
end;
$$;
REVOKE ALL ON FUNCTION public.fn_create_invite() FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.fn_create_invite() TO service_role;
GRANT EXECUTE ON FUNCTION public.fn_create_invite() TO authenticated;
CREATE OR REPLACE FUNCTION public.fn_create_reservation(p_venue_id text, p_resv_date date, p_resv_time text, p_party integer, p_note text, p_coupon_id text, p_coupon_code text, p_event_id text) RETURNS TABLE(ok boolean, error text, id text, qr_code text, share_token text)
    LANGUAGE plpgsql SECURITY DEFINER
    SET search_path TO 'public', 'api', 'extensions'
    AS $$
declare
  me uuid := auth.uid();
  v record; c record; r_id text; qr text; tok text; status_v text;
begin
  if me is null then raise exception 'NOT_AUTHENTICATED'; end if;
  if p_party <= 0 then raise exception 'INVALID_INPUT'; end if;
  if exists (select 1 from public.profiles
             where id = me and restricted_until is not null and restricted_until > now()) then
    return query select false, 'RESTRICTED'::text, null, null, null; return;
  end if;
  select * into v from public.venues where id = p_venue_id;
  if v.id is null then
    return query select false, 'OFFER_NOT_FOUND'::text, null, null, null; return;
  end if;
  if p_coupon_id is null and p_coupon_code is not null then
    -- F6 körpüsü: kod ilə axtarış (M1 klienti kod göndərir)
    select * into c from public.user_coupons
      where code = p_coupon_code and profile_id = me and venue_id = p_venue_id;
  elsif p_coupon_id is not null then
    select * into c from public.user_coupons
      where id = p_coupon_id and profile_id = me and venue_id = p_venue_id;
  end if;
  if (p_coupon_id is not null or p_coupon_code is not null)
     and (c.id is null or c.status <> 'ACTIVE' or now() > c.expires_at) then
    return query select false, 'INVALID_INPUT'::text, null, null, null; return;
  end if;
  status_v := case when v.auto_accept then 'CONFIRMED' else 'PENDING' end;
  r_id := public.ulid();
  qr := 'QSH-r-' || substr(public.ulid(), 1, 12);      -- N1: server-generated
  tok := 'shr-' || substr(public.ulid(), 1, 12);       -- N8: paylaşma tokeni
  insert into public.reservations (
    id, profile_id, venue_id, event_id, resv_date, resv_time, party, note,
    coupon_id, status, qr_code, share_token)
  values (r_id, me, p_venue_id, p_event_id, p_resv_date, p_resv_time, p_party,
          p_note, c.id, status_v, qr, tok);
  if c.id is not null then
    update public.user_coupons set status = 'USED', used_at = now() where id = c.id;
  end if;
  insert into public.notifications (profile_id, notif_type, title, body)
  values (me, 'RESV_UPDATE',
          case when v.auto_accept then 'Rezerv təsdiqləndi' else 'Rezerv gözləyir' end,
          v.name || ' · ' || p_resv_date || ' ' || p_resv_time || ' · ' || p_party ||
          ' nəfər' || case when v.auto_accept then '' else ' — partnyor təsdiqini gözləyir' end);
  return query select true, 'OK'::text, r_id, qr, tok;
end;
$$;
REVOKE ALL ON FUNCTION public.fn_create_reservation(text, date, text, integer, text, text, text, text) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.fn_create_reservation(text, date, text, integer, text, text, text, text) TO service_role;
GRANT EXECUTE ON FUNCTION public.fn_create_reservation(text, date, text, integer, text, text, text, text) TO authenticated;
CREATE OR REPLACE FUNCTION public.fn_daily_login() RETURNS TABLE(ok boolean, streak integer, awarded_login_xp boolean, awarded_bonus_xp boolean)
    LANGUAGE plpgsql SECURITY DEFINER
    SET search_path TO 'public', 'api', 'extensions'
    AS $$
declare
  me uuid := auth.uid();
  today_day bigint;
  last_day bigint;
  missed int;
  streak_v int;
  login_key text;
  bonus_key text;
  a_login boolean;
  a_bonus boolean := false;
begin
  if me is null then raise exception 'NOT_AUTHENTICATED'; end if;
  today_day := (extract(epoch from current_date) / 86400)::bigint;
  select last_login_day, login_streak into last_day, streak_v
    from public.profiles where id = me for update;
  if last_day is not null and today_day <= last_day then
    -- bu gün artıq sayılıb / saat geri — idempotent
    return; -- boş nəticə: çağıran "ok=false" kəşf edir
  end if;
  missed := case when last_day is null then 0 else (today_day - last_day - 1)::int end;
  streak_v := case
    when missed <= 0 then streak_v + 1                      -- ardıcıl gün
    when missed <= 2 then streak_v                          -- DONDURULMA (1-2 gün)
    else 1 end;                                             -- 3+ gün → SIFIR
  login_key := 'login-' || to_char(current_date, 'YYYY-MM-DD');
  a_login := public.fn_award_xp(me, login_key, 5, 'Günlük giriş');
  if a_login and streak_v = 7 then
    bonus_key := 'streak-7-' || to_char(current_date, 'YYYY-MM-DD');
    a_bonus := public.fn_award_xp(me, bonus_key, 30, '7 günlük seriya bonusu');
    streak_v := 1;                                          -- dövrə yenidən başlayır
  end if;
  update public.profiles
    set login_streak = streak_v, last_login_day = today_day
    where id = me;
  return query select true, streak_v, a_login, a_bonus;
end;
$$;
REVOKE ALL ON FUNCTION public.fn_daily_login() FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.fn_daily_login() TO service_role;
GRANT EXECUTE ON FUNCTION public.fn_daily_login() TO authenticated;
CREATE OR REPLACE FUNCTION public.fn_expire_coupons() RETURNS integer
    LANGUAGE sql SECURITY DEFINER
    SET search_path TO 'public', 'api', 'extensions'
    AS $$
  with updated as (
    update public.user_coupons
      set status = 'EXPIRED'
      where status = 'ACTIVE' and now() > expires_at
      returning 1)
  select count(*) from updated;
$$;
REVOKE ALL ON FUNCTION public.fn_expire_coupons() FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.fn_expire_coupons() TO service_role;
CREATE OR REPLACE FUNCTION public.fn_finish_activity(p_event_id text, p_tagged_ids uuid[]) RETURNS TABLE(ok boolean, organizer_xp integer, tagged_xp integer)
    LANGUAGE plpgsql SECURITY DEFINER
    SET search_path TO 'public', 'api', 'extensions'
    AS $$
declare
  me uuid := auth.uid(); e record; acct record;
  granted boolean := false;
begin
  if me is null then raise exception 'NOT_AUTHENTICATED'; end if;
  select * into e from public.events where id = p_event_id;
  if e.id is null or e.host_profile_id <> me then
    return query select false, 0, 0; return;          -- yalnız ÖZ tədbiri
  end if;
  if e.venue_id is null then
    return query select false, 0, 0; return;          -- obyekt bağlı deyil
  end if;
  -- tədbir keçməlidir (A6 epoch_day; AZ karqünlüyü üçün -1 günlük tolerans)
  if e.epoch_day >= (extract(epoch from current_date) / 86400)::bigint - 1 then
    return query select false, 0, 0; return;
  end if;

  -- idempotent grant: açar = grant-<event_id> (ikinci dəfə yazılmır)
  insert into public.venue_xp_accounts (profile_id, venue_id, balance)
    values (me, e.venue_id, 0)
    on conflict (profile_id, venue_id) do nothing;
  select * into acct from public.venue_xp_accounts
    where profile_id = me and venue_id = e.venue_id;
  insert into public.venue_xp_ledger
    (account_id, is_grant, amount, balance_after, note, idempotency_key)
  values (acct.id, true, 50, acct.balance + 50, 'Təşkilatçı bitirdi',
          'grant-' || p_event_id);
  update public.venue_xp_accounts set balance = balance + 50
    where profile_id = me and venue_id = e.venue_id;
  granted := true;

  -- taq edilmiş iştirakçılara +25 (L.3 pariteti; onların hesabına)
  if p_tagged_ids is not null and array_length(p_tagged_ids, 1) > 0 then
    foreach me in array p_tagged_ids loop
      continue when me = e.host_profile_id;
      insert into public.venue_xp_accounts (profile_id, venue_id, balance)
        values (me, e.venue_id, 0)
        on conflict (profile_id, venue_id) do nothing;
      insert into public.venue_xp_ledger
        (account_id, is_grant, amount, balance_after, note, idempotency_key)
      select a.id, true, 25, a.balance + 25, 'Tədbirdə iştirak etdi',
             'tagged-' || p_event_id || '-' || me::text
        from public.venue_xp_accounts a
        where a.profile_id = me and a.venue_id = e.venue_id;
      update public.venue_xp_accounts set balance = balance + 25
        where profile_id = me and venue_id = e.venue_id;
    end loop;
  end if;

  return query select granted, 50,
    coalesce(array_length(p_tagged_ids, 1), 0) * 25;
end;
$$;
REVOKE ALL ON FUNCTION public.fn_finish_activity(text, uuid[]) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.fn_finish_activity(text, uuid[]) TO service_role;
GRANT EXECUTE ON FUNCTION public.fn_finish_activity(text, uuid[]) TO authenticated;
CREATE OR REPLACE FUNCTION public.fn_grant_venue_xp(p_venue_id text, p_amount integer, p_note text) RETURNS TABLE(ok boolean, new_balance integer)
    LANGUAGE plpgsql SECURITY DEFINER
    SET search_path TO 'public', 'api', 'extensions'
    AS $$
declare me uuid := auth.uid(); acct_id text; new_bal int;
begin
  if me is null then raise exception 'NOT_AUTHENTICATED'; end if;
  update public.venue_xp_accounts
    set balance = balance + p_amount
    where profile_id = me and venue_id = p_venue_id
    returning id, balance into acct_id, new_bal;
  if acct_id is null then
    return query select false, 0; return;
  end if;
  insert into public.venue_xp_ledger
    (account_id, is_grant, amount, balance_after, note, idempotency_key)
  values (acct_id, true, p_amount, new_bal, p_note, 'grant-' || public.ulid());
  return query select true, new_bal;
end;
$$;
REVOKE ALL ON FUNCTION public.fn_grant_venue_xp(text, integer, text) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.fn_grant_venue_xp(text, integer, text) TO service_role;
CREATE OR REPLACE FUNCTION public.fn_issue_xp_card_nonce(p_venue_id text) RETURNS TABLE(card_nonce text, card_code text, card_expires_at timestamp with time zone)
    LANGUAGE plpgsql SECURITY DEFINER
    SET search_path TO 'public', 'api', 'extensions'
    AS $$
declare
  me uuid := auth.uid();
  raw int; code_v text; nonce_v text; chk int;
  exp timestamptz := now() + interval '60 seconds';
begin
  if me is null then raise exception 'NOT_AUTHENTICATED'; end if;
  -- CSPRNG: gen_random_bytes (pgcrypto) — B5: köhnə nano/1000 mock deyil
  raw := (get_byte(gen_random_bytes(4), 0) << 24 |
          get_byte(gen_random_bytes(4), 1) << 16 |
          get_byte(gen_random_bytes(4), 2) << 8 |
          get_byte(gen_random_bytes(4), 3)) % 1000000;
  raw := (raw + 1000000) % 1000000;
  code_v := lpad(raw::text, 6, '0');            -- L.5: 6 rəqəm fallback
  chk := raw % 97;                              -- mock nonce formatı pariteti
  nonce_v := 'QSHUL-XP-' || code_v || '-' || chk;
  exp := now() + interval '60 seconds';
  insert into public.xp_card_nonces (nonce, profile_id, venue_id, fallback_code, expires_at)
  values (nonce_v, me, p_venue_id, code_v, exp)
  on conflict (nonce) do update
    set expires_at = excluded.expires_at, used_at = null;
  return query select nonce_v, code_v, exp;
end;
$$;
REVOKE ALL ON FUNCTION public.fn_issue_xp_card_nonce(text) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.fn_issue_xp_card_nonce(text) TO service_role;
GRANT EXECUTE ON FUNCTION public.fn_issue_xp_card_nonce(text) TO authenticated;
CREATE OR REPLACE FUNCTION public.fn_join_event(p_event_id text) RETURNS TABLE(ok boolean, error text, awarded_xp boolean)
    LANGUAGE plpgsql SECURITY DEFINER
    SET search_path TO 'public', 'api', 'extensions'
    AS $$
declare
  me uuid := auth.uid(); e record; joined_count int;
begin
  if me is null then raise exception 'NOT_AUTHENTICATED'; end if;
  select * into e from public.events where id = p_event_id;
  if e.id is null then
    return query select false, 'OFFER_NOT_FOUND'::text, false; return;
  end if;
  if e.epoch_day < (extract(epoch from current_date) / 86400)::bigint then
    return query select false, 'PAST'::text, false; return;
  end if;
  if exists (select 1 from public.event_participants
             where event_id = p_event_id and profile_id = me
               and status in ('JOINED','PENDING')) then
    return query select false, 'ALREADY_JOINED'::text, false; return;
  end if;
  select count(*) into joined_count from public.event_participants
    where event_id = p_event_id and status = 'JOINED';
  if joined_count >= e.capacity then
    return query select false, 'FULL'::text, false; return;
  end if;
  -- D-169: LEFT qalığı varsa sil (PK toqquşmasın)
  delete from public.event_participants
   where event_id = p_event_id and profile_id = me and status = 'LEFT';
  if e.approval then
    insert into public.event_participants (event_id, profile_id, status)
    values (p_event_id, me, 'PENDING');
    insert into public.notifications (profile_id, notif_type, title, body)
    values (e.host_profile_id, 'EVENT_JOIN', 'Tədbirə qoşulma sorğusu',
            e.title || ' — sorğu gözləyir');
    return query select true, 'OK'::text, false; return;
  end if;
  insert into public.event_participants (event_id, profile_id, status)
  values (p_event_id, me, 'JOINED');
  return query select true, 'OK'::text,
    public.fn_award_xp(me, 'join-' || p_event_id, 10, 'Tədbirə qoşuldu');
end;
$$;
REVOKE ALL ON FUNCTION public.fn_join_event(text) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.fn_join_event(text) TO service_role;
GRANT EXECUTE ON FUNCTION public.fn_join_event(text) TO authenticated;
CREATE OR REPLACE FUNCTION public.fn_join_group(p_group_username text) RETURNS TABLE(ok boolean, error text)
    LANGUAGE plpgsql SECURITY DEFINER
    SET search_path TO 'public', 'api', 'extensions'
    AS $$
declare
  v_uid uuid := auth.uid();
  v_gid text;
begin
  if v_uid is null then return; end if;
  select id into v_gid from public.groups
    where username = lower(btrim(coalesce(p_group_username, '')));
  if v_gid is null then
    return query select false, 'Qrup tapılmadı'::text;
    return;
  end if;
  insert into public.group_members (group_id, profile_id)
    values (v_gid, v_uid)
    on conflict do nothing;
  if found then
    update public.groups set member_count = member_count + 1 where id = v_gid;
    return query select true, ''::text;
  else
    return query select true, 'Artıq üzvsən'::text;
  end if;
end $$;
REVOKE ALL ON FUNCTION public.fn_join_group(text) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.fn_join_group(text) TO service_role;
GRANT EXECUTE ON FUNCTION public.fn_join_group(text) TO authenticated;
CREATE OR REPLACE FUNCTION public.fn_leave_event(p_event_id text) RETURNS TABLE(ok boolean, error text)
    LANGUAGE plpgsql SECURITY DEFINER
    SET search_path TO 'public', 'api', 'extensions'
    AS $$
declare
  me uuid := auth.uid();
begin
  if me is null then raise exception 'NOT_AUTHENTICATED'; end if;
  update public.event_participants
     set status = 'LEFT'
   where event_id = p_event_id and profile_id = me
     and status in ('JOINED','PENDING');
  if not found then
    return query select false, 'NOT_JOINED'::text; return;
  end if;
  return query select true, 'OK'::text;
end;
$$;
REVOKE ALL ON FUNCTION public.fn_leave_event(text) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.fn_leave_event(text) TO service_role;
GRANT EXECUTE ON FUNCTION public.fn_leave_event(text) TO authenticated;
CREATE OR REPLACE FUNCTION public.fn_leave_group(p_group_id text) RETURNS TABLE(ok boolean, error text)
    LANGUAGE plpgsql SECURITY DEFINER
    SET search_path TO 'public', 'api', 'extensions'
    AS $$
declare v_uid uuid := auth.uid();
begin
  if v_uid is null then return; end if;
  delete from public.group_members
    where group_id = p_group_id and profile_id = v_uid;
  if found then
    update public.groups set member_count = greatest(member_count - 1, 0)
      where id = p_group_id;
    return query select true, ''::text;
  else
    return query select false, 'Üzv deyilsən'::text;
  end if;
end $$;
REVOKE ALL ON FUNCTION public.fn_leave_group(text) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.fn_leave_group(text) TO service_role;
GRANT EXECUTE ON FUNCTION public.fn_leave_group(text) TO authenticated;
CREATE OR REPLACE FUNCTION public.fn_mark_no_show(p_id text) RETURNS TABLE(ok boolean, restricted boolean)
    LANGUAGE plpgsql SECURITY DEFINER
    SET search_path TO 'public', 'api', 'extensions'
    AS $$
declare
  me uuid := auth.uid(); r record; ns int; restricted_v boolean := false;
begin
  if me is null then raise exception 'NOT_AUTHENTICATED'; end if;
  select * into r from public.reservations where id = p_id;
  if r.id is null then return query select false, false; return; end if;
  if not exists (select 1 from public.venues v
                 where v.id = r.venue_id and (v.managed_by = me or public.is_staff())) then
    raise exception 'FORBIDDEN';
  end if;
  if r.status not in ('PENDING','CONFIRMED') then
    return query select false, false; return;
  end if;
  update public.reservations set status = 'NO_SHOW' where id = p_id;
  update public.profiles set no_show_count = no_show_count + 1
    where id = r.profile_id returning no_show_count into ns;
  -- ROL E-7: 3 dəfə → 7 gün məhdudiyyət
  if ns >= 3 then
    update public.profiles
      set restricted_until = now() + interval '7 days',
          restriction_reason = '3 dəfə gəlməmə (no-show)'
      where id = r.profile_id and (restricted_until is null or restricted_until <= now());
    if found then
      restricted_v := true;
      insert into public.notifications (profile_id, notif_type, title, body)
      values (r.profile_id, 'RESV_UPDATE', 'Rezerv hüququ müvəqqəti məhdudlaşdırıldı',
              '3 dəfə gəlməmə qeydə alındı — 7 gün sonra rezerv yenidən açılacaq.');
      insert into public.admin_actions (actor_id, action, target_type, target_id, note)
      values (me, 'AUTO_RESTRICT', 'PROFILE', r.profile_id::text, 'no-show ×3');
    end if;
  end if;
  return query select true, restricted_v;
end;
$$;
REVOKE ALL ON FUNCTION public.fn_mark_no_show(text) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.fn_mark_no_show(text) TO service_role;
GRANT EXECUTE ON FUNCTION public.fn_mark_no_show(text) TO authenticated;
CREATE OR REPLACE FUNCTION public.fn_match_candidates(p_radius_m integer) RETURNS TABLE(profile_id uuid, first_name text, city text, distance_m numeric)
    LANGUAGE plpgsql STABLE SECURITY DEFINER
    SET search_path TO 'public', 'api', 'extensions'
    AS $$
declare
  me uuid := auth.uid(); my_geo geography;
begin
  if me is null then raise exception 'NOT_AUTHENTICATED'; end if;
  select last_location into my_geo from public.profiles where id = me;
  if my_geo is null then return; end if;
  return query
    select p.id, p.first_name, p.city,
           st_distance(my_geo, p.last_location)::numeric
    from public.profiles p
    where p.id <> me
      and p.last_location is not null
      and (p.restricted_until is null or p.restricted_until <= now())
      and p.map_visibility <> 'OFF'
      and (p.map_visibility = 'EVERYONE' or exists (
            select 1 from public.matches m
            where (m.a_id = p.id and m.b_id = me) or (m.b_id = p.id and m.a_id = me)))
      and not exists (select 1 from public.blocks b
            where (b.blocker_id = p.id and b.blocked_id = me)
               or (b.blocked_id = p.id and b.blocker_id = me))
      and not exists (select 1 from public.swipes s
            where s.swiper_id = me and s.target_id = p.id
              and (s.action = 'LIKE'
                   or s.created_at >= now() - interval '30 days'))
      and st_dwithin(my_geo, p.last_location, p_radius_m)
    order by st_distance(my_geo, p.last_location);
end;
$$;
REVOKE ALL ON FUNCTION public.fn_match_candidates(integer) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.fn_match_candidates(integer) TO service_role;
CREATE OR REPLACE FUNCTION public.fn_moderate_review(p_review_id text, p_approve boolean) RETURNS TABLE(ok boolean, awarded_xp boolean, cap_reached boolean)
    LANGUAGE plpgsql SECURITY DEFINER
    SET search_path TO 'public', 'api', 'extensions'
    AS $$
declare
  me uuid := auth.uid(); r record; weekly int; awarded_v boolean := false;
begin
  if me is null or not public.is_staff() then raise exception 'FORBIDDEN'; end if;
  select * into r from public.reviews where id = p_review_id;
  if r.id is null or r.status <> 'PENDING' then
    return query select false, false, false; return;
  end if;
  update public.reviews
    set status = case when p_approve then 'APPROVED' else 'REJECTED' end,
        moderated_at = now()
    where id = p_review_id;
  if not p_approve then
    return query select true, false, false; return;
  end if;
  -- həftədə max 3 (REVIEW_XP_WEEKLY_CAP) — ISO həftə; N3 pariteti:
  -- slot yalnız REAL award-dan sonra yanır
  select count(*) into weekly from public.reviews
    where author_id = r.author_id and status = 'APPROVED' and xp_awarded
      and date_trunc('week', created_at) = date_trunc('week', now());
  if weekly >= 3 then
    return query select true, false, true; return;   -- rəy dərc olundu, XP bu həftə dolub
  end if;
  awarded_v := public.fn_award_xp(r.author_id, 'review-' || r.event_id, 15, 'Tədbir rəyi');
  if awarded_v then
    update public.reviews set xp_awarded = true where id = p_review_id;
  end if;
  return query select true, awarded_v, false;
end;
$$;
REVOKE ALL ON FUNCTION public.fn_moderate_review(text, boolean) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.fn_moderate_review(text, boolean) TO service_role;
CREATE OR REPLACE FUNCTION public.fn_moderation_queue() RETURNS SETOF public.reports
    LANGUAGE sql STABLE SECURITY DEFINER
    SET search_path TO 'public', 'api', 'extensions'
    AS $$
  select * from public.reports where status = 'OPEN' order by created_at;
$$;
REVOKE ALL ON FUNCTION public.fn_moderation_queue() FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.fn_moderation_queue() TO service_role;
CREATE OR REPLACE FUNCTION public.fn_preview_spend(p_venue_id text, p_xp_amount integer, p_bill_azn numeric) RETURNS TABLE(ok boolean, error text, discount numeric, cap numeric)
    LANGUAGE plpgsql STABLE SECURITY DEFINER
    SET search_path TO 'public', 'api', 'extensions'
    AS $$
declare
  me uuid := auth.uid();
  bal int; per_azn int; min_bill int; max_pct int;
  disc numeric; cap_v numeric;
begin
  if me is null then raise exception 'NOT_AUTHENTICATED'; end if;
  select a.balance, v.xp_per_azn, v.min_bill_azn, v.max_discount_percent
    into bal, per_azn, min_bill, max_pct
    from public.venue_xp_accounts a
    join public.venues v on v.id = a.venue_id
    where a.profile_id = me and a.venue_id = p_venue_id;

  if bal is null then
    return query select false, 'NO_ACCOUNT'::text, 0::numeric, null::numeric; return;
  end if;
  if p_xp_amount <= 0 or p_bill_azn <= 0 then
    return query select false, 'INVALID_INPUT'::text, 0::numeric, null::numeric; return;
  end if;
  if per_azn <= 0 then
    return query select false, 'BAD_CONFIG'::text, 0::numeric, null::numeric; return;
  end if;
  if bal < p_xp_amount then
    return query select false, 'INSUFFICIENT_BALANCE'::text, 0::numeric, null::numeric; return;
  end if;
  if min_bill > 0 and p_bill_azn < min_bill then
    return query select false, 'BILL_BELOW_MIN'::text, 0::numeric, null::numeric; return;
  end if;
  disc := p_xp_amount::numeric / per_azn;
  cap_v := p_bill_azn * max_pct / 100;
  if disc > cap_v + 0.001 then
    return query select false, 'CAP_EXCEEDED'::text, 0::numeric, cap_v; return;
  end if;
  return query select true, 'OK'::text, disc, cap_v;
end;
$$;
REVOKE ALL ON FUNCTION public.fn_preview_spend(text, integer, numeric) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.fn_preview_spend(text, integer, numeric) TO service_role;
GRANT EXECUTE ON FUNCTION public.fn_preview_spend(text, integer, numeric) TO authenticated;
CREATE OR REPLACE FUNCTION public.fn_push_notification(p_profile_id uuid, p_type text, p_title text, p_body text) RETURNS boolean
    LANGUAGE plpgsql SECURITY DEFINER
    SET search_path TO 'public', 'api', 'extensions'
    AS $$
declare quiet boolean;
begin
  -- per-type toggle (ROL H): söndürübsə yazılmır
  if exists (select 1 from public.notification_settings ns
             where ns.profile_id = p_profile_id
               and ns.notif_type = p_type and not ns.enabled) then
    return false;
  end if;
  -- sükut saatı 23:00-08:00 (AZ) — push-u gecikdirir, DB yazısı qalır
  quiet := extract(hour from now() at time zone 'Asia/Baku') >= 23
        or extract(hour from now() at time zone 'Asia/Baku') < 8;
  insert into public.notifications (profile_id, notif_type, title, body)
  values (p_profile_id, p_type, p_title, p_body);
  return not quiet;
end;
$$;
REVOKE ALL ON FUNCTION public.fn_push_notification(uuid, text, text, text) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.fn_push_notification(uuid, text, text, text) TO service_role;
CREATE OR REPLACE FUNCTION public.fn_read_swipes() RETURNS TABLE(person_id uuid, interested boolean)
    LANGUAGE plpgsql STABLE SECURITY DEFINER
    SET search_path TO 'public', 'api', 'extensions'
    AS $$
declare
  me uuid := auth.uid();
begin
  if me is null then raise exception 'NOT_AUTHENTICATED'; end if;
  -- D-187: LIKE həmişə + PASS yalnız 30 günlük pəncərədə.
  -- Həmin (target, day) cütündən birdən çox sətir ola bilər (on conflict
  -- do nothing idempotensiyası) — distinct target səviyyəsində birləşdir.
  return query
    select distinct on (s.target_id)
      s.target_id,
      (s.action = 'LIKE')
    from public.swipes s
    where s.swiper_id = me
      and (
        s.action = 'LIKE'
        or s.created_at >= now() - interval '30 days'
      )
    order by s.target_id, s.created_at desc;
end;
$$;
REVOKE ALL ON FUNCTION public.fn_read_swipes() FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.fn_read_swipes() TO service_role;
GRANT EXECUTE ON FUNCTION public.fn_read_swipes() TO authenticated;
CREATE OR REPLACE FUNCTION public.fn_recommend_events() RETURNS TABLE(event_id text, score integer)
    LANGUAGE plpgsql STABLE SECURITY DEFINER
    SET search_path TO 'public', 'api', 'extensions'
    AS $$
declare
  me uuid := auth.uid();
begin
  if me is null then raise exception 'NOT_AUTHENTICATED'; end if;

  return query
  with my_groups as (
    select distinct c.group_title
    from public.user_interests ui
    join public.categories c on c.slug = ui.category_slug
    where ui.profile_id = me
  ),
  scored as (
    select e.id as eid,
           (case when exists (
              select 1 from public.categories c2
              where c2.title = e.category
                and c2.group_title in (select group_title from my_groups)
            ) then 2 else 0 end
            + case when (select count(*) from public.event_participants ep
                         where ep.event_id = e.id and ep.status = 'JOINED')
                   < e.capacity then 1 else 0 end) as sc
    from public.events e
    where e.epoch_day >= (extract(epoch from current_date)/86400)::bigint
  )
  select eid, sc
  from scored
  where sc > 0
  order by sc desc, eid
  limit 3;
end;
$$;
REVOKE ALL ON FUNCTION public.fn_recommend_events() FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.fn_recommend_events() TO service_role;
GRANT EXECUTE ON FUNCTION public.fn_recommend_events() TO authenticated;
CREATE OR REPLACE FUNCTION public.fn_record_swipe(p_target_id uuid, p_interested boolean) RETURNS TABLE(matched boolean, awarded_xp boolean)
    LANGUAGE plpgsql SECURITY DEFINER
    SET search_path TO 'public', 'api', 'extensions'
    AS $$
declare
  me uuid := auth.uid();
  mutual boolean;
  today date := current_date;
  today_xp_count int;
  awarded boolean := false;
begin
  if me is null then raise exception 'NOT_AUTHENTICATED'; end if;
  if p_target_id = me then raise exception 'INVALID_TARGET'; end if;

  insert into public.swipes (swiper_id, target_id, action, day)
  values (me, p_target_id, case when p_interested then 'LIKE' else 'PASS' end, today)
  on conflict (swiper_id, target_id, day) do nothing;

  if not p_interested then
    return query select false, false; return;
  end if;
  -- (aşağıda: qarşılıqlı maraq yoxdursa da false/false qayıdır)

  -- qarşılıqlı maraq: hədəf əvvəl LIKE edibmi?
  mutual := exists (
    select 1 from public.swipes s
    where s.swiper_id = p_target_id and s.target_id = me and s.action = 'LIKE');

  if not mutual then
    return query select false, false; return;
  end if;

  -- match cütü (kanonik a<b)
  insert into public.matches (a_id, b_id)
  values (least(me, p_target_id), greatest(me, p_target_id))
  on conflict do nothing;

  -- XP: gündə max 3 (swipes.xp_awarded bu gün)
  select count(*) into today_xp_count
    from public.swipes
    where swiper_id = me and day = today and xp_awarded;
  if today_xp_count < 3 then
    awarded := public.fn_award_xp(me, 'match-' || p_target_id::text, 10, 'Yeni match');
    if awarded then
      update public.swipes set xp_awarded = true
        where swiper_id = me and target_id = p_target_id and day = today;
    end if;
  end if;

  -- hər iki tərəfə bildiriş
  insert into public.notifications (profile_id, notif_type, title, body)
  select x, 'MATCH', 'Yeni match',
         'Qarşılıqlı maraq yarandı — söhbəti başlat!'
  from unnest(array[me, p_target_id]) x
  where not exists (select 1 from public.notification_settings ns
                    where ns.profile_id = x and ns.notif_type = 'MATCH' and not ns.enabled);

  return query select true, awarded;
end;
$$;
REVOKE ALL ON FUNCTION public.fn_record_swipe(uuid, boolean) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.fn_record_swipe(uuid, boolean) TO service_role;
GRANT EXECUTE ON FUNCTION public.fn_record_swipe(uuid, boolean) TO authenticated;
CREATE OR REPLACE FUNCTION public.fn_register_invite(p_code text) RETURNS boolean
    LANGUAGE plpgsql SECURITY DEFINER
    SET search_path TO 'public', 'api', 'extensions'
    AS $$
declare me uuid := auth.uid();
begin
  if me is null then raise exception 'NOT_AUTHENTICATED'; end if;
  update public.invites
    set invitee_id = me, registered_at = now()
    where code = p_code and invitee_id is null;
  return found;
end;
$$;
REVOKE ALL ON FUNCTION public.fn_register_invite(text) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.fn_register_invite(text) TO service_role;
CREATE OR REPLACE FUNCTION public.fn_report(p_target_type text, p_reason text, p_target_profile_id uuid, p_target_event_id text, p_target_venue_id text, p_note text) RETURNS TABLE(ok boolean, auto_restricted boolean)
    LANGUAGE plpgsql SECURITY DEFINER
    SET search_path TO 'public', 'api', 'extensions'
    AS $$
declare
  me uuid := auth.uid(); r_id text; cnt int; restricted_v boolean := false;
begin
  if me is null then raise exception 'NOT_AUTHENTICATED'; end if;
  r_id := public.ulid();
  insert into public.reports (
    id, reporter_id, target_type, target_profile_id, target_event_id,
    target_venue_id, reason, note)
  values (r_id, me, p_target_type, p_target_profile_id, p_target_event_id,
          p_target_venue_id, p_reason, p_note);
  if p_target_type = 'USER' and p_target_profile_id is not null then
    -- eyni istifadəçiyə 3+ MÜXTƏLİF reporter → avtomatik restrict (ROL I)
    select count(distinct reporter_id) into cnt from public.reports
      where target_type = 'USER' and target_profile_id = p_target_profile_id
        and created_at > now() - interval '30 days';
    if cnt >= 3 then
      update public.profiles
        set restricted_until = now() + interval '7 days',
            restriction_reason = 'Report: ' || p_reason
        where id = p_target_profile_id
          and (restricted_until is null or restricted_until <= now());
      if found then
        restricted_v := true;
        insert into public.admin_actions (actor_id, action, target_type, target_id, note)
        values (me, 'AUTO_RESTRICT', 'PROFILE', p_target_profile_id::text,
                'reports: ' || cnt);
      end if;
    end if;
  end if;
  return query select true, restricted_v;
end;
$$;
REVOKE ALL ON FUNCTION public.fn_report(text, text, uuid, text, text, text) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.fn_report(text, text, uuid, text, text, text) TO service_role;
GRANT EXECUTE ON FUNCTION public.fn_report(text, text, uuid, text, text, text) TO authenticated;
CREATE OR REPLACE FUNCTION public.fn_request_friend(p_target_id uuid) RETURNS TABLE(ok boolean, error text)
    LANGUAGE plpgsql SECURITY DEFINER
    SET search_path TO 'public', 'api', 'extensions'
    AS $$
declare
  me uuid := auth.uid();
begin
  if me is null then raise exception 'NOT_AUTHENTICATED'; end if;
  if p_target_id = me then
    return query select false, 'SELF_REQUEST'::text; return;
  end if;
  if exists (select 1 from public.blocks b
             where (b.blocker_id = p_target_id and b.blocked_id = me)
                or (b.blocker_id = me and b.blocked_id = p_target_id)) then
    return query select false, 'BLOCKED'::text; return;
  end if;
  if exists (select 1 from public.friendships f
             where (f.requester_id = me and f.addressee_id = p_target_id)
                or (f.requester_id = p_target_id and f.addressee_id = me)) then
    return query select false, 'ALREADY_EXISTS'::text; return;
  end if;
  insert into public.friendships (requester_id, addressee_id, status)
  values (me, p_target_id, 'PENDING');
  insert into public.notifications (profile_id, notif_type, title, body)
  values (p_target_id, 'MATCH', 'Dostluq sorğusu',
          'Yeni dostluq sorğusu aldıq — cavab ver!');
  return query select true, 'OK'::text;
end;
$$;
REVOKE ALL ON FUNCTION public.fn_request_friend(uuid) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.fn_request_friend(uuid) TO service_role;
GRANT EXECUTE ON FUNCTION public.fn_request_friend(uuid) TO authenticated;
CREATE OR REPLACE FUNCTION public.fn_respond_friend(p_requester_id uuid, p_accept boolean) RETURNS TABLE(ok boolean, error text)
    LANGUAGE plpgsql SECURITY DEFINER
    SET search_path TO 'public', 'api', 'extensions'
    AS $$
declare
  me uuid := auth.uid();
begin
  if me is null then raise exception 'NOT_AUTHENTICATED'; end if;
  if not exists (select 1 from public.friendships f
                 where f.requester_id = p_requester_id
                   and f.addressee_id = me and f.status = 'PENDING') then
    return query select false, 'NOT_FOUND'::text; return;
  end if;
  update public.friendships
    set status = case when p_accept then 'ACCEPTED' else 'DECLINED' end
    where requester_id = p_requester_id and addressee_id = me;
  if p_accept then
    insert into public.notifications (profile_id, notif_type, title, body)
    values (p_requester_id, 'MATCH', 'Dostluq qəbul edildi',
            'Dostluq sorğunuz qəbul olundu — söhbəti başladın!');
  end if;
  return query select true, 'OK'::text;
end;
$$;
REVOKE ALL ON FUNCTION public.fn_respond_friend(uuid, boolean) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.fn_respond_friend(uuid, boolean) TO service_role;
GRANT EXECUTE ON FUNCTION public.fn_respond_friend(uuid, boolean) TO authenticated;
CREATE OR REPLACE FUNCTION public.fn_save_event(p_event_id text) RETURNS boolean
    LANGUAGE plpgsql SECURITY DEFINER
    SET search_path TO 'public', 'api', 'extensions'
    AS $$
declare
  me uuid := auth.uid();
begin
  if me is null then raise exception 'NOT_AUTHENTICATED'; end if;
  if not exists (select 1 from public.events where id = p_event_id) then
    raise exception 'EVENT_NOT_FOUND';
  end if;
  delete from public.saved_events
   where profile_id = me and event_id = p_event_id;
  if found then return false; end if;
  insert into public.saved_events (profile_id, event_id) values (me, p_event_id);
  return true;
end;
$$;
REVOKE ALL ON FUNCTION public.fn_save_event(text) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.fn_save_event(text) TO service_role;
GRANT EXECUTE ON FUNCTION public.fn_save_event(text) TO authenticated;
CREATE OR REPLACE FUNCTION public.fn_save_prefs(p_map_visibility text, p_show_distance boolean) RETURNS boolean
    LANGUAGE plpgsql SECURITY DEFINER
    SET search_path TO 'public', 'api', 'extensions'
    AS $$
declare me uuid := auth.uid();
begin
  if me is null then raise exception 'NOT_AUTHENTICATED'; end if;
  if p_map_visibility is not null and p_map_visibility not in
       ('EVERYONE','FRIENDS','OFF') then
    raise exception 'BAD_VISIBILITY';
  end if;
  update public.profiles set
    map_visibility = coalesce(p_map_visibility, map_visibility),
    show_distance  = coalesce(p_show_distance, show_distance)
  where id = me;
  return true;
end;
$$;
REVOKE ALL ON FUNCTION public.fn_save_prefs(text, boolean) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.fn_save_prefs(text, boolean) TO service_role;
GRANT EXECUTE ON FUNCTION public.fn_save_prefs(text, boolean) TO authenticated;
CREATE OR REPLACE FUNCTION public.fn_save_profile(p_first_name text, p_last_name text, p_birth_date date, p_gender text, p_bio text, p_photo_count integer, p_city text, p_status text, p_university text, p_work_field text, p_languages jsonb, p_goals jsonb, p_personality jsonb, p_availability jsonb, p_group_size text, p_budget text, p_onboarded boolean, p_profile_completed boolean, p_interests jsonb, p_cover_image_key text, p_username text) RETURNS boolean
    LANGUAGE plpgsql SECURITY DEFINER
    SET search_path TO 'public', 'api', 'extensions'
    AS $_$
declare
    me uuid := auth.uid();
    v_username text;
    v_base text;
    v_fn text;
    v_ln text;
    v_serial int := 0;
begin
    if me is null then
        raise exception 'NOT_AUTHENTICATED';
    end if;

    if p_username is not null then
        v_username := lower(btrim(p_username));
        if v_username !~ '^[a-z0-9]([a-z0-9.]{0,28}[a-z0-9])?$' then
            raise exception 'USERNAME_FORMAT';
        end if;
        if exists (
            select 1 from public.profiles
            where username = v_username and id <> me
        ) then
            raise exception 'USERNAME_MESGUL';
        end if;
    end if;

    insert into public.profiles (id) values (me) on conflict (id) do nothing;

    update public.profiles set
        first_name    = coalesce(p_first_name, first_name),
        last_name     = coalesce(p_last_name, last_name),
        birth_date    = coalesce(p_birth_date, birth_date),
        gender        = coalesce(p_gender, gender),
        bio           = coalesce(p_bio, bio),
        photo_count   = coalesce(p_photo_count, photo_count),
        city          = coalesce(p_city, city),
        status        = coalesce(p_status, status),
        university    = coalesce(p_university, university),
        work_field    = coalesce(p_work_field, work_field),
        languages     = coalesce(p_languages, languages),
        goals         = coalesce(p_goals, goals),
        personality   = coalesce(p_personality, personality),
        availability  = coalesce(p_availability, availability),
        group_size    = case
                            when p_group_size is null then group_size
                            when btrim(p_group_size) = '' then null
                            else p_group_size
                        end,
        budget        = case
                            when p_budget is null then budget
                            when btrim(p_budget) = '' then null
                            else p_budget
                        end,
        onboarded     = onboarded or coalesce(p_onboarded, false),
        profile_completed = profile_completed or coalesce(p_profile_completed, false),
        cover_image_key = case
                            when p_cover_image_key is null then cover_image_key
                            when btrim(p_cover_image_key) = '' then null
                            else btrim(p_cover_image_key)
                        end,
        username      = coalesce(v_username, username),
        updated_at    = now()
    where id = me;

    if p_interests is not null then
        delete from public.user_interests where profile_id = me;
        insert into public.user_interests (profile_id, category_slug)
        select me, slug
        from jsonb_array_elements_text(p_interests) as t(slug)
        on conflict do nothing;
    end if;

    -- D-196: avto-generasiya (transliterasiya tam KİÇİK hərflə — 0024 düzəlişi)
    if not exists (select 1 from public.profiles where id = me and username is not null) then
        select first_name, last_name into v_fn, v_ln
          from public.profiles where id = me;
        v_base := btrim(regexp_replace(translate(
            lower(coalesce(v_fn, '') || '.' || coalesce(v_ln, '')),
            'ƏəÖöÜüÇçŞşĞğ', 'eeoouuccssgg'), '[^a-z0-9.]', '', 'g'), '.');
        if char_length(v_base) >= 3 and char_length(v_base) <= 30 then
            loop
                begin
                    update public.profiles
                      set username = case
                          when v_serial = 0 then v_base
                          else left(v_base, 29 - length(v_serial::text)) || v_serial::text
                      end
                      where id = me and username is null;
                    exit;
                exception when unique_violation then
                    v_serial := v_serial + 1;
                    if v_serial > 50 then exit; end if;
                end;
            end loop;
        end if;
    end if;

    return true;
end $_$;
REVOKE ALL ON FUNCTION public.fn_save_profile(text, text, date, text, text, integer, text, text, text, text, jsonb, jsonb, jsonb, jsonb, text, text, boolean, boolean, jsonb, text, text) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.fn_save_profile(text, text, date, text, text, integer, text, text, text, text, jsonb, jsonb, jsonb, jsonb, text, text, boolean, boolean, jsonb, text, text) TO service_role;
GRANT EXECUTE ON FUNCTION public.fn_save_profile(text, text, date, text, text, integer, text, text, text, text, jsonb, jsonb, jsonb, jsonb, text, text, boolean, boolean, jsonb, text, text) TO authenticated;
CREATE OR REPLACE FUNCTION public.fn_search_groups(p_query text) RETURNS TABLE(group_id text, username text, name text, member_count integer, is_member boolean)
    LANGUAGE sql STABLE SECURITY DEFINER
    SET search_path TO 'public', 'api', 'extensions'
    AS $$
  select g.id, g.username, g.name, g.member_count,
         exists (
           select 1 from public.group_members gm
           where gm.group_id = g.id and gm.profile_id = auth.uid()
         )
  from public.groups g
  where lower(btrim(coalesce(p_query, ''))) = ''
    or g.username like lower(btrim(p_query)) || '%'
    or g.name ilike '%' || btrim(p_query) || '%'
  order by
    (case when g.username like lower(btrim(p_query)) || '%' then 0 else 1 end),
    g.member_count desc
  limit 15;
$$;
REVOKE ALL ON FUNCTION public.fn_search_groups(text) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.fn_search_groups(text) TO service_role;
GRANT EXECUTE ON FUNCTION public.fn_search_groups(text) TO authenticated;
CREATE OR REPLACE FUNCTION public.fn_search_users(p_query text) RETURNS TABLE(person_id uuid, username text, display_name text, city text, photo_count integer)
    LANGUAGE sql STABLE SECURITY DEFINER
    SET search_path TO 'public', 'api', 'extensions'
    AS $$
  select p.id, coalesce(p.username, ''), (p.first_name || ' ' || coalesce(p.last_name, ''))::text,
         p.city, p.photo_count
  from public.profiles p
  where p.id <> auth.uid()
    and p.onboarded
    and p.map_visibility <> 'OFF'
    and not exists (
      select 1 from public.blocks b
      where (b.blocker_id = p.id and b.blocked_id = auth.uid())
         or (b.blocked_id = p.id and b.blocker_id = auth.uid()))
    and (
      lower(btrim(coalesce(p_query, ''))) = ''
      or p.username like lower(btrim(p_query)) || '%'
      or (p.first_name || ' ' || coalesce(p.last_name, '')) ilike '%' || btrim(p_query) || '%'
    )
  order by
    (case when p.username like lower(btrim(p_query)) || '%' then 0 else 1 end),
    p.username nulls last
  limit 15;
$$;
REVOKE ALL ON FUNCTION public.fn_search_users(text) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.fn_search_users(text) TO service_role;
GRANT EXECUTE ON FUNCTION public.fn_search_users(text) TO authenticated;
CREATE OR REPLACE FUNCTION public.fn_send_message(p_kind text, p_body text, p_event_id text, p_recipient_id uuid, p_group_id text) RETURNS TABLE(ok boolean, error text, message_id text)
    LANGUAGE plpgsql SECURITY DEFINER
    SET search_path TO 'public', 'api', 'extensions'
    AS $$
declare
  v_uid uuid := auth.uid();
  v_msg text := btrim(coalesce(p_body, ''));
  v_id text;
begin
  if v_uid is null then
    return query select false, 'Giriş tələb olunur'::text, null::text;
    return;
  end if;
  if char_length(v_msg) not between 1 and 2000 then
    return query select false, 'Mesaj 1-2000 simvol olmalıdır'::text, null::text;
    return;
  end if;
  -- rate limit (0002 ilə eyni: saatda 20 mesaj, hamısı üçün vahid)
  if exists (
    select 1 from public.rate_limit_buckets
    where bucket_key = 'msg:' || v_uid::text
      and window_end > now()
      and hit_count >= 20
  ) then
    return query select false, 'Çox tez yazırsan — bir az gözlə'::text, null::text;
    return;
  end if;
  insert into public.rate_limit_buckets (bucket_key, window_start, window_end, hit_count)
    values ('msg:' || v_uid::text, now(), now() + interval '1 hour', 0)
    on conflict (bucket_key) do update
      set hit_count = case
        when public.rate_limit_buckets.window_end < now() then 0
        else public.rate_limit_buckets.hit_count end,
        window_start = case
        when public.rate_limit_buckets.window_end < now() then now()
        else public.rate_limit_buckets.window_start end,
        window_end = case
        when public.rate_limit_buckets.window_end < now() then now() + interval '1 hour'
        else public.rate_limit_buckets.window_end end;
  update public.rate_limit_buckets set hit_count = hit_count + 1,
    updated_at = now()
    where bucket_key = 'msg:' || v_uid::text;
  -- 60 s spam yoxlaması (eyni mətn)
  if exists (
    select 1 from public.messages
    where sender_id = v_uid and body = v_msg and created_at > now() - interval '60 seconds'
  ) then
    return query select false, 'Eyni mesajı təkrar göndərmə'::text, null::text;
    return;
  end if;

  if p_kind = 'EVENT' then
    if not exists (
      select 1 from public.event_participants ep
      where ep.event_id = p_event_id and ep.profile_id = v_uid and ep.status = 'JOINED'
    ) then
      return query select false, 'Bu tədbirin iştirakçısı deyilsən'::text, null::text;
      return;
    end if;
  elsif p_kind = 'PERSONAL' then
    if p_recipient_id is null or p_recipient_id = v_uid then
      return query select false, 'Alıcı yanlışdır'::text, null::text;
      return;
    end if;
    if exists (
      select 1 from public.blocks
      where (blocker_id = p_recipient_id and blocked_id = v_uid)
         or (blocker_id = v_uid and blocked_id = p_recipient_id)
    ) then
      return query select false, 'Bu istifadəçiyə mesaj yazıla bilməz'::text, null::text;
      return;
    end if;
    insert into public.messages (id, kind, event_id, recipient_id, sender_id, body)
      values (public.ulid(), 'PERSONAL', null, p_recipient_id, v_uid, v_msg)
      returning id into v_id;
    insert into public.notifications (id, notif_type, profile_id, title, body)
      values (public.ulid(), 'MESSAGE', p_recipient_id, 'Yeni mesaj',
        left(v_msg, 120));
    return query select true, ''::text, v_id;
  elsif p_kind = 'GROUP' then
    if not exists (
      select 1 from public.group_members gm
      where gm.group_id = p_group_id and gm.profile_id = v_uid
    ) then
      return query select false, 'Bu qrupun üzvü deyilsən'::text, null::text;
      return;
    end if;
    insert into public.messages (id, kind, group_id, sender_id, body)
      values (public.ulid(), 'GROUP', p_group_id, v_uid, v_msg)
      returning id into v_id;
    return query select true, ''::text, v_id;
  else
    return query select false, 'Naməlum mesaj növü'::text, null::text;
    return;
  end if;

  -- EVENT qolu (0002-dəki məntiq): iştirakçi yoxlaması yuxarıda keçildi
  if p_kind = 'EVENT' then
    insert into public.messages (id, kind, event_id, sender_id, body)
      values (public.ulid(), 'EVENT', p_event_id, v_uid, v_msg)
      returning id into v_id;
    return query select true, ''::text, v_id;
  end if;
end $$;
REVOKE ALL ON FUNCTION public.fn_send_message(text, text, text, uuid, text) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.fn_send_message(text, text, text, uuid, text) TO service_role;
GRANT EXECUTE ON FUNCTION public.fn_send_message(text, text, text, uuid, text) TO authenticated;
CREATE OR REPLACE FUNCTION public.fn_set_avatar(p_image_key text) RETURNS boolean
    LANGUAGE plpgsql SECURITY DEFINER
    SET search_path TO 'public', 'api', 'extensions'
    AS $$
declare
    me uuid := auth.uid();
begin
    if me is null then
        raise exception 'NOT_AUTHENTICATED';
    end if;
    update public.profiles
    set photo_urls = to_jsonb(array[p_image_key::text]),
        photo_count = 1,
        updated_at = now()
    where id = me;
    return true;
end;
$$;
REVOKE ALL ON FUNCTION public.fn_set_avatar(text) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.fn_set_avatar(text) TO service_role;
GRANT EXECUTE ON FUNCTION public.fn_set_avatar(text) TO authenticated;
CREATE OR REPLACE FUNCTION public.fn_set_cover(p_image_key text) RETURNS boolean
    LANGUAGE plpgsql SECURITY DEFINER
    SET search_path TO 'public', 'api', 'extensions'
    AS $$
declare
  me uuid := auth.uid();
begin
  if me is null then raise exception 'NOT_AUTHENTICATED'; end if;
  if p_image_key is null or btrim(p_image_key) = '' then
    update public.profiles set cover_image_key = null where id = me;
  else
    update public.profiles set cover_image_key = p_image_key where id = me;
  end if;
  return true;
end;
$$;
REVOKE ALL ON FUNCTION public.fn_set_cover(text) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.fn_set_cover(text) TO service_role;
GRANT EXECUTE ON FUNCTION public.fn_set_cover(text) TO authenticated;
CREATE OR REPLACE FUNCTION public.fn_set_notif_pref(p_notif_type text, p_enabled boolean) RETURNS boolean
    LANGUAGE plpgsql SECURITY DEFINER
    SET search_path TO 'public', 'api', 'extensions'
    AS $$
declare me uuid := auth.uid();
begin
  if me is null then raise exception 'NOT_AUTHENTICATED'; end if;
  insert into public.notification_settings (profile_id, notif_type, enabled)
  values (me, p_notif_type, p_enabled)
  on conflict (profile_id, notif_type) do update set enabled = excluded.enabled;
  return true;
end;
$$;
REVOKE ALL ON FUNCTION public.fn_set_notif_pref(text, boolean) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.fn_set_notif_pref(text, boolean) TO service_role;
GRANT EXECUTE ON FUNCTION public.fn_set_notif_pref(text, boolean) TO authenticated;
CREATE OR REPLACE FUNCTION public.fn_spend_venue_xp(p_venue_id text, p_xp_amount integer, p_bill_azn numeric, p_note text, p_idempotency_key text) RETURNS TABLE(ok boolean, error text, discount numeric, new_balance integer)
    LANGUAGE plpgsql SECURITY DEFINER
    SET search_path TO 'public', 'api', 'extensions'
    AS $$
declare
  me uuid := auth.uid();
  acct_id text; new_bal int;
  p record;
  key text := coalesce(p_idempotency_key, 'spend-' || public.ulid());
begin
  if me is null then raise exception 'NOT_AUTHENTICATED'; end if;
  p := public.fn_preview_spend(p_venue_id, p_xp_amount, p_bill_azn);
  if not p.ok then
    return query select false, p.error, 0::numeric, 0; return;
  end if;

  -- atomik: balance >= amount şərti ilə tək UPDATE (double-spend qadağan)
  update public.venue_xp_accounts
    set balance = balance - p_xp_amount
    where profile_id = me and venue_id = p_venue_id and balance >= p_xp_amount
    returning id, balance into acct_id, new_bal;
  if acct_id is null then
    return query select false, 'INSUFFICIENT_BALANCE'::text, 0::numeric, 0; return;
  end if;

  insert into public.venue_xp_ledger
    (account_id, is_grant, amount, balance_after, note, idempotency_key)
  values (acct_id, false, p_xp_amount, new_bal, p_note, key);

  return query select true, 'OK'::text, p.discount, new_bal;
end;
$$;
REVOKE ALL ON FUNCTION public.fn_spend_venue_xp(text, integer, numeric, text, text) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.fn_spend_venue_xp(text, integer, numeric, text, text) TO service_role;
GRANT EXECUTE ON FUNCTION public.fn_spend_venue_xp(text, integer, numeric, text, text) TO authenticated;
CREATE OR REPLACE FUNCTION public.fn_unblock_user(p_target_id uuid) RETURNS boolean
    LANGUAGE plpgsql SECURITY DEFINER
    SET search_path TO 'public', 'api', 'extensions'
    AS $$
declare me uuid := auth.uid();
begin
  if me is null then raise exception 'NOT_AUTHENTICATED'; end if;
  delete from public.blocks where blocker_id = me and blocked_id = p_target_id;
  return true;
end;
$$;
REVOKE ALL ON FUNCTION public.fn_unblock_user(uuid) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.fn_unblock_user(uuid) TO service_role;
GRANT EXECUTE ON FUNCTION public.fn_unblock_user(uuid) TO authenticated;
CREATE OR REPLACE FUNCTION public.fn_update_location(p_lat double precision, p_lng double precision) RETURNS boolean
    LANGUAGE plpgsql SECURITY DEFINER
    SET search_path TO 'public', 'api', 'extensions'
    AS $$
declare me uuid := auth.uid();
begin
  if me is null then raise exception 'NOT_AUTHENTICATED'; end if;
  update public.profiles
    set last_location = st_setsrid(st_makepoint(p_lng, p_lat), 4326)::geography,
        location_updated_at = now()
    where id = me;
  return true;
end;
$$;
REVOKE ALL ON FUNCTION public.fn_update_location(double precision, double precision) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.fn_update_location(double precision, double precision) TO service_role;
GRANT EXECUTE ON FUNCTION public.fn_update_location(double precision, double precision) TO authenticated;
CREATE OR REPLACE FUNCTION public.fn_use_reservation(p_qr_code text) RETURNS TABLE(ok boolean, error text, new_status text, awarded_xp boolean)
    LANGUAGE plpgsql SECURITY DEFINER
    SET search_path TO 'public', 'api', 'extensions'
    AS $$
declare
  me uuid := auth.uid(); r record; awarded boolean;
begin
  if me is null then raise exception 'NOT_AUTHENTICATED'; end if;
  select * into r from public.reservations where qr_code = p_qr_code;
  if r.id is null then
    return query select false, 'OFFER_NOT_FOUND'::text, null, false; return;
  end if;
  if not exists (select 1 from public.venues v
                 where v.id = r.venue_id and (v.managed_by = me or public.is_staff())) then
    raise exception 'FORBIDDEN';
  end if;
  if r.status <> 'CONFIRMED' then
    return query select false, 'INVALID_INPUT'::text, r.status, false; return;
  end if;
  update public.reservations set status = 'USED' where id = r.id;
  if r.coupon_id is not null then
    update public.user_coupons set status = 'USED', used_at = now() where id = r.coupon_id;
  end if;
  awarded := public.fn_award_xp(r.profile_id, 'resv-' || r.id, 30, 'Rezerv istifadə olundu');
  insert into public.notifications (profile_id, notif_type, title, body)
  values (r.profile_id, 'RESV_UPDATE', 'Rezerv istifadə olundu',
          'Məkanda check-in edildi — +' || 30 || ' XP.');
  return query select true, 'OK'::text, 'USED'::text, awarded;
end;
$$;
REVOKE ALL ON FUNCTION public.fn_use_reservation(text) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.fn_use_reservation(text) TO service_role;
GRANT EXECUTE ON FUNCTION public.fn_use_reservation(text) TO authenticated;
CREATE OR REPLACE FUNCTION public.fn_rank_index(xp integer) RETURNS integer
    LANGUAGE sql IMMUTABLE
    SET search_path TO 'public', 'extensions'
    AS $$
  select case
    when xp <= 99 then 0 when xp <= 299 then 1 when xp <= 699 then 2
    when xp <= 1499 then 3 when xp <= 2999 then 4 else 5 end;
$$;
REVOKE ALL ON FUNCTION public.fn_rank_index(integer) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.fn_rank_index(integer) TO service_role;
CREATE OR REPLACE FUNCTION public.fn_approve_participant(p_event_id text, p_profile_id uuid) RETURNS boolean
    LANGUAGE plpgsql SECURITY DEFINER
    SET search_path TO 'public', 'api', 'extensions'
    AS $$
declare
  me uuid := auth.uid(); host uuid;
begin
  select host_profile_id into host from public.events where id = p_event_id;
  if me is null or host is null or (host <> me and not public.is_staff()) then
    raise exception 'FORBIDDEN';
  end if;
  update public.event_participants
    set status = 'JOINED'
    where event_id = p_event_id and profile_id = p_profile_id and status = 'PENDING';
  if not found then return false; end if;
  perform public.fn_award_xp(p_profile_id, 'join-' || p_event_id, 10, 'Tədbirə qoşuldu');
  insert into public.notifications (profile_id, notif_type, title, body)
  values (p_profile_id, 'EVENT_APPROVAL', 'Qoşulma təsdiqi',
          'Sorğun təsdiqləndi — görəşərik!');
  return true;
end;
$$;
REVOKE ALL ON FUNCTION public.fn_approve_participant(text, uuid) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.fn_approve_participant(text, uuid) TO service_role;
CREATE OR REPLACE FUNCTION public.fn_buy_coupon(p_offer_id text) RETURNS TABLE(ok boolean, error text, coupon_id text, coupon_code text, coupon_expires_at timestamp with time zone)
    LANGUAGE plpgsql SECURITY DEFINER
    SET search_path TO 'public', 'api', 'extensions'
    AS $$
declare
  me uuid := auth.uid();
  o record; a record; rank_v int; code_v text; new_bal int;
begin
  if me is null then raise exception 'NOT_AUTHENTICATED'; end if;
  select * into o from public.coupons_offers
    where id = p_offer_id and active;
  if o.id is null then
    return query select false, 'OFFER_NOT_FOUND'::text, null, null, null; return;
  end if;
  if o.auto_by_level or o.xp_price <= 0 then
    return query select false, 'AUTO_ONLY'::text, null, null, null; return;
  end if;
  select xp into rank_v from public.profiles where id = me;
  if public.fn_rank_index(rank_v) < o.min_rank_index then
    return query select false, 'LEVEL_LOCKED'::text, null, null, null; return;
  end if;
  select a.id, a.balance into a
    from public.venue_xp_accounts a where a.profile_id = me and a.venue_id = o.venue_id;
  if a.id is null then
    return query select false, 'NO_ACCOUNT'::text, null, null, null; return;
  end if;
  if a.balance < o.xp_price then
    -- D-072: yalnız hesabda VAR OLANDAN; kupon diskret alışdır → REDD
    return query select false, 'INSUFFICIENT_BALANCE'::text, null, null, null; return;
  end if;

  update public.venue_xp_accounts
    set balance = balance - o.xp_price
    where id = a.id and balance >= o.xp_price
    returning balance into new_bal;
  if new_bal is null then
    return query select false, 'INSUFFICIENT_BALANCE'::text, null, null, null; return;
  end if;

  insert into public.venue_xp_ledger
    (account_id, is_grant, amount, balance_after, note, idempotency_key)
  values (a.id, false, o.xp_price, new_bal, 'Kupon alındı: ' || o.label,
          'coupon-' || public.ulid());

  code_v := 'QSHUL-' || substr(public.ulid(), 1, 12);
  insert into public.user_coupons (profile_id, offer_id, venue_id, code, expires_at)
  values (me, o.id, o.venue_id, code_v, now() + make_interval(days => o.validity_days))
  returning id, code, expires_at into coupon_id, coupon_code, coupon_expires_at;

  insert into public.notifications (profile_id, notif_type, title, body)
  values (me, 'COUPON_EXPIRING', 'Kupon alındı: ' || o.label,
          o.label || ' · ' || o.validity_days || ' gün etibarlıdır. Vaxtı bitərsə XP geri qaytarılmır.');

  return query select true, 'OK'::text, coupon_id, coupon_code, coupon_expires_at;
end;
$$;
REVOKE ALL ON FUNCTION public.fn_buy_coupon(text) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.fn_buy_coupon(text) TO service_role;
GRANT EXECUTE ON FUNCTION public.fn_buy_coupon(text) TO authenticated;
CREATE OR REPLACE FUNCTION public.fn_load_home() RETURNS jsonb
    LANGUAGE sql STABLE
    SET search_path TO 'public', 'api', 'extensions'
    AS $$
  select jsonb_build_object(
    -- tədbirlər: keçmiş 30 gün + bütün gələcək (payload azalır, tarixçə qalır)
    'events', (
      select coalesce(jsonb_agg(t), '[]'::jsonb) from (
        select id, title, category, city, location,
               extensions.st_asgeojson(location_geo)::jsonb as location_geo,
               epoch_day, event_time, event_date, capacity, description,
               price_azn, age_limit, language, level, format, approval,
               recurring, tags, image, host_profile_id, venue_id
        from public.events
        where epoch_day >= ((extract(epoch from now()) / 86400)::bigint - 30)
      ) t
    ),
    -- sender/host adları xəritəsi
    'names', (
      select coalesce(jsonb_agg(t), '[]'::jsonb) from (
        select id, first_name, last_name from public.profiles
      ) t
    ),
    -- mənim profilim (RLS: yalnız öz sətrim)
    'my_profile', (
      select to_jsonb(t) from (
        select id, first_name, last_name, username, city, bio, xp, onboarded,
               photo_count, gender, status, university, work_field,
               languages, goals, group_size, budget, availability,
               photo_urls, cover_image_key
        from public.profiles where id = auth.uid()
      ) t
    ),
    'my_interests', (
      select coalesce(jsonb_agg(t), '[]'::jsonb) from (
        select category_slug from public.user_interests
      ) t
    ),
    -- məkanlar
    'partners', (
      select coalesce(jsonb_agg(t), '[]'::jsonb) from (
        select id, name, category, address, city, deal, hours, image,
               image_url, price_range, auto_accept, rating, reviews_count,
               open_from, open_to, discount_percent,
               extensions.st_asgeojson(location)::jsonb as location,
               xp_per_azn, max_discount_percent, min_bill_azn
        from public.venues
      ) t
    ),
    -- təkliflər
    'offers', (
      select coalesce(jsonb_agg(t), '[]'::jsonb) from (
        select id, venue_id, label, percent, fixed_azn, min_rank_index,
               xp_price, validity_days, auto_by_level
        from public.coupons_offers
      ) t
    ),
    -- kəşf kartları
    'people', (
      select coalesce(jsonb_agg(t), '[]'::jsonb) from (
        select id, first_name, last_name, city, status, university,
               work_field, goals, xp, map_lat, map_lng, cover_image_key
        from public.profile_cards
      ) t
    ),
    -- iştiraklarım
    'participations', (
      select coalesce(jsonb_agg(t), '[]'::jsonb) from (
        select event_id, status, checked_in_at from public.event_participants
      ) t
    ),
    'saved', (
      select coalesce(jsonb_agg(t), '[]'::jsonb) from (
        select event_id from public.saved_events
      ) t
    ),
    -- təşkil etdiyim tədbirlər (D-193: me() literal bug-ı düzəlişi)
    'hosted', (
      select coalesce(jsonb_agg(t), '[]'::jsonb) from (
        select id from public.events where host_profile_id = auth.uid()
      ) t
    ),
    'matches', (
      select coalesce(jsonb_agg(t), '[]'::jsonb) from (
        select a_id, b_id from public.matches
      ) t
    ),
    'blocks', (
      select coalesce(jsonb_agg(t), '[]'::jsonb) from (
        select blocked_id from public.blocks
      ) t
    ),
    -- mesajlar: son 400 (əvvəl LIMITSİZ hamısı oxunurdu)
    'messages', (
      select coalesce(jsonb_agg(to_jsonb(t)), '[]'::jsonb) from (
        select id, kind, event_id, sender_id, recipient_id, body, created_at
        from (
          select * from public.messages
          order by created_at desc limit 400
        ) recent order by created_at asc
      ) t
    ),
    -- qrup mesajları (D-195): son 400, qrup üzrə gruplaşdırma klientdə
    'group_messages', (
      select coalesce(jsonb_agg(to_jsonb(t)), '[]'::jsonb) from (
        select id, group_id, sender_id, body, created_at
        from (
          select * from public.messages
          where kind = 'GROUP'
          order by created_at desc limit 400
        ) recent order by created_at asc
      ) t
    ),
    -- mənim qruplarım (D-195)
    'my_groups', (
      select coalesce(jsonb_agg(t), '[]'::jsonb) from (
        select g.id, g.username, g.name, g.bio, g.member_count, g.city
        from public.groups g
        where exists (
          select 1 from public.group_members gm
          where gm.group_id = g.id and gm.profile_id = auth.uid()
        )
        order by g.created_at asc
      ) t
    ),
    -- dostluqlar
    'friendships', (
      select coalesce(jsonb_agg(t), '[]'::jsonb) from (
        select requester_id, addressee_id, status from public.friendships
      ) t
    ),
    -- bildirişlər: son 50 (əvvəlki kimi)
    'notifications', (
      select coalesce(jsonb_agg(t), '[]'::jsonb) from (
        select id, notif_type, title, body, read, created_at
        from (
          select * from public.notifications
          order by created_at desc limit 50
        ) recent order by created_at desc
      ) t
    ),
    'venue_xp', (
      select coalesce(jsonb_agg(t), '[]'::jsonb) from (
        select venue_id, balance from public.venue_xp_accounts
      ) t
    ),
    'coupons', (
      select coalesce(jsonb_agg(t), '[]'::jsonb) from (
        select id, offer_id, code, venue_id, venue_name, label, status,
               expires_at, purchased_at, used_at
        from public.user_coupons
      ) t
    ),
    'reservations', (
      select coalesce(jsonb_agg(t), '[]'::jsonb) from (
        select id, venue_id, venue_name, venue_image, resv_date, resv_time,
               party, note, qr_code, status, created_at
        from (
          select * from public.reservations
          order by created_at desc limit 50
        ) recent order by created_at desc
      ) t
    ),
    'venue_reviews', (
      select coalesce(jsonb_agg(t), '[]'::jsonb) from (
        select venue_id, author_name, stars, body, status
        from public.venue_reviews_public
      ) t
    ),
    'venue_slots', (
      select coalesce(jsonb_agg(t), '[]'::jsonb) from (
        select venue_id, slot_time, capacity from public.venue_slots
      ) t
    ),
    'my_venue_reviews', (
      select coalesce(jsonb_agg(t), '[]'::jsonb) from (
        select venue_id from public.venue_reviews
      ) t
    ),
    'xp_card', (
      select to_jsonb(t) from (
        select nonce, fallback_code, venue_id, expires_at
        from public.xp_card_nonces
        where used_at is null and expires_at > now()
        order by issued_at desc limit 1
      ) t
    ),
    'swipes', (
      select coalesce(jsonb_agg(t), '[]'::jsonb) from (
        select person_id, interested from public.fn_read_swipes()
      ) t
    ),
    'ai_recommendations', (
      select coalesce(jsonb_agg(t), '[]'::jsonb) from (
        select event_id, score from public.fn_recommend_events()
      ) t
    )
  );
$$;
REVOKE ALL ON FUNCTION public.fn_load_home() FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.fn_load_home() TO service_role;
GRANT EXECUTE ON FUNCTION public.fn_load_home() TO authenticated;
