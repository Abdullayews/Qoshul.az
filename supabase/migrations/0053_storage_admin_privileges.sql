-- Loop 68 (2026-12-21) — STORAGE PRIVİLEGLƏRİNİN DAVAMLILIĞI.
--
-- SİMPTOM: 2026-12-19 02:36–02:41 UTC supabase-storage 13 dəfə ard-arda
--   yenidən başlayıb (crash loop): „permission denied for table migrations“.
-- SƏBƏB: supabase_storage_admin rolu storage.migrations cədvəlini oxuya
--   bilmirdi (cədvələ GRANT verilməyib — 0052-də auth üçün eyni sinif
--   insident idi, supabase_auth_admin). Insident vaxtı GRANT-lar əl ilə
--   verilib — heç bir miqrasiyada qeyd olunmayıb (boş bazadan qurulanda
--   və ya bərpada təkrarlanacaq).
-- HƏLL: supabase_storage_admin-a storage sxemasındakı bütün cədvəl,
--   sequence və funksiyalara GRANT + default privileqlər (gələcəkdə postgres
--   və supabase_admin tərəfindən yaradılan obyektlərə avtomatik).
-- İDEMPOTENTDIR — mövcud obyektlərə yalnız privileglər əlavə edir, heç nə
--   silinmir və ya icazədən məhrum etmir.

-- 1) Mövcud cədvəl və sequence-lər (postgres-owned daxil)
DO $$
DECLARE r record;
BEGIN
  FOR r IN
    SELECT c.relname, c.relkind FROM pg_class c
    JOIN pg_namespace n ON n.oid=c.relnamespace
    WHERE n.nspname='storage' AND c.relkind IN ('r','S')
  LOOP
    IF r.relkind='S' THEN
      EXECUTE format('GRANT ALL ON SEQUENCE storage.%I TO supabase_storage_admin', r.relname);
    ELSE
      EXECUTE format('GRANT ALL ON TABLE storage.%I TO supabase_storage_admin', r.relname);
    END IF;
  END LOOP;
  FOR r IN
    SELECT p.proname, pg_get_function_identity_arguments(p.oid) args
    FROM pg_proc p JOIN pg_namespace n ON n.oid=p.pronamespace
    WHERE n.nspname='storage'
  LOOP
    EXECUTE format('GRANT ALL ON FUNCTION storage.%I(%s) TO supabase_storage_admin', r.proname, r.args);
  END LOOP;
END $$;

-- 2) Sxema səviyyəsi
GRANT USAGE, CREATE ON SCHEMA storage TO supabase_storage_admin;

-- 3) Gələcək obyektlər üçün default privileqlər (hər iki yaradıcı rol)
ALTER DEFAULT PRIVILEGES FOR ROLE postgres IN SCHEMA storage
  GRANT ALL ON TABLES TO supabase_storage_admin;
ALTER DEFAULT PRIVILEGES FOR ROLE postgres IN SCHEMA storage
  GRANT ALL ON SEQUENCES TO supabase_storage_admin;
ALTER DEFAULT PRIVILEGES FOR ROLE postgres IN SCHEMA storage
  GRANT ALL ON FUNCTIONS TO supabase_storage_admin;
ALTER DEFAULT PRIVILEGES FOR ROLE supabase_admin IN SCHEMA storage
  GRANT ALL ON TABLES TO supabase_storage_admin;
ALTER DEFAULT PRIVILEGES FOR ROLE supabase_admin IN SCHEMA storage
  GRANT ALL ON SEQUENCES TO supabase_storage_admin;
ALTER DEFAULT PRIVILEGES FOR ROLE supabase_admin IN SCHEMA storage
  GRANT ALL ON FUNCTIONS TO supabase_storage_admin;
