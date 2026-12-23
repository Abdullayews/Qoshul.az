# Database (Supabase)

This folder holds the database of Qoshul.az: tables, row-level security policies, the
server functions that contain the business rules, and optional test data. The database
runs inside the self-hosted Supabase described in
[`infra/selfhost/README.md`](../infra/selfhost/README.md).

## Files

| File | Content |
|---|---|
| `migrations/0000_extensions.sql` | Schema `extensions` with the extensions PostGIS and pgcrypto |
| `migrations/0001_schema.sql` | Tables, columns, constraints and indexes; the migration registry `_qoshul_migrations`; the trigger that creates a profile for every new user |
| `migrations/0002_rls.sql` | Row-level security on every table and the base policies |
| `migrations/0003_views.sql` | The views `profile_cards` and `venue_reviews_public` |
| `migrations/0004_functions.sql` | Server functions for experience points, coupons, reservations, events, reviews, reports and messages |
| `migrations/0005_seed.sql` | Start-up data: levels, category groups, venues, offers |
| `migrations/0006_storage.sql` | The storage buckets `avatars` and `covers` and their policies |
| `migrations/0007` to `0030` | Later changes, one file each: JSON function results and usernames, performance and race-condition fixes, profile fields, friends and tasks, chat versions 2 to 4, QR tokens, account deletion, storage policies |
| `migrations/0031_least_privilege_grants.sql` | Privileges of the API roles: read-only access to tables, no function for anonymous callers |
| `migrations/0032_function_repairs_and_locks.sql` | Repairs of four broken functions; internal functions closed to the app |
| `migrations/0033_profile_private_columns.sql` | The private columns of `profiles` are no longer readable through the API |
| `rollback/0031_0032_restore_previous_grants.sql` | Returns to the wide privileges of the time before 0031, for an emergency |
| `testdata/` | 100 demo users for tests; not part of the migration chain |

The 25 migration files build 45 tables and 2 views in schema `public`, 144 functions (84
of them `SECURITY DEFINER`) and 71 policies (63 in `public`, 8 in `storage`). These
numbers come from running all files on an empty database on 2026-12-07 and are listed
in [`docs/AGENT_STATE.md`](../docs/AGENT_STATE.md).

## Rules for changes

- Every change is a new numbered file. A file that has been applied is never edited.
- Table and column names are English words in `snake_case`. Function names follow the
  pattern verb_noun (`load_home`, `chat_send`).
- Row-level security stays enabled on every table. A table without a policy is closed
  to the API roles; `_qoshul_migrations` and `qr_secrets` are such tables on purpose.
- **Privileges are stated in the migration.** Since 0031 a new table is readable by
  the signed-in role and fully usable by the service role, and a new function can be
  called by the signed-in role. Nothing is opened to anonymous callers. When a table
  must stay internal, or a function may only run from another function or from the
  service, the migration has to say so with `REVOKE` (see the list at the end of
  0032). A column added to `profiles` later is not readable through the API until a
  migration adds it to the column list of 0033.
- `python3 scripts/lint_sql.py` checks the structure of the migration files. CI
  runs it whenever a file under `supabase/` or `scripts/` changes.
- A migration is tested on a non-production database before it is applied to production.
  Take a database copy first (see "Backup and restore" in the infrastructure guide).

## Applying migrations

```bash
# from the repository root, with the server running and infra/selfhost/.env present
scripts/migrate_selfhost.sh                  # apply the files that are not applied yet
DRY_RUN=1 scripts/migrate_selfhost.sh        # show the status only
scripts/migrate_selfhost.sh --with-testdata  # also load the demo users (tests only)
```

The script applies the files in file-name order inside one `psql` call per file with
`ON_ERROR_STOP=1`, so it stops at the first error. Each applied file is recorded in
`_qoshul_migrations` and is skipped on later runs.

The script connects as `postgres`. The files 0031 to 0033 change privileges of
objects that belong to `supabase_admin` and switch to that role themselves for the
duration of their transaction. On a server where `postgres` is not a member of
`supabase_admin`, the three files stop with a clear message before changing anything.

