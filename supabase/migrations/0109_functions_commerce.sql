-- ═══════════════════════════════════════════════════════════════════
-- 0109_functions_commerce.sql — kupon, rezervasiya, QR, referral.
-- ═══════════════════════════════════════════════════════════════════

create or replace function public.buy_coupon(p_offer_id text)
returns table (ok boolean, error text, coupon_id text, coupon_code text, coupon_expires_at timestamptz)
language plpgsql security definer set search_path to public, extensions as $$
declare
  me uuid := auth.uid();
  v_offer coupons_offers%rowtype;
  v_rank int;
  v_acc venue_xp_accounts%rowtype;
  v_id text;
  v_code text;
begin
  if me is null then raise exception 'NOT_AUTHENTICATED'; end if;

  select * into v_offer from public.coupons_offers
  where id = p_offer_id and active;
  if v_offer.id is null then
    return query select false, 'NOT_FOUND'::text, '', '', null;
    return;
  end if;

  -- səviyyə qapısı
  select rank_index into v_rank from public.levels
    where rank_max >= (select xp from public.profiles where id = me)
    order by rank_max limit 1;
  if coalesce(v_rank, 0) < v_offer.min_rank_index then
    return query select false, 'RANK_TOO_LOW'::text, '', '', null;
    return;
  end if;

  -- məkan balansından ATOMİK endirilmə
  select * into v_acc from public.venue_xp_accounts
  where profile_id = me and venue_id = v_offer.venue_id;
  if v_acc.id is null or v_acc.balance < v_offer.xp_price then
    return query select false, 'INSUFFICIENT'::text, '', '', null;
    return;
  end if;

  update public.venue_xp_accounts
    set balance = balance - v_offer.xp_price
  where id = v_acc.id and balance >= v_offer.xp_price
  returning balance into v_acc.balance;
  if v_acc.balance is null then
    return query select false, 'INSUFFICIENT'::text, '', '', null;
    return;
  end if;

  insert into public.venue_xp_ledger
    (account_id, is_grant, amount, balance_after, note, idempotency_key)
  values (v_acc.id, false, v_offer.xp_price, v_acc.balance,
          'buy_coupon', 'coupon-' || public.ulid());

  v_id := public.ulid();
  v_code := 'QSH-KUP-' || upper(substr(public.ulid(), 21, 8));
  insert into public.user_coupons
    (id, profile_id, offer_id, venue_id, code, status, expires_at, venue_name, label)
  values (v_id, me, v_offer.id, v_offer.venue_id, v_code, 'ACTIVE',
          now() + (v_offer.validity_days || ' days')::interval,
          (select name from public.venues where id = v_offer.venue_id), v_offer.label);

  return query select true, ''::text, v_id, v_code,
    now() + (v_offer.validity_days || ' days')::interval;
end;
$$;

-- ─────────────────────── Rezervasiya ───────────────────────────

create or replace function public.create_reservation(
  p_venue_id text, p_resv_date date, p_resv_time text, p_party int, p_note text,
  p_coupon_id text, p_coupon_code text, p_event_id text)
returns table (ok boolean, error text, id text, qr_code text, share_token text)
language plpgsql security definer set search_path to public, extensions as $$
declare
  me uuid := auth.uid();
  v_venue venues%rowtype;
  v_coupon user_coupons%rowtype;
  v_id text;
