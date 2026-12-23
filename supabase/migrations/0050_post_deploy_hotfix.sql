-- 0050_post_deploy_hotfix.sql — Loop 61 istehsalat deploy tapıntıları
-- (2026-12-18, 89.168.117.146 üzərində canlı tətbiq zamanı aşkarlandı).
--
-- Tapıntı 1: 0047 app_content üçün əvvəlki REVOKE ALL + INVOKER
-- load_app_content() kombinasiyası authenticated/anon üçün „permission
-- denied“ verirdi → 0047-də artıq GRANT SELECT var (düzəldilib);
-- bu fayl təkrar tətbiqlər üçün zəmanət verir.
--
-- Tapıntı 2: sahibin paralel xəttindəki 0048_taxonomy_server +
-- 0049_taxonomy_rls_fix (taxonomy() funksiyası) anon/aauthenticated
-- üçün GRANT EXECUTE almamışdı → PostgREST HTTP çağırışı 42501
-- „permission denied for function taxonomy“ verirdi.
--
-- Hər ikisi idempotent GRANT-lardır — mövcud icazələri üst-üstə
-- yazır, heç bir dataya toxunmur.

-- app_content: oxu hamıya (load_app_content INVOKER olduğundan şərtlidir)
GRANT SELECT ON public.app_content TO anon, authenticated;

-- taxonomy(): sahibin xəttinin funksiyası — PostgREST anon/authenticated
-- üçün icra hüququ (0049 SECURITY DEFINER düzəlişinin tamamlayıcısı)
-- Guard: no migration creates taxonomy(), so a fresh install must not fail here.
DO $$ BEGIN
  IF to_regprocedure('public.taxonomy()') IS NOT NULL THEN
    GRANT EXECUTE ON FUNCTION public.taxonomy() TO anon, authenticated;
  END IF;
END $$;
