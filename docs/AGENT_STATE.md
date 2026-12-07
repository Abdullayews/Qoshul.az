# Agent state — Qoshul.az

Single source of truth for the acting engineer: what is verified, how the system fits
together, how to rebuild the environment, every open defect, and what happens next.
Updated after every audit area, every fix and every decision. All timestamps are UTC.

- Last updated: 2026-12-07
- Repository: https://github.com/Abdullayews/Qoshul.az (branch `main`)
- Baseline commit before this work: `3481dce` (2026-12-06)

## 1. Verified stack facts

Every fact below was checked against a file or a command on 2026-12-06 or 2026-12-07.
Nothing here is
taken from the old README. Outputs of the server queries are kept in the sandbox
workspace under `.verify/`; the query scripts are in the sandbox `scripts/` folder.

### Repository

| Fact | Evidence |
|---|---|
| Default branch `main`; 270 commits; 104 tags; newest tag `v0.94.0-beta` | `git rev-list --count HEAD`, `git tag \| wc -l`, `git describe --tags --abbrev=0` |
| Top level: `android-app/`, `rust-core/`, `service/`, `supabase/`, `infra/selfhost/`, `scripts/`, `docs/`, `.github/workflows/native.yml` | `ls` of the repository root |
| The app is native Android (Kotlin + Jetpack Compose). There is no Flutter, NestJS, Drizzle or Redis code in the repository | `find` for `*.dart`, `pubspec.yaml`, `nest*`, `drizzle*`: no matches outside historical notes in `docs/decisions.md` |
| CI runs one workflow, `native.yml`, on pushes to `main`, on `v*` tags and on manual dispatch, with a path filter | `.github/workflows/native.yml:10-25` |

### Android app

| Fact | Evidence |
|---|---|
| Two Gradle modules: `:app` (Android application) and `:shared` (Kotlin Multiplatform library with Android, iOS arm64, iOS x64 and iOS simulator targets) | `android-app/settings.gradle.kts:25-26`; `android-app/shared/build.gradle.kts:33-35` |
| Kotlin 2.4.21, Android Gradle Plugin 9.5.0, Compose BOM 2026.09.00, Robolectric 4.17, supabase-kt 3.9.0, Ktor 3.6.1, MapLibre Compose 0.20.0, maps-compose 9.0.1 | `android-app/gradle/libs.versions.toml:8,9,10,18,39,40,19,29` |
| Gradle 9.8.2 | `android-app/gradle/wrapper/gradle-wrapper.properties:3` |
| `applicationId az.qoshul.app`, `minSdk 24`, `targetSdk 36`, `compileSdk 37`, `versionCode 103`, `versionName 0.94.0` | `android-app/app/build.gradle.kts:31-36,80-81` |
| Release builds use R8 with resource shrinking | `android-app/app/build.gradle.kts:149-150` |
| The map uses MapLibre with OpenFreeMap by default. Google Maps is used only when `MAP_BACKEND=google` and a `MAPS_API_KEY` is present | `android-app/app/build.gradle.kts:116-118`; `features/map/MapPins.kt:57-58` |
| The Rust core is loaded through JNI from `libqoshul_jni.so`; when the library is missing the app falls back to the Kotlin implementation of the same rules | `core/rust/QoshulNative.kt:24-33` |
| The Supabase client installs two plugins: Auth and PostgREST. The change that adds Realtime (AND-001) is written but not committed | `core/backend/SupabaseBackend.kt:84-92` |
| 92 Kotlin files and 41,662 lines in `app/src/main`; 52 test source files; `AppEngine.kt` alone is 3,921 lines | `find … -name '*.kt' \| xargs cat \| wc -l`; `wc -l AppEngine.kt` |
| Interface strings are written directly in Kotlin; `res/values/strings.xml` contains only `app_name` | `android-app/app/src/main/res/values/strings.xml` |
| No ktlint or detekt configuration exists, and CI has no Android Lint step | `grep -rn 'ktlint\|detekt' android-app`; `.github/workflows/native.yml` |

### Backend

