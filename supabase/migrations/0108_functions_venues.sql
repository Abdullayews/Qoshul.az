-- ═══════════════════════════════════════════════════════════════════
-- 0108_functions_venues.sql — məkanlar, venue XP, XP kartı.
-- ═══════════════════════════════════════════════════════════════════

create or replace function public.venues_nearby(
  p_lat double precision, p_lng double precision, p_category text, p_limit int)
returns jsonb
language plpgsql stable security definer set search_path to public, extensions as $$
declare
  me uuid := auth.uid();
begin
  return coalesce((
    select jsonb_agg(jsonb_build_object(
      'id', x.id, 'name', x.name, 'category', x.category,
      'address', x.address, 'city', x.city, 'deal', x.deal,
      'image', x.image, 'image_url', x.image_url,
      'price_range', x.price_range,
      'rating', x.rating, 'reviews_count', x.reviews_count,
      'open_from', x.open_from, 'open_to', x.open_to,
      'discount_percent', x.discount_percent,
      'photo_urls', x.photo_urls,
      'distance_m', x.distance_m,
      'lat', x.lat, 'lng', x.lng
    ) order by x.distance_m nulls last, x.rating desc)
    from (
      select v.id, v.name, v.category, v.address, v.city, v.deal, v.image,
             v.image_url, v.price_range, v.rating, v.reviews_count,
             v.open_from, v.open_to, v.discount_percent, v.photo_urls,
             case when p_lat is not null and p_lng is not null then
               extensions.st_distance(v.location,
                 st_setsrid(st_makepoint(p_lng, p_lat), 4326)::extensions.geography)::int
             end as distance_m,
             extensions.st_y(v.location::extensions.geometry) as lat,
             extensions.st_x(v.location::extensions.geometry) as lng
      from public.venues v
      where p_category is null or btrim(p_category) = ''
         or v.category = p_category
         or v.category in (select vc.venue_category
                            from public.venue_category_groups vc
                            where vc.group_title = p_category)
      order by 16 nulls last, v.rating desc
      limit least(greatest(coalesce(p_limit, 20), 1), 50)
    ) x
  ), '[]'::jsonb);
end;
$$;

create or replace function public.add_venue_review(p_venue_id text, p_stars int, p_body text)
returns boolean
language plpgsql security definer set search_path to public, extensions as $$
declare
  me uuid := auth.uid();
begin
  if me is null then raise exception 'NOT_AUTHENTICATED'; end if;
  if p_stars not between 1 and 5 then raise exception 'BAD_INPUT'; end if;
  if not exists (select 1 from public.venues where id = p_venue_id) then
    raise exception 'NOT_FOUND';
  end if;
  insert into public.venue_reviews (venue_id, author_id, stars, text)
  values (p_venue_id, me, p_stars, coalesce(p_body, ''))
  on conflict do nothing;
  return true;
end;
$$;

-- ─────────────── Venue XP (məkan qəpikləri) ────────────────

-- Daxili: idempotent məkan XP köçürməsi (grant).
create or replace function public.grant_venue_xp_internal(
  p_profile_id uuid, p_venue_id text, p_amount int, p_note text, p_idempotency_key text)
returns boolean
language plpgsql security definer set search_path to public, extensions as $$
declare
  v_acc text;
  v_balance int;
begin
  if p_amount <= 0 then return false; end if;
  if exists (select 1 from public.venue_xp_ledger where idempotency_key = p_idempotency_key) then
    return false;
  end if;

  insert into public.venue_xp_accounts (profile_id, venue_id, balance)
  values (p_profile_id, p_venue_id, 0)
  on conflict (profile_id, venue_id) do nothing;

  select id, balance into v_acc, v_balance
    from public.venue_xp_accounts
    where profile_id = p_profile_id and venue_id = p_venue_id;

  insert into public.venue_xp_ledger
    (account_id, is_grant, amount, balance_after, note, idempotency_key)
  values (v_acc, true, p_amount, v_balance + p_amount, p_note, p_idempotency_key)
  on conflict (idempotency_key) do nothing;

  if not found then return false; end if;

  update public.venue_xp_accounts set balance = balance + p_amount where id = v_acc;
  return true;
end;
$$;

-- Service-only: M4 / admin API köçürməsi.
create or replace function public.grant_venue_xp(
  p_venue_id text, p_amount int, p_note text)
returns table (ok boolean, new_balance int)
language plpgsql security definer set search_path to public, extensions as $$
declare
  me uuid := auth.uid();
  v_acc text;
begin
  if me is null then raise exception 'NOT_AUTHENTICATED'; end if;
  select id into v_acc from public.venue_xp_accounts
  where profile_id = me and venue_id = p_venue_id;
  if v_acc is null then
    insert into public.venue_xp_accounts (profile_id, venue_id, balance)
    values (me, p_venue_id, 0)
    on conflict (profile_id, venue_id) do nothing;
    select id into v_acc from public.venue_xp_accounts
    where profile_id = me and venue_id = p_venue_id;
  end if;
  perform public.grant_venue_xp_internal(
    me, p_venue_id, p_amount, coalesce(p_note, 'grant'),
    'grant-' || public.ulid());
  return query select true, (select balance from public.venue_xp_accounts where id = v_acc);
end;
$$;

create or replace function public.preview_spend(
  p_venue_id text, p_xp_amount int, p_bill_azn int)
returns table (ok boolean, error text, discount int, cap int)
language plpgsql security definer set search_path to public, extensions as $$
declare
  me uuid := auth.uid();
  v venues%rowtype;
  v_balance int;
  v_discount int;
  v_cap int;
