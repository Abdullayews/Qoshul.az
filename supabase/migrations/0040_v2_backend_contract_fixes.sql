-- ══════════════════════════════════════════════════════════════════════
-- 0040_v2_backend_contract_fixes.sql — BACKEND↔DATABASE UYĞUNSUZLUQ
-- BƏRPASI (istifadəçi hesabatı: „backend və database arasında uyğunsuzluq
-- var, funksiyaların bir çoxu işləmir“)
--
-- TAM AUDİT NƏTİCƏSİ (2026-12-11, canlı uçurdan — 54 RPC + 7 cədvəl,
-- M4 service qatı, Envoy marşrutları):
--   ✓ 48/54 RPC tam işləyir (200 + biznes cavabları)
--   ✗ notes_set → 400/23502: user_notes (0035) üç yeni NOT NULL sütun
--     tələb edir (user_name, user_avatar, expires_at), funksiya isə köhnə
--     sxemə görə yalnız (user_id, text, audience) yazır → „24s qeyd“
--     zolağı (V2 Addım 4) istifadəçilər üçün ÖLÜ idi
--   ✗ notification_settings.notif_type check: app SYSTEM („Sistem“) və
--     TOUR („Tur yeniliyi“) göndərir, DB yalnız ACCOUNT qəbul edirdi
--   ✗ M4 service binary Dec 7-də qurulub (kod Dec 10-dur) — ayrıca
--     yenidən deploy tələb olunur (bu fayl DB tərəfidir)
--   ✗ FCM_SERVICE_ACCOUNT konfiqi yoxdur — push bildirişləri sönmüşdür
--     (DB-ə yazılan in-app bildirişlər işləyir); istifadəçinin Firebase
--     açarı tələb olunur
-- ══════════════════════════════════════════════════════════════════════

-- ── 1) notes_set — user_notes (0035) sxeminə UYĞUNLAŞDIRILIR ──
--    artıq user_name (profildən), user_avatar (photo_urls[0]), expires_at
--    (24 saat — V2 „24s qeyd“ konsepti) yazılır; purge job-u (0035)
--    expires_at-a görə təmizləyir.
create or replace function public.notes_set(p_text text, p_audience text)
    returns boolean
    language plpgsql
    security definer
    set search_path = 'public', 'api', 'extensions'
as $function$
declare
    me uuid := auth.uid();
    v_text text;
    v_audience text;
    v_name text;
    v_avatar text;
begin
    if me is null then raise exception 'NOT_AUTHENTICATED'; end if;
    v_text := btrim(coalesce(p_text, ''));
    -- köhnəlmiş qeydləri təmizlə (aktiv-unique konfliktinin qarşısı)
    delete from public.user_notes
      where user_id = me and (expires_at <= now() or btrim(text) = '');
    if v_text = '' or char_length(v_text) > 60 then
        raise exception 'INVALID_INPUT: note 1-60 simvol';
    end if;
    -- 0040: user_notes sxeminin NOT NULL sütunları (0035-dən drift) —
    -- ad/avatar PROFİLDƏN, müddət 24 saat („24s qeyd“ semantikası)
    select coalesce(nullif(btrim(first_name || ' ' || last_name), ''), 'Qoshul')
      into v_name
      from public.profiles where id = me;
    select coalesce(photo_urls ->> 0, '') into v_avatar
      from public.profiles where id = me;
    v_audience := case when p_audience = 'close_friends' then 'close_friends'
                       else 'friends' end;
    delete from public.user_notes where user_id = me;
    insert into public.user_notes (user_id, user_name, user_avatar, text, audience, expires_at)
    values (me, coalesce(v_name, 'Qoshul'), coalesce(v_avatar, ''), v_text,
            v_audience, now() + interval '24 hours');
    return true;
end;
$function$;
revoke all on function public.notes_set(text, text) from public, anon;
grant execute on function public.notes_set(text, text) to service_role, authenticated;

-- ── 2) notification_settings.notif_type — app enum-u ilə uzlaşdırılır ──
--    app (Domain.kt NotifType): ... MARKETING, SYSTEM („Sistem“ — Loop 29),
--    TOUR („Tur yeniliyi“ — Loop 30). DB check-da bunlar YOX idi →
--    SYSTEM/TOUR toggle keçəndə 400 check pozuntusu.
alter table public.notification_settings
    drop constraint if exists notification_settings_notif_type_check;
alter table public.notification_settings
    add constraint notification_settings_notif_type_check
    check (notif_type in (
        'MATCH', 'MESSAGE', 'EVENT_JOIN', 'EVENT_APPROVAL', 'EVENT_REMINDER',
        'RESV_UPDATE', 'RESV_REMINDER', 'LEVEL_UP', 'COUPON_EXPIRING',
        'NEARBY_EVENT', 'MARKETING', 'REFERRAL', 'QR_CHECKIN', 'COUPON_USED',
        'ACCOUNT', 'SYSTEM', 'TOUR'
    ));
