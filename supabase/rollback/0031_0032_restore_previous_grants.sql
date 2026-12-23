-- ══════════════════════════════════════════════════════════════════════
-- Qoshul.az — ROLLBACK of 0031 and 0032: the privileges as they were before
--
-- Run this file only if 0031 or 0032 stops the app or the service. The whole
-- file runs in one transaction:
--   docker exec -i supabase-db psql -U postgres -d postgres -v ON_ERROR_STOP=1 \
--     -f - < supabase/rollback/0031_0032_restore_previous_grants.sql
--
-- What comes back:
--   * anon, authenticated and service_role hold SELECT, INSERT, UPDATE,
--     DELETE and TRUNCATE on every table of `public`, including the migration
--     registry;
--   * the API roles may use the sequences and call every function, including
--     the internal ones that 0032 locked (award_xp, push_notification,
--     moderation_queue, expire_coupons, purge_scheduled_accounts and their
--     fn_ wrappers) and chat_ensure_conversation;
--   * a table created later by supabase_admin in `public` gives SELECT,
--     INSERT, UPDATE and DELETE to authenticated; a function created later
--     gives EXECUTE to anon, authenticated and service_role.
--   This is the state that the header of 0031 describes.
--
-- What stays:
--   * the repaired bodies of create_reservation, create_referral_link,
--     buy_coupon and push_notification. The old bodies were broken (no
--     reservation, no referral link, no coupon could be bought) and are not
--     a state to return to. The registry keeps 0031 and 0032 as applied for
--     the same reason.
--   * the storage policies covers_select_own and covers_delete_own: 0019
--     describes them and they only limit access to the user's own folder.
--   * the explicit grants of service_role: they repeat what the server had.
-- ══════════════════════════════════════════════════════════════════════
BEGIN;

-- Same role switch as 0031: the statements need the owner of the objects.
DO $$
BEGIN
    IF current_user <> 'supabase_admin' THEN
        IF pg_has_role('supabase_admin', 'MEMBER') THEN
            PERFORM set_config('role', 'supabase_admin', true);
        ELSE
            RAISE EXCEPTION 'rollback of 0031/0032: the role "%" is not a member of supabase_admin; run this file as supabase_admin', current_user;
        END IF;
    END IF;
END $$;

-- 1. Tables, sequences and functions: the wide grants of the server -----------
GRANT ALL ON ALL TABLES IN SCHEMA public TO anon, authenticated, service_role;
GRANT ALL ON ALL SEQUENCES IN SCHEMA public TO anon, authenticated, service_role;
GRANT ALL ON ALL FUNCTIONS IN SCHEMA public TO anon, authenticated, service_role;

-- 2. Default privileges for objects created later in `public` ----------------
ALTER DEFAULT PRIVILEGES IN SCHEMA public
    REVOKE ALL ON TABLES FROM anon, authenticated, service_role;
ALTER DEFAULT PRIVILEGES IN SCHEMA public
    GRANT SELECT, INSERT, UPDATE, DELETE ON TABLES TO authenticated;
ALTER DEFAULT PRIVILEGES IN SCHEMA public
    REVOKE ALL ON SEQUENCES FROM anon, authenticated, service_role;
ALTER DEFAULT PRIVILEGES IN SCHEMA public
    REVOKE ALL ON FUNCTIONS FROM PUBLIC, anon, authenticated, service_role;
ALTER DEFAULT PRIVILEGES IN SCHEMA public
    GRANT EXECUTE ON FUNCTIONS TO anon, authenticated, service_role;

-- The rules 0031 added for objects created by postgres are taken back.
ALTER DEFAULT PRIVILEGES FOR ROLE postgres IN SCHEMA public
    REVOKE ALL ON TABLES FROM anon, authenticated, service_role;
ALTER DEFAULT PRIVILEGES FOR ROLE postgres IN SCHEMA public
    REVOKE ALL ON SEQUENCES FROM anon, authenticated, service_role;
ALTER DEFAULT PRIVILEGES FOR ROLE postgres IN SCHEMA public
    REVOKE ALL ON FUNCTIONS FROM PUBLIC, anon, authenticated, service_role;

-- PostgREST reads privileges from its schema cache; make it reload now.
NOTIFY pgrst, 'reload schema';

COMMIT;