begin
  if me is null then raise exception 'NOT_AUTHENTICATED'; end if;
  select * into v from public.venues where id = p_venue_id;
  if v.id is null then
    return query select false, 'NOT_FOUND'::text, 0, 0;
    return;
  end if;
  if coalesce(p_bill_azn, 0) < v.min_bill_azn then
    return query select false, 'BILL_TOO_SMALL'::text, 0, 0;
    return;
  end if;
  select coalesce(balance, 0) into v_balance from public.venue_xp_accounts
  where profile_id = me and venue_id = p_venue_id;
  if coalesce(p_xp_amount, 0) > coalesce(v_balance, 0) then
    return query select false, 'INSUFFICIENT'::text, 0, 0;
    return;
  end if;
  v_cap := (p_bill_azn * v.max_discount_percent) / 100;
  v_discount := least(p_xp_amount / v.xp_per_azn, v_cap);
  return query select true, ''::text, v_discount, v_cap;
end;
$$;

create or replace function public.spend_venue_xp(
  p_venue_id text, p_xp_amount int, p_bill_azn int, p_note text, p_idempotency_key text)
returns table (ok boolean, error text, discount int, new_balance int)
language plpgsql security definer set search_path to public, extensions as $$
declare
  me uuid := auth.uid();
  v venues%rowtype;
  v_acc text;
  v_balance int;
  v_discount int;
  v_cap int;
begin
  if me is null then raise exception 'NOT_AUTHENTICATED'; end if;

  -- replay qoruması: eyni idempotency açarı → ƏVVƏLKİ nəticə
  -- (endirim deterministik şəkildə yenidən hesablanır: XP → AZN)
  select l.amount / v2.xp_per_azn, l.balance_after
    into v_discount, v_balance
  from public.venue_xp_ledger l
  join public.venue_xp_accounts a on a.id = l.account_id
  join public.venues v2 on v2.id = a.venue_id
  where l.idempotency_key = coalesce(p_idempotency_key, public.ulid())
  limit 1;
  if v_balance is not null then
    return query select true, ''::text, v_discount, v_balance;
    return;
  end if;

  select * into v from public.venues where id = p_venue_id;
  if v.id is null then
    return query select false, 'NOT_FOUND'::text, 0, 0;
    return;
  end if;
  if coalesce(p_bill_azn, 0) < v.min_bill_azn then
    return query select false, 'BILL_TOO_SMALL'::text, 0, 0;
    return;
  end if;
  if p_xp_amount is null or p_xp_amount <= 0 then
    return query select false, 'BAD_INPUT'::text, 0, 0;
    return;
  end if;

  select id into v_acc from public.venue_xp_accounts
  where profile_id = me and venue_id = p_venue_id;
  if v_acc is null then
    return query select false, 'INSUFFICIENT'::text, 0, 0;
    return;
  end if;

  v_cap := (p_bill_azn * v.max_discount_percent) / 100;
  v_discount := least(p_xp_amount / v.xp_per_azn, v_cap);

  -- ATOMİK endirilmə: balans kifayət etməsə — heç nə dəyişmir
  update public.venue_xp_accounts
    set balance = balance - p_xp_amount
  where id = v_acc and balance >= p_xp_amount
  returning balance into v_balance;
  if v_balance is null then
    return query select false, 'INSUFFICIENT'::text, 0, 0;
    return;
  end if;

  insert into public.venue_xp_ledger
    (account_id, is_grant, amount, balance_after, note, idempotency_key)
  values (v_acc, false, p_xp_amount, v_balance,
          coalesce(p_note, ''), coalesce(p_idempotency_key, public.ulid()));

  return query select true, ''::text, v_discount, v_balance;
end;
$$;

-- ───────────────────── XP kartı (60 s) ──────────────────────────

create or replace function public.issue_xp_card_nonce(p_venue_id text)
returns table (ok boolean, nonce text, fallback_code text, expires_at timestamptz)
language plpgsql security definer set search_path to public, extensions as $$
declare
  me uuid := auth.uid();
  v_nonce text := 'QSHUL-XP-' || public.ulid();
  v_code text;
  v_digits text;
begin
  if me is null then raise exception 'NOT_AUTHENTICATED'; end if;
  v_digits := lpad((random() * 1000000)::bigint::text, 6, '0');
  v_code := 'QSHUL-XP-' || v_digits || '-' ||
            lpad(((v_digits::bigint) % 97)::text, 2, '0');
  insert into public.xp_card_nonces (nonce, profile_id, venue_id, fallback_code, expires_at)
  values (v_nonce, me, p_venue_id, v_code, now() + interval '60 seconds');
  return query select true, v_nonce, v_code, now() + interval '60 seconds';
end;
$$;

create or replace function public.consume_xp_card_nonce(p_nonce text)
returns table (ok boolean, error text, new_balance int)
language plpgsql security definer set search_path to public, extensions as $$
declare
  me uuid := auth.uid();
  v venue_xp_accounts%rowtype;
begin
  if me is null then raise exception 'NOT_AUTHENTICATED'; end if;
  update public.xp_card_nonces
    set used_at = now()
  where nonce = p_nonce and profile_id = me
    and used_at is null and expires_at > now()
  returning venue_id into v.venue_id;
  if v.venue_id is null then
    return query select false, 'INVALID_NONCE'::text, 0;
    return;
  end if;
  select * into v from public.venue_xp_accounts
  where profile_id = me and venue_id = v.venue_id;
  return query select true, ''::text, coalesce(v.balance, 0);
end;
$$;
