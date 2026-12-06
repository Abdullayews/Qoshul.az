# Database (Supabase)

This folder holds the database of Qoshul.az: tables, row-level security policies, the
server functions that contain the business rules, and optional test data. The database
runs inside the self-hosted Supabase described in
[`infra/selfhost/README.md`](../infra/selfhost/README.md).

## Files

| File | Content |
|---|---|
| `migrations/0001_schema.sql` | Tables, columns, constraints and indexes; the migration registry `_qoshul_migrations`; the trigger that creates a profile for every new user |
| `migrations/0002_rls.sql` | Row-level security on every table, the base policies and the grants |
| `migrations/0003_views.sql` | The views `profile_cards` and `venue_reviews_public` |
| `migrations/0004_functions.sql` | Server functions for experience points, coupons, reservations, events, reviews, reports and messages |
| `migrations/0005_seed.sql` | Start-up data: levels, category groups, venues, offers |
| `migrations/0006_storage.sql` | The storage buckets `avatars` and `covers` and their policies |
| `migrations/0007` to `0030` | Later changes, one file each: JSON function results and usernames, performance and race-condition fixes, profile fields, friends and tasks, chat versions 2 to 4, QR tokens, account deletion, storage policies |
| `testdata/` | 100 demo users for tests; not part of the migration chain |

The 21 migration files build 45 tables in schema `public`, 144 functions (84 of them
`SECURITY DEFINER`) and 79 policies. These numbers come from the production database on
2026-12-06 and are listed in [`docs/AGENT_STATE.md`](../docs/AGENT_STATE.md).

## Rules for changes

- Every change is a new numbered file. A file that has been applied is never edited.
- Table and column names are English words in `snake_case`. Function names follow the
  pattern verb_noun (`load_home`, `chat_send`).
- Row-level security stays enabled on every table, and every table keeps explicit
  policies.
- `python3 scripts/lint_sql.py` checks the structure of the migration files. CI
  runs it whenever a file under `supabase/` or `scripts/` changes.
- A migration is tested on a non-production database before it is applied to production.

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

`scripts/reset_selfhost.sh` deletes the whole schema and rebuilds it. It is meant for
test servers only and must not be run against production.

## How the app reaches the data

The app signs in through Supabase Auth and calls the server through PostgREST with the
public anonymous key and the user's session token. It reads tables and views and calls
functions; it does not write tables directly. Each function checks the caller with
`auth.uid()` and enforces the rule on the server.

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
`award_xp`, `buy_coupon`, `create_reservation`, `use_reservation`, `create_event`,
`join_event`, `check_in_event`, `add_review`, `report` and `delete_account`.

## Storage

Two public buckets exist: `avatars` (images up to 5 MB) and `covers` (images up to
10 MB). Each user may write only inside the folder named after their own user id. The
app uploads images with a direct request to the Storage API.

## Service settings

The service (`service/`) connects to this database through PostgREST with the
`service_role` key. Its settings are listed in
[`service/.env.example`](../service/.env.example).

## Status of optional parts

- The Realtime service is defined in the Compose file (profile `realtime`) but is not
  running in production.
- Push notifications are not configured; the table `push_tokens` is ready and empty.
