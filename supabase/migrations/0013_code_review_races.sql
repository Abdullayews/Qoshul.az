-- ══════════════════════════════════════════════════════════════════
-- 0013: KOD YOXLAMASI — İKİNCİ (DƏRİN) KEÇİD — PARALELLİK/ATOMİKLİK
-- (Loop 18, 2026-12-01)
--
-- Sahib direktivi: „yenə eynisini et, daha diqqətli və daha uzun düşünüb
-- araşdıraraq“ — birinci keçid (0012) yüğü (Big O) bağladı; bu keçid
-- PARALELLİK nöqteyi-nəzərindən yoxlayır: check-then-act (TOCTOU)
-- yarışları və idempotensiya pozuntuları.
--
-- Tapıntılar (hamısı CANLI təriflərdə — 0009-da):
--   1) join_event: say → yoxla → insert. İki paralel qoşulma hər ikisi
--      say < capacity görür → HƏR İKİSİ yazır → tədbir overbook olur.
--      Düzəliş: events sətri FOR UPDATE — eyni tədbirə qoşulmalar
--      sətir kilidi üzərində SERİYALAŞIR (say → insert atomik olur).
--   2) finish_activity: ledger INSERT idempotensiya açarı ilə, amma
--      `on conflict` YOX → ikinci „bitir“ çağırışı unique_violation =
--      500 XƏTA (şərh „ikinci dəfə yazılmır“ iddia edirdi). Düzəliş:
--      on conflict do nothing + found yoxlaması (təşkilatçı + hər taq).
--   3) spend_venue_xp: klient p_idempotency_key göndərəndə retry (şəbəkə
--      vaxtaşımı) unique_violation = 500. Düzəliş: əvvəlcə eyni açarlı
--      ledger yazısı VARSA qeydə alınmış nəticəni qaytar (replay).
--   4) create_reservation: kupon ACTIVE yoxlaması → rezerv yazısı →
--      kupon USED. İki paralel rezerv EYNİ kuponla hər ikisi ACTIVE
--      görür → kupon İKİDƏFƏ istifadə. Düzəliş: `update ... where
--      status='ACTIVE'` + tapılmadısa exception (bütün funksiya bir
--      transaksiyada olduğundan rezerv yazısı rollback olunur).
-- Miqrasiya ADDİTİVDİR (CREATE OR REPLACE) — ledger qaydası qorunur.
-- ══════════════════════════════════════════════════════════════════

BEGIN;

-- ── 1) join_event: FOR UPDATE (kapasitet yarışı) ────────────────────
CREATE OR REPLACE FUNCTION public.join_event(p_event_id text)
 RETURNS TABLE(ok boolean, error text, awarded_xp boolean)
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO 'public', 'api', 'extensions'
AS $function$
declare
  me uuid := auth.uid(); e record; joined_count int;
begin
  if me is null then raise exception 'NOT_AUTHENTICATED'; end if;
  -- Loop 18: FOR UPDATE — eyni tədbirə paralel qoşulmalar seriyalaşır;
  -- aşağıdakı say→yoxla→insert artıq atomikdir (overbook mümkün deyil)
  select * into e from public.events where id = p_event_id for update;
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
    public.award_xp(me, 'join-' || p_event_id, 10, 'Tədbirə qoşuldu');
end;
$function$
;

REVOKE ALL ON FUNCTION public.join_event(text) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.join_event(text) TO service_role;
GRANT EXECUTE ON FUNCTION public.join_event(text) TO authenticated;

