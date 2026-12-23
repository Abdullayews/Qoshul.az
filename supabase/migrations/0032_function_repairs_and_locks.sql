-- ══════════════════════════════════════════════════════════════════════
-- Qoshul.az — 0032: FOUR BROKEN FUNCTIONS REPAIRED, INTERNAL FUNCTIONS LOCKED
--
-- Found on 2026-12-07 by calling every function of the structure clone as a
-- normal signed-in user (scripts/server_hard_test.sh, server_fix_test.sh).
--
-- Repaired (each with its older fn_ wrapper, which calls the same function):
--   1. create_reservation — three defects behind each other; a reservation
--      could not be created:
--      a) the result has a column named `id`, and the body used `id`
--         unqualified in four queries. PostgreSQL cannot tell the result
--         column from the table column and stopped with
--         "column reference "id" is ambiguous" (the defect class that 0030
--         repaired for chat_send);
--      b) without a coupon the record `c` was read before it had a structure
--         ("record "c" is not assigned yet");
--      c) an empty note sent as null hit the NOT NULL constraint of
--         reservations.note (the column's default is '' but a null that is
--         passed explicitly replaces the default).
--   2. create_referral_link — the result has a column named `code`, used
--      unqualified against referral_links.code: same ambiguity. No referral
--      link could be created.
--   3. buy_coupon — two defects; no coupon could be bought:
--      a) the five refusals (unknown offer, automatic-only offer, level
--         locked, no account, not enough balance) selected `null` for the
--         expiry column. PostgreSQL reads that null as text; the declared
--         type is timestamptz, so every refusal ended with
--         "structure of query does not match function result type" instead
--         of the reason;
--      b) the account lookup used the alias `a` for the table while `a` is
--         also the record that receives the row; the query read the empty
--         record and stopped with "record "a" is not assigned yet".
--   4. push_notification — a type the notifications table does not accept
--      raised the check constraint and failed the caller's whole request.
--      The insert is now refused cleanly (false, no row written). The
--      service sends RESV_REMINDER and the functions send fixed types, so
--      nothing that works today changes.
--
-- Locked (EXECUTE removed from the API roles):
--   award_xp             — let a signed-in user add any amount of experience
--                          points to their own profile; the amount came from
--                          the caller.
--   push_notification    — let a signed-in user write a notification with any
--                          title and text to any user.
--   moderation_queue     — listed every open report to every signed-in user.
--   expire_coupons,
--   purge_scheduled_accounts — jobs of the service.
--   chat_ensure_conversation — its migrations (0015, 0020, 0030) revoke it
--                          from the signed-in role, but a wide grant given
--                          later on the server opened it again. chat_open
--                          checks that the caller may enter the conversation
--                          (participant of the event, member of the group, not
--                          blocked) and then calls this function; called
--                          directly it skips those checks and adds the caller
--                          to any event or group conversation.
--   None of these is called by the app. The service calls push_notification,
--   expire_coupons and purge_scheduled_accounts with the service role, which
--   keeps EXECUTE. The functions that call award_xp or push_notification
--   inside run as their owner (SECURITY DEFINER), which a revoke does not
--   affect; the fn_ wrappers of the locked functions run as the caller and
--   are locked with them.
--
-- The whole file runs in one transaction and can be run again safely.
-- ══════════════════════════════════════════════════════════════════════
BEGIN;

-- Same role switch as 0031: the statements need the owner of the functions.
DO $$
BEGIN
    IF current_user <> 'supabase_admin' THEN
        IF pg_has_role('supabase_admin', 'MEMBER') THEN
            PERFORM set_config('role', 'supabase_admin', true);
        ELSE
            RAISE EXCEPTION '0032: the migration role "%" is not a member of supabase_admin; run this file as supabase_admin', current_user;
        END IF;
    END IF;
END $$;

-- 1. create_reservation: every table in the body gets an alias ---------------
CREATE OR REPLACE FUNCTION public.create_reservation(p_venue_id text, p_resv_date date, p_resv_time text, p_party integer, p_note text, p_coupon_id text, p_coupon_code text, p_event_id text)
 RETURNS TABLE(ok boolean, error text, id text, qr_code text, share_token text)
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO 'public', 'api', 'extensions'
AS $function$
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

