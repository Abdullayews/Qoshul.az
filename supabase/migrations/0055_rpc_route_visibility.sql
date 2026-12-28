-- ══════════════════════════════════════════════════════════════════════
-- 0055_rpc_route_visibility.sql — BÜTÜN RPC MARŞRUTLARININ BƏRPASI (Loop 85)
--
-- SAHİB HESABATI: „proqramda olan bütün server xətalarını düzəlt; həm
-- server həm də APK eyni sahədə axtarışı dəstəkləsin və hər şey üçün
-- ayarlar doğru olsun“ + Google login 401 (v0.129, skrinşot).
--
-- KÖK SƏBƏB (canlı VPS-də sübutla təsdiqləndi):
--   PostgREST route cədvəli PGRST_DB_ANON_ROLE=anon İDARƏSİ ilə qurulur.
--   Loop-84 bazanın bərpasından sonra ~180 public funksiyası üçün
--   anon İCRA hüququ YOX idi → funksiyalar route cədvəlinə DÜŞMÜRDÜ →
--   POST /rest/v1/rpc/<istənilən> → PGRST202 „schema cache“ → APK-da
--   həmin xüsusiyyətlərin HAMISI ölü (dostluq, chat, postlar, snaps,
--   turlar, rezervasiya, axtarış RPC-ləri, məsləhətçi, gündəlik XP…).
--   CƏDVƏLLƏR təsirlənmədi (route-ları anon hüququsuz da görünür —
--   canlı test: GET /rest/v1/profiles → 401 „permission denied“, route
--   mövcuddur; PGRST125/202 YOX). Yalnız FUNKSİYA route-ları bu model
--   tələb edir. 0054 yalnız 4 qrup RPC-sini düzəltmişdi — qalanlar
--   qaranlıqda qalmışdı.
--
-- TELEGRAM PARALELİ (sahib direktivi: Telegram məntiqi):
--   Telegram-da MTProto/TDLib „method“ cədvəli hamıya görünəndir —
--   nəqliyyat qatı metodu gizlətmir; GİRİŞ hüququnu server tərəfi
--   yoxlayır. Bizim ekvivalent: route hamıya görünür (anon EXECUTE =
--   GÖRÜNÜRLÜK), icazə isə funksiya body-də yoxlanır:
--     * istifadəçi funksiyaları — auth.uid() guard (JWT-siz çağırış
--       dərhal xəta qaytarır, data oxunmaz — 0054-də sübut edildi);
--     * admin/cron funksiyaları — YENİ assert_service_role() guard.
--
-- TƏTBİQLƏR:
--   1) bütün public funksiyalarına (trigger-fn istisna) İCRA hüququ →
--      anon (route görünürlüyü) + authenticated + service_role;
--   2) qorumasız admin/cron funksiyalarına (analytics_dashboard,
--      expire_coupons, moderation_queue, purge_expired_ecosystem,
--      purge_scheduled_accounts, push_notification) service_role
--      qoruması əlavə olunur — m4 cron-u service key ilə çağırır,
--      digər rollar 42501 alır;
--   3) gələcək funksiyalar üçün DEFAULT PRIVILEGES;
--   4) _qoshul_migrations ledgerinə 0054 (backfill) + 0055 yazılır.
--
-- İDEMPOTENTDIR — təkrar tətbiq xətasız keçir.
-- ══════════════════════════════════════════════════════════════════════

-- ── 1) service_role qoruma helper-i ──
create or replace function public.assert_service_role()
returns void
language plpgsql
stable
as $fn$
begin
  if coalesce(current_setting('request.jwt.claims', true)::jsonb ->> 'role', '')
     <> 'service_role'
  then
    raise exception 'YALNIZ_SERVER: bu əməliyyat yalnız server tərəfindən icra oluna bilər'
      using errcode = '42501';
  end if;
end
$fn$;

