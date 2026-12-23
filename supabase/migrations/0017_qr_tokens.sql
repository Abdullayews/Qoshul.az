-- ════════════════════════════════════════════════════════════════════════
-- Qoshul.az — 0017: QR KOD SİSTEMİ (bilet check-in + partnyor endirimi)
-- (Loop 33, sahib direktivi 2026-12-04: „XP kartım və ya tədbir biletləri
--  daxilindəki QR kod sistemini sıfırdan, tam işlək vəziyyətdə yığ.
--  Hər istifadəçi/tədbir iştirakı üçün unikal, ŞİFRƏLƏNMİŞ QR token
--  yaradan və skan edildikdə təsdiqləyən (check-in / endirim tətbiqi)
--  API endpoint-ləri qur“)
--
-- Model:
--   qr_issue(p_purpose, p_ref, p_ttl_s)   — İSTİFADƏÇİ öz bileti/kuponu
--     üçün imzalı token alır: „{uuid}.{hmac-sha256}“ + 6 rəqəmli nitq
--     kodu (kamera işləməyəndə oxunur). TTL standart 10 dəqiqədir,
--     hər açılışda təzə token (köhnəsi istifadəsiz qalırsa problem yox).
--   qr_verify(p_token, p_purpose, p_ref, p_consume) — TƏŞKİLATÇI/PARTNYOR
--     skan/nitq kodu ilə təsdiqləyir: HMAC yoxlanır → vaxt/istifadə →
--     səlahiyyət (ticket: təşkilatçı/moderator; coupon: məkanın
--     partnyoru/moderator) → bir dəfəlik istehlak → hərəkət tətbiq olunur
--     (ticket: event_participants.checked_in_at + checkin-/hosting- XP,
--     coupon: user_coupons USED).
--
-- Təhlükəsizlik: imza açarı qr_secrets cədvəlindədir (yalnız funksiyalar
-- oxuyur — RLS enabled, grant yox); token HMAC-sız saxtalaşdırıla bilməz.
-- XP mükafatları award_xp ilə EYNİ açarlarla idempotent yazılır
-- (xp_events unique) — paritet qorunur.
-- ════════════════════════════════════════════════════════════════════════
BEGIN;

CREATE EXTENSION IF NOT EXISTS pgcrypto WITH SCHEMA extensions;

-- ── 1) İmza açarı (yalnız SECURITY DEFINER funksiyalar oxuyur) ──
CREATE TABLE public.qr_secrets (
    id integer NOT NULL,
    secret text NOT NULL,
    CONSTRAINT qr_secrets_pkey PRIMARY KEY (id)
);
INSERT INTO public.qr_secrets (id, secret)
SELECT 1, encode(extensions.gen_random_bytes(32), 'hex')
WHERE NOT EXISTS (SELECT 1 FROM public.qr_secrets WHERE id = 1);
ALTER TABLE public.qr_secrets ENABLE ROW LEVEL SECURITY;
REVOKE ALL ON public.qr_secrets FROM PUBLIC, anon, authenticated;

-- ── 2) Token cədvəli ──
CREATE TABLE public.qr_tokens (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    profile_id uuid NOT NULL,
    purpose text NOT NULL,
    ref text NOT NULL,
    code text NOT NULL,
    issued_at timestamp with time zone DEFAULT now() NOT NULL,
    expires_at timestamp with time zone NOT NULL,
    used_at timestamp with time zone,
    sig text NOT NULL,
    CONSTRAINT qr_tokens_pkey PRIMARY KEY (id),
    CONSTRAINT qr_tokens_profile_fk FOREIGN KEY (profile_id) REFERENCES public.profiles(id) ON DELETE CASCADE,
    CONSTRAINT qr_tokens_purpose_check CHECK ((purpose = ANY (ARRAY['ticket'::text, 'coupon'::text]))),
    CONSTRAINT qr_tokens_code_check CHECK ((code ~ '^[0-9]{6}$'::text))
);
CREATE INDEX qr_tokens_owner_idx ON public.qr_tokens (profile_id, purpose, ref);
CREATE UNIQUE INDEX qr_tokens_active_code_idx ON public.qr_tokens (purpose, code) WHERE used_at IS NULL;
ALTER TABLE public.qr_tokens ENABLE ROW LEVEL SECURITY;
CREATE POLICY qr_tokens_select_own ON public.qr_tokens FOR SELECT TO authenticated
    USING (profile_id = auth.uid());