-- 2. create_referral_link: the table gets an alias ---------------------------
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
    exit when not exists (select 1 from public.referral_links rl where rl.code = v_code);
  end loop;
  insert into public.referral_links (code, inviter_id) values (v_code, me);
  return query select true, v_code;
end;
$function$;

-- 3. buy_coupon: the refusals name the type of every column ------------------
CREATE OR REPLACE FUNCTION public.buy_coupon(p_offer_id text)
 RETURNS TABLE(ok boolean, error text, coupon_id text, coupon_code text, coupon_expires_at timestamp with time zone)
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO 'public', 'api', 'extensions'
AS $function$
declare
  me uuid := auth.uid();
  o record; a record; rank_v int; code_v text; new_bal int;
begin
  if me is null then raise exception 'NOT_AUTHENTICATED'; end if;
  select * into o from public.coupons_offers
    where id = p_offer_id and active;
  if o.id is null then
    return query select false, 'OFFER_NOT_FOUND'::text, null::text, null::text, null::timestamp with time zone; return;
  end if;
  if o.auto_by_level or o.xp_price <= 0 then
    return query select false, 'AUTO_ONLY'::text, null::text, null::text, null::timestamp with time zone; return;
  end if;
  select xp into rank_v from public.profiles where id = me;
  if public.rank_index(rank_v) < o.min_rank_index then
    return query select false, 'LEVEL_LOCKED'::text, null::text, null::text, null::timestamp with time zone; return;
  end if;
  -- the alias differs from the record variable `a`: with the same name the
  -- query read the empty variable and stopped with "record "a" is not assigned yet"
  select ac.id, ac.balance into a
    from public.venue_xp_accounts ac where ac.profile_id = me and ac.venue_id = o.venue_id;
  if a.id is null then
    return query select false, 'NO_ACCOUNT'::text, null::text, null::text, null::timestamp with time zone; return;
  end if;
  if a.balance < o.xp_price then
    -- D-072: yalnız hesabda VAR OLANDAN; kupon diskret alışdır → REDD
    return query select false, 'INSUFFICIENT_BALANCE'::text, null::text, null::text, null::timestamp with time zone; return;
  end if;

  update public.venue_xp_accounts
    set balance = balance - o.xp_price
    where id = a.id and balance >= o.xp_price
    returning balance into new_bal;
  if new_bal is null then
    return query select false, 'INSUFFICIENT_BALANCE'::text, null::text, null::text, null::timestamp with time zone; return;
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
$function$;

-- 4. push_notification: an unknown type is refused, not raised ---------------
CREATE OR REPLACE FUNCTION public.push_notification(p_profile_id uuid, p_type text, p_title text, p_body text)
 RETURNS boolean
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO 'public', 'api', 'extensions'
AS $function$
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
  -- The table's check constraint is the only list of allowed types. A type
  -- outside it is refused here; before, the constraint failed the whole
  -- request of the caller.
  begin
    insert into public.notifications (profile_id, notif_type, title, body)
    values (p_profile_id, p_type, p_title, p_body);
  exception when check_violation then
    return false;
  end;
  return not quiet;
end;
$function$;

-- 5. Internal functions: EXECUTE only for the owner and the service role ------
-- (award_xp, push_notification, moderation_queue, the two job functions, their
-- fn_ wrappers where one exists, and chat_ensure_conversation)
DO $$
DECLARE
  r record;
  n integer := 0;
BEGIN
  FOR r IN
    SELECT p.oid
      FROM pg_proc p
      JOIN pg_namespace nm ON nm.oid = p.pronamespace
     WHERE nm.nspname = 'public'
       AND p.proname IN ('award_xp', 'fn_award_xp',
                         'push_notification', 'fn_push_notification',
                         'moderation_queue', 'fn_moderation_queue',
                         'expire_coupons', 'fn_expire_coupons',
                         'purge_scheduled_accounts', 'fn_purge_scheduled_accounts',
                         'chat_ensure_conversation')
  LOOP
    EXECUTE format('REVOKE ALL ON FUNCTION %s FROM PUBLIC, anon, authenticated', r.oid::regprocedure);
    n := n + 1;
  END LOOP;
  RAISE NOTICE '0032: EXECUTE removed from the API roles on % functions', n;
END $$;

-- PostgREST reads privileges from its schema cache; make it reload now.
NOTIFY pgrst, 'reload schema';

COMMIT;