`scripts/reset_selfhost.sh` deletes the whole schema, the user accounts and the file
metadata and rebuilds everything from the migration files. It is meant for test
servers only and must not be run against production.

### Returning to the earlier privileges

If 0031, 0032 or 0033 stops the app or the service, the privileges of the time before
them can be restored with one file:

```bash
docker exec -i supabase-db psql -U supabase_admin -d postgres -v ON_ERROR_STOP=1 \
  -f - < supabase/rollback/0031_0032_restore_previous_grants.sql
```

The header of the file lists what comes back (the wide table, sequence and function
privileges and the earlier default privileges) and what stays (the repaired function
bodies, the two `covers` storage policies). The file was written before 0033
existed, so it also reopens `profiles` as a whole, the view `profile_cards` for
anonymous callers and the functions for anonymous callers.

To return to the current state afterwards, apply the three privilege files again,
in this order (each of them can be run again safely):

```bash
for f in 0031_least_privilege_grants 0032_function_repairs_and_locks 0033_profile_private_columns; do
  docker exec -i supabase-db psql -U supabase_admin -d postgres -v ON_ERROR_STOP=1 \
    -f - < supabase/migrations/$f.sql
done
```

0033 has to come last: 0031 grants the right to read every table as a whole, and
0033 narrows that right for `profiles`. Both paths were tried out on a copy of the
production structure on 2026-12-07.

## How the app reaches the data

The app signs in through Supabase Auth and calls the server through PostgREST with the
public anonymous key and the user's session token. It reads tables and views and calls
functions; it does not write tables directly, and the database does not allow it to:
a signed-in user has the right to read tables and to call functions only. Each
function checks the caller with `auth.uid()` and enforces the rule on the server. A
function that must not be called from the app (for example `award_xp`, which would let
a user grant experience points to themselves) is closed to the API roles by 0032.

The main read functions the app depends on:

| Function | Purpose |
|---|---|
| `load_home` | Most of the home screen in one call |
| `chat_conversations`, `chat_history`, `chat_send`, `chat_mark_read`, `chat_clear_for_me` | Chat |
| `people_for_you` | People nearby |
| `venues_nearby` | Venues on the map |
| `recommend_events` | Event suggestions |
| `my_referral_links`, `list_activity`, `read_swipes`, `read_pass_history`, `recontact_person` | Referrals, activity, matching history |
| `assistant_reply` | Fallback reply of the assistant |

The app sends its changes by calling functions such as `daily_login`, `record_swipe`,
`buy_coupon`, `create_reservation`, `use_reservation`, `create_event`, `join_event`,
`check_in_event`, `add_review`, `report` and `delete_account`.

The app also reads some tables directly, among them `events`, `venues`,
`coupons_offers`, `profile_cards`, `profiles`, `notifications` and `user_coupons`.
The rows it receives are chosen by the policies. The table `profiles` keeps private
columns that the app never reads directly: the precise position, the date of birth
and the moderation fields. The map works with the rounded position that the view
`profile_cards` returns (about 1.1 km).

Tables that everyone may read, also without signing in, are `venues`, `coupons_offers`
and `venue_slots`: places and offers are public. Everything else needs a signed-in
user. Private data (messages, reservations, coupons, notifications, experience
points, swipes) is limited to the rows of the user themselves, with two intended
exceptions: the two sides of a conversation see its messages, and the manager of a
venue sees the reservations and reviews of that venue.

## Storage

Two public buckets exist: `avatars` (images up to 5 MB) and `covers` (images up to
10 MB). Each user may write only inside the folder named after their own user id. The
app uploads images with a direct request to the Storage API.

## Service settings

The service (`service/`) connects to this database through PostgREST with the
`service_role` key. That role keeps full access to the tables and can call every
function. Its settings are listed in
[`service/.env.example`](../service/.env.example).

## Status of optional parts

- The Realtime service is defined in the Compose file (profile `realtime`) but is not
  running in production.
- Push notifications are not configured; the table `push_tokens` is ready and empty.