begin
  if me is null then raise exception 'NOT_AUTHENTICATED'; end if;
  select * into v_venue from public.venues where id = p_venue_id;
  if v_venue.id is null then
    return query select false, 'NOT_FOUND'::text, '', '', '';
    return;
  end if;
  if p_party is null or p_party <= 0 then
    return query select false, 'BAD_INPUT'::text, '', '', '';
    return;
  end if;

  -- kupon (kod YA id ilə; bir dəfəlik istifadə — atomik)
  if p_coupon_code is not null and btrim(p_coupon_code) <> '' then
    select * into v_coupon from public.user_coupons
    where (code = p_coupon_code or id = p_coupon_id) and profile_id = me;
    if v_coupon.id is null then
      return query select false, 'COUPON_NOT_FOUND'::text, '', '', '';
      return;
    end if;
    if v_coupon.status <> 'ACTIVE' or v_coupon.expires_at <= now() then
      return query select false, 'COUPON_INVALID'::text, '', '', '';
      return;
    end if;
  end if;

  v_id := public.ulid();
  insert into public.reservations
    (id, profile_id, venue_id, event_id, resv_date, resv_time, party, note,
     coupon_id, status, qr_code, share_token, venue_name, venue_image)
  values (v_id, me, p_venue_id, nullif(btrim(coalesce(p_event_id, '')), ''),
          p_resv_date, p_resv_time, p_party, coalesce(p_note, ''),
          v_coupon.id,
          case when v_venue.auto_accept then 'CONFIRMED' else 'PENDING' end,
          'QSH-r-' || public.ulid(), 'shr-' || substr(public.ulid(), 15, 10),
          v_venue.name, v_venue.image);

  if v_coupon.id is not null then
    update public.user_coupons set status = 'USED', used_at = now()
    where id = v_coupon.id and status = 'ACTIVE';
    perform public.push_notification(me, 'COUPON_USED', 'Kupon istifadə olundu',
      '„' || v_coupon.label || '“ kuponu rezervasiyaya tətbiq edildi.');
  end if;

  perform public.push_notification(me, 'RESV_UPDATE', 'Rezervasiya yaradıldı',
    v_venue.name || ' — ' || to_char(p_resv_date, 'DD.MM.YYYY') || ' ' || p_resv_time);

  return query select true, ''::text, v_id,
    (select qr_code from public.reservations where id = v_id),
    (select share_token from public.reservations where id = v_id);
end;
$$;

create or replace function public.confirm_reservation(p_qr_code text)
returns table (ok boolean, error text)
language plpgsql security definer set search_path to public, extensions as $$
declare
  me uuid := auth.uid();
begin
  if me is null then raise exception 'NOT_AUTHENTICATED'; end if;
  update public.reservations r
    set status = 'CONFIRMED'
  from public.venues v
  where r.qr_code = p_qr_code
    and r.venue_id = v.id
    and (v.managed_by = me or public.is_staff())
    and r.status = 'PENDING';
  if not found then
    return query select false, 'NOT_FOUND'::text;
    return;
  end if;
  return query select true, ''::text;
end;
$$;

create or replace function public.use_reservation(p_qr_code text)
returns table (ok boolean, error text)
language plpgsql security definer set search_path to public, extensions as $$
declare
  me uuid := auth.uid();
  v_owner uuid;
begin
  if me is null then raise exception 'NOT_AUTHENTICATED'; end if;

  update public.reservations r
    set status = 'USED'
  from public.venues v
  where r.qr_code = p_qr_code
    and r.venue_id = v.id
    and (v.managed_by = me or public.is_staff())
    and r.status in ('PENDING', 'CONFIRMED')
  returning r.profile_id into v_owner;

  if v_owner is null then
    return query select false, 'NOT_FOUND'::text;
    return;
  end if;

  perform public.push_notification(v_owner, 'RESV_UPDATE', 'Rezervasiya istifadə olundu',
    'Rezervasiyan uğurla tamamlandı — +10 coin!');
  perform public.award_xp(v_owner, 'reservation_use_' ||
    (select id from public.reservations where qr_code = p_qr_code), 10, 'Rezervasiya istifadəsi');
  return query select true, ''::text;
end;
$$;

create or replace function public.cancel_reservation(p_id text) returns boolean
language plpgsql security definer set search_path to public, extensions as $$
begin
  if auth.uid() is null then raise exception 'NOT_AUTHENTICATED'; end if;
  update public.reservations
    set status = 'CANCELLED'
  where id = p_id and profile_id = auth.uid()
    and status in ('PENDING', 'CONFIRMED');
  return true;
end;
$$;

create or replace function public.mark_no_show(p_id text) returns boolean
language plpgsql security definer set search_path to public, extensions as $$
declare
  v_owner uuid;
  v_count int;