-- ── 2) finish_activity: idempotensiya 500 → səmərəli no-op ──────────
CREATE OR REPLACE FUNCTION public.finish_activity(p_event_id text, p_tagged_ids uuid[])
 RETURNS TABLE(ok boolean, organizer_xp integer, tagged_xp integer)
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO 'public', 'api', 'extensions'
AS $function$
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

  -- idempotent grant: açar = grant-<event_id>
  -- Loop 18: on conflict do nothing — ikinci çağırış 500 YOX, ok=false
  -- (əvvəl unique_violation istisnası klientə 500 gedirdi)
  insert into public.venue_xp_accounts (profile_id, venue_id, balance)
    values (me, e.venue_id, 0)
    on conflict (profile_id, venue_id) do nothing;
  select * into acct from public.venue_xp_accounts
    where profile_id = me and venue_id = e.venue_id;
  insert into public.venue_xp_ledger
    (account_id, is_grant, amount, balance_after, note, idempotency_key)
  values (acct.id, true, 50, acct.balance + 50, 'Təşkilatçı bitirdi',
          'grant-' || p_event_id)
  on conflict (idempotency_key) do nothing;
  if found then
    update public.venue_xp_accounts set balance = balance + 50
      where profile_id = me and venue_id = e.venue_id;
    granted := true;
  else
    return query select false, 0, 0; return;   -- artıq bitirilib (idempotent)
  end if;

  -- taq edilmiş iştirakçılara +25 (L.3 pariteti; onların hesabına)
  if p_tagged_ids is not null and array_length(p_tagged_ids, 1) > 0 then
    foreach me in array p_tagged_ids loop
      continue when me = e.host_profile_id;
      insert into public.venue_xp_accounts (profile_id, venue_id, balance)
        values (me, e.venue_id, 0)
        on conflict (profile_id, venue_id) do nothing;
      select * into acct from public.venue_xp_accounts
        where profile_id = me and venue_id = e.venue_id;
      -- Loop 18: eyni idempotensiya qoruması hər taq üçün
      insert into public.venue_xp_ledger
        (account_id, is_grant, amount, balance_after, note, idempotency_key)
      values (acct.id, true, 25, acct.balance + 25, 'Tədbirdə iştirak etdi',
              'tagged-' || p_event_id || '-' || me::text)
      on conflict (idempotency_key) do nothing;
      if found then
        update public.venue_xp_accounts set balance = balance + 25
          where profile_id = me and venue_id = e.venue_id;
      end if;
    end loop;
  end if;

  return query select granted, 50,
    coalesce(array_length(p_tagged_ids, 1), 0) * 25;
end;
$function$
;

REVOKE ALL ON FUNCTION public.finish_activity(text, uuid[]) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.finish_activity(text, uuid[]) TO service_role;
GRANT EXECUTE ON FUNCTION public.finish_activity(text, uuid[]) TO authenticated;

-- ── 3) spend_venue_xp: klient-açar retry → replay (500 YOX) ──────────
CREATE OR REPLACE FUNCTION public.spend_venue_xp(p_venue_id text, p_xp_amount integer, p_bill_azn numeric, p_note text, p_idempotency_key text)
 RETURNS TABLE(ok boolean, error text, discount numeric, new_balance integer)
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO 'public', 'api', 'extensions'
AS $function$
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
$function$
;

REVOKE ALL ON FUNCTION public.spend_venue_xp(text, integer, numeric, text, text) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.spend_venue_xp(text, integer, numeric, text, text) TO service_role;
GRANT EXECUTE ON FUNCTION public.spend_venue_xp(text, integer, numeric, text, text) TO authenticated;

-- ── 4) create_reservation: kupon təkistifadə yarışı ─────────────────
CREATE OR REPLACE FUNCTION public.create_reservation(p_venue_id text, p_resv_date date, p_resv_time text, p_party integer, p_note text, p_coupon_id text, p_coupon_code text, p_event_id text)
 RETURNS TABLE(ok boolean, error text, id text, qr_code text, share_token text)
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO 'public', 'api', 'extensions'
AS $function$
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

  -- Loop 18: KUPON TƏKİSTİFADƏ YARIŞI — iki paralel rezerv eyni ACTIVE
  -- kuponu keçirib ikisi də istifadə edə bilirdi. Artıq yazı qorunmalı:
  -- `status='ACTIVE'` şərti UPDATE-də yenidən yoxlanılır; tapılmadısa
  -- exception → bütün funksiya (rezerv yazısı da) ROLLBACK olunur.
  if c.id is not null then
    update public.user_coupons
       set status = 'USED', used_at = now()
     where id = c.id and status = 'ACTIVE';
    if not found then
      raise exception 'COUPON_ALREADY_USED';
    end if;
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
  insert into public.notifications (profile_id, notif_type, title, body)
  values (me, 'RESV_UPDATE',
          case when v.auto_accept then 'Rezerv təsdiqləndi' else 'Rezerv gözləyir' end,
          v.name || ' · ' || p_resv_date || ' ' || p_resv_time || ' · ' || p_party ||
          ' nəfər' || case when v.auto_accept then '' else ' — partnyor təsdiqini gözləyir' end);
  return query select true, 'OK'::text, r_id, qr, tok;
end;
$function$
;

REVOKE ALL ON FUNCTION public.create_reservation(text, date, text, integer, text, text, text, text) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.create_reservation(text, date, text, integer, text, text, text, text) TO service_role;
GRANT EXECUTE ON FUNCTION public.create_reservation(text, date, text, integer, text, text, text, text) TO authenticated;

COMMIT;

NOTIFY pgrst, 'reload schema';