REVOKE INSERT, UPDATE, DELETE ON public.qr_tokens FROM authenticated;
REVOKE ALL ON public.qr_tokens FROM PUBLIC, anon;
GRANT SELECT ON public.qr_tokens TO authenticated;

-- ── 3) qr_issue — istifadəçi üçün imzalı token + nitq kodu ──
CREATE OR REPLACE FUNCTION public.qr_issue(p_purpose text, p_ref text, p_ttl_s integer DEFAULT 600)
 RETURNS jsonb
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO 'public', 'api', 'extensions'
AS $function$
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
      select 1 from public.events e where e.id = p_ref and e.host_profile_id = me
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
    insert into public.qr_tokens (id, profile_id, purpose, ref, code, expires_at, sig)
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
REVOKE ALL ON FUNCTION public.qr_issue(text, text, integer) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.qr_issue(text, text, integer) TO authenticated;
GRANT EXECUTE ON FUNCTION public.qr_issue(text, text, integer) TO service_role;

-- ── 4) qr_verify — təşkilatçı/partnyor təsdiqi (skan və ya nitq kodu) ──
CREATE OR REPLACE FUNCTION public.qr_verify(p_token text, p_purpose text, p_ref text DEFAULT NULL, p_consume boolean DEFAULT true)
 RETURNS jsonb
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO 'public', 'api', 'extensions'
AS $function$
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
    select host_profile_id into v_host from public.events where id = r.ref;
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
    select coalesce(e.title, '') into v_title from public.events e where e.id = r.ref;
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
REVOKE ALL ON FUNCTION public.qr_verify(text, text, text, boolean) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.qr_verify(text, text, text, boolean) TO authenticated;
GRANT EXECUTE ON FUNCTION public.qr_verify(text, text, text, boolean) TO service_role;

-- ── 5) Yeni bildiriş növləri (QR_CHECKIN, COUPON_USED) ──
ALTER TABLE public.notifications DROP CONSTRAINT IF EXISTS notifications_notif_type_check;
ALTER TABLE public.notifications ADD CONSTRAINT notifications_notif_type_check CHECK (
    notif_type = ANY (ARRAY['MATCH'::text, 'MESSAGE'::text, 'EVENT_JOIN'::text,
    'EVENT_APPROVAL'::text, 'EVENT_REMINDER'::text, 'RESV_UPDATE'::text,
    'RESV_REMINDER'::text, 'LEVEL_UP'::text, 'COUPON_EXPIRING'::text,
    'NEARBY_EVENT'::text, 'MARKETING'::text, 'REFERRAL'::text,
    'QR_CHECKIN'::text, 'COUPON_USED'::text]));
ALTER TABLE public.notification_settings DROP CONSTRAINT IF EXISTS notification_settings_notif_type_check;
ALTER TABLE public.notification_settings ADD CONSTRAINT notification_settings_notif_type_check CHECK (
    notif_type = ANY (ARRAY['MATCH'::text, 'MESSAGE'::text, 'EVENT_JOIN'::text,
    'EVENT_APPROVAL'::text, 'EVENT_REMINDER'::text, 'RESV_UPDATE'::text,
    'RESV_REMINDER'::text, 'LEVEL_UP'::text, 'COUPON_EXPIRING'::text,
    'NEARBY_EVENT'::text, 'MARKETING'::text, 'REFERRAL'::text,
    'QR_CHECKIN'::text, 'COUPON_USED'::text]));

COMMIT;

NOTIFY pgrst, 'reload schema';