begin
  if auth.uid() is null then raise exception 'NOT_AUTHENTICATED'; end if;
  update public.reservations r
    set status = 'NO_SHOW'
  from public.venues v
  where r.id = p_id and r.venue_id = v.id
    and (v.managed_by = auth.uid() or public.is_staff())
    and r.status in ('PENDING', 'CONFIRMED')
  returning r.profile_id into v_owner;

  if v_owner is null then return false; end if;

  -- 3-cü gəlməmə → 7 günlük rezervasiya məhdudiyyəti
  select no_show_count into v_count from public.profiles where id = v_owner;
  if v_count + 1 >= 3 then
    update public.profiles
      set no_show_count = 0, restricted_until = now() + interval '7 days',
          restriction_reason = 'no-show'
    where id = v_owner;
    perform public.push_notification(v_owner, 'ACCOUNT', 'Məhdudiyyət tətbiq olundu',
      '3 dəfə rezervasiyaya gəlmədiyin üçün 7 gün müddətinə rezervasiya məhdudiyyəti tətbiq edildi.');
  else
    update public.profiles set no_show_count = no_show_count + 1 where id = v_owner;
    perform public.push_notification(v_owner, 'RESV_UPDATE', 'Gəlməmə qeyd edildi',
      'Rezervasiyaya gəlməmə qeydə alındı.');
  end if;
  return true;
end;
$$;

create or replace function public.claim_share(p_share_token text) returns boolean
language plpgsql security definer set search_path to public, extensions as $$
declare
  me uuid := auth.uid();
  v_resv reservations%rowtype;
begin
  if me is null then raise exception 'NOT_AUTHENTICATED'; end if;
  select * into v_resv from public.reservations where share_token = p_share_token;
  if v_resv.id is null then raise exception 'NOT_FOUND'; end if;
  if v_resv.profile_id = me then return true; end if;

  insert into public.share_claims (reservation_id, claimed_by)
  values (v_resv.id, me)
  on conflict do nothing;
  return true;
end;
$$;

-- ─────────────────────────── QR ──────────────────────────────

create or replace function public.qr_issue(p_purpose text, p_ref text, p_ttl_s int default 600)
returns jsonb
language plpgsql security definer set search_path to public, extensions as $$
declare
  me uuid := auth.uid();
  v_secret text;
  v_uuid uuid := gen_random_uuid();
  v_ttl int := least(greatest(coalesce(p_ttl_s, 600), 60), 3600);
  v_code text;
begin
  if me is null then raise exception 'NOT_AUTHENTICATED'; end if;
  if p_purpose not in ('ticket', 'coupon') or btrim(coalesce(p_ref, '')) = '' then
    raise exception 'BAD_INPUT';
  end if;
  select secret into v_secret from public.qr_secrets where id = 1;
  if v_secret is null then
    insert into public.qr_secrets (id, secret) values (1, encode(extensions.gen_random_bytes(32), 'hex'))
    on conflict do nothing;
    select secret into v_secret from public.qr_secrets where id = 1;
  end if;

  v_code := lpad((random() * 1000000)::bigint::text, 6, '0');
  insert into public.qr_tokens (profile_id, purpose, ref, code, expires_at, sig)
  values (me, p_purpose, p_ref, v_code, now() + (v_ttl || ' seconds')::interval,
          encode(digest(v_uuid::text || v_secret, 'sha256'), 'hex'));

  return jsonb_build_object(
    'ok', true,
    'token', v_uuid || '.' ||
      encode(digest(v_uuid::text || v_secret, 'sha256'), 'hex'),
    'code', v_code);
end;
$$;

create or replace function public.qr_verify(
  p_token text, p_purpose text, p_ref text default null, p_consume boolean default true)
returns jsonb
language plpgsql security definer set search_path to public, extensions as $$
declare
  me uuid := auth.uid();
  v_secret text;
  v_uuid text;
  v_sig text;
  v_row qr_tokens%rowtype;
  v_name text;