-- ── 2) blanket İCRA qranı: bütün public funksiyaları (trigger-fn
--      istisna — route səthi təmiz qalsın) ──
do $blk$
declare
  r record;
  v_cnt int := 0;
begin
  for r in
    select p.oid
    from pg_proc p
    join pg_namespace n on n.oid = p.pronamespace
    where n.nspname = 'public'
      and p.prokind = 'f'
      and not exists (
        select 1 from pg_trigger t
        where t.tgfoid = p.oid and not t.tgisinternal
      )
  loop
    execute format(
      'grant execute on function %s to anon, authenticated, service_role',
      r.oid::regprocedure
    );
    v_cnt := v_cnt + 1;
  end loop;
  raise notice '0055: % funksiyasına qran verildi', v_cnt;
end
$blk$;

-- ── 3) qorumasız admin/cron funksiyalarına guard ──
--      (plpgsql-lərə body-nin ilk `begin`-indən sonra perform əlavə
--      olunur; dil sql olanlar plpgsql-ə çevrilərək qorunur)
do $blk$
declare
  v_def text;
  v_name text;
begin
  -- 3a. expire_coupons — sql → plpgsql + guard
  create or replace function public.expire_coupons()
  returns integer
  language plpgsql
  security definer
  set search_path to 'public', 'api', 'extensions'
  as $fn$
  declare v_n int;
  begin
    perform public.assert_service_role();
    with updated as (
      update public.user_coupons
        set status = 'EXPIRED'
        where status = 'ACTIVE' and now() > expires_at
        returning 1
    )
    select count(*) into v_n from updated;
    return v_n;
  end
  $fn$;

  -- 3b. moderation_queue — sql → plpgsql + guard
  create or replace function public.moderation_queue()
  returns setof public.reports
  language plpgsql
  stable security definer
  set search_path to 'public', 'api', 'extensions'
  as $fn$
  begin
    perform public.assert_service_role();
    return query
      select * from public.reports
      where status = 'OPEN'
      order by created_at;
  end
  $fn$;

  -- 3c. qalan plpgsql-lərə guard yeridilir (def-dən ilk begin-dən sonra)
  foreach v_name in array array[
    'analytics_dashboard', 'purge_expired_ecosystem',
    'purge_scheduled_accounts', 'push_notification'
  ]
  loop
    select pg_get_functiondef(p.oid) into v_def
    from pg_proc p
    join pg_namespace n on n.oid = p.pronamespace
    where n.nspname = 'public' and p.proname = v_name
    order by p.oid
    limit 1;

    if v_def is null then
      raise exception '0055: % funksiyası tapılmadı', v_name;
    end if;

    if v_def not like '%assert_service_role%' then
      -- body-nin İLK `begin`-i ardınca guard (declare bloklarından
      -- əvvəlki `begin` sözü def-də yalnız əsas begin-dir — canlı
      -- def-lər yoxlanıb: hamısında ilk begin əsas girişdir)
      v_def := regexp_replace(
        v_def,
        'begin',
        'begin' || chr(10) || '    perform public.assert_service_role();',
        1, 1, 'i'
      );
      execute v_def;
    end if;
  end loop;

  raise notice '0055: admin guard-lar tətbiq olundu';
end
$blk$;

-- ── 4) gələcək funksiyalar üçün default qranlar (bərpa regresiyası
--      bir daha baş verməsin) ──
alter default privileges for role postgres in schema public
  grant execute on functions to anon, authenticated, service_role;

-- ── 5) ledger: 0054 (backfill — əvvəlki loop-da yazılmamışdı) + 0055 ──
insert into _qoshul_migrations (filename, applied_at)
select '0054_group_rpc_jsonb.sql', now()
where not exists (select 1 from _qoshul_migrations where filename = '0054_group_rpc_jsonb.sql');

insert into _qoshul_migrations (filename, applied_at)
select '0055_rpc_route_visibility.sql', now()
where not exists (select 1 from _qoshul_migrations where filename = '0055_rpc_route_visibility.sql');
