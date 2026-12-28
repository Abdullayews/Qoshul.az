-- ══════════════════════════════════════════════════════════════════════
-- 0057_contract_defaults.sql — APK açar dəsti ilə DEFAULT uyğunluğu (Loop 85)
--
-- KÖK: canlı create_reservation / spend_venue_xp / report funksiyaları
-- APK-nın GÖNDƏRMƏDİYİ parametrləri (p_coupon_id, p_event_id,
-- p_idempotency_key, p_target_event_id, p_target_venue_id) DEFAULTSUZ
-- tələb edir → PostgREST açar dəsti üstə-üstə düşmür → PGRST202 →
-- proqramda rezervasiya, XP sərfi və şikayət axınları ÖLÜ.
--
-- HƏLL: həmin parametrlərə DEFAULT NULL ver (PostgREST default-lu
-- parametrləri optional qəbul edir — qr_issue/qr_verify/venues_nearby
-- canlıda artıq bu model ilə işləyir). Gövdə DƏYİŞMİR.
--
-- İDEMPOTENTDİR.
-- ══════════════════════════════════════════════════════════════════════

-- ── 1) create_reservation: p_coupon_id + p_event_id → DEFAULT NULL ──
create or replace function public.create_reservation(
    p_venue_id text, p_resv_date date, p_resv_time text, p_party integer,
    p_note text, p_coupon_id text default null, p_coupon_code text default null,
    p_event_id text default null)
returns table(ok boolean, error text, id text, qr_code text, share_token text)
language plpgsql
security definer
set search_path to 'public', 'api', 'extensions'
as $function$
declare
  me uuid := auth.uid();
  v record; c record; r_id text; qr text; tok text; status_v text;
  coupon_v text;
begin
  if me is null then raise exception 'NOT_AUTHENTICATED'; end if;
  if p_party <= 0 then raise exception 'INVALID_INPUT'; end if;
  if exists (select 1 from public.profiles pr
             where pr.id = me and pr.restricted_until is not null and pr.restricted_until > now()) then
    return query select false, 'RESTRICTED'::text, null, null, null; return;
  end if;
  select * into v from public.venues ve where ve.id = p_venue_id;
  if v.id is null then
    return query select false, 'OFFER_NOT_FOUND'::text, null, null, null; return;
  end if;
  -- A coupon is read only when one was asked for: the record `c` has no
  -- structure before its first SELECT INTO, and reading it earlier stops the
  -- function with "record "c" is not assigned yet".
  if p_coupon_id is null and p_coupon_code is not null then
    -- F6 körpüsü: kod ilə axtarış (M1 klienti kod göndərir)
    select * into c from public.user_coupons uc
      where uc.code = p_coupon_code and uc.profile_id = me and uc.venue_id = p_venue_id;
  elsif p_coupon_id is not null then
    select * into c from public.user_coupons uc
      where uc.id = p_coupon_id and uc.profile_id = me and uc.venue_id = p_venue_id;
  end if;
  if p_coupon_id is not null or p_coupon_code is not null then
    if c.id is null or c.status <> 'ACTIVE' or now() > c.expires_at then
      return query select false, 'INVALID_INPUT'::text, null, null, null; return;
    end if;

    -- Loop 18: KUPON TƏKİSTİFADƏ YARIŞI — iki paralel rezerv eyni ACTIVE
    -- kuponu keçirib ikisi də istifadə edə bilirdi. Artıq yazı qorunmalı:
    -- `status='ACTIVE'` şərti UPDATE-də yenidən yoxlanılır; tapılmadısa
    -- exception → bütün funksiya (rezerv yazısı da) ROLLBACK olunur.
    update public.user_coupons uc
       set status = 'USED', used_at = now()
     where uc.id = c.id and uc.status = 'ACTIVE';
    if not found then
      raise exception 'COUPON_ALREADY_USED';
    end if;
    coupon_v := c.id;
  end if;

  status_v := case when v.auto_accept then 'CONFIRMED' else 'PENDING' end;
  r_id := public.ulid();
  qr := 'QSH-r-' || substr(public.ulid(), 1, 12);      -- N1: server-generated
  tok := 'shr-' || substr(public.ulid(), 1, 12);       -- N8: paylaşma tokeni
  insert into public.reservations (
    id, profile_id, venue_id, event_id, resv_date, resv_time, party, note,
    coupon_id, status, qr_code, share_token)
  values (r_id, me, p_venue_id, p_event_id, p_resv_date, p_resv_time, p_party,
          coalesce(p_note, ''), coupon_v, status_v, qr, tok);
  insert into public.notifications (profile_id, notif_type, title, body)
  values (me, 'RESV_UPDATE',
          case when v.auto_accept then 'Rezerv təsdiqləndi' else 'Rezerv gözləyir' end,
          v.name || ' · ' || p_resv_date || ' ' || p_resv_time || ' · ' || p_party ||
          ' nəfər' || case when v.auto_accept then '' else ' — partnyor təsdiqini gözləyir' end);
  return query select true, 'OK'::text, r_id, qr, tok;
end;
$function$;

-- ── 2) spend_venue_xp: p_idempotency_key → DEFAULT NULL ──
-- (gövdə özü coalesce(null→ulid) edir — Loop 18 replay qoruması qalır)
create or replace function public.spend_venue_xp(
    p_venue_id text, p_xp_amount integer, p_bill_azn numeric, p_note text,
    p_idempotency_key text default null)
returns table(ok boolean, error text, discount numeric, new_balance integer)
language plpgsql
security definer
set search_path to 'public', 'api', 'extensions'
as $function$
declare
  me uuid := auth.uid();
  acct_id text; new_bal int; replay_bal int;
  p record;
  key text := coalesce(p_idempotency_key, 'spend-' || public.ulid());
begin
  if me is null then raise exception 'NOT_AUTHENTICATED'; end if;
  p := public.preview_spend(p_venue_id, p_xp_amount, p_bill_azn);
  if not p.ok then
    return query select false, p.error, 0::numeric, 0; return;
  end if;

  -- Loop 18: İDEMPOTENT REPLAY — klient eyni p_idempotency_key ilə retry
  -- edəndə (vaxtaşımından sonra) əvvəl unique_violation = 500 gedirdi;
  -- indi qeydə alınmış nəticə qayıdır (double-spend YOX, xəta da YOX).
  select l.balance_after into replay_bal
    from public.venue_xp_ledger l
    join public.venue_xp_accounts a on a.id = l.account_id
   where l.idempotency_key = key and a.profile_id = me
     and a.venue_id = p_venue_id
   limit 1;
  if replay_bal is not null then
    return query select true, 'OK'::text, p.discount, replay_bal;
    return;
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
$function$;

-- ── 3) report: p_target_event_id + p_target_venue_id → DEFAULT NULL ──
create or replace function public.report(
    p_target_type text, p_reason text, p_target_profile_id uuid default null,
    p_target_event_id text default null, p_target_venue_id text default null,
    p_note text default null)
returns table(ok boolean, auto_restricted boolean)
language plpgsql
security definer
set search_path to 'public', 'api', 'extensions'
as $function$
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
$function$;

-- ── 4) ledger ──
insert into _qoshul_migrations (filename, applied_at)
select '0057_contract_defaults.sql', now()
where not exists (select 1 from _qoshul_migrations where filename = '0057_contract_defaults.sql');
