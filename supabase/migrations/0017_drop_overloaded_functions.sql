-- ═══════════════════════════════════════════════════════════════════════════
-- 0017 — PGRST203 overload təmizliyi (D-188, 2026-11-28)
--
-- SƏBƏB (canlı bug, sahib hesabatı): Google girişindən dərhal sonra
-- „Sinxronizasiya xətası — dəyişikliklər geri alındı (Could not choose
-- the best candidate function between: public.fn_save_profile(p_f…)".
--
-- KÖK SƏBƏB: `create or replace` YALNIZ eyni signature olanda əvəz edir.
-- 0016 fn_save_profile-a p_cover_image_key (20-ci parametr) əlavə etdiyi
-- üçün 0015-in 19-parametrli versiyası qalib, İKİSİ də PostgREST-də
-- overload kimi görünür. PostgREST overload-lı funksiyalarda adla
-- çağırışda (jsonb params) „best candidate“ seçə bilmir → PGRST203 →
-- login sonrası ilk SaveProfileIntent (onboarding auto-save / profil
-- redaktəsi) UĞURSUZ → optimistic rollback → istifadəçi sinxronizasiya
-- xətası görür. Mənbə: supabase discussion #4172, guardlayer.io
-- (PGRST203) — həlli: köhnə overload DROP + reload schema.
--
-- EYNİ xəta 3 funksiyada var idi (canlı DB-də sübut):
--   fn_save_profile        — 19-param (0015) + 20-param (0016)
--   fn_create_reservation  — 7-param (0002) + 8-param (0004, p_coupon_code)
--   fn_send_message        — (0002 sıralaması) + (0007 p_kind/p_body
--                            default-null sıralaması)
-- Klient (MapEvent.kt) hamısını YENİ signature ilə çağırır → köhnələr
-- lazımsızdır, DROP təhlükəsizdir.
--
-- QAYDA (guardlayer.io): DROP permission-ları da atır → 0001-dəki
-- grant/revoke sətirləri burada təkrar bərpa olunur; sonda
-- `notify pgrst, 'reload schema'` — PostgREST keşini yenidən qurur.
-- ═══════════════════════════════════════════════════════════════════════════

-- ── 1. fn_save_profile: 19-parametrli köhnə overload-u DROP et ────────────
-- (0015-in sonuncu versiyası; 0016-nın 20-param p_cover_image_key-li
-- versiyası QALIR — klient onu çağırır)
drop function if exists public.fn_save_profile(
  text, text, date, text, text, integer, text, text, text, text,
  jsonb, jsonb, jsonb, jsonb, text, text, boolean, boolean, jsonb
);

-- ── 2. fn_create_reservation: 7-parametrli (0002) köhnəsi DROP ────────────
-- (klient 0004-ün p_coupon_code-lu 8-param versiyasını çağırır)
drop function if exists public.fn_create_reservation(
  text, date, text, integer, text, text, text
);

-- ── 3. fn_send_message: 0002 sıralaması (p_body 2-ci, 4-param) DROP ──────
-- (klient 0007 sıralaması ilə çağırır: p_kind, p_event_id, p_recipient_id, p_body)
drop function if exists public.fn_send_message(
  text, text, text, uuid
);

-- ── 4. Permission bərpası (DROP defaultları qaytarır — 0001 pariteti) ────
-- 0001-də bütün fn_* funksiyaları: revoke anon, grant authenticated.
revoke execute on function public.fn_save_profile(
  text, text, date, text, text, integer, text, text, text, text,
  jsonb, jsonb, jsonb, jsonb, text, text, boolean, boolean, jsonb, text
) from anon;
grant execute on function public.fn_save_profile(
  text, text, date, text, text, integer, text, text, text, text,
  jsonb, jsonb, jsonb, jsonb, text, text, boolean, boolean, jsonb, text
) to authenticated;

revoke execute on function public.fn_create_reservation(
  text, date, text, integer, text, text, text, text
) from anon;
grant execute on function public.fn_create_reservation(
  text, date, text, integer, text, text, text, text
) to authenticated;

revoke execute on function public.fn_send_message(
  text, text, uuid, text
) from anon;
grant execute on function public.fn_send_message(
  text, text, uuid, text
) to authenticated;

-- ── 5. PostgREST keşini yenidən qur (PGRST203 dərhal yox olur) ────────────
notify pgrst, 'reload schema';

-- ── 6. Qoruyucu assert: public-da fn_* overload QALMAMALIDIR ─────────────
do $$
declare
  dup text;
begin
  select string_agg(p.proname, ', ') into dup
  from pg_proc p
  join pg_namespace n on n.oid = p.pronamespace
  where n.nspname = 'public'
    and p.proname like 'fn\_%' escape '\'
  group by p.proname
  having count(*) > 1;
  if dup is not null then
    raise exception '0017 assert: hələ də overload var: %', dup;
  end if;
end $$;
