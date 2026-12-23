-- Loop 65b (2026-12-19) — AUTH RLS/GRANT TƏMİRİ (istehsalat insidenti).
--
-- SİMPTOM: /auth/v1/otp → 500 "permission denied for table identities",
-- "new row violates row-level security policy for audit_log_entries".
-- SƏBƏB: bir sıra auth.* cədvəlləri postgres-owned qalxıb və ya
-- supabase_auth_admin-a policy/GRANT verilməyib (Supabase DB-nin
-- restart-miqyası bərpası zamanı itib).
--
-- HƏLL (upstream Supabase semantikası):
--   1) supabase_auth_admin-a BÜTÜN auth cədvəllərinə GRANT;
--   2) GoTrue daxili cədvəllərində RLS söndürülür (bu cədvəllərə
--      yalnız DB səviyyəsində ayrılmış internal rollar toxunur —
--      anon/authenticated üçün schema USAGE yoxdur).
-- İDEMPOTENTDIR — təkrar tətbiq xətasız keçir.

-- 1) GRANT-lar (postgres-owned cədvəllər daxil)
DO $$
DECLARE r record;
BEGIN
  FOR r IN
    SELECT c.relname, c.relkind FROM pg_class c
    JOIN pg_namespace n ON n.oid=c.relnamespace
    WHERE n.nspname='auth' AND c.relkind IN ('r','S')
  LOOP
    IF r.relkind='S' THEN
      EXECUTE format('GRANT ALL ON SEQUENCE auth.%I TO supabase_auth_admin', r.relname);
    ELSE
      EXECUTE format('GRANT ALL ON TABLE auth.%I TO supabase_auth_admin', r.relname);
    END IF;
  END LOOP;
END $$;

-- 2) GoTrue internal cədvəllərində RLS söndür (policy YOXDUR upstream-də,
--    owner-olmayan postgres-owned cədvəllər üçün kritikdir)
ALTER TABLE IF EXISTS auth.identities DISABLE ROW LEVEL SECURITY;
ALTER TABLE IF EXISTS auth.audit_log_entries DISABLE ROW LEVEL SECURITY;
ALTER TABLE IF EXISTS auth.one_time_tokens DISABLE ROW LEVEL SECURITY;
ALTER TABLE IF EXISTS auth.refresh_tokens DISABLE ROW LEVEL SECURITY;
ALTER TABLE IF EXISTS auth.flow_state DISABLE ROW LEVEL SECURITY;
ALTER TABLE IF EXISTS auth.saml_providers DISABLE ROW LEVEL SECURITY;
ALTER TABLE IF EXISTS auth.saml_relay_states DISABLE ROW LEVEL SECURITY;
ALTER TABLE IF EXISTS auth.sso_domains DISABLE ROW LEVEL SECURITY;
ALTER TABLE IF EXISTS auth.instances DISABLE ROW LEVEL SECURITY;
ALTER TABLE IF EXISTS auth.mfa_amr_claims DISABLE ROW LEVEL SECURITY;
ALTER TABLE IF EXISTS auth.mfa_challenges DISABLE ROW LEVEL SECURITY;
ALTER TABLE IF EXISTS auth.mfa_factors DISABLE ROW LEVEL SECURITY;
ALTER TABLE IF EXISTS auth.oauth_consents DISABLE ROW LEVEL SECURITY;
ALTER TABLE IF EXISTS auth.oauth_access_tokens DISABLE ROW LEVEL SECURITY;
ALTER TABLE IF EXISTS auth.oauth_authorization_codes DISABLE ROW LEVEL SECURITY;
ALTER TABLE IF EXISTS auth.oauth_clients DISABLE ROW LEVEL SECURITY;
ALTER TABLE IF EXISTS auth.oauth_grants DISABLE ROW LEVEL SECURITY;
ALTER TABLE IF EXISTS auth.oauth_refresh_tokens DISABLE ROW LEVEL SECURITY;
ALTER TABLE IF EXISTS auth.scim_tokens DISABLE ROW LEVEL SECURITY;
ALTER TABLE IF EXISTS auth.scim_users DISABLE ROW LEVEL SECURITY;
ALTER TABLE IF EXISTS auth.webauthn_challenges DISABLE ROW LEVEL SECURITY;
ALTER TABLE IF EXISTS auth.webauthn_credentials DISABLE ROW LEVEL SECURITY;

-- QEYD: auth.users / sessions / schema_migrations / sso_providers
-- supabase_auth_admin-owned-dur — owner RLS-i bypass edir (force YOXDUR),
-- ALTER lazımsız (owner dəyişməyi təhlükəli, toxunmuruq).