begin
  if me is null then raise exception 'NOT_AUTHENTICATED'; end if;
  select secret into v_secret from public.qr_secrets where id = 1;
  if v_secret is null then
    return jsonb_build_object('ok', false, 'error', 'NO_SECRET');
  end if;

  v_uuid := split_part(coalesce(p_token, ''), '.', 1);
  v_sig := split_part(coalesce(p_token, ''), '.', 2);
  if v_uuid = '' or v_sig = '' then
    return jsonb_build_object('ok', false, 'error', 'BAD_TOKEN');
  end if;
  if encode(digest(v_uuid || v_secret, 'sha256'), 'hex') <> v_sig then
    return jsonb_build_object('ok', false, 'error', 'BAD_SIGNATURE');
  end if;

  select * into v_row from public.qr_tokens
  where id = v_uuid::uuid and purpose = p_purpose;
  if v_row.id is null or v_row.used_at is not null then
    return jsonb_build_object('ok', false, 'error', 'TOKEN_NOT_FOUND');
  end if;
  if v_row.expires_at <= now() then
    return jsonb_build_object('ok', false, 'error', 'TOKEN_EXPIRED');
  end if;
  if p_ref is not null and v_row.ref <> p_ref then
    return jsonb_build_object('ok', false, 'error', 'REF_MISMATCH');
  end if;

  select coalesce(nullif(username, ''), first_name) into v_name
    from public.profiles where id = v_row.profile_id;

  if p_purpose = 'ticket' then
    -- səlahiyyət: tədbirin təşkilatçısı VƏ YA staff
    if not exists (select 1 from public.events e
                   where e.id = v_row.ref and e.host_profile_id = me)
       and not public.is_staff() then
      return jsonb_build_object('ok', false, 'error', 'FORBIDDEN');
    end if;
    update public.event_participants
      set checked_in_at = now()
    where event_id = v_row.ref and profile_id = v_row.profile_id
      and status = 'JOINED' and checked_in_at is null;
    perform public.award_xp(v_row.profile_id, 'checkin_' || v_row.ref, 5,
                            'Tədbirdə iştirak təsdiqi');
    if p_consume then
      update public.qr_tokens set used_at = now() where id = v_row.id;
    end if;
    return jsonb_build_object(
      'ok', true, 'action', 'checkin', 'profile_name', coalesce(v_name, ''),
      'event_title', (select title from public.events where id = v_row.ref),
      'error', '');

  else  -- coupon
    -- səlahiyyət: kuponun sahibi VƏ YA məkan meneceri VƏ YA staff
    if not exists (select 1 from public.user_coupons uc
                   where uc.id = v_row.ref and uc.profile_id = me)
       and not exists (select 1 from public.user_coupons uc
                       join public.venues v on v.id = uc.venue_id
                       where uc.id = v_row.ref and v.managed_by = me)
       and not public.is_staff() then
      return jsonb_build_object('ok', false, 'error', 'FORBIDDEN');
    end if;
    update public.user_coupons
      set status = 'USED', used_at = now()
    where id = v_row.ref and status = 'ACTIVE'
    returning label into v_name;
    if p_consume then
      update public.qr_tokens set used_at = now() where id = v_row.id;
    end if;
    return jsonb_build_object(
      'ok', true, 'action', 'discount', 'profile_name', coalesce(v_name, ''),
      'coupon_label', coalesce(v_name, ''), 'error', '');
  end if;
end;
$$;

-- ─────────────────────── Təmizləmə işləri ───────────────────────

create or replace function public.expire_coupons() returns int
language plpgsql security definer set search_path to public, extensions as $$
declare
  v_count int;
begin
  update public.user_coupons set status = 'EXPIRED'
  where status = 'ACTIVE' and expires_at <= now();
  get diagnostics v_count = row_count;
  return v_count;
end;
$$;

-- İstifadə olunmuş kuponlar 30 gündən sonra silinir (Green Campus).
create or replace function public.purge_used_coupons_30d() returns int
language plpgsql security definer set search_path to public, extensions as $$
declare
  v_count int;
begin
  delete from public.user_coupons
  where status = 'USED' and used_at is not null and used_at < now() - interval '30 days';
  get diagnostics v_count = row_count;
  return v_count;
end;
$$;

-- ─────────────────────── Referral ──────────────────────────

create or replace function public.create_referral_link()
returns table (ok boolean, code text)
language plpgsql security definer set search_path to public, extensions as $$
declare
  me uuid := auth.uid();
  v_code text;
begin
  if me is null then raise exception 'NOT_AUTHENTICATED'; end if;
  v_code := substr(public.ulid(), 15, 8);
  insert into public.referral_links (code, inviter_id) values (v_code, me);
  return query select true, v_code;
end;
$$;