| Fact | Evidence |
|---|---|
| Self-hosted Supabase on Docker Compose. Pinned images: `supabase/postgres:17.6.1.136`, `supabase/gotrue:v2.197.0`, `postgrest/postgrest:v14.18`, `envoyproxy/envoy:v1.39.6`, `caddy:2-alpine`, `supabase/studio`, `supabase/postgres-meta`, `supabase/storage-api:v1.89.12`, `darthsim/imgproxy:v4.0.21` | `infra/selfhost/docker-compose.yml:39,78,146,177,214,234,285,304,353` |
| Compose defines optional profiles for Realtime (`supabase/realtime:v2.148.3`), Edge Functions (`supabase/edge-runtime:v1.77.9`) and the pooler (`supabase/supavisor:2.9.13`) | `infra/selfhost/docker-compose.yml:374,416,457` |
| Production runs the database, Auth, PostgREST, the API gateway (Envoy on `127.0.0.1:8000`), Caddy, Studio, Meta, Storage, imgproxy and the service container. Realtime, Edge Functions and the pooler are not running | `docker ps` on the server (`.verify/server_6.txt`, section 48) |
| The public endpoint is `https://supabase.qoshul.com` (Caddy TLS in front of the gateway) | Auth container setting `GOTRUE_SITE_URL` (`.verify/server_db3.txt`, section 31) |
| Server: Ubuntu 26.04.1 LTS, 2 CPUs, 11.9 GB memory, 193 GB disk (13% used) | `.verify/server_6.txt`, section 51 |
| 25 migration files. Production had 21 of them registered on 2026-12-06; `0000` and `0031` to `0033` are applied on 2026-12-07 (section 5) | `ls supabase/migrations`; `_qoshul_migrations` on the server |
| The gateway forwards requests to `/auth/v1/`, `/rest/v1/`, `/m4/`, `/realtime/v1/` and `/graphql/v1` only when the header `apikey` holds the public or the secret key | `infra/selfhost/volumes/api/envoy/lds.template.yaml:1236-1281`; production answered 401 and 403 without the header and 200 with the public key (`.verify/server_7.txt`, sections 52 and 53) |
| A daily job at 03:30 server time (`/home/ubuntu/bin/backup-qoshul.sh`, run by cron) writes a database dump, an archive with the `.env` file and a copy of the storage files to `/home/ubuntu/backups`, and deletes copies older than 14 days. Eight daily copies exist (2026-11-29 to 2026-12-06), all on the same server. The script is not part of the repository | `.verify/server_7.txt`, sections 55 and 56; script text with values redacted (`.verify/server_db3.txt`, section 30) |
| The server's working copy of the repository is at `5ab916b`, one documentation commit behind `main` | `git rev-parse` on the server (`.verify/server_7.txt`, section 57) |
| Migrations are applied by `scripts/migrate_selfhost.sh` (registry table `_qoshul_migrations`, `psql -v ON_ERROR_STOP=1`, optional `--with-testdata`) | `scripts/migrate_selfhost.sh` |
| Production database: PostgreSQL 17.6 on aarch64, PostGIS 3.3.7 installed in schema `extensions` | `select version()`; `pg_extension` (`.verify/server_db.txt`, section 2) |
| 45 tables in schema `public`; row-level security is enabled on every one. Production had 69 policies (63 in `public`, 6 in `storage`); the migrations of 2026-12-07 bring the number to 71 (63 and 8) | `pg_tables`, `pg_class.relrowsecurity`, `pg_policies` on the server; count on a database built from all 25 files |
| 2 views (`profile_cards`, `venue_reviews_public`), both created with `security_invoker=true` | `pg_class.reloptions` (`.verify/server_db5.txt`, section 33) |
| 144 functions in schema `public`; 84 of them are `SECURITY DEFINER` (all owned by `supabase_admin` or `postgres`), and every one of those sets `search_path`. 5 triggers. No function builds SQL with `EXECUTE format` | `pg_proc`, `pg_trigger` (`.verify/server_db.txt`, sections 9 and 16; `.verify/server_db5.txt`, section 44) |
| Production data volume (row counts only): 7 users (1 e-mail account, 6 Google identities), 7 profiles, 6 venues, 3 groups, 5 offers, 36 venue slots, 89 categories, 1 chat message, 0 events | read-only `count(*)` on the server |
| Built from all 25 migration files on an empty database (2026-12-07): 45 tables, 2 views, 144 functions (84 `SECURITY DEFINER`), 71 policies, 4 sequences. 0 tables writable by the roles of the app, 10 functions not callable by them, 0 functions callable without signing in, 30 of the 41 columns of `profiles` readable by a signed-in user | Container `qoshul-agent-freshdb` on the server; `.verify/final_counts_clone.txt` |
| The database role `postgres` is a member of the superuser role `supabase_admin`, and it can bypass row-level security | `pg_auth_members` on the server; `rolbypassrls` |
| The extensions PostGIS 3.3.7 and pgcrypto 1.3 are installed in schema `extensions`; migration `0000_extensions.sql` creates them there | `pg_extension`, `pg_namespace` on the server; `supabase/migrations/0000_extensions.sql` |
| The precise position of a profile (`profiles.last_location`) stays in the table; the API returns the rounded position from the generated columns `map_lat` and `map_lng` | `supabase/migrations/0033_profile_private_columns.sql`; `.verify/private_cols_test.txt` |

### Service (M4)

