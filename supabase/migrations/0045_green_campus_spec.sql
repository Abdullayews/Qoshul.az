-- ══ 0045: Green Campus spec uyğunluq (2026-12-12) ══
-- §5.3 qrup adı: A–Z, 0–9, _ və - (3–32) — client (ChatsScreen) ilə EYNİ regex.
-- §6.3/§9.5: UI dili sütunu (AZ/RU/EN; seçim Ayarlar → Dil).
-- §8.2: e-poçt təsdiqi mükafatı +5 Coin (bir dəfə) — auth trigger (telefon SİL).
-- §8.4: işlənmiş kupon 30 gün retention; mövcud kuponlara məkan adı/etiket backfill.

-- ── §5.3: groups.username formatı — A-Z, 0-9, _ və - ──
ALTER TABLE public.groups DROP CONSTRAINT IF EXISTS groups_username_format;
ALTER TABLE public.groups ADD CONSTRAINT groups_username_format
  CHECK (username ~ '^[A-Za-z0-9_-]{3,32}$'::text);
CREATE UNIQUE INDEX IF NOT EXISTS groups_username_lc_uniq
  ON public.groups (lower(username));

-- §5.3: create_group — server tərəfli validasiya (client ilə eyni qayda):
CREATE OR REPLACE FUNCTION create_group(p_username text, p_name text, p_bio text, p_city text)
RETURNS TABLE(ok boolean, error text, group_id text)
LANGUAGE plpgsql SECURITY DEFINER SET search_path = 'public', 'extensions'
AS $$
declare me uuid := auth.uid(); v_username text; v_name text; v_bio text; v_id text;
begin
  if me is null then
    return query select false, 'NOT_AUTHENTICATED'::text, null::text; return;
  end if;
  v_username := btrim(coalesce(p_username, ''));
  if v_username !~ '^[A-Za-z0-9_-]{3,32}$' then
    return query select false, 'Qrup adı 3-32 simvol: A-Z, 0-9, _ və - olmalıdır'::text, null::text; return;
  end if;
  v_name := btrim(coalesce(p_name, ''));
  if char_length(v_name) < 3 or char_length(v_name) > 60 then
    return query select false, 'Görünən ad 3-60 simvol olmalıdır'::text, null::text; return;
  end if;
  v_bio := btrim(coalesce(p_bio, ''));
  if char_length(v_bio) > 500 then
    return query select false, 'Haqqında ən çox 500 simvol'::text, null::text; return;
  end if;
  if not exists (select 1 from public.profiles where id = me and onboarded) then
    return query select false, 'Öncə profili tamamla'::text, null::text; return;
  end if;
  if exists (select 1 from public.groups where lower(username) = lower(v_username)) then
    return query select false, 'Bu qrup adı artıq məşğuldur'::text, null::text; return;
  end if;
  v_id := public.ulid();
  insert into public.groups (id, username, name, bio, city, created_by, member_count)
  values (v_id, v_username, v_name, v_bio, coalesce(p_city, ''), me, 1);
  insert into public.group_members (group_id, profile_id, group_role)
  values (v_id, me, 'owner');
  return query select true, ''::text, v_id;
end;
$$;
REVOKE ALL ON FUNCTION create_group(text, text, text, text) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION create_group(text, text, text, text) TO authenticated, service_role;

-- ── §9.5: UI dili (az/ru/en) — hesabda saxlanılır ──
ALTER TABLE public.profiles ADD COLUMN IF NOT EXISTS ui_lang text NOT NULL DEFAULT 'az';

-- KRİTİK: klient (v0.106.0) save_prefs-ə p_ui_lang GÖNDƏRİR — RPC imzası
-- genişləndirilməlidir, yoxsa PostgREST PGRST202 (funksiya tapılmadı) ilə
-- BÜTÜN prefs save-lər (xəritə görünüşü də) qırılar. DEFAULT NULL =
-- köhnə APK-lar (yalnız 2 parametr göndərən) DAİMİ uyğun gəlir.
CREATE OR REPLACE FUNCTION public.save_prefs(
    p_map_visibility text,
    p_show_distance boolean,
    p_ui_lang text DEFAULT NULL
) RETURNS boolean
LANGUAGE plpgsql SECURITY DEFINER
SET search_path = 'public', 'extensions'
AS $$
declare me uuid := auth.uid();
begin
  if me is null then raise exception 'NOT_AUTHENTICATED'; end if;
  if p_map_visibility is not null and p_map_visibility not in
       ('EVERYONE','FRIENDS','OFF') then
    raise exception 'BAD_VISIBILITY';
  end if;
  if p_ui_lang is not null and p_ui_lang not in ('az','ru','en') then
    raise exception 'BAD_UI_LANG';
  end if;
  update public.profiles set
    map_visibility = coalesce(p_map_visibility, map_visibility),
    show_distance  = coalesce(p_show_distance, show_distance),
    ui_lang        = coalesce(p_ui_lang, ui_lang)
  where id = me;
  return true;
end;
$$;
REVOKE ALL ON FUNCTION public.save_prefs(text, boolean, text) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.save_prefs(text, boolean, text) TO service_role, authenticated;

-- ── §8.2: e-poçt təsdiqi → +5 Coin (bir dəfə; telefon təsdiqi SİL) ──
CREATE OR REPLACE FUNCTION on_email_verified_award() RETURNS trigger
LANGUAGE plpgsql SECURITY DEFINER SET search_path = 'public', 'extensions'
AS $$
begin
  if new.email_confirmed_at is not null and old.email_confirmed_at is null then
    insert into public.xp_events (profile_id, key, amount)
    values (new.id, 'email-verify', 5)
    on conflict (profile_id, key) do nothing;
  end if;
  return new;
end;
$$;
DROP TRIGGER IF EXISTS trg_email_verified_award ON auth.users;
CREATE TRIGGER trg_email_verified_award AFTER UPDATE OF email_confirmed_at ON auth.users
  FOR EACH ROW EXECUTE FUNCTION on_email_verified_award();

-- ── §8.4: mövcud kuponlara məkan adı/etiket backfill (buy_coupon gələcəkdə
--    özü yazacaq; köhnə qeydlər üçün bir dəfəlik backfill) ──
UPDATE public.user_coupons uc
   SET venue_name = coalesce(nullif(uc.venue_name, ''), v.name),
       label      = coalesce(nullif(uc.label, ''), o.label)
  FROM public.venues v, public.coupons_offers o
 WHERE uc.venue_id = v.id AND uc.offer_id = o.id;

-- ── §8.4: işlənmiş kuponlar 30 gün saxlanılır, sonra təmizlənir ──
CREATE INDEX IF NOT EXISTS user_coupons_used_retention_idx
  ON public.user_coupons (used_at) WHERE status = 'USED';
CREATE OR REPLACE FUNCTION purge_used_coupons_30d() RETURNS integer
LANGUAGE plpgsql SECURITY DEFINER SET search_path = 'public', 'extensions'
AS $$
declare deleted integer;
begin
  delete from public.user_coupons
   where status = 'USED' and used_at < now() - interval '30 days';
  GET DIAGNOSTICS deleted = ROW_COUNT;
  return deleted;
end;
$$;
