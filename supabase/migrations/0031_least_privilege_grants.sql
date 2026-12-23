-- ══════════════════════════════════════════════════════════════════════
-- Qoshul.az — 0031: LEAST-PRIVILEGE GRANTS (ledger SEC-004, SEC-005, DB-001)
--
-- State before this file (measured on the server on 2026-12-07):
--   * anon, authenticated and service_role all hold SELECT, INSERT, UPDATE,
--     DELETE and TRUNCATE on every table in `public` (arwdDxtm);
--   * anon can execute every function in `public`, including the
--     SECURITY DEFINER ones;
--   * a table or function created later in `public` receives the same wide
--     grants automatically (default privileges);
--   * the two `covers` storage policies that 0019 describes (select and
--     delete of the user's own folder) do not exist, although 0019 is
--     recorded as applied.
-- Row-level security was therefore the only barrier. One missing or wrong
-- policy would have exposed or changed data without going through a function.
--
-- State after this file:
--   * anon, authenticated: SELECT on tables and views only; no sequences.
--     The app never writes a table directly: it reads with postgrest.from(...)
--     and sends every write through an RPC (scripts/app_db_contract.py).
--     The RPC functions run as their owner and keep full access.
--   * anon: no function in `public` is executable. Signing in and signing up
--     are handled by the Auth service, not by these functions.
--   * authenticated: keeps EXECUTE on every function, including the older
--     fn_* names, because app builds installed before the rename still call
--     them. Removing those functions is a separate decision.
--   * service_role: full access, as on the server. The server got it through
--     grants given by hand; the statements below state it, so that a database
--     built from these files alone ends in the same state.
--   * default privileges: a table created later gives SELECT to authenticated
--     and full access to service_role; a function created later gives EXECUTE
--     to authenticated and service_role. Nothing is granted to anon unless a
--     migration says so explicitly.
--   * storage: `covers_select_own` and `covers_delete_own` exist.
--
-- The whole file runs in one transaction and can be run again safely.
-- ══════════════════════════════════════════════════════════════════════
BEGIN;

-- The statements below change privileges of objects owned by supabase_admin
-- (43 of the 45 tables, 135 of the 144 functions, storage.objects) and of
-- objects owned by postgres (the rest). The migration runner connects as
-- `postgres`; on the server that role is a member of supabase_admin. A role
-- switch made with set_config(..., true) lasts until the end of this
-- transaction. On a database where the runner is not a member the file stops
-- here with a clear message instead of leaving half of the work done.
DO $$
BEGIN
    IF current_user <> 'supabase_admin' THEN
        IF pg_has_role('supabase_admin', 'MEMBER') THEN
            PERFORM set_config('role', 'supabase_admin', true);
        ELSE
            RAISE EXCEPTION '0031: the migration role "%" is not a member of supabase_admin; run this file as supabase_admin', current_user;
        END IF;
    END IF;
END $$;

-- 1. Tables and views: the API roles may read only --------------------------
REVOKE ALL ON ALL TABLES IN SCHEMA public FROM anon, authenticated;
GRANT SELECT ON ALL TABLES IN SCHEMA public TO anon, authenticated;
-- the migration registry is internal
REVOKE ALL ON public._qoshul_migrations FROM anon, authenticated;

-- 1b. service_role: the backend role of the service. It bypasses row-level
-- security and is never used by the app, so it keeps full access.
GRANT ALL ON ALL TABLES IN SCHEMA public TO service_role;
GRANT ALL ON ALL SEQUENCES IN SCHEMA public TO service_role;
GRANT EXECUTE ON ALL FUNCTIONS IN SCHEMA public TO service_role;

-- 2. Sequences: only the functions that insert use them ----------------------
REVOKE ALL ON ALL SEQUENCES IN SCHEMA public FROM anon, authenticated;

-- 3. Functions: anon may call none -------------------------------------------
REVOKE ALL ON ALL FUNCTIONS IN SCHEMA public FROM PUBLIC, anon;

-- 4. Default privileges for objects created later in `public` ----------------
-- Objects created by supabase_admin (the owner of the existing objects).
ALTER DEFAULT PRIVILEGES IN SCHEMA public
    REVOKE ALL ON TABLES FROM anon, authenticated, service_role;
ALTER DEFAULT PRIVILEGES IN SCHEMA public
    GRANT SELECT ON TABLES TO authenticated;
ALTER DEFAULT PRIVILEGES IN SCHEMA public
    GRANT ALL ON TABLES TO service_role;
ALTER DEFAULT PRIVILEGES IN SCHEMA public
    REVOKE ALL ON SEQUENCES FROM anon, authenticated, service_role;
ALTER DEFAULT PRIVILEGES IN SCHEMA public
    REVOKE ALL ON FUNCTIONS FROM PUBLIC, anon, authenticated, service_role;
ALTER DEFAULT PRIVILEGES IN SCHEMA public
    GRANT EXECUTE ON FUNCTIONS TO authenticated, service_role;

-- The same rules for objects created by postgres (the migration runner's login).
ALTER DEFAULT PRIVILEGES FOR ROLE postgres IN SCHEMA public
    REVOKE ALL ON TABLES FROM anon, authenticated, service_role;
ALTER DEFAULT PRIVILEGES FOR ROLE postgres IN SCHEMA public
    GRANT SELECT ON TABLES TO authenticated;
ALTER DEFAULT PRIVILEGES FOR ROLE postgres IN SCHEMA public
    GRANT ALL ON TABLES TO service_role;
ALTER DEFAULT PRIVILEGES FOR ROLE postgres IN SCHEMA public
    REVOKE ALL ON SEQUENCES FROM anon, authenticated, service_role;
ALTER DEFAULT PRIVILEGES FOR ROLE postgres IN SCHEMA public
    REVOKE ALL ON FUNCTIONS FROM PUBLIC, anon, authenticated, service_role;
ALTER DEFAULT PRIVILEGES FOR ROLE postgres IN SCHEMA public
    GRANT EXECUTE ON FUNCTIONS TO authenticated, service_role;

-- 5. Storage: the two `covers` policies that are missing on the server -------
DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_policies
                    WHERE schemaname = 'storage' AND tablename = 'objects'
                      AND policyname = 'covers_select_own') THEN
        CREATE POLICY covers_select_own ON storage.objects FOR SELECT TO authenticated
            USING (bucket_id = 'covers' AND (storage.foldername(name))[1] = auth.uid()::text);
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_policies
                    WHERE schemaname = 'storage' AND tablename = 'objects'
                      AND policyname = 'covers_delete_own') THEN
        CREATE POLICY covers_delete_own ON storage.objects FOR DELETE TO authenticated
            USING (bucket_id = 'covers' AND (storage.foldername(name))[1] = auth.uid()::text);
    END IF;
END $$;

-- PostgREST reads privileges from its schema cache; make it reload now.
NOTIFY pgrst, 'reload schema';

COMMIT;