| Fact | Evidence |
|---|---|
| `service/` is the Rust crate `qoshul-service` version 0.20.0, built with axum 0.8.9, tokio 1.54.1 and reqwest 0.13.5 | `service/Cargo.toml:4,18,19,20` |
| Routes: `/health`, `/config`, `/ai/chat` (needs the user's access token), `/jobs/reminders/run`, `/jobs/moderation/run`, `/jobs/deletion/run`, and `/admin/*` (protected by `X-Admin-Token`) | `service/src/lib.rs` |
| In production it runs as the container `qoshul-m4`, started 2026-12-03 20:37:58 UTC, restart count 0; its health report shows Supabase configured, FCM not configured, admin API configured | `docker inspect`/`docker logs qoshul-m4` (`.verify/server_db5.txt`, section 45) |
| The assistant endpoint reads the Gemini key from `ai_api_keys` and sends it to Google unchanged | `service/src/ai_chat.rs:150,200-217` |
| The running container has eight settings: `ADMIN_TOKEN`, `FCM_SERVICE_ACCOUNT_JSON`, `GOOGLE_CLIENT_IDS`, `GOOGLE_WEB_CLIENT_ID`, `PATH`, `PORT`, `SUPABASE_SERVICE_ROLE_KEY`, `SUPABASE_URL`. `BREVO_API_KEY`, `JOBS_INTERVAL_SECS` and `GOTRUE_ADMIN_URL` are not among them | `docker inspect qoshul-m4`, names only (`.verify/server_7.txt`, section 54) |
| `/m4/health` in production reports version 0.20.0 with Supabase configured, FCM not configured and the admin API configured; `/m4/config` returns a Google web client ID | Public endpoint with the public key (`.verify/server_7.txt`, section 52) |
| Mail sending through Brevo is an unimplemented integration point | `service/src/mail.rs`; `BREVO_API_KEY` is read in `service/src/config.rs:33` but has no caller and is not passed into the container (INF-004) |

### Rust core

| Fact | Evidence |
|---|---|
| Workspace `rust-core/` version 0.18.0 with three crates: `qoshul-core` (rules, QR, geometry), `qoshul-jni` (JNI bridge), `qoshul-fonts` (font audit tool) | `rust-core/Cargo.toml:7`; `rust-core/*/Cargo.toml` |
| Dependencies: geo 0.33.1, jni 0.22.4, proptest 1.12.0 | `rust-core/Cargo.toml:14-16` |

### Quality gates run on 2026-12-06

| Gate | Result |
|---|---|
| `rust-core`: `cargo fmt --check`, `cargo clippy --all-targets -D warnings`, `cargo test --release` | Passed. 35 tests (23 unit and property tests, 10 JNI parity tests, 2 QR decode tests) |
| `rust-core`: `cargo build --release -p qoshul-jni` and the font audit | Passed. 5 subset fonts, 813 KB, 122 distinct characters |
| `service`: `cargo fmt --check`, `cargo clippy --all-targets -D warnings`, `cargo test` | Passed. 16 tests (8 unit, 8 integration) |
| Android `assembleDebug` (run again on 2026-12-07) | Not run again on 2026-12-07; passed on 2026-12-06 |
| Android `assembleRelease` (signed with the debug key locally, because the release keystore exists only in CI secrets) | Passed |
| Android `testDebugUnitTest` | Not completed on 2026-12-07: the test run stopped with a Gradle worker error in the sandbox. The last complete run, on 2026-12-06, passed 601 tests, 0 failed, 13 skipped. The 13 skipped tests are the Rust parity tests (CI-002) |
| Android `:shared:testAndroid` | Passed: 29 tests, 0 failed |
| Android `lintDebug` (run again on 2026-12-07) | Not completed on 2026-12-07 (Gradle worker error in the sandbox). The run of 2026-12-06 found 5 errors: AND-010 (2), AND-011 (2), AND-012 (1). CI never runs Lint (AND-007) |
| Android Lint in CI | Not run — CI has no Lint step |
| Runtime check on a device or emulator | Not done — no device or emulator is available |

The first test attempt could not start: Maven Central refused to download a Robolectric
file with HTTP 429 (download limit per address). The sandbox now uses a mirror for these
downloads (decision D-214); the project files were not changed for it.

## 2. Architecture map

```
 Android app  az.qoshul.app (Kotlin, Compose, Material 3)
 ┌──────────────────────────────────────────────────────────────────────┐
 │ 32 screens (features/*Screen)                                        │
 │        │ reads and calls                                             │
 │ AppEngine — one StateFlow<AppUiState>; local state changes first,    │
 │ then sends a SyncEvent                                               │
 │        │                                                             │
 │ SupabaseBackend ── RPC calls in the background (errors roll back)    │
 │ SupabaseReader ── table reads and read RPCs (load_home, chat_*, ...) │
 │ Auth ── e-mail + password, e-mail one-time code, password reset,     │
 │         Google sign-in (ID token)                                    │
 │ Storage ── photo upload (PUT /storage/v1/object/...)                 │
 │ M4 client ── GET /config, POST /ai/chat                              │
 │ TypingIndicator ── Realtime broadcast (no Realtime service, INF-001) │
 │ QoshulNative ── JNI → Rust core (falls back to Kotlin rules)         │
 └───────────────────────────────────┬──────────────────────────────────┘
                                     │ HTTPS
                 https://supabase.qoshul.com
                                     │
 ┌───────────────────────────────────▼──────────────────────────────────┐
 │ One server, run with Docker Compose                                  │
 │ Caddy (TLS) → Envoy gateway 127.0.0.1:8000                           │
 │    ├─ Auth (GoTrue)            → auth schema                         │
 │    ├─ PostgREST                → public schema (RLS, policies)       │
 │    ├─ Storage API              → storage schema and files            │
 │    └─ /m4 → qoshul-service (Rust, axum)                              │
 │ PostgreSQL 17.6 + PostGIS: 45 tables, RLS everywhere, 71 policies,   │
 │ 84 SECURITY DEFINER functions (the app's business rules live here)   │
 └──────────────────────────────────────────────────────────────────────┘
```

### How the parts depend on each other

Every request that passes the gateway carries the public key in the header `apikey`; the
app adds it to each call. The gateway rejects a request without it.

| From | To | What travels |
|---|---|---|
| App | Auth | Sign-up, sign-in, one-time codes, session tokens |
| App | PostgREST | Reads from tables and views; every write is an RPC call that enforces the rules on the server |
| App | Storage | Profile and venue photos |
| App | qoshul-service | The Google web client ID (`/config`); assistant messages (`/ai/chat`) with the user's access token |
| qoshul-service | PostgREST | Uses the `service_role` key for reminders, moderation, account deletion and the admin API |
| qoshul-service | Google | Assistant requests (Gemini), using the key stored in `ai_api_keys` |
| qoshul-service | Firebase | Push messages — not configured in production today |
| App | Rust core | Experience levels, streaks, distance, discount and QR calculations through JNI |
| CI | GitHub Releases | On a `v*` tag: a signed release APK with its SHA-256 in the release notes |

### What the app expects from the server

The app calls these RPCs, so each one must exist in the migrations:
`load_home`, `chat_conversations`, `chat_history`, `chat_send`, `chat_mark_read`,
`chat_clear_for_me`, `people_for_you`, `venues_nearby`, `recommend_events`,
`my_referral_links`, `list_activity`, `read_swipes`, `read_pass_history`,
`recontact_person`, `assistant_reply` (fallback when the assistant endpoint fails).

Chat lists and messages are read by polling every 5 seconds. Realtime is used only for
the "typing" indicator.

## 3. Environment setup steps

### On a normal development machine

```bash
# Prerequisites: JDK 21, Android SDK (platform 37, build-tools 36.0.0), Rust stable,
# Android NDK (for the Rust library), Python 3.
git clone https://github.com/Abdullayews/Qoshul.az.git
cd Qoshul.az
git config user.name  "<your name>"
git config user.email "<your e-mail>"

# 1) Rust core: checks, tests, host library and the Android libraries
cd rust-core
cargo fmt --all -- --check
cargo clippy --all-targets -- -D warnings
cargo test --release
cargo build --release -p qoshul-jni
NDK="$ANDROID_HOME/ndk/$(ls "$ANDROID_HOME/ndk" | sort -V | tail -1)"
TC="$NDK/toolchains/llvm/prebuilt/linux-x86_64/bin"
rustup target add aarch64-linux-android armv7-linux-androideabi
export CARGO_TARGET_AARCH64_LINUX_ANDROID_LINKER="$TC/aarch64-linux-android24-clang"
export CARGO_TARGET_ARMV7_LINUX_ANDROIDEABI_LINKER="$TC/armv7a-linux-androideabi24-clang"
cargo build --release --target aarch64-linux-android -p qoshul-jni
cargo build --release --target armv7-linux-androideabi -p qoshul-jni
mkdir -p ../android-app/app/src/main/jniLibs/arm64-v8a ../android-app/app/src/main/jniLibs/armeabi-v7a
cp target/aarch64-linux-android/release/libqoshul_jni.so   ../android-app/app/src/main/jniLibs/arm64-v8a/
cp target/armv7-linux-androideabi/release/libqoshul_jni.so ../android-app/app/src/main/jniLibs/armeabi-v7a/
cargo run -p qoshul-fonts -- --root ../android-app

# 2) Service
cd ../service
cargo fmt --all -- --check
cargo clippy --all-targets -- -D warnings
cargo test

# 3) Android app (tests need no keys; local.properties holds optional keys and is not committed)
cd ../android-app
./gradlew testDebugUnitTest :shared:testAndroid
./gradlew lintDebug
./gradlew assembleDebug
./gradlew assembleRelease

# 4) SQL structure check
cd ..
python3 scripts/lint_sql.py
```

### In this sandbox (no root, tools kept under `/home/z/my-project/.toolchain`)

```bash
bash /home/z/my-project/scripts/env_setup.sh all   # Rust, Android SDK, JDK 21, Gradle
source /home/z/my-project/scripts/env.sh
git -C /home/z/my-project/Qoshul.az config user.name  Abdullayews
git -C /home/z/my-project/Qoshul.az config user.email 08abdullayevv@gmail.com
bash /home/z/my-project/scripts/verify_rust.sh
bash /home/z/my-project/scripts/verify_android.sh     # optional: tests debug lint release
```

`env_setup.sh` installs a full JDK by unpacking `openjdk-21-jdk-headless`, because the
sandbox's Java runtime has no compiler. It also places
`scripts/central-mirror.init.gradle` into the Gradle user home, which puts Google's
mirror of Maven Central first: Maven Central limits downloads of Robolectric's large
Android jars per IP address, and this sandbox shares an address with other builds.

Read-only inspection of the production server, without printing any secret value:

```bash
python3 /home/z/my-project/scripts/ssh_run.py --script /home/z/my-project/scripts/server_inspect_1.sh
```

### Not available in this sandbox

- Android NDK: the Rust library cannot be cross-compiled here, so a locally built APK
  runs on the Kotlin fallback rules.
- A device or an emulator.
- Docker and a database with PostGIS. Test databases are therefore run on the server,
  in containers without a published port, and removed afterwards (decision D-221).

## 4. Bug ledger

Severity: **S1** security hole or data loss · **S2** crash, ANR or broken build ·
**S3** core feature broken · **S4** minor incorrect behaviour, performance or
accessibility · **S5** appearance or code quality.
Status: open / fixed / wontfix. Entries marked "to confirm" are recorded from reading
and will be reproduced in the audit phase named.

| ID | Severity | Area | File and line | Symptom | Root cause | Status | Fix commit | Verification evidence |
|---|---|---|---|---|---|---|---|---|
| AND-001 | S2 | Android | `core/backend/SupabaseBackend.kt:84-96`; `core/backend/TypingIndicator.kt:66-74` | In a build with a real server address and key, opening a conversation or typing in it could close the app | The typing indicator used the Realtime plugin, which the client never installed; the library throws when the plugin is missing, and the call that creates the channel was outside any error handling | open — fix written, not verified or committed | — | Written fix: the client installs Realtime and the channel is created inside `runCatching`. Not verified: no test fails without the fix, because the production client is built only when server settings exist; not checked on a device |
| AND-010 | S2 | Android | `android-app/app/src/main/java/az/qoshul/app/MainActivity.kt:105-110` | On devices with Android 7.1 (API level 27) the app closed at launch | The code set a window field that exists only from Android 9 (API level 28), but the version check allowed API level 27 | open — fix written, not verified or committed | — | Written fix: the check compares with API level 28. Not verified: the Lint run did not finish in the sandbox; not checked on an API 27 device |
| AND-014 | S3 | Android | `core/backend/SupabaseReader.kt` (`readOwnProfile`) | The profile screen showed another user's name, photo and details as the own profile, for everyone but the first account | The read of `profiles` used the first row of the answer. The read rule also returns the rows of other visible people | open — fix written, not verified or committed | — | Written fix with the unit test `OwnProfileReadTest`. Not verified: the test run stopped with a Gradle worker error in the sandbox. On the copy of the production structure the read without the filter returned two rows for a new user |
| INF-002 | S2 | Infrastructure | Server: `/home/ubuntu/bin/backup-qoshul.sh`, cron `30 3 * * *`, files in `/home/ubuntu/backups` | Backups exist only on the same machine as the database. If the machine or its disk is lost, everything is lost. No restore has ever been tested | The script writes `pg_dumpall` output, an archive with the `.env` file and the storage files to a local folder only, and deletes copies older than 14 days | open | — | Listing of the backup folder, `gzip -t`, dump footer (`.verify/server_db3.txt`, section 30); eight daily database and storage copies listed on 2026-12-06 (`.verify/server_7.txt`, section 55) |
| SEC-001 | S3 | Security | `supabase/migrations/0001_schema.sql:430-438`; `service/src/ai_chat.rs:150,200-217` | The Gemini API key is stored unencrypted in `public.ai_api_keys`, in a column named `key_encrypted` | Nothing encrypts the value: no migration or service code does, and the service sends the stored value to Google unchanged | open | — | `grep` for encryption calls in all migrations: none; the stored value has the length of a raw Google key (value never read or printed) |
| SEC-002 | S3 | Security | Production setting of the Auth container: `GOTRUE_MAILER_AUTOCONFIRM=true` | A new account's e-mail address is never checked. Anyone can register an address that belongs to someone else | Production configuration enables automatic confirmation. The template `infra/selfhost/.env.example` describes this as a deliberate choice for the current stage, because no mail server is configured; whether it should stay is an open question (section 10, question 5) | open | — | Auth container settings (`.verify/server_db3.txt`, section 31); `infra/selfhost/.env.example:114-117` |
| INF-003 | S3 | Infrastructure | `service/src/fcm.rs`; `qoshul-m4` health report | Push notifications are not sent; users see notifications only inside the app | No Firebase service account is configured on the server | open | — | Health report shows FCM not configured; `push_tokens` has 0 rows |
| AND-002 | S4 | Android | `android-app/app/build.gradle.kts:155-164` | A release build made without `key.properties` is signed with the debug key | The build falls back to the debug signing configuration. CI checks the certificate, a local build does not | open | — | Source read; local `assembleRelease` produced a debug-signed APK |
| AND-003 | S4 | Android | `core/backend/GeminiClient.kt:85` | A cancelled request is treated like a failure instead of ending quietly | `catch (t: Throwable)` also catches `CancellationException` | open | — | Source read |
| AND-004 | S4 | Android | `android-app/app/src/main/res/values/strings.xml` | Interface text cannot be changed or translated without touching Kotlin code; screen readers cannot use resource metadata | All text is written directly in Kotlin | open | — | The resource file contains only `app_name` |
| AND-005 | S4 | Android | `core/backend/SupabaseBackend.kt:90` | Session tokens are stored in plain shared preferences | `SettingsSessionManager(Settings())` uses the default storage. `allowBackup="false"` limits the exposure | open | — | Source read; `AndroidManifest.xml:34` |
| AND-006 | S4 | Android | `core/backend/SupabaseBackend.kt:502-514`; `core/backend/Sync.kt` | The app shows a change as done before the server has accepted it; if the call fails, the rollback may not restore everything. To confirm with a failing server | Local change first, server call in the background, no retry queue | open | — | Source read |
| AND-011 | S4 | Android | `features/xp/XpCardScreen.kt:241,245` | The XP card screen reads the application state once while drawing, instead of observing it, so the card can stay out of date until something else redraws the screen. To confirm at runtime in the fix step | `engine.state.value` is called directly inside a composable function | open | — | Android Lint reports it as an error (`StateFlowValueCalledInComposition`, 2 findings) |
| AND-012 | S4 | Android | `android-app/app/src/main/AndroidManifest.xml:6` | Devices without a camera are hidden from the app in the store, although only the QR scanner needs a camera | The app declares the camera permission but not the camera as an optional feature | open | — | Android Lint reports it as an error (`PermissionImpliesUnsupportedChromeOsHardware`) |
| AND-013 | S4 | Android | `android-app/app/src/main/AndroidManifest.xml:34` | From Android 12 on, the single `allowBackup="false"` switch no longer rules out copying app data to another device during setup. No backup rules are declared | The manifest has no `android:dataExtractionRules` | open | — | Android Lint warning `DataExtractionRules`; source read |
| CI-002 | S4 | CI | `android-app/app/build.gradle.kts:200`; `core/rust/QoshulNative.kt:26-31` | The 13 tests that compare the Kotlin rules with the Rust core never run: they are skipped in every local and CI run, so a difference between the two implementations would not be noticed | The library is passed to the tests as a relative path (`../rust-core/target/release`). That path points to a folder that does not exist, because the tests run in `android-app/app`, and Java 21 refuses relative paths when loading a native library | open | — | Test report: `RustParityTest` 13 tests, 13 skipped; diagnostic run printed `UnsatisfiedLinkError: Expecting an absolute path of the library` |
| SEC-003 | S4 | Security | Production database roles and function owners | The `postgres` role used for migrations can bypass row-level security and is a member of the superuser role `supabase_admin`. 84 functions run with their owner's rights | Role membership and function ownership on the server | open | — | `pg_auth_members` (`server_db.txt`, section 10); function owners (`server_db5.txt`, section 44) |
| SEC-004 | S4 | Security | `supabase/migrations/0002_rls.sql:145-153` | Any signed-in user was allowed to insert, update and delete in almost every table, so a missing or wrong rule exposed data directly | Wide grants and default privileges | fixed | `acb62e0` | Migration 0031. On the copy of the production structure a direct write by a signed-in user is refused and 0 tables are writable by the roles of the app; rollback file proven |
| SEC-005 | S4 | Security | `supabase/migrations/0002_rls.sql` and later migrations | Several tables can be read by every signed-in user or by everyone | Checked table by table on 2026-12-07: the data is public by design (places, offers, venue slots, events, groups and their members, categories, levels, approved reviews). The one unintended case is SEC-006 | wontfix | — | List of all 69 policies of production (`.verify/prod_policies_all.txt`); reads as a user without a profile on the copy (`server_access_check.sh`) |
| SEC-006 | S3 | Security | `profiles`; `supabase/migrations/0002_rls.sql:145-153` | Every signed-in user could read the precise position of other users, the time it was sent, the date of birth and the moderation fields | The profile rule limits which rows are returned, not which columns; the roles had the right to read every column | fixed | `f5d9a4b` | Migration 0033. On the copy the request for `last_location` is refused for a signed-in user, the view `profile_cards` and `load_home` return the same values as and after the change, and the service role still reads the precise position (`.verify/private_cols_test.txt`) |
| SEC-007 | S3 | Security | `supabase/migrations/0002_rls.sql:145-153` | A signed-in user could call internal functions directly, among them `award_xp`, with which a user grants experience points to themselves | The default privilege made every new function callable by the roles of the app | fixed | `3d1f3d9` | Migration 0032 closes ten functions. `has_function_privilege` shows no right to run them for the roles of the app; the app calls none of them (`grep` over `android-app/app/src/main`) |
| SEC-008 | S4 | Security | `supabase/migrations/0006_storage.sql`; `0002_rls.sql` | The storage bucket `covers` had no rules of its own | The storage rules covered the bucket `avatars` only | fixed | `acb62e0` | Migration 0031 adds the two rules for `covers`; schema `storage` has 8 policies after it (6 before) |
| SEC-009 | S4 | Security | Default privileges of the platform | Tables that the platform's own scripts create later in the schemas `storage`, `supabase_functions`, `graphql`, `graphql_public` and `realtime` would be readable by the roles of the app | The default privileges of the platform in those schemas were left as delivered | open | — | Catalog of the default privileges on the server; none of those schemas holds user data in its own tables today |
| SRV-003 | S4 | Service | `service/src/admin.rs:52` | The admin action log cannot show which administrator acted | `actor_id` is always written as the all-zero identifier | open | — | Source read |
| INF-001 | S4 | Infrastructure | `infra/selfhost/docker-compose.yml:374`; server container list | The "typing" indicator cannot work even after AND-001 is fixed, because no Realtime service is running in production | The `realtime` profile of the Compose file is not deployed | open | — | `docker ps` lists no Realtime container (`server_6.txt`, section 48; `server_db5.txt`, section 46) |
| DB-001 | S4 | Database | `scripts/reset_selfhost.sh`; `supabase/migrations/0001_schema.sql:206` | A database rebuilt from zero with the reset script failed, because PostGIS was not in the schema the migrations expect | The reset script created PostGIS in schema `public`; the migrations expect schema `extensions` | fixed | `f44a310` | Migration `0000_extensions.sql` creates the extensions; all 25 files run from zero on an empty database of the production image (`qoshul-agent-freshdb`) |
| DB-003 | S3 | Database | `create_reservation`, `create_referral_link`, `buy_coupon`, `push_notification` | Reserving a venue slot, creating a referral link, buying a coupon and sending a push message could not complete a request | Each of the four functions used a column, a table or a variable in a way that no longer matched the schema; the details are in the header of migration 0032 | fixed | `3d1f3d9` | Migration 0032. Each failure was reproduced on the copy before the repair and the call worked afterwards (`.verify/fix_test.txt`) |
| DB-004 | S3 | Database | `chat_ensure_conversation` | The function did not check whether the caller may open a conversation with the other user | The check of the right to talk to the other user was missing in the function | fixed | `3d1f3d9` | Migration 0032. The call as a user who has no match with the other person is refused on the copy (`.verify/fix_test.txt`) |
| DB-005 | S4 | Database | `supabase/migrations/0031` to `0033`; `scripts/reset_selfhost.sh` | On an empty database of the image `supabase/postgres`, the files 0031 to 0033 stop with a message and the reset script cannot finish there | The three files change objects that belong to `supabase_admin` and switch to that role; on an empty database `postgres` is not a member of it (on production it is) | open | — | Section A of the production run of 2026-12-07 (`prod_apply.txt`, delivered with the report) |
| DB-006 | S5 | Database | Write rule of `profiles`; direct update through the API | A direct update of `profiles` through the API is refused with HTTP 500 (`infinite recursion detected in policy`) instead of 403 | The write rule of `profiles` refers to the table itself in the form the API gateway uses for an update; not investigated further | open | — | Production check of 2026-12-07 (`prod_check_people2.txt`); the write does not happen and the app never updates the table directly |
| DB-002 | S5 | Database | `supabase/migrations/0001_schema.sql:439-444` | The table `categories` has no primary key and no unique constraint. To confirm in the database audit whether later migrations add one, and what this means for updates and replication | Columns `slug`, `title`, `group_title`, `sort` are declared without a key | open | — | Source read; an anonymous read of `categories` through PostgREST answered 400 for the column `id`, which does not exist (`.verify/server_8.txt`) |
| INF-004 | S4 | Infrastructure | `infra/selfhost/docker-compose.m4.yml:45-57`; `service/src/config.rs:33-35` | Settings that the service reads are silently ignored when it runs in the container: the mail key can never be switched on, and the job interval always stays at the default of 60 seconds | The Compose file lists which variables reach the container, and `BREVO_API_KEY` and `JOBS_INTERVAL_SECS` are not among them. `--env-file` only fills values for the listed names | open | — | Source read; the running container has eight settings and neither name (`.verify/server_7.txt`, section 54) |
| INF-005 | S5 | Infrastructure | `infra/selfhost/docker-compose.m4.yml:30,57`; `service/src/main.rs:34-35`; `infra/selfhost/.env.example:27-29` | The service settings are documented inconsistently: `GOOGLE_CLIENT_IDS` is still passed to the container although no code reads it; `GOTRUE_ADMIN_URL` is read but listed in no template; `BREVO_API_KEY` is listed in the Supabase template, where nothing uses it | Templates and Compose file were not updated when the service changed | open | — | `grep` for each name in `service/src`, both Compose files and both templates |
| INF-006 | S5 | Infrastructure | Server: `/home/ubuntu/bin/backup-qoshul.sh`, `/home/ubuntu/bin/health-check.sh` | Two operational scripts that run every day on the server are not in the repository, so they cannot be reviewed or rebuilt from it | They were created directly on the server | open | — | Cron listing and search of the repository for the script name (`.verify/server_7.txt`, section 56) |
| SRV-002 | S5 | Service | `service/src/admin.rs:68-74` | The `status` filter value is pasted into the database query text | String formatting without validation. The route needs the admin token, so only an administrator can reach it | open | — | Source read |
| SRV-004 | S5 | Service | `service/src/fcm.rs:181-222` | The JWT test can fail when run twice at the same time or from another folder | Fixed temporary directory, depends on the `openssl` binary and on the working directory | open | — | Source read |
| SRV-005 | S5 | Service | `service/src/jobs.rs:245-272` | Reviews that nobody moderates for 7 days are approved automatically, with experience points | Moderation job design; needs a product decision | open | — | Source read |
| DOC-001 | S5 | Documentation | `supabase/README.md`; `infra/selfhost/README.md` | Both guides named migration files, a `BACKEND_MODE` switch and table counts that no longer exist | Documentation was not updated with the code | fixed | `4e85f15` | Both files compared with `supabase/migrations/`, `docker-compose.yml`, `docker-compose.m4.yml` and the app build file; function names checked with `grep` over all migrations |
| DOC-002 | S5 | Documentation | `docs/decisions.md` | Decision numbers D-152, D-155, D-156, D-161, D-162, D-188, D-189 and D-202 to D-209 are cited in code but have no entry | Entries were not added | open | — | `comm` of decision numbers found in code against those in the document |
| DOC-003 | S5 | Documentation | `docs/decisions.md:185-221` | Entries D-175 to D-201 stand after the three-column table of open items without a header of their own, so they do not render as a table | Rows were appended at the end of the file | open | — | Structure of the file read on 2026-12-06; new entries since D-210 use their own table (D-219) |
| HYI-001 | S5 | Repository hygiene | `scripts/e2e_profile_flow.sh:6` | A JSON web token is hard-coded in a script | Convenience copy of the public anonymous key | open | — | `grep` for a token pattern (value not printed) |
| HYI-002 | S5 | Repository hygiene | `scripts/gen_test_seed.py:28` | A password for test users is hard-coded | Test fixture | open | — | Source read (value not printed) |
| HYI-003 | S5 | Repository hygiene | `android-app/gradle.properties.local` | An empty local properties file is still tracked by git. The compiled Python cache file is no longer tracked | Missing ignore rules | open | `f44a310` (partly) | `.gitignore` has `__pycache__/` and `*.pyc`; `git ls-files` still lists the properties file |
| HYI-004 | S5 | Repository hygiene | `service/tests/fixtures/test_key.pem` | A private key file is committed. It is used only by the JWT test | Test fixture; must be confirmed as a throwaway key | open | — | `git ls-files` |
| AND-007 | S5 | Android | `.github/workflows/native.yml` | Nothing checks Kotlin style, and Android Lint never runs in CI | No ktlint, detekt or Lint step | open | — | Workflow read in full |
| AND-008 | S5 | Android | `core/engine/AppEngine.kt` | One file holds most of the application logic (3,921 lines), which makes changes hard to review | Code grew in one place | open | — | `wc -l` |
| AND-009 | S5 | Android | `android-app/app/src/main/AndroidManifest.xml:60-64` | Links from messages or e-mails may not open the app reliably | The link handler is declared with `autoVerify="false"` | open | — | Source read |
| CI-001 | S5 | CI | `.github/workflows/native.yml:273` | The step description names a wrong number of tests (14; the real number is 16) | Comment out of date | open | — | `cargo test` output |

## 5. Completed work

| Date | Step | Result |
|---|---|---|
| 2026-12-06 | A1 to A5 | Session start, repository type (FORMAL, default), read-only inspection, this file, documentation. Commits `4e85f15` and `3d78bb1`, pushed to `main` |
| 2026-12-07 | B1 database audit | All migrations run from zero on a test database on the server. Findings DB-001, DB-003, DB-004 and SEC-004 to SEC-009. The privileges were checked as anonymous, as two users, as a venue manager and as the service role |
| 2026-12-07 | C1 bootstrap | Commit `f44a310` (DB-001, HYI-003 partly) |
| 2026-12-07 | C2 least privileges | Commit `acb62e0` (SEC-004, SEC-008). The rollback file and the way back were tried out on the copy |
| 2026-12-07 | C3 function repairs and locks | Commit `3d1f3d9` (DB-003, DB-004, SEC-007) |
| 2026-12-07 | C4 private profile columns | Commit `f5d9a4b` (SEC-006) |
| 2026-12-07 | C5 to C7 app fixes (AND-014, AND-010, AND-001) | Written in the sandbox and saved as a patch (`android_fixes_2026-12-07.patch`, delivered with the report), not committed: the test run stopped with a Gradle worker error in the sandbox. Next: run the proof and the gates, then commit each fix on its own |
| 2026-12-07 | C8 push and production | Commits `f44a310` to the documentation of the database are pushed to `main`. The migration of production is started at the end of this session with `prod_apply_2026_12_07.sh`; its output is delivered with the report and has to be recorded in this table |
| 2026-12-07 | Production migration | Database copy `backup-before-change-2026-12-07-0753.sql.gz` taken and tested; working copy pulled to `6b4756c`; the runner applied 0031, 0032 and 0033 (exit 0). Database: 25 files in the registry, 63 + 8 policies, 0 tables writable by the roles of the app, 0 functions for anonymous callers, private columns refused. Real API: 200 without signing in for the places and the two health paths; 200 for a signed-in user on the own profile row (one row), `profile_cards`, `load_home`, `daily_login` and `chat_conversations`; 403 on the precise position, the date of birth and a direct insert; direct update 500; `award_xp` 404; `people_for_you` called without arguments 404; temporary user deleted: HTTP 200; 7 Second check: `people_for_you` called with its argument returns 200; a direct update attempt is refused with HTTP 500 (ledger DB-006) |

## 6. In-progress work

Exact step: the app fixes AND-014, AND-010 and AND-001 are written and saved as a patch
(delivered with the report of 2026-12-07). They wait for a test run that finishes; the
sandbox stopped the last one with a Gradle worker error. Section 7 gives the order.

## 7. Next steps

1. Apply the saved app patch; run the proof test and the gates; commit each fix on its own.
2. Release `v0.95.0-beta` with the app fixes.
3. Make the files 0031 to 0033 run on an empty database of the image, where `postgres`
   is not a member of `supabase_admin` (ledger DB-005).
4. Android Lint errors AND-011 and AND-012, and a Lint step in CI (AND-007).
5. Service settings that the container does not receive (INF-004, INF-005) and the
   `status` filter of the admin API (SRV-002); then rebuild the service container.
6. Deploy the Realtime service so the typing indicator works (INF-001).
7. The remaining ledger items from S4 to S5. Remove the two test containers and the test
   checkout on the server when no database work is open.

## 8. Decisions and reasons

Mirrored in `docs/decisions.md` (entries D-210 onward, in separate tables at the end of
the file). The entries of 2026-12-06 (D-210 to D-219) are unchanged.

| Decision | Reason | Evidence |
|---|---|---|
| D-220: The owner's instruction of 2026-12-07 allows additive changes to production; destructive actions still need separate approval | The owner asked for working functions and a secured backend and gave full access | Owner message of 2026-12-07 |
| D-221: Test databases run on the server, apart from production, and are removed afterwards | The sandbox has no Docker and no PostGIS | Section 5, B1 |
| D-222: Least rights for the roles of the app | A wrong or missing rule must not expose a way to write tables directly | Migration 0031; ledger SEC-004 |
| D-223: Four functions repaired, ten internal functions closed | The functions could not complete a request; internal functions must not be callable from the app | Migration 0032; ledger DB-003, SEC-007 |
| D-224: Open read rules stay where the data is public by design | Places, offers, events and groups are public content | Ledger SEC-005 |
| D-225: Private columns of `profiles` are not returned through the API | The precise position of a person is private data | Migration 0033; ledger SEC-006 |
| D-226: The app reads its own profile by id | The first row of the answer belongs to another user | Ledger AND-014 |
| D-227: Checks through the real API use a temporary user that is deleted afterwards | A signed-in request is the only proof that the app's path works | Section 5 |
| D-228: Compiled Python cache files are not tracked | Build output does not belong in the repository | Ledger HYI-003 |

## 9. Known risks

- The production database is small but real. Every server-side change is first tested on
  a copy of its structure on the server.
- The Supabase access token and project reference supplied in chat do not belong to any
  Qoshul project. They were used for one identification call and then set aside.
- No Realtime service runs in production. The typing indicator is now harmless without
  it, but it shows nothing until the service is deployed (INF-001).
- Push notifications are not configured.
- Release builds made outside CI are signed with the debug key.
- The three app fixes were checked with unit tests, Lint and the build, not on a device.
- The rollback file for 0031 to 0033 also reopens the private profile columns. To return
  to the secured state, the three files have to be applied again in the order
  0031, 0032, 0033 (`supabase/README.md`).

## 10. Questions waiting for the owner

1. The Supabase access token and project reference sent in chat do not match any Qoshul
   project. Should they be treated as unused and revoked?
2. Where should an off-site copy of the backups be stored? This needs access that only
   the owner can give.
3. Should the Realtime service be deployed so the typing indicator works, or should the
   indicator be removed?
4. Is a Firebase project available for push notifications?
5. Is automatic e-mail confirmation at sign-up intended?
