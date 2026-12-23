-- ══════════════════════════════════════════════════════════════════════
-- Qoshul.az — 0033: PRIVATE COLUMNS OF PROFILES (ledger SEC-006)
--
-- Found on 2026-12-07 in the review of the read policies.
--
-- The read policy of `profiles` shows a signed-in user their own row and the
-- rows of the profiles that are visible to them (not restricted, not hidden
-- from the map or visible through a match, not blocking). A policy works per
-- row, not per column: the same user could also read every COLUMN of those
-- rows directly, although the app only ever shows them through the view
-- `profile_cards`. That view rounds the map point to two decimals (about
-- 1.1 km) on purpose, and it leaves out the date of birth and the moderation
-- fields. Reading the table directly gave:
--   * last_location — the precise position of the device;
--   * location_updated_at — when the position was sent;
--   * birth_date — the full date of birth;
--   * phone_verified, restriction_reason, restricted_until, no_show_count,
--     login_streak, last_login_day — internal fields.
--
-- What this file does:
--   1. The rounded map point becomes two generated columns of `profiles`
--      (map_lat, map_lng). PostgreSQL computes them from the precise point
--      when a row is written, with the same rule the view used. Existing rows
--      get their values with the ALTER TABLE; no row is rewritten by hand.
--   2. The view `profile_cards` reads these two columns instead of the
--      precise point. Its rows and values do not change.
--   3. The API roles lose the table-wide right to read `profiles` and get the
--      right to read the listed columns only. The private columns above stay
--      readable for the server functions, which run as their owner, and for
--      the service role.
--      A column added later is NOT readable through the API until a migration
--      grants it: the grant names every column.
--   4. Anonymous callers get no right to read `profiles` or `profile_cards`.
--
-- The functions read the private columns with the rights of their owner and
-- are not affected. `load_home` runs with the rights of the caller and reads
-- `deletion_scheduled_at`; that column therefore stays readable.
--
-- The whole file runs in one transaction and can be run again safely.
-- ══════════════════════════════════════════════════════════════════════
BEGIN;

-- Same role switch as 0031: the statements need the owner of the objects.
DO $$
BEGIN
    IF current_user <> 'supabase_admin' THEN
        IF pg_has_role('supabase_admin', 'MEMBER') THEN
            PERFORM set_config('role', 'supabase_admin', true);
        ELSE
            RAISE EXCEPTION '0033: the migration role "%" is not a member of supabase_admin; run this file as supabase_admin', current_user;
        END IF;
    END IF;
END $$;

-- 1. The rounded map point, computed by the database --------------------------
ALTER TABLE public.profiles
    ADD COLUMN IF NOT EXISTS map_lat numeric
    GENERATED ALWAYS AS (
        CASE WHEN map_visibility = 'OFF' OR last_location IS NULL THEN NULL
             ELSE round(extensions.st_y(last_location::extensions.geometry)::numeric, 2)
        END) STORED;
ALTER TABLE public.profiles
    ADD COLUMN IF NOT EXISTS map_lng numeric
    GENERATED ALWAYS AS (
        CASE WHEN map_visibility = 'OFF' OR last_location IS NULL THEN NULL
             ELSE round(extensions.st_x(last_location::extensions.geometry)::numeric, 2)
        END) STORED;

-- 2. The view reads the rounded columns, no longer the precise point ---------
CREATE OR REPLACE VIEW public.profile_cards WITH (security_invoker = 'true') AS
SELECT id,
    coalesce(username, ''::text) AS username,
    first_name,
    last_name,
    city,
    status,
    university,
    work_field,
    languages,
    goals,
    personality,
    availability,
    group_size,
    budget,
    photo_count,
    map_visibility,
    show_distance,
    xp,
    app_role,
    onboarded,
    created_at,
    cover_image_key,
    map_lat,
    map_lng
   FROM public.profiles p;

-- 3. `profiles`: the listed columns only --------------------------------------
REVOKE ALL ON public.profiles FROM anon, authenticated;
GRANT SELECT (
    id, app_role, first_name, last_name, gender, bio, photo_count, photo_urls,
    city, status, university, work_field, languages, goals, personality,
    availability, group_size, budget, map_visibility, show_distance, xp,
    onboarded, created_at, cover_image_key, username, height_cm, weight_kg,
    deletion_scheduled_at, map_lat, map_lng
) ON public.profiles TO authenticated;

-- 4. Anonymous callers read neither the table nor the view -------------------
REVOKE ALL ON public.profile_cards FROM anon;

-- PostgREST reads privileges from its schema cache; make it reload now.
NOTIFY pgrst, 'reload schema';

COMMIT;