create or replace function public.my_referral_links() returns jsonb
language sql stable security definer set search_path to public, extensions as $$
  select coalesce(jsonb_agg(jsonb_build_object(
    'id', x.id,
    'code', x.code,
    'created_at', to_char(x.created_at, 'YYYY-MM-DD"T"HH24:MI:SS'),
    'claims', x.claims
  ) order by x.created_at desc), '[]'::jsonb)
  from (
    select l.id, l.code, l.created_at,
           coalesce((
             select jsonb_agg(jsonb_build_object(
               'claim_id', c.id,
               'invitee_name', coalesce(nullif(p.username, ''),
                     trim(coalesce(p.first_name, '') || ' ' || coalesce(p.last_name, '')),
                     'İstifadəçi'),
               'status', c.status,
               'claimed_at', to_char(c.claimed_at, 'YYYY-MM-DD"T"HH24:MI:SS'),
               'confirmed_at', case when c.confirmed_at is null then null
                  else to_char(c.confirmed_at, 'YYYY-MM-DD"T"HH24:MI:SS') end
             ) order by c.claimed_at desc)
             from public.referral_claims c
             join public.profiles p on p.id = c.invitee_id
             where c.link_id = l.id
           ), '[]'::jsonb) as claims
    from public.referral_links l
    where l.inviter_id = auth.uid()
  ) x
$$;

create or replace function public.claim_referral(p_code text)
returns table (ok boolean, error text)
language plpgsql security definer set search_path to public, extensions as $$
declare
  me uuid := auth.uid();
  v_link referral_links%rowtype;
begin
  if me is null then raise exception 'NOT_AUTHENTICATED'; end if;
  select * into v_link from public.referral_links
  where code = btrim(coalesce(p_code, ''));
  if v_link.id is null or v_link.inviter_id = me then
    return query select false, 'BAD_CODE'::text;
    return;
  end if;
  insert into public.referral_claims (link_id, inviter_id, invitee_id)
  values (v_link.id, v_link.inviter_id, me)
  on conflict (invitee_id) do nothing;
  if not found then
    return query select false, 'ALREADY_CLAIMED'::text;
    return;
  end if;
  return query select true, ''::text;
end;
$$;

create or replace function public.confirm_referral()
returns table (ok boolean, awarded boolean, invitee_onboarded boolean)
language plpgsql security definer set search_path to public, extensions as $$
declare
  me uuid := auth.uid();
  v_claim referral_claims%rowtype;
begin
  if me is null then raise exception 'NOT_AUTHENTICATED'; end if;
  select * into v_claim from public.referral_claims
  where invitee_id = me and status = 'PENDING';
  if v_claim.id is null then
    return query select true, false, true;
    return;
  end if;

  if not (select onboarded from public.profiles where id = me) then
    return query select true, false, false;
    return;
  end if;

  update public.referral_claims
    set status = 'CONFIRMED', confirmed_at = now()
  where id = v_claim.id;
  perform public.award_xp(v_claim.inviter_id, 'referral_' || me, 30,
                          'Dəvət təsdiqləndi');
  perform public.push_notification(v_claim.inviter_id, 'REFERRAL', 'Dəvət mükafatı',
    'Dəvət etdiyin dost qoşuldu — +30 coin!');
  return query select true, true, true;
end;
$$;

-- ─────────────────── Köhnə invite sistemi (kompatibillik) ───────────────

create or replace function public.create_invite()
returns table (ok boolean, code text)
language plpgsql security definer set search_path to public, extensions as $$
declare
  me uuid := auth.uid();
  v_code text;
begin
  if me is null then raise exception 'NOT_AUTHENTICATED'; end if;
  v_code := 'QSH-INV-' || upper(substr(public.ulid(), 19, 8));
  insert into public.invites (code, inviter_id) values (v_code, me);
  return query select true, v_code;
end;
$$;

create or replace function public.register_invite(p_code text, p_invitee uuid)
returns boolean
language plpgsql security definer set search_path to public, extensions as $$
begin
  if p_code is null or p_invitee is null then raise exception 'BAD_INPUT'; end if;
  update public.invites
    set invitee_id = p_invitee, registered_at = now()
  where code = p_code and invitee_id is null;
  return found;
end;
$$;
